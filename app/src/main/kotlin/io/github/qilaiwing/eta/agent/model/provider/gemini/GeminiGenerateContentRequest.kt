package io.github.qilaiwing.eta.agent.model.provider.gemini

import io.github.qilaiwing.eta.agent.model.AgentMessage
import io.github.qilaiwing.eta.agent.model.AgentMessageTransforms
import io.github.qilaiwing.eta.agent.model.AgentToolDefinition
import io.github.qilaiwing.eta.agent.model.provider.AgentModelClient
import io.github.qilaiwing.eta.agent.model.provider.EndpointKind
import io.github.qilaiwing.eta.agent.model.provider.GeminiGenerateContentProtocolCompat
import io.github.qilaiwing.eta.agent.model.provider.ProtocolCompat
import io.github.qilaiwing.eta.agent.model.provider.ProviderRequestPurpose
import io.github.qilaiwing.eta.agent.model.provider.RequestBodyMerge
import io.github.qilaiwing.eta.data.model.ReasoningEffort
import io.github.qilaiwing.eta.data.provider.GeminiModelCapabilities
import org.json.JSONArray
import org.json.JSONObject

internal object GeminiGenerateContentRequest {
    private val protectedFields = setOf(
        "contents", "systemInstruction", "system_instruction", "tools", "toolConfig", "tool_config",
        "continuationToken", "continuation_token",
    )
    private val COMPACTION_EXTRA_BLOCKED_FIELDS = setOf("messages", "instructions", "system", "tool_choice")

    fun build(
        config: AgentModelClient.ModelConfig,
        messages: List<AgentMessage>,
        tools: List<AgentToolDefinition> = emptyList(),
        purpose: ProviderRequestPurpose = ProviderRequestPurpose.CHAT,
        toolResultImages: Map<String, List<AgentModelClient.ModelImage>> = emptyMap(),
    ): JSONObject {
        val compat = ProtocolCompat.geminiGenerateContent(config)
        val targetOrigin = ProtocolCompat.replayOrigin(EndpointKind.GEMINI_GENERATE_CONTENT, config)
        val normalized = AgentMessageTransforms.prepareForProvider(
            messages = messages,
            targetOrigin = targetOrigin,
            supportsImages = config.supportsImageInput,
            toolResultImages = toolResultImages,
        )
        val body = JSONObject()
        if (config.extraBodyJson.isNotBlank()) {
            val extra = JSONObject(config.extraBodyJson)
            for (key in extra.keys()) {
                if (key !in protectedFields && (purpose != ProviderRequestPurpose.COMPACTION || key !in COMPACTION_EXTRA_BLOCKED_FIELDS)) {
                    body.put(key, extra.get(key))
                }
            }
        }
        RequestBodyMerge.mergeCustomBody(
            body,
            config.customBody.filterNot {
                it.key in protectedFields || (purpose == ProviderRequestPurpose.COMPACTION && it.key in COMPACTION_EXTRA_BLOCKED_FIELDS)
            },
        )

        body.put(
            "contents",
            VertexContentHistory.contentsFromNormalized(normalized, EndpointKind.GEMINI_GENERATE_CONTENT),
        )

        val system = normalized.filterIsInstance<AgentMessage.System>()
            .mapNotNull { it.content.takeIf(String::isNotBlank) }
            .joinToString("\n\n")
        if (system.isNotBlank()) {
            body.put(
                "systemInstruction",
                JSONObject().put("parts", JSONArray().put(JSONObject().put("text", system))),
            )
        }

        val declarations = JSONArray()
        for (tool in tools) {
            val projected = GeminiToolSchema.project(tool.parametersObject()).apply { remove("\$schema") }
            declarations.put(
                JSONObject()
                    .put("name", tool.name)
                    .put("description", tool.description)
                    .put("parametersJsonSchema", projected),
            )
        }
        if (declarations.length() > 0) {
            body.put("tools", JSONArray().put(JSONObject().put("functionDeclarations", declarations)))
        }
        if (purpose == ProviderRequestPurpose.COMPACTION && declarations.length() > 0) {
            body.put(
                "toolConfig",
                JSONObject().put(
                    "functionCallingConfig",
                    JSONObject().put("mode", "NONE"),
                ),
            )
        }

        val generation = body.optJSONObject("generationConfig")
            ?: body.optJSONObject("generation_config")?.also { body.remove("generation_config") }
            ?: JSONObject()
        generation.remove("thinkingConfig")
        generation.remove("thinking_config")
        if (!compat.supportsTemperature) {
            body.remove("temperature")
            generation.remove("temperature")
        }
        if (!generation.has("maxOutputTokens") && !generation.has("max_output_tokens")) {
            val estimatedChars = system.length +
                body.optJSONArray("contents")?.toString().orEmpty().length +
                declarations.toString().length
            ProtocolCompat.resolveMaxOutputTokens(
                requestedMaxTokens = config.knownMaxOutputTokens,
                contextWindow = config.knownContextWindow,
                estimatedInputChars = estimatedChars,
            )?.let { maxOut ->
                generation.put("maxOutputTokens", maxOut)
            }
        }
        buildThinkingConfig(config, compat)?.let { thinking ->
            generation.put("thinkingConfig", thinking)
        }
        if (generation.length() > 0) {
            body.put("generationConfig", generation)
        }
        return body
    }

