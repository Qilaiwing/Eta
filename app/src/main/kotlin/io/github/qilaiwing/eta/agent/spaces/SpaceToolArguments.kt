package io.github.qilaiwing.eta.agent.spaces

import io.github.qilaiwing.eta.data.model.SpaceIcon
import org.json.JSONObject

/**
 * `space` 工具参数解析：纯函数、无 Android 依赖，执行器与单测共用。
 * 解析失败返回稳定错误码，执行器映射为给模型的 message。
 */
internal data class SpaceToolArguments(
    val action: String,
    val spaceId: String? = null,
    val title: String? = null,
    val icon: SpaceIcon? = null,
    val html: String? = null,
    /** 原始状态 JSON 文本；null 表示未传（update 时保留原状态）。 */
    val stateJson: String? = null,
    /** JSON Merge Patch 文本（update 局部合并状态，与 [stateJson] 二选一）。 */
    val statePatchJson: String? = null,
    /** get 是否回传 html（默认 true 兼容旧行为；只读状态时传 false 省上下文）。 */
    val includeHtml: Boolean = true,
    /** get 只回传这些顶层 state 键；null 表示全量 state。 */
    val stateKeys: List<String>? = null,
    /** 乐观锁：update/patch_html/rollback 时校验当前 revision，不符报 REVISION_CONFLICT。 */
    val expectedRevision: Long? = null,
    /** patch_html 精确替换的旧/新文本；newText 可为空串（删除片段），null 表示未传。 */
    val oldText: String? = null,
    val newText: String? = null,
    /** rollback 目标历史 revision。 */
    val targetRevision: Long? = null,
    /** delete 二次确认：必须显式传 true 才真删（防模型误删用户长期数据）。 */
    val confirm: Boolean = false,
)

internal sealed interface SpaceToolParseResult {
    data class Ok(val arguments: SpaceToolArguments) : SpaceToolParseResult
    data class Error(val code: String) : SpaceToolParseResult
}

internal object SpaceToolArgumentParser {
    private val actions = setOf(
        SpaceToolCatalog.ACTION_CREATE,
        SpaceToolCatalog.ACTION_UPDATE,
        SpaceToolCatalog.ACTION_LIST,
        SpaceToolCatalog.ACTION_GET,
        SpaceToolCatalog.ACTION_DELETE,
        SpaceToolCatalog.ACTION_PATCH_HTML,
        SpaceToolCatalog.ACTION_HISTORY,
        SpaceToolCatalog.ACTION_ROLLBACK,
        SpaceToolCatalog.ACTION_VALIDATE,
    )

