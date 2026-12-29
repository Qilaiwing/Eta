package io.github.qilaiwing.eta.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import com.itos.coui.effect.couiButtonFeedback
import com.itos.coui.menu.CouiMenuDefaults
import com.itos.coui.menu.CouiMenuStyle
import com.itos.coui.menu.rememberCouiWindowBackdrop
import com.itos.coui.scroll.couiVerticalScroll
import com.itos.coui.scroll.rememberCouiOverscrollEffect
import io.github.qilaiwing.eta.R
import io.github.qilaiwing.eta.data.model.ReasoningEffort
import io.github.qilaiwing.eta.ui.coui.EtaBottomSheet
import io.github.qilaiwing.eta.ui.coui.EtaIcon
import io.github.qilaiwing.eta.ui.coui.EtaIconSizes
import io.github.qilaiwing.eta.ui.coui.EtaIcons
import io.github.qilaiwing.eta.ui.coui.EtaLoadingIndicator
import io.github.qilaiwing.eta.ui.coui.EtaSlider
import io.github.qilaiwing.eta.ui.coui.EtaText
import io.github.qilaiwing.eta.ui.coui.EtaTheme
import io.github.qilaiwing.eta.ui.coui.etaPopupGlassSurface
import io.github.qilaiwing.eta.ui.model.AgentModelOptionUi
import io.github.qilaiwing.eta.ui.model.AgentModelPickerUiState
import io.github.qilaiwing.eta.ui.model.filterGroups
import io.github.qilaiwing.eta.ui.model.modelCount
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

/**
 * 聊天首页顶栏的复合标题与模型切换入口：
 * - 新对话（未开启对话、无标题）：居中玻璃模型胶囊 `[ 品牌标 模型名 ▾ ]`，与左右顶栏按钮同一材质管线；
 * - 对话进行中：上行会话标题，下行紧凑模型副标题（品牌标 + 模型名 + chevron），整块可点切换模型；
 * - 角色对话：左侧头像直达角色详情，右侧双行展示会话标题（无标题时回落角色名）与模型副标题。
 *
 * 有标题/角色态为原版双行裸呈现，不做胶囊化、不加边框轮廓，仅保留按压反馈；思考档位不在顶栏显形，
 * 只保留在无障碍描述中，档位调节在点击后的选择浮层内完成。
 * 切换中在副行 chevron 槽位叠加微型 loading（chevron 淡出、槽位常驻不跳宽）；
 * 禁用（流式输出/无可用模型）时按原版隐藏 chevron，标题不降透明度。
 */
