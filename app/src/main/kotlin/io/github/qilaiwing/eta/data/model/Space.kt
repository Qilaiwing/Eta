package io.github.qilaiwing.eta.data.model

import androidx.compose.runtime.Immutable
import io.github.qilaiwing.eta.data.db.SpaceEntity
import io.github.qilaiwing.eta.data.db.SpaceRevisionSummaryRow
import io.github.qilaiwing.eta.data.db.SpaceSummaryRow
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject

/**
 * 「空间」：长期保存、可反复打开的专属小应用/页面（参照 Muse Spaces）。
 *
 * 一期内容类型只有 [SpaceContentType.HTML]：Agent 生成的自包含 HTML 文档，
 * 在沙箱 WebView 中渲染；页面通过 JS 桥 `EtaSpace.getState()/setState(json)`
 * 读写 [Space.stateJson]，状态随空间一起持久化在 Room 中，关掉再打开不丢。
 * 只有显式 setState 的 JSON 对象会持久化，DOM/输入/滚动不会自动保存（A3）。
 * HTML 与状态都只来自 Agent 工具调用或用户在界面上的确认操作，
 * 不接受外部链接/文件直接灌入（见 SpaceToolExecutor 与 SpaceDetailScreen 的沙箱策略）。
 *
 * [SpaceContentType] 目前是保留死字段（D5）：恒为 HTML、渲染端不读它，
 * 仅为将来可能的其它渲染器预留，工具层不暴露。
 */
internal enum class SpaceContentType(val wireValue: String) {
    HTML("html"),
    ;

    companion object {
        fun fromWire(raw: String?): SpaceContentType =
            entries.firstOrNull { it.wireValue == raw?.trim()?.lowercase() } ?: HTML
    }
}

/** 空间图标：封闭枚举，Agent 只能从中选，避免任意图标名落库后 UI 无映射。 */
internal enum class SpaceIcon(val wireValue: String) {
    WIDGET("widget"),
    GRID("grid"),
    TASKS("tasks"),
    CHART("chart"),
    NOTES("notes"),
    BOOKMARK("bookmark"),
    ROCKET("rocket"),
    PALETTE("palette"),
    MUSIC("music"),
    LAYERS("layers"),
    ;

    companion object {
        fun fromWire(raw: String?): SpaceIcon =
            entries.firstOrNull { it.wireValue == raw?.trim()?.lowercase() } ?: WIDGET
    }
}

/** 空间体积/数量上限：HTML 与状态都进 Room 单行，超限直接拒绝而非截断，避免半截页面。 */
internal object SpaceLimits {
    const val MAX_TITLE_LENGTH = 80
    const val MAX_HTML_BYTES = 512 * 1024
    const val MAX_STATE_BYTES = 256 * 1024
    const val MAX_SPACES = 200

    /** 每空间保留的 HTML 版本快照数（C4），超出在写入事务内裁掉最旧的。 */
    const val MAX_REVISIONS = 10
}

/**
 * 空间完整领域对象（含 html/stateJson 大字段，仅详情/工具 get 加载）。
 *
 * 时间/revision 语义（A7，DB v40）：
 * - [revision] 单调递增，任一内容/状态写入 +1（打开不算），乐观锁与快照标识；
 * - [contentUpdatedAt] 仅 title/icon/html 变更时刷新，[updatedAt] 为兼容字段恒与之同步；
 * - [stateUpdatedAt] 仅状态变更时刷新（setState 不再顶列表排序）；
 * - [lastOpenedAt] 打开时刷新，0 表示从未打开；列表按 max(lastOpenedAt, contentUpdatedAt) 排序。
 */