    fun parse(argumentsJson: String): SpaceToolParseResult {
        val args = runCatching { JSONObject(argumentsJson) }.getOrNull()
            ?: return SpaceToolParseResult.Error("INVALID_ARGUMENTS")
        val action = args.optString("action").trim().lowercase()
        if (action !in actions) {
            return SpaceToolParseResult.Error("INVALID_ACTION")
        }
        val spaceId = args.optString("space_id").trim().takeIf { it.isNotEmpty() }
        // validate 可只传 html 检候选代码，不强制 space_id（执行器再校验二选一）。
        if (action != SpaceToolCatalog.ACTION_CREATE &&
            action != SpaceToolCatalog.ACTION_LIST &&
            action != SpaceToolCatalog.ACTION_VALIDATE && spaceId == null
        ) {
            return SpaceToolParseResult.Error("MISSING_SPACE_ID")
        }
        // state/state_patch 必须是 JSON 对象；传了非对象（数组/字符串/数字）直接拒绝，
        // 避免静默丢状态；两者同传语义冲突也拒绝。
        val stateJson = when (val parsed = objectArg(args, "state")) {
            is ObjectArg.Absent -> null
            is ObjectArg.Invalid -> return SpaceToolParseResult.Error("SPACE_STATE_INVALID")
            is ObjectArg.Value -> parsed.json
        }
        val statePatchJson = when (val parsed = objectArg(args, "state_patch")) {
            is ObjectArg.Absent -> null
            is ObjectArg.Invalid -> return SpaceToolParseResult.Error("SPACE_STATE_INVALID")
            is ObjectArg.Value -> parsed.json
        }
        if (stateJson != null && statePatchJson != null) {
            return SpaceToolParseResult.Error("SPACE_STATE_PATCH_CONFLICT")
        }
        val iconRaw = args.optString("icon").trim()
        val icon = if (iconRaw.isEmpty()) {
            null
        } else {
            SpaceIcon.entries.firstOrNull { it.wireValue == iconRaw.lowercase() }
                ?: return SpaceToolParseResult.Error("INVALID_ICON")
        }
        val includeHtml = when (val parsed = booleanArg(args, "include_html")) {
            is BooleanArg.Absent -> true
            is BooleanArg.Invalid -> return SpaceToolParseResult.Error("INVALID_ARGUMENTS")
            is BooleanArg.Value -> parsed.value
        }
        val confirm = when (val parsed = booleanArg(args, "confirm")) {
            is BooleanArg.Absent -> false
            is BooleanArg.Invalid -> return SpaceToolParseResult.Error("INVALID_ARGUMENTS")
            is BooleanArg.Value -> parsed.value
        }
        var stateKeys: List<String>? = null
        if (args.has("state_keys") && !args.isNull("state_keys")) {
            val array = args.optJSONArray("state_keys")
                ?: return SpaceToolParseResult.Error("INVALID_ARGUMENTS")
            val keys = mutableListOf<String>()
            for (index in 0 until array.length()) {
                val key = array.opt(index) as? String
                    ?: return SpaceToolParseResult.Error("INVALID_ARGUMENTS")
                if (key.isNotEmpty()) keys += key
            }
            stateKeys = keys
        }
        val expectedRevision = when (val parsed = longArg(args, "expected_revision")) {
            is LongArg.Absent -> null
            is LongArg.Invalid -> return SpaceToolParseResult.Error("INVALID_ARGUMENTS")
            is LongArg.Value -> parsed.value
        }
        // rollback 目标版本：target_revision 为准，兼容 revision 别名。
        val targetRevision = when (val parsed = longArg(args, "target_revision")) {
            is LongArg.Absent -> when (val alias = longArg(args, "revision")) {
                is LongArg.Absent -> null
                is LongArg.Invalid -> return SpaceToolParseResult.Error("INVALID_ARGUMENTS")
                is LongArg.Value -> alias.value
            }
            is LongArg.Invalid -> return SpaceToolParseResult.Error("INVALID_ARGUMENTS")
            is LongArg.Value -> parsed.value
        }
        return SpaceToolParseResult.Ok(
            SpaceToolArguments(
                action = action,
                spaceId = spaceId,
                title = args.optString("title").takeIf { args.has("title") && !args.isNull("title") },
                icon = icon,
                html = args.optString("html").takeIf { args.has("html") && !args.isNull("html") },
                stateJson = stateJson,
                statePatchJson = statePatchJson,
                includeHtml = includeHtml,
                stateKeys = stateKeys,
                expectedRevision = expectedRevision,
                oldText = args.optString("old_text")
                    .takeIf { args.has("old_text") && !args.isNull("old_text") },
                newText = args.optString("new_text")
                    .takeIf { args.has("new_text") && !args.isNull("new_text") },
                targetRevision = targetRevision,
                confirm = confirm,
            ),
        )
    }

    private sealed interface ObjectArg {
        data object Absent : ObjectArg
        data object Invalid : ObjectArg
        data class Value(val json: String) : ObjectArg
    }

    private fun objectArg(args: JSONObject, name: String): ObjectArg {
        if (!args.has(name) || args.isNull(name)) return ObjectArg.Absent
        val value = args.optJSONObject(name) ?: return ObjectArg.Invalid
        return ObjectArg.Value(value.toString())
    }

    private sealed interface BooleanArg {
        data object Absent : BooleanArg
        data object Invalid : BooleanArg
        data class Value(val value: Boolean) : BooleanArg
    }

    /** 只接受真布尔值，不把字符串 "false" 之类静默强转。 */
    private fun booleanArg(args: JSONObject, name: String): BooleanArg {
        if (!args.has(name) || args.isNull(name)) return BooleanArg.Absent
        val value = args.opt(name) as? Boolean ?: return BooleanArg.Invalid
        return BooleanArg.Value(value)
    }

    private sealed interface LongArg {
        data object Absent : LongArg
        data object Invalid : LongArg
        data class Value(val value: Long) : LongArg
    }

    /** revision 必须是非负整数（JSON 数字且无小数部分）。 */
    private fun longArg(args: JSONObject, name: String): LongArg {
        if (!args.has(name) || args.isNull(name)) return LongArg.Absent
        val number = args.opt(name) as? Number ?: return LongArg.Invalid
        val value = number.toLong()
        if (value < 0L || number.toDouble() != value.toDouble()) return LongArg.Invalid
        return LongArg.Value(value)
    }
}
