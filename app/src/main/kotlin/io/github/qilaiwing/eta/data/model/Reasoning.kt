package io.github.qilaiwing.eta.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder

@Serializable(with = ReasoningEffortSerializer::class)
enum class ReasoningEffort(
    val wireValue: String,
    val displayName: String,
    internal val rank: Int,
) {
    @SerialName("off")
    OFF("off", "Off", 0),

    @SerialName("default")
    DEFAULT("default", "Default", 1),

    @SerialName("minimal")
    MINIMAL("minimal", "Minimal", 2),

    @SerialName("low")
    LOW("low", "Low", 3),

    @SerialName("medium")
    MEDIUM("medium", "Medium", 4),

    @SerialName("high")
    HIGH("high", "High", 5),

    @SerialName("xhigh")
    XHIGH("xhigh", "XHigh", 6),

    @SerialName("max")
    MAX("max", "Max", 7),
    ;

    val enablesReasoning: Boolean
        get() = this != OFF

    /** 显式档位（非 Off、非 Default）才参与强度排序与就近映射。 */
    val isExplicit: Boolean
        get() = this != OFF && this != DEFAULT

    /**
     * 在可用显式档位中取就近值：优先不高于期望的最高档，无低档时取最低的可用高档。
     * Default 不参与排序，Minimal 因此不会落到 Default。
     */
    fun nearestExplicitIn(available: Collection<ReasoningEffort>): ReasoningEffort? {
        val explicit = available.filter { it.isExplicit }.distinct()
        if (explicit.isEmpty()) return null
        if (!isExplicit) return null
        return explicit.filter { it.rank <= rank }.maxByOrNull { it.rank }
            ?: explicit.minByOrNull { it.rank }
    }

    companion object {
        fun fromWireValue(value: String?): ReasoningEffort? {
            val normalized = value?.trim()?.lowercase().orEmpty()
            return entries.firstOrNull { it.wireValue == normalized }
                ?: when (normalized) {
                    "none" -> OFF
                    "x-high", "extra_high", "extra-high" -> XHIGH
                    else -> null
                }
        }

        fun fromLegacy(thinkingEnabled: Boolean): ReasoningEffort =
            if (thinkingEnabled) DEFAULT else OFF
    }
}

object ReasoningEffortSerializer : KSerializer<ReasoningEffort> {
    override val descriptor: SerialDescriptor =
        PrimitiveSerialDescriptor("ReasoningEffort", PrimitiveKind.STRING)

    override fun serialize(encoder: Encoder, value: ReasoningEffort) {
        encoder.encodeString(value.wireValue)
    }

    override fun deserialize(decoder: Decoder): ReasoningEffort =
        ReasoningEffort.fromWireValue(decoder.decodeString()) ?: ReasoningEffort.DEFAULT
}

@Serializable
data class ModelReasoningCapabilities(
    val supportedEfforts: List<ReasoningEffort> = emptyList(),
    val defaultEffort: ReasoningEffort? = null,
    val defaultEnabled: Boolean? = null,
    val mandatory: Boolean = false,
    val canDisable: Boolean = false,
    val supportsBudget: Boolean = false,
    val maxBudgetTokens: Int? = null,
    val supportsMaxTokens: Boolean? = null,
) {
    val selectableEfforts: List<ReasoningEffort>
        get() = buildList {
            if (canDisable && !mandatory) add(ReasoningEffort.OFF)
            add(ReasoningEffort.DEFAULT)
            supportedEfforts
                .asSequence()
                .filter { it != ReasoningEffort.OFF && it != ReasoningEffort.DEFAULT }
                .distinct()
                .sortedBy(ReasoningEffort::rank)
                .forEach(::add)
        }

    /**
     * 把期望档位投影到当前模型可发送的档位，不改写期望值本身。
     * 稀疏档位取最近可用显式档位（优先不高于期望者）；无显式档位时才回落 Default，
     * Off 在不可关闭时回落 Default（省略思考参数），不静默改成最低显式档。
     */
    fun normalize(requested: ReasoningEffort): ReasoningEffort {
        val selectable = selectableEfforts
        if (requested in selectable) return requested
        if (!requested.isExplicit) return ReasoningEffort.DEFAULT
        return requested.nearestExplicitIn(selectable) ?: ReasoningEffort.DEFAULT
    }

    /**
     * 与最终协议/方言可编码档位取交集：能力来源（override/远端/社区/目录）声明了
     * 编码器发不出的档位时在此过滤，使 UI 可选集与发送编码一致。
     * [ReasoningDialectLimits.explicitEfforts] 为 null 表示方言放行全部显式档位。
     */
    fun intersectProtocolEfforts(limits: ReasoningDialectLimits): ModelReasoningCapabilities {
        val allowed = limits.explicitEfforts
        val supported = supportedEfforts
            .filter { effort -> effort.isExplicit && (allowed == null || effort in allowed) }
            .distinct()
            .sortedBy(ReasoningEffort::rank)
        return copy(
            supportedEfforts = supported,
            defaultEffort = defaultEffort?.takeIf { it in supported },
            canDisable = canDisable && limits.canDisable && !mandatory,
        )
    }
}

/**
 * 最终协议/方言能编码的思考档位上限，由协议兼容层按协议与模型方言给出，
 * 能力解析处用它过滤 supportedEfforts，编码器再做就近映射兜底。
 */
data class ReasoningDialectLimits(
    /** 可编码的显式档位；null 表示放行全部显式档位，空集表示仅开关/仅 Default。 */
    val explicitEfforts: Set<ReasoningEffort>? = null,
    /** 方言是否能编码关闭思考；false 时 Off 投影为 Default（省略参数）。 */
    val canDisable: Boolean = true,
) {
    companion object {
        val ALL_EXPLICIT: Set<ReasoningEffort> = ReasoningEffort.entries.filter { it.isExplicit }.toSet()
    }
}
