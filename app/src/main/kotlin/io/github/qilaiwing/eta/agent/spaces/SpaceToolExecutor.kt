package io.github.qilaiwing.eta.agent.spaces

import android.content.Context
import io.github.qilaiwing.eta.agent.model.provider.AgentModelClient
import io.github.qilaiwing.eta.agent.runtime.AgentRunController
import io.github.qilaiwing.eta.core.AndroidAgentLogger
import io.github.qilaiwing.eta.core.safeLogType
import io.github.qilaiwing.eta.data.model.Space
import io.github.qilaiwing.eta.data.model.SpaceHtmlValidator
import io.github.qilaiwing.eta.data.model.SpaceIcon
import io.github.qilaiwing.eta.data.repository.SpaceRepository
import io.github.qilaiwing.eta.data.repository.SpaceRevisionConflictException
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject

/**
 * 执行 `space` 工具：创建/更新/列出/读取/删除/局部替换/历史/回滚空间。
 *
 * HTML 来源只有本工具（Agent 生成）与内置示例，界面不提供任意 HTML 导入入口；
 * delete 须 confirm=true 二次确认（C1），且描述层要求仅删用户明确要求或自建临时空间。
 * 所有写入走 [SpaceRepository] 统一入口（事务/revision/快照/时间语义在仓库收口）；
 * 响应统一带 revision/updated_at/content_updated_at/state_updated_at，
 * 供模型下次带 expected_revision 做乐观锁。聊天流只呈现普通工具行，
 * 不回传卡片负载；空间由用户在侧栏「空间」打开。
 *
 * validate（隐藏 WebView 自检）走宿主层 [SpaceWebValidator]：mock 桥、隔离 origin、
 * 不落库，工具层只做参数解析与报告映射（截图未做，见 validator 注释）。
 */
