package io.github.qilaiwing.eta.data.provider

import io.github.qilaiwing.eta.data.model.ModelReasoningCapabilities
import io.github.qilaiwing.eta.data.model.Model
import io.github.qilaiwing.eta.data.model.ReasoningDialectLimits
import io.github.qilaiwing.eta.data.model.ReasoningEffort

/** 仅明确确认的模型启用原生能力，不能由 generateContent 目录能力推断工具混用。 */
internal object GeminiModelCapabilities {
    private data class Capabilities(
        val reasoning: ModelReasoningCapabilities,
        val hostedSearch: Boolean,
    )

    private val lowToHigh = listOf(ReasoningEffort.LOW, ReasoningEffort.MEDIUM, ReasoningEffort.HIGH)
    private val lowToXHigh = lowToHigh + ReasoningEffort.XHIGH
    private val minimalToHigh = listOf(ReasoningEffort.MINIMAL) + lowToHigh
    private val minimalToXHigh = minimalToHigh + ReasoningEffort.XHIGH
    private val validModelId = Regex("[a-z0-9][a-z0-9._-]*")
    // 仅旧代 Gemini 1.x / 2.x（如 2.5）使用 thinkingBudget，新一代及未来新命名模型默认使用离散 thinkingLevel。
    private val budgetModelId = Regex("""gemini-(?:1(?:\.\d+)?|2(?:\.\d+)?)\b""")

    /** 离散 thinkingLevel 与预算制 thinkingBudget 的分界（上游 888f1fa 反转为预算白名单）。 */
    fun usesDiscreteThinkingLevel(modelId: String): Boolean =
        !budgetModelId.containsMatchIn(normalize(modelId))

    /** GenerateContent 下可否关闭思考：预算制模型可写 thinkingBudget=0，Gemma 4 亦可，离散档位 Gemini 不可。 */
    fun canDisableGenerateContent(modelId: String): Boolean {
        val id = normalize(modelId)
        return !usesDiscreteThinkingLevel(id) || "gemma" in id
    }

    val configurableEfforts: List<ReasoningEffort> = minimalToXHigh
    private val knownModels = mapOf(
        "gemini-helium" to capabilities(minimalToXHigh, ReasoningEffort.HIGH, hostedSearch = true),
        "gemini-4-neon" to capabilities(lowToXHigh, ReasoningEffort.HIGH, hostedSearch = true),
        "gemini-4-hydrogen" to capabilities(lowToXHigh, ReasoningEffort.HIGH, hostedSearch = true),
        "gemini-4-carbon" to capabilities(lowToHigh, ReasoningEffort.MEDIUM, hostedSearch = true),
        "gemini-4-argon" to capabilities(lowToHigh, ReasoningEffort.MEDIUM, hostedSearch = true),
        "gemini-3.8-flash" to capabilities(lowToHigh, ReasoningEffort.MEDIUM, hostedSearch = true),
        "gemini-3.6-flash" to capabilities(minimalToHigh, ReasoningEffort.MEDIUM, hostedSearch = true),
        "gemini-3.5-flash-lite" to capabilities(minimalToHigh, ReasoningEffort.MINIMAL, hostedSearch = true),
        "gemini-3.1-pro-preview" to capabilities(lowToHigh, ReasoningEffort.HIGH, hostedSearch = true),
        "gemini-3-flash-preview" to capabilities(minimalToHigh, ReasoningEffort.HIGH, hostedSearch = true),
        "gemini-3-pro-preview" to capabilities(
            listOf(ReasoningEffort.LOW, ReasoningEffort.HIGH), ReasoningEffort.HIGH, hostedSearch = true,
        ),
    )

    fun reasoningCapabilities(modelId: String): ModelReasoningCapabilities? = knownModels[normalize(modelId)]?.reasoning

    /** Interactions 协议只能编码 Minimal..XHigh 且不能关闭思考，override/远端能力先取交集。 */
    fun resolveReasoning(model: Model): ModelReasoningCapabilities {
        val resolved = when (model.reasoningOverride) {
            false -> ModelReasoningCapabilities()
            true -> model.reasoningCapabilitiesOverride ?: ModelReasoningCapabilities()
            null -> if (model.reasoning == false) ModelReasoningCapabilities() else {
                model.reasoningCapabilities ?: requestReasoningCapabilities(model.modelId)
            }
        }
        return resolved.intersectProtocolEfforts(
            ReasoningDialectLimits(
                explicitEfforts = configurableEfforts.toSet(),
                canDisable = false,
            ),
        )
    }

    /** 标准 `generateContent` 同时兼容带档位的 Gemini 3/4、预算制的 Gemini 2.5 以及无思考模型。 */
    fun resolveGenerateContentReasoning(model: Model): ModelReasoningCapabilities? {
        if (model.effectiveReasoning == false) return null
        // Max 在能力层投影到 XHigh/High；离散档位模型不能关闭思考。
        val limits = ReasoningDialectLimits(
            explicitEfforts = configurableEfforts.toSet(),
            canDisable = canDisableGenerateContent(model.modelId),
        )
        model.effectiveReasoningCapabilities?.let { return it.intersectProtocolEfforts(limits) }
        val id = normalize(model.modelId)
        knownModels[id]?.reasoning?.let { return it.intersectProtocolEfforts(limits) }
        return when {
            "2.5-pro" in id -> ModelReasoningCapabilities(
                supportedEfforts = minimalToHigh,
                defaultEnabled = true,
                mandatory = true,
                supportsBudget = true,
                maxBudgetTokens = 32_768,
            )
            "2.5-flash" in id -> ModelReasoningCapabilities(
                supportedEfforts = minimalToHigh,
                defaultEnabled = true,
                canDisable = true,
                supportsBudget = true,
                maxBudgetTokens = 24_576,
            )
            "gemma-4" in id || "gemma4" in id -> ModelReasoningCapabilities(
                defaultEnabled = true,
                canDisable = true,
            )
            model.effectiveReasoning == true -> ModelReasoningCapabilities(
                defaultEnabled = true,
                mandatory = true,
            )
            else -> null
        }?.intersectProtocolEfforts(limits)
    }

    // 未知模型只使用服务端默认值；不据此推断支持思考或必须思考。
    fun requestReasoningCapabilities(modelId: String): ModelReasoningCapabilities =
        reasoningCapabilities(modelId) ?: ModelReasoningCapabilities()

    fun supportsHostedSearch(modelId: String): Boolean = knownModels[normalize(modelId)]?.hostedSearch == true

    fun isValidModelId(modelId: String): Boolean = validModelId.matches(normalize(modelId))

    fun normalize(modelId: String): String = modelId.trim().lowercase()
        .removePrefix("publishers/google/models/").removePrefix("models/")

    private fun capabilities(
        efforts: List<ReasoningEffort>,
        default: ReasoningEffort,
        hostedSearch: Boolean = false,
    ) = Capabilities(
        reasoning = ModelReasoningCapabilities(
            supportedEfforts = efforts,
            defaultEffort = default,
            defaultEnabled = true,
            mandatory = true,
        ),
        hostedSearch = hostedSearch,
    )
}