@Composable
internal fun AgentTopBarChatHeader(
    conversationTitle: String?,
    character: RoleplayChatUi?,
    state: AgentModelPickerUiState,
    isStreaming: Boolean,
    onModelSelected: (String) -> Unit,
    onOpenCharacter: () -> Unit,
    modifier: Modifier = Modifier,
    reasoningEffort: ReasoningEffort = ReasoningEffort.DEFAULT,
    availableReasoningEfforts: List<ReasoningEffort> = emptyList(),
    onReasoningEffortChange: (ReasoningEffort) -> Unit = {},
) {
    var showPopup by remember { mutableStateOf(false) }
    var showSheet by remember { mutableStateOf(false) }
    var sheetSession by remember { mutableIntStateOf(0) }
    val selected = state.selectedModel
    val enabled = !isStreaming && state.providerGroups.isNotEmpty()
    val canTriggerPicker = enabled && !state.isChanging
    LaunchedEffect(enabled) {
        if (!enabled) {
            showPopup = false
            showSheet = false
        }
    }

    val colors = EtaTheme.colors
    val isDark = EtaTheme.isDark
    val currentModel = selected?.displayName ?: stringResource(R.string.model_not_selected)
    val switchModelDescription = if (availableReasoningEfforts.isNotEmpty()) {
        stringResource(
            R.string.model_switch_current_with_effort,
            currentModel,
            reasoningEffortOptionLabel(reasoningEffort),
        )
    } else {
        stringResource(R.string.model_switch_current, currentModel)
    }
    val ink = colors.onSurface.copy(alpha = 1f)
    val subtitleColor = ink.copy(alpha = if (isDark) 0.56f else 0.52f)
    val chevronColor = ink.copy(alpha = if (isDark) 0.46f else 0.42f)
    val chevronAlpha by animateFloatAsState(
        targetValue = if (canTriggerPicker) 1f else 0f,
        animationSpec = tween(durationMillis = 160),
        label = "modelHeaderChevronAlpha",
    )
    val interactionSource = remember { MutableInteractionSource() }

    val triggerModelPicker: () -> Unit = {
        if (canTriggerPicker) {
            if (state.modelCount <= ModelPopupLimit) {
                showPopup = true
            } else {
                sheetSession += 1
                showSheet = true
            }
        }
    }

    Box(modifier = modifier) {
        when {
            character != null -> {
                val avatarInteractionSource = remember { MutableInteractionSource() }
                val avatarBorderColor = if (isDark) {
                    Color.White.copy(alpha = 0.14f)
                } else {
                    Color.Black.copy(alpha = 0.08f)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable(
                                interactionSource = avatarInteractionSource,
                                indication = null,
                                role = Role.Button,
                                onClick = onOpenCharacter,
                            )
                            .semantics { contentDescription = character.characterName }
                            .padding(2.dp),
                    ) {
                        CharacterAvatar(
                            name = character.characterName,
                            avatarPath = character.avatarPath,
                            size = 28.dp,
                            shape = CircleShape,
                            borderWidth = 0.5.dp,
                            borderColor = avatarBorderColor,
                        )
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                    Column(
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .clip(RoundedCornerShape(10.dp))
                            .couiButtonFeedback(
                                dark = isDark,
                                interactionSource = interactionSource,
                                enabled = canTriggerPicker,
                            )
                            .clickable(
                                interactionSource = interactionSource,
                                indication = null,
                                enabled = canTriggerPicker,
                                role = Role.Button,
                                onClick = triggerModelPicker,
                            )
                            .semantics { contentDescription = switchModelDescription }
                            .padding(horizontal = 6.dp, vertical = 3.dp),
                    ) {
                        val headerTitle = conversationTitle?.takeIf(String::isNotBlank) ?: character.characterName
                        EtaText(
                            text = headerTitle,
                            style = EtaTheme.textStyles.body1.copy(
                                fontSize = 15.5.sp,
                                lineHeight = 19.sp,
                                fontWeight = FontWeight.SemiBold,
                            ),
                            color = colors.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        ModelSubtitleRow(
                            selected = selected,
                            modelName = currentModel,
                            textColor = subtitleColor,
                            chevronColor = chevronColor,
                            showChevron = enabled,
                            chevronAlpha = chevronAlpha,
                            isChanging = state.isChanging,
                        )
                    }
                }
            }

            !conversationTitle.isNullOrBlank() -> {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .couiButtonFeedback(
                            dark = isDark,
                            interactionSource = interactionSource,
                            enabled = canTriggerPicker,
                        )
                        .clickable(
                            interactionSource = interactionSource,
                            indication = null,
                            enabled = canTriggerPicker,
                            role = Role.Button,
                            onClick = triggerModelPicker,
                        )
                        .semantics { contentDescription = switchModelDescription }
                        .padding(horizontal = 10.dp, vertical = 3.dp),
                ) {
                    EtaText(
                        text = conversationTitle,
                        style = EtaTheme.textStyles.body1.copy(
                            fontSize = 15.5.sp,
                            lineHeight = 19.sp,
                            fontWeight = FontWeight.SemiBold,
                        ),
                        color = colors.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    ModelSubtitleRow(
                        selected = selected,
                        modelName = currentModel,
                        textColor = subtitleColor,
                        chevronColor = chevronColor,
                        showChevron = enabled,
                        chevronAlpha = chevronAlpha,
                        isChanging = state.isChanging,
                    )
                }
            }

            else -> {
                NewConversationModelPill(
                    selected = selected,
                    modelName = currentModel,
                    enabled = canTriggerPicker,
                    isChanging = state.isChanging,
                    chevronAlpha = chevronAlpha,
                    contentDescription = switchModelDescription,
                    onClick = triggerModelPicker,
                )
            }
        }

        val select = rememberConfirmedSelection { modelId ->
            showPopup = false
            if (modelId != null) onModelSelected(modelId)
        }
        val selectedId = select.pending?.let { it.modelId } ?: state.selectedModel?.id

        ModelPickerPopup(
            expanded = showPopup,
            state = state,
            selectedId = selectedId,
            reasoningEffort = reasoningEffort,
            availableReasoningEfforts = availableReasoningEfforts,
            reasoningEnabled = !isStreaming,
            onReasoningEffortChange = onReasoningEffortChange,
            onSelect = { modelId -> select(modelId) },
            onDismissRequest = { showPopup = false },
        )

        EtaBottomSheet(
            visible = showSheet,
            onDismissRequest = { showSheet = false },
            title = stringResource(R.string.model_picker_title),
            scrollableContent = false,
            // 模型切换不压暗背景，与 ≤8 浮层分支（scrimAlpha = 0f）一致；外点/返回关闭保留。
            dimAmount = 0f,
        ) {
            key(sheetSession) {
                ModelSheetContent(
                    state = state,
                    reasoningEffort = reasoningEffort,
                    availableReasoningEfforts = availableReasoningEfforts,
                    reasoningEnabled = !isStreaming,
                    onReasoningEffortChange = onReasoningEffortChange,
                    onModelSelected = { modelId ->
                        showSheet = false
                        onModelSelected(modelId)
                    },
                )
            }
        }
    }
}

/**
 * 新对话模型胶囊：与左右顶栏按钮同一入口 [EtaTopBarCapsuleButton]（顶栏按钮的胶囊变体），
 * 同浮动玻璃材质、轮廓光、底色与按压反馈，高 40dp 与两侧圆钮齐平、水平内边距由顶栏按钮统一。
 * 浅深色同一实现（无浅色实面特例分支），降级路径与顶栏文字钮一致（COUI Button 次级胶囊）。
 * 内容为品牌标 + 模型名（长名截断）+ chevron 常驻槽位；禁用/切换中只降内容色与品牌标、
 * chevron 淡出并叠加微型 loading，表面材质不叠 alpha，避免与两侧按钮底色拉开。
 */
@Composable
private fun NewConversationModelPill(
    selected: AgentModelOptionUi?,
    modelName: String,
    enabled: Boolean,
    isChanging: Boolean,
    chevronAlpha: Float,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    EtaTopBarCapsuleButton(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        contentDescription = contentDescription,
    ) {
        ModelPillContent(selected, modelName, enabled, isChanging, chevronAlpha)
    }
}

@Composable
private fun ModelPillContent(
    selected: AgentModelOptionUi?,
    modelName: String,
    enabled: Boolean,
    isChanging: Boolean,
    chevronAlpha: Float,
) {
    val colors = EtaTheme.colors
    Row(verticalAlignment = Alignment.CenterVertically) {
            Box(modifier = Modifier.graphicsLayer { alpha = if (enabled) 1f else 0.55f }) {
                ModelBrandMark(
                    modelId = selected?.modelId,
                    displayName = selected?.displayName ?: modelName,
                    sourceType = selected?.providerSourceType,
                    size = 18.dp,
                )
            }
            Spacer(modifier = Modifier.width(6.dp))
            EtaText(
                text = modelName,
                style = EtaTheme.textStyles.body2,
                fontWeight = FontWeight.Medium,
                color = if (enabled) colors.onSurface else colors.disabledOnSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 168.dp),
            )
            Spacer(modifier = Modifier.width(2.dp))
            Box(
                modifier = Modifier.size(EtaIconSizes.Meta),
                contentAlignment = Alignment.Center,
            ) {
                EtaIcon(
                    imageVector = EtaIcons.ExpandList,
                    contentDescription = null,
                    modifier = Modifier
                        .size(EtaIconSizes.Meta)
                        .graphicsLayer { alpha = chevronAlpha },
                    tint = if (enabled) colors.onSurfaceSecondary else colors.disabledOnSurface,
                )
                if (isChanging) {
                    EtaLoadingIndicator(size = 12.dp)
                }
            }
    }
}