@Immutable
internal data class Space(
    val id: String,
    val title: String,
    val icon: SpaceIcon = SpaceIcon.WIDGET,
    val contentType: SpaceContentType = SpaceContentType.HTML,
    val html: String = "",
    val stateJson: String = SpaceStateCodec.EMPTY_STATE,
    val sourceConversationId: String? = null,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
    val revision: Long = 1L,
    val contentUpdatedAt: Long = 0L,
    val stateUpdatedAt: Long = 0L,
    val lastOpenedAt: Long = 0L,
) {
    fun toEntity(): SpaceEntity {
        // 旧代码只填 updatedAt 时以它兜底内容时间，保证两列恒同步。
        val contentAt = contentUpdatedAt.takeIf { it > 0L } ?: updatedAt
        return SpaceEntity(
            id = id,
            title = title,
            icon = icon.wireValue,
            contentType = contentType.wireValue,
            html = html,
            stateJson = stateJson,
            sourceConversationId = sourceConversationId?.takeIf { it.isNotBlank() },
            createdAt = createdAt,
            updatedAt = contentAt,
            revision = revision.coerceAtLeast(1L),
            contentUpdatedAt = contentAt,
            stateUpdatedAt = stateUpdatedAt,
            lastOpenedAt = lastOpenedAt,
        )
    }
}

internal fun SpaceEntity.toDomain(): Space = Space(
    id = id,
    title = title,
    icon = SpaceIcon.fromWire(icon),
    contentType = SpaceContentType.fromWire(contentType),
    html = html,
    stateJson = SpaceStateCodec.normalize(stateJson) ?: SpaceStateCodec.EMPTY_STATE,
    sourceConversationId = sourceConversationId?.takeIf { it.isNotBlank() },
    createdAt = createdAt,
    updatedAt = updatedAt,
    revision = revision.coerceAtLeast(1L),
    // v40 迁移已回填；仍兜底旧备份/手工行 content_updated_at=0 的情形。
    contentUpdatedAt = contentUpdatedAt.takeIf { it > 0L } ?: updatedAt,
    stateUpdatedAt = stateUpdatedAt,
    lastOpenedAt = lastOpenedAt,
)

/** 列表 Summary（D2）：不含 html/stateJson，列表 UI 与工具 list 共用。 */
@Immutable
internal data class SpaceSummary(
    val id: String,
    val title: String,
    val icon: SpaceIcon = SpaceIcon.WIDGET,
    val sourceConversationId: String? = null,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
    val revision: Long = 1L,
    val contentUpdatedAt: Long = 0L,
    val stateUpdatedAt: Long = 0L,
    val lastOpenedAt: Long = 0L,
) {
    /**
     * 兼容旧列表 UI 的 [Space] 形态：html/stateJson 为空占位，**不可**拿去渲染详情，
     * 详情必须走 SpaceRepository.observe/get 按 id 加载完整行。
     */
    fun toSpacePlaceholder(): Space = Space(
        id = id,
        title = title,
        icon = icon,
        sourceConversationId = sourceConversationId,
        createdAt = createdAt,
        updatedAt = updatedAt,
        revision = revision,
        contentUpdatedAt = contentUpdatedAt,
        stateUpdatedAt = stateUpdatedAt,
        lastOpenedAt = lastOpenedAt,
    )
}

internal fun SpaceSummaryRow.toDomain(): SpaceSummary = SpaceSummary(
    id = id,
    title = title,
    icon = SpaceIcon.fromWire(icon),
    sourceConversationId = sourceConversationId?.takeIf { it.isNotBlank() },
    createdAt = createdAt,
    updatedAt = updatedAt,
    revision = revision.coerceAtLeast(1L),
    contentUpdatedAt = contentUpdatedAt.takeIf { it > 0L } ?: updatedAt,
    stateUpdatedAt = stateUpdatedAt,
    lastOpenedAt = lastOpenedAt,
)

/** 历史版本元数据（工具 history）：不含 html 正文。 */
@Immutable
internal data class SpaceRevisionInfo(
    val spaceId: String,
    val revision: Long,
    val title: String,
    val icon: SpaceIcon,
    val createdAt: Long,
    val htmlBytes: Long,
)

