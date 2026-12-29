package io.github.qilaiwing.eta.ui.components.chat
import io.github.qilaiwing.eta.ui.coui.EtaIcons
import io.github.qilaiwing.eta.ui.components.chat.shell.ChatChipBorderAlpha
import io.github.qilaiwing.eta.ui.components.chat.shell.chatAboveCapsuleSurface

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.onConsumedWindowInsetsChanged
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusTarget
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.painter.ColorPainter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.itos.coui.backdrop.CouiBackdrop
import com.itos.coui.messageinput.CouiMessageInputAction
import com.itos.coui.messageinput.CouiMessageInputBarDefaults
import com.itos.coui.theme.CouiTheme
import io.github.qilaiwing.eta.R
import io.github.qilaiwing.eta.agent.voice.asr.SpeechInputController
import io.github.qilaiwing.eta.agent.voice.ui.EtaSpeechPhase
import io.github.qilaiwing.eta.data.repository.SpeechSettingsRepository
import io.github.qilaiwing.eta.ui.markdown.EditorialLineHeightStyle
import io.github.qilaiwing.eta.ui.components.chat.composer.ComposerGhostArgumentHint
import io.github.qilaiwing.eta.ui.components.chat.composer.ComposerTextFieldSyncEffect
import io.github.qilaiwing.eta.ui.components.chat.composer.composerHardwareKeyHandler
import io.github.qilaiwing.eta.ui.components.chat.composer.drawComposerInlineTokenPills
import io.github.qilaiwing.eta.ui.components.chat.composer.rememberComposerInputTransformation
import io.github.qilaiwing.eta.ui.components.chat.composer.rememberComposerOutputTransformation
import io.github.qilaiwing.eta.ui.model.AgentContextUsageUi
import io.github.qilaiwing.eta.ui.model.ComposerCallbacks
import io.github.qilaiwing.eta.ui.model.ComposerTriggerKind
import io.github.qilaiwing.eta.ui.model.ComposerUiState
import io.github.qilaiwing.eta.ui.model.PendingFileReferenceUi
import io.github.qilaiwing.eta.ui.model.PendingImageUi
import io.github.qilaiwing.eta.ui.model.QueuedMessageUi
import io.github.qilaiwing.eta.ui.components.SpeechDictationButton
import io.github.qilaiwing.eta.ui.components.SpeechDictationStatus
import io.github.qilaiwing.eta.ui.components.SpeechInlineErrorAction
import io.github.qilaiwing.eta.ui.components.formatSpeechElapsed
import io.github.qilaiwing.eta.ui.components.openSpeechSettings
import io.github.qilaiwing.eta.ui.components.openSystemAppSettings
import io.github.qilaiwing.eta.ui.components.rememberSpeechInput
import io.github.qilaiwing.eta.ui.components.rememberSpeechPermission
import io.github.qilaiwing.eta.ui.components.speechInlineErrorAction
import io.github.qilaiwing.eta.ui.coui.EtaButton
import io.github.qilaiwing.eta.ui.coui.EtaIcon
import io.github.qilaiwing.eta.ui.coui.EtaText
import io.github.qilaiwing.eta.ui.coui.EtaTheme
import io.github.qilaiwing.eta.ui.components.LocalChatImagePreviewer
import io.github.qilaiwing.eta.ui.components.LocalRoleplayChat
import io.github.qilaiwing.eta.ui.components.StatusError
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Agent 输入器：底部主胶囊与上方胶囊同款玻璃材质（圆角、渐变遮罩与操作位动画，见 EtaChatMessageInputBar）。
 * 主操作位按草稿状态切换：空草稿（非流式）显示语音听写（若启用），可发送内容存在时显示发送/保存，
 * 流式保留停止/发送双按钮与长按中断；上下文用量圆环放在胶囊内部主按钮左侧；
 * 队列条、附件条与编辑提示保留在胶囊上方。听写状态全部收进胶囊三槽（leading 取消、
 * trailing 波形计时、primary 完成），partial 经锚点写入器直接写进草稿，不再有上方听写胶囊。
 * 思考强度入口已移至顶栏模型选择弹窗。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun AgentChatInputBar(
    input: String,
    isCompacting: Boolean,
    contextUsage: AgentContextUsageUi,
    showContextUsage: Boolean,
    hasMessages: Boolean = showContextUsage,
    isStreaming: Boolean,
    pendingImages: List<PendingImageUi>,
    pendingFileReferences: List<PendingFileReferenceUi>,
    queuedMessages: List<QueuedMessageUi> = emptyList(),
    inputSyncVersion: Int = 0,
    focusInputOnSync: Boolean = true,
    isEditingMessage: Boolean,
    editHasLaterTurns: Boolean,
    preserveFollowingMessages: Boolean,
    onCompactContext: () -> Unit,
    canCompactContext: Boolean,
    onSubmit: (String) -> Unit,
    onInterruptAndSubmit: (String) -> Unit = onSubmit,
    onSteerQueuedMessage: (String) -> Unit = {},
    onRecallQueuedMessage: (String, String) -> Unit = { _, _ -> },
    onRemoveQueuedMessage: (String) -> Unit = {},
    onStop: () -> Unit,
    onAttachImage: (String) -> Unit,
    onRemoveImage: (String) -> Unit,
    onAttachFiles: (List<String>) -> Unit,
    onAttachFolder: (String) -> Unit,
    onAttachFilePath: (String) -> Unit,
    onRemoveFileReference: (String) -> Unit,
    onCancelMessageEdit: () -> Unit,
    placeholderOverride: String? = null,
    backdrop: CouiBackdrop? = null,
    header: @Composable () -> Unit = {},
    overlay: @Composable () -> Unit = {},
    topSafeInset: Dp = 0.dp,
    onInputChromeHeightChanged: (Int) -> Unit = {},
    onInternalAboveHeightChanged: (Int) -> Unit = {},
    composerState: ComposerUiState = ComposerUiState(),
    composerCallbacks: ComposerCallbacks = ComposerCallbacks.Empty,
    focusTracker: ChatInputFocusTracker? = null,
    modifier: Modifier = Modifier,
) {
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val hapticFeedback = LocalHapticFeedback.current
    val density = LocalDensity.current
    val focusRequester = remember { FocusRequester() }
    val latestComposerState by rememberUpdatedState(composerState)
    val latestComposerCallbacks by rememberUpdatedState(composerCallbacks)
    val textFieldState = rememberTextFieldState(initialText = input)
    val interactionSource = remember { MutableInteractionSource() }
    // 文本框焦点（COUI demo interactionSource.collectIsFocusedAsState 同款观察）：
    // 驱动占位符空闲/编辑双态、键盘收起清焦点，并回写脚手架做点外清焦点与编辑保底。
    val inputFocused by interactionSource.collectIsFocusedAsState()
    SideEffect { focusTracker?.focused = inputFocused }
    val speechSettings by remember { SpeechSettingsRepository.settingsFlow() }.collectAsStateWithLifecycle(initialValue = null)
    val recognitionEnabled = speechSettings?.recognitionEnabled == true
    val context = LocalContext.current
    // 听写锚点写入器：partial/final 直接写进草稿锚点段；取消/无 partial 错误回滚原选区。
    val anchorWriter = remember { SpeechDictationAnchorWriter() }
    // 生成开始自动完成听写时保留 partial 不发送、也不弹键盘。
    var suppressKeyboardOnResult by remember { mutableStateOf(false) }
    var keyboardWasVisibleBeforeDictation by remember { mutableStateOf(false) }
    // 点文本框自动完成时，结算（回滚或落字）后都要弹键盘进入编辑。
    var focusKeyboardAfterDictationSettle by remember { mutableStateOf(false) }
    // 麦克风权限被拒的行内提示：null 无提示，true 永久拒绝（带去系统设置），false 普通拒绝。
    var speechPermissionError by remember { mutableStateOf<Boolean?>(null) }
    var showAttachmentMenu by remember { mutableStateOf(false) }
    var showContextPopover by remember { mutableStateOf(false) }
    val focusInputAndShowKeyboard: () -> Unit = {
        // 输入框未暴露 FocusRequester：用前置 1dp 焦点哨兵接管焦点后按遍历顺序进入输入框。
        focusRequester.requestFocus()
        focusManager.moveFocus(FocusDirection.Next)
        keyboard?.show()
    }
    val applyAnchorEdit: (SpeechDictationAnchorWriter.SpeechAnchorEdit) -> Unit = { edit ->
        textFieldState.edit {
            replace(edit.replaceStart, edit.replaceEnd, edit.replacement)
            selection = TextRange(edit.selectionStart, edit.selectionEnd)
        }
    }
    val dictation = rememberSpeechInput(
        onHoldResult = { recognized ->
            val spoken = recognized.trim()
            if (suppressKeyboardOnResult) {
                // 听写中途生成开始：自动完成只把 final 落进草稿，不发送、不弹键盘。
                suppressKeyboardOnResult = false
                if (spoken.isNotEmpty()) {
                    anchorWriter.applyFinal(textFieldState.text.toString(), spoken)?.let(applyAnchorEdit)
                } else {
                    anchorWriter.rollback(textFieldState.text.toString())?.let(applyAnchorEdit)
                }
                return@rememberSpeechInput
            }
            if (spoken.isEmpty()) {
                anchorWriter.rollback(textFieldState.text.toString())?.let(applyAnchorEdit)
                return@rememberSpeechInput
            }
            // final 校对文本替换锚点段后发送整份草稿（detached 时发送用户已编辑的草稿）。
            anchorWriter.applyFinal(textFieldState.text.toString(), spoken)?.let(applyAnchorEdit)
            val toSubmit = textFieldState.text.toString().trim()
            textFieldState.clearText()
            if (latestComposerState.isPopupVisible) latestComposerCallbacks.onDismissPopup()
            if (toSubmit.isNotEmpty()) onSubmit(toSubmit)
        },
        onResult = { recognized ->
            val spoken = recognized.trim()
            if (spoken.isNotEmpty()) {
                anchorWriter.applyFinal(textFieldState.text.toString(), spoken)?.let(applyAnchorEdit)
            } else {
                anchorWriter.rollback(textFieldState.text.toString())?.let(applyAnchorEdit)
            }
            if (suppressKeyboardOnResult) {
                suppressKeyboardOnResult = false
            } else {
                // 完成听写后聚焦弹键盘，直接编辑识别结果。
                focusInputAndShowKeyboard()
            }
        },
    )
    val dictationState by dictation.state.collectAsStateWithLifecycle()
    val dictationActive = dictationState.active
    val isTapDictation = dictationActive && !dictationState.holdToTalk
    var holdCancelling by remember { mutableStateOf(false) }
    val isHoldingSpeech =
        dictationState.active && dictationState.holdToTalk &&
            dictationState.phase != EtaSpeechPhase.RECOGNIZING
    LaunchedEffect(isHoldingSpeech) {
        if (!isHoldingSpeech) holdCancelling = false
    }
    LaunchedEffect(isEditingMessage, recognitionEnabled) { dictation.cancel() }
    val onSpeechPermissionDenied: (Boolean) -> Unit = { permanent ->
        speechPermissionError = permanent
    }
    val requestSpeechTap = rememberSpeechPermission(onDenied = onSpeechPermissionDenied) {
        if (!isCompacting) dictation.start(holdToTalk = false)
    }
    var wasEditingMessage by remember { mutableStateOf(isEditingMessage) }
    var syncedVersion by remember { mutableIntStateOf(inputSyncVersion) }
    val draftText = textFieldState.text.toString()
    val canSend = textFieldState.text.isNotBlank() ||
        pendingImages.isNotEmpty() ||
        pendingFileReferences.isNotEmpty()

    // 听写状态观察：开始时捕获锚点、收键盘、关附件菜单与上下文 popover；
    // 结束时统一结算——结果回调已消费锚点则无事，取消（含生命周期 ON_STOP、开关关闭、
    // 编辑态等 UI 外 cancel）回滚 partial，错误时有 partial 保留文字、无 partial 回滚。
    // 只需布尔：derivedStateOf 使键盘动画逐帧变化时仅在显隐翻转时重组本层。
    val imeInsets = WindowInsets.ime
    val imeVisible by remember(density, imeInsets) {
        derivedStateOf { imeInsets.getBottom(density) > 0 }
    }
    val windowFocused = LocalWindowInfo.current.isWindowFocused
    // COUI demo：键盘收起且草稿为空时自动清焦点，空闲占位符与槽位随之回到空闲态；
    // 有草稿时保留焦点（收键盘只是让路，回来继续编辑不丢光标）。
    var imeWasVisible by remember { mutableStateOf(imeVisible) }
    LaunchedEffect(imeVisible) {
        if (shouldClearChatInputFocusOnImeHidden(
                wasImeVisible = imeWasVisible,
                imeVisible = imeVisible,
                hasText = draftText.isNotEmpty(),
                focused = inputFocused,
                windowFocused = windowFocused,
            )
        ) {
            focusManager.clearFocus()
        }
        imeWasVisible = imeVisible
    }
    var wasDictationActive by remember { mutableStateOf(false) }
    LaunchedEffect(dictationActive, dictationState.error) {
        if (dictationActive && !wasDictationActive) {
            wasDictationActive = true
            keyboardWasVisibleBeforeDictation = imeVisible
            val selection = textFieldState.selection
            anchorWriter.begin(draftText, selection.min, selection.max)
            speechPermissionError = null
            showAttachmentMenu = false
            showContextPopover = false
            if (latestComposerState.isPopupVisible) latestComposerCallbacks.onDismissPopup()
            keyboard?.hide()
        } else if (!dictationActive && (wasDictationActive || anchorWriter.armed)) {
            wasDictationActive = false
            suppressKeyboardOnResult = false
            val focusAfterSettle = focusKeyboardAfterDictationSettle
            focusKeyboardAfterDictationSettle = false
            if (anchorWriter.armed) {
                if (dictationState.error != null &&
                    anchorWriter.hasWrittenPartial &&
                    anchorWriter.lastWritten.isNotBlank()
                ) {
                    // 已有识别文字：保留在草稿里只行内提示错误，并弹键盘便于继续编辑。
                    anchorWriter.keepWritten()
                    focusInputAndShowKeyboard()
                } else {
                    anchorWriter.rollback(textFieldState.text.toString())?.let(applyAnchorEdit)
                    if (keyboardWasVisibleBeforeDictation || focusAfterSettle) {
                        focusInputAndShowKeyboard()
                    }
                }
            }
        }
    }
    // 流式 preview 全量快照段替换写入草稿，光标跟段尾；非流式引擎无 partial 时为 no-op。
    LaunchedEffect(dictationState.preview, dictationActive) {
        if (dictationActive) {
            anchorWriter.applyPreview(textFieldState.text.toString(), dictationState.preview)
                ?.let(applyAnchorEdit)
        }
    }
    // 听写中途生成开始：自动完成保留 partial，不发送（按住模式同样不走松手发送）。
    LaunchedEffect(isStreaming) {
        val current = dictation.state.value
        if (isStreaming && current.active) {
            // 已在识别中（松手已提交）也抑制发送/弹键盘，只把 final 落进草稿。
            suppressKeyboardOnResult = true
            if (current.phase != EtaSpeechPhase.RECOGNIZING) dictation.finish()
        }
    }
    // 计时从 LISTENING 起本地 1 秒 tick；STARTING 归零，RECOGNIZING 冻结。
    var dictationElapsedSeconds by remember { mutableIntStateOf(0) }
    LaunchedEffect(dictationActive, dictationState.phase) {
        when {
            dictationState.phase == EtaSpeechPhase.STARTING -> dictationElapsedSeconds = 0
            dictationState.phase == EtaSpeechPhase.LISTENING -> {
                while (true) {
                    delay(1_000)
                    dictationElapsedSeconds += 1
                }
            }
            !dictationActive -> dictationElapsedSeconds = 0
        }
    }
    // 行内错误 3.5 秒自动消失、打字消失，不常驻占高。
    val dismissInlineSpeechError: () -> Unit = {
        speechPermissionError = null
        if (dictation.state.value.error != null) dictation.cancel()
    }
    LaunchedEffect(dictationState.error, speechPermissionError) {
        // 未配置语音服务的提示是锚定卡片（带去设置按钮），不自动消失，等用户操作或外点关闭。
        val configurePrompt = dictationState.error != null && dictationState.configureAvailable
        if (!configurePrompt && (dictationState.error != null || speechPermissionError != null)) {
            delay(3_500)
            dismissInlineSpeechError()
        }
    }
    var lastDraftText by remember { mutableStateOf(draftText) }
    LaunchedEffect(draftText) {
        if (draftText != lastDraftText) {
            lastDraftText = draftText
            if (!dictationActive &&
                (dictationState.error != null || speechPermissionError != null)
            ) {
                dismissInlineSpeechError()
            }
        }
    }

    LaunchedEffect(isEditingMessage, inputSyncVersion) {
        // 编辑态与排队消息撤回由外部业务状态驱动；普通输入只保留在本地，避免每个字符把聊天舞台
        // 的消息流、滚动和 Markdown 一起带入重组。
        val versionChanged = inputSyncVersion != syncedVersion
        if (isEditingMessage || wasEditingMessage || versionChanged) {
            // 草稿被外部同步覆盖时锚点失效，先解除武装，避免结算回滚把旧 partial 写回来。
            anchorWriter.disarm()
            textFieldState.setTextAndPlaceCursorAtEnd(input)
        }
        if (isEditingMessage || (versionChanged && input.isNotEmpty() && focusInputOnSync)) {
            focusInputAndShowKeyboard()
        }
        wasEditingMessage = isEditingMessage
        syncedVersion = inputSyncVersion
    }

    // 斜杠命令/引用补全状态桥：snapshotFlow 推送草稿快照，消费控制器原子文本改写；
    // 听写锚点写入、外部同步与编辑态覆盖都会经同一 TextFieldState 被控制器 reconcile。
    ComposerTextFieldSyncEffect(
        textFieldState = textFieldState,
        composerState = composerState,
        callbacks = composerCallbacks,
    )

    val submitCurrentDraft: (Boolean) -> Unit = { interrupt ->
        if (canSend) {
            if (composerState.isPopupVisible) composerCallbacks.onDismissPopup()
            anchorWriter.disarm()
            suppressKeyboardOnResult = false
            dictation.cancel()
            val submittedText = textFieldState.text.toString()
            textFieldState.clearText()
            if (interrupt) {
                onInterruptAndSubmit(submittedText)
            } else {
                onSubmit(submittedText)
            }
        }
    }
    val latestSubmit by rememberUpdatedState(submitCurrentDraft)

    val showStreamingSend = isStreaming && !isCompacting && canSend && !dictationActive
    val showPrimaryStop = isStreaming && !showStreamingSend
    // 空草稿（非流式）主操作位显示语音听写；有文字或待发送附件时让位给发送。
    // 听写中钉位：partial 写进草稿后 canSend 翻真、或生成中途开始，都不能抢走完成位。
    val showSpeechPrimary = dictationActive || (!isStreaming && !canSend && recognitionEnabled)
    val showContextChip = showContextUsage && contextUsage.contextTokens != null
    // 槽位不变量（勿改）：左侧附件恒定（仅编辑态取消编辑/轻点听写取消借位，
    // 与上下文环无关）；上下文圆圈位置固定——有主操作时恒在 trailing，
    // 仅剩圆环且无主操作时在 primary。会话进行中打字插话
    // （showStreamingSend）同时需要停止 + 发送 + 圆环三个右侧位时，圆环留在
    // trailing 原位，停止移到圆环左侧的自绘第四槽（showExtraStopSlot，
    // overlay 承载点击/语义），不再把圆环塞进左侧附件位。
    // 编辑态 + 流式可发送占用前置（取消编辑）、trailing（停止）、primary（保存），
    // 此时无圆环位置（与旧行为一致）；听写中圆环让位给 trailing 波形计时。
    val contextAsPrimary = showContextChip && !showPrimaryStop && !canSend && !showSpeechPrimary
    val showExtraStopSlot = showStreamingSend && showContextChip && !isEditingMessage && !dictationActive
    val contextAsTrailing = showContextChip && !contextAsPrimary &&
        !(isEditingMessage && showStreamingSend) && !dictationActive
    LaunchedEffect(isEditingMessage) {
        if (isEditingMessage) showAttachmentMenu = false
    }
    // 附件菜单/长按附件快捷触发：聚焦弹键盘后由控制器在光标处插入触发符并弹出候选面板。
    val triggerComposerShortcut: (ComposerTriggerKind) -> Unit = { kind ->
        focusInputAndShowKeyboard()
        composerCallbacks.onTriggerShortcut(kind)
    }
    val character = LocalRoleplayChat.current
    // 占位符双态（COUI demo idle 判定）：空闲（无文字/未聚焦/键盘不可见）保留
    // 「交给 Eta 去完成 / 回复 Eta」类邀请文案，编辑中换短提示「输入消息…」；
    // 运行中「Eta 正在执行…」、听写、角色与宿主 override 优先级不变、始终优先于双态。
    val inputIdle = chatInputIsIdle(
        hasText = draftText.isNotEmpty(),
        focused = inputFocused,
        imeVisible = imeVisible,
    )
    val placeholderText = when {
        isHoldingSpeech && holdCancelling -> stringResource(R.string.speech_hold_release_to_cancel)
        isHoldingSpeech -> stringResource(R.string.voice_release_to_send)
        dictationActive && dictationState.holdToTalk ->
            stringResource(R.string.speech_hold_recognizing_send)
        isTapDictation && dictationState.phase == EtaSpeechPhase.STARTING ->
            stringResource(R.string.speech_dictation_connecting)
        isTapDictation && dictationState.phase == EtaSpeechPhase.RECOGNIZING ->
            stringResource(R.string.speech_dictation_recognizing)
        isTapDictation && dictationState.preview.isBlank() ->
            stringResource(R.string.speech_dictation_listening)
        // 角色对话的占位文字跟随角色，避免“交给 Eta”打断沉浸感。
        character != null && isStreaming -> stringResource(R.string.chat_character_typing, character.characterName)
        character != null -> stringResource(R.string.chat_character_input_hint, character.characterName)
        isStreaming -> stringResource(R.string.chat_eta_working)
        !placeholderOverride.isNullOrBlank() -> placeholderOverride
        hasMessages && inputIdle -> stringResource(R.string.chat_input_reply_hint)
        inputIdle -> stringResource(R.string.chat_input_hint)
        else -> stringResource(R.string.chat_input_editing_hint)
    }
    val dark = CouiTheme.isDark
    val baseColors = CouiMessageInputBarDefaults.colors(dark)
    val hintColor by animateColorAsState(
        targetValue = when {
            isHoldingSpeech && holdCancelling -> StatusError
            isHoldingSpeech -> EtaTheme.colors.primary
            else -> baseColors.hint
        },
        animationSpec = tween(durationMillis = 150),
        label = "input_hint_color",
    )
    val inputColors = baseColors.copy(hint = hintColor)
    // 与旧输入胶囊一致的正文排版；颜色仍由输入栏 colors 控制。
    val inputTextStyle = EtaTheme.textStyles.body1.copy(
        lineHeight = 22.sp,
        lineHeightStyle = EditorialLineHeightStyle,
    )
    val attachDescription = stringResource(R.string.ui_add_attachment_dba9e8)
    val cancelEditDescription = stringResource(R.string.ui_cancel_edit_c698df)
    val stopDescription = stringResource(R.string.chat_stop)
    val sendDescription = stringResource(R.string.chat_send)
    val saveDescription = stringResource(R.string.chat_save_message)
    val steerNowLabel = stringResource(R.string.chat_queue_steer_now)
    val speechDictationDescription = stringResource(R.string.speech_dictation)
    val speechDictationFinishDescription = stringResource(R.string.speech_dictation_finish)
    val speechHoldReleaseDescription = stringResource(R.string.voice_release_to_send)
    val speechHoldCancelDescription = stringResource(R.string.speech_hold_release_to_cancel)
    val speechPrimaryDescription = when {
        isHoldingSpeech && holdCancelling -> speechHoldCancelDescription
        isHoldingSpeech -> speechHoldReleaseDescription
        dictationState.active -> speechDictationFinishDescription
        else -> speechDictationDescription
    }
    val cancelDictationDescription = stringResource(R.string.speech_dictation_cancel)
    // trailing 状态播报：连接中 / 正在聆听 + 计时 / 正在识别。
    val dictationStatusDescription = when (dictationState.phase) {
        EtaSpeechPhase.STARTING -> stringResource(R.string.speech_dictation_connecting)
        EtaSpeechPhase.RECOGNIZING -> stringResource(R.string.speech_dictation_recognizing)
        else -> stringResource(R.string.speech_dictation_listening) +
            " " + formatSpeechElapsed(dictationElapsedSeconds)
    }
    val contextText = rememberContextUsageText(contextUsage)
    LaunchedEffect(showContextChip) {
        if (!showContextChip) showContextPopover = false
    }
    // 透明 Painter 仅用于让 COUI/fallback 操作位预留槽位与提供单一语义节点，视觉由胶囊内 overlay 绘制。
    val transparentPainter = remember { ColorPainter(Color.Transparent) }
    val contextAction = CouiMessageInputAction(
        icon = transparentPainter,
        contentDescription = contextText.description,
        onClick = { showContextPopover = !showContextPopover },
    )
    // 所有操作位都传透明 Painter：COUI/fallback 仅承载槽位几何、点击与无障碍语义，
    // 图标/听写/圆环统一由下方 overlay 按同一 COUI 动效规格绘制，两条渲染路径视觉与动画一致。
    val leadingAction: CouiMessageInputAction? = when {
        // 轻点听写中 leading 借位为取消（附件让位）；按住模式不借位。取消不受 isCompacting 禁用。
        isTapDictation -> CouiMessageInputAction(
            icon = transparentPainter,
            contentDescription = cancelDictationDescription,
            onClick = { dictation.cancel() },
            enabled = true,
        )
        isEditingMessage -> CouiMessageInputAction(
            icon = transparentPainter,
            contentDescription = cancelEditDescription,
            onClick = onCancelMessageEdit,
        )
        else -> CouiMessageInputAction(
            icon = transparentPainter,
            contentDescription = attachDescription,
            onClick = { showAttachmentMenu = true },
        )
    }
    val trailingAction = when {
        // 听写中 trailing 承载波形+计时状态（语义播报在此槽位），点击无动作。
        dictationActive -> CouiMessageInputAction(
            icon = transparentPainter,
            contentDescription = dictationStatusDescription,
            onClick = {},
            enabled = true,
        )
        // 第四槽在场时停止由 overlay 自绘槽承载，trailing 留给上下文圆环原位。
        showStreamingSend && !showExtraStopSlot -> CouiMessageInputAction(
            icon = transparentPainter,
            contentDescription = stopDescription,
            onClick = onStop,
        )
        contextAsTrailing -> contextAction
        else -> null
    }
    val speechPrimaryClick: () -> Unit = {
        if (dictationState.phase != EtaSpeechPhase.RECOGNIZING) {
            // 完成听写不受 isCompacting 阻拦；只有开始听写受其门控。
            if (dictationState.active) dictation.finish()
            else if (!isCompacting) requestSpeechTap()
        }
    }
    val primaryAction: CouiMessageInputAction? = when {
        // primary 优先级：听写完成 > 停止 > 发送。
        dictationActive -> CouiMessageInputAction(
            icon = transparentPainter,
            contentDescription = speechPrimaryDescription,
            onClick = speechPrimaryClick,
            enabled = dictationState.phase != EtaSpeechPhase.RECOGNIZING,
        )
        showPrimaryStop -> CouiMessageInputAction(
            icon = transparentPainter,
            contentDescription = stopDescription,
            onClick = onStop,
            enabled = true,
        )
        canSend -> CouiMessageInputAction(
            icon = transparentPainter,
            contentDescription = if (isEditingMessage && preserveFollowingMessages) {
                saveDescription
            } else {
                sendDescription
            },
            onClick = { submitCurrentDraft(false) },
            enabled = true,
        )
        showSpeechPrimary -> CouiMessageInputAction(
            icon = transparentPainter,
            contentDescription = speechPrimaryDescription,
            onClick = speechPrimaryClick,
            enabled = !isCompacting,
        )
        contextAsPrimary -> contextAction
        else -> null
    }

    // 槽位显隐与让位曲线（280ms FastOutSlowInEasing，与 COUI 原生规格一致）：
    // presence 驱动尾部左移 / 文本起止让位，overlay 的 AnimatedContent 用同曲线淡入缩放切图标。
    val leadingPresence by animateFloatAsState(
        targetValue = if (leadingAction != null) 1f else 0f,
        animationSpec = tween(ChatInputActionAnimationMillis, easing = ChatInputActionEasing),
        label = "chat_input_leading_presence",
    )
    val trailingPresence by animateFloatAsState(
        targetValue = if (trailingAction != null) 1f else 0f,
        animationSpec = tween(ChatInputActionAnimationMillis, easing = ChatInputActionEasing),
        label = "chat_input_trailing_presence",
    )
    val primaryPresence by animateFloatAsState(
        targetValue = if (primaryAction != null) 1f else 0f,
        animationSpec = tween(ChatInputActionAnimationMillis, easing = ChatInputActionEasing),
        label = "chat_input_primary_presence",
    )
    val textStart = chatInputTextStart(leadingPresence)
    // 右侧槽位宽度预留（防发送按钮出现带动界面）：主槽位恒预留（发送/语音/
    // 停止/圆环迟早占位），尾部槽位在有上下文圆环、听写或流式时预留，
    // 第四槽在流式+圆环时预留。打字使 canSend 翻真时 textEnd 目标不变，
    // 文本区宽度、圆环位置、消息列表底部 padding 全程不动；只有上下文/
    // 流式等状态本身变化时才走 280ms 连续让位动画吸收。
    val reserveTrailingSlot = showContextChip || dictationActive || isStreaming
    val reserveExtraStopSlot = isStreaming && showContextChip && !isEditingMessage
    val textEnd by animateDpAsState(
        targetValue = chatInputTextEnd(
            hasTrailingAction = reserveTrailingSlot,
            hasPrimaryAction = true,
        ) + if (reserveExtraStopSlot) {
            ChatCapsuleActionSize + ChatInputActionSpacing
        } else {
            0.dp
        },
        animationSpec = tween(ChatInputActionAnimationMillis, easing = ChatInputActionEasing),
        label = "chat_input_text_end",
    )
    // inputTransformation 负责 Token 原子删除/两步预删；outputTransformation 直接在
    // 文本框内部着色（升格后真机同样生效），底板/ghost 仍由下方同几何复测 overlay 绘制。
    val composerInputTransformation = rememberComposerInputTransformation(
        textFieldState = textFieldState,
        tokens = composerState.inlineTokens,
        armedTokenId = composerState.armedTokenId,
        onSyncInlineTokens = composerCallbacks.onSyncInlineTokens,
    )
    val composerOutputTransformation = rememberComposerOutputTransformation(
        tokens = composerState.inlineTokens,
        armedTokenId = composerState.armedTokenId,
    )
    val leadingOverlayState = when {
        isTapDictation -> ChatInputLeadingOverlay.CancelDictation
        isEditingMessage -> ChatInputLeadingOverlay.CancelEdit
        else -> ChatInputLeadingOverlay.Attach
    }
    val trailingOverlayState = when {
        dictationActive -> ChatInputTrailingOverlay.DictationStatus
        showStreamingSend && !showExtraStopSlot -> ChatInputTrailingOverlay.Stop
        contextAsTrailing -> ChatInputTrailingOverlay.ContextRing
        else -> ChatInputTrailingOverlay.None
    }
    val primaryOverlayState = when {
        dictationActive -> ChatInputPrimaryOverlay.Speech
        showPrimaryStop -> ChatInputPrimaryOverlay.Stop
        canSend -> ChatInputPrimaryOverlay.Send
        showSpeechPrimary -> ChatInputPrimaryOverlay.Speech
        contextAsPrimary -> ChatInputPrimaryOverlay.ContextRing
        else -> ChatInputPrimaryOverlay.None
    }

    val navigation = WindowInsets.navigationBars.only(WindowInsetsSides.Bottom)
    var consumedInsets by remember { mutableStateOf(WindowInsets(0, 0, 0, 0)) }
    val remainingNavBottomPx = navigation.exclude(consumedInsets).getBottom(density)
    var barSize by remember { mutableStateOf(IntSize.Zero) }
    // 输入栏容器窗口坐标：与槽位本地 bounds 合成圆环窗口锚点，供上下文统计卡定位。
    var barWindowBounds by remember { mutableStateOf(IntRect.Zero) }
    val primaryBounds = remember(barSize, remainingNavBottomPx, density) {
        computeChatInputPrimaryActionBounds(
            barWidthPx = barSize.width.toFloat(),
            barHeightPx = barSize.height.toFloat(),
            remainingNavBottomPx = remainingNavBottomPx.toFloat(),
            density = density.density,
        )
    }
    val leadingBounds = remember(barSize, remainingNavBottomPx, density) {
        computeChatInputLeadingActionBounds(
            barWidthPx = barSize.width.toFloat(),
            barHeightPx = barSize.height.toFloat(),
            remainingNavBottomPx = remainingNavBottomPx.toFloat(),
            density = density.density,
        )
    }
    // 尾部槽位布局位置恒按主槽位已预留计算，与 overlay/胶囊内让位一致，
    // 发送按钮出现时圆环不横移、按压命中区不跳。
    val trailingBounds = remember(barSize, remainingNavBottomPx, density) {
        computeChatInputTrailingActionBounds(
            barWidthPx = barSize.width.toFloat(),
            barHeightPx = barSize.height.toFloat(),
            remainingNavBottomPx = remainingNavBottomPx.toFloat(),
            density = density.density,
            primaryPresence = 1f,
        )
    }
    // 第四槽（停止）bounds：trailing 向左平移一个槽距（48dp 槽 + -10dp 间距 = 38dp）。
    val extraStopBounds = remember(trailingBounds, density, showExtraStopSlot) {
        if (!showExtraStopSlot || trailingBounds == Rect.Zero) {
            Rect.Zero
        } else {
            val pitchPx = with(density) {
                (ChatCapsuleActionSize + ChatInputActionSpacing).toPx()
            }
            trailingBounds.copy(
                left = trailingBounds.left - pitchPx,
                right = trailingBounds.right - pitchPx,
            )
        }
    }
    val composerTextMeasurer = rememberTextMeasurer()
    val baseComposerTextStyle = CouiMessageInputBarDefaults.textStyle()
    val composerResolvedTextStyle = remember(inputTextStyle, baseComposerTextStyle) {
        baseComposerTextStyle.merge(inputTextStyle)
    }
    val composerTextWidthPx = with(density) {
        (barSize.width - (ChatInputCapsuleHorizontalMargin * 2 + textStart + textEnd).roundToPx())
            .coerceAtLeast(0)
    }
    // 与胶囊内 BasicTextField 同宽同字体的复测 layout；超过 6 行后文本框内部滚动偏移
    // 不可知（无 scrollState 暴露），此时跳过 overlay 绘制而非错位绘制。
    val composerTextLayout = remember(draftText, composerTextWidthPx, composerResolvedTextStyle) {
        if (draftText.isEmpty() || composerTextWidthPx <= 0) {
            null
        } else {
            composerTextMeasurer.measure(
                text = AnnotatedString(draftText),
                style = composerResolvedTextStyle,
                constraints = Constraints(maxWidth = composerTextWidthPx),
            ).takeIf { it.lineCount <= 6 }
        }
    }
    val composerOverlayScrollState = rememberScrollState()
    val latestShowStreamingSend by rememberUpdatedState(showStreamingSend)
    val latestPrimaryBounds by rememberUpdatedState(primaryBounds)
    val latestLeadingBounds by rememberUpdatedState(leadingBounds)
    val latestTrailingBounds by rememberUpdatedState(trailingBounds)
    val latestExtraStopBounds by rememberUpdatedState(extraStopBounds)
    var pressedSlot by remember { mutableStateOf(ChatInputSlot.None) }
    // 按压反馈只在输入栏父 Box 上观察（Initial pass，不消费事件），避免 overlay 上的 pointerInput
    // 以兄弟节点身份抢走 COUI/fallback 透明槽位的点击命中；坐标几何与 COUI/fallback 槽位完全一致。
    val slotPressModifier = Modifier.pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            val slot = when {
                latestPrimaryBounds.contains(down.position) -> ChatInputSlot.Primary
                latestTrailingBounds.contains(down.position) -> ChatInputSlot.Trailing
                latestExtraStopBounds.contains(down.position) -> ChatInputSlot.ExtraStop
                latestLeadingBounds.contains(down.position) -> ChatInputSlot.Leading
                else -> ChatInputSlot.None
            }
            if (slot == ChatInputSlot.None) return@awaitEachGesture
            pressedSlot = slot
            try {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val change = event.changes.firstOrNull { it.id == down.id }
                    if (change == null || change.isConsumed || !change.pressed) break
                    val bounds = when (slot) {
                        ChatInputSlot.Primary -> latestPrimaryBounds
                        ChatInputSlot.Trailing -> latestTrailingBounds
                        ChatInputSlot.ExtraStop -> latestExtraStopBounds
                        ChatInputSlot.Leading -> latestLeadingBounds
                        ChatInputSlot.None -> Rect.Zero
                    }
                    if (!bounds.contains(change.position)) break
                }
            } finally {
                pressedSlot = ChatInputSlot.None
            }
        }
    }
    val longPressModifier = Modifier.pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            if (!latestShowStreamingSend || !latestPrimaryBounds.contains(down.position)) {
                return@awaitEachGesture
            }
            // 与旧自绘发送按钮一致：流式可发送时按住主发送位触发“中断并提交”，普通轻点仍走发送。
            val releasedEarly = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val change = event.changes.firstOrNull { it.id == down.id } ?: return@withTimeoutOrNull false
                    if (!change.pressed) return@withTimeoutOrNull false
                    if ((change.position - down.position).getDistance() > viewConfiguration.touchSlop) {
                        return@withTimeoutOrNull false
                    }
                }
                @Suppress("UNREACHABLE_CODE")
                false
            }
            if (releasedEarly == null) {
                hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
                latestSubmit(true)
                // 持续消费到抬手，避免主操作位在状态切换（发送→停止）后把长按误判成点击。
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    event.changes.forEach { it.consume() }
                    if (event.changes.none { it.pressed }) break
                }
            }
        }
    }

    // 长按附件位快捷触发 `/` 命令面板（上游 combinedClickable 长按的 COUI 对位）：
    // Initial pass 只观察，触发后消费到抬手，避免 COUI 前置槽位把长按误判为打开附件菜单。
    val latestLeadingIsAttach by rememberUpdatedState(
        leadingOverlayState == ChatInputLeadingOverlay.Attach,
    )
    val attachLongPressModifier = Modifier.pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            if (!latestLeadingIsAttach || !latestLeadingBounds.contains(down.position)) {
                return@awaitEachGesture
            }
            val releasedEarly = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val change = event.changes.firstOrNull { it.id == down.id }
                        ?: return@withTimeoutOrNull false
                    if (!change.pressed) return@withTimeoutOrNull false
                    if ((change.position - down.position).getDistance() > viewConfiguration.touchSlop) {
                        return@withTimeoutOrNull false
                    }
                }
                @Suppress("UNREACHABLE_CODE")
                false
            }
            if (releasedEarly == null) {
                hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                focusInputAndShowKeyboard()
                latestComposerCallbacks.onTriggerShortcut(ComposerTriggerKind.SLASH)
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    event.changes.forEach { it.consume() }
                    if (event.changes.none { it.pressed }) break
                }
            }
        }
    }

    // 轻点听写中点文本框：先自动完成再编辑（Initial pass 只观察不消费，焦点照常进入输入框；
    // 识别完成回调再弹键盘）。槽位区域的点击不触发，避免与取消/完成/状态槽冲突。
    val latestTapDictation by rememberUpdatedState(
        isTapDictation && dictationState.phase != EtaSpeechPhase.RECOGNIZING,
    )
    val dictationTextTapModifier = Modifier.pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            if (!latestTapDictation) return@awaitEachGesture
            if (latestPrimaryBounds.contains(down.position) ||
                latestTrailingBounds.contains(down.position) ||
                latestLeadingBounds.contains(down.position)
            ) {
                return@awaitEachGesture
            }
            var tapped = false
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                if ((change.position - down.position).getDistance() > viewConfiguration.touchSlop) break
                if (!change.pressed) {
                    tapped = true
                    break
                }
            }
            if (tapped && latestTapDictation) {
                focusKeyboardAfterDictationSettle = true
                keyboard?.hide()
                dictation.finish()
            }
        }
    }

    var internalAboveHeightPx by remember { mutableIntStateOf(0) }
    val latestOnChromeHeightChanged by rememberUpdatedState(onInputChromeHeightChanged)
    val topInsetPx = with(density) { ChatInputSurfaceTopInset.roundToPx() }
    // 表单最大高度按“内部胶囊条 + 输入栏”的净高度计算（不含外部 header/任务条，任务条另行叠加），
    // 与旧布局中 bottomChromeHeightPx 的语义保持一致。
    val inputChromeHeightPx = barSize.height + max(0, internalAboveHeightPx - topInsetPx)
    LaunchedEffect(inputChromeHeightPx) {
        if (inputChromeHeightPx > 0) latestOnChromeHeightChanged(inputChromeHeightPx)
    }
    val latestOnInternalAboveHeightChanged by rememberUpdatedState(onInternalAboveHeightChanged)
    LaunchedEffect(internalAboveHeightPx) {
        latestOnInternalAboveHeightChanged(internalAboveHeightPx)
    }

    EtaChatInputDeck(
        // 甲板（含上方胶囊条/表单/任务条）窗口边界回写脚手架：点甲板外才清焦点收键盘，
        // 点队列/附件/表单等输入铬件不误清（COUI demo 输入栏边界的 Eta 对位）。
        modifier = modifier.fillMaxWidth().onGloballyPositioned { coordinates ->
            if (coordinates.isAttached) {
                focusTracker?.boundsInWindow = coordinates.boundsInWindow()
            }
        },
        header = header,
        overlay = overlay,
        topSafeInsetPx = with(density) { topSafeInset.roundToPx() },
        internalAbove = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .onSizeChanged { internalAboveHeightPx = it.height },
            ) {
                AnimatedVisibility(
                    visible = queuedMessages.isNotEmpty(),
                    enter = fadeIn(tween(160)) + expandVertically(
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioNoBouncy,
                            stiffness = Spring.StiffnessMediumLow,
                        ),
                        expandFrom = Alignment.Bottom,
                    ),
                    exit = fadeOut(tween(100)) + shrinkVertically(tween(150)),
                ) {
                    AgentChatQueueStrip(
                        queuedMessages = queuedMessages,
                        backdrop = backdrop,
                        isStreaming = isStreaming,
                        onSteer = onSteerQueuedMessage,
                        onRecall = { id -> onRecallQueuedMessage(id, textFieldState.text.toString()) },
                        onRemove = onRemoveQueuedMessage,
                        modifier = Modifier.padding(
                            start = ChatInputAboveCapsuleHorizontalPadding,
                            end = ChatInputAboveCapsuleHorizontalPadding,
                            bottom = ChatInputAboveCapsuleGap,
                        ),
                    )
                }
                AnimatedVisibility(
                    visible = pendingFileReferences.isNotEmpty(),
                    enter = fadeIn(tween(180)) + expandVertically(
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioNoBouncy,
                            stiffness = Spring.StiffnessMediumLow,
                        ),
                        expandFrom = Alignment.Bottom,
                    ),
                    exit = fadeOut(tween(120)) + shrinkVertically(
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioNoBouncy,
                            stiffness = Spring.StiffnessMedium,
                        ),
                        shrinkTowards = Alignment.Bottom,
                    ),
                ) {
                    PendingFileReferenceStrip(
                        references = pendingFileReferences,
                        onRemoveReference = onRemoveFileReference,
                        modifier = Modifier.padding(
                            start = ChatInputAboveCapsuleHorizontalPadding,
                            end = ChatInputAboveCapsuleHorizontalPadding,
                            bottom = ChatInputAboveCapsuleGap,
                        ),
                    )
                }
                AnimatedVisibility(
                    visible = pendingImages.isNotEmpty(),
                    enter = fadeIn(tween(180)) + expandVertically(
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioNoBouncy,
                            stiffness = Spring.StiffnessMediumLow,
                        ),
                        expandFrom = Alignment.Bottom,
                    ),
                    exit = fadeOut(tween(120)) + shrinkVertically(
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioNoBouncy,
                            stiffness = Spring.StiffnessMedium,
                        ),
                        shrinkTowards = Alignment.Bottom,
                    ),
                ) {
                    PendingImageStrip(
                        images = pendingImages,
                        onRemoveImage = onRemoveImage,
                        modifier = Modifier.padding(
                            start = ChatInputAboveCapsuleHorizontalPadding,
                            end = ChatInputAboveCapsuleHorizontalPadding,
                            bottom = ChatInputAboveCapsuleGap,
                        ),
                    )
                }
                AnimatedVisibility(
                    visible = isEditingMessage,
                    enter = fadeIn(tween(160)),
                    exit = fadeOut(tween(100)) + shrinkVertically(tween(140)),
                ) {
                    Box(
                        modifier = Modifier.padding(
                            start = ChatInputAboveCapsuleHorizontalPadding,
                            end = ChatInputAboveCapsuleHorizontalPadding,
                            bottom = ChatInputAboveCapsuleGap,
                        ),
                    ) {
                        EtaText(
                            text = if (preserveFollowingMessages) {
                                stringResource(R.string.chat_edit_preserve_following)
                            } else if (editHasLaterTurns) {
                                stringResource(R.string.chat_edit_replace_later)
                            } else {
                                stringResource(R.string.chat_edit_replace_message)
                            },
                            style = EtaTheme.textStyles.footnote1,
                            color = EtaTheme.colors.onSurfaceVariantSummary,
                            modifier = Modifier
                                .chatAboveCapsuleSurface(backdrop = backdrop)
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                        )
                    }
                }

                // 胶囊上方仅保留流式可发送时的“中断并发送”提示；思考强度已移入顶栏模型弹窗，
                // 上下文用量与语音听写均已迁入胶囊内部操作位。
                AnimatedVisibility(
                    visible = showStreamingSend,
                    enter = fadeIn(tween(160)) + expandVertically(
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioNoBouncy,
                            stiffness = Spring.StiffnessMediumLow,
                        ),
                        expandFrom = Alignment.Bottom,
                    ),
                    exit = fadeOut(tween(100)) + shrinkVertically(tween(150)),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(
                                start = ChatInputAboveCapsuleHorizontalPadding,
                                end = ChatInputAboveCapsuleHorizontalPadding,
                                bottom = ChatInputAboveCapsuleGap,
                            ),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Spacer(modifier = Modifier.weight(1f))
                        StreamingInterruptChip(
                            label = steerNowLabel,
                            onClick = { submitCurrentDraft(true) },
                        )
                    }
                }
            }
        },
        inputBar = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .onConsumedWindowInsetsChanged { consumedInsets = it }
                    .onSizeChanged { barSize = it }
                    .onGloballyPositioned { coordinates ->
                        if (coordinates.isAttached) {
                            val bounds = coordinates.boundsInWindow()
                            barWindowBounds = IntRect(
                                left = bounds.left.roundToInt(),
                                top = bounds.top.roundToInt(),
                                right = bounds.right.roundToInt(),
                                bottom = bounds.bottom.roundToInt(),
                            )
                        }
                    }
                    .then(slotPressModifier)
                    .then(longPressModifier)
                    .then(attachLongPressModifier)
                    .then(dictationTextTapModifier)
                    // 物理键盘导航挂在输入栏容器 preview 阶段，焦点在胶囊文本框时即可拦截。
                    .composerHardwareKeyHandler(
                        isPopupVisible = composerState.isPopupVisible,
                        isComposing = { textFieldState.composition != null },
                        callbacks = composerCallbacks,
                    ),
            ) {
                // 1dp 焦点哨兵位于胶囊之前；外部同步/进入编辑态时借此把焦点移入 COUI 输入框。
                Box(
                    modifier = Modifier
                        .size(1.dp)
                        .focusRequester(focusRequester)
                        .focusTarget(),
                )
                if (!isEditingMessage && !isTapDictation) {
                    val anchorOffsetYDp = with(density) { remainingNavBottomPx.toDp() } + 21.dp
                    // 透明锚点与 COUI 前置附件位几何重合，但声明在输入栏之前（z 序更低），
                    // 其 couiMenuAnchor 只记录锚点坐标，不会拦截上方 COUI 操作位的点击命中。
                    AgentAttachmentPickerMenu(
                        expanded = showAttachmentMenu,
                        onExpandedChange = { showAttachmentMenu = it },
                        onAttachImage = onAttachImage,
                        onAttachFiles = onAttachFiles,
                        onAttachFolder = onAttachFolder,
                        onAttachFilePath = onAttachFilePath,
                        onTriggerReference = { triggerComposerShortcut(ComposerTriggerKind.AT) },
                        onTriggerCommand = { triggerComposerShortcut(ComposerTriggerKind.SLASH) },
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .offset(x = 22.dp, y = -anchorOffsetYDp)
                            .size(40.dp)
                            .clearAndSetSemantics {},
                    )
                }
                EtaChatMessageInputBar(
                    modifier = Modifier.fillMaxWidth(),
                    state = textFieldState,
                    onSubmit = { submitCurrentDraft(false) },
                    enabled = true,
                    dark = dark,
                    backdrop = backdrop,
                    colors = inputColors,
                    placeholder = placeholderText,
                    textStyle = inputTextStyle,
                    placeholderStyle = inputTextStyle,
                    leadingAction = leadingAction,
                    trailingAction = trailingAction,
                    primaryAction = primaryAction,
                    interactionSource = interactionSource,
                    leadingPresence = leadingPresence,
                    trailingPresence = trailingPresence,
                    primaryPresence = primaryPresence,
                    layoutPrimaryPresence = 1f,
                    textStart = textStart,
                    textEnd = textEnd,
                    inputTransformation = composerInputTransformation,
                    outputTransformation = composerOutputTransformation,
                )
                // Token 底板/ghost 参数提示 overlay：按胶囊几何（28dp 顶部留白、
                // 16dp 边距、textStart/textEnd 让位、文本垂直居中）与复测 layout 对齐绘制；
                // 不挂 pointerInput、不声明语义，不拦截文本框与操作位命中。
                if (composerTextLayout != null &&
                    (composerState.inlineTokens.isNotEmpty() || composerState.ghostArgumentHint != null)
                ) {
                    val capsuleHeightPx = barSize.height - topInsetPx -
                        with(density) { ChatInputSurfaceBottomInset.roundToPx() } - remainingNavBottomPx
                    val textTopOffsetPx = topInsetPx +
                        ((capsuleHeightPx - composerTextLayout.size.height) / 2).coerceAtLeast(0)
                    Box(
                        modifier = Modifier
                            .offset(
                                x = ChatInputCapsuleHorizontalMargin + textStart,
                                y = with(density) { textTopOffsetPx.toDp() },
                            )
                            .width(with(density) { composerTextWidthPx.toDp() })
                            .height(with(density) { composerTextLayout.size.height.toDp() })
                            .clearAndSetSemantics {}
                            .drawComposerInlineTokenPills(
                                textLayoutResultProvider = { composerTextLayout },
                                scrollState = composerOverlayScrollState,
                                tokens = composerState.inlineTokens,
                                armedTokenId = composerState.armedTokenId,
                                primaryColor = EtaTheme.colors.primary,
                                isDark = dark,
                            )
                    ) {
                        ComposerGhostArgumentHint(
                            hint = composerState.ghostArgumentHint,
                            leadingCommandToken = composerState.claimedCommandToken,
                            textLayoutResult = composerTextLayout,
                            scrollState = composerOverlayScrollState,
                            textStyle = inputTextStyle,
                        )
                    }
                }
                // 操作位视觉层：仅绘制图标/听写/上下文环，不声明语义也不消费点击；
                // 命中与无障碍由下方 COUI/fallback 透明操作位统一承载，避免重复可点击节点。
                ChatInputActionOverlays(
                    leadingState = leadingOverlayState,
                    trailingState = trailingOverlayState,
                    primaryState = primaryOverlayState,
                    leadingPressed = pressedSlot == ChatInputSlot.Leading,
                    trailingPressed = pressedSlot == ChatInputSlot.Trailing,
                    primaryPressed = pressedSlot == ChatInputSlot.Primary,
                    extraStopVisible = showExtraStopSlot,
                    extraStopPressed = pressedSlot == ChatInputSlot.ExtraStop,
                    extraStopDescription = stopDescription,
                    onExtraStop = onStop,
                    // overlay 内 primaryPresence 只驱动尾部/第四槽横向让位：
                    // 主槽位已预留，恒按 1 布局，发送出现时圆环/停止不横移；
                    // 图标本身仍由 AnimatedContent 做 demo 同款淡入缩放。
                    primaryPresence = 1f,
                    textStart = textStart,
                    textEnd = textEnd,
                    remainingNavBottomPx = remainingNavBottomPx,
                    contentColor = inputColors.content,
                    contextUsage = contextUsage,
                    dictation = dictation,
                    // 听写进行中按钮手势不受 isCompacting 禁用（取消/完成/按住拖出取消都要可用）。
                    speechEnabled = !isCompacting || dictationActive,
                    dictationElapsedSeconds = dictationElapsedSeconds,
                    holdCancelling = holdCancelling,
                    onHoldCancellingChange = { holdCancelling = it },
                    onSpeechPermissionDenied = onSpeechPermissionDenied,
                    modifier = Modifier.matchParentSize(),
                )
                // 行内错误：胶囊底部小字 overlay，不占高；3.5 秒自动消失、打字消失。
                val inlineErrorMessage = dictationState.error ?: when (speechPermissionError) {
                    true -> stringResource(R.string.speech_mic_permission_permanent)
                    false -> stringResource(R.string.speech_mic_permission)
                    null -> null
                }
                if (inlineErrorMessage != null) {
                    val errorAction = if (dictationState.error != null) {
                        speechInlineErrorAction(dictationState.errorCode, dictationState.configureAvailable)
                    } else if (speechPermissionError == true) {
                        SpeechInlineErrorAction.SYSTEM_SETTINGS
                    } else {
                        SpeechInlineErrorAction.NONE
                    }
                    if (errorAction == SpeechInlineErrorAction.SPEECH_SETTINGS) {
                        // 未设置语音 API：锚定语音按钮上方弹卡片（与上下文弹窗同外壳），
                        // 不再贴胶囊底部小字；文案说清缺什么、去哪设置，按钮直达语音设置。
                        ChatStatsPopoverPopup(
                            expanded = true,
                            onDismissRequest = dismissInlineSpeechError,
                            capturedAnchor = contextRingWindowAnchor(barWindowBounds, primaryBounds),
                            minWidth = 240.dp,
                            maxWidth = 300.dp,
                        ) {
                            EtaText(
                                text = stringResource(R.string.speech_not_configured_title),
                                style = EtaTheme.textStyles.headline2,
                                fontWeight = FontWeight.SemiBold,
                                color = EtaTheme.colors.onSurface,
                            )
                            Spacer(Modifier.height(6.dp))
                            EtaText(
                                text = stringResource(R.string.speech_not_configured_body),
                                style = EtaTheme.textStyles.body2.copy(lineHeight = 20.sp),
                                color = EtaTheme.colors.onSurfaceVariantSummary,
                            )
                            Spacer(Modifier.height(4.dp))
                            EtaText(
                                text = inlineErrorMessage,
                                style = EtaTheme.textStyles.footnote1,
                                color = StatusError,
                            )
                            Spacer(Modifier.height(12.dp))
                            EtaButton(
                                text = stringResource(R.string.speech_not_configured_action),
                                onClick = {
                                    openSpeechSettings(context)
                                    dismissInlineSpeechError()
                                },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    } else Row(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(
                                start = 24.dp,
                                end = 24.dp,
                                bottom = ChatInputSurfaceBottomInset +
                                    with(density) { remainingNavBottomPx.toDp() } - 10.dp,
                            )
                            .clip(CircleShape)
                            .background(EtaTheme.colors.surfaceContainerHigh)
                            .border(
                                0.5.dp,
                                EtaTheme.colors.outline.copy(alpha = ChatChipBorderAlpha),
                                CircleShape,
                            )
                            .semantics { liveRegion = LiveRegionMode.Polite }
                            .padding(horizontal = 10.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        EtaText(
                            text = inlineErrorMessage,
                            style = EtaTheme.textStyles.footnote1.copy(
                                fontSize = 11.sp,
                                lineHeight = 14.sp,
                            ),
                            color = StatusError,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (errorAction != SpeechInlineErrorAction.NONE) {
                            EtaText(
                                text = stringResource(
                                    if (errorAction == SpeechInlineErrorAction.SPEECH_SETTINGS) {
                                        R.string.speech_open_settings
                                    } else {
                                        R.string.speech_open_system_settings
                                    },
                                ),
                                style = EtaTheme.textStyles.footnote1.copy(
                                    fontSize = 11.sp,
                                    lineHeight = 14.sp,
                                    fontWeight = FontWeight.Medium,
                                ),
                                color = EtaTheme.colors.primary,
                                maxLines = 1,
                                modifier = Modifier.clickable {
                                    if (errorAction == SpeechInlineErrorAction.SPEECH_SETTINGS) {
                                        openSpeechSettings(context)
                                    } else {
                                        openSystemAppSettings(context)
                                    }
                                    dismissInlineSpeechError()
                                },
                            )
                        }
                    }
                }
            }
        },
    )
    if (showContextChip) {
        // 圆环所在槽位（primary/trailing，位置固定）的窗口锚点；
        // 统计卡据此居中于圆环上方，不再锚到整个输入甲板贴左下。
        val contextRingSlotBounds = when {
            contextAsPrimary -> primaryBounds
            contextAsTrailing -> trailingBounds
            else -> null
        }
        ContextUsageStatsPopoverPopup(
            usage = contextUsage,
            summaryText = contextText.summary,
            detailText = contextText.detail,
            canCompact = canCompactContext && !isStreaming,
            onCompact = onCompactContext,
            onDismissRequest = { showContextPopover = false },
            show = showContextPopover && !dictationActive,
            capturedAnchor = contextRingWindowAnchor(barWindowBounds, contextRingSlotBounds),
        )
    }
}

private enum class ChatInputSlot {
    None,
    Leading,
    Trailing,
    Primary,
    ExtraStop,
}

private enum class ChatInputLeadingOverlay {
    Attach,
    CancelEdit,
    CancelDictation,
}

private enum class ChatInputTrailingOverlay {
    None,
    Stop,
    DictationStatus,
    ContextRing,
}

private enum class ChatInputPrimaryOverlay {
    None,
    Speech,
    Send,
    Stop,
    ContextRing,
}

/**
 * 操作槽按压反馈容器：只负责绘制（按压状态由输入栏父 Box 的单一指针观察器下发，overlay 自身不挂 pointerInput，
 * 不会抢走下方 COUI/fallback 透明操作位的点击命中）。按下时整槽轻微缩放到 0.94 并在图标后绘制 40dp 中性圆底
 * （不透明度 0.08），松手弹性回弹，不改变布局；COUI 真机路径与 Robolectric fallback 共用同一份按压/回弹视觉。
 */
@Composable
private fun ChatInputSlotPressVisual(
    pressed: Boolean,
    feedbackColor: Color,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val pressProgress by animateFloatAsState(
        targetValue = if (pressed) 1f else 0f,
        animationSpec = if (pressed) {
            tween(durationMillis = ChatInputActionPressDownMillis, easing = ChatInputActionEasing)
        } else {
            ChatInputActionReleaseSpring
        },
        label = "chat_input_slot_press_progress",
    )
    Box(
        modifier = modifier
            .graphicsLayer {
                val scale = chatInputPressedScale(pressProgress)
                scaleX = scale
                scaleY = scale
            }
            .drawBehind {
                val amount = pressProgress.coerceIn(0f, 1f)
                if (amount > 0.005f) {
                    val diameterPx = chatInputPressFeedbackDiameterDp(amount).dp.toPx()
                    drawCircle(
                        color = feedbackColor.copy(
                            alpha = feedbackColor.alpha * ChatInputActionPressFeedbackAlpha * amount,
                        ),
                        radius = diameterPx / 2f,
                    )
                }
            },
        contentAlignment = Alignment.Center,
        content = content,
    )
}

@Composable
private fun ChatInputSlotIcon(
    icon: ImageVector,
    tint: Color,
    modifier: Modifier = Modifier,
    pressed: Boolean = false,
    interactive: Boolean = true,
) {
    if (interactive) {
        ChatInputSlotPressVisual(pressed = pressed, modifier = modifier, feedbackColor = tint) {
            EtaIcon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(ChatInputActionIconSize),
                tint = tint,
            )
        }
    } else {
        Box(modifier = modifier, contentAlignment = Alignment.Center) {
            EtaIcon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(ChatInputActionIconSize),
                tint = tint,
            )
        }
    }
}