/**
 * 有标题/角色态的模型副行（原版呈现）：小品牌标 + 紧凑模型名 + chevron。
 * 禁用时按原版隐藏 chevron；切换中保留槽位、chevron 淡出并叠加微型 loading，避免宽度跳变。
 */
@Composable
private fun ModelSubtitleRow(
    selected: AgentModelOptionUi?,
    modelName: String,
    textColor: Color,
    chevronColor: Color,
    showChevron: Boolean,
    chevronAlpha: Float,
    isChanging: Boolean,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(top = 1.dp),
    ) {
        ModelBrandMark(
            modelId = selected?.modelId,
            displayName = selected?.displayName ?: modelName,
            sourceType = selected?.providerSourceType,
            size = 11.dp,
        )
        Spacer(modifier = Modifier.width(4.dp))
        EtaText(
            text = modelName,
            style = EtaTheme.textStyles.footnote2.copy(
                fontSize = 11.5.sp,
                lineHeight = 14.sp,
            ),
            color = textColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = 168.dp),
        )
        if (showChevron || isChanging) {
            Box(
                modifier = Modifier.size(EtaIconSizes.Meta),
                contentAlignment = Alignment.Center,
            ) {
                EtaIcon(
                    imageVector = EtaIcons.ExpandList,
                    contentDescription = null,
                    modifier = Modifier
                        .size(EtaIconSizes.Meta)
                        .graphicsLayer { alpha = chevronAlpha },
                    tint = chevronColor,
                )
                if (isChanging) {
                    EtaLoadingIndicator(size = 10.dp)
                }
            }
        }
    }
}

/**
 * 模型选择浮层：Eta 自绘 Popup，只借 COUI Menu 规格/材质原语（玻璃表面采样
 * 窗口源 + [CouiMenuDefaults.shape]、宽 160-256、容器纵 padding 8、行高 40、
 * 勾选选中模式、列表按压 feedback），并非 COUI Menu 组件；模型数超过上限时
 * 才改走 COUI BottomSheet。入场不用 COUI scale-visibility 的回弹弹簧
 * （0.8→1、bounce 0.35，真机即点开弹动一下），改无回弹的短淡入 +
 * 0.96→1 顶部锚定微缩放；锚定触发入口，超出窗口时自动翻转到上方。
 */
