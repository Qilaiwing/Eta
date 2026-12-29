package io.github.qilaiwing.eta.ui.components.pane
import io.github.qilaiwing.eta.ui.coui.EtaIconCategory
import io.github.qilaiwing.eta.ui.coui.EtaIconSizes
import io.github.qilaiwing.eta.ui.coui.EtaIcons
import androidx.compose.ui.graphics.vector.ImageVector

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.runtime.Composable
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.fastCoerceIn
import androidx.compose.ui.util.fastRoundToInt
import io.github.qilaiwing.eta.R
import io.github.qilaiwing.eta.ui.layout.rememberFloatingBottomBarInsets
import com.itos.coui.backdrop.CouiBackdrop
import com.itos.coui.button.CouiButtonDefaults
import com.itos.coui.motion.couiTouchMotion
import com.itos.coui.motion.rememberCouiTouchMotion
import com.itos.coui.shape.CouiShape
import io.github.qilaiwing.eta.ui.coui.EtaButton
import io.github.qilaiwing.eta.ui.coui.EtaIcon
import io.github.qilaiwing.eta.ui.coui.EtaText
import io.github.qilaiwing.eta.ui.coui.EtaTheme
import io.github.qilaiwing.eta.ui.coui.EtaGlassIconButton
import io.github.qilaiwing.eta.ui.coui.EtaIconButton
import io.github.qilaiwing.eta.ui.coui.etaDockGlassSurface
import io.github.qilaiwing.eta.ui.coui.etaBorder
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import io.github.qilaiwing.eta.ui.components.StatusWarning
import io.github.qilaiwing.eta.ui.components.color
import io.github.qilaiwing.eta.ui.components.label
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

internal object ConversationPanelMetrics {
    val PaneHorizontalPadding = 12.dp
    val TopBarHeight = 56.dp
    val BottomDockHeight = 44.dp
    val BottomDockVerticalPadding = 10.dp
    val BottomDockGap = 8.dp
    // 圆钮直径与搜索胶囊高度单源，避免两处 44dp 各自漂移。
    val DockButtonSize = BottomDockHeight

    val ShortcutRowHeight = 48.dp
    val ShortcutCardCornerRadius = 16.dp
    // 快捷入口/项目行图标统一使用 EtaIconSizes.ListAction（20dp），与 15.5sp 标题及 48dp 行高协调。
    val ShortcutIconSize = EtaIconSizes.ListAction
    val ShortcutIconGap = 13.dp

    val FirstSectionTopPadding = 18.dp
    val SectionTopPadding = 20.dp
    val NestedSectionTopPadding = 12.dp
    val SectionBottomPadding = 6.dp
    val RowMinHeight = 46.dp
    val RowGap = 2.dp
    val RowCornerRadius = 14.dp
    val RowHorizontalPadding = 12.dp
    val RowVerticalPadding = 10.dp
    val CharacterAvatarSize = 24.dp
    val CharacterAvatarGap = 10.dp
    val ActiveDotSize = 6.dp
    val ActiveDotGap = 8.dp
    val EmptyVerticalPadding = 36.dp
}

/**
 * 侧栏与外层推移容器共用的画布底色：跟随主题基线页面底 `surface`
 * （浅色 demo 浅灰 / 深色炭灰 / 纯黑开关开时同压纯黑），不写死 pane 色；
 * 卡片与选中块取容器阶梯与之拉开层级。
 */
@Composable
internal fun conversationPaneContainerColor(): Color = EtaTheme.colors.surface

/**
 * 侧栏内分组卡片与浅色选中态共用的抬升块底色：
 * 浅色下取 `background`（纯白）浮在柔和浅灰侧栏上，还原 Miuix 灰底白卡观感；
 * 深色下取 `surfaceContainer`（`#242424`，纯黑开关只控背景、不动容器），与深灰侧栏拉开清晰层次。
 */
