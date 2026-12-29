package io.github.qilaiwing.eta.ui.components.chat
import io.github.qilaiwing.eta.ui.coui.EtaIconSizes
import io.github.qilaiwing.eta.ui.coui.EtaIcons

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.fastCoerceIn
import io.github.qilaiwing.eta.R
import io.github.qilaiwing.eta.agent.browser.AgentBrowserSession
import io.github.qilaiwing.eta.agent.browser.BrowserSessionSnapshot
import io.github.qilaiwing.eta.agent.tasklist.AgentTaskListToolCatalog
import io.github.qilaiwing.eta.agent.userform.PendingInputBroker
import io.github.qilaiwing.eta.agent.userform.UserFormLiveState
import io.github.qilaiwing.eta.agent.tasklist.TaskListSnapshot
import io.github.qilaiwing.eta.ui.components.browser.BrowserCompanionPane
import io.github.qilaiwing.eta.ui.components.browser.ChatBrowserDockStage
import io.github.qilaiwing.eta.ui.layout.DockedConversationPaneMinWidth
import io.github.qilaiwing.eta.ui.layout.rememberWindowWidthDp
import io.github.qilaiwing.eta.data.repository.ConversationBranchBoundary
import io.github.qilaiwing.eta.ui.state.AgentConversationRevisionReducer
import io.github.qilaiwing.eta.ui.layout.MaxChatContentWidth
import io.github.qilaiwing.eta.ui.layout.horizontalCutoutPadding
import com.itos.coui.backdrop.CouiBackdrop
import com.itos.coui.backdrop.couiBackdrop
import com.itos.coui.backdrop.rememberCouiBackdrop
import com.itos.coui.layout.rememberCouiImeInsets
import com.itos.coui.scroll.couiVerticalScroll
import io.github.qilaiwing.eta.ui.markdown.StreamingMarkdownStateCache
import io.github.qilaiwing.eta.ui.markdown.rich.DocumentRevisionStore
import io.github.qilaiwing.eta.ui.markdown.rich.InteractiveFormStateStore
import io.github.qilaiwing.eta.ui.markdown.rich.LocalRichMarkdownHost
import io.github.qilaiwing.eta.ui.markdown.rich.RichMarkdownInteractionHost
import io.github.qilaiwing.eta.ui.model.AgentChatMessageUi
import io.github.qilaiwing.eta.ui.model.AgentContextUsageUi
import io.github.qilaiwing.eta.ui.model.AgentMessageUi
import io.github.qilaiwing.eta.ui.model.AgentModelPickerUiState
import io.github.qilaiwing.eta.ui.model.ConversationHistoryLoadState
import io.github.qilaiwing.eta.ui.model.LiveTurnUsageUi
import io.github.qilaiwing.eta.ui.model.MessageEditUiState
import io.github.qilaiwing.eta.ui.model.PendingFileReferenceUi
import io.github.qilaiwing.eta.ui.model.PendingImageUi
import io.github.qilaiwing.eta.ui.model.ProactiveConversationLeadUi
import io.github.qilaiwing.eta.ui.components.chat.composer.ComposerOverflowDockLayout
import io.github.qilaiwing.eta.ui.components.chat.composer.ComposerPopupOverlay
import io.github.qilaiwing.eta.ui.model.ComposerCallbacks
import io.github.qilaiwing.eta.ui.model.ComposerUiState
import io.github.qilaiwing.eta.ui.model.ProactiveDispatchUi
import io.github.qilaiwing.eta.ui.model.ProactiveHomeCallbacks
import io.github.qilaiwing.eta.ui.model.QueuedMessageUi
import io.github.qilaiwing.eta.ui.model.QuietDeskFocusOverviewUi
import io.github.qilaiwing.eta.ui.model.SessionStatsPrefixState
import io.github.qilaiwing.eta.ui.model.SystemNoticeCode
import io.github.qilaiwing.eta.ui.model.SystemNoticeMessageUi
import io.github.qilaiwing.eta.ui.model.ThinkingMessageUi
import io.github.qilaiwing.eta.ui.model.ToolActivityMessageUi
import io.github.qilaiwing.eta.ui.model.ToolSummaryMessageUi
import io.github.qilaiwing.eta.ui.model.UserMessageUi
import io.github.qilaiwing.eta.ui.model.branchMessageOutline
import io.github.qilaiwing.eta.ui.model.latestContextUsage
import io.github.qilaiwing.eta.ui.components.SpeechAutoReadAloud
import io.github.qilaiwing.eta.ui.components.SpeechPlaybackHost
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import io.github.qilaiwing.eta.ui.coui.EtaIcon
import io.github.qilaiwing.eta.ui.coui.EtaIconButton
import io.github.qilaiwing.eta.ui.coui.EtaText
import io.github.qilaiwing.eta.ui.coui.EtaTheme
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.roundToInt
import io.github.qilaiwing.eta.ui.components.CharacterAvatar
import io.github.qilaiwing.eta.ui.components.EtaMascotLogo
import io.github.qilaiwing.eta.ui.components.LocalAgentBrowserSession
import io.github.qilaiwing.eta.ui.components.LocalRoleplayChat
import io.github.qilaiwing.eta.ui.components.color
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

/**
 * 聊天主体：消息流 + 底部输入框。
 *
 * AI 对话使用正向时间线：第一条消息从对话区顶部开始，后续回复顺序向下追加。
 * 空 assistant 占位不参与布局，避免刚发送时出现一个无内容消息节点。
 */
