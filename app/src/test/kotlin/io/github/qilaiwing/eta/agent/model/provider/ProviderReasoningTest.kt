package io.github.qilaiwing.eta.agent.model.provider

import io.github.qilaiwing.eta.data.model.ProviderAuthModes
import io.github.qilaiwing.eta.data.model.ModelReasoningCapabilities
import io.github.qilaiwing.eta.data.model.ProviderSourceTypes
import io.github.qilaiwing.eta.data.model.ReasoningEffort
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProviderReasoningTest {
    @Test
    fun xaiUsesAdvertisedEffortAndLeavesDefaultToTheServer() {
        val capabilities = ModelReasoningCapabilities(
            supportedEfforts = listOf(ReasoningEffort.LOW, ReasoningEffort.HIGH),
            mandatory = true,
        )
        val selected = config(ProviderSourceTypes.XAI, ReasoningEffort.HIGH).copy(reasoningCapabilities = capabilities)
        val request = JSONObject()
        ProviderReasoning.applyOpenAiCompatibleRequest(request, selected)
        assertEquals("high", request.getString("reasoning_effort"))
        val defaultRequest = JSONObject()
        ProviderReasoning.applyOpenAiCompatibleRequest(defaultRequest, selected.copy(reasoningEffort = ReasoningEffort.DEFAULT))
        assertFalse(defaultRequest.has("reasoning_effort"))
        // 不兼容档位就近映射而非抛异常：XHigh 落到 High，强制思考时 Off 投影为 Default 省略参数。
        val xhighRequest = JSONObject()
        ProviderReasoning.applyOpenAiCompatibleRequest(
            xhighRequest,
            selected.copy(reasoningEffort = ReasoningEffort.XHIGH),
        )
        assertEquals("high", xhighRequest.getString("reasoning_effort"))
        val mandatoryOffRequest = JSONObject()
        ProviderReasoning.applyOpenAiCompatibleRequest(
            mandatoryOffRequest,
            selected.copy(reasoningEffort = ReasoningEffort.OFF),
        )
        assertFalse(mandatoryOffRequest.has("reasoning_effort"))
        val disabled = JSONObject()
        ProviderReasoning.applyOpenAiCompatibleRequest(
            disabled,
            selected.copy(reasoningEffort = ReasoningEffort.OFF,
                reasoningCapabilities = capabilities.copy(mandatory = false, canDisable = true)),
        )
        assertEquals("none", disabled.getString("reasoning_effort"))
    }

    @Test
    fun mandatoryModelProjectsOffToDefaultInsteadOfDisablingReasoning() {
        val config = config(
            source = ProviderSourceTypes.MOONSHOT,
            model = "kimi-k3",
            effort = ReasoningEffort.OFF,
        ).copy(
            reasoningCapabilities = ModelReasoningCapabilities(
                supportedEfforts = listOf(ReasoningEffort.HIGH),
                mandatory = true,
            )
        )

        val request = JSONObject()
        ProviderReasoning.applyOpenAiCompatibleRequest(request, config)
        assertEquals(0, request.length())
    }

    @Test
    fun unknownCapabilitiesKeepDefaultAndOnlyExplicitOffSendsDisable() {
        val unknown = config(source = ProviderSourceTypes.CUSTOM, effort = ReasoningEffort.DEFAULT)
            .copy(reasoningCapabilities = null)
        val defaultRequest = JSONObject()
        ProviderReasoning.applyOpenAiCompatibleRequest(defaultRequest, unknown)
        assertEquals(0, defaultRequest.length())
        val explicitRequest = JSONObject()
        ProviderReasoning.applyOpenAiCompatibleRequest(
            explicitRequest,
            unknown.copy(reasoningEffort = ReasoningEffort.HIGH, thinkingEnabled = true),
        )
        assertEquals(0, explicitRequest.length())
        val offRequest = JSONObject()
        ProviderReasoning.applyOpenAiCompatibleRequest(
            offRequest,
            unknown.copy(reasoningEffort = ReasoningEffort.OFF, thinkingEnabled = false),
        )
        assertEquals("none", offRequest.getString("reasoning_effort"))

        val responsesDefault = JSONObject()
        ProviderReasoning.applyResponsesRequest(responsesDefault, unknown)
        assertEquals(0, responsesDefault.length())
        val responsesOff = JSONObject()
        ProviderReasoning.applyResponsesRequest(
            responsesOff,
            unknown.copy(reasoningEffort = ReasoningEffort.OFF, thinkingEnabled = false),
        )
        assertEquals("none", responsesOff.getJSONObject("reasoning").getString("effort"))

        val anthropicDefault = JSONObject()
        ProviderReasoning.applyAnthropicRequest(anthropicDefault, unknown)
        assertEquals(0, anthropicDefault.length())
    }

    @Test
    fun incompatibleDialectEffortsMapToNearestInsteadOfThrowing() {
        // DeepSeek Minimal -> Low；智谱 Medium -> Low、XHigh -> High；火山 Max -> High。
        val deepSeek = JSONObject()
        ProviderReasoning.applyOpenAiCompatibleRequest(
            deepSeek,
            config(source = ProviderSourceTypes.DEEPSEEK, effort = ReasoningEffort.MINIMAL),
        )
        assertEquals("low", deepSeek.getString("reasoning_effort"))
        val zhipuMedium = JSONObject()
        ProviderReasoning.applyOpenAiCompatibleRequest(
            zhipuMedium,
            config(source = ProviderSourceTypes.ZHIPU, model = "glm-5.4", effort = ReasoningEffort.MEDIUM),
        )
        assertEquals("low", zhipuMedium.getString("reasoning_effort"))
        val zhipuXHigh = JSONObject()
        ProviderReasoning.applyOpenAiCompatibleRequest(
            zhipuXHigh,
            config(source = ProviderSourceTypes.ZHIPU, model = "glm-5.4", effort = ReasoningEffort.XHIGH),
        )
        assertEquals("high", zhipuXHigh.getString("reasoning_effort"))
        val volcMax = JSONObject()
        ProviderReasoning.applyOpenAiCompatibleRequest(
            volcMax,
            config(source = ProviderSourceTypes.VOLCENGINE, model = "doubao-seed-evolving", effort = ReasoningEffort.MAX),
        )
        assertEquals("high", volcMax.getString("reasoning_effort"))
        // 仅开关方言显式档位只打开思考；不支持方言省略参数。
        val toggleOnly = JSONObject()
        ProviderReasoning.applyOpenAiCompatibleRequest(
            toggleOnly,
            config(source = ProviderSourceTypes.MIMO, model = "mimo-v2.6-pro", effort = ReasoningEffort.HIGH),
        )
        assertEquals("enabled", toggleOnly.getJSONObject("thinking").getString("type"))
        assertFalse(toggleOnly.has("reasoning_effort"))
        val unsupported = JSONObject()
        ProviderReasoning.applyOpenAiCompatibleRequest(
            unsupported,
            config(source = ProviderSourceTypes.MINIMAX, effort = ReasoningEffort.HIGH),
        )
        assertEquals(0, unsupported.length())
        // 百炼 Qwen Minimal -> Low 预算。
        val qwen = JSONObject()
        ProviderReasoning.applyOpenAiCompatibleRequest(
            qwen,
            config(source = ProviderSourceTypes.BAILIAN, model = "qwen3.7-plus", effort = ReasoningEffort.MINIMAL),
        )
        assertEquals(4_096, qwen.getInt("thinking_budget"))
    }

    @Test
    fun defaultDoesNotOverrideAdvancedRequestBody() {
        val request = JSONObject()
            .put("reasoning_effort", "medium")
            .put("thinking_budget", 1234)

        ProviderReasoning.applyOpenAiCompatibleRequest(
            request,
            config(source = ProviderSourceTypes.OPENAI, effort = ReasoningEffort.DEFAULT),
        )

        assertEquals("medium", request.getString("reasoning_effort"))
        assertEquals(1234, request.getInt("thinking_budget"))
    }

    @Test
    fun openAiNamedEffortOverridesAdvancedValue() {
        val request = JSONObject().put("reasoning_effort", "low")

        ProviderReasoning.applyOpenAiCompatibleRequest(
            request,
            config(source = ProviderSourceTypes.OPENAI, effort = ReasoningEffort.XHIGH),
        )

        assertEquals("xhigh", request.getString("reasoning_effort"))
    }

    @Test
    fun openAiUsesConfiguredCapabilitiesInsteadOfOverridingThemByModelName() {
        val capabilities = ModelReasoningCapabilities(supportedEfforts = listOf(ReasoningEffort.MAX))
        for (mode in listOf(ProviderAuthModes.API_KEY, ProviderAuthModes.OPENAI_CHATGPT)) {
            for (model in listOf("gpt-6.1-sol", "remote-model-alias", "gpt-5.5")) {
                val request = JSONObject()
                ProviderReasoning.applyResponsesRequest(request,
                    config(ProviderSourceTypes.OPENAI, ReasoningEffort.MAX, model)
                        .copy(authMode = mode, reasoningCapabilities = capabilities))
                assertEquals("max", request.getJSONObject("reasoning").getString("effort"))
            }
        }
    }

    @Test
    fun configuredEffortConstraintsDoNotDependOnModelName() {
        val capabilities = ModelReasoningCapabilities(supportedEfforts = listOf(ReasoningEffort.LOW, ReasoningEffort.HIGH))
        for (model in listOf("gpt-6.1-sol", "remote-model-alias")) {
            val request = JSONObject()
            ProviderReasoning.applyResponsesRequest(request,
                config(ProviderSourceTypes.OPENAI, ReasoningEffort.MAX, model).copy(reasoningCapabilities = capabilities))
            assertEquals("high", request.getJSONObject("reasoning").getString("effort"))
        }
    }

    @Test
    fun configuredMaxIsEncodedByResponsesAndChatCompletions() {
        for (model in listOf("gpt-6.1-sol", "gpt-6-astra", "gpt-6-luna", "gpt-5.6-sol", "remote-model-alias")) {
            val responses = JSONObject()
            ProviderReasoning.applyResponsesRequest(
                responses,
                config(source = ProviderSourceTypes.OPENAI, model = model, effort = ReasoningEffort.MAX),
            )
            assertEquals("max", responses.getJSONObject("reasoning").getString("effort"))

            val chat = JSONObject()
            ProviderReasoning.applyOpenAiCompatibleRequest(
                chat,
                config(source = ProviderSourceTypes.OPENAI, model = model, effort = ReasoningEffort.MAX),
            )
            assertEquals("max", chat.getString("reasoning_effort"))
        }
    }

    @Test
    fun openAiOffUsesDocumentedNoneValue() {
        val request = JSONObject()

        ProviderReasoning.applyOpenAiCompatibleRequest(
            request,
            config(source = ProviderSourceTypes.OPENAI, effort = ReasoningEffort.OFF),
        )

        assertEquals("none", request.getString("reasoning_effort"))
    }

    @Test
    fun responsesEncodesMaxAndOffWithoutModelNameRules() {
        val astra = JSONObject()
        ProviderReasoning.applyResponsesRequest(
            astra,
            config(
                source = ProviderSourceTypes.OPENAI,
                model = "gpt-6-astra",
                effort = ReasoningEffort.MAX,
            ),
        )
        assertEquals("max", astra.getJSONObject("reasoning").getString("effort"))

        for (model in listOf("gpt-6-sol", "gpt-6-luna")) {
            val request = JSONObject()
            ProviderReasoning.applyResponsesRequest(
                request,
                config(source = ProviderSourceTypes.OPENAI, model = model, effort = ReasoningEffort.OFF),
            )
            assertEquals("none", request.getJSONObject("reasoning").getString("effort"))
        }

    }

    @Test
    fun anthropicMaxUsesAdaptiveThinkingAndLargeOutputLimit() {
        val request = JSONObject()
            .put("max_tokens", 4096)
            .put("output_config", JSONObject().put("other", true))

        ProviderReasoning.applyAnthropicRequest(
            request,
            config(source = ProviderSourceTypes.ANTHROPIC, effort = ReasoningEffort.MAX),
        )

        assertEquals("adaptive", request.getJSONObject("thinking").getString("type"))
        assertEquals("max", request.getJSONObject("output_config").getString("effort"))
        assertTrue(request.getJSONObject("output_config").getBoolean("other"))
        assertEquals(65_536, request.getInt("max_tokens"))
    }

    @Test
    fun anthropicDeepSeekAndMoonshotUseEnabledThinkingAndRespectMaxOutputFloorAndCeiling() {
        for (source in listOf(ProviderSourceTypes.DEEPSEEK, ProviderSourceTypes.MOONSHOT)) {
            val request = JSONObject().put("max_tokens", 4096)
            ProviderReasoning.applyAnthropicRequest(
                request,
                config(source = source, effort = ReasoningEffort.MEDIUM),
            )
            assertEquals("enabled", request.getJSONObject("thinking").getString("type"))
            assertFalse(request.getJSONObject("thinking").has("display"))
            assertEquals("medium", request.getJSONObject("output_config").getString("effort"))
            assertEquals(16_384, request.getInt("max_tokens"))
        }

        val cappedRequest = JSONObject().put("max_tokens", 32_768)
        ProviderReasoning.applyAnthropicRequest(
            cappedRequest,
            config(source = ProviderSourceTypes.MINIMAX, effort = ReasoningEffort.MAX)
                .copy(maxOutputTokens = 32_768),
        )
        assertEquals("adaptive", cappedRequest.getJSONObject("thinking").getString("type"))
        assertFalse(cappedRequest.getJSONObject("thinking").has("display"))
        assertEquals(32_768, cappedRequest.getInt("max_tokens"))

        val officialAnthropic = JSONObject().put("max_tokens", 4_096)
        ProviderReasoning.applyAnthropicRequest(
            officialAnthropic,
            config(source = ProviderSourceTypes.ANTHROPIC, effort = ReasoningEffort.MEDIUM),
        )
        assertEquals("adaptive", officialAnthropic.getJSONObject("thinking").getString("type"))
        assertEquals("summarized", officialAnthropic.getJSONObject("thinking").getString("display"))

        val deepSeekMaxRequest = JSONObject().put("max_tokens", 4_096)
        ProviderReasoning.applyAnthropicRequest(
            deepSeekMaxRequest,
            config(source = ProviderSourceTypes.DEEPSEEK, effort = ReasoningEffort.MAX),
        )
        assertEquals("enabled", deepSeekMaxRequest.getJSONObject("thinking").getString("type"))
        assertEquals(64_000, deepSeekMaxRequest.getInt("max_tokens"))
    }

    @Test
    fun anthropicOffUsesDisabledThinkingAndRemovesOnlyEffortOverride() {
        val request = JSONObject()
            .put("thinking", JSONObject().put("type", "adaptive"))
            .put("output_config", JSONObject().put("effort", "high").put("other", true))

        ProviderReasoning.applyAnthropicRequest(
            request,
            config(source = ProviderSourceTypes.ANTHROPIC, effort = ReasoningEffort.OFF),
        )

        assertEquals("disabled", request.getJSONObject("thinking").getString("type"))
        assertFalse(request.getJSONObject("output_config").has("effort"))
        assertTrue(request.getJSONObject("output_config").getBoolean("other"))
    }

    @Test
    fun anthropicMapsMinimalToLowInsteadOfThrowing() {
        val request = JSONObject().put("max_tokens", 4096)
        ProviderReasoning.applyAnthropicRequest(
            request,
            config(source = ProviderSourceTypes.ANTHROPIC, effort = ReasoningEffort.MINIMAL),
        )
        assertEquals("low", request.getJSONObject("output_config").getString("effort"))
    }

    @Test
    fun deepSeekWritesThinkingTypeAndExactEffort() {
        val request = JSONObject()

        ProviderReasoning.applyOpenAiCompatibleRequest(
            request,
            config(source = ProviderSourceTypes.DEEPSEEK, effort = ReasoningEffort.MAX),
        )

        assertEquals("enabled", request.getJSONObject("thinking").getString("type"))
        assertEquals("max", request.getString("reasoning_effort"))
    }

    @Test
    fun deepSeekFlashLowKeepsLowEffort() {
        val request = JSONObject()
        ProviderReasoning.applyOpenAiCompatibleRequest(
            request,
            config(
                source = ProviderSourceTypes.DEEPSEEK,
                model = "deepseek-flash",
                effort = ReasoningEffort.LOW,
            ),
        )
        assertEquals("enabled", request.getJSONObject("thinking").getString("type"))
        assertEquals("low", request.getString("reasoning_effort"))
    }

    @Test
    fun kimiK3UsesTopLevelEffortWithoutThinkingObject() {
        val request = JSONObject()

        ProviderReasoning.applyOpenAiCompatibleRequest(
            request,
            config(
                source = ProviderSourceTypes.MOONSHOT,
                model = "kimi-k3",
                effort = ReasoningEffort.HIGH,
            ),
        )

        assertEquals("high", request.getString("reasoning_effort"))
        assertFalse(request.has("thinking"))
    }

    @Test
    fun qwenBudgetReservesAnswerTokensBelowCompletionLimit() {
        val request = JSONObject().put("max_completion_tokens", 20_000)

        ProviderReasoning.applyOpenAiCompatibleRequest(
            request,
            config(
                source = ProviderSourceTypes.BAILIAN,
                model = "qwen3.7-plus",
                effort = ReasoningEffort.HIGH,
            ),
        )

        assertTrue(request.getBoolean("enable_thinking"))
        assertEquals(17_500, request.getInt("thinking_budget"))
    }

    @Test
    fun qwen38NamedEffortClearsIncompatibleBudgetOverride() {
        val request = JSONObject().put("thinking_budget", 8192)
        ProviderReasoning.applyOpenAiCompatibleRequest(
            request,
            config(
                source = ProviderSourceTypes.BAILIAN,
                model = "qwen3.8-max",
                effort = ReasoningEffort.XHIGH,
            ),
        )
        assertEquals("xhigh", request.getString("reasoning_effort"))
        assertFalse(request.has("thinking_budget"))
    }

    @Test
    fun bailianNewModelsUseNamedEffort() {
        for ((model, effort, expected) in listOf(
            Triple("deepseek-v4.1-flash", ReasoningEffort.LOW, "low"),
            Triple("kimi-k3", ReasoningEffort.HIGH, "high"),
        )) {
            val request = JSONObject()
            ProviderReasoning.applyOpenAiCompatibleRequest(
                request,
                config(source = ProviderSourceTypes.BAILIAN, model = model, effort = effort),
            )
            assertEquals(expected, request.getString("reasoning_effort"))
        }
    }

    @Test
    fun siliconFlowMapsEveryNamedLevelToBudget() {
        val budgets = mapOf(
            ReasoningEffort.MINIMAL to 128,
            ReasoningEffort.LOW to 1_024,
            ReasoningEffort.MEDIUM to 4_096,
            ReasoningEffort.HIGH to 8_192,
            ReasoningEffort.XHIGH to 16_384,
            ReasoningEffort.MAX to 32_768,
        )

        budgets.forEach { (effort, budget) ->
            val request = JSONObject()
            ProviderReasoning.applyOpenAiCompatibleRequest(
                request,
                config(source = ProviderSourceTypes.SILICONFLOW, effort = effort),
            )
            assertEquals(budget, request.getInt("thinking_budget"))
        }
    }

    @Test
    fun mimoOffUsesDocumentedDisabledThinkingType() {
        val request = JSONObject()

        ProviderReasoning.applyOpenAiCompatibleRequest(
            request,
            config(
                source = ProviderSourceTypes.MIMO,
                model = "mimo-v2.6-pro",
                effort = ReasoningEffort.OFF,
            ),
        )

        assertEquals("disabled", request.getJSONObject("thinking").getString("type"))
    }

    @Test
    fun openRouterUsesNestedReasoningEffort() {
        val request = JSONObject().put("reasoning", JSONObject().put("exclude", true))

        ProviderReasoning.applyOpenAiCompatibleRequest(
            request,
            config(source = ProviderSourceTypes.OPENROUTER, effort = ReasoningEffort.LOW),
        )

        assertEquals("low", request.getJSONObject("reasoning").getString("effort"))
        assertTrue(request.getJSONObject("reasoning").getBoolean("exclude"))
    }

    @Test
    fun stepFunUsesOnlyVerifiedNamedLevels() {
        val request = JSONObject()

        ProviderReasoning.applyOpenAiCompatibleRequest(
            request,
            config(
                source = ProviderSourceTypes.STEPFUN,
                model = "step-3.5-flash-2603",
                effort = ReasoningEffort.LOW,
            ),
        )

        assertEquals("low", request.getString("reasoning_effort"))

        for (model in listOf("step-5-preview", "step-3.7-flash")) {
            val mediumRequest = JSONObject()
            ProviderReasoning.applyOpenAiCompatibleRequest(
                mediumRequest,
                config(
                    source = ProviderSourceTypes.STEPFUN,
                    model = model,
                    effort = ReasoningEffort.MEDIUM,
                ),
            )
            assertEquals("medium", mediumRequest.getString("reasoning_effort"))
        }
        // 两档方言的 Medium 就近映射到 Low，不抛异常。
        val twoTierMedium = JSONObject()
        ProviderReasoning.applyOpenAiCompatibleRequest(
            twoTierMedium,
            config(
                source = ProviderSourceTypes.STEPFUN,
                model = "step-3.5-flash-2603",
                effort = ReasoningEffort.MEDIUM,
            ),
        )
        assertEquals("low", twoTierMedium.getString("reasoning_effort"))
    }

    @Test
    fun defaultOnlyProvidersDoNotInventRequestFields() {
        listOf(ProviderSourceTypes.MINIMAX, ProviderSourceTypes.CUSTOM).forEach { source ->
            val request = JSONObject().put("metadata", "kept")

            ProviderReasoning.applyOpenAiCompatibleRequest(
                request,
                config(source = source, effort = ReasoningEffort.DEFAULT),
            )

            assertEquals(setOf("metadata"), request.keys().asSequence().toSet())
        }
    }

    @Test
    fun domesticResponsesProvidersLeaveDefaultCleanAndMapExplicitEfforts() {
        listOf(
            ProviderSourceTypes.VOLCENGINE,
            ProviderSourceTypes.ZHIPU,
            ProviderSourceTypes.HUNYUAN,
        ).forEach { source ->
            val defaultReq = JSONObject()
            ProviderReasoning.applyResponsesRequest(defaultReq, config(source = source, effort = ReasoningEffort.DEFAULT))
            assertEquals(0, defaultReq.length())

            val offReq = JSONObject()
            ProviderReasoning.applyResponsesRequest(offReq, config(source = source, effort = ReasoningEffort.OFF))
            assertEquals("disabled", offReq.getJSONObject("thinking").getString("type"))
            assertFalse(offReq.has("reasoning"))
        }

        val arkMedium = JSONObject()
        ProviderReasoning.applyResponsesRequest(
            arkMedium,
            config(source = ProviderSourceTypes.VOLCENGINE, model = "doubao-seed-evolving", effort = ReasoningEffort.MEDIUM),
        )
        assertEquals("enabled", arkMedium.getJSONObject("thinking").getString("type"))
        assertEquals("medium", arkMedium.getJSONObject("reasoning").getString("effort"))

        val zhipuHigh = JSONObject()
        ProviderReasoning.applyResponsesRequest(
            zhipuHigh,
            config(source = ProviderSourceTypes.ZHIPU, model = "glm-5.4", effort = ReasoningEffort.HIGH),
        )
        assertEquals("high", zhipuHigh.getJSONObject("reasoning").getString("effort"))
        assertFalse(zhipuHigh.getJSONObject("reasoning").has("summary"))
    }

    @Test
    fun domesticChatReasoningMatchesProviderConventions() {
        val arkLow = JSONObject()
        ProviderReasoning.applyOpenAiCompatibleRequest(
            arkLow,
            config(source = ProviderSourceTypes.VOLCENGINE, model = "doubao-seed-evolving", effort = ReasoningEffort.LOW),
        )
        assertEquals("enabled", arkLow.getJSONObject("thinking").getString("type"))
        assertEquals("low", arkLow.getString("reasoning_effort"))

        val zhipuMax = JSONObject()
        ProviderReasoning.applyOpenAiCompatibleRequest(
            zhipuMax,
            config(source = ProviderSourceTypes.ZHIPU, model = "glm-5.4", effort = ReasoningEffort.MAX),
        )
        assertEquals("enabled", zhipuMax.getJSONObject("thinking").getString("type"))
        assertFalse(zhipuMax.getJSONObject("thinking").getBoolean("clear_thinking"))
        assertEquals("max", zhipuMax.getString("reasoning_effort"))

        val hunyuanOff = JSONObject()
        ProviderReasoning.applyOpenAiCompatibleRequest(
            hunyuanOff,
            config(source = ProviderSourceTypes.HUNYUAN, model = "hy4-flash", effort = ReasoningEffort.OFF),
        )
        assertEquals("disabled", hunyuanOff.getJSONObject("thinking").getString("type"))
    }

    private fun config(
        source: String,
        effort: ReasoningEffort,
        model: String = "test-model",
    ) = AgentModelClient.ModelConfig(
        providerSourceType = source,
        baseUrl = "https://example.com/v1",
        apiKey = "key",
        model = model,
        systemPrompt = "system",
        thinkingEnabled = effort.enablesReasoning,
        reasoningEffort = effort,
        reasoningCapabilities = ModelReasoningCapabilities(
            supportedEfforts = ReasoningEffort.entries.filter {
                it != ReasoningEffort.OFF && it != ReasoningEffort.DEFAULT
            },
            canDisable = true,
        ),
    )
}