internal class SpaceToolExecutor(
    context: Context,
    private val conversationId: String?,
    private val runController: AgentRunController,
) {
    private val appContext = context.applicationContext

    fun execute(call: AgentModelClient.ToolCall): AgentModelClient.ToolResult {
        runController.throwIfCancelled()
        val arguments = when (val parsed = SpaceToolArgumentParser.parse(call.argumentsJson)) {
            is SpaceToolParseResult.Ok -> parsed.arguments
            is SpaceToolParseResult.Error -> return failure(parsed.code)
        }
        return try {
            runBlocking {
                when (arguments.action) {
                    SpaceToolCatalog.ACTION_CREATE -> create(arguments)
                    SpaceToolCatalog.ACTION_UPDATE -> update(arguments)
                    SpaceToolCatalog.ACTION_LIST -> list()
                    SpaceToolCatalog.ACTION_GET -> get(arguments)
                    SpaceToolCatalog.ACTION_DELETE -> delete(arguments)
                    SpaceToolCatalog.ACTION_PATCH_HTML -> patchHtml(arguments)
                    SpaceToolCatalog.ACTION_HISTORY -> history(arguments)
                    SpaceToolCatalog.ACTION_ROLLBACK -> rollback(arguments)
                    SpaceToolCatalog.ACTION_VALIDATE -> validate(arguments)
                    else -> failure("INVALID_ACTION")
                }
            }
        } catch (conflict: SpaceRevisionConflictException) {
            revisionConflict(conflict.latest)
        } catch (error: IllegalArgumentException) {
            failure(error.message ?: "SPACE_ERROR")
        } catch (throwable: Exception) {
            runController.throwIfCancelled()
            AndroidAgentLogger.warn("space tool failed: type=${throwable.safeLogType()}")
            failure("SPACE_ERROR")
        }
    }

    private suspend fun create(arguments: SpaceToolArguments): AgentModelClient.ToolResult {
        val title = arguments.title?.trim().orEmpty()
        if (title.isEmpty()) return failure("SPACE_TITLE_EMPTY")
        val html = arguments.html.orEmpty()
        if (html.isBlank()) return failure("SPACE_HTML_EMPTY")
        val space = SpaceRepository.create(
            context = appContext,
            title = title,
            icon = arguments.icon ?: SpaceIcon.WIDGET,
            html = html,
            stateJson = arguments.stateJson,
            sourceConversationId = conversationId,
        )
        return success(space)
    }

    private suspend fun update(arguments: SpaceToolArguments): AgentModelClient.ToolResult {
        val spaceId = arguments.spaceId ?: return failure("MISSING_SPACE_ID")
        if (arguments.title == null && arguments.icon == null &&
            arguments.html == null && arguments.stateJson == null &&
            arguments.statePatchJson == null
        ) {
            return failure("SPACE_UPDATE_EMPTY")
        }
        val space = SpaceRepository.update(
            context = appContext,
            spaceId = spaceId,
            title = arguments.title,
            icon = arguments.icon,
            html = arguments.html,
            stateJson = arguments.stateJson,
            statePatchJson = arguments.statePatchJson,
            expectedRevision = arguments.expectedRevision,
            sourceConversationId = conversationId,
        ) ?: return failure("SPACE_NOT_FOUND")
        return success(space)
    }

    private suspend fun list(): AgentModelClient.ToolResult {
        // Summary 投影（D2）：不查 html/state_json 大字段。
        val spaces = SpaceRepository.listSummaries(appContext)
        val existingSources = SpaceRepository.existingSourceConversationIds(
            appContext,
            spaces.map { it.sourceConversationId },
        )
        val items = JSONArray()
        spaces.forEach { space ->
            items.put(
                JSONObject()
                    .put("space_id", space.id)
                    .put("title", space.title)
                    .put("icon", space.icon.wireValue)
                    .put("revision", space.revision)
                    .put("created_at", space.createdAt)
                    .put("updated_at", space.updatedAt)
                    .put("content_updated_at", space.contentUpdatedAt)
                    .put("state_updated_at", space.stateUpdatedAt)
                    .put("last_opened_at", space.lastOpenedAt)
                    .put("source_conversation_id", space.sourceConversationId ?: JSONObject.NULL)
                    .put(
                        "source_conversation_exists",
                        space.sourceConversationId != null &&
                            space.sourceConversationId in existingSources,
                    ),
            )
        }
        val result = JSONObject()
            .put("ok", true)
            .put("count", spaces.size)
            .put("spaces", items)
            .toString()
        return AgentModelClient.ToolResult(content = result)
    }

    private suspend fun get(arguments: SpaceToolArguments): AgentModelClient.ToolResult {
        val spaceId = arguments.spaceId ?: return failure("MISSING_SPACE_ID")
        val space = SpaceRepository.get(appContext, spaceId)
            ?: return failure("SPACE_NOT_FOUND")
        val fullState = JSONObject(space.stateJson)
        val state = if (arguments.stateKeys == null) {
            fullState
        } else {
            JSONObject().also { picked ->
                arguments.stateKeys.forEach { key ->
                    if (fullState.has(key)) picked.put(key, fullState.get(key))
                }
            }
        }
        val result = JSONObject()
            .put("ok", true)
            .put("space_id", space.id)
            .put("title", space.title)
            .put("icon", space.icon.wireValue)
            .put("revision", space.revision)
            .put("state", state)
            .put("created_at", space.createdAt)
            .put("updated_at", space.updatedAt)
            .put("content_updated_at", space.contentUpdatedAt)
            .put("state_updated_at", space.stateUpdatedAt)
            .put("last_opened_at", space.lastOpenedAt)
            .put("source_conversation_id", space.sourceConversationId ?: JSONObject.NULL)
            .put(
                "source_conversation_exists",
                SpaceRepository.sourceConversationExists(appContext, space.sourceConversationId),
            )
        // include_html=false 时不回传 html 字段（C5 省上下文），默认 true 兼容旧行为。
        if (arguments.includeHtml) result.put("html", space.html)
        return AgentModelClient.ToolResult(content = result.toString())
    }

    private suspend fun delete(arguments: SpaceToolArguments): AgentModelClient.ToolResult {
        val spaceId = arguments.spaceId ?: return failure("MISSING_SPACE_ID")
        if (!arguments.confirm) return failure("SPACE_DELETE_CONFIRM_REQUIRED")
        val deleted = SpaceRepository.delete(appContext, spaceId)
        if (!deleted) return failure("SPACE_NOT_FOUND")
        // 同步清该空间 origin 的 DOM storage，避免同 id 重建后读到旧 localStorage。
        clearSpaceWebStorage(spaceId)
        val result = JSONObject()
            .put("ok", true)
            .put("space_id", spaceId)
            .put("deleted", true)
            .put("display_note", "空间已删除（含其历史版本）。")
            .toString()
        return AgentModelClient.ToolResult(content = result)
    }

    private suspend fun patchHtml(arguments: SpaceToolArguments): AgentModelClient.ToolResult {
        val spaceId = arguments.spaceId ?: return failure("MISSING_SPACE_ID")
        val oldText = arguments.oldText ?: return failure("SPACE_PATCH_TEXT_MISSING")
        val newText = arguments.newText ?: return failure("SPACE_PATCH_TEXT_MISSING")
        val space = SpaceRepository.patchHtml(
            context = appContext,
            spaceId = spaceId,
            oldText = oldText,
            newText = newText,
            expectedRevision = arguments.expectedRevision,
        ) ?: return failure("SPACE_NOT_FOUND")
        return success(space)
    }

    private suspend fun history(arguments: SpaceToolArguments): AgentModelClient.ToolResult {
        val spaceId = arguments.spaceId ?: return failure("MISSING_SPACE_ID")
        val revisions = SpaceRepository.history(appContext, spaceId)
            ?: return failure("SPACE_NOT_FOUND")
        val currentRevision = SpaceRepository.listSummaries(appContext)
            .firstOrNull { it.id == spaceId }?.revision
        val items = JSONArray()
        revisions.forEach { revision ->
            items.put(
                JSONObject()
                    .put("revision", revision.revision)
                    .put("title", revision.title)
                    .put("icon", revision.icon.wireValue)
                    .put("html_bytes", revision.htmlBytes)
                    .put("created_at", revision.createdAt),
            )
        }
        val result = JSONObject()
            .put("ok", true)
            .put("space_id", spaceId)
            .put("current_revision", currentRevision ?: JSONObject.NULL)
            .put("count", revisions.size)
            .put("revisions", items)
            .toString()
        return AgentModelClient.ToolResult(content = result)
    }

    private suspend fun rollback(arguments: SpaceToolArguments): AgentModelClient.ToolResult {
        val spaceId = arguments.spaceId ?: return failure("MISSING_SPACE_ID")
        val targetRevision = arguments.targetRevision
            ?: return failure("SPACE_TARGET_REVISION_MISSING")
        val space = SpaceRepository.rollback(
            context = appContext,
            spaceId = spaceId,
            targetRevision = targetRevision,
            expectedRevision = arguments.expectedRevision,
        ) ?: return failure("SPACE_NOT_FOUND")
        return success(space)
    }

    /**
     * 自检：传 html 检候选代码（state 可选作初始状态），或传 space_id 检已存空间
     * （用其 html/state）；两者都传时以 html 为准、space_id 仅标识。报告不落库。
     */
    private suspend fun validate(arguments: SpaceToolArguments): AgentModelClient.ToolResult {
        val stored = arguments.spaceId?.let { SpaceRepository.get(appContext, it) }
        if (arguments.spaceId != null && stored == null && arguments.html == null) {
            return failure("SPACE_NOT_FOUND")
        }
        val html = arguments.html ?: stored?.html ?: return failure("SPACE_HTML_EMPTY")
        SpaceHtmlValidator.validate(html)?.let { return failure(it) }
        val stateJson = arguments.stateJson ?: stored?.stateJson ?: "{}"
        val report = SpaceWebValidator.validate(appContext, html, stateJson)
        val consoleMessages = JSONArray()
        report.consoleMessages.forEach { entry ->
            consoleMessages.put(
                JSONObject()
                    .put("level", entry.level)
                    .put("message", entry.message)
                    .put("source", entry.source)
                    .put("line", entry.line),
            )
        }
        val result = JSONObject()
            .put("ok", report.ok)
            .put("action", "validate")
            .put("space_id", arguments.spaceId ?: JSONObject.NULL)
            .put("timed_out", report.timedOut)
            .put("load_error", report.loadError ?: JSONObject.NULL)
            .put("js_errors", JSONArray(report.jsErrors))
            .put("console_messages", consoleMessages)
            .put("js_dialogs", JSONArray(report.jsDialogs))
            .put(
                "dom_summary",
                report.domSummary?.let { dom ->
                    JSONObject()
                        .put("title", dom.title)
                        .put("visible_text", dom.visibleText)
                        .put("button_count", dom.buttonCount)
                        .put("link_count", dom.linkCount)
                        .put("input_count", dom.inputCount)
                        .put("app_child_count", dom.appChildCount)
                        .put("body_child_count", dom.bodyChildCount)
                } ?: JSONObject.NULL,
            )
            .put("resulting_state", JSONObject(report.resultingStateJson))
            .put(
                "display_note",
                if (report.ok) {
                    "自检通过：页面可加载且无 JS 错误。"
                } else {
                    "自检发现问题：请按 js_errors/console_messages/dom_summary 修复后重新 validate。"
                },
            )
        return AgentModelClient.ToolResult(content = result.toString())
    }

    private fun success(space: Space): AgentModelClient.ToolResult {
        val result = JSONObject()
            .put("ok", true)
            .put("space_id", space.id)
            .put("title", space.title)
            .put("icon", space.icon.wireValue)
            .put("revision", space.revision)
            .put("created_at", space.createdAt)
            .put("updated_at", space.updatedAt)
            .put("content_updated_at", space.contentUpdatedAt)
            .put("state_updated_at", space.stateUpdatedAt)
            .put("last_opened_at", space.lastOpenedAt)
            .put(
                "display_note",
                "空间已保存，用户可在侧栏「空间」中打开。" +
                    "不要在回复中粘贴 HTML 源码。",
            )
            .toString()
        return AgentModelClient.ToolResult(content = result)
    }

    /** 乐观锁冲突：附最新 revision/state/时间，供模型合并后带新 revision 重试。 */
    private fun revisionConflict(latest: Space): AgentModelClient.ToolResult {
        val result = JSONObject()
            .put("ok", false)
            .put("code", "REVISION_CONFLICT")
            .put(
                "message",
                "空间已被其它写入修改（当前 revision=${latest.revision}），" +
                    "请基于附带的最新 state 合并后，带 expected_revision=${latest.revision} 重试",
            )
            .put("space_id", latest.id)
            .put("revision", latest.revision)
            .put("state", JSONObject(latest.stateJson))
            .put("updated_at", latest.updatedAt)
            .put("content_updated_at", latest.contentUpdatedAt)
            .put("state_updated_at", latest.stateUpdatedAt)
            .toString()
        return AgentModelClient.ToolResult(content = result)
    }

    private fun failure(code: String): AgentModelClient.ToolResult {
        val message = when (code) {
            "INVALID_ARGUMENTS" -> "空间工具参数不是合法的 JSON 或参数类型不对"
            "INVALID_ACTION" ->
                "action 必须是 create/update/list/get/delete/patch_html/history/rollback/validate 之一"
            "MISSING_SPACE_ID" -> "缺少 space_id 参数"
            "INVALID_ICON" -> "icon 不在可选图标范围内"
            "SPACE_TITLE_EMPTY", "space_title_empty" -> "空间标题不能为空"
            "SPACE_HTML_EMPTY", "space_html_empty" -> "缺少 html 参数：空间需要自包含 HTML 文档"
            "space_html_too_large" -> "HTML 超过 512KB 上限，请精简页面"
            "SPACE_STATE_INVALID", "space_state_invalid" -> "state/state_patch 必须是 JSON 对象且合并后不超过 256KB"
            "SPACE_STATE_PATCH_CONFLICT", "space_state_patch_conflict" ->
                "state 与 state_patch 不能同时传，二选一"
            "space_limit_reached" -> "空间数量已达上限（200），请先 delete 不用的空间或让用户删除"
            "SPACE_NOT_FOUND" -> "找不到该空间（可能已被用户删除），请先 list 确认"
            "SPACE_UPDATE_EMPTY" -> "update 至少要传 title/icon/html/state/state_patch 之一"
            "SPACE_DELETE_CONFIRM_REQUIRED" ->
                "删除空间须传 confirm=true；仅在用户明确要求或清理自建临时空间时删除，不确定先问用户"
            "SPACE_PATCH_TEXT_MISSING" -> "patch_html 必须同时传 old_text 与 new_text"
            "space_patch_not_found" -> "old_text 在当前 html 中找不到，请先 get 确认原文（含空白）"
            "space_patch_not_unique" -> "old_text 在当前 html 中出现多次，请扩大片段使其唯一"
            "SPACE_TARGET_REVISION_MISSING" -> "rollback 必须传 target_revision（先 history 查看）"
            "space_revision_not_found" -> "该历史版本不存在（可能已被裁剪），请先 history 确认"
            else -> "空间操作失败"
        }
        val result = JSONObject()
            .put("ok", false)
            .put("code", code)
            .put("message", message)
            .toString()
        return AgentModelClient.ToolResult(content = result)
    }
}