@Composable
internal fun conversationPaneCardColor(): Color {
    val colors = EtaTheme.colors
    return if (colors.surface.luminance() < 0.5f) {
        colors.surfaceContainer
    } else {
        colors.background
    }
}

@Composable
internal fun conversationPaneEdgeBorderColor(): Color {
    val colors = EtaTheme.colors
    val isDark = colors.surface.luminance() < 0.5f
    return colors.dividerLine.copy(alpha = if (isDark) 0.62f else 0.42f)
}

@Composable
private fun PaneBrandHeader(modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.padding(start = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier.size(28.dp),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                painter = painterResource(R.drawable.ic_splash_mascot),
                contentDescription = null,
                modifier = Modifier.requiredSize(48.dp),
            )
        }
        Spacer(Modifier.width(8.dp))
        EtaText(
            text = stringResource(R.string.app_name),
            style = EtaTheme.textStyles.title2.copy(letterSpacing = (-0.3).sp),
            fontWeight = FontWeight.SemiBold,
            color = EtaTheme.colors.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
internal fun ConversationPaneTopBar(
    containerColor: Color,
    modifier: Modifier = Modifier,
    backdrop: CouiBackdrop? = null,
    backdropAlpha: (() -> Float)? = null,
    selectionMode: Boolean = false,
    keepBothBarsMounted: Boolean = selectionMode,
    selectionProgress: () -> Float = { if (selectionMode) 1f else 0f },
    selectedCount: Int = 0,
    allSelected: Boolean = false,
    onCancelSelection: () -> Unit = {},
    onToggleSelectAll: () -> Unit = {},
) {
    val fallbackBandBrush = remember(containerColor) {
        Brush.verticalGradient(
            0.0f to containerColor,
            0.8f to containerColor.copy(alpha = 0.94f),
            1.0f to Color.Transparent,
        )
    }
    val alphaModifier = if (backdropAlpha != null) {
        Modifier.graphicsLayer { alpha = backdropAlpha().coerceIn(0f, 1f) }
    } else {
        Modifier
    }

    Box(modifier = modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .then(alphaModifier)
                .background(fallbackBandBrush),
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                // 吸收顶栏空白区域的点击，避免穿透误触背后滚动上来的对话项，同时放行侧滑手势。
                .pointerInput(Unit) { detectTapGestures { } }
                // 会话侧栏恒居物理左侧，水平方向仅避让左侧缺口与系统栏，避免横屏右侧三键导航在分栏边界制造空白。
                .windowInsetsPadding(
                    WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Left),
                )
                .padding(horizontal = ConversationPanelMetrics.PaneHorizontalPadding + 4.dp)
                .height(ConversationPanelMetrics.TopBarHeight),
            contentAlignment = Alignment.Center,
        ) {
            if (!selectionMode || keepBothBarsMounted) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .then(if (selectionMode) Modifier.clearAndSetSemantics {} else Modifier)
                        .graphicsLayer {
                            val p = selectionProgress()
                            val a = (1f - p * 2f).fastCoerceIn(0f, 1f)
                            alpha = a
                            val scale = 0.96f + 0.04f * a
                            scaleX = scale
                            scaleY = scale
                        },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PaneBrandHeader(modifier = Modifier.weight(1f))
                }
            }
            if (selectionMode || keepBothBarsMounted) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .then(if (!selectionMode) Modifier.clearAndSetSemantics {} else Modifier)
                        .graphicsLayer {
                            val p = selectionProgress()
                            val a = ((p - 0.3f) / 0.7f).fastCoerceIn(0f, 1f)
                            alpha = a
                            val scale = 0.96f + 0.04f * a
                            scaleX = scale
                            scaleY = scale
                        },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PaneSelectionTopBarContent(
                        selectedCount = selectedCount,
                        allSelected = allSelected,
                        backdrop = backdrop,
                        onCancel = { if (selectionMode) onCancelSelection() },
                        onToggleSelectAll = { if (selectionMode) onToggleSelectAll() },
                    )
                }
            }
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.PaneSelectionTopBarContent(
    selectedCount: Int,
    allSelected: Boolean,
    backdrop: CouiBackdrop?,
    onCancel: () -> Unit,
    onToggleSelectAll: () -> Unit,
) {
    val colors = EtaTheme.colors
    val fallbackBg = colors.surfaceContainerHigh
    val cancelLabel = stringResource(R.string.action_cancel)
    val toggleLabel = stringResource(
        if (allSelected) R.string.conversation_deselect_all else R.string.conversation_select_all,
    )
    val titleText = if (selectedCount > 0) {
        pluralStringResource(R.plurals.conversation_selected_count, selectedCount, selectedCount)
    } else {
        stringResource(R.string.conversation_select_title)
    }

    EtaIconButton(
        onClick = onCancel,
        minWidth = 44.dp,
        minHeight = 44.dp,
        backgroundColor = fallbackBg,
        backdrop = backdrop,
    ) {
        EtaIcon(
            imageVector = EtaIcons.Close1,
            contentDescription = cancelLabel,
            modifier = Modifier.size(EtaIconSizes.ListAction),
            tint = colors.onSurface,
        )
    }
    Spacer(Modifier.width(12.dp))
    EtaText(
        text = titleText,
        style = EtaTheme.textStyles.title3,
        fontWeight = FontWeight.SemiBold,
        color = colors.onSurface,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.weight(1f),
    )
    EtaButton(
        modifier = Modifier.height(44.dp),
        onClick = onToggleSelectAll,
        backdrop = backdrop,
        colors = CouiButtonDefaults.secondaryColors(EtaTheme.isDark).copy(
            surface = fallbackBg,
            disabledSurface = fallbackBg,
            content = if (allSelected) colors.onSurface else colors.primary,
        ),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp, vertical = 0.dp),
    ) {
        EtaText(
            text = toggleLabel,
            style = EtaTheme.textStyles.body2,
            fontWeight = FontWeight.Medium,
            color = if (allSelected) colors.onSurface else colors.primary,
            maxLines = 1,
        )
    }
}

