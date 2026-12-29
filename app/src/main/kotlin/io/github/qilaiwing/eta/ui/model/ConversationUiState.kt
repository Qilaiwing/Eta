package io.github.qilaiwing.eta.ui.model

import androidx.compose.runtime.Immutable

@Immutable
data class ConversationPaneUiState(
    val conversations: List<ConversationSummaryUi>,
    val selectedConversationId: String?,
    val searchQuery: String,
    val projects: List<ProjectSummaryUi> = emptyList(),
    val activeProjectId: String? = null,
    /**
     * 是否有任一消息渠道处于启用态。仅启用时侧栏才把渠道会话置顶成「消息渠道」分组；
     * 未启用（从未开启/停用/退出登录/token 失效自动停用）时不显示该分组，
     * 存量渠道会话按普通会话回落置顶/项目/历史分组，不消失。
     * 已启用但暂无渠道会话时同样不占位，首条渠道会话到达后分组才出现。
     */
    val hasEnabledMessageChannel: Boolean = false,
    val proactiveDispatches: List<ProactiveDispatchUi> = emptyList(),
    val onOpenProactiveDispatch: (ProactiveDispatchUi) -> Unit = {},
    val onDismissProactiveDispatch: (String) -> Unit = {},
)

@Immutable
data class ProjectSummaryUi(
    val id: String,
    val name: String,
    val workingDirLabel: String? = null,
    val hasInstructions: Boolean = false,
    val conversationCount: Int = 0,
)

@Immutable
data class ConversationSummaryUi(
    val id: String,
    val title: String,
    val preview: String,
    val timeLabel: String,
    val updatedAtMillis: Long = 0L,
    val mode: ConversationModeUi,
    val isPinned: Boolean = false,
    val isActiveRun: Boolean = false,
    val runStatus: String? = null,
    val characterName: String? = null,
    val characterAvatarPath: String? = null,
    val projectId: String? = null,
    val projectName: String? = null,
    val channel: ConversationChannelUi? = null,
)

/** 消息渠道来源；非空且对应渠道已启用时侧栏置顶成组展示，不进入置顶/项目/历史分组。 */
@Immutable
enum class ConversationChannelUi {
    WeChat,
}

@Immutable
enum class ConversationModeUi {
    Chat,
    PhoneAgent,
    Terminal,
    Automation,
}
