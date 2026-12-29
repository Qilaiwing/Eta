package io.github.qilaiwing.eta.agent.model.provider

import io.github.qilaiwing.eta.data.model.ReasoningEffort
import kotlin.math.max
import org.json.JSONObject

/**
 * 基于 [ProtocolCompat] 声明式方言描述符的推理参数编码器。
 *
 * 本层不包含任何厂商名称分支，仅根据协议兼容描述将思考档位编码到目标 JSON 请求体。
 * 能力已在解析处与方言取交集；此处再做双保险：不兼容档位就近映射而非抛异常，
 * 能力未知时 Default 省略思考参数，只有明确 Off 才发送关闭参数。
 */
internal object ProviderReasoning {
    fun applyOpenAiCompatibleRequest(
        request: JSONObject,
        config: AgentModelClient.ModelConfig,
    ) {
        val effort = normalizedEffort(config)
        val compat = ProtocolCompat.openAiChat(config)
        if (effort == ReasoningEffort.DEFAULT) {
            if (config.reasoningCapabilities != null && compat.keepAllOnDefault && !request.has("thinking")) {
                request.put("thinking", JSONObject().put("type", "enabled").put("keep", "all"))
            }
            return
        }
        // 能力未知时显式档位无依据不发送（保留服务端默认）；明确 Off 仍发送关闭参数。
        if (effort.isExplicit && config.reasoningCapabilities == null &&
            !compat.supportsLegacyReasoningFallback
        ) {
            return
        }
        if (compat.clearIncompatibleBudgetField) {
            request.remove("thinking_budget")
        }
        when (compat.thinkingFormat) {
            OpenAiChatThinkingFormat.OPENAI_EFFORT -> {
                val wireValue = if (effort == ReasoningEffort.OFF) {
                    "none"
                } else {
                    mappedEffort(compat.effortMap, effort)?.wireValue ?: return
                }
                request.put("reasoning_effort", wireValue)
            }

            OpenAiChatThinkingFormat.OPENROUTER_OBJECT -> {
                val wireValue = if (effort == ReasoningEffort.OFF) {
                    "none"
                } else {
                    mappedEffort(compat.effortMap, effort)?.wireValue ?: return
                }
                val reasoning = request.optJSONObject("reasoning") ?: JSONObject()
                reasoning.put("effort", wireValue)
                request.put("reasoning", reasoning)
            }

            OpenAiChatThinkingFormat.THINKING_TOGGLE -> {
                if (effort == ReasoningEffort.OFF) {
                    applyThinkingToggle(request, enabled = false, keepAll = false)
                    request.remove("reasoning_effort")
                } else {
                    // 仅开关方言（映射表为空）只打开思考，不发明档位字段。
                    val mapped = mappedEffort(compat.effortMap, effort)
                    applyThinkingToggle(request, enabled = true, keepAll = compat.keepAllThinking)
                    if (mapped != null) {
                        request.put("reasoning_effort", mapped.wireValue)
                    } else {
                        request.remove("reasoning_effort")
                    }
                }
            }

            OpenAiChatThinkingFormat.ZHIPU_THINKING -> {
                if (effort == ReasoningEffort.OFF) {
                    applyThinkingToggle(request, enabled = false, keepAll = false)
                    request.remove("reasoning_effort")
                } else {
                    val mapped = mappedEffort(compat.effortMap, effort) ?: return
                    request.put(
                        "thinking",
                        JSONObject()
                            .put("type", "enabled")
                            .put("clear_thinking", false),
                    )
                    request.put("reasoning_effort", mapped.wireValue)
                }
            }

            OpenAiChatThinkingFormat.QWEN_BUDGET -> applyQwenBudget(request, config, effort)
            OpenAiChatThinkingFormat.SILICONFLOW_BUDGET -> applySiliconFlowBudget(request, config, effort)
            // 方言不支持思考参数（如强制思考模型）：显式档位与 Off 都省略，不抛异常。
            OpenAiChatThinkingFormat.UNSUPPORTED -> Unit
        }
    }