@Composable
private fun ModelPickerPopup(
    expanded: Boolean,
    state: AgentModelPickerUiState,
    selectedId: String?,
    reasoningEffort: ReasoningEffort,
    availableReasoningEfforts: List<ReasoningEffort>,
    reasoningEnabled: Boolean,
    onReasoningEffortChange: (ReasoningEffort) -> Unit,
    onSelect: (String) -> Unit,
    onDismissRequest: () -> Unit,
) {
    val density = LocalDensity.current
    val marginPx = with(density) { 8.dp.roundToPx() }
    val gapPx = with(density) { 6.dp.roundToPx() }
    val provider = remember(marginPx, gapPx) {
        object : PopupPositionProvider {
            override fun calculatePosition(
                anchorBounds: androidx.compose.ui.unit.IntRect,
                windowSize: androidx.compose.ui.unit.IntSize,
                layoutDirection: androidx.compose.ui.unit.LayoutDirection,
                popupContentSize: androidx.compose.ui.unit.IntSize,
            ): IntOffset {
                val minX = marginPx
                val maxX = (windowSize.width - popupContentSize.width - marginPx).coerceAtLeast(minX)
                val centeredX = anchorBounds.left + (anchorBounds.width - popupContentSize.width) / 2
                val x = centeredX.coerceIn(minX, maxX)
                val maxY = (windowSize.height - popupContentSize.height - marginPx).coerceAtLeast(marginPx)
                val below = anchorBounds.bottom + gapPx
                val above = anchorBounds.top - gapPx - popupContentSize.height
                val y = if (below <= maxY) below.coerceAtLeast(marginPx) else above.coerceIn(marginPx, maxY)
                return IntOffset(x, y)
            }
        }
    }
    // 平稳入退场：progress 0→1 无回弹；退场保留组合到动画结束，快速重开
    // 时从当前进度续播，不跳变、不弹动。首帧即目标外的值，避免闪现。
    var present by remember { mutableStateOf(expanded) }
    val enterProgress = remember { Animatable(if (expanded) 1f else 0f) }
    LaunchedEffect(expanded) {
        if (expanded) {
            present = true
            enterProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
            )
        } else if (present) {
            enterProgress.animateTo(
                targetValue = 0f,
                animationSpec = tween(durationMillis = 140, easing = FastOutSlowInEasing),
            )
            if (!expanded) present = false
        }
    }
    if (!present) return
    val menuStyle = CouiMenuDefaults.style(dark = EtaTheme.isDark)
    Popup(
        popupPositionProvider = provider,
        onDismissRequest = onDismissRequest,
        properties = PopupProperties(
            focusable = expanded,
            dismissOnBackPress = expanded,
            dismissOnClickOutside = expanded,
            // 钉死无遮罩/无窗口模糊：灰晕只可能来自窗口层 dim/blurBehind，
            // 背景处理只由浮层自身玻璃材质承担（深浅色一致）。
            scrimAlpha = 0f,
            blurBehindRadius = 0.dp,
        ),
    ) {
        Column(
            modifier = Modifier
                .graphicsLayer {
                    val progress = enterProgress.value.coerceIn(0f, 1f)
                    alpha = progress
                    val scale = 0.96f + 0.04f * progress
                    scaleX = scale
                    scaleY = scale
                    transformOrigin = TransformOrigin(0.5f, 0f)
                    translationY = (-4).dp.toPx() * (1f - progress)
                }
                .widthIn(min = 160.dp, max = 256.dp)
                .heightIn(max = ModelPopupMaxHeight)
                .etaPopupGlassSurface(
                    backdrop = rememberCouiWindowBackdrop(),
                    shape = CouiMenuDefaults.shape,
                    fallbackColor = menuStyle.colors.container,
                    borderColor = menuStyle.colors.outlineVariant,
                    dark = EtaTheme.isDark,
                )
                .padding(vertical = 8.dp),
        ) {
            if (availableReasoningEfforts.isNotEmpty()) {
                ReasoningEffortSliderSection(
                    effort = reasoningEffort,
                    availableEfforts = availableReasoningEfforts,
                    onEffortChange = onReasoningEffortChange,
                    enabled = reasoningEnabled,
                    modifier = Modifier
                        .padding(horizontal = 20.dp)
                        .padding(top = 2.dp, bottom = 6.dp),
                )
                ModelMenuDivider(menuStyle)
            }
            // 思考强度固定在上方，模型列表占用剩余高度并独立滚动，避免浮层被裁切。
            ModelPickerPopupContent(
                state = state,
                selectedId = selectedId,
                menuStyle = menuStyle,
                onSelect = onSelect,
                modifier = Modifier.weight(1f, fill = false),
            )
        }
    }
}

/** COUI Menu 分隔线：总高 8dp、线厚 1dp、左右内缩 20dp、outlineVariant alpha ×0.6。 */
@Composable
private fun ModelMenuDivider(menuStyle: CouiMenuStyle) {
    val outline = menuStyle.colors.outlineVariant
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(8.dp)
            .padding(horizontal = 20.dp, vertical = 3.5.dp)
            .background(outline.copy(alpha = outline.alpha * 0.6f)),
    )
}