@Composable
@OptIn(ExperimentalLayoutApi::class)
internal fun AgentChatBody(
    messages: List<AgentChatMessageUi>,
    modelPickerState: AgentModelPickerUiState,
    isCompacting: Boolean,
    isBranching: Boolean,
    focusUserFormRequestId: String? = null,
    input: String,
    isStreaming: Boolean,
    pendingImages: List<PendingImageUi>,
    pendingFileReferences: List<PendingFileReferenceUi>,
    queuedMessages: List<QueuedMessageUi> = emptyList(),
    inputSyncVersion: Int = 0,
    focusInputOnSync: Boolean = true,
    messageEdit: MessageEditUiState?,
    onCompactContext: () -> Unit,
    canCompactContext: Boolean,
    onModelSelected: (String) -> Unit,
    onSubmit: (String) -> Unit,
    onInterruptAndSubmit: (String) -> Unit = onSubmit,
    onSteerQueuedMessage: (String) -> Unit = {},
    onRecallQueuedMessage: (String, String) -> Unit = { _, _ -> },
    onRemoveQueuedMessage: (String) -> Unit = {},
    onUserFormResolved: (UserFormLiveState) -> Unit = {},
    onUserFormFocusHandled: () -> Unit = {},
    onStop: () -> Unit,
    onAttachImage: (String) -> Unit,
    onRemoveImage: (String) -> Unit,
    onAttachFiles: (List<String>) -> Unit,
    onAttachFolder: (String) -> Unit,
    onAttachFilePath: (String) -> Unit,
    onRemoveFileReference: (String) -> Unit,
    onEditMessage: (String) -> Unit,
    onCancelMessageEdit: () -> Unit,
    onDeleteMessage: (String) -> Unit,
    onRegenerateMessage: (String) -> Unit,
    onBranchMessage: (String) -> Unit,
    onSelectReplyCandidate: (String, Int) -> Unit,
    onSuggestionClick: (String) -> Unit,
    onRunTraceClick: () -> Unit,
    onOpenBrowser: () -> Unit,
    onBrowserCompanionVisibilityChanged: (Boolean) -> Unit = {},
    hasEarlierMessages: Boolean = false,
    messageStartIndex: Int = 0,
    earlierStatsPrefix: SessionStatsPrefixState = SessionStatsPrefixState.Empty,
    liveTurnUsage: LiveTurnUsageUi? = null,
    historyLoadState: ConversationHistoryLoadState = ConversationHistoryLoadState.Idle,
    onLoadEarlierMessages: () -> Unit = {},
    onHistoryViewportChanged: (Boolean) -> Unit = {},
    proactiveLead: ProactiveConversationLeadUi? = null,
    quietDeskDispatches: List<ProactiveDispatchUi> = emptyList(),
    focusOverview: QuietDeskFocusOverviewUi = QuietDeskFocusOverviewUi(),
    proactiveCallbacks: ProactiveHomeCallbacks = ProactiveHomeCallbacks.Empty,
    isDrawerOpen: Boolean = false,
    topInset: Dp = 0.dp,
    emptyContent: (@Composable (Modifier) -> Unit)? = null,
    inputPlaceholderOverride: String? = null,
    composerState: ComposerUiState = ComposerUiState(),
    composerCallbacks: ComposerCallbacks = ComposerCallbacks.Empty,
    modifier: Modifier = Modifier,
) {
    val conversationMessages = remember(
        messages,
        messageEdit?.targetMessageId,
        messageEdit?.preserveFollowingMessages,
    ) {
        AgentConversationRevisionReducer.visibleMessagesForEdit(
            messages = messages,
            targetMessageId = messageEdit?.takeUnless { it.preserveFollowingMessages }?.targetMessageId,
        )
    }
    val visibleMessages = remember(conversationMessages) {
        conversationMessages.filterForChatDisplay()
    }
    // 候选表单答案排队时保持隐藏：底层队列继续按顺序投递，输入栏队列条不展示合成“我已回复”消息。
    val visibleQueuedMessages = remember(queuedMessages) {
        queuedMessages.filterNot { it.hiddenFromUi }
    }
    val activeTaskSnapshot = remember(visibleMessages, isStreaming) {
        if (!isStreaming) null else extractCurrentTurnTaskListSnapshot(visibleMessages)
    }
    // 仅当前选中会话、且没有正在运行的 run 时，才把待填写候选表单浮到底部输入栏上方；
    // 运行中/思考中不打断模型，已提交/取消后立即消失。表单是交互入口，始终浮层展示。
    val userFormMessages = remember(conversationMessages) {
        conversationMessages.filterNot { it is UserMessageUi && it.hiddenFromUi }
    }
    val activeUserFormMessage = rememberActiveUserFormMessage(
        messages = userFormMessages,
        isStreaming = isStreaming,
    )
    val startsAtTopForProactive = proactiveLead != null &&
        !isStreaming &&
        !hasEarlierMessages &&
        visibleMessages.none { it is UserMessageUi }
    val initialScrollIndex = remember {
        if (startsAtTopForProactive) {
            0
        } else {
            visibleMessages.toTimelineEntries().size +
                (if (hasEarlierMessages) 1 else 0) +
                (if (proactiveLead != null) 1 else 0)
        }
    }
    val scrollState = rememberLazyListState(initialFirstVisibleItemIndex = initialScrollIndex)
    val keyboard = LocalSoftwareKeyboardController.current
    val density = LocalDensity.current
    // 只需布尔：derivedStateOf 使键盘动画逐帧变化时仅在显隐翻转时重组本层。
    val imeInsets = WindowInsets.ime
    val isKeyboardVisible by remember(density, imeInsets) {
        derivedStateOf { imeInsets.getBottom(density) > 0 }
    }
    val browserSession = LocalAgentBrowserSession.current
    val browserSnapshot = browserSession?.snapshots?.collectAsStateWithLifecycle()?.value
        ?: BrowserSessionSnapshot()
    val windowWidthDp = rememberWindowWidthDp()
    val isCompanionSupported = windowWidthDp >= DockedConversationPaneMinWidth
    var companionDismissed by rememberSaveable(browserSession.hashCode()) { mutableStateOf(false) }
    var companionHadStreaming by remember(browserSession) { mutableStateOf(isStreaming) }
    var companionActiveInTurn by remember(browserSession) { mutableStateOf(browserSnapshot.isAgentActive) }
    LaunchedEffect(isStreaming) {
        if (isStreaming) {
            companionActiveInTurn = browserSnapshot.isAgentActive || browserSnapshot.needsUserAttention
        }
    }
    LaunchedEffect(browserSnapshot.isAgentActive, browserSnapshot.needsUserAttention) {
        if (browserSnapshot.isAgentActive || browserSnapshot.needsUserAttention) {
            companionActiveInTurn = true
            companionDismissed = false
        }
    }
    LaunchedEffect(
        isCompanionSupported,
        isStreaming,
        browserSnapshot.available,
        browserSnapshot.isUserControlling,
        browserSnapshot.needsUserAttention,
    ) {
        if (!isCompanionSupported || browserSession == null) return@LaunchedEffect
        if (isStreaming) {
            companionHadStreaming = true
            return@LaunchedEffect
        }
        if (!companionHadStreaming || !browserSnapshot.available) return@LaunchedEffect
        if (browserSnapshot.isUserControlling || browserSnapshot.needsUserAttention) {
            browserSession.setIdlePaused(false)
            companionHadStreaming = false
            return@LaunchedEffect
        }
        if (companionActiveInTurn) {
            delay(1_100L)
        }
        companionDismissed = true
        companionHadStreaming = false
        companionActiveInTurn = false
        delay(280L)
        browserSession.setIdlePaused(true)
        delay(90_000L)
        browserSession.releaseIdlePageAsync()
    }
    val showCompanionPane = isCompanionSupported &&
        browserSession != null &&
        browserSnapshot.available &&
        !companionDismissed &&
        (companionActiveInTurn || browserSnapshot.isAgentActive || browserSnapshot.isUserControlling || browserSnapshot.needsUserAttention)
    LaunchedEffect(showCompanionPane) {
        onBrowserCompanionVisibilityChanged(showCompanionPane)
    }
    val contextUsage = remember(messages, earlierStatsPrefix, liveTurnUsage, modelPickerState.selectedModel) {
        latestContextUsage(
            messages = messages,
            selectedModel = modelPickerState.selectedModel,
            earlierStatsPrefix = earlierStatsPrefix,
            liveTurnUsage = liveTurnUsage,
        )
    }
    val currentBrowserMessageId = remember(
        visibleMessages,
        browserSnapshot.available,
        browserSnapshot.lastAgentRunId,
        browserSnapshot.lastAgentToolCallId,
    ) {
        val runId = browserSnapshot.lastAgentRunId
        val toolCallId = browserSnapshot.lastAgentToolCallId
        if (!browserSnapshot.available || runId == null || toolCallId == null) {
            null
        } else {
            visibleMessages.lastOrNull { message ->
                message is ToolActivityMessageUi &&
                    message.toolName == "browser_use" &&
                    message.id.startsWith("$runId-tool-") &&
                    message.id.endsWith("-$toolCallId")
            }?.id
        }
    }
    var sentFromKeyboard by remember { mutableStateOf(false) }
    var keepBottomAnchored by rememberSaveable { mutableStateOf(!startsAtTopForProactive) }
    var localDraftText by remember { mutableStateOf<String?>(null) }
    var localDraftVersion by remember { mutableIntStateOf(0) }
    LaunchedEffect(inputSyncVersion) {
        localDraftText = null
    }
    val documentRevisionStore = remember { DocumentRevisionStore() }
    val interactiveFormStateStore = remember { InteractiveFormStateStore() }
    val richMarkdownHost = remember(documentRevisionStore, interactiveFormStateStore, onSubmit) {
        RichMarkdownInteractionHost(
            onSendPrompt = { prompt ->
                localDraftText = null
                sentFromKeyboard = true
                keepBottomAnchored = true
                onSubmit(prompt)
            },
            onFillInput = { draft ->
                localDraftText = draft
                localDraftVersion += 1
            },
            revisionStore = documentRevisionStore,
            formStateStore = interactiveFormStateStore,
        )
    }

    LaunchedEffect(isStreaming) {
        if (isStreaming && sentFromKeyboard) {
            keyboard?.hide()
            sentFromKeyboard = false
        }
    }

    LaunchedEffect(isDrawerOpen) {
        if (isDrawerOpen) {
            keyboard?.hide()
        }
    }

    SpeechPlaybackHost {
        SpeechAutoReadAloud(messages = messages, isStreaming = isStreaming)
        CompositionLocalProvider(LocalRichMarkdownHost provides richMarkdownHost) {
            Row(modifier = modifier.fillMaxSize()) {
                AgentChatScaffold(
                    visibleMessages = visibleMessages,
                    activeTaskSnapshot = activeTaskSnapshot,
                    activeUserFormMessage = activeUserFormMessage,
                    focusUserFormRequestId = focusUserFormRequestId,
                    hasMessages = visibleMessages.isNotEmpty() || hasEarlierMessages,
                    scrollState = scrollState,
                    input = localDraftText ?: input,
                    modelPickerState = modelPickerState,
                    isCompacting = isCompacting,
                    isBranching = isBranching,
                    isDrawerOpen = isDrawerOpen,
                    contextUsage = contextUsage,
                    isStreaming = isStreaming,
                    pendingImages = pendingImages,
                    pendingFileReferences = pendingFileReferences,
                    queuedMessages = visibleQueuedMessages,
                    inputSyncVersion = inputSyncVersion + localDraftVersion,
                    focusInputOnSync = if (localDraftText != null) true else focusInputOnSync,
                    messageEdit = messageEdit,
                    showEmptyDeskContent = !isKeyboardVisible,
                    keepBottomAnchored = keepBottomAnchored,
                    onBottomAnchorChanged = { keepBottomAnchored = it },
                    onSubmit = { text ->
                        localDraftText = null
                        sentFromKeyboard = true
                        // 发送即重新锚定底部：用户从历史上方直接发送时，同帧内 isStreaming 与
                        // 新消息一起到位，立即回到底部并恢复后续的流式平滑跟底。
                        keepBottomAnchored = true
                        onSubmit(text)
                    },
                    onInterruptAndSubmit = { text ->
                        localDraftText = null
                        sentFromKeyboard = true
                        keepBottomAnchored = true
                        onInterruptAndSubmit(text)
                    },
                    onSteerQueuedMessage = { id ->
                        keepBottomAnchored = true
                        onSteerQueuedMessage(id)
                    },
                    onRecallQueuedMessage = onRecallQueuedMessage,
                    onRemoveQueuedMessage = onRemoveQueuedMessage,
                    onUserFormResolved = onUserFormResolved,
                    onUserFormFocusHandled = onUserFormFocusHandled,
                    onCompactContext = onCompactContext,
                    canCompactContext = canCompactContext,
                    onModelSelected = onModelSelected,
                    onStop = onStop,
                    onAttachImage = onAttachImage,
                    onRemoveImage = onRemoveImage,
                    onAttachFiles = onAttachFiles,
                    onAttachFolder = onAttachFolder,
                    onAttachFilePath = onAttachFilePath,
                    onRemoveFileReference = onRemoveFileReference,
                    onEditMessage = onEditMessage,
                    onCancelMessageEdit = onCancelMessageEdit,
                    onDeleteMessage = onDeleteMessage,
                    onRegenerateMessage = onRegenerateMessage,
                    onBranchMessage = onBranchMessage,
                    onSelectReplyCandidate = onSelectReplyCandidate,
                    onSuggestionClick = onSuggestionClick,
                    onRunTraceClick = onRunTraceClick,
                    onOpenBrowser = {
                        if (isCompanionSupported && browserSession != null && browserSnapshot.available && companionDismissed) {
                            companionDismissed = false
                        } else {
                            onOpenBrowser()
                        }
                    },
                    browserSession = browserSession,
                    browserSnapshot = browserSnapshot,
                    isKeyboardVisible = isKeyboardVisible,
                    suppressedByCompanionPane = showCompanionPane,
                    currentBrowserMessageId = currentBrowserMessageId,
                    hasEarlierMessages = hasEarlierMessages,
                    messageStartIndex = messageStartIndex,
                    historyLoadState = historyLoadState,
                    onLoadEarlierMessages = onLoadEarlierMessages,
                    onHistoryViewportChanged = onHistoryViewportChanged,
                    proactiveLead = proactiveLead,
                    quietDeskDispatches = quietDeskDispatches,
                    focusOverview = focusOverview,
                    proactiveCallbacks = proactiveCallbacks,
                    topInset = topInset,
                    emptyContent = emptyContent,
                    inputPlaceholderOverride = inputPlaceholderOverride,
                    composerState = composerState,
                    composerCallbacks = composerCallbacks,
                    modifier = Modifier.weight(1f),
                )
                if (isCompanionSupported && browserSession != null) {
                    val companionWidth = (windowWidthDp * 0.44f).coerceIn(380.dp, 540.dp)
                    AnimatedVisibility(
                        visible = showCompanionPane,
                        enter = fadeIn(tween(180)) + expandHorizontally(
                            animationSpec = spring(dampingRatio = 0.86f, stiffness = 380f),
                            expandFrom = Alignment.End,
                        ),
                        exit = fadeOut(tween(140)) + shrinkHorizontally(
                            animationSpec = spring(dampingRatio = 0.92f, stiffness = 460f),
                            shrinkTowards = Alignment.End,
                        ),
                    ) {
                        BrowserCompanionPane(
                            session = browserSession,
                            snapshot = browserSnapshot,
                            topInset = topInset,
                            onOpenFullBrowser = onOpenBrowser,
                            onDismiss = {
                                browserSession.setInlineUserControl(false)
                                companionDismissed = true
                                if (!isStreaming && !browserSnapshot.isAgentActive) {
                                    browserSession.releaseIdlePageAsync()
                                }
                            },
                            modifier = Modifier.width(companionWidth),
                        )
                    }
                }
            }
        }
    }
}