    fun applyResponsesRequest(
        request: JSONObject,
        config: AgentModelClient.ModelConfig,
    ) {
        val effort = normalizedEffort(config)
        // 能力未知保留 Default 并省略思考参数；明确 Off 仍发送关闭参数，
        // 显式档位无能力依据时同样省略（与 Chat 的未知处理一致）。
        if (config.reasoningCapabilities == null && effort != ReasoningEffort.OFF) return
        val compat = ProtocolCompat.openAiResponses(config)
        when (compat.thinkingFormat) {
            OpenAiResponsesThinkingFormat.OPENAI_REASONING -> request.put(
                "reasoning",
                JSONObject().apply {
                    if (effort == ReasoningEffort.OFF) {
                        put("effort", "none")
                    } else {
                        put("summary", "auto")
                        if (effort != ReasoningEffort.DEFAULT) {
                            mappedEffort(compat.effortMap, effort)?.let { put("effort", it.wireValue) }
                        }
                    }
                },
            )

            OpenAiResponsesThinkingFormat.THINKING_TOGGLE_AND_REASONING -> when (effort) {
                ReasoningEffort.DEFAULT -> return
                ReasoningEffort.OFF -> applyThinkingToggle(request, enabled = false, keepAll = false)
                else -> {
                    val mapped = mappedEffort(compat.effortMap, effort)
                    applyThinkingToggle(request, enabled = true, keepAll = false)
                    if (mapped != null) {
                        request.put("reasoning", JSONObject().put("effort", mapped.wireValue))
                    }
                }
            }

            OpenAiResponsesThinkingFormat.REASONING_WITHOUT_SUMMARY -> when (effort) {
                ReasoningEffort.DEFAULT -> return
                ReasoningEffort.OFF -> applyThinkingToggle(request, enabled = false, keepAll = false)
                else -> {
                    val mapped = mappedEffort(compat.effortMap, effort) ?: return
                    request.put("reasoning", JSONObject().put("effort", mapped.wireValue))
                }
            }

            OpenAiResponsesThinkingFormat.THINKING_TOGGLE_ONLY -> when (effort) {
                ReasoningEffort.DEFAULT -> return
                ReasoningEffort.OFF -> applyThinkingToggle(request, enabled = false, keepAll = false)
                else -> applyThinkingToggle(request, enabled = true, keepAll = false)
            }
        }
    }

    fun applyAnthropicRequest(
        request: JSONObject,
        config: AgentModelClient.ModelConfig,
    ) {
        val effort = normalizedEffort(config)
        if (effort == ReasoningEffort.DEFAULT) return
        if (effort == ReasoningEffort.OFF) {
            request.put("thinking", JSONObject().put("type", "disabled"))
            request.optJSONObject("output_config")?.let { outputConfig ->
                outputConfig.remove("effort")
                if (outputConfig.length() == 0) request.remove("output_config")
            }
            return
        }
        // Anthropic 不接受 Minimal，就近映射到 Low 而非抛异常。
        val mapped = effort.nearestExplicitIn(
            listOf(
                ReasoningEffort.LOW,
                ReasoningEffort.MEDIUM,
                ReasoningEffort.HIGH,
                ReasoningEffort.XHIGH,
                ReasoningEffort.MAX,
            ),
        ) ?: return
        val compat = ProtocolCompat.anthropic(config)
        val thinking = when (compat.thinkingMode) {
            AnthropicThinkingMode.ENABLED -> JSONObject().put("type", "enabled")
            AnthropicThinkingMode.ADAPTIVE -> JSONObject()
                .put("type", "adaptive")
                .apply {
                    if (compat.supportsThinkingDisplaySummarized) {
                        put("display", "summarized")
                    }
                }
        }
        request.put("thinking", thinking)
        val outputConfig = request.optJSONObject("output_config") ?: JSONObject()
        outputConfig.put("effort", mapped.wireValue)
        request.put("output_config", outputConfig)
        val minMaxTokens = if (mapped == ReasoningEffort.XHIGH || mapped == ReasoningEffort.MAX) {
            compat.largeReasoningMaxTokens
        } else {
            compat.reasoningMinMaxTokens
        }
        val targetFloor = compat.maxOutputTokensCeiling?.let { minMaxTokens.coerceAtMost(it) } ?: minMaxTokens
        request.put("max_tokens", max(request.optInt("max_tokens", 0), targetFloor))
    }