@Composable
private fun ModelPopupItem(
    model: AgentModelOptionUi,
    summary: String?,
    selected: Boolean,
    menuStyle: CouiMenuStyle,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    // 勾选选中模式（与 COUI Menu/EtaMenu 一致）：选中不改文字色、不加底色，仅行尾对勾。
    val textColor = menuStyle.colors.onSurface
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = ModelPopupItemMinHeight)
            .padding(horizontal = ModelPopupItemHorizontalInset, vertical = 1.5.dp)
            .clip(CouiMenuDefaults.itemShape)
            .couiButtonFeedback(
                dark = menuStyle.dark ?: EtaTheme.isDark,
                interactionSource = interactionSource,
                enabled = true,
                list = true,
            )
            .semantics(mergeDescendants = true) {}
            .selectable(
                selected = selected,
                interactionSource = interactionSource,
                indication = null,
                role = Role.RadioButton,
                onClick = onClick,
            )
            .padding(
                horizontal = ModelPopupItemPaddingHorizontal,
                vertical = ModelPopupItemPaddingVertical,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ModelBrandMark(
            modelId = model.modelId,
            displayName = model.displayName,
            sourceType = model.providerSourceType,
            size = 20.dp,
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            EtaText(
                text = model.displayName,
                style = menuStyle.itemTextStyle,
                color = textColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (summary != null) {
                EtaText(
                    text = summary,
                    style = menuStyle.headerTextStyle,
                    color = menuStyle.colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(modifier = Modifier.width(ModelPopupItemIconGap))
        // 对勾常驻占位（24dp）：未选中时以透明色保留槽位，选中切换不引起文字宽度跳变。
        EtaIcon(
            imageVector = EtaIcons.Ok,
            contentDescription = null,
            modifier = Modifier.size(24.dp),
            tint = if (selected) menuStyle.colors.onSurface else Color.Transparent,
        )
    }
}

internal data class ModelPickerFollowOption(
    val title: String,
    val subtitle: String?,
    val modelId: String?,
    val sourceType: String?,
)

private sealed interface ModelSheetEntry {
    val key: String

    data class Follow(val option: ModelPickerFollowOption) : ModelSheetEntry {
        override val key: String get() = "follow_primary"
    }

    data class Header(val providerId: String, val name: String) : ModelSheetEntry {
        override val key: String get() = "header:$providerId"
    }

    data class Option(val model: AgentModelOptionUi) : ModelSheetEntry {
        override val key: String get() = "model:${model.providerId}:${model.id}"
    }
}

@Composable
private fun ModelSheetContent(
    state: AgentModelPickerUiState,
    reasoningEffort: ReasoningEffort,
    availableReasoningEfforts: List<ReasoningEffort>,
    reasoningEnabled: Boolean,
    onReasoningEffortChange: (ReasoningEffort) -> Unit,
    onModelSelected: (String) -> Unit,
) {
    ModelPickerSheetContent(
        pickerState = state,
        selectedModelId = state.selectedModel?.id,
        followOption = null,
        onSelectModel = { modelId ->
            if (modelId != null) onModelSelected(modelId)
        },
        reasoningEffort = reasoningEffort,
        availableReasoningEfforts = availableReasoningEfforts,
        reasoningEnabled = reasoningEnabled,
        onReasoningEffortChange = onReasoningEffortChange,
    )
}

/**
 * 模型选择 BottomSheet 正文。
 *
 * 思考强度参数默认可空/为空：只有主聊天模型选择入口会传入，其他可选模型入口
 * （定时任务、子代理、标题生成等通过 [OptionalModelPickerContent] 复用）不传时自动隐藏滑块。
 */
@Composable
internal fun ModelPickerSheetContent(
    pickerState: AgentModelPickerUiState,
    selectedModelId: String?,
    followOption: ModelPickerFollowOption?,
    onSelectModel: (String?) -> Unit,
    reasoningEffort: ReasoningEffort? = null,
    availableReasoningEfforts: List<ReasoningEffort> = emptyList(),
    reasoningEnabled: Boolean = true,
    onReasoningEffortChange: ((ReasoningEffort) -> Unit)? = null,
) {
    var query by remember { mutableStateOf("") }
    var providerFilter by remember { mutableStateOf<String?>(null) }
    val entries = remember(pickerState.providerGroups, query, providerFilter, followOption) {
        val followEntries = if (followOption != null && query.isBlank() && providerFilter == null) {
            listOf(ModelSheetEntry.Follow(followOption))
        } else {
            emptyList()
        }
        val groupEntries = pickerState.filterGroups(query)
            .filter { providerFilter == null || it.providerId == providerFilter }
            .flatMap { group ->
                // 只看一个服务商时，筛选标签已经说明了归属，分组标题只会重复。
                val header = if (providerFilter == null) {
                    listOf(ModelSheetEntry.Header(group.providerId, group.providerName))
                } else {
                    emptyList()
                }
                header + group.models.map(ModelSheetEntry::Option)
            }
        followEntries + groupEntries
    }
    val selectedIndex = entries.indexOfFirst { entry ->
        when (entry) {
            is ModelSheetEntry.Follow -> selectedModelId == null
            is ModelSheetEntry.Option -> entry.model.id == selectedModelId
            is ModelSheetEntry.Header -> false
        }
    }
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = (selectedIndex - 2).coerceAtLeast(0))
    LaunchedEffect(listState) {
        snapshotFlow { query to providerFilter }.drop(1).collect { listState.scrollToItem(0) }
    }
    val select = rememberConfirmedSelection(onSelectModel)
    val effectiveSelectedId = select.pending?.let { it.modelId } ?: selectedModelId
    val isFollowSelected = if (select.pending != null) {
        select.pending?.modelId == null
    } else {
        selectedModelId == null
    }
    val density = LocalDensity.current
    val sheetHeight = with(density) { LocalWindowInfo.current.containerSize.height.toDp() } * 0.68f

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(sheetHeight)
    ) {
        SettingsSearchField(
            label = stringResource(R.string.ui_search_model_df5586),
            value = query,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp, bottom = 8.dp),
            onChange = { query = it },
        )
        if (pickerState.providerGroups.size > 1) {
            val filterItems = buildList {
                add(
                    EtaChipTabItem(
                        key = "__all__",
                        label = stringResource(R.string.model_picker_filter_all),
                    ),
                )
                pickerState.providerGroups.forEach { group ->
                    add(EtaChipTabItem(key = group.providerId, label = group.providerName))
                }
            }
            EtaChipTabRow(
                items = filterItems,
                selectedKey = providerFilter ?: "__all__",
                onSelectedKeyChange = { key ->
                    providerFilter = (key as? String)?.takeIf { it != "__all__" }
                },
                modifier = Modifier.padding(bottom = 8.dp),
            )
        }
        if (reasoningEffort != null && availableReasoningEfforts.isNotEmpty()) {
            ReasoningEffortSliderSection(
                effort = reasoningEffort,
                availableEfforts = availableReasoningEfforts,
                onEffortChange = { effort -> onReasoningEffortChange?.invoke(effort) },
                enabled = reasoningEnabled && onReasoningEffortChange != null,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(top = 2.dp, bottom = 6.dp),
            )
            ModelMenuDivider(CouiMenuDefaults.style(dark = EtaTheme.isDark))
        }
        LazyColumn(
            overscrollEffect = rememberCouiOverscrollEffect(),
            state = listState,
            contentPadding = PaddingValues(top = 2.dp, bottom = 16.dp),
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                // 裁剪在滚动容器之外：回弹/overscroll 时列表内容不穿透到搜索栏与标题区。
                .clipToBounds(),
        ) {
            if (entries.isEmpty()) {
                item(key = "empty") {
                    EtaText(
                        text = stringResource(R.string.page_no_matching_model_found_ae7e96),
                        style = EtaTheme.textStyles.body2,
                        color = EtaTheme.colors.onSurfaceVariantSummary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 48.dp),
                    )
                }
            }
            items(entries, key = ModelSheetEntry::key, contentType = { it::class }) { entry ->
                when (entry) {
                    is ModelSheetEntry.Follow -> ModelPickerOptionRow(
                        title = entry.option.title,
                        subtitle = entry.option.subtitle,
                        modelId = entry.option.modelId,
                        sourceType = entry.option.sourceType,
                        selected = isFollowSelected,
                        onClick = { select(null) },
                    )
                    is ModelSheetEntry.Header -> ModelProviderLabel(entry.name)
                    is ModelSheetEntry.Option -> ModelPickerOptionRow(
                        title = entry.model.displayName,
                        subtitle = entry.model.modelId.takeIf {
                            !it.equals(entry.model.displayName, ignoreCase = true)
                        },
                        modelId = entry.model.modelId,
                        sourceType = entry.model.providerSourceType,
                        selected = entry.model.id == effectiveSelectedId,
                        onClick = { select(entry.model.id) },
                    )
                }
            }
        }
    }
}