@Composable
@OptIn(ExperimentalLayoutApi::class)
private fun AgentChatScaffold(
    visibleMessages: List<AgentChatMessageUi>,
    activeTaskSnapshot: TaskListSnapshot? = null,
    activeUserFormMessage: ToolActivityMessageUi? = null,
    focusUserFormRequestId: String? = null,
    hasMessages: Boolean,
    scrollState: LazyListState,
    input: String,
    modelPickerState: AgentModelPickerUiState,
    isCompacting: Boolean,
    isBranching: Boolean,
    isDrawerOpen: Boolean,
    contextUsage: AgentContextUsageUi,
    isStreaming: Boolean,
    pendingImages: List<PendingImageUi>,
    pendingFileReferences: List<PendingFileReferenceUi>,
    queuedMessages: List<QueuedMessageUi>,
    inputSyncVersion: Int,
    focusInputOnSync: Boolean,
    messageEdit: MessageEditUiState?,
    showEmptyDeskContent: Boolean,
    keepBottomAnchored: Boolean,
    onBottomAnchorChanged: (Boolean) -> Unit,
    onSubmit: (String) -> Unit,
    onInterruptAndSubmit: (String) -> Unit,
    onSteerQueuedMessage: (String) -> Unit,
    onRecallQueuedMessage: (String, String) -> Unit,
    onRemoveQueuedMessage: (String) -> Unit,
    onUserFormResolved: (UserFormLiveState) -> Unit = {},
    onUserFormFocusHandled: () -> Unit = {},
    onCompactContext: () -> Unit,
    canCompactContext: Boolean,
    onModelSelected: (String) -> Unit,
    onStop: () -> Unit,
    onAttachImage: (String) -> Unit,
    onRemoveImage: (String) -> Unit,
    onAttachFiles: (List<String>) -> Unit,
    onAttachFolder: (String) -> Unit,
    onAttachFilePath: (String) -> Unit,
    onRemoveFileReference: (String) -> Unit,
    onEditMessage: (String) -> Unit,
    onCancelMessageEdit: () -> Unit,
    onDeleteMessage: (String) -> Unit,
    onRegenerateMessage: (String) -> Unit,
    onBranchMessage: (String) -> Unit,
    onSelectReplyCandidate: (String, Int) -> Unit,
    onSuggestionClick: (String) -> Unit,
    onRunTraceClick: () -> Unit,
    onOpenBrowser: () -> Unit,
    browserSession: AgentBrowserSession?,
    browserSnapshot: BrowserSessionSnapshot,
    isKeyboardVisible: Boolean,
    suppressedByCompanionPane: Boolean,
    currentBrowserMessageId: String?,
    hasEarlierMessages: Boolean,
    messageStartIndex: Int,
    historyLoadState: ConversationHistoryLoadState,
    onLoadEarlierMessages: () -> Unit,
    onHistoryViewportChanged: (Boolean) -> Unit,
    proactiveLead: ProactiveConversationLeadUi?,
    quietDeskDispatches: List<ProactiveDispatchUi>,
    focusOverview: QuietDeskFocusOverviewUi,
    proactiveCallbacks: ProactiveHomeCallbacks,
    topInset: Dp,
    emptyContent: (@Composable (Modifier) -> Unit)? = null,
    inputPlaceholderOverride: String? = null,
    composerState: ComposerUiState = ComposerUiState(),
    composerCallbacks: ComposerCallbacks = ComposerCallbacks.Empty,
    modifier: Modifier = Modifier,
) {
    // COUI demo 宿主交互：输入焦点/甲板边界追踪（输入栏回写），供点外清焦点与编辑保底。
    val inputFocusTracker = remember { ChatInputFocusTracker() }
    val inputFocused = inputFocusTracker.focused
    val scaffoldFocusManager = LocalFocusManager.current
    val scaffoldKeyboard = LocalSoftwareKeyboardController.current
    var stageOriginInWindow by remember { mutableStateOf(Offset.Zero) }
    val latestStageOrigin by rememberUpdatedState(stageOriginInWindow)
    // 补全面板打开时点其条目不应清焦点（面板在甲板边界之外）；面板在场期间整段豁免，
    // 面板关闭后的下一次点外再清，与 demo 无面板时的行为一致。
    val latestComposerPopupVisible by rememberUpdatedState(composerState.isPopupVisible)
    var bottomBarHeightPx by remember { mutableIntStateOf(0) }
    // 补全面板停靠锚点高度（由 BottomBar 按甲板几何上报，见 AgentChatBottomBar）。
    var composerAnchorHeightPx by remember { mutableIntStateOf(0) }
    val bottomPadding = with(LocalDensity.current) { bottomBarHeightPx.toDp() }
    // 聊天正文作为 COUI 输入栏的独立背景源：正文与输入栏是兄弟节点，输入栏采样它但不在源子树内。
    val chatBackdrop = rememberCouiBackdrop()
    // 与 COUI Demo 宿主一致：页面视口消费 IME 占位，底栏与正文随键盘动画整体抬升，避免 imePadding 双重避让。
    val couiImeInsets = rememberCouiImeInsets()
    val appliedImeInsets = if (isDrawerOpen) WindowInsets(0, 0, 0, 0) else couiImeInsets
    // 补全面板与聊天舞台同窗停靠：stage 内消费 IME（与 COUI Demo 宿主一致），dock 在全屏
    // 坐标系读取 IME 把面板停在输入甲板上方，不改变底栏测量高度（消息流不重排），面板位于
    // chatBackdrop 捕获边界之外避免自采样。导航栏已含在甲板高度内，bottomBarInsets 传零避免重复扣除。
    Box(
        modifier = modifier.fillMaxSize()
            .onGloballyPositioned { coordinates ->
                if (coordinates.isAttached) {
                    stageOriginInWindow = coordinates.positionInWindow()
                }
            }
            // 点输入框外清焦点收键盘（COUI demo 同款）：Initial pass 只观察 DOWN、不消费，
            // 事件继续传给消息/按钮/滚动；仅输入聚焦且落点在甲板边界外时触发。
            .pointerInput(inputFocusTracker, scaffoldFocusManager, scaffoldKeyboard) {
                awaitEachGesture {
                    val down = awaitFirstDown(
                        requireUnconsumed = false,
                        pass = PointerEventPass.Initial,
                    )
                    if (!latestComposerPopupVisible &&
                        shouldDismissChatInputOnOutsideDown(
                            focused = inputFocusTracker.focused,
                            downInWindow = latestStageOrigin + down.position,
                            inputBoundsInWindow = inputFocusTracker.boundsInWindow,
                        )
                    ) {
                        scaffoldFocusManager.clearFocus()
                        scaffoldKeyboard?.hide()
                    }
                }
            },
    ) {
        ComposerOverflowDockLayout(
            imeAvoidanceEnabled = !isDrawerOpen,
            bottomBarInsets = WindowInsets(0, 0, 0, 0),
            anchorHeightPx = { composerAnchorHeightPx },
            topSafeInset = topInset,
            bottomBarExtraPadding = 0.dp,
            horizontalPadding = ChatInputAboveCapsuleHorizontalPadding,
            stageContent = {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .windowInsetsPadding(appliedImeInsets),
                ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .couiBackdrop(chatBackdrop)
                        .background(EtaTheme.colors.surface),
                ) {
                    val showingMessages = hasMessages
                    val scaffoldDensity = LocalDensity.current
                    val exitDriftPx = with(scaffoldDensity) { 20.dp.roundToPx() }
                    val enterDriftPx = with(scaffoldDensity) { 24.dp.roundToPx() }
                    val emptyEnterDriftPx = with(scaffoldDensity) { 10.dp.roundToPx() }
                    AnimatedContent(
                        targetState = showingMessages,
                        transitionSpec = {
                            if (targetState) {
                                // 空态 -> 首条对话：徽标与问候柔和上抬淡出，首条消息自下轻盈上浮承接。
                                (fadeIn(
                                    animationSpec = tween(
                                        durationMillis = 280,
                                        delayMillis = 60,
                                        easing = EmptyChatContentEnterEasing,
                                    ),
                                ) + slideInVertically(
                                    animationSpec = tween(
                                        durationMillis = 300,
                                        delayMillis = 60,
                                        easing = EmptyChatContentEnterEasing,
                                    ),
                                    initialOffsetY = { enterDriftPx },
                                )).togetherWith(
                                    fadeOut(
                                        animationSpec = tween(
                                            durationMillis = 220,
                                            easing = FastOutLinearInEasing,
                                        ),
                                    ) + slideOutVertically(
                                        animationSpec = tween(
                                            durationMillis = 240,
                                            easing = FastOutLinearInEasing,
                                        ),
                                        targetOffsetY = { -exitDriftPx },
                                    ) + scaleOut(
                                        animationSpec = tween(
                                            durationMillis = 240,
                                            easing = FastOutLinearInEasing,
                                        ),
                                        targetScale = 0.94f,
                                    ),
                                ).using(SizeTransform(clip = false))
                            } else {
                                // 对话 -> 空态（新建对话）：消息轻淡退场，徽标与问候柔缓浮现。
                                (fadeIn(
                                    animationSpec = tween(
                                        durationMillis = 260,
                                        delayMillis = 40,
                                        easing = EmptyChatContentEnterEasing,
                                    ),
                                ) + slideInVertically(
                                    animationSpec = tween(
                                        durationMillis = 280,
                                        delayMillis = 40,
                                        easing = EmptyChatContentEnterEasing,
                                    ),
                                    initialOffsetY = { emptyEnterDriftPx },
                                ) + scaleIn(
                                    animationSpec = tween(
                                        durationMillis = 280,
                                        delayMillis = 40,
                                        easing = EmptyChatContentEnterEasing,
                                    ),
                                    initialScale = 0.95f,
                                )).togetherWith(
                                    fadeOut(
                                        animationSpec = tween(
                                            durationMillis = 160,
                                            easing = FastOutLinearInEasing,
                                        ),
                                    ),
                                ).using(SizeTransform(clip = false))
                            }
                        },
                        label = "empty_to_chat_transition",
                        modifier = Modifier.fillMaxSize(),
                    ) { showingMessagesContent ->
                    if (!showingMessagesContent) {
                        val emptyModifier = Modifier
                            .fillMaxSize()
                            .padding(top = topInset, bottom = bottomPadding)
                        if (emptyContent != null) {
                            emptyContent(emptyModifier)
                        } else {
                            EmptyChatState(
                                showDeskContent = showEmptyDeskContent,
                                quietDeskDispatches = quietDeskDispatches,
                                focusOverview = focusOverview,
                                proactiveCallbacks = proactiveCallbacks,
                                modifier = emptyModifier,
                            )
                        }
                    } else {
                        AgentConversationMessages(
                            visibleMessages = visibleMessages,
                            scrollState = scrollState,
                            isStreaming = isStreaming,
                            topInset = topInset,
                            bottomInset = bottomPadding,
                            keepBottomAnchored = keepBottomAnchored,
                            onBottomAnchorChanged = onBottomAnchorChanged,
                            isInputFocused = inputFocused,
                            onSuggestionClick = onSuggestionClick,
                            onRunTraceClick = onRunTraceClick,
                            onOpenBrowser = onOpenBrowser,
                            onEditMessage = onEditMessage,
                            onDeleteMessage = onDeleteMessage,
                            onRegenerateMessage = onRegenerateMessage,
                            onBranchMessage = onBranchMessage,
                            onSelectReplyCandidate = onSelectReplyCandidate,
                            onEditGeneratedImage = onAttachImage,
                            messageActionsEnabled = !isStreaming && !isCompacting && messageEdit == null,
                            editTargetMessageId = messageEdit?.targetMessageId,
                            currentBrowserMessageId = currentBrowserMessageId,
                            hasEarlierMessages = hasEarlierMessages,
                            messageStartIndex = messageStartIndex,
                            historyLoadState = historyLoadState,
                            onLoadEarlierMessages = onLoadEarlierMessages,
                            onHistoryViewportChanged = onHistoryViewportChanged,
                            proactiveLead = proactiveLead,
                            proactiveCallbacks = proactiveCallbacks,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    }
                }
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .onSizeChanged { bottomBarHeightPx = it.height },
                ) {
                    val isStreamingReplyText = isStreaming &&
                        visibleMessages.lastOrNull() is AgentMessageUi
                    AgentChatBottomBar(
                        input = input,
                        imeAvoidanceEnabled = !isDrawerOpen,
                        isCompacting = isCompacting,
                        contextUsage = contextUsage,
                        showContextUsage = hasMessages,
                        hasMessages = hasMessages,
                        isStreaming = isStreaming,
                        isStreamingReplyText = isStreamingReplyText,
                        activeTaskSnapshot = activeTaskSnapshot,
                        activeUserFormMessage = activeUserFormMessage,
                        focusUserFormRequestId = focusUserFormRequestId,
                        pendingImages = pendingImages,
                        pendingFileReferences = pendingFileReferences,
                        queuedMessages = queuedMessages,
                        inputSyncVersion = inputSyncVersion,
                        focusInputOnSync = focusInputOnSync,
                        messageEdit = messageEdit,
                        onSubmit = onSubmit,
                        onInterruptAndSubmit = onInterruptAndSubmit,
                        onSteerQueuedMessage = onSteerQueuedMessage,
                        onRecallQueuedMessage = onRecallQueuedMessage,
                        onRemoveQueuedMessage = onRemoveQueuedMessage,
                        onUserFormResolved = onUserFormResolved,
                        onUserFormFocusHandled = onUserFormFocusHandled,
                        onCompactContext = onCompactContext,
                        canCompactContext = canCompactContext,
                        onStop = onStop,
                        onAttachImage = onAttachImage,
                        onRemoveImage = onRemoveImage,
                        onAttachFiles = onAttachFiles,
                        onAttachFolder = onAttachFolder,
                        onAttachFilePath = onAttachFilePath,
                        onRemoveFileReference = onRemoveFileReference,
                        onCancelMessageEdit = onCancelMessageEdit,
                        browserSession = browserSession,
                        browserSnapshot = browserSnapshot,
                        isKeyboardVisible = isKeyboardVisible,
                        suppressedByCompanionPane = suppressedByCompanionPane,
                        onOpenBrowser = onOpenBrowser,
                        placeholderOverride = inputPlaceholderOverride,
                        composerState = composerState,
                        composerCallbacks = composerCallbacks,
                        focusTracker = inputFocusTracker,
                        onComposerAnchorHeightChanged = { composerAnchorHeightPx = it },
                        backdrop = chatBackdrop,
                        topInset = topInset,
                    )
                }
                }
            },
            overlayContent = {
                ComposerPopupOverlay(
                    state = composerState.popup,
                    callbacks = composerCallbacks,
                    backdrop = chatBackdrop,
                )
            },
        )
    }
}