@Composable
private fun ChatInputSlotRing(
    usage: AgentContextUsageUi,
    tint: Color,
    modifier: Modifier = Modifier,
    pressed: Boolean = false,
    interactive: Boolean = true,
) {
    if (interactive) {
        ChatInputSlotPressVisual(pressed = pressed, modifier = modifier, feedbackColor = tint) {
            ContextUsageRingIndicator(usage = usage, modifier = Modifier.size(ChatInputContextRingSize))
        }
    } else {
        Box(modifier = modifier, contentAlignment = Alignment.Center) {
            ContextUsageRingIndicator(usage = usage, modifier = Modifier.size(ChatInputContextRingSize))
        }
    }
}

/**
 * 操作位 overlay：几何与输入胶囊一致（胶囊内 16dp 边距、28dp 顶部留白、底部 16dp+导航栏），
 * 并复用上层同一份 presence/textStart/textEnd 动画值；AnimatedContent 负责图标/听写/圆环淡入淡出 + 0.8↔1 缩放。
 */
@Composable
private fun ChatInputActionOverlays(
    leadingState: ChatInputLeadingOverlay,
    trailingState: ChatInputTrailingOverlay,
    primaryState: ChatInputPrimaryOverlay,
    leadingPressed: Boolean,
    trailingPressed: Boolean,
    primaryPressed: Boolean,
    extraStopVisible: Boolean,
    extraStopPressed: Boolean,
    extraStopDescription: String,
    onExtraStop: () -> Unit,
    primaryPresence: Float,
    textStart: Dp,
    textEnd: Dp,
    remainingNavBottomPx: Int,
    contentColor: Color,
    contextUsage: AgentContextUsageUi,
    dictation: SpeechInputController,
    speechEnabled: Boolean,
    dictationElapsedSeconds: Int,
    holdCancelling: Boolean,
    onHoldCancellingChange: (Boolean) -> Unit,
    onSpeechPermissionDenied: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    Box(
        modifier = modifier.padding(
            start = ChatInputCapsuleHorizontalMargin,
            top = ChatInputSurfaceTopInset,
            end = ChatInputCapsuleHorizontalMargin,
            bottom = ChatInputSurfaceBottomInset + with(density) { remainingNavBottomPx.toDp() },
        ),
    ) {
        // 前置槽位：裁剪宽度随 textStart 动画展开，与 COUI 的 leading 容器一致。
        Box(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .width(textStart)
                .height(ChatInputCapsuleMinHeight)
                .clipToBounds(),
        ) {
            AnimatedContent(
                targetState = leadingState,
                transitionSpec = { chatInputSlotTransitionSpec() },
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .wrapContentSize(Alignment.BottomStart, unbounded = true)
                    .padding(start = ChatInputLeadingActionStart, bottom = ChatInputLeadingActionBottom)
                    .size(ChatInputLeadingActionSize),
                label = "chat_input_leading_slot",
            ) { state ->
                when (state) {
                    ChatInputLeadingOverlay.Attach -> ChatInputSlotIcon(
                        icon = EtaIcons.Paperclip,
                        tint = contentColor,
                        modifier = Modifier.size(ChatInputLeadingActionSize),
                        pressed = leadingPressed,
                    )
                    ChatInputLeadingOverlay.CancelEdit -> ChatInputSlotIcon(
                        icon = EtaIcons.Close1,
                        tint = contentColor,
                        modifier = Modifier.size(ChatInputLeadingActionSize),
                        pressed = leadingPressed,
                    )
                    ChatInputLeadingOverlay.CancelDictation -> ChatInputSlotIcon(
                        icon = EtaIcons.Close1,
                        tint = contentColor,
                        modifier = Modifier.size(ChatInputLeadingActionSize),
                        pressed = leadingPressed,
                    )
                }
            }
        }
        // 尾部 + 主操作槽位：共享 textEnd 裁剪区；尾部随主操作 presence 向左让位 38dp。
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .width(textEnd)
                .height(ChatInputCapsuleMinHeight)
                .clipToBounds(),
        ) {
            // 第四槽（停止）：流式打字插话时圆环留在 trailing 原位、附件恒定，
            // 停止落到圆环左侧一个槽距处；COUI 无此槽位，点击/语义由此自绘槽承载，
            // 按压反馈仍由父 Box 观察器按 extraStopBounds 下发。停止只留红色图标，
            // 无圆形底盘/遮罩（按压时的中性反馈圆与其余槽位一致）。
            AnimatedContent(
                targetState = extraStopVisible,
                transitionSpec = { chatInputSlotTransitionSpec() },
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .wrapContentSize(Alignment.BottomEnd, unbounded = true)
                    .padding(end = ChatInputActionsEnd, bottom = ChatInputActionsBottom)
                    .offset(
                        x = chatInputTrailingActionOffsetX(primaryPresence) -
                            (ChatCapsuleActionSize + ChatInputActionSpacing),
                    )
                    .size(ChatCapsuleActionSize),
                label = "chat_input_extra_stop_slot",
            ) { visible ->
                if (visible) {
                    val extraStopInteraction = remember { MutableInteractionSource() }
                    // 退场立即释放点击与无障碍（COUI MessageAction 同款）：目标态已隐藏时
                    // 只留红色图标交叉淡出，不再可点、不再播报，避免 280ms 过渡期误触停止。
                    val interactive = visible == extraStopVisible
                    Box(
                        modifier = Modifier
                            .size(ChatCapsuleActionSize)
                            .then(
                                if (interactive) {
                                    Modifier.clickable(
                                        interactionSource = extraStopInteraction,
                                        indication = null,
                                        role = Role.Button,
                                        onClick = onExtraStop,
                                    ).semantics { contentDescription = extraStopDescription }
                                } else {
                                    Modifier.clearAndSetSemantics {}
                                },
                            ),
                    ) {
                        ChatInputSlotIcon(
                            icon = EtaIcons.Stop,
                            tint = EtaTheme.colors.error,
                            modifier = Modifier.size(ChatCapsuleActionSize),
                            pressed = extraStopPressed,
                        )
                    }
                }
            }
            AnimatedContent(
                targetState = trailingState,
                transitionSpec = { chatInputSlotTransitionSpec() },
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .wrapContentSize(Alignment.BottomEnd, unbounded = true)
                    .padding(end = ChatInputActionsEnd, bottom = ChatInputActionsBottom)
                    .offset(x = chatInputTrailingActionOffsetX(primaryPresence))
                    .size(ChatCapsuleActionSize),
                label = "chat_input_trailing_slot",
            ) { state ->
                when (state) {
                    // 停止只留红色图标，无圆形底盘/遮罩。
                    ChatInputTrailingOverlay.Stop -> ChatInputSlotIcon(
                        icon = EtaIcons.Stop,
                        tint = EtaTheme.colors.error,
                        modifier = Modifier.size(ChatCapsuleActionSize),
                        pressed = trailingPressed,
                    )
                    ChatInputTrailingOverlay.ContextRing -> ChatInputSlotRing(
                        usage = contextUsage,
                        tint = contentColor,
                        modifier = Modifier.size(ChatCapsuleActionSize),
                        pressed = trailingPressed,
                    )
                    // 波形+计时（STARTING 为连接中）；退场阶段同样绘制以便交叉淡出。
                    ChatInputTrailingOverlay.DictationStatus -> SpeechDictationStatus(
                        controller = dictation,
                        elapsedSeconds = dictationElapsedSeconds,
                        holdCancelling = holdCancelling,
                        modifier = Modifier.size(ChatCapsuleActionSize),
                    )
                    ChatInputTrailingOverlay.None -> Unit
                }
            }
            AnimatedContent(
                targetState = primaryState,
                transitionSpec = { chatInputSlotTransitionSpec() },
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .wrapContentSize(Alignment.BottomEnd, unbounded = true)
                    .padding(end = ChatInputActionsEnd, bottom = ChatInputActionsBottom)
                    .size(ChatCapsuleActionSize),
                label = "chat_input_primary_slot",
            ) { state ->
                when (state) {
                    ChatInputPrimaryOverlay.Send -> ChatInputSlotIcon(
                        icon = EtaIcons.Send,
                        tint = contentColor,
                        modifier = Modifier.size(ChatCapsuleActionSize),
                        pressed = primaryPressed,
                    )
                    // 停止只留红色图标，无圆形底盘/遮罩；上下文圆圈保留原色。
                    ChatInputPrimaryOverlay.Stop -> ChatInputSlotIcon(
                        icon = EtaIcons.Stop,
                        tint = EtaTheme.colors.error,
                        modifier = Modifier.size(ChatCapsuleActionSize),
                        pressed = primaryPressed,
                    )
                    ChatInputPrimaryOverlay.ContextRing -> ChatInputSlotRing(
                        usage = contextUsage,
                        tint = contentColor,
                        modifier = Modifier.size(ChatCapsuleActionSize),
                        pressed = primaryPressed,
                    )
                    // 仅当前语音槽位挂载真实 SpeechDictationButton；退场阶段改为无手势的纯视觉图标，
                    // 避免顶层淡出的 pointerInput 节点在 280ms 过渡期间拦截下方新发送/停止按钮的点击命中。
                    // 退场图标沿用与语音按钮相同的 24dp glyph 与 content 色调，交叉过渡中尺寸不跳变。
                    ChatInputPrimaryOverlay.Speech -> if (state == primaryState) {
                        SpeechDictationButton(
                            controller = dictation,
                            enabled = speechEnabled,
                            holdCancelling = holdCancelling,
                            onHoldCancellingChange = onHoldCancellingChange,
                            onPermissionDenied = onSpeechPermissionDenied,
                            includeSemantics = false,
                            contentColor = contentColor,
                        )
                    } else {
                        ChatInputSlotIcon(
                            icon = EtaIcons.Mic,
                            tint = contentColor,
                            modifier = Modifier.size(ChatCapsuleActionSize),
                            interactive = false,
                        )
                    }
                    ChatInputPrimaryOverlay.None -> Unit
                }
            }
        }
    }
}