    private fun applyQwenBudget(
        request: JSONObject,
        config: AgentModelClient.ModelConfig,
        effort: ReasoningEffort,
    ) {
        if (effort == ReasoningEffort.OFF) {
            request.put("enable_thinking", false)
            request.remove("thinking_budget")
            return
        }
        // Minimal 就近映射到 Low 预算。
        val requestedBudget = when (effort) {
            ReasoningEffort.MINIMAL,
            ReasoningEffort.LOW -> 4_096
            ReasoningEffort.MEDIUM -> 16_384
            ReasoningEffort.HIGH -> 32_768
            ReasoningEffort.XHIGH -> 65_536
            ReasoningEffort.MAX -> config.reasoningCapabilities?.maxBudgetTokens ?: 65_536
            ReasoningEffort.OFF,
            ReasoningEffort.DEFAULT -> return
        }
        request.put("enable_thinking", true)
        request.put("thinking_budget", clampBudgetToCompletionLimit(request, requestedBudget))
    }

    private fun clampBudgetToCompletionLimit(request: JSONObject, requestedBudget: Int): Int {
        val completionLimit = when {
            request.has("max_completion_tokens") && !request.isNull("max_completion_tokens") ->
                request.optInt("max_completion_tokens", requestedBudget)
            request.has("max_tokens") && !request.isNull("max_tokens") ->
                request.optInt("max_tokens", requestedBudget)
            else -> return requestedBudget
        }
        if (completionLimit <= 0) return requestedBudget
        val answerReserve = max(2_048, completionLimit / 8)
        return requestedBudget.coerceAtMost((completionLimit - answerReserve).coerceAtLeast(1))
    }

    private fun applySiliconFlowBudget(
        request: JSONObject,
        config: AgentModelClient.ModelConfig,
        effort: ReasoningEffort,
    ) {
        if (effort == ReasoningEffort.OFF) {
            request.put("enable_thinking", false)
            request.remove("thinking_budget")
            return
        }
        val budget = when (effort) {
            ReasoningEffort.MINIMAL -> 128
            ReasoningEffort.LOW -> 1_024
            ReasoningEffort.MEDIUM -> 4_096
            ReasoningEffort.HIGH -> 8_192
            ReasoningEffort.XHIGH -> 16_384
            ReasoningEffort.MAX -> 32_768
            ReasoningEffort.OFF,
            ReasoningEffort.DEFAULT -> return
        }.coerceAtMost(config.reasoningCapabilities?.maxBudgetTokens ?: 32_768)
        if (config.reasoningCapabilities?.canDisable == true) {
            request.put("enable_thinking", true)
        }
        request.put("thinking_budget", budget)
    }

    /**
     * 方言映射表就近映射：映射表为 null 时放行原档位；为空时表示仅开关（返回 null）；
     * 非空时取最近可用键的映射值，不兼容档位不抛异常。
     */
    private fun mappedEffort(
        effortMap: Map<ReasoningEffort, ReasoningEffort>?,
        effort: ReasoningEffort,
    ): ReasoningEffort? {
        if (effortMap == null) return effort
        if (effortMap.isEmpty()) return null
        val key = effort.nearestExplicitIn(effortMap.keys) ?: return null
        return effortMap[key]
    }

    private fun applyThinkingToggle(
        request: JSONObject,
        enabled: Boolean,
        keepAll: Boolean,
    ) {
        val thinking = JSONObject().put("type", if (enabled) "enabled" else "disabled")
        if (enabled && keepAll) thinking.put("keep", "all")
        request.put("thinking", thinking)
    }

    /** 发送时归一化：期望档位投影到能力可选集（强制思考时 Off 投影为 Default），不抛异常。 */
    private fun normalizedEffort(config: AgentModelClient.ModelConfig): ReasoningEffort {
        val effort = config.effectiveReasoningEffort
        return config.reasoningCapabilities?.normalize(effort) ?: effort
    }
}