@Composable
@OptIn(ExperimentalLayoutApi::class)
internal fun AgentConversationMessages(
    visibleMessages: List<AgentChatMessageUi>,
    scrollState: LazyListState,
    isStreaming: Boolean,
    bottomInset: Dp,
    keepBottomAnchored: Boolean,
    onBottomAnchorChanged: (Boolean) -> Unit,
    isInputFocused: Boolean = false,
    assistantOverlay: Boolean = false,
    topInset: Dp = 0.dp,
    onSuggestionClick: (String) -> Unit = {},
    onRunTraceClick: () -> Unit = {},
    onOpenBrowser: () -> Unit = {},
    onEditMessage: (String) -> Unit = {},
    onDeleteMessage: (String) -> Unit = {},
    onRegenerateMessage: (String) -> Unit = {},
    onBranchMessage: (String) -> Unit = {},
    onSelectReplyCandidate: (String, Int) -> Unit = { _, _ -> },
    onEditGeneratedImage: ((String) -> Unit)? = null,
    messageActionsEnabled: Boolean = false,
    editTargetMessageId: String? = null,
    currentBrowserMessageId: String? = null,
    hasEarlierMessages: Boolean = false,
    messageStartIndex: Int = 0,
    earlierStatsPrefix: SessionStatsPrefixState = SessionStatsPrefixState.Empty,
    liveTurnUsage: LiveTurnUsageUi? = null,
    historyLoadState: ConversationHistoryLoadState = ConversationHistoryLoadState.Idle,
    onLoadEarlierMessages: () -> Unit = {},
    onHistoryViewportChanged: (Boolean) -> Unit = {},
    proactiveLead: ProactiveConversationLeadUi? = null,
    proactiveCallbacks: ProactiveHomeCallbacks = ProactiveHomeCallbacks.Empty,
    modifier: Modifier = Modifier,
) {
    // 上一版条目只作复用比对，不参与组合观察。
    val displayMessages = remember(visibleMessages) {
        visibleMessages.filterForChatDisplay()
    }
    val timelineCache = remember { TimelineEntriesCache() }
    val timelineEntries = remember(displayMessages) {
        displayMessages.toTimelineEntries(
            previous = timelineCache.entries,
        )
    }
    SideEffect { timelineCache.entries = timelineEntries }
    val activeWorkProcessKey = if (isStreaming) {
        (timelineEntries.lastOrNull() as? AgentTimelineEntry.WorkProcess)?.key
    } else {
        null
    }
    // 复制按钮只出现在每轮对话的最终结果上，中间步骤的过渡文本不提供复制入口。
    // 流式进行中当前这一轮尚未收尾，此时的“最后一条正文”只是中间步骤，不标记。
    val finalResultMessageIds = remember(displayMessages, isStreaming) {
        resolveFinalResultMessageIds(displayMessages, isStreaming = isStreaming)
    }
    val branchMessageIds = remember(displayMessages, isStreaming) {
        ConversationBranchBoundary.eligibleMessageIds(displayMessages.branchMessageOutline(), running = isStreaming)
    }
    // 流式消息的渲染会话按 id 提升到列表层持有：item 滚出视口被 LazyColumn 销毁后，
    // 滑回时复用同一解析会话与打字机进度，避免整段内容重新解析并重放显现动画。
    val streamingMarkdownCache = remember { StreamingMarkdownStateCache() }
    val streamingMarkdownStates = streamingMarkdownCache.states
    val streamingMessageIds = remember(displayMessages) {
        displayMessages.mapNotNullTo(mutableSetOf()) { message ->
            when (message) {
                is AgentMessageUi -> message.id.takeIf { message.isStreaming }
                is ThinkingMessageUi -> message.id.takeIf { message.isStreaming }
                else -> null
            }
        }.also { ids ->
            ids.forEach { streamingMarkdownCache.getOrCreate(it) }
        }
    }
    LaunchedEffect(streamingMarkdownCache, streamingMessageIds) {
        snapshotFlow { streamingMarkdownCache.unusedMessageIds(streamingMessageIds) }
            .collect { unused ->
                if (unused.isNotEmpty()) streamingMarkdownCache.discardUnused(streamingMessageIds)
            }
    }
    val earlierMessagesItemCount = if (hasEarlierMessages) 1 else 0
    val proactiveHeaderItemCount = if (!assistantOverlay && proactiveLead != null) 1 else 0
    val bottomItemIndex = timelineEntries.size + earlierMessagesItemCount + proactiveHeaderItemCount
    val openingProactiveReplyId = remember(visibleMessages, proactiveLead, isStreaming, hasEarlierMessages, assistantOverlay) {
        if (assistantOverlay || proactiveLead == null || hasEarlierMessages) {
            null
        } else {
            val openingSegment = visibleMessages.takeWhile { it !is UserMessageUi }
            val openingAgentReply = openingSegment.filterIsInstance<AgentMessageUi>().lastOrNull()
            openingAgentReply?.takeIf { !it.isStreaming }?.id
        }
    }
    var showProactiveSheet by remember { mutableStateOf(false) }
    var sheetIncludeOrigin by remember { mutableStateOf(true) }
    var sheetBriefSlug by remember { mutableStateOf<String?>(null) }
    val isUserDragging by scrollState.interactionSource.collectIsDraggedAsState()
    val isAtBottom by remember(scrollState) {
        derivedStateOf { !scrollState.canScrollForward }
    }
    val isListMeasured by remember(scrollState) {
        derivedStateOf {
            scrollState.layoutInfo.let { it.totalItemsCount > 0 && it.viewportEndOffset > it.viewportStartOffset }
        }
    }
    val densityScale = LocalDensity.current.density
    val coroutineScope = rememberCoroutineScope()
    var expandSuppressVersion by remember { mutableIntStateOf(0) }
    var suppressAutoReanchor by remember { mutableStateOf(false) }

    LaunchedEffect(expandSuppressVersion) {
        if (expandSuppressVersion == 0) return@LaunchedEffect
        suppressAutoReanchor = true
        delay(EXPAND_REANCHOR_SUPPRESS_MS)
        suppressAutoReanchor = false
    }

    val onExpandItem = remember(onBottomAnchorChanged) {
        {
            suppressAutoReanchor = true
            expandSuppressVersion += 1
            onBottomAnchorChanged(false)
        }
    }

    LaunchedEffect(
        isListMeasured,
        isUserDragging,
        isAtBottom,
        keepBottomAnchored,
        suppressAutoReanchor,
        historyLoadState,
    ) {
        if (!isListMeasured) return@LaunchedEffect
        val next = resolveKeepBottomAnchored(
            current = keepBottomAnchored,
            isUserDragging = isUserDragging,
            isAtBottom = isAtBottom,
            suppressAutoReanchor = suppressAutoReanchor || historyLoadState == ConversationHistoryLoadState.Loading,
        )
        if (next != keepBottomAnchored) {
            onBottomAnchorChanged(next)
        }
    }

    val tailMessage = displayMessages.lastOrNull() as? AgentMessageUi
    val currentTailMessage by rememberUpdatedState(tailMessage)
    // 显现进度属于尾部条目的高频状态；列表作用域只观察离散化后的布尔值。
    val isTailRendering by remember {
        derivedStateOf {
            currentTailMessage?.let { message ->
                streamingMarkdownStates[message.id]?.let { state ->
                    state.revealedContent != message.content
                }
            } == true
        }
    }
    var isBottomSettling by remember { mutableStateOf(isStreaming) }

    LaunchedEffect(isStreaming, isTailRendering, keepBottomAnchored, isUserDragging) {
        if (!keepBottomAnchored || isUserDragging) {
            isBottomSettling = false
        } else if (isStreaming || isTailRendering) {
            isBottomSettling = true
        } else if (isBottomSettling) {
            // 显现完成后还会切换稳定排版并插入操作行，等其完成测量并对齐底部后收口。
            withFrameNanos { }
            withFrameNanos { }
            withTimeoutOrNull(BOTTOM_SETTLE_TIMEOUT_MS) {
                snapshotFlow { !scrollState.canScrollForward }.first { it }
            }
            isBottomSettling = false
        }
    }

    val historyPaging = rememberChatHistoryPaging(
        scrollState = scrollState,
        entries = timelineEntries,
        messageStartIndex = messageStartIndex,
        messageCount = displayMessages.size,
        hasEarlier = hasEarlierMessages,
        loadState = historyLoadState,
        // 流式运行期间允许只读前插不可变历史前缀，仅禁止自动释放旧页，避免打断阅读或竞态改写尾部。
        enabled = editTargetMessageId == null,
        canReleasePages = !isStreaming && !isTailRendering && !isBottomSettling,
        keepBottomAnchored = keepBottomAnchored,
        onBottomAnchorChanged = { anchored ->
            if (!anchored) {
                suppressAutoReanchor = true
                expandSuppressVersion += 1
            }
            onBottomAnchorChanged(anchored)
        },
        onLoadEarlier = onLoadEarlierMessages,
        onViewportChanged = onHistoryViewportChanged,
    )

    val shouldFollowBottom by rememberUpdatedState(
        resolveBottomFollowEnabled(
            isStreaming = isStreaming,
            keepBottomAnchored = keepBottomAnchored,
            isUserDragging = isUserDragging,
            isBottomSettling = isBottomSettling,
            isInputFocused = isInputFocused,
        )
    )
    val currentBottomItemIndex by rememberUpdatedState(bottomItemIndex)
    val bottomFollowDecisions = remember(scrollState) {
        Channel<BottomFollowDecision>(Channel.CONFLATED)
    }

    LaunchedEffect(isStreaming, keepBottomAnchored) {
        if (isStreaming && keepBottomAnchored) {
            suppressAutoReanchor = false
        }
        if (shouldRequestInitialBottom(
                isStreaming = isStreaming,
                keepBottomAnchored = keepBottomAnchored,
                isUserDragging = isUserDragging,
            )
        ) {
            scrollState.requestScrollToItem(currentBottomItemIndex)
        }
    }

    // 流式输出及渲染收尾期间发布最新的跟底距离。历史消息中的步骤/思考展开同样会改变
    // 列表高度，但那是用户主动查看内容，不能被误判成尾部文字增长。
    LaunchedEffect(scrollState) {
        snapshotFlow {
            val layoutInfo = scrollState.layoutInfo
            val sentinel = layoutInfo.visibleItemsInfo.firstOrNull { item ->
                item.key == ChatBottomSentinelKey
            }
            BottomFollowLayout(
                enabled = shouldFollowBottom,
                bottomItemIndex = currentBottomItemIndex,
                sentinelBottom = sentinel?.let { it.offset + it.size },
                // 输入器高度属于滚动内容的 bottom inset，而不是滚动容器高度。
                // 跟底目标应是 afterContentPadding 之前的正文边界。
                viewportEnd = layoutInfo.viewportEndOffset - layoutInfo.afterContentPadding,
                lastVisibleIndex = layoutInfo.visibleItemsInfo.lastOrNull()?.index,
            )
        }
            .distinctUntilChanged()
            .collect { layout ->
                val decision = resolveBottomFollowDecision(
                    enabled = layout.enabled,
                    bottomItemIndex = layout.bottomItemIndex,
                    sentinelBottom = layout.sentinelBottom,
                    viewportEnd = layout.viewportEnd,
                    lastVisibleIndex = layout.lastVisibleIndex,
                )
                bottomFollowDecisions.trySend(decision)
            }
    }

    // 一个持续存在的帧时钟从当前屏幕位置追向最新目标。新字符继续到达时只更新目标，
    // 不取消并重启动画，因此速度连续；用户开始拖动后，enabled=false 会立即停止跟随。
    LaunchedEffect(scrollState, bottomFollowDecisions) {
        var remainingDistancePx = 0f
        var requestIndex: Int? = null
        var previousFrameNanos = 0L

        fun accept(decision: BottomFollowDecision) {
            remainingDistancePx = decision.scrollByPx.toFloat()
            requestIndex = decision.requestIndex
        }

        while (currentCoroutineContext().isActive) {
            if (remainingDistancePx <= 0f && requestIndex == null) {
                accept(bottomFollowDecisions.receive())
                previousFrameNanos = 0L
            }
            while (true) {
                val latest = bottomFollowDecisions.tryReceive().getOrNull() ?: break
                accept(latest)
            }

            if (!shouldFollowBottom) {
                remainingDistancePx = 0f
                requestIndex = null
                continue
            }

            val targetIndex = requestIndex
            if (targetIndex != null) {
                scrollState.requestScrollToItem(targetIndex)
                requestIndex = null
                remainingDistancePx = 0f
                continue
            }
            if (remainingDistancePx <= 0f) continue

            val frameNanos = withFrameNanos { it }
            val elapsedSeconds = if (previousFrameNanos == 0L) {
                1f / 60f
            } else {
                ((frameNanos - previousFrameNanos) / 1_000_000_000f).fastCoerceIn(0f, 0.05f)
            }
            previousFrameNanos = frameNanos

            while (true) {
                val latest = bottomFollowDecisions.tryReceive().getOrNull() ?: break
                accept(latest)
            }
            if (!shouldFollowBottom || requestIndex != null || remainingDistancePx <= 0f) continue

            val step = smoothBottomFollowStep(
                distancePx = remainingDistancePx,
                elapsedSeconds = elapsedSeconds,
                density = densityScale,
            )
            var consumedStep = 0f
            try {
                scrollState.scroll {
                    scrollBy(step)
                    consumedStep = step
                }
                remainingDistancePx = if (consumedStep > 0f) {
                    (remainingDistancePx - consumedStep).coerceAtLeast(0f)
                } else {
                    0f
                }
            } catch (cancelled: CancellationException) {
                if (!currentCoroutineContext().isActive) throw cancelled
                remainingDistancePx = 0f
            }
        }
    }

    // 滚动层保持整屏，输入器作为后绘制浮层；输入器高度进入列表的
    // afterContentPadding，确保跟到底部时最后一行停在输入器上方。
    CompositionLocalProvider(LocalOnChatItemExpand provides onExpandItem) {
        BoxWithConstraints(
            modifier = modifier
                .clipToBounds()
                .then(if (!assistantOverlay) Modifier.horizontalCutoutPadding() else Modifier),
        ) {
            // 列表本身保持全宽接收滚动手势，仅通过 contentPadding 将宽屏消息流收敛在居中列内。
            val sidePadding = if (assistantOverlay) {
                0.dp
            } else {
                ((maxWidth - MaxChatContentWidth) / 2).coerceAtLeast(0.dp)
            }
            LazyColumn(
                state = scrollState,
                verticalArrangement = Arrangement.Top,
                modifier = Modifier
                    .fillMaxSize()
                    .nestedScroll(historyPaging.scrollConnection),
                contentPadding = PaddingValues(
                    start = sidePadding,
                    top = topInset + if (assistantOverlay) 8.dp else 10.dp,
                    end = sidePadding,
                    bottom = bottomInset + 14.dp,
                ),
                overscrollEffect = null,
            ) {
                if (hasEarlierMessages) {
                    item(key = ChatHistoryBoundaryKey) {
                        AgentHistoryLoadStatus(
                            state = historyLoadState,
                            enabled = editTargetMessageId == null,
                            onRetry = historyPaging.retry,
                        )
                    }
                }
                if (!assistantOverlay && proactiveLead != null) {
                    item(key = "proactive_origin_marker") {
                        ProactiveOriginMarker(
                            lead = proactiveLead,
                            onClick = {
                                sheetIncludeOrigin = true
                                sheetBriefSlug = proactiveLead.briefSlug
                                showProactiveSheet = true
                            },
                        )
                    }
                }
                items(
                    items = timelineEntries,
                    key = { it.key },
                    contentType = { it.contentType() },
                ) { entry ->
                    val itemModifier = Modifier.animateItem(
                        fadeInSpec = tween(durationMillis = 180),
                        placementSpec = null,
                        // 历史轮次被编辑、删除或重新生成时必须立即退出；退出动画会让已从
                        // 状态中裁掉的旧消息继续绘制，并与同位置的新流式消息短暂重叠。
                        fadeOutSpec = null,
                    )
                    when (entry) {
                        is AgentTimelineEntry.Message -> {
                            val message = entry.message
                            Column(modifier = itemModifier) {
                                ChatMessageItem(
                                    message = message,
                                    assistantOverlay = assistantOverlay,
                                    retainedStreamingState = (message as? AgentMessageUi)
                                        ?.let { streamingMarkdownStates[it.id] },
                                    onSuggestionClick = onSuggestionClick,
                                    onRunTraceClick = onRunTraceClick,
                                    onOpenBrowser = onOpenBrowser,
                                    showBrowserShortcut = message is ToolActivityMessageUi &&
                                        message.toolName == "browser_use" &&
                                        message.id == currentBrowserMessageId,
                                    showCopyAction = message !is AgentMessageUi ||
                                        message.characterEditable || message.id in finalResultMessageIds,
                                    showMessageActions = !assistantOverlay &&
                                        message.id != openingProactiveReplyId && (
                                            message.id in finalResultMessageIds ||
                                                (message is AgentMessageUi && message.characterEditable)
                                            ),
                                    messageActionsEnabled = messageActionsEnabled,
                                    showBranchAction = !assistantOverlay && message.id in branchMessageIds,
                                    onBranchMessage = onBranchMessage,
                                    isEditing = message.id == editTargetMessageId,
                                    onEditMessage = onEditMessage,
                                    onDeleteMessage = onDeleteMessage,
                                    onRegenerateMessage = onRegenerateMessage,
                                    onSelectReplyCandidate = onSelectReplyCandidate,
                                    onEditGeneratedImage = if (!assistantOverlay) onEditGeneratedImage else null,
                                )
                                if (!assistantOverlay && proactiveLead != null && message.id == openingProactiveReplyId) {
                                    ProactiveLeadActionBlock(
                                        lead = proactiveLead,
                                        callbacks = proactiveCallbacks,
                                        onOpenBrief = { slug ->
                                            sheetIncludeOrigin = false
                                            sheetBriefSlug = slug
                                            showProactiveSheet = true
                                        },
                                    )
                                }
                            }
                        }

                        is AgentTimelineEntry.WorkProcess -> {
                            AgentWorkProcess(
                                id = entry.key,
                                active = entry.key == activeWorkProcessKey,
                                messages = entry.messages,
                                assistantOverlay = assistantOverlay,
                                onOpenBrowser = onOpenBrowser,
                                currentBrowserMessageId = currentBrowserMessageId,
                                retainedStreamingStates = streamingMarkdownStates,
                                modifier = itemModifier,
                            )
                        }

                    }
                }
                item(key = ChatBottomSentinelKey) {
                    Spacer(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(1.dp),
                    )
                }
            }

            val showScrollToBottom = !keepBottomAnchored && !isAtBottom
            val scrollButtonTransition = updateTransition(
                targetState = showScrollToBottom,
                label = "scrollToBottomButton",
            )
            val scrollButtonAlpha = scrollButtonTransition.animateFloat(
                transitionSpec = { if (targetState) tween(160) else tween(100) },
                label = "scrollToBottomAlpha",
            ) { visible -> if (visible) 1f else 0f }
            val scrollButtonScale = scrollButtonTransition.animateFloat(
                transitionSpec = { if (targetState) tween(180) else tween(120) },
                label = "scrollToBottomScale",
            ) { visible -> if (visible) 1f else 0.84f }

            if (scrollButtonTransition.currentState || scrollButtonTransition.targetState) {
                val scrollToBottom: () -> Unit = {
                    suppressAutoReanchor = false
                    onBottomAnchorChanged(true)
                    coroutineScope.launch {
                        scrollState.animateScrollToItem(bottomItemIndex)
                    }
                }
                EtaIconButton(
                    onClick = scrollToBottom,
                    minWidth = 40.dp,
                    minHeight = 40.dp,
                    backgroundColor = EtaTheme.colors.surfaceContainerHigh,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = bottomInset + 8.dp)
                        .graphicsLayer {
                            alpha = scrollButtonAlpha.value
                            scaleX = scrollButtonScale.value
                            scaleY = scrollButtonScale.value
                        }
                        // 单层 spot 投影（ambient 透明），避免圆钮周边双层光晕。
                        .shadow(
                            elevation = 5.dp,
                            shape = CircleShape,
                            clip = false,
                            ambientColor = Color.Transparent,
                            spotColor = Color.Black.copy(alpha = 0.16f),
                        ),
                ) {
                    EtaIcon(
                        imageVector = EtaIcons.ArrowDown,
                        contentDescription = stringResource(R.string.ui_back_to_bottom_32282e),
                        modifier = Modifier.size(EtaIconSizes.Inline),
                        tint = EtaTheme.colors.onSurface.copy(alpha = 0.85f),
                    )
                }
            }
            if (!assistantOverlay && proactiveLead != null) {
                ProactiveOriginAndBriefSheet(
                    show = showProactiveSheet,
                    originSummary = if (sheetIncludeOrigin) proactiveLead.originSummary else "",
                    briefSlug = sheetBriefSlug,
                    loadBrief = proactiveCallbacks.onLoadBrief,
                    exportBrief = proactiveCallbacks.onExportBriefToWorkspace,
                    onDismiss = { showProactiveSheet = false },
                )
            }
        }
    }
}

