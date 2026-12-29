package io.github.qilaiwing.eta.ui.screens.memory

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.itos.coui.button.CouiButtonStyle
import com.itos.coui.dialog.CouiDialogAction
import com.itos.coui.scroll.couiVerticalScroll
import com.itos.coui.scroll.rememberCouiOverscrollEffect
import io.github.qilaiwing.eta.R
import io.github.qilaiwing.eta.data.mind.MindMarkdownStructuredCodec
import io.github.qilaiwing.eta.data.mind.MindVolume
import io.github.qilaiwing.eta.ui.components.FooterHint
import io.github.qilaiwing.eta.ui.components.PageBottomSpacer
import io.github.qilaiwing.eta.ui.components.PageScaffold
import io.github.qilaiwing.eta.ui.components.TopBarActionButton
import io.github.qilaiwing.eta.ui.components.rememberDraftTextFieldState
import io.github.qilaiwing.eta.ui.coui.EtaAnchoredMenu
import io.github.qilaiwing.eta.ui.coui.EtaButton
import io.github.qilaiwing.eta.ui.coui.EtaConfirmDialog
import io.github.qilaiwing.eta.ui.coui.EtaDialog
import io.github.qilaiwing.eta.ui.coui.EtaDivider
import io.github.qilaiwing.eta.ui.coui.EtaIcon
import io.github.qilaiwing.eta.ui.coui.EtaIcons
import io.github.qilaiwing.eta.ui.coui.EtaLoadingIndicator
import io.github.qilaiwing.eta.ui.coui.EtaMenu
import io.github.qilaiwing.eta.ui.coui.EtaMenuItem
import io.github.qilaiwing.eta.ui.coui.EtaSectionTitle
import io.github.qilaiwing.eta.ui.coui.EtaSegmentedControl
import io.github.qilaiwing.eta.ui.coui.EtaSettingsGroup
import io.github.qilaiwing.eta.ui.coui.EtaText
import io.github.qilaiwing.eta.ui.coui.EtaTextButton
import io.github.qilaiwing.eta.ui.coui.EtaTheme
import io.github.qilaiwing.eta.ui.coui.etaSurface
import io.github.qilaiwing.eta.ui.layout.MaxPageContentWidth
import io.github.qilaiwing.eta.ui.layout.horizontalCutoutPadding
import io.github.qilaiwing.eta.ui.markdown.ANSWER_LINE_HEIGHT_SP
import io.github.qilaiwing.eta.ui.markdown.MarkdownTone
import io.github.qilaiwing.eta.ui.markdown.StaticMarkdown
import io.github.qilaiwing.eta.ui.markdown.rememberMarkdownStyle
import io.github.qilaiwing.eta.ui.markdown.staticMarkdownDocumentCache
import io.github.qilaiwing.eta.ui.model.AgentMemoryAction
import io.github.qilaiwing.eta.ui.model.AgentMemoryUiState
import io.github.qilaiwing.eta.ui.model.MindBriefSummaryUi
import io.github.qilaiwing.eta.ui.model.MindPulseUiState
import io.github.qilaiwing.eta.ui.model.MindStructuredItemUi
import io.github.qilaiwing.eta.ui.model.MindVolumeUiState
import io.github.qilaiwing.eta.ui.state.AgentMemoryStore
import java.text.NumberFormat
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val StudioTabsOrder = listOf(
    MindVolume.FOCUS,
    MindVolume.MEMORY,
    MindVolume.RAPPORT,
)

private val FADE_TAG_SUFFIX_REGEX =
    Regex("""\s*[\[【]至\s*([0-9]{2,4}-[0-9]{1,2}(?:-[0-9]{1,2})?)[\]】]\s*$""")

private data class PendingItemEditorRequest(
    val volume: MindVolume,
    val sectionTitle: String,
    val existingItem: MindStructuredItemUi? = null,
)

private data class ActiveItemContextMenu(
    val volume: MindVolume,
    val sectionTitle: String,
    val item: MindStructuredItemUi,
    val anchorBounds: Rect,
)

private enum class StudioMoreAction {
    ToggleRawMode,
    History,
    ScopeSettings,
    ClearVolume,
}

private enum class StudioItemAction {
    Edit,
    Copy,
    Forget,
}

/**
 * Mind Studio（COUI 版）：三卷（主动跟进 / 长期记忆 / 提醒偏好）分段页签 +
 * 结构化条目编辑 / 原文 Markdown 编辑 / 简报 / 历史快照 / 范围设置。
 * 逻辑对位上游 c25c419，组件全部走 Eta/COUI 与彩色实心图标体系。
 */