internal fun SpaceRevisionSummaryRow.toDomain(): SpaceRevisionInfo = SpaceRevisionInfo(
    spaceId = spaceId,
    revision = revision,
    title = title,
    icon = SpaceIcon.fromWire(icon),
    createdAt = createdAt,
    htmlBytes = htmlBytes,
)

/**
 * 空间状态 JSON 的唯一校验/合并入口：状态必须是 JSON 对象（`{...}`），
 * 数组/标量/非法文本一律拒绝；规范化后以紧凑形式落库。
 * JS 桥、Agent 工具与仓库共用这一口径，避免三处校验漂移。
 */
internal object SpaceStateCodec {
    const val EMPTY_STATE = "{}"

    private val json = Json { ignoreUnknownKeys = true }

    /** 合法则返回紧凑规范化文本，否则 null。空文本视为 [EMPTY_STATE]。 */
    fun normalize(raw: String?): String? {
        val text = raw?.trim().orEmpty()
        if (text.isEmpty()) return EMPTY_STATE
        if (text.toByteArray(Charsets.UTF_8).size > SpaceLimits.MAX_STATE_BYTES) return null
        val element = runCatching { json.parseToJsonElement(text) }.getOrNull() ?: return null
        if (element !is JsonObject) return null
        return element.toString()
    }

    fun isValid(raw: String?): Boolean = normalize(raw) != null

    /**
     * JSON Merge Patch（RFC 7396，C5/A2）：对象递归合并、null 删键、
     * 数组与标量整体替换。入参须均为 JSON 对象文本；合并结果超限或入参非法返回 null。
     * 纯函数：仓库在事务内 read-merge-write 调用，避免多写者全量互踩。
     */
    fun mergePatch(baseJson: String?, patchJson: String?): String? {
        val base = parseObject(baseJson) ?: return null
        val patch = parseObject(patchJson) ?: return null
        val merged = mergeObjects(base, patch).toString()
        return merged.takeIf {
            it.toByteArray(Charsets.UTF_8).size <= SpaceLimits.MAX_STATE_BYTES
        }
    }

    private fun parseObject(raw: String?): JsonObject? {
        val text = raw?.trim().orEmpty()
        if (text.isEmpty()) return JsonObject(emptyMap())
        val element = runCatching { json.parseToJsonElement(text) }.getOrNull() ?: return null
        return element as? JsonObject
    }

    private fun mergeObjects(base: JsonObject, patch: JsonObject): JsonObject {
        val result = LinkedHashMap(base)
        for ((key, patchValue) in patch) {
            when {
                patchValue is JsonNull -> result.remove(key)
                patchValue is JsonObject -> {
                    val baseValue = result[key] as? JsonObject ?: JsonObject(emptyMap())
                    result[key] = mergeObjects(baseValue, patchValue)
                }
                // 数组/标量整体替换，不做逐元素合并（RFC 7396）。
                else -> result[key] = patchValue
            }
        }
        return JsonObject(result)
    }
}

/**
 * HTML 写入校验：只查非空与体积，不做内容过滤——页面脚本的权限边界由
 * 渲染端 WebView 沙箱统一收口（禁网络/文件/跨源，JS 桥最小权限），
 * 内容过滤既拦不住混淆写法，又会误伤合法页面。
 */
internal object SpaceHtmlValidator {
    /** 返回错误码（space_html_empty / space_html_too_large），合法返回 null。 */
    fun validate(html: String?): String? {
        val text = html.orEmpty()
        if (text.isBlank()) return "space_html_empty"
        if (text.toByteArray(Charsets.UTF_8).size > SpaceLimits.MAX_HTML_BYTES) {
            return "space_html_too_large"
        }
        return null
    }
}

/** 标题规范化：去空白、去控制字符、截断到上限；全空返回 null 由调用方报错。 */
internal fun normalizeSpaceTitle(raw: String?): String? {
    val cleaned = raw.orEmpty()
        .filterNot { it.isISOControl() }
        .trim()
        .take(SpaceLimits.MAX_TITLE_LENGTH)
        .trim()
    return cleaned.takeIf { it.isNotEmpty() }
}