@Composable
internal fun ConversationPaneBottomDock(
    backdrop: CouiBackdrop? = null,
    query: String,
    isRevealed: Boolean,
    hasPermissionAttention: Boolean,
    containerColor: Color,
    onSearchChange: (String) -> Unit,
    onOpenPermissions: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
    backdropAlpha: (() -> Float)? = null,
    selectionMode: Boolean = false,
    keepBothBarsMounted: Boolean = selectionMode,
    selectionProgress: () -> Float = { if (selectionMode) 1f else 0f },
    selectedCount: Int = 0,
    onBatchMove: () -> Unit = {},
    onBatchDelete: () -> Unit = {},
) {
    // 仅在侧边栏实际展开且当前窗口持有焦点时避让 IME，防止弹窗或主聊天页键盘触发侧栏重排。
    val applyIme = isRevealed && !selectionMode && LocalWindowInfo.current.isWindowFocused
    val safeDockInsets = rememberFloatingBottomBarInsets(
        baseInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Left),
        fixedBottomPadding = ConversationPanelMetrics.BottomDockVerticalPadding,
    )
    val dockInsets = if (applyIme) safeDockInsets.union(WindowInsets.ime) else safeDockInsets

    val fallbackBandBrush = remember(containerColor) {
        Brush.verticalGradient(
            0.0f to Color.Transparent,
            0.2f to containerColor.copy(alpha = 0.94f),
            1.0f to containerColor,
        )
    }
    val alphaModifier = if (backdropAlpha != null) {
        Modifier.graphicsLayer { alpha = backdropAlpha().coerceIn(0f, 1f) }
    } else {
        Modifier
    }

    var searchExpanded by rememberSaveable { mutableStateOf(false) }
    // 取消/收起搜索后，取消按钮离场会让 Compose 把焦点恢复回搜索框；忽略这次恢复，避免搜索框被重新展开。
    var ignoreRestoredFocus by remember { mutableStateOf(false) }
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val setSearchExpanded: (Boolean) -> Unit = { expanded ->
        if (searchExpanded != expanded) {
            searchExpanded = expanded
            if (expanded) {
                ignoreRestoredFocus = false
                keyboard?.show()
            } else {
                ignoreRestoredFocus = true
                if (query.isNotEmpty()) onSearchChange("")
                focusManager.clearFocus()
                keyboard?.hide()
            }
        }
    }
    // 侧栏收起或进入多选时同步退出搜索态，确保不会在后台残留焦点或抢占返回键。
    LaunchedEffect(isRevealed, selectionMode) {
        if ((!isRevealed || selectionMode) && searchExpanded) {
            searchExpanded = false
            ignoreRestoredFocus = true
            focusManager.clearFocus()
            keyboard?.hide()
        }
    }

    val searchBackState = rememberNavigationEventState(NavigationEventInfo.None)
    NavigationBackHandler(
        state = searchBackState,
        isBackEnabled = searchExpanded,
        onBackCompleted = { setSearchExpanded(false) },
    )
    val permissionsDesc = if (hasPermissionAttention) {
        stringResource(R.string.conversation_permission_attention)
    } else {
        stringResource(R.string.route_permissions)
    }
    val settingsDesc = stringResource(R.string.route_settings)
    val cancelText = stringResource(R.string.action_cancel)
    val placeholder = stringResource(R.string.conversation_search_hint)
    val clearDescription = stringResource(R.string.page_clear_84fcd7)

    val buttonsProgress by animateFloatAsState(
        targetValue = if (searchExpanded) 0f else 1f,
        animationSpec = spring(dampingRatio = 0.88f, stiffness = 360f),
        label = "PaneDockButtonsProgress",
    )

    Box(modifier = modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .then(alphaModifier)
                .background(fallbackBandBrush),
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                // 吸收底栏及按钮间隙的点击事件，杜绝点偏按钮时穿透误触背后的对话项，同时放行侧滑手势。
                .pointerInput(Unit) { detectTapGestures { } }
                .windowInsetsPadding(dockInsets)
                .padding(
                    top = ConversationPanelMetrics.BottomDockVerticalPadding,
                    bottom = ConversationPanelMetrics.BottomDockVerticalPadding,
                ),
        ) {
            val colors = EtaTheme.colors
            val isDark = colors.surface.luminance() < 0.5f
            val fallbackBg = colors.surfaceContainerHigh

            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                if (!selectionMode || keepBothBarsMounted) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(if (selectionMode) Modifier.clearAndSetSemantics {} else Modifier)
                            .graphicsLayer {
                                val p = selectionProgress()
                                val a = (1f - p * 2f).fastCoerceIn(0f, 1f)
                                alpha = a
                                val scale = 0.96f + 0.04f * a
                                scaleX = scale
                                scaleY = scale
                            },
                    ) {
                        CoordinatedDockSearchLayout(
                            searchExpanded = searchExpanded,
                            buttonsProgress = { buttonsProgress },
                            horizontalMargin = ConversationPanelMetrics.PaneHorizontalPadding + 4.dp,
                            buttonGap = ConversationPanelMetrics.BottomDockGap,
                            searchBar = {
                                val searchFocusRequester = remember { FocusRequester() }
                                // 拖动年糕形变与顶栏按钮同源（COUI CouiTouchMotion 只观察不消费）；
                                // 展开输入时停用，避免与文本光标拖动打架，收起态拖动/点击展开不受影响。
                                val searchTouchMotion = rememberCouiTouchMotion(!searchExpanded)
                                LaunchedEffect(searchExpanded) {
                                    if (searchExpanded) {
                                        runCatching { searchFocusRequester.requestFocus() }
                                    }
                                }
                                val searchTextStyle = TextStyle(
                                    color = colors.onSurface,
                                    fontSize = 15.sp,
                                    lineHeight = 20.sp,
                                )
                                val placeholderTextStyle = TextStyle(
                                    color = colors.onSurfaceVariantSummary,
                                    fontSize = 15.sp,
                                    lineHeight = 20.sp,
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(ConversationPanelMetrics.BottomDockHeight)
                                            .graphicsLayer {
                                                translationX = searchTouchMotion.translationX.value
                                                translationY = searchTouchMotion.translationY.value
                                                scaleX = searchTouchMotion.scaleX.value
                                                scaleY = searchTouchMotion.scaleY.value
                                            }
                                            .couiTouchMotion(searchTouchMotion, !searchExpanded)
                                            .etaDockGlassSurface(
                                                backdrop = backdrop,
                                                shape = CouiShape(
                                                    ConversationPanelMetrics.BottomDockHeight / 2,
                                                    cornerWeight = 2f,
                                                ),
                                                fallbackColor = fallbackBg,
                                            )
                                            .pointerInput(Unit) {
                                                awaitEachGesture {
                                                    awaitFirstDown(
                                                        requireUnconsumed = false,
                                                        pass = PointerEventPass.Initial,
                                                    )
                                                    // 用户主动点按搜索框时恢复正常展开，不依赖可能被系统恢复的焦点态。
                                                    ignoreRestoredFocus = false
                                                    if (!searchExpanded) setSearchExpanded(true)
                                                }
                                            }
                                            .padding(start = 14.dp, end = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        EtaIcon(
                                            imageVector = EtaIcons.Search,
                                            contentDescription = null,
                                            modifier = Modifier
                                                .padding(end = 8.dp)
                                                .size(EtaIconSizes.ListAction),
                                            tint = if (searchExpanded) colors.primary else colors.onSurfaceVariantSummary,
                                        )
                                        // 44dp 胶囊内直接使用单行 BasicTextField：placeholder 仅在空查询时绘制，
                                        // 查询文本与清除按钮都参与 Row 布局，避免 COUI TextField 52dp 最小高度/浮动标题裁切。
                                        BasicTextField(
                                            value = query,
                                            onValueChange = onSearchChange,
                                            modifier = Modifier
                                                .weight(1f)
                                                .focusRequester(searchFocusRequester)
                                                .semantics {
                                                    onClick {
                                                        ignoreRestoredFocus = false
                                                        if (!searchExpanded) setSearchExpanded(true)
                                                        true
                                                    }
                                                }
                                                .onFocusChanged { state ->
                                                    if (state.isFocused && !searchExpanded) {
                                                        if (ignoreRestoredFocus) {
                                                            // 取消/收起后的焦点恢复不再重新展开搜索，也不把 IME 带回。
                                                            keyboard?.hide()
                                                        } else {
                                                            setSearchExpanded(true)
                                                        }
                                                    }
                                                },
                                            singleLine = true,
                                            textStyle = searchTextStyle,
                                            cursorBrush = SolidColor(colors.primary),
                                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                            keyboardActions = KeyboardActions(
                                                onSearch = {
                                                    keyboard?.hide()
                                                    focusManager.clearFocus()
                                                },
                                            ),
                                            decorationBox = { innerTextField ->
                                                Box(contentAlignment = Alignment.CenterStart) {
                                                    if (query.isEmpty()) {
                                                        BasicText(
                                                            text = placeholder,
                                                            style = placeholderTextStyle,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis,
                                                        )
                                                    }
                                                    innerTextField()
                                                }
                                            },
                                        )
                                        if (query.isNotEmpty()) {
                                            EtaIconButton(
                                                onClick = { onSearchChange("") },
                                                modifier = Modifier
                                                    .padding(start = 4.dp)
                                                    .size(32.dp),
                                                minWidth = 32.dp,
                                                minHeight = 32.dp,
                                                backgroundColor = fallbackBg,
                                                backdrop = backdrop,
                                            ) {
                                                EtaIcon(
                                                    imageVector = EtaIcons.SearchBoxClear,
                                                    contentDescription = clearDescription,
                                                    modifier = Modifier.size(EtaIconSizes.Inline),
                                                    tint = colors.onSurfaceVariantActions,
                                                )
                                            }
                                        }
                                    }
                                    if (searchExpanded) {
                                        Box(
                                            modifier = Modifier.padding(
                                                start = ConversationPanelMetrics.BottomDockGap,
                                                top = 16.dp,
                                                bottom = 16.dp,
                                            ),
                                        ) {
                                            // 与搜索胶囊/底栏圆钮同一底栏玻璃管线，避免展开态材质跳变。
                                            EtaGlassIconButton(
                                                onClick = { setSearchExpanded(false) },
                                                backdrop = backdrop,
                                                icon = EtaIcons.Close1,
                                                tint = colors.onSurface,
                                                contentDescription = cancelText,
                                                size = ConversationPanelMetrics.DockButtonSize,
                                                iconSize = EtaIconSizes.Standard,
                                            )
                                        }
                                    }
                                }
                            },
                            // 排序：工具（权限）在左、搜索居中、设置在右。
                            leadingButton = {
                                PaneDockCircleButton(
                                    backdrop = backdrop,
                                    icon = EtaIcons.Security2,
                                    category = EtaIconCategory.Permission,
                                    contentDescription = permissionsDesc,
                                    showBadge = hasPermissionAttention,
                                    enabled = !searchExpanded && !selectionMode,
                                    onClick = onOpenPermissions,
                                )
                            },
                            trailingButton = {
                                PaneDockCircleButton(
                                    backdrop = backdrop,
                                    icon = EtaIcons.Settings,
                                    category = EtaIconCategory.General,
                                    contentDescription = settingsDesc,
                                    showBadge = false,
                                    enabled = !searchExpanded && !selectionMode,
                                    onClick = onOpenSettings,
                                )
                            },
                        )
                    }
                }
                if (selectionMode || keepBothBarsMounted) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(if (!selectionMode) Modifier.clearAndSetSemantics {} else Modifier)
                            .graphicsLayer {
                                val p = selectionProgress()
                                val a = ((p - 0.3f) / 0.7f).fastCoerceIn(0f, 1f)
                                alpha = a
                                val scale = 0.96f + 0.04f * a
                                scaleX = scale
                                scaleY = scale
                            },
                    ) {
                        PaneSelectionBottomBar(
                            selectedCount = selectedCount,
                            fallbackBg = fallbackBg,
                            isDark = isDark,
                            backdrop = backdrop,
                            onBatchMove = { if (selectionMode) onBatchMove() },
                            onBatchDelete = { if (selectionMode) onBatchDelete() },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PaneSelectionBottomBar(
    selectedCount: Int,
    fallbackBg: Color,
    isDark: Boolean,
    backdrop: CouiBackdrop?,
    onBatchMove: () -> Unit,
    onBatchDelete: () -> Unit,
) {
    val colors = EtaTheme.colors
    val enabled = selectedCount > 0
    val moveContentColor = if (enabled) colors.onSurface else colors.disabledOnSurface
    val deleteContentColor = if (enabled) colors.error else colors.disabledOnSurface
    val deleteSurface = if (enabled) {
        colors.error.copy(alpha = if (isDark) 0.16f else 0.08f)
            .compositeOver(fallbackBg)
    } else {
        fallbackBg
    }
    val deleteBorder = if (enabled) {
        colors.error.copy(alpha = if (isDark) 0.30f else 0.18f)
    } else {
        Color.Transparent
    }
    val moveLabel = stringResource(R.string.project_move_batch_action)
    val deleteLabel = if (selectedCount > 0) {
        pluralStringResource(R.plurals.conversation_batch_delete_action, selectedCount, selectedCount)
    } else {
        stringResource(R.string.action_delete)
    }
    val baseColors = CouiButtonDefaults.secondaryColors(isDark)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = ConversationPanelMetrics.PaneHorizontalPadding + 4.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        EtaButton(
            modifier = Modifier
                .weight(1f)
                .height(ConversationPanelMetrics.BottomDockHeight),
            onClick = onBatchMove,
            enabled = enabled,
            backdrop = backdrop,
            colors = baseColors.copy(
                surface = fallbackBg,
                disabledSurface = fallbackBg,
                content = moveContentColor,
                disabledContent = moveContentColor,
            ),
        ) {
            EtaIcon(
                imageVector = EtaIcons.MoveFile,
                contentDescription = null,
                modifier = Modifier.size(EtaIconSizes.ListAction),
                tint = moveContentColor,
            )
            Spacer(Modifier.width(6.dp))
            EtaText(
                text = moveLabel,
                style = EtaTheme.textStyles.body1.copy(fontSize = 15.sp),
                fontWeight = FontWeight.SemiBold,
                color = moveContentColor,
                maxLines = 1,
            )
        }

        EtaButton(
            modifier = Modifier
                .weight(1f)
                .height(ConversationPanelMetrics.BottomDockHeight)
                .etaBorder(width = 0.5.dp, color = deleteBorder, shape = CircleShape),
            onClick = onBatchDelete,
            enabled = enabled,
            backdrop = backdrop,
            colors = baseColors.copy(
                surface = deleteSurface,
                disabledSurface = fallbackBg,
                content = deleteContentColor,
                disabledContent = deleteContentColor,
            ),
        ) {
            EtaIcon(
                imageVector = EtaIcons.Delete,
                contentDescription = null,
                modifier = Modifier.size(EtaIconSizes.ListAction),
                tint = deleteContentColor,
            )
            Spacer(Modifier.width(6.dp))
            EtaText(
                text = deleteLabel,
                style = EtaTheme.textStyles.body1.copy(fontSize = 15.sp),
                fontWeight = FontWeight.SemiBold,
                color = deleteContentColor,
                maxLines = 1,
            )
        }
    }
}

/**
 * 协调底栏三件套（左工具圆钮 + 中搜索胶囊 + 右设置圆钮）的同步过渡。
 * 展开搜索时两圆钮立即禁用点击/焦点/语义并向两侧滑出淡出，搜索栏扩展至全宽；
 * 收起时反向回归。按钮外包 16dp 透明垫层容纳投影，测量时扣除。
 */
@Composable
private fun CoordinatedDockSearchLayout(
    searchExpanded: Boolean,
    buttonsProgress: () -> Float,
    horizontalMargin: Dp,
    buttonGap: Dp,
    leadingButton: @Composable () -> Unit,
    searchBar: @Composable () -> Unit,
    trailingButton: @Composable () -> Unit,
) {
    Layout(
        modifier = Modifier.fillMaxWidth(),
        content = {
            Box(
                modifier = Modifier
                    .focusProperties { canFocus = !searchExpanded }
                    .then(if (searchExpanded) Modifier.clearAndSetSemantics {} else Modifier),
            ) {
                Box(modifier = Modifier.padding(16.dp)) { leadingButton() }
            }
            Box { searchBar() }
            Box(
                modifier = Modifier
                    .focusProperties { canFocus = !searchExpanded }
                    .then(if (searchExpanded) Modifier.clearAndSetSemantics {} else Modifier),
            ) {
                Box(modifier = Modifier.padding(16.dp)) { trailingButton() }
            }
        },
    ) { measurables, constraints ->
        val marginPx = horizontalMargin.roundToPx()
        val gapPx = buttonGap.roundToPx()
        val progress = buttonsProgress().fastCoerceIn(0f, 1f)
        val shadowPadPx = 16.dp.roundToPx()
        val leadingPlaceable = measurables[0].measure(constraints.copy(minWidth = 0, minHeight = 0))
        val trailingPlaceable = measurables[2].measure(constraints.copy(minWidth = 0, minHeight = 0))
        val leadingWidth = (leadingPlaceable.width - 2 * shadowPadPx).coerceAtLeast(0)
        val trailingWidth = (trailingPlaceable.width - 2 * shadowPadPx).coerceAtLeast(0)
        val buttonsHeight = maxOf(
            (leadingPlaceable.height - 2 * shadowPadPx).coerceAtLeast(0),
            (trailingPlaceable.height - 2 * shadowPadPx).coerceAtLeast(0),
        )
        val reservedStartPx = ((leadingWidth + gapPx) * progress).fastRoundToInt().coerceAtLeast(0)
        val reservedEndPx = ((trailingWidth + gapPx) * progress).fastRoundToInt().coerceAtLeast(0)
        val searchWidth = (constraints.maxWidth - 2 * marginPx - reservedStartPx - reservedEndPx)
            .coerceAtLeast(1)
        val searchPlaceable = measurables[1].measure(
            Constraints.fixedWidth(searchWidth).copy(
                minHeight = 0,
                maxHeight = Constraints.Infinity,
            ),
        )
        val layoutHeight = buttonsHeight.coerceAtLeast(ConversationPanelMetrics.BottomDockHeight.roundToPx())
        layout(constraints.maxWidth, layoutHeight) {
            searchPlaceable.placeRelative(
                x = marginPx + reservedStartPx,
                y = (layoutHeight - searchPlaceable.height) / 2,
            )
            if (progress > 0.01f) {
                val slidePx = ((1f - progress) * (leadingWidth + marginPx) * 0.35f).fastRoundToInt()
                val leadingX = marginPx - shadowPadPx - slidePx
                val trailingX = constraints.maxWidth - marginPx - trailingWidth - shadowPadPx + slidePx
                val y = (layoutHeight - leadingPlaceable.height) / 2
                if (progress >= 0.999f) {
                    leadingPlaceable.placeRelative(x = leadingX, y = y)
                    trailingPlaceable.placeRelative(x = trailingX, y = y)
                } else {
                    leadingPlaceable.placeRelativeWithLayer(x = leadingX, y = y) {
                        alpha = progress
                        val scale = 0.8f + 0.2f * progress
                        scaleX = scale
                        scaleY = scale
                    }
                    trailingPlaceable.placeRelativeWithLayer(x = trailingX, y = y) {
                        alpha = progress
                        val scale = 0.8f + 0.2f * progress
                        scaleX = scale
                        scaleY = scale
                    }
                }
            }
        }
    }
}

@Composable
private fun PaneDockCircleButton(
    backdrop: CouiBackdrop?,
    icon: ImageVector,
    category: EtaIconCategory,
    contentDescription: String,
    showBadge: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    // 圆钮底衬保留（按钮容器），字形按类别饱和色着色。
    val iconTint = category.glyphColor(EtaTheme.isDark)
    // 徽标描边与侧栏卡片底色同口径（浅色近白/深色 surfaceContainer），在玻璃圆钮边缘上分离黄点。
    val badgeBorderColor = conversationPaneCardColor()

    // 与搜索胶囊同一底栏玻璃管线（etaDockGlassSurface），三件套同材质同高。
    EtaGlassIconButton(
        onClick = onClick,
        backdrop = backdrop,
        icon = icon,
        tint = iconTint,
        contentDescription = contentDescription,
        enabled = enabled,
        size = ConversationPanelMetrics.DockButtonSize,
        iconSize = EtaIconSizes.ListAction,
        badge = {
            if (showBadge) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 7.dp, end = 7.dp)
                        .size(9.dp)
                        .clip(CircleShape)
                        .background(badgeBorderColor)
                        .padding(1.5.dp)
                        .clip(CircleShape)
                        .background(StatusWarning),
                )
            }
        },
    )
}