/** 流式可发送时的可发现入口：轻点即中断当前生成并提交草稿，与长按主发送位等价。 */
@Composable
private fun StreamingInterruptChip(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = EtaTheme.colors
    val isDark = colors.surface.luminance() < 0.5f
    val interactionSource = remember { MutableInteractionSource() }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .heightIn(min = 30.dp)
            .clip(CircleShape)
            .background(
                colors.primary.copy(alpha = if (isDark) 0.18f else 0.10f),
                CircleShape,
            )
            .border(
                0.5.dp,
                colors.primary.copy(alpha = ChatChipBorderAlpha),
                CircleShape,
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = 10.dp, vertical = 5.dp),
    ) {
        EtaIcon(
            imageVector = EtaIcons.Send,
            contentDescription = null,
            modifier = Modifier.size(14.dp),
            tint = colors.primary,
        )
        Spacer(modifier = Modifier.width(5.dp))
        EtaText(
            text = label,
            style = EtaTheme.textStyles.footnote1.copy(
                fontSize = 12.5.sp,
                lineHeight = 16.sp,
                fontWeight = FontWeight.Medium,
            ),
            color = colors.primary,
            maxLines = 1,
        )
    }
}

@Composable
private fun PendingImageStrip(
    images: List<PendingImageUi>,
    onRemoveImage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState()
    val imagePreviewer = LocalChatImagePreviewer.current
    val itemBounds = remember { HashMap<String, Rect>() }
    var previousCount by remember { mutableIntStateOf(images.size) }
    LaunchedEffect(images.size) {
        if (images.size > previousCount && images.isNotEmpty()) {
            listState.animateScrollToItem(images.lastIndex)
        }
        previousCount = images.size
    }
    LazyRow(
        state = listState,
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        itemsIndexed(
            items = images,
            key = { _, item -> item.id },
        ) { index, image ->
            Box(
                modifier = Modifier
                    .animateItem(
                        fadeInSpec = null,
                        placementSpec = spring(
                            dampingRatio = Spring.DampingRatioNoBouncy,
                            stiffness = Spring.StiffnessMediumLow,
                        ),
                        fadeOutSpec = tween(durationMillis = 120),
                    )
                    .attachmentItemEntrance()
                    .size(64.dp)
                    .onGloballyPositioned { coords ->
                        if (coords.isAttached) itemBounds[image.id] = coords.boundsInWindow()
                    }
                    .graphicsLayer {
                        alpha = if (imagePreviewer?.isPresenting(PendingImagesGroupKey, index) == true) 0f else 1f
                    }
                    .clip(RoundedCornerShape(12.dp))
                    .background(EtaTheme.colors.surfaceContainer)
                    .border(
                        width = 0.5.dp,
                        color = EtaTheme.colors.outline.copy(alpha = ChatChipBorderAlpha),
                        shape = RoundedCornerShape(12.dp),
                    )
                    .then(
                        if (imagePreviewer != null) {
                            Modifier.clickable {
                                imagePreviewer.open(
                                    images = images.map { it.dataUrl },
                                    initialIndex = index,
                                    groupKey = PendingImagesGroupKey,
                                    sourceBoundsProvider = { page -> images.getOrNull(page)?.let { itemBounds[it.id] } },
                                    sourceCornerRadius = 12.dp,
                                )
                            }
                        } else {
                            Modifier
                        },
                    ),
            ) {
                rememberDataUrlBitmap(image.dataUrl)?.let { bitmap ->
                    Image(
                        bitmap = bitmap,
                        contentDescription = stringResource(R.string.chat_view_image),
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop,
                    )
                }
                // 可见圆点保持小巧，触控区放大到右上角 32dp，避免误触缩略图。
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .size(32.dp)
                        .clickable(interactionSource = null, indication = null) { onRemoveImage(image.id) },
                    contentAlignment = Alignment.TopEnd,
                ) {
                    Box(
                        modifier = Modifier
                            .padding(4.dp)
                            .size(18.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.58f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        EtaIcon(
                            imageVector = EtaIcons.Close1,
                            contentDescription = stringResource(R.string.ui_remove_image_089db3),
                            modifier = Modifier.size(11.dp),
                            tint = Color.White,
                        )
                    }
                }
            }
        }
    }
}

private const val PendingImagesGroupKey = "pending_images_strip"