private data class BottomFollowLayout(
    val enabled: Boolean,
    val bottomItemIndex: Int,
    val sentinelBottom: Int?,
    val viewportEnd: Int,
    val lastVisibleIndex: Int?,
)

internal data class BottomFollowDecision(
    val scrollByPx: Int = 0,
    val requestIndex: Int? = null,
)

internal fun resolveBottomFollowDecision(
    enabled: Boolean,
    bottomItemIndex: Int,
    sentinelBottom: Int?,
    viewportEnd: Int,
    lastVisibleIndex: Int?,
): BottomFollowDecision {
    if (!enabled) return BottomFollowDecision()
    val overflow = sentinelBottom?.minus(viewportEnd)
    return when {
        overflow != null && overflow > 0 -> BottomFollowDecision(scrollByPx = overflow)
        sentinelBottom == null &&
            lastVisibleIndex != null &&
            lastVisibleIndex < bottomItemIndex -> BottomFollowDecision(requestIndex = bottomItemIndex)
        else -> BottomFollowDecision()
    }
}

internal fun smoothBottomFollowStep(
    distancePx: Float,
    elapsedSeconds: Float,
    density: Float,
): Float {
    if (distancePx <= 0f || elapsedSeconds <= 0f) return 0f
    if (distancePx <= BOTTOM_FOLLOW_SNAP_DISTANCE_PX) return distancePx

    val frameSeconds = elapsedSeconds.coerceAtMost(BOTTOM_FOLLOW_MAX_FRAME_SECONDS)
    val easedStep = distancePx * (1f - exp(-frameSeconds / BOTTOM_FOLLOW_RESPONSE_SECONDS))
    val speedLimitedStep = BOTTOM_FOLLOW_MAX_SPEED_DP_PER_SECOND * density * frameSeconds
    return min(distancePx, min(easedStep.coerceAtLeast(BOTTOM_FOLLOW_MIN_STEP_PX), speedLimitedStep))
}