private class PendingModelSelection(val modelId: String?)

/**
 * 点选后先把对勾移到新模型上，停留片刻再收起弹层，让人看清选中了谁。
 * 弹层收起会让作用域随组合一起离开，未完成的确认随之取消，不会回写已关闭的界面。
 */
private class ConfirmedSelection(
    private val onConfirm: (String?) -> Unit,
    private val launch: (suspend () -> Unit) -> Unit,
) {
    var pending by mutableStateOf<PendingModelSelection?>(null)
        private set

    operator fun invoke(modelId: String?) {
        if (pending != null) return
        pending = PendingModelSelection(modelId)
        launch {
            try {
                delay(SelectionConfirmMs)
                onConfirm(modelId)
                // 等待关闭动画完成后再清状态，避免淡出期间对勾回跳，也防止未销毁宿主再次打开时锁定点击。
                delay(400L)
            } finally {
                pending = null
            }
        }
    }
}

@Composable
private fun rememberConfirmedSelection(onConfirm: (String?) -> Unit): ConfirmedSelection {
    val scope = rememberCoroutineScope()
    val currentOnConfirm by rememberUpdatedState(onConfirm)
    return remember { ConfirmedSelection({ currentOnConfirm(it) }) { block -> scope.launch { block() } } }
}

/**
 * 分组标题：左对齐 label（横 padding 20 与行内容对齐、上 4 下 8、
 * 0x8A 黑/白），弹窗与 BottomSheet 两分支一致。
 */
