package io.github.qilaiwing.eta.ui.components.chat

import io.github.qilaiwing.eta.agent.imagegen.ImageGenToolCatalog
import io.github.qilaiwing.eta.agent.manga.MangaToolCatalog
import io.github.qilaiwing.eta.agent.pixiv.PixivToolCatalog
import io.github.qilaiwing.eta.ui.model.AgentChatMessageUi
import io.github.qilaiwing.eta.ui.model.AgentMessageUi
import io.github.qilaiwing.eta.ui.model.ToolActivityMessageUi
import io.github.qilaiwing.eta.ui.model.UserMessageUi

/**
 * 独立结果卡工具：生图、禁漫、Pixiv 的卡片本身就是给用户看的结果
 * （含运行占位、登录/确认卡与失败卡），不是工作过程的一部分。
 * 空间工具不在此列：聊天流只呈现普通工具行，空间从侧栏打开。
 * 时间线分组排除与命令块抑制共用这一谓词，避免两处口径漂移。
 */
private val STANDALONE_RESULT_TOOL_NAMES = setOf(
    ImageGenToolCatalog.TOOL_NAME,
    MangaToolCatalog.TOOL_NAME,
    PixivToolCatalog.TOOL_NAME,
)

internal fun AgentChatMessageUi.isStandaloneResultTool(): Boolean =
    this is ToolActivityMessageUi && toolName in STANDALONE_RESULT_TOOL_NAMES

/**
 * 会话 UI 显示过滤：只影响展示，不修改持久化消息、模型上下文或推理配置。
 * 仅隐藏标记为不可见的用户消息与空正文助手消息（与上游一致，等待期无显式占位）；
 * 思考、工具摘要与工具活动始终保留并进入时间线投影。
 */
internal fun List<AgentChatMessageUi>.filterForChatDisplay(
    dropBlankAssistant: Boolean = true,
): List<AgentChatMessageUi> = filterNot { message ->
    (message is UserMessageUi && message.hiddenFromUi) ||
        (dropBlankAssistant && message is AgentMessageUi && message.content.isBlank())
}