internal sealed interface AgentTimelineEntry {
    val key: String

    data class Message(
        val message: AgentChatMessageUi,
    ) : AgentTimelineEntry {
        override val key: String = message.id
    }

    data class WorkProcess(
        override val key: String,
        val messages: List<AgentChatMessageUi>,
    ) : AgentTimelineEntry

}

/**
 * 投影层只替换真正变化的消息实例；工作过程分组若成员实例全部未变，就复用上一版条目，
 * 让已结束的分组在正文流式刷新时保持参数同一性并跳过重组。
 */
internal fun List<AgentChatMessageUi>.toTimelineEntries(
    previous: List<AgentTimelineEntry> = emptyList(),
): List<AgentTimelineEntry> = buildList {
    val previousWorkByMessageId = previous.asSequence()
        .filterIsInstance<AgentTimelineEntry.WorkProcess>()
        .flatMap { entry -> entry.messages.asSequence().map { it.id to entry } }
        .toMap()
    val workMessages = mutableListOf<AgentChatMessageUi>()
    val collapsedBrowseIds = resolveCollapsedBrowseMessageIds(this@toTimelineEntries)

    fun flushWorkProcess() {
        if (workMessages.isEmpty()) return
        // 纯重试记录没有相邻的思考/工具步骤时直接独立渲染，避免出现空壳“已完成分析”标题。
        if (workMessages.all { it is SystemNoticeMessageUi && it.code == SystemNoticeCode.ModelRetry }) {
            workMessages.forEach { add(AgentTimelineEntry.Message(it)) }
            workMessages.clear()
            return
        }
        // 历史页可能从同一工作过程的中间开始；前插补齐后保留已显示分组的身份和滚动锚点。
        val messageIds = workMessages.mapTo(HashSet()) { it.id }
        val previousEntry = workMessages.firstNotNullOfOrNull { previousWorkByMessageId[it.id] }
            ?.takeIf { entry -> entry.messages.all { it.id in messageIds } }
        val key = previousEntry?.key ?: "work-${workMessages.first().id}"
        val reusable = previousEntry?.takeIf { entry ->
            entry.messages.size == workMessages.size &&
                entry.messages.indices.all { index -> entry.messages[index] === workMessages[index] }
        }
        add(reusable ?: AgentTimelineEntry.WorkProcess(key = key, messages = workMessages.toList()))
        workMessages.clear()
    }

    this@toTimelineEntries.forEach { message ->
        if (message is ThinkingMessageUi && !message.isVisible) {
            return@forEach
        }
        if (message.isWorkProcessMessage() || message.id in collapsedBrowseIds) {
            workMessages += message
        } else {
            flushWorkProcess()
            add(AgentTimelineEntry.Message(message))
        }
    }
    flushWorkProcess()
}

private fun AgentTimelineEntry.contentType(): Any = when (this) {
    is AgentTimelineEntry.WorkProcess -> AgentTimelineEntry.WorkProcess::class
    is AgentTimelineEntry.Message -> message::class
}

private fun AgentChatMessageUi.isWorkProcessMessage(): Boolean =
    this is ThinkingMessageUi ||
        this is ToolSummaryMessageUi ||
        (this is ToolActivityMessageUi && !isStandaloneResultTool()) ||
        (this is SystemNoticeMessageUi && code == SystemNoticeCode.ModelRetry)

/**
 * 一轮对话（两条用户消息之间）里最后一条终态结果（Agent 正文或停止/报错等系统结果提示）
 * 视为最终结果，其余为中间步骤。流式传输期间当前轮次尚未结束，最后一轮不标记，
 * 等传输结束后操作栏才出现；之前已结束轮次的最终结果不受影响。
 */
internal fun resolveFinalResultMessageIds(
    messages: List<AgentChatMessageUi>,
    isStreaming: Boolean = false,
): Set<String> {
    val ids = LinkedHashSet<String>()
    var lastResultMessageId: String? = null
    messages.forEach { message ->
        when (message) {
            is UserMessageUi -> {
                lastResultMessageId?.let(ids::add)
                lastResultMessageId = null
            }
            is AgentMessageUi -> lastResultMessageId = message.id
            is SystemNoticeMessageUi -> if (message.isTurnTerminalNotice()) {
                lastResultMessageId = message.id
            }
            else -> Unit
        }
    }
    if (!isStreaming) {
        lastResultMessageId?.let(ids::add)
    }
    return ids
}

private fun SystemNoticeMessageUi.isTurnTerminalNotice(): Boolean =
    code != SystemNoticeCode.ContextCompaction &&
        code != SystemNoticeCode.ModelRetry &&
        !id.startsWith("rewrite-result-")