    private fun buildThinkingConfig(
        config: AgentModelClient.ModelConfig,
        compat: GeminiGenerateContentProtocolCompat,
    ): JSONObject? {
        val capabilities = config.reasoningCapabilities
        // 能力未知保留 Default 并省略思考参数；无能力依据的显式档位同样省略，
        // 只有能力明确可关闭时 Off 才写 thinkingBudget=0。
        if (capabilities == null) return null
        // 发送时归一化到可选集：Max 已在能力层投影到 XHigh/High，强制思考时 Off 投影为 Default。
        val effort = capabilities.normalize(config.effectiveReasoningEffort)
        if (effort == ReasoningEffort.OFF) {
            return JSONObject().put("thinkingBudget", 0)
        }
        if (effort == ReasoningEffort.DEFAULT) {
            return JSONObject().put("includeThoughts", true)
        }
        if (compat.usesDiscreteThinkingLevel) {
            // 双保险：能力层已过滤 Max，此处再就近映射到 XHigh，不抛异常。
            val mapped = effort.nearestExplicitIn(GeminiModelCapabilities.configurableEfforts)
                ?: return JSONObject().put("includeThoughts", true)
            return JSONObject()
                .put("includeThoughts", true)
                .put("thinkingLevel", mapped.wireValue.uppercase())
        }
        val thinking = JSONObject().put("includeThoughts", true)
        // 无预算依据时不写 thinkingBudget（更不写负数），保留服务端默认预算。
        resolveThinkingBudget(config.model, effort, capabilities.maxBudgetTokens)?.let { budget ->
            thinking.put("thinkingBudget", budget)
        }
        return thinking
    }

    private fun resolveThinkingBudget(
        rawModel: String,
        effort: ReasoningEffort,
        maxBudgetTokens: Int?,
    ): Int? {
        val model = GeminiModelCapabilities.normalize(rawModel)
        val rawBudget = when {
            "2.5-pro" in model -> when (effort) {
                ReasoningEffort.MINIMAL -> 128
                ReasoningEffort.LOW -> 2_048
                ReasoningEffort.MEDIUM -> 8_192
                ReasoningEffort.HIGH,
                ReasoningEffort.XHIGH,
                ReasoningEffort.MAX -> 32_768
                else -> -1
            }
            "2.5-flash-lite" in model -> when (effort) {
                ReasoningEffort.MINIMAL -> 512
                ReasoningEffort.LOW -> 2_048
                ReasoningEffort.MEDIUM -> 8_192
                ReasoningEffort.HIGH,
                ReasoningEffort.XHIGH,
                ReasoningEffort.MAX -> 24_576
                else -> -1
            }
            "2.5-flash" in model -> when (effort) {
                ReasoningEffort.MINIMAL -> 128
                ReasoningEffort.LOW -> 2_048
                ReasoningEffort.MEDIUM -> 8_192
                ReasoningEffort.HIGH,
                ReasoningEffort.XHIGH,
                ReasoningEffort.MAX -> 24_576
                else -> -1
            }
            maxBudgetTokens != null && maxBudgetTokens > 0 -> when (effort) {
                ReasoningEffort.MINIMAL -> 512
                ReasoningEffort.LOW -> 2_048
                ReasoningEffort.MEDIUM -> 8_192
                ReasoningEffort.HIGH -> 16_384
                ReasoningEffort.XHIGH,
                ReasoningEffort.MAX -> maxBudgetTokens
                else -> -1
            }
            else -> -1
        }
        if (rawBudget <= 0) return null
        return if (maxBudgetTokens != null && maxBudgetTokens > 0) {
            rawBudget.coerceAtMost(maxBudgetTokens)
        } else {
            rawBudget
        }
    }
}