@Composable
internal fun AgentMemoryScreen(
    state: AgentMemoryUiState,
    onAction: (AgentMemoryAction) -> Unit,
) {
    val coroutineScope = rememberCoroutineScope()
    @Suppress("DEPRECATION")
    val clipboardManager = LocalClipboardManager.current
    val initialTabIndex = remember(state.activeVolume) {
        StudioTabsOrder.indexOf(state.activeVolume).coerceAtLeast(0)
    }
    val pagerState = rememberPagerState(
        initialPage = initialTabIndex,
        pageCount = { StudioTabsOrder.size },
    )
    var animatingToPage by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(state.activeVolume, state.isRawMarkdownMode, state.isLoading) {
        if (state.isLoading || state.isRawMarkdownMode) return@LaunchedEffect
        val targetIndex = StudioTabsOrder.indexOf(state.activeVolume).coerceAtLeast(0)
        if (animatingToPage != targetIndex &&
            pagerState.currentPage != targetIndex &&
            !pagerState.isScrollInProgress
        ) {
            pagerState.scrollToPage(targetIndex)
        }
    }

    val focusListState = rememberLazyListState()
    val memoryListState = rememberLazyListState()
    val rapportListState = rememberLazyListState()
    val currentPage by remember { derivedStateOf { pagerState.currentPage } }

    val activeVolume = state.activeVolume
    val activeVolumeState = remember(state, activeVolume) {
        resolveVolumeUiState(state, activeVolume)
    }

    var showMoreMenu by remember { mutableStateOf(false) }
    var showClearDialog by remember { mutableStateOf(false) }
    var showHistorySheet by remember { mutableStateOf(false) }
    var showScopeSheet by remember { mutableStateOf(false) }
    var selectedBrief by remember { mutableStateOf<MindBriefSummaryUi?>(null) }
    var itemEditorRequest by remember { mutableStateOf<PendingItemEditorRequest?>(null) }
    var retainedEditorRequest by remember { mutableStateOf<PendingItemEditorRequest?>(null) }
    var editorSessionId by remember { mutableStateOf(0) }
    fun openItemEditor(request: PendingItemEditorRequest) {
        editorSessionId += 1
        retainedEditorRequest = request
        itemEditorRequest = request
    }
    var activeItemMenu by remember { mutableStateOf<ActiveItemContextMenu?>(null) }
    var retainedItemMenu by remember { mutableStateOf<ActiveItemContextMenu?>(null) }
    if (activeItemMenu != null) retainedItemMenu = activeItemMenu
    var pendingForgetTarget by remember { mutableStateOf<Pair<MindVolume, MindStructuredItemUi>?>(null) }
    var retainedNotice by remember { mutableStateOf(state.notice) }
    if (state.notice != null) retainedNotice = state.notice

    // 仅展示当前会话内正在运行或刚刚完成的整理状态，避免冷启动打开页面时旧完成横幅常驻占位。
    val initialCompletedTimestamp = remember {
        (state.pulseState as? MindPulseUiState.Completed)?.timestampMs
    }
    var dismissedCompletedTimestamp by remember {
        mutableStateOf(initialCompletedTimestamp)
    }
    LaunchedEffect(state.pulseState) {
        val current = state.pulseState
        if (current is MindPulseUiState.Completed && current.timestampMs != dismissedCompletedTimestamp) {
            delay(3_500L)
            dismissedCompletedTimestamp = current.timestampMs
        }
    }
    val visiblePulseState = when (val current = state.pulseState) {
        MindPulseUiState.Idle -> null
        is MindPulseUiState.Running -> current
        is MindPulseUiState.Completed -> {
            if (current.timestampMs != dismissedCompletedTimestamp) current else null
        }
    }

    val tabFocusLabel = stringResource(R.string.mind_tab_focus)
    val tabMemoryLabel = stringResource(R.string.mind_tab_memory)
    val tabRapportLabel = stringResource(R.string.mind_tab_rapport)
    val tabTitles = remember(tabFocusLabel, tabMemoryLabel, tabRapportLabel) {
        listOf(tabFocusLabel, tabMemoryLabel, tabRapportLabel)
    }
    val activeVolumeLabel = when (activeVolume) {
        MindVolume.FOCUS -> tabFocusLabel
        MindVolume.MEMORY -> tabMemoryLabel
        MindVolume.RAPPORT -> tabRapportLabel
    }
    val isPulsing = state.pulseState is MindPulseUiState.Running
    val canClear = !state.isLoading && !state.isSaving && activeVolumeState.draft.isNotEmpty()
    val pulseActionLabel = stringResource(R.string.mind_action_pulse_now)
    val rawModeText = stringResource(
        if (state.isRawMarkdownMode) {
            R.string.mind_menu_structured_view
        } else {
            R.string.mind_menu_raw_markdown
        },
    )
    val historyText = stringResource(R.string.mind_action_history)
    val scopeText = stringResource(R.string.mind_menu_scope_settings)
    val clearVolumeText = stringResource(R.string.mind_menu_clear_volume)
    val errorColor = EtaTheme.colors.error
    val moreMenuItems = remember(rawModeText, historyText, scopeText, clearVolumeText, canClear, state.isLoading, state.isRawMarkdownMode, errorColor) {
        buildList {
            add(
                EtaMenuItem(
                    value = StudioMoreAction.ToggleRawMode,
                    text = rawModeText,
                    icon = if (state.isRawMarkdownMode) EtaIcons.ListView else EtaIcons.Edit,
                ),
            )
            add(
                EtaMenuItem(
                    value = StudioMoreAction.History,
                    text = historyText,
                    icon = EtaIcons.Reset,
                    enabled = !state.isLoading,
                ),
            )
            add(
                EtaMenuItem(
                    value = StudioMoreAction.ScopeSettings,
                    text = scopeText,
                    icon = EtaIcons.Tune,
                ),
            )
            if (canClear) {
                add(
                    EtaMenuItem(
                        value = StudioMoreAction.ClearVolume,
                        text = clearVolumeText,
                        icon = EtaIcons.Delete,
                        dividerBefore = true,
                        contentColor = errorColor,
                    ),
                )
            }
        }
    }

    PageScaffold(
        title = stringResource(R.string.mind_studio_title),
        onBack = { onAction(AgentMemoryAction.NavigateBack) },
        actions = {
            if (isPulsing) {
                Box(
                    modifier = Modifier.size(44.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    EtaLoadingIndicator(size = 20.dp)
                }
            } else {
                TopBarActionButton(
                    icon = EtaIcons.Refresh,
                    contentDescription = pulseActionLabel,
                    enabled = !state.isLoading,
                    onClick = { state.callbacks.onTriggerManualPulse() },
                )
            }
            Spacer(Modifier.width(8.dp))
            EtaAnchoredMenu(
                expanded = showMoreMenu,
                onExpandedChange = { showMoreMenu = it },
                items = moreMenuItems,
                onItemClick = { item ->
                    showMoreMenu = false
                    when (item.value) {
                        StudioMoreAction.ToggleRawMode -> state.callbacks.onToggleRawMarkdownMode()
                        StudioMoreAction.History -> {
                            state.callbacks.onRefreshHistory(activeVolume)
                            showHistorySheet = true
                        }
                        StudioMoreAction.ScopeSettings -> showScopeSheet = true
                        StudioMoreAction.ClearVolume -> showClearDialog = true
                    }
                },
            ) { openMenu ->
                TopBarActionButton(
                    icon = EtaIcons.More,
                    contentDescription = stringResource(R.string.action_more),
                    onClick = openMenu,
                )
            }
        },
        topBarBottomContent = {
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                EtaSegmentedControl(
                    labels = tabTitles,
                    selectedIndex = StudioTabsOrder.indexOf(activeVolume).coerceAtLeast(0),
                    onSelected = { index ->
                        val targetVolume = StudioTabsOrder.getOrNull(index) ?: return@EtaSegmentedControl
                        state.callbacks.onSelectVolume(targetVolume)
                        if (!state.isRawMarkdownMode) {
                            animatingToPage = index
                            coroutineScope.launch {
                                try {
                                    pagerState.animateScrollToPage(index)
                                } finally {
                                    if (animatingToPage == index) {
                                        animatingToPage = null
                                    }
                                }
                            }
                        }
                    },
                    modifier = Modifier
                        .widthIn(max = MaxPageContentWidth)
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .padding(top = 6.dp, bottom = 12.dp),
                )
            }
        },
        overlay = {
            val menuTarget = activeItemMenu ?: retainedItemMenu
            if (menuTarget != null && menuTarget.anchorBounds != Rect.Zero) {
                val editText = stringResource(R.string.mind_item_edit_title)
                val copyText = stringResource(R.string.ui_copy_4edd1d)
                val forgetText = stringResource(R.string.mind_item_forget_action)
                EtaMenu(
                    expanded = activeItemMenu != null,
                    onDismissRequest = { activeItemMenu = null },
                    items = listOf(
                        EtaMenuItem(
                            value = StudioItemAction.Edit,
                            text = editText,
                            icon = EtaIcons.Edit,
                        ),
                        EtaMenuItem(
                            value = StudioItemAction.Copy,
                            text = copyText,
                            icon = EtaIcons.Copy,
                        ),
                        EtaMenuItem(
                            value = StudioItemAction.Forget,
                            text = forgetText,
                            icon = EtaIcons.Delete,
                            dividerBefore = true,
                            contentColor = EtaTheme.colors.error,
                        ),
                    ),
                    onItemClick = { item ->
                        val target = menuTarget
                        activeItemMenu = null
                        when (item.value) {
                            StudioItemAction.Edit -> openItemEditor(
                                PendingItemEditorRequest(
                                    volume = target.volume,
                                    sectionTitle = target.sectionTitle,
                                    existingItem = target.item,
                                ),
                            )
                            StudioItemAction.Copy -> {
                                @Suppress("DEPRECATION")
                                clipboardManager.setText(AnnotatedString(target.item.text))
                            }
                            StudioItemAction.Forget -> {
                                pendingForgetTarget = target.volume to target.item
                            }
                        }
                    },
                    anchorBounds = IntRect(
                        left = menuTarget.anchorBounds.left.roundToInt(),
                        top = menuTarget.anchorBounds.top.roundToInt(),
                        right = menuTarget.anchorBounds.right.roundToInt(),
                        bottom = menuTarget.anchorBounds.bottom.roundToInt(),
                    ),
                )
            }

            EtaConfirmDialog(
                visible = showClearDialog,
                title = stringResource(R.string.mind_clear_volume_title, activeVolumeLabel),
                message = stringResource(R.string.mind_clear_volume_summary, activeVolume.fileName),
                confirmText = stringResource(R.string.memory_clear),
                cancelText = stringResource(R.string.action_cancel),
                destructive = true,
                confirmEnabled = !state.isSaving,
                onDismissRequest = { showClearDialog = false },
                onConfirm = {
                    showClearDialog = false
                    onAction(AgentMemoryAction.Clear)
                },
            )

            val displayEditor = itemEditorRequest ?: retainedEditorRequest
            MindItemEditorDialog(
                show = itemEditorRequest != null,
                sessionKey = editorSessionId,
                title = when {
                    displayEditor == null -> ""
                    displayEditor.existingItem != null -> stringResource(R.string.mind_item_edit_title)
                    else -> stringResource(
                        R.string.mind_item_add_title,
                        localizedSectionTitle(displayEditor.sectionTitle),
                    )
                },
                initialText = displayEditor?.existingItem?.text.orEmpty(),
                onRequestForget = displayEditor?.existingItem?.let { existing ->
                    {
                        val vol = displayEditor.volume
                        itemEditorRequest = null
                        pendingForgetTarget = vol to existing
                    }
                },
                onDismiss = { itemEditorRequest = null },
                onDismissFinished = { if (itemEditorRequest == null) retainedEditorRequest = null },
                onConfirm = { text ->
                    val req = itemEditorRequest
                    itemEditorRequest = null
                    if (req != null) {
                        if (req.existingItem != null) {
                            state.callbacks.onEditItem(req.volume, req.existingItem, text)
                        } else {
                            state.callbacks.onAddItem(req.volume, req.sectionTitle, text)
                        }
                    }
                },
            )

            MindForgetItemDialog(
                item = pendingForgetTarget?.second,
                onDismiss = { pendingForgetTarget = null },
                onConfirm = { targetItem ->
                    val volume = pendingForgetTarget?.first ?: activeVolume
                    pendingForgetTarget = null
                    state.callbacks.onForgetItem(volume, targetItem)
                },
            )

            MindConflictDialog(
                show = activeVolumeState.hasConflict,
                volumeLabel = activeVolume.fileName,
                onKeepDraft = { state.callbacks.onDismissConflict(activeVolume) },
                onReloadLatest = { state.callbacks.onReloadLatestAfterConflict(activeVolume) },
            )

            MindBriefDetailSheet(
                briefSummary = selectedBrief,
                readBrief = state.callbacks.onReadBrief,
                onExportBrief = state.callbacks.onExportBrief,
                onDeleteBrief = state.callbacks.onDeleteBrief,
                onDismiss = { selectedBrief = null },
            )

            MindHistorySheet(
                show = showHistorySheet,
                volume = activeVolume,
                volumeLabel = activeVolumeLabel,
                entries = state.historyEntries,
                readHistoryContent = state.callbacks.onReadHistoryContent,
                onRollback = state.callbacks.onRollbackHistory,
                onDismiss = { showHistorySheet = false },
            )

            MindScopeSettingsSheet(
                show = showScopeSheet,
                memoryEnabled = state.enabled,
                mindSettings = state.mindSettings,
                onSetMemoryEnabled = { onAction(AgentMemoryAction.ToggleEnabled(it)) },
                onSetMindEnabled = state.callbacks.onSetMindEnabled,
                onSetMultiSourceEnabled = state.callbacks.onSetMultiSourceEnabled,
                onSetProactiveNotificationsEnabled = state.callbacks.onSetProactiveNotificationsEnabled,
                onUpdateExcludedPackages = state.callbacks.onUpdateExcludedPackages,
                onDismiss = { showScopeSheet = false },
            )

            val activeNotice = state.notice ?: retainedNotice
            EtaDialog(
                visible = state.notice != null,
                title = stringResource(R.string.mind_studio_title),
                message = activeNotice,
                onDismissRequest = { onAction(AgentMemoryAction.DismissNotice) },
                onDismissFinished = { if (state.notice == null) retainedNotice = null },
                confirmAction = CouiDialogAction(
                    text = stringResource(R.string.ui_knew_cb63c6),
                    style = CouiButtonStyle.Secondary,
                    onClick = { onAction(AgentMemoryAction.DismissNotice) },
                ),
            )
        },
    ) { paddingValues, scrollBehavior, sidePadding ->
        if (state.isLoading) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = paddingValues.calculateTopPadding()),
                contentAlignment = Alignment.Center,
            ) {
                EtaLoadingIndicator(size = 24.dp)
            }
        } else if (state.isRawMarkdownMode) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .horizontalCutoutPadding()
                    .padding(top = paddingValues.calculateTopPadding())
                    .padding(horizontal = sidePadding)
                    .nestedScroll(scrollBehavior.nestedScrollConnection)
                    .imePadding()
                    .navigationBarsPadding(),
            ) {
                androidx.compose.runtime.key(activeVolumeState.volume) {
                    MemoryRawDocumentCard(
                        volumeState = activeVolumeState,
                        isSaving = state.isSaving,
                        onDraftChange = { onAction(AgentMemoryAction.DraftChanged(it)) },
                        onSwitchToStructured = state.callbacks.onToggleRawMarkdownMode,
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                    )
                }
                MemorySaveBar(
                    volumeState = activeVolumeState,
                    isSaving = state.isSaving,
                    canSave = state.canSave,
                    onDiscard = { onAction(AgentMemoryAction.DraftChanged(activeVolumeState.savedContent)) },
                    onSave = { onAction(AgentMemoryAction.Save) },
                )
                Spacer(Modifier.height(12.dp))
            }
        } else {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize(),
                userScrollEnabled = false,
                beyondViewportPageCount = 1,
                key = { StudioTabsOrder[it].wireName },
            ) { pageIndex ->
                val pageVolume = StudioTabsOrder[pageIndex]
                val pageVolumeState = remember(state, pageVolume) {
                    resolveVolumeUiState(state, pageVolume)
                }
                val pageListState = when (pageIndex) {
                    0 -> focusListState
                    1 -> memoryListState
                    else -> rapportListState
                }
                val isMemoryCompletelyEmpty = pageVolume == MindVolume.MEMORY &&
                    pageVolumeState.sections.all { it.items.isEmpty() }

                LazyColumn(
                    state = pageListState,
                    modifier = Modifier
                        .fillMaxSize()
                        .horizontalCutoutPadding()
                        .nestedScroll(scrollBehavior.nestedScrollConnection),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(
                        start = sidePadding,
                        top = paddingValues.calculateTopPadding(),
                        end = sidePadding,
                    ),
                    overscrollEffect = rememberCouiOverscrollEffect(),
                ) {
                    item(key = "${pageVolume.wireName}_pulse_strip") {
                        MindPulseStatusStrip(
                            pulseState = visiblePulseState,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp),
                        )
                    }

                    if (isMemoryCompletelyEmpty) {
                        item(key = "memory_markdown_empty") {
                            SectionHeaderWithAdd(
                                title = localizedSectionTitle(MindMarkdownStructuredCodec.MEMORY_SECTION_CORE),
                                enabled = !state.isSaving,
                                onAddClick = {
                                    openItemEditor(
                                        PendingItemEditorRequest(
                                            volume = MindVolume.MEMORY,
                                            sectionTitle = MindMarkdownStructuredCodec.MEMORY_SECTION_CORE,
                                            existingItem = null,
                                        ),
                                    )
                                },
                            )
                            MemoryMarkdownEmptyCard(
                                onStartEditing = {
                                    openItemEditor(
                                        PendingItemEditorRequest(
                                            volume = MindVolume.MEMORY,
                                            sectionTitle = MindMarkdownStructuredCodec.MEMORY_SECTION_CORE,
                                            existingItem = null,
                                        ),
                                    )
                                },
                            )
                        }
                    } else {
                        pageVolumeState.sections.forEach { section ->
                            item(key = "${pageVolume.wireName}_header_${section.title}") {
                                SectionHeaderWithAdd(
                                    title = localizedSectionTitle(section.title),
                                    enabled = !state.isSaving,
                                    onAddClick = {
                                        openItemEditor(
                                            PendingItemEditorRequest(
                                                volume = pageVolume,
                                                sectionTitle = section.title,
                                                existingItem = null,
                                            ),
                                        )
                                    },
                                )
                            }
                            item(key = "${pageVolume.wireName}_section_${section.title}") {
                                EtaSettingsGroup {
                                    if (section.items.isEmpty()) {
                                        EmptySectionPlaceholderRow(
                                            sectionTitle = section.title,
                                            enabled = !state.isSaving,
                                            onClick = {
                                                openItemEditor(
                                                    PendingItemEditorRequest(
                                                        volume = pageVolume,
                                                        sectionTitle = section.title,
                                                        existingItem = null,
                                                    ),
                                                )
                                            },
                                        )
                                    } else {
                                        section.items.forEachIndexed { idx, item ->
                                            if (idx > 0) {
                                                EtaDivider()
                                            }
                                            StructuredItemRow(
                                                item = item,
                                                enabled = !state.isSaving,
                                                onEdit = {
                                                    openItemEditor(
                                                        PendingItemEditorRequest(
                                                            volume = pageVolume,
                                                            sectionTitle = section.title,
                                                            existingItem = item,
                                                        ),
                                                    )
                                                },
                                                onOpenMenu = { bounds ->
                                                    activeItemMenu = ActiveItemContextMenu(
                                                        volume = pageVolume,
                                                        sectionTitle = section.title,
                                                        item = item,
                                                        anchorBounds = bounds,
                                                    )
                                                },
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if (pageVolume == MindVolume.FOCUS) {
                            item(key = "focus_briefs_header") {
                                EtaSectionTitle(stringResource(R.string.mind_section_briefs_title))
                            }
                            item(key = "focus_briefs") {
                                EtaSettingsGroup {
                                    if (state.briefs.isEmpty()) {
                                        EtaText(
                                            text = stringResource(R.string.mind_section_briefs_empty),
                                            style = EtaTheme.textStyles.footnote1.copy(lineHeight = 19.sp),
                                            color = EtaTheme.colors.onSurfaceVariantSummary,
                                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                                        )
                                    } else {
                                        state.briefs.forEachIndexed { idx, brief ->
                                            if (idx > 0) {
                                                EtaDivider()
                                            }
                                            BriefSummaryRow(
                                                brief = brief,
                                                onClick = { selectedBrief = brief },
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    item(key = "${pageVolume.wireName}_footer_hint") {
                        Spacer(Modifier.height(4.dp))
                        FooterHint(
                            text = when (pageVolume) {
                                MindVolume.FOCUS -> stringResource(R.string.mind_focus_intro)
                                MindVolume.MEMORY -> stringResource(
                                    R.string.mind_memory_intro,
                                    formatStudioNumber(state.coreBudgetChars),
                                )
                                MindVolume.RAPPORT -> stringResource(R.string.mind_rapport_intro)
                            },
                        )
                    }

                    item(key = "${pageVolume.wireName}_bottom_spacer") {
                        PageBottomSpacer()
                    }
                }
            }
        }
    }
}

@Composable
private fun MindPulseStatusStrip(
    pulseState: MindPulseUiState?,
    modifier: Modifier = Modifier,
) {
    var retainedState by remember { mutableStateOf(pulseState) }
    if (pulseState != null) retainedState = pulseState
    val displayState = pulseState ?: retainedState

    AnimatedVisibility(
        visible = pulseState != null,
        enter = fadeIn() + expandVertically(),
        exit = fadeOut() + shrinkVertically(),
        modifier = modifier,
    ) {
        val colors = EtaTheme.colors
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp, bottom = 6.dp)
                .etaSurface(
                    color = colors.surfaceContainer,
                    cornerRadius = 16.dp,
                )
                .padding(horizontal = 16.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            when (displayState) {
                is MindPulseUiState.Running -> {
                    EtaLoadingIndicator(size = 15.dp)
                    val stage = displayState.stageLabel.trim().ifEmpty {
                        stringResource(R.string.mind_pulse_running_default)
                    }
                    EtaText(
                        text = stringResource(R.string.mind_pulse_running_prefix, stage),
                        style = EtaTheme.textStyles.footnote1,
                        color = colors.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                is MindPulseUiState.Completed -> {
                    EtaIcon(
                        imageVector = EtaIcons.Ok,
                        contentDescription = null,
                        modifier = Modifier.size(15.dp),
                        tint = colors.primary,
                    )
                    EtaText(
                        text = displayState.summary.trim().ifEmpty {
                            stringResource(R.string.mind_pulse_completed_default)
                        },
                        style = EtaTheme.textStyles.footnote1,
                        color = colors.onSurfaceVariantSummary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                MindPulseUiState.Idle, null -> Unit
            }
        }
    }
}

@Composable
private fun MemoryMarkdownEmptyCard(
    onStartEditing: () -> Unit,
) {
    val colors = EtaTheme.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .padding(bottom = 12.dp)
            .etaSurface(color = colors.surfaceContainer, cornerRadius = 16.dp)
            .clickable(role = Role.Button, onClick = onStartEditing)
            .padding(horizontal = 20.dp, vertical = 26.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        EtaText(
            text = stringResource(R.string.mind_memory_empty_title),
            style = EtaTheme.textStyles.body1.copy(fontWeight = FontWeight.Medium),
            color = colors.onSurface,
        )
        EtaText(
            text = stringResource(R.string.mind_memory_empty_hint),
            style = EtaTheme.textStyles.footnote1,
            color = colors.onSurfaceVariantSummary,
        )
    }
}

@Composable
private fun localizedSectionTitle(rawTitle: String): String =
    when (MindMarkdownStructuredCodec.canonicalizeSectionTitle(rawTitle)) {
        MindMarkdownStructuredCodec.FOCUS_SECTION_ACTIVE -> stringResource(R.string.mind_section_active)
        MindMarkdownStructuredCodec.FOCUS_SECTION_CONTEXT -> stringResource(R.string.mind_section_recent)
        MindMarkdownStructuredCodec.FOCUS_SECTION_SEEDS -> stringResource(R.string.mind_section_seeds)
        MindMarkdownStructuredCodec.MEMORY_SECTION_CORE -> stringResource(R.string.mind_section_core_memory)
        MindMarkdownStructuredCodec.RAPPORT_SECTION_BOUNDARIES -> stringResource(R.string.mind_section_boundaries)
        MindMarkdownStructuredCodec.RAPPORT_SECTION_STYLE -> stringResource(R.string.mind_section_style)
        MindMarkdownStructuredCodec.RAPPORT_SECTION_CALIBRATION -> stringResource(R.string.mind_section_calibration)
        else -> rawTitle
    }

@Composable
private fun SectionHeaderWithAdd(
    title: String,
    enabled: Boolean,
    onAddClick: () -> Unit,
) {
    val addLabel = stringResource(R.string.mind_item_add_to_section_desc, title)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(end = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(modifier = Modifier.weight(1f)) {
            EtaSectionTitle(title)
        }
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(CircleShape)
                .clickable(
                    enabled = enabled,
                    role = Role.Button,
                    onClickLabel = addLabel,
                    onClick = onAddClick,
                ),
            contentAlignment = Alignment.Center,
        ) {
            EtaIcon(
                imageVector = EtaIcons.Add,
                contentDescription = addLabel,
                modifier = Modifier.size(16.dp),
                tint = if (enabled) {
                    EtaTheme.colors.onSurfaceVariantActions
                } else {
                    EtaTheme.colors.disabledOnSecondaryVariant
                },
            )
        }
    }
}

@Composable
private fun EmptySectionPlaceholderRow(
    sectionTitle: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val emptyText = when (sectionTitle) {
        MindMarkdownStructuredCodec.FOCUS_SECTION_ACTIVE -> stringResource(R.string.mind_section_empty_active)
        MindMarkdownStructuredCodec.FOCUS_SECTION_CONTEXT -> stringResource(R.string.mind_section_empty_recent)
        MindMarkdownStructuredCodec.FOCUS_SECTION_SEEDS -> stringResource(R.string.mind_section_empty_seeds)
        else -> stringResource(R.string.mind_section_empty_hint)
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        EtaText(
            text = emptyText,
            style = EtaTheme.textStyles.footnote1,
            color = EtaTheme.colors.onSurfaceVariantSummary,
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun StructuredItemRow(
    item: MindStructuredItemUi,
    enabled: Boolean,
    onEdit: () -> Unit,
    onOpenMenu: (Rect) -> Unit,
) {
    val colors = EtaTheme.colors
    val isDark = colors.surface.luminance() < 0.5f
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    var rowBounds by remember { mutableStateOf(Rect.Zero) }
    val (bodyText, fadeUntil) = remember(item.text) {
        splitItemFadeTag(item.text)
    }
    val firstLineBoxHeight = with(density) { ANSWER_LINE_HEIGHT_SP.sp.toDp() }
    val bulletDotColor = colors.onSurface.copy(alpha = if (isDark) 0.50f else 0.40f)
    val markdownStyle = rememberMarkdownStyle(MarkdownTone.Answer)
    val syncParsedDoc = remember(bodyText, markdownStyle.inline) {
        staticMarkdownDocumentCache.get(bodyText, markdownStyle.inline)
            ?: if (bodyText.length <= 1_024) {
                staticMarkdownDocumentCache.parse(bodyText, markdownStyle.inline)
            } else {
                null
            }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .onGloballyPositioned { rowBounds = it.boundsInWindow() }
            .combinedClickable(
                enabled = enabled,
                role = Role.Button,
                onClick = onEdit,
                onLongClick = {
                    if (rowBounds != Rect.Zero) {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onOpenMenu(rowBounds)
                    }
                },
            )
            .padding(horizontal = 16.dp, vertical = 11.dp),
        verticalAlignment = Alignment.Top,
    ) {
        if (item.isBullet) {
            Box(
                modifier = Modifier
                    .height(firstLineBoxHeight)
                    .padding(end = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(5.dp)
                        .clip(CircleShape)
                        .background(bulletDotColor),
                )
            }
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            StaticMarkdown(
                content = bodyText,
                tone = MarkdownTone.Answer,
                parsed = syncParsedDoc,
                modifier = Modifier.fillMaxWidth(),
            )
            if (fadeUntil != null) {
                EtaText(
                    text = stringResource(R.string.mind_item_fade_until, fadeUntil),
                    style = EtaTheme.textStyles.footnote2.copy(fontFeatureSettings = "tnum"),
                    color = colors.onSurfaceVariantSummary,
                )
            }
        }
    }
}

private fun splitItemFadeTag(raw: String): Pair<String, String?> {
    val match = FADE_TAG_SUFFIX_REGEX.find(raw) ?: return raw to null
    val cleaned = raw.removeRange(match.range).trim()
    return if (cleaned.isNotEmpty()) {
        cleaned to match.groupValues[1]
    } else {
        raw to null
    }
}

@Composable
private fun BriefSummaryRow(
    brief: MindBriefSummaryUi,
    onClick: () -> Unit,
) {
    val colors = EtaTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        EtaIcon(
            imageVector = EtaIcons.Document,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
            tint = colors.primary,
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            EtaText(
                text = brief.title,
                style = EtaTheme.textStyles.body2.copy(fontWeight = FontWeight.Medium),
                color = colors.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (brief.summary.isNotBlank()) {
                EtaText(
                    text = brief.summary,
                    style = EtaTheme.textStyles.footnote2,
                    color = colors.onSurfaceVariantSummary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        EtaIcon(
            imageVector = EtaIcons.ChevronForward,
            contentDescription = null,
            modifier = Modifier.size(14.dp),
            tint = colors.onSurfaceVariantActions,
        )
    }
}

@Composable
private fun MemoryRawDocumentCard(
    volumeState: MindVolumeUiState,
    isSaving: Boolean,
    onDraftChange: (String) -> Unit,
    onSwitchToStructured: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = EtaTheme.colors
    val overLimit = volumeState.draftBytes > volumeState.maxBytes
    val focusRequester = remember { FocusRequester() }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .etaSurface(color = colors.surfaceContainer, cornerRadius = 16.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            EtaIcon(
                imageVector = EtaIcons.Notes,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint = colors.primary,
            )
            Spacer(Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                EtaText(
                    text = volumeState.volume.fileName,
                    style = EtaTheme.textStyles.body2,
                    fontWeight = FontWeight.Medium,
                    color = colors.onSurface,
                )
                EtaText(
                    text = "${formatStudioBytes(volumeState.draftBytes)} / ${formatStudioBytes(volumeState.maxBytes)}",
                    style = EtaTheme.textStyles.footnote2,
                    color = if (overLimit) colors.error else colors.onSurfaceVariantSummary,
                )
            }
            EtaTextButton(
                text = stringResource(R.string.mind_menu_structured_view),
                onClick = onSwitchToStructured,
                minHeight = 32.dp,
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(0.5.dp)
                .background(colors.dividerLine.copy(alpha = 0.45f)),
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clickable(interactionSource = null, indication = null) { focusRequester.requestFocus() }
                .couiVerticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 14.dp),
        ) {
            if (volumeState.draft.isEmpty()) {
                val placeholderRes = when (volumeState.volume) {
                    MindVolume.FOCUS -> R.string.mind_raw_placeholder_focus
                    MindVolume.MEMORY -> R.string.ui_core_memory_user_name_long_term_preferences_aa6ff9
                    MindVolume.RAPPORT -> R.string.mind_raw_placeholder_rapport
                }
                EtaText(
                    text = stringResource(placeholderRes),
                    style = EtaTheme.textStyles.body2.copy(lineHeight = 22.sp),
                    color = colors.onSurfaceVariantSummary,
                )
            }
            BasicTextField(
                state = rememberDraftTextFieldState(volumeState.draft, onDraftChange),
                enabled = !isSaving,
                textStyle = EtaTheme.textStyles.body2.copy(
                    lineHeight = 22.sp,
                    color = colors.onSurface,
                ),
                cursorBrush = SolidColor(colors.primary),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester),
            )
        }
    }
}

@Composable
private fun MemorySaveBar(
    volumeState: MindVolumeUiState,
    isSaving: Boolean,
    canSave: Boolean,
    onDiscard: () -> Unit,
    onSave: () -> Unit,
) {
    val colors = EtaTheme.colors
    val overLimit = volumeState.draftBytes > volumeState.maxBytes
    AnimatedVisibility(
        visible = volumeState.hasUnsavedChanges || isSaving,
        enter = fadeIn() + expandVertically(expandFrom = Alignment.Top),
        exit = fadeOut() + shrinkVertically(shrinkTowards = Alignment.Top),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(top = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .background(
                            if (overLimit) colors.error else colors.primary,
                            CircleShape,
                        ),
                )
                Spacer(Modifier.width(8.dp))
                EtaText(
                    text = stringResource(if (overLimit) R.string.memory_over_limit else R.string.memory_unsaved_changes),
                    style = EtaTheme.textStyles.footnote1,
                    color = if (overLimit) colors.error else colors.onSurfaceVariantSummary,
                    maxLines = 2,
                )
            }
            EtaButton(
                text = stringResource(R.string.memory_discard),
                enabled = !isSaving,
                onClick = onDiscard,
                style = CouiButtonStyle.Secondary,
            )
            EtaButton(
                text = stringResource(if (isSaving) R.string.memory_saving else R.string.memory_save),
                enabled = canSave,
                onClick = onSave,
                style = CouiButtonStyle.Primary,
            )
        }
    }
}

private fun resolveVolumeUiState(
    state: AgentMemoryUiState,
    volume: MindVolume,
): MindVolumeUiState {
    state.volumes[volume]?.let { return it }
    val fallbackContent = if (volume == state.activeVolume) state.savedContent else ""
    val fallbackDraft = if (volume == state.activeVolume) state.draft else ""
    val sections = AgentMemoryStore.projectStructuredSections(volume, fallbackContent)
    return MindVolumeUiState(
        volume = volume,
        draft = fallbackDraft,
        savedContent = fallbackContent,
        draftBytes = fallbackDraft.toByteArray(Charsets.UTF_8).size,
        maxBytes = if (volume == state.activeVolume) state.maxBytes else volume.maxBytes,
        sections = sections,
    )
}

private fun formatStudioNumber(value: Int): String = NumberFormat.getIntegerInstance().format(value)