@Composable
internal fun AgentChatBottomBar(
    imeAvoidanceEnabled: Boolean,
    input: String,
    isCompacting: Boolean,
    contextUsage: AgentContextUsageUi,
    showContextUsage: Boolean,
    hasMessages: Boolean = showContextUsage,
    isStreaming: Boolean,
    isStreamingReplyText: Boolean = false,
    activeTaskSnapshot: TaskListSnapshot? = null,
    activeUserFormMessage: ToolActivityMessageUi? = null,
    focusUserFormRequestId: String? = null,
    userFormBroker: PendingInputBroker = PendingInputBroker.get(),
    pendingImages: List<PendingImageUi>,
    pendingFileReferences: List<PendingFileReferenceUi>,
    queuedMessages: List<QueuedMessageUi>,
    inputSyncVersion: Int,
    focusInputOnSync: Boolean,
    messageEdit: MessageEditUiState?,
    onSubmit: (String) -> Unit,
    onInterruptAndSubmit: (String) -> Unit,
    onSteerQueuedMessage: (String) -> Unit,
    onRecallQueuedMessage: (String, String) -> Unit,
    onRemoveQueuedMessage: (String) -> Unit,
    onUserFormResolved: (UserFormLiveState) -> Unit = {},
    onUserFormFocusHandled: () -> Unit = {},
    onCompactContext: () -> Unit,
    canCompactContext: Boolean,
    onStop: () -> Unit,
    onAttachImage: (String) -> Unit,
    onRemoveImage: (String) -> Unit,
    onAttachFiles: (List<String>) -> Unit,
    onAttachFolder: (String) -> Unit,
    onAttachFilePath: (String) -> Unit,
    onRemoveFileReference: (String) -> Unit,
    onCancelMessageEdit: () -> Unit,
    browserSession: AgentBrowserSession? = null,
    browserSnapshot: BrowserSessionSnapshot = BrowserSessionSnapshot(),
    isKeyboardVisible: Boolean = false,
    suppressedByCompanionPane: Boolean = false,
    onOpenBrowser: () -> Unit = {},
    placeholderOverride: String? = null,
    composerState: ComposerUiState = ComposerUiState(),
    composerCallbacks: ComposerCallbacks = ComposerCallbacks.Empty,
    focusTracker: ChatInputFocusTracker? = null,
    onComposerAnchorHeightChanged: (Int) -> Unit = {},
    backdrop: CouiBackdrop? = null,
    topInset: Dp = 0.dp,
) {
    // IME 避让已提升到 AgentChatScaffold 的页面容器（与 COUI Demo 的 rememberCouiImeInsets 一致），
    // 底部导航栏与圆角安全区由输入栏自身消费，这里不再重复叠加 imePadding/导航栏占位。
    val density = LocalDensity.current
    val containerHeightPx = LocalWindowInfo.current.containerSize.height.takeIf { it > 0 }
        ?: with(density) { LocalConfiguration.current.screenHeightDp.dp.roundToPx() }
    val imeBottomPx = WindowInsets.ime.getBottom(density)
    var bottomChromeHeightPx by remember { mutableIntStateOf(0) }
    var taskListHeightPx by remember { mutableIntStateOf(0) }
    var browserHeaderHeightPx by remember { mutableIntStateOf(0) }
    LaunchedEffect(browserSession) {
        if (browserSession == null) browserHeaderHeightPx = 0
    }
    var deckHeightPx by remember { mutableIntStateOf(0) }
    var internalAboveHeightPx by remember { mutableIntStateOf(0) }
    // 补全面板锚点：面板底边停在甲板上方元素顶边之上 gap 处。甲板高 = 输入栏高 +
    // max(0, 上方元素高 - 28dp 顶部留白)，故锚点 = 甲板高 - 28dp + min(上方元素高, 28dp)；
    // 上方元素高以内部胶囊条 + 浏览器 header + 任务条计（候选表单高未单独上报，表单在场时
    // 面板可能覆盖其顶部一小段，属可接受的焦点层级）。导航栏已含在甲板高内。
    val composerAnchorHeightPx = if (deckHeightPx <= 0) {
        0
    } else {
        val topInsetPx = with(density) { ChatInputSurfaceTopInset.roundToPx() }
        val aboveHeightPx = internalAboveHeightPx + browserHeaderHeightPx + taskListHeightPx
        (deckHeightPx - topInsetPx + minOf(aboveHeightPx, topInsetPx)).coerceAtLeast(0)
    }
    SideEffect { onComposerAnchorHeightChanged(composerAnchorHeightPx) }
    val estimatedChromeHeightPx = bottomChromeHeightPx.takeIf { it > 0 }
        ?: with(density) { 176.dp.roundToPx() }
    val estimatedTaskListHeightPx = if (activeTaskSnapshot != null) {
        taskListHeightPx.takeIf { it > 0 } ?: with(density) { 44.dp.roundToPx() }
    } else {
        0
    }
    val userFormMaxHeight = computeUserFormOverlayMaxHeight(
        windowHeightPx = containerHeightPx,
        imeBottomPx = imeBottomPx,
        bottomChromeHeightPx = estimatedChromeHeightPx + estimatedTaskListHeightPx,
        density = density.density,
        // 顶栏安全区（shell top inset）之外再留 16dp 视觉余量；表单自身底部还有 8dp 胶囊间距。
        topReserveDp = topInset.value + 16f,
        browserHeaderHeightPx = browserHeaderHeightPx,
    )
    // 底部输入甲板：浏览器舞台、任务动态、候选表单与输入栏共享同一 MaxChatContentWidth 约束和 16dp 胶囊对齐；
    // 甲板内部把上方元素叠加到 COUI 输入栏 28dp 顶部留白之上，使二者视觉间距保持统一的 8dp。
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalCutoutPadding()
            .onSizeChanged { deckHeightPx = it.height },
    ) {
        AgentChatInputBar(
            input = input,
            isCompacting = isCompacting,
            contextUsage = contextUsage,
            showContextUsage = showContextUsage,
            hasMessages = hasMessages,
            isStreaming = isStreaming,
            pendingImages = pendingImages,
            pendingFileReferences = pendingFileReferences,
            queuedMessages = queuedMessages,
            inputSyncVersion = inputSyncVersion,
            focusInputOnSync = focusInputOnSync,
            isEditingMessage = messageEdit != null,
            editHasLaterTurns = messageEdit?.hasLaterTurns == true,
            preserveFollowingMessages = messageEdit?.preserveFollowingMessages == true,
            onSubmit = onSubmit,
            onInterruptAndSubmit = onInterruptAndSubmit,
            onSteerQueuedMessage = onSteerQueuedMessage,
            onRecallQueuedMessage = onRecallQueuedMessage,
            onRemoveQueuedMessage = onRemoveQueuedMessage,
            onCompactContext = onCompactContext,
            canCompactContext = canCompactContext,
            onStop = onStop,
            onAttachImage = onAttachImage,
            onRemoveImage = onRemoveImage,
            onAttachFiles = onAttachFiles,
            onAttachFolder = onAttachFolder,
            onAttachFilePath = onAttachFilePath,
            onRemoveFileReference = onRemoveFileReference,
            onCancelMessageEdit = onCancelMessageEdit,
            placeholderOverride = placeholderOverride,
            backdrop = backdrop,
            header = {
                if (browserSession != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .onSizeChanged { browserHeaderHeightPx = it.height }
                            .padding(
                                start = ChatInputAboveCapsuleHorizontalPadding,
                                end = ChatInputAboveCapsuleHorizontalPadding,
                                bottom = ChatInputAboveCapsuleGap,
                            ),
                    ) {
                        ChatBrowserDockStage(
                            session = browserSession,
                            snapshot = browserSnapshot,
                            isStreaming = isStreaming,
                            isStreamingReplyText = isStreamingReplyText,
                            isKeyboardVisible = isKeyboardVisible,
                            hasInputDeckConflict = queuedMessages.isNotEmpty() ||
                                pendingImages.isNotEmpty() ||
                                pendingFileReferences.isNotEmpty() ||
                                messageEdit != null ||
                                composerState.isPopupVisible,
                            suppressedByCompanionPane = suppressedByCompanionPane,
                            onOpenFullBrowser = onOpenBrowser,
                            backdrop = backdrop,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            },
            overlay = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    AnimatedVisibility(
                        visible = activeTaskSnapshot != null,
                        enter = fadeIn(tween(180)) + expandVertically(
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioNoBouncy,
                                stiffness = Spring.StiffnessMediumLow,
                            ),
                            expandFrom = Alignment.Bottom,
                        ),
                        exit = fadeOut(tween(120)) + shrinkVertically(
                            animationSpec = tween(150),
                            shrinkTowards = Alignment.Bottom,
                        ),
                    ) {
                        activeTaskSnapshot?.let { snapshot ->
                            LiveTaskProgressBar(
                                snapshot = snapshot,
                                backdrop = backdrop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .onSizeChanged { taskListHeightPx = it.height }
                                    .padding(
                                        start = ChatInputAboveCapsuleHorizontalPadding,
                                        end = ChatInputAboveCapsuleHorizontalPadding,
                                        bottom = ChatInputAboveCapsuleGap,
                                    ),
                            )
                        }
                    }
                    // 候选表单浮在输入栏正上方：与实时任务清单共享底部栏位置与玻璃背景采样，
                    // 仅在没有运行中的 run 时显示；高度随 IME/浏览器 header/可用空间收缩，表单内部滚动；
                    // 提交/跳过/取消后立即收起并通知上层更新消息载荷。
                    AnimatedVisibility(
                        visible = activeUserFormMessage != null && !isStreaming,
                        enter = fadeIn(tween(160)) + expandVertically(
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioNoBouncy,
                                stiffness = Spring.StiffnessMediumLow,
                            ),
                            expandFrom = Alignment.Bottom,
                        ),
                        exit = fadeOut(tween(120)) + shrinkVertically(
                            animationSpec = tween(150),
                            shrinkTowards = Alignment.Bottom,
                        ),
                    ) {
                        activeUserFormMessage?.let { formMessage ->
                            UserQuestionFormOverlay(
                                message = formMessage,
                                backdrop = backdrop,
                                broker = userFormBroker,
                                maxHeight = userFormMaxHeight,
                                focusRequestId = focusUserFormRequestId,
                                onFocusHandled = onUserFormFocusHandled,
                                onResolved = onUserFormResolved,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(
                                        start = ChatInputAboveCapsuleHorizontalPadding,
                                        end = ChatInputAboveCapsuleHorizontalPadding,
                                        bottom = ChatInputAboveCapsuleGap,
                                    ),
                            )
                        }
                    }
                }
            },
            topSafeInset = topInset,
            onInputChromeHeightChanged = { bottomChromeHeightPx = it },
            onInternalAboveHeightChanged = { internalAboveHeightPx = it },
            composerState = composerState,
            composerCallbacks = composerCallbacks,
            focusTracker = focusTracker,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .widthIn(max = MaxChatContentWidth)
                .fillMaxWidth(),
        )
    }
}

private fun extractCurrentTurnTaskListSnapshot(
    messages: List<AgentChatMessageUi>,
): TaskListSnapshot? {
    val lastUserIndex = messages.indexOfLast { it is UserMessageUi }
    for (i in messages.lastIndex downTo (lastUserIndex + 1).coerceAtLeast(0)) {
        val tool = messages[i] as? ToolActivityMessageUi ?: continue
        if (tool.toolName != AgentTaskListToolCatalog.TOOL_NAME) continue
        TaskListSnapshot.decode(tool.command)?.let { return it }
    }
    return null
}

private const val BOTTOM_FOLLOW_RESPONSE_SECONDS = 0.085f
private const val BOTTOM_FOLLOW_MAX_FRAME_SECONDS = 0.05f
private const val BOTTOM_FOLLOW_MAX_SPEED_DP_PER_SECOND = 720f
private const val BOTTOM_FOLLOW_MIN_STEP_PX = 0.5f
private const val BOTTOM_FOLLOW_SNAP_DISTANCE_PX = 0.75f
private const val EXPAND_REANCHOR_SUPPRESS_MS = 350L
private const val BOTTOM_SETTLE_TIMEOUT_MS = 600L

private class TimelineEntriesCache {
    var entries: List<AgentTimelineEntry> = emptyList()
}