@Composable
private fun ModelProviderLabel(name: String, horizontalPadding: Dp = 20.dp) {
    val menuStyle = CouiMenuDefaults.style(dark = EtaTheme.isDark)
    EtaText(
        text = name,
        style = menuStyle.headerTextStyle,
        color = Color(if (EtaTheme.isDark) 0x8AFFFFFF else 0x8A000000),
        textAlign = TextAlign.Start,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalPadding)
            .padding(top = 4.dp, bottom = 8.dp),
    )
}

@Composable
private fun ModelPickerOptionRow(
    title: String,
    subtitle: String?,
    modelId: String?,
    sourceType: String?,
    selected: Boolean,
    onClick: () -> Unit,
    horizontalPadding: Dp = 8.dp,
) {
    val isDark = EtaTheme.isDark
    val interactionSource = remember { MutableInteractionSource() }
    // 与弹窗一致的勾选选中模式：无底色、无变色，仅行尾对勾。
    val contentColor = EtaTheme.colors.onSurface
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = ModelPopupItemMinHeight)
            .padding(horizontal = horizontalPadding, vertical = 1.5.dp)
            .clip(CouiMenuDefaults.itemShape)
            .couiButtonFeedback(
                dark = isDark,
                interactionSource = interactionSource,
                enabled = true,
                list = true,
            )
            .semantics(mergeDescendants = true) {}
            .selectable(
                selected = selected,
                interactionSource = interactionSource,
                indication = null,
                role = Role.RadioButton,
                onClick = onClick,
            )
            .padding(horizontal = 12.dp, vertical = 6.5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ModelBrandMark(
            modelId = modelId,
            displayName = title,
            sourceType = sourceType,
            size = 20.dp,
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            EtaText(
                text = title,
                style = EtaTheme.textStyles.body1,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(1.dp))
                EtaText(
                    text = subtitle,
                    style = EtaTheme.textStyles.footnote2,
                    color = EtaTheme.colors.onSurfaceVariantSummary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(modifier = Modifier.width(8.dp))
        // 对勾常驻占位（24dp）：未选中时保留空槽，选中切换不引起文字宽度跳变。
        Box(
            modifier = Modifier.size(24.dp),
            contentAlignment = Alignment.Center,
        ) {
            if (selected) {
                EtaIcon(
                    imageVector = EtaIcons.Ok,
                    contentDescription = stringResource(R.string.ui_current_model_a0af8f),
                    modifier = Modifier.size(24.dp),
                    tint = contentColor,
                )
            }
        }
    }
}

@Composable
internal fun ModelBrandMark(
    modelId: String?,
    sourceType: String?,
    size: Dp,
    displayName: String? = null,
) {
    val logo = modelOrProviderBrandLogoRes(modelId, sourceType, displayName)
    if (logo != null) {
        Image(
            painter = painterResource(logo),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .size(size)
                .clip(CircleShape),
        )
    } else {
        Box(
            modifier = Modifier
                .size(size)
                .background(EtaTheme.colors.secondaryContainer, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            EtaIcon(
                imageVector = EtaIcons.Router,
                contentDescription = null,
                modifier = Modifier.size(size * 0.56f),
                tint = EtaTheme.colors.onSurfaceVariantSummary,
            )
        }
    }
}

/**
 * Grouped model list shared by the model picker transform popups.
 *
 * Wrapped in a single scrollable [Column] so the popup measures the whole list as one
 * direct child instead of probing each item, and so provider headers + up to
 * [ModelPopupLimit] models never clip when they exceed [ModelPopupMaxHeight]. Every provider
 * group gets a visible title, including when only one provider is configured.
 */
@Composable
private fun ModelPickerPopupContent(
    state: AgentModelPickerUiState,
    selectedId: String?,
    menuStyle: CouiMenuStyle,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            // 裁剪在滚动之外：回弹时列表内容不穿透到上方思考强度区。
            .clipToBounds()
            .couiVerticalScroll(rememberScrollState()),
    ) {
        state.providerGroups.forEachIndexed { groupIndex, group ->
            if (groupIndex > 0) {
                ModelMenuDivider(menuStyle)
            }
            ModelProviderLabel(
                name = group.providerName,
                horizontalPadding = 20.dp,
            )
            group.models.forEach { model ->
                ModelPopupItem(
                    model = model,
                    summary = null,
                    selected = model.id == selectedId,
                    menuStyle = menuStyle,
                    onClick = { onSelect(model.id) },
                )
            }
        }
    }
}

/**
 * 思考强度滑块映射：options 按 `availableReasoningEfforts` 原始顺序排列，滑块值采用索引区间
 * `0f..(size - 1)`，与 `EtaSlider(steps = size - 2, showTickMarks = true)` 的档位一一对应。
 */
internal fun reasoningEffortSliderSteps(optionCount: Int): Int = (optionCount - 2).coerceAtLeast(0)

internal fun reasoningEffortSliderRange(optionCount: Int): ClosedFloatingPointRange<Float> =
    if (optionCount > 1) 0f..(optionCount - 1).toFloat() else 0f..1f

/** 当前档位在可选项中的索引；档位暂时不在可选项内时按强度最接近的档位定位。 */
internal fun reasoningEffortSliderIndex(
    options: List<ReasoningEffort>,
    effort: ReasoningEffort,
): Int {
    if (options.isEmpty()) return 0
    val exact = options.indexOf(effort)
    if (exact >= 0) return exact
    return options.indices.minByOrNull { index -> abs(options[index].rank - effort.rank) } ?: 0
}

/** 把滑块回调的浮点值落到最近档位索引，非有限值回落到首档，越界值夹到两端。 */
internal fun reasoningEffortIndexAtSliderValue(value: Float, optionCount: Int): Int {
    if (optionCount <= 1) return 0
    if (!value.isFinite()) return 0
    return value.roundToInt().coerceIn(0, optionCount - 1)
}

/** 滑块位置 -> 实际档位；空列表返回 null。 */
internal fun reasoningEffortAtSliderValue(
    options: List<ReasoningEffort>,
    value: Float,
): ReasoningEffort? {
    if (options.isEmpty()) return null
    return options[reasoningEffortIndexAtSliderValue(value, options.size)]
}

@Composable
private fun reasoningEffortOptionLabel(effort: ReasoningEffort): String = when (effort) {
    ReasoningEffort.OFF -> stringResource(R.string.reasoning_chip_off)
    ReasoningEffort.DEFAULT -> stringResource(R.string.reasoning_chip_default)
    else -> effort.displayName
}

/**
 * 模型弹层内的思考强度滑动选择条：标签 + 当前档位 + COUI 滑块。
 * 外部档位/可选项变化时同步；拖动时按最近档位回调，档位不变不重复派发。
 */
@Composable
private fun ReasoningEffortSliderSection(
    effort: ReasoningEffort,
    availableEfforts: List<ReasoningEffort>,
    onEffortChange: (ReasoningEffort) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val options = remember(availableEfforts) { availableEfforts.distinct() }
    if (options.isEmpty()) return
    val selectedIndex = reasoningEffortSliderIndex(options, effort)
    var dragIndex by remember { mutableIntStateOf(-1) }
    LaunchedEffect(options, effort) {
        // 打开期间外部状态变化（切换模型后的档位归一化等）时丢弃旧拖动位置，跟随最新档位。
        dragIndex = -1
    }
    val displayedIndex = if (dragIndex in options.indices) dragIndex else selectedIndex
    val interactive = enabled && options.size > 1
    val currentLabel = reasoningEffortOptionLabel(options[displayedIndex])
    val sliderDescription = stringResource(
        R.string.chat_reasoning_effort,
        reasoningEffortOptionLabel(effort),
    )
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            EtaText(
                text = stringResource(R.string.conversation_title_settings_reasoning_effort),
                style = EtaTheme.textStyles.footnote1,
                color = EtaTheme.colors.onSurfaceVariantSummary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Spacer(modifier = Modifier.width(8.dp))
            EtaText(
                text = currentLabel,
                style = EtaTheme.textStyles.footnote1,
                fontWeight = FontWeight.Medium,
                color = if (interactive) EtaTheme.colors.primary else EtaTheme.colors.onSurfaceVariantSummary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        EtaSlider(
            value = displayedIndex.toFloat(),
            onValueChange = { raw ->
                if (interactive) {
                    val nextIndex = reasoningEffortIndexAtSliderValue(raw, options.size)
                    val nextEffort = options[nextIndex]
                    val indexChanged = nextIndex != dragIndex
                    dragIndex = nextIndex
                    if (indexChanged && nextEffort != effort) onEffortChange(nextEffort)
                }
            },
            modifier = Modifier.fillMaxWidth(),
            enabled = interactive,
            valueRange = reasoningEffortSliderRange(options.size),
            steps = reasoningEffortSliderSteps(options.size),
            showTickMarks = options.size > 1,
            contentDescription = sliderDescription,
            onValueChangeFinished = { dragIndex = -1 },
        )
    }
}

private val ModelPopupMaxHeight = 420.dp
/** COUI Menu 行高（双行摘要时增高）。 */
private val ModelPopupItemMinHeight = 40.dp
private val ModelPopupItemHorizontalInset = 8.dp
private val ModelPopupItemPaddingHorizontal = 12.dp
/** 内容纵 padding 8 扣除状态层内缩 1.5。 */
private val ModelPopupItemPaddingVertical = 6.5.dp
private val ModelPopupItemIconGap = 8.dp

/** 不超过这个数量时弹窗一眼就能看完，不需要搜索。 */
private const val ModelPopupLimit = 8

private const val SelectionConfirmMs = 140L