internal fun resolveKeepBottomAnchored(
    current: Boolean,
    isUserDragging: Boolean,
    isAtBottom: Boolean,
    suppressAutoReanchor: Boolean = false,
): Boolean = when {
    isUserDragging -> isAtBottom
    suppressAutoReanchor -> current
    isAtBottom -> true
    else -> current
}

internal fun resolveBottomFollowEnabled(
    isStreaming: Boolean,
    keepBottomAnchored: Boolean,
    isUserDragging: Boolean,
    isBottomSettling: Boolean = false,
    isInputFocused: Boolean = false,
): Boolean =
    // 编辑保底（COUI demo followBottom=inputFocused）：聚焦编辑且已锚定底部时，
    // 键盘升起/输入栏长高/新消息都跟住底部；未锚定（在看历史）或拖动中绝不拉回。
    (isStreaming || isBottomSettling || isInputFocused) && keepBottomAnchored && !isUserDragging

internal fun shouldRequestInitialBottom(
    isStreaming: Boolean,
    keepBottomAnchored: Boolean,
    isUserDragging: Boolean,
): Boolean = isStreaming && keepBottomAnchored && !isUserDragging

private val EmptyChatMaxContentWidth = 620.dp
private val EmptyChatCompactHeightThreshold = 420.dp
private const val EmptyChatHeaderVerticalBias = 0.46f
private val EmptyChatContentEnterEasing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

internal data class EmptyChatVerticalPlacement(
    val headerTop: Int,
    val deskContentTop: Int,
    val layoutHeight: Int,
)

internal fun computeEmptyChatVerticalPlacement(
    viewportHeightPx: Int,
    verticalPaddingPx: Int,
    headerHeightPx: Int,
    activeDeskContentHeightPx: Int,
): EmptyChatVerticalPlacement {
    val totalActiveHeight = headerHeightPx + activeDeskContentHeightPx
    val opticalTop = ((viewportHeightPx - headerHeightPx) * EmptyChatHeaderVerticalBias).roundToInt()
    val maxTopForActiveContent = (viewportHeightPx - verticalPaddingPx - totalActiveHeight)
        .coerceAtLeast(verticalPaddingPx)
    val headerTop = opticalTop
        .coerceAtMost(maxTopForActiveContent)
        .coerceAtLeast(verticalPaddingPx)
    val deskContentTop = headerTop + headerHeightPx
    val layoutHeight = maxOf(
        viewportHeightPx,
        deskContentTop + activeDeskContentHeightPx + verticalPaddingPx,
    )
    return EmptyChatVerticalPlacement(
        headerTop = headerTop,
        deskContentTop = deskContentTop,
        layoutHeight = layoutHeight,
    )
}

@Composable
private fun EmptyChatLayout(
    viewportHeightPx: Int,
    verticalPaddingPx: Int,
    showDeskContent: Boolean,
    header: @Composable () -> Unit,
    deskContent: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    Layout(
        content = {
            Box(contentAlignment = Alignment.Center) { header() }
            Box(contentAlignment = Alignment.TopCenter) { deskContent() }
        },
        modifier = modifier,
    ) { measurables, constraints ->
        val contentConstraints = constraints.copy(minHeight = 0)
        val headerPlaceable = measurables[0].measure(contentConstraints)
        val deskPlaceable = measurables[1].measure(contentConstraints)
        val activeDeskContentHeight = if (showDeskContent) deskPlaceable.height else 0
        val placement = computeEmptyChatVerticalPlacement(
            viewportHeightPx = viewportHeightPx,
            verticalPaddingPx = verticalPaddingPx,
            headerHeightPx = headerPlaceable.height,
            activeDeskContentHeightPx = activeDeskContentHeight,
        )
        val layoutWidth = constraints.maxWidth
        layout(layoutWidth, placement.layoutHeight) {
            headerPlaceable.placeRelative(
                x = (layoutWidth - headerPlaceable.width) / 2,
                y = placement.headerTop,
            )
            deskPlaceable.placeRelative(
                x = (layoutWidth - deskPlaceable.width) / 2,
                y = placement.deskContentTop,
            )
        }
    }
}

@Composable
private fun EmptyChatState(
    showDeskContent: Boolean,
    quietDeskDispatches: List<ProactiveDispatchUi> = emptyList(),
    focusOverview: QuietDeskFocusOverviewUi = QuietDeskFocusOverviewUi(),
    proactiveCallbacks: ProactiveHomeCallbacks = ProactiveHomeCallbacks.Empty,
    modifier: Modifier = Modifier,
) {
    val character = LocalRoleplayChat.current
    val isCharacterConversation = character != null
    var showFocusOverviewSheet by remember { mutableStateOf(false) }
    var activeBriefSlug by remember { mutableStateOf<String?>(null) }
    var showBriefSheet by remember { mutableStateOf(false) }
    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .horizontalCutoutPadding(),
    ) {
        val density = LocalDensity.current
        // 紧凑态按不含软键盘的可用高度判断，避免键盘抬起经过阈值时瞬时切换内边距与卡片尺寸。
        // 只需布尔结论：键盘动画逐帧变化时仅在紧凑态翻转时重组。
        val imeInsets = WindowInsets.ime
        val isCompactHeight by remember(density, maxHeight, imeInsets) {
            derivedStateOf {
                val imeBottomDp = with(density) { imeInsets.getBottom(this).toDp() }
                (maxHeight + imeBottomDp) < EmptyChatCompactHeightThreshold
            }
        }
        val viewportHeightPx = with(density) { maxHeight.roundToPx() }
        val verticalPaddingPx = with(density) { (if (isCompactHeight) 12.dp else 20.dp).roundToPx() }
        // 标题按可用视口高度的光学中点独立定位，不随留笺退场卸载重算居中；
        // 横屏矮视口或超出高度时自动转为纵向可滚动，防止标题顶穿顶栏。
        Box(
            modifier = Modifier
                .fillMaxSize()
                .couiVerticalScroll(rememberScrollState()),
            contentAlignment = Alignment.TopCenter,
        ) {
            EmptyChatLayout(
                viewportHeightPx = viewportHeightPx,
                verticalPaddingPx = verticalPaddingPx,
                showDeskContent = showDeskContent && quietDeskDispatches.isNotEmpty() && !isCharacterConversation,
                modifier = Modifier
                    .widthIn(max = EmptyChatMaxContentWidth)
                    .fillMaxWidth(),
                header = {
                    if (character != null) {
                        val isDark = EtaTheme.colors.surface.luminance() < 0.5f
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CharacterAvatar(
                                name = character.characterName,
                                avatarPath = character.avatarPath,
                                size = if (isCompactHeight) 52.dp else 68.dp,
                                shape = CircleShape,
                                borderWidth = 0.5.dp,
                                borderColor = if (isDark) {
                                    Color.White.copy(alpha = 0.14f)
                                } else {
                                    Color.Black.copy(alpha = 0.08f)
                                },
                            )
                            Spacer(modifier = Modifier.height(if (isCompactHeight) 8.dp else 14.dp))
                            EtaText(
                                text = character.characterName,
                                style = EtaTheme.textStyles.title2.copy(
                                    fontSize = 20.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    letterSpacing = (-0.2).sp,
                                ),
                                color = EtaTheme.colors.onSurface,
                            )
                            Spacer(modifier = Modifier.height(if (isCompactHeight) 4.dp else 6.dp))
                            EtaText(
                                text = stringResource(R.string.chat_character_story_start),
                                style = EtaTheme.textStyles.footnote1,
                                color = EtaTheme.colors.onSurfaceVariantSummary,
                            )
                        }
                    } else {
                        Column(
                            modifier = Modifier.padding(horizontal = 28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            EtaMascotLogo(compact = isCompactHeight)
                            Spacer(modifier = Modifier.height(if (isCompactHeight) 10.dp else 16.dp))
                            EtaText(
                                text = stringResource(R.string.ui_how_can_i_help_you_e75391),
                                style = EtaTheme.textStyles.title2.copy(
                                    fontSize = if (isCompactHeight) 19.sp else 21.sp,
                                    lineHeight = if (isCompactHeight) 25.sp else 28.sp,
                                    fontWeight = FontWeight.Medium,
                                    letterSpacing = (-0.2).sp,
                                ),
                                color = EtaTheme.colors.onSurface.copy(alpha = 0.88f),
                                textAlign = TextAlign.Center,
                            )
                            // Mind 开启且无未读留笺时，问候语下显示活跃关注一行；关时保持原空态。
                            if (quietDeskDispatches.isEmpty() && focusOverview.activeCount > 0) {
                                Spacer(modifier = Modifier.height(if (isCompactHeight) 4.dp else 6.dp))
                                QuietDeskFocusSubtitle(
                                    activeCount = focusOverview.activeCount,
                                    onClick = { showFocusOverviewSheet = true },
                                )
                            }
                        }
                    }
                },
                deskContent = {
                    AnimatedVisibility(
                        visible = showDeskContent && quietDeskDispatches.isNotEmpty() && !isCharacterConversation,
                        enter = fadeIn(
                            animationSpec = tween(
                                durationMillis = 220,
                                easing = EmptyChatContentEnterEasing,
                            ),
                        ) + slideInVertically(
                            animationSpec = tween(
                                durationMillis = 240,
                                easing = EmptyChatContentEnterEasing,
                            ),
                            initialOffsetY = { it / 3 },
                        ),
                        exit = fadeOut(
                            animationSpec = tween(
                                durationMillis = 130,
                                easing = FastOutLinearInEasing,
                            ),
                        ) + slideOutVertically(
                            animationSpec = tween(
                                durationMillis = 160,
                                easing = FastOutLinearInEasing,
                            ),
                            targetOffsetY = { it / 4 },
                        ),
                    ) {
                        // 主动留笺（Mind）；无留笺时空状态仅保留 Logo 与问候（建议卡已删除，与上游一致）。
                        QuietDeskNoteList(
                            dispatches = quietDeskDispatches,
                            compact = isCompactHeight,
                            onOpenDispatch = proactiveCallbacks.onOpenDispatch,
                            onDismissDispatch = proactiveCallbacks.onDismissDispatch,
                            modifier = Modifier.padding(
                                top = if (isCompactHeight) 14.dp else 24.dp,
                                start = 20.dp,
                                end = 20.dp,
                            ),
                        )
                    }
                },
            )
        }

        if (!isCharacterConversation) {
            QuietDeskFocusOverviewSheet(
                show = showFocusOverviewSheet,
                overview = focusOverview,
                onSelectBrief = { brief ->
                    showFocusOverviewSheet = false
                    activeBriefSlug = brief.slug
                    showBriefSheet = true
                },
                onDismiss = { showFocusOverviewSheet = false },
            )
            ProactiveOriginAndBriefSheet(
                show = showBriefSheet,
                originSummary = "",
                briefSlug = activeBriefSlug,
                loadBrief = proactiveCallbacks.onLoadBrief,
                exportBrief = proactiveCallbacks.onExportBriefToWorkspace,
                onDismiss = { showBriefSheet = false },
            )
        }
    }
}
