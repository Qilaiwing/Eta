package io.github.qilaiwing.eta.ui.components.chat

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.onConsumedWindowInsetsChanged
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.OutputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.itos.coui.backdrop.CouiBackdrop
import com.itos.coui.backdrop.couiBackdrop
import com.itos.coui.backdrop.rememberCouiBackdrop
import com.itos.coui.icon.Icon
import com.itos.coui.messageinput.CouiMessageInputAction
import com.itos.coui.messageinput.CouiMessageInputBarColors
import com.itos.coui.messageinput.CouiMessageInputBarDefaults
import io.github.qilaiwing.eta.ui.coui.EtaTheme
import io.github.qilaiwing.eta.ui.coui.etaInputGlassPanelSurface
import io.github.qilaiwing.eta.ui.coui.rememberEtaInputGlassFallbackColor
import io.github.qilaiwing.eta.ui.coui.rememberEtaSafeBackdrop

/**
 * 输入焦点/几何追踪：由聊天脚手架持有、输入栏回写（焦点与甲板窗口边界），
 * 供脚手架做 COUI demo 同款宿主交互——点输入区外清焦点收键盘、编辑时列表保底。
 * 只承载状态快照，不参与组合观察之外的逻辑。
 */
internal class ChatInputFocusTracker {
    var focused by mutableStateOf(false)
    var boundsInWindow by mutableStateOf(Rect.Zero)
}

/** COUI demo 空闲判定：无文字、未聚焦、键盘不可见三者同时成立才算空闲。 */
internal fun chatInputIsIdle(hasText: Boolean, focused: Boolean, imeVisible: Boolean): Boolean =
    !hasText && !focused && !imeVisible

/**
 * COUI demo 键盘收起清焦点：键盘由可见变不可见、草稿为空、输入仍聚焦且窗口有焦点时清焦点，
 * 避免空草稿收键盘后光标/编辑态占位符残留；窗口失焦（切后台/弹窗）不误清。
 */
internal fun shouldClearChatInputFocusOnImeHidden(
    wasImeVisible: Boolean,
    imeVisible: Boolean,
    hasText: Boolean,
    focused: Boolean,
    windowFocused: Boolean,
): Boolean = wasImeVisible && !imeVisible && !hasText && focused && windowFocused

/**
 * COUI demo 点外清焦点判定：输入聚焦中、且 DOWN 落在输入甲板窗口边界之外才清焦点收键盘；
 * 边界未测得（Rect.Zero）时不清，避免首帧误判。事件本身不消费，继续传给页面控件。
 */
internal fun shouldDismissChatInputOnOutsideDown(
    focused: Boolean,
    downInWindow: Offset,
    inputBoundsInWindow: Rect,
): Boolean = focused && inputBoundsInWindow != Rect.Zero &&
    !inputBoundsInWindow.contains(downInWindow)

/**
 * 输入栏全宽渐变遮罩停色：终点一律由当前画布色（Eta `surface`）带 alpha 派生，
 * 不写死 COUI 原生深色终点 `#19191A`——该色比经典深色画布 `#141414` 更亮、
 * 在纯黑画布上更是一层灰色围裙（胶囊下方泛白灰的来源）。画布色派生后
 * 经典深色 / 纯黑 / 浅色下遮罩底缘都与画布同色融合，只负责把
 * 滚到胶囊下方的消息淡出：
 * - 玻璃路径深色：透明 → 画布 80%（0xCC，与 COUI 原生 alpha 一致），防消息栏顶硬切；
 * - 玻璃路径浅色：画布透明 → 画布不透明（对齐 COUI blur 浅色不透明终点）；
 * - 无 backdrop 降级深色：纯画布色（与旧 fallback 一致）；
 * - 无 backdrop 降级浅色：画布透明 → 画布 80%（旧 `#CCF0F1F2` 的画布派生版）。
 * 单独抽出纯函数便于单测覆盖四种组合。
 */
internal fun etaChatInputSurfaceColors(dark: Boolean, glass: Boolean, canvas: Color): List<Color> = when {
    glass && dark -> listOf(Color.Transparent, canvas.copy(alpha = 0.8f))
    glass -> listOf(canvas.copy(alpha = 0f), canvas)
    dark -> listOf(canvas, canvas)
    else -> listOf(canvas.copy(alpha = 0f), canvas.copy(alpha = 0.8f))
}

// —— COUI 17.0.2 MessageInputBar 共享几何与动效常量 ——
// 公开默认值直接取自 CouiMessageInputBarDefaults；其 internal 操作位尺寸/留白按 17.0.2 源码常量对齐，
// 供胶囊、上方胶囊条、fallback 布局与 overlay 统一引用，避免会话区再次散落 14dp/28dp 旧值。
internal val ChatInputCapsuleHorizontalMargin: Dp =
    CouiMessageInputBarDefaults.surfacePadding.calculateStartPadding(LayoutDirection.Ltr)
internal val ChatInputSurfaceTopInset: Dp = CouiMessageInputBarDefaults.surfacePadding.calculateTopPadding()
internal val ChatInputSurfaceBottomInset: Dp = CouiMessageInputBarDefaults.surfacePadding.calculateBottomPadding()
internal val ChatInputCapsuleMinHeight: Dp = CouiMessageInputBarDefaults.minHeight
internal val ChatInputCapsuleCornerRadius: Dp = CouiMessageInputBarDefaults.cornerRadius
internal val ChatCapsuleActionSize: Dp = 48.dp
internal val ChatInputLeadingActionSize: Dp = 40.dp
internal val ChatInputLeadingActionStart: Dp = 6.dp
internal val ChatInputLeadingActionBottom: Dp = 5.dp
internal val ChatInputActionsEnd: Dp = 2.dp
internal val ChatInputActionsBottom: Dp = 1.dp
internal val ChatInputActionSpacing: Dp = (-10).dp
internal val ChatInputTextStartBase: Dp = 16.dp
internal val ChatInputTextStartWithLeading: Dp = 46.dp
internal val ChatInputTextEndBase: Dp = 16.dp
internal val ChatInputTextActionSpacing: Dp = 8.dp
internal const val ChatInputActionAnimationMillis: Int = 280
internal const val ChatInputHiddenActionScale: Float = 0.8f
internal val ChatInputActionEasing: Easing = FastOutSlowInEasing

// —— 输入栏操作图标统一设计规格（与 COUI MessageInputBar iconSize=24dp 对齐；ChatInputActionIconSize=24dp 见 AgentChatFileAttachments.kt） ——
/** 上下文用量圆环 20dp：细线环与 24dp 线性图标视觉重量一致，居中于 48dp 槽位。 */
internal val ChatInputContextRingSize: Dp = 20.dp
/** 按压背景圆直径上限：留在 48dp（前置 40dp）槽内，不改变布局也不触碰相邻槽。 */
internal val ChatInputActionPressFeedbackSize: Dp = 40.dp
/** 普通按压轻微缩放（0.92–0.96 区间）；长按/激活态不再叠加放大。 */
internal const val ChatInputActionPressScale: Float = 0.94f
/** 按压背景反馈不透明度（中性 content 色）。 */
internal const val ChatInputActionPressFeedbackAlpha: Float = 0.08f
/** 禁用态沿用 COUI fallback 的 38% 不透明度。 */
internal const val ChatInputDisabledAlpha: Float = 0.38f
/** 按下收拢 90ms，松手回弹由 [ChatInputActionReleaseSpring] 驱动。 */
internal const val ChatInputActionPressDownMillis: Int = 90
internal val ChatInputActionReleaseSpring: SpringSpec<Float> = spring(dampingRatio = 0.68f, stiffness = 520f)

/** 普通按压缩放：pressAmount 0→1 对应 1→0.94，绝不放大。 */
internal fun chatInputPressedScale(pressAmount: Float): Float =
    1f - (1f - ChatInputActionPressScale) * pressAmount.coerceIn(0f, 1f)

/** 按压背景圆直径（dp）：从 92% 展开到 40dp 上限，始终小于槽位。 */
internal fun chatInputPressFeedbackDiameterDp(pressAmount: Float): Float {
    val amount = pressAmount.coerceIn(0f, 1f)
    return ChatInputActionPressFeedbackSize.value * (0.92f + 0.08f * amount)
}

/** 禁用态图标/文字色调：保持色相并按 COUI 38% 不透明度变淡。 */
internal fun chatInputDisabledTint(base: Color): Color =
    base.copy(alpha = base.alpha * ChatInputDisabledAlpha)

/** 输入框上方胶囊/提示条统一水平边距：与 COUI 胶囊外缘（16dp）对齐。 */
internal val ChatInputAboveCapsuleHorizontalPadding: Dp = ChatInputCapsuleHorizontalMargin

/** 上方元素之间以及最末项与胶囊顶边之间的紧凑统一间距。 */
internal val ChatInputAboveCapsuleGap: Dp = 8.dp

/** 操作位 presence 对应的图标缩放：与 COUI 一致 0.8f → 1f。 */
internal fun chatInputActionIconScale(presence: Float): Float =
    ChatInputHiddenActionScale +
        (1f - ChatInputHiddenActionScale) * presence.coerceIn(0f, 1f)

/** 前置操作位出现时文本起点 16dp → 46dp 的连续让位（对应 COUI textStart）。 */
internal fun chatInputTextStart(leadingPresence: Float): Dp =
    ChatInputTextStartBase +
        (ChatInputTextStartWithLeading - ChatInputTextStartBase) * leadingPresence.coerceIn(0f, 1f)

/** 尾部/主操作位数量对应的文本终点（对应 COUI textEnd 公式：16dp / 58dp / 96dp）。 */
internal fun chatInputTextEnd(hasTrailingAction: Boolean, hasPrimaryAction: Boolean): Dp {
    val count = (if (hasTrailingAction) 1 else 0) + (if (hasPrimaryAction) 1 else 0)
    return if (count == 0) {
        ChatInputTextEndBase
    } else {
        ChatInputActionsEnd + ChatCapsuleActionSize * count +
            ChatInputActionSpacing * (count - 1) + ChatInputTextActionSpacing
    }
}

/** 主操作位出现时尾部操作位向左让位的偏移（COUI：-(48dp + -10dp) * primaryPresence）。 */
internal fun chatInputTrailingActionOffsetX(primaryPresence: Float): Dp =
    -(ChatCapsuleActionSize + ChatInputActionSpacing) * primaryPresence.coerceIn(0f, 1f)

/**
 * 操作位图标/圆环状态切换：与 COUI MessageInputBar action presence 同规格——
 * 槽位尺寸恒定（48dp/40dp，不做 SizeTransform 尺寸动画），只做 280ms
 * FastOutSlowInEasing 淡入淡出 + 0.8↔1 缩放，按钮不闪现、不挤压界面；
 * 退出内容不保留点击或语义节点。
 */
internal fun chatInputSlotTransitionSpec(): ContentTransform =
    ContentTransform(
        targetContentEnter = fadeIn(tween(ChatInputActionAnimationMillis, easing = ChatInputActionEasing)) +
            scaleIn(
                animationSpec = tween(ChatInputActionAnimationMillis, easing = ChatInputActionEasing),
                initialScale = ChatInputHiddenActionScale,
            ),
        initialContentExit = fadeOut(tween(ChatInputActionAnimationMillis, easing = ChatInputActionEasing)) +
            scaleOut(
                animationSpec = tween(ChatInputActionAnimationMillis, easing = ChatInputActionEasing),
                targetScale = ChatInputHiddenActionScale,
            ),
        sizeTransform = null,
    )

/**
 * 计算 COUI MessageInputBar 主操作按钮在输入栏容器内的命中区域（像素）。
 * 几何与 COUI 默认值保持一致：胶囊底边扣除剩余导航栏、16dp 底部留白与 1dp 操作底距，主操作固定在最右侧 48dp。
 */
internal fun computeChatInputPrimaryActionBounds(
    barWidthPx: Float,
    barHeightPx: Float,
    remainingNavBottomPx: Float,
    density: Float,
): Rect {
    if (barWidthPx <= 0f || barHeightPx <= 0f || density <= 0f) return Rect.Zero
    val right = barWidthPx - (ChatInputCapsuleHorizontalMargin + ChatInputActionsEnd).value * density
    val bottom = barHeightPx - remainingNavBottomPx -
        (ChatInputSurfaceBottomInset + ChatInputActionsBottom).value * density
    val size = ChatCapsuleActionSize.value * density
    return Rect(right - size, bottom - size, right, bottom)
}

/**
 * 计算 COUI MessageInputBar trailing 操作位在输入栏容器内的命中区域（像素）。
 * 胶囊内 trailing 操作底 1dp，叠加 surfacePadding（右 16dp、底 16dp）后底缘距底部（扣除导航栏后）17dp；
 * 有主操作时随 primaryPresence 向左让位 38dp，默认满让位时右缘距输入栏右侧 56dp。
 */
internal fun computeChatInputTrailingActionBounds(
    barWidthPx: Float,
    barHeightPx: Float,
    remainingNavBottomPx: Float,
    density: Float,
    primaryPresence: Float = 1f,
): Rect {
    if (barWidthPx <= 0f || barHeightPx <= 0f || density <= 0f) return Rect.Zero
    val right = barWidthPx - (ChatInputCapsuleHorizontalMargin + ChatInputActionsEnd).value * density +
        chatInputTrailingActionOffsetX(primaryPresence).value * density
    val bottom = barHeightPx - remainingNavBottomPx -
        (ChatInputSurfaceBottomInset + ChatInputActionsBottom).value * density
    val size = ChatCapsuleActionSize.value * density
    return Rect(right - size, bottom - size, right, bottom)
}

/**
 * 计算 COUI MessageInputBar 前置（附件）操作位在输入栏容器内的命中区域（像素）。
 * 胶囊内前置操作距左 6dp、底 5dp、尺寸 40dp，叠加 surfacePadding（左 16dp、底 16dp）。
 */
internal fun computeChatInputLeadingActionBounds(
    barWidthPx: Float,
    barHeightPx: Float,
    remainingNavBottomPx: Float,
    density: Float,
): Rect {
    if (barWidthPx <= 0f || barHeightPx <= 0f || density <= 0f) return Rect.Zero
    val left = (ChatInputCapsuleHorizontalMargin + ChatInputLeadingActionStart).value * density
    val bottom = barHeightPx - remainingNavBottomPx -
        (ChatInputSurfaceBottomInset + ChatInputLeadingActionBottom).value * density
    val size = ChatInputLeadingActionSize.value * density
    return Rect(left, bottom - size, left + size, bottom)
}

/**
 * 会话底部输入甲板：让输入栏上方元素（浏览器 Header 槽、候选表单/任务 Overlay 槽以及队列/附件/编辑提示/听写反馈/流式提示）
 * 与 COUI 胶囊共享同一坐标系。输入栏自带 28dp 顶部渐变留白，本布局把上方内容叠放到该留白之上
 * （绘制顺序在输入栏之后，不遮挡点击），使最末项与胶囊保持统一的 [ChatInputAboveCapsuleGap] 间距；
 * 输入栏的渐变背景、导航栏消费、IME 行为保持原样。
 *
 * 自下而上的槽位顺序为：inputBar → internalAbove → overlay（候选表单/任务）→ header（浏览器舞台/微缩胶囊）。
 * 顶部安全区 [topSafeInsetPx] 通过限制甲板最大高度生效；当高度不足时依次收紧 internalAbove 与 overlay 的测量上限，
 * 让表单内部滚动而不是把 header 顶到顶栏安全区上方。
 */
@Composable
internal fun EtaChatInputDeck(
    inputBar: @Composable () -> Unit,
    internalAbove: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    header: @Composable () -> Unit = {},
    overlay: @Composable () -> Unit = {},
    topSafeInsetPx: Int = 0,
) {
    Layout(
        modifier = modifier,
        content = {
            Box(Modifier.fillMaxWidth()) { inputBar() }
            Box(Modifier.fillMaxWidth()) { internalAbove() }
            Box(Modifier.fillMaxWidth()) { overlay() }
            Box(Modifier.fillMaxWidth()) { header() }
        },
    ) { measurables, constraints ->
        val looseConstraints = constraints.copy(minHeight = 0)
        val inputPlaceable = measurables[0].measure(looseConstraints)
        val topInsetPx = ChatInputSurfaceTopInset.roundToPx()
        val safeTopPx = topSafeInsetPx.coerceAtLeast(0)
        // 甲板贴底：其最大高度需扣除顶部安全区，确保最上方 header 的屏幕 y 不会小于安全区。
        val safeMaxHeight = (constraints.maxHeight - safeTopPx).coerceIn(0, constraints.maxHeight)
        val maxDeckHeight = safeMaxHeight.coerceAtLeast(inputPlaceable.height)
            .coerceAtMost(constraints.maxHeight)
        val aboveBudget = (maxDeckHeight - inputPlaceable.height + topInsetPx).coerceAtLeast(0)

        // 先量 header（浏览器）与 internalAbove（队列等固定胶囊条），再把剩余高度留给可滚动的候选表单 overlay。
        val headerPlaceable = measurables[3].measure(
            looseConstraints.copy(maxHeight = aboveBudget.coerceAtMost(constraints.maxHeight)),
        )
        val afterHeader = (aboveBudget - headerPlaceable.height).coerceAtLeast(0)
        val internalPlaceable = measurables[1].measure(
            looseConstraints.copy(maxHeight = afterHeader.coerceAtMost(constraints.maxHeight)),
        )
        val afterInternal = (afterHeader - internalPlaceable.height).coerceAtLeast(0)
        val overlayPlaceable = measurables[2].measure(
            looseConstraints.copy(maxHeight = afterInternal.coerceAtMost(constraints.maxHeight)),
        )

        val width = maxOf(
            inputPlaceable.width,
            internalPlaceable.width,
            overlayPlaceable.width,
            headerPlaceable.width,
        ).coerceIn(constraints.minWidth, constraints.maxWidth)
        val aboveHeight = internalPlaceable.height + overlayPlaceable.height + headerPlaceable.height
        val desiredHeight = maxOf(inputPlaceable.height, aboveHeight + inputPlaceable.height - topInsetPx)
        val minDeckHeight = constraints.minHeight.coerceAtMost(constraints.maxHeight)
        val height = desiredHeight.coerceIn(minDeckHeight, maxDeckHeight.coerceAtLeast(minDeckHeight))
        // 输入栏贴底；上方内容底边对齐胶囊顶边（inputTop + 28dp），各末项自带 8dp 底部间距。
        val inputTop = height - inputPlaceable.height
        val internalBottom = inputTop + topInsetPx
        val internalTop = internalBottom - internalPlaceable.height
        val overlayTop = internalTop - overlayPlaceable.height
        val headerTop = (overlayTop - headerPlaceable.height).coerceAtLeast(0)
        layout(width, height) {
            inputPlaceable.placeRelative((width - inputPlaceable.width) / 2, inputTop)
            internalPlaceable.placeRelative((width - internalPlaceable.width) / 2, internalTop)
            overlayPlaceable.placeRelative((width - overlayPlaceable.width) / 2, overlayTop)
            headerPlaceable.placeRelative((width - headerPlaceable.width) / 2, headerTop)
        }
    }
}

/**
 * Eta 会话输入胶囊统一入口：不再分支 COUI 原生 MessageInputBar——其内部写死
 * spot 大面积暗洗（elevation 24dp）、caustic 白光晕与全宽渐变遮罩带（深色终点
 * `#19191A`），Eta 侧无 shadow/遮罩色参数，深色下即胶囊周边两层投影 + 下方
 * 灰色围裙，且 `contourGlowEnabled = false` 只会换上 0.47 alpha 的巨型 spot。
 * 改走与上方胶囊同一 [etaInputGlassPanelSurface] 的玻璃胶囊（同材质/themeTint、
 * 无轮廓光、渲染器投影零高度、单层 Compose spot），几何/槽位/语义与原生一致；
 * backdrop 不可用（Robolectric/API<34/渲染器失败）时同布局纯色降级。
 */
@Composable
internal fun EtaChatMessageInputBar(
    state: TextFieldState,
    onSubmit: () -> Unit,
    enabled: Boolean,
    dark: Boolean,
    backdrop: CouiBackdrop?,
    colors: CouiMessageInputBarColors,
    placeholder: String,
    textStyle: TextStyle,
    placeholderStyle: TextStyle,
    leadingAction: CouiMessageInputAction?,
    trailingAction: CouiMessageInputAction?,
    primaryAction: CouiMessageInputAction?,
    interactionSource: MutableInteractionSource,
    modifier: Modifier = Modifier,
    leadingPresence: Float = if (leadingAction != null) 1f else 0f,
    trailingPresence: Float = if (trailingAction != null) 1f else 0f,
    primaryPresence: Float = if (primaryAction != null) 1f else 0f,
    // 布局让位 presence：与图标淡入 presence 分离。调用方预留主槽位时恒为 1，
    // 尾部槽位位置不随发送按钮出现而横移（demo 靠 presence 连续让位，
    // Eta 再预留宽度，界面完全不动）。
    layoutPrimaryPresence: Float = primaryPresence,
    textStart: Dp = chatInputTextStart(leadingPresence),
    textEnd: Dp = chatInputTextEnd(trailingAction != null, primaryAction != null),
    inputTransformation: InputTransformation? = null,
    outputTransformation: OutputTransformation? = null,
) {
    EtaChatGlassMessageInputBar(
        modifier = modifier,
        state = state,
        onSubmit = onSubmit,
        enabled = enabled,
        dark = dark,
        backdrop = backdrop,
        colors = colors,
        placeholder = placeholder,
        textStyle = textStyle,
        placeholderStyle = placeholderStyle,
        leadingAction = leadingAction,
        trailingAction = trailingAction,
        primaryAction = primaryAction,
        interactionSource = interactionSource,
        leadingPresence = leadingPresence,
        trailingPresence = trailingPresence,
        primaryPresence = primaryPresence,
        layoutPrimaryPresence = layoutPrimaryPresence,
        textStart = textStart,
        textEnd = textEnd,
        inputTransformation = inputTransformation,
        outputTransformation = outputTransformation,
    )
}

/**
 * 输入胶囊实现（原纯色 fallback 升格）：布局/几何/语义与 COUI MessageInputBar 对齐——
 * 遮罩渐变、导航栏占位消费、胶囊圆角与留白、三个操作位（前置/尾部/主操作）的显隐、
 * 让位曲线（textStart/textEnd 由上层 280ms 动画驱动、尾部随主操作位左移）、禁用语义、
 * 占位文字与输入法“发送”提交；胶囊表面换上方胶囊同款玻璃材质，backdrop 不可用时
 * 纯色降级（不创建任何 RuntimeShader）。IME 窗口配置由脚手架 rememberCouiImeInsets
 * 统一提供（其内部同样调用 ConfigureCouiImeWindow），不依赖原生输入栏。
 */
@Composable
private fun EtaChatGlassMessageInputBar(
    state: TextFieldState,
    onSubmit: () -> Unit,
    enabled: Boolean,
    dark: Boolean,
    backdrop: CouiBackdrop?,
    colors: CouiMessageInputBarColors,
    placeholder: String,
    textStyle: TextStyle,
    placeholderStyle: TextStyle,
    leadingAction: CouiMessageInputAction?,
    trailingAction: CouiMessageInputAction?,
    primaryAction: CouiMessageInputAction?,
    interactionSource: MutableInteractionSource,
    leadingPresence: Float,
    trailingPresence: Float,
    primaryPresence: Float,
    layoutPrimaryPresence: Float,
    textStart: Dp,
    textEnd: Dp,
    modifier: Modifier = Modifier,
    inputTransformation: InputTransformation? = null,
    outputTransformation: OutputTransformation? = null,
) {
    val density = LocalDensity.current
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val navigation = WindowInsets.navigationBars.only(WindowInsetsSides.Bottom)
    var consumedInsets by remember { mutableStateOf(WindowInsets(0, 0, 0, 0)) }
    val remainingNavBottomPx = navigation.exclude(consumedInsets).getBottom(density)
    val shape = CouiMessageInputBarDefaults.shape
    // 与 etaGlassPanelSurface 内部同一安全判定：玻璃可用才用淡出渐变，
    // 否则纯画布/浅色半透降级；遮罩终点取当前画布色派生（见 etaChatInputSurfaceColors）。
    val safeBackdrop = rememberEtaSafeBackdrop(backdrop)
    // 与 COUI 原生 MessageInputBarSurface 同装配：渐变遮罩单独录制为子 backdrop
    // 并叠加正文源，供胶囊采样。上一批遮罩只画在胶囊视觉背后、未进采样源，
    // 胶囊采样的是未淡出的正文（文字行透过 blur 25 形成条纹），与周边已淡出
    // 区域不一致；录入采样后胶囊内外同为淡出后的画面。无安全源时子源不传给
    // 表面（保持纯色降级），仅录制遮罩本身无副作用。
    val surfaceBackdrop = rememberCouiBackdrop(parent = safeBackdrop)
    val canvas = EtaTheme.colors.surface
    val surfaceColors = remember(dark, safeBackdrop != null, canvas) {
        etaChatInputSurfaceColors(dark = dark, glass = safeBackdrop != null, canvas = canvas)
    }
    // 降级底色与上方胶囊共用同一函数（#FAFAFAFA/#FA1E1E1E）。
    val capsuleColor = rememberEtaInputGlassFallbackColor(dark)
    val contentColor = if (enabled) colors.content else colors.content.copy(alpha = colors.content.alpha * 0.38f)
    val resolvedTextStyle = CouiMessageInputBarDefaults.textStyle().merge(textStyle).copy(color = contentColor)
    val resolvedPlaceholderStyle = CouiMessageInputBarDefaults.placeholderStyle()
        .merge(placeholderStyle)
        .copy(color = colors.hint)
    var ownsFocus by remember { mutableStateOf(false) }
    LaunchedEffect(enabled) {
        if (!enabled && ownsFocus) {
            keyboard?.hide()
            focusManager.clearFocus()
        }
    }
    val minHeight = CouiMessageInputBarDefaults.minHeight
    val surfacePadding = CouiMessageInputBarDefaults.surfacePadding
    // 与 COUI 原生一致的大字体文本留白：fontScale>1 时单行不加 14dp、多行按比例放大，
    // 避免升格后大字体下胶囊高度与原生不一致。
    val fontScale = LocalConfiguration.current.fontScale
    var multiline by remember(state) { mutableStateOf(false) }
    val textPadding = with(density) {
        val base = 14.dp.roundToPx()
        when {
            fontScale <= 1f -> base
            multiline -> (base * fontScale).toInt()
            else -> 0
        }.toDp()
    }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .onConsumedWindowInsetsChanged { consumedInsets = it },
    ) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .couiBackdrop(surfaceBackdrop)
                .drawBehind {
                    val gap = remainingNavBottomPx.toFloat().coerceAtMost(size.height)
                    val bottom = size.height - gap
                    val top = 6.dp.toPx().coerceAtMost(bottom)
                    // 渐变只在胶囊上方留白带内淡出（6dp→28dp 表面上内边距），
                    // 胶囊高度范围内遮罩为均匀终点色。原全高浅渐变在深色下
                    // alpha 每步约 1/255、横贯整个胶囊高度，8bit 量化即水平
                    // 色带条纹；收尾到胶囊顶部后胶囊背后与两侧/下方同色均匀。
                    val fadeBottom = (top + 22.dp.toPx()).coerceAtMost(bottom)
                    if (fadeBottom > top) {
                        drawRect(
                            brush = Brush.verticalGradient(surfaceColors, startY = top, endY = fadeBottom),
                            topLeft = Offset(0f, top),
                            size = Size(size.width, fadeBottom - top),
                        )
                    }
                    if (size.height > fadeBottom) {
                        drawRect(
                            color = surfaceColors.last(),
                            topLeft = Offset(0f, fadeBottom),
                            size = Size(size.width, size.height - fadeBottom),
                        )
                    }
                },
        )
        Box(Modifier.windowInsetsPadding(navigation)) {
            Box(
                modifier = Modifier
                    .padding(surfacePadding)
                    .fillMaxWidth()
                    .heightIn(min = minHeight)
                    // 与上方胶囊同一 modifier：同材质/themeTint、无轮廓光、单层 spot；
                    // borderWidth=0 与原生胶囊一致（降级也不描边），外层不裁剪以免裁投影。
                    .etaInputGlassPanelSurface(
                        backdrop = if (safeBackdrop != null) surfaceBackdrop else null,
                        shape = shape,
                        fallbackColor = capsuleColor,
                        dark = dark,
                        borderWidth = 0.dp,
                    ),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = textStart, end = textEnd)
                        .heightIn(min = minHeight),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    BasicTextField(
                        state = state,
                        modifier = Modifier
                            .fillMaxWidth()
                            .onFocusChanged { ownsFocus = it.hasFocus },
                        enabled = enabled,
                        textStyle = resolvedTextStyle,
                        interactionSource = interactionSource,
                        cursorBrush = SolidColor(colors.cursor),
                        inputTransformation = inputTransformation,
                        outputTransformation = outputTransformation,
                        onTextLayout = { result -> multiline = (result()?.lineCount ?: 1) > 1 },
                        lineLimits = TextFieldLineLimits.MultiLine(minHeightInLines = 1, maxHeightInLines = 6),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        onKeyboardAction = { if (enabled) onSubmit() },
                        decorator = { field ->
                            Box(
                                modifier = Modifier.heightIn(min = minHeight),
                                contentAlignment = Alignment.CenterStart,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = textPadding),
                                ) {
                                    field()
                                }
                                if (state.text.isEmpty() && placeholder.isNotEmpty()) {
                                    // 占位符双态（空闲/编辑）与运行/听写文案切换走同槽位规格的
                                    // 280ms FastOutSlowIn 交叉淡化，比 demo 直接换字更柔和；
                                    // 退场文字不挂语义/点击，仅视觉淡出。
                                    AnimatedContent(
                                        targetState = placeholder,
                                        transitionSpec = {
                                            (fadeIn(
                                                tween(
                                                    ChatInputActionAnimationMillis,
                                                    easing = ChatInputActionEasing,
                                                ),
                                            ) togetherWith fadeOut(
                                                tween(
                                                    ChatInputActionAnimationMillis,
                                                    easing = ChatInputActionEasing,
                                                ),
                                            )).using(SizeTransform(clip = false))
                                        },
                                        contentAlignment = Alignment.CenterStart,
                                        // 宽度恒为文本区宽：交叉淡化期间不因文案长短收拢/换行。
                                        modifier = Modifier.fillMaxWidth().graphicsLayer {
                                            translationY = (-0.5).dp.toPx()
                                        },
                                        label = "chat_input_placeholder",
                                    ) { text ->
                                        BasicText(
                                            text = text,
                                            style = resolvedPlaceholderStyle,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        },
                    )
                }
                // 与 COUI MessageInputBar 相同的裁剪边界：前缀区宽度随 textStart 动画展开。
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .width(textStart)
                        .height(minHeight)
                        .clipToBounds(),
                ) {
                    if (leadingAction != null) {
                        FallbackMessageAction(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .wrapContentSize(Alignment.BottomStart, unbounded = true)
                                .padding(
                                    start = ChatInputLeadingActionStart,
                                    bottom = ChatInputLeadingActionBottom,
                                )
                                .size(ChatInputLeadingActionSize),
                            action = leadingAction,
                            color = colors.content,
                            enabled = enabled,
                            pressedColor = colors.content,
                            presence = leadingPresence,
                        )
                    }
                }
                // 尾部与主操作位共享 textEnd 裁剪区；尾部随主操作位 presence 向左让位，
                // 与 COUI 在画面收拢时同时裁剪图标和点击区的行为一致。
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .width(textEnd)
                        .height(minHeight)
                        .clipToBounds(),
                ) {
                    if (trailingAction != null) {
                        FallbackMessageAction(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .wrapContentSize(Alignment.BottomEnd, unbounded = true)
                                .padding(end = ChatInputActionsEnd, bottom = ChatInputActionsBottom)
                                .offset(x = chatInputTrailingActionOffsetX(layoutPrimaryPresence))
                                .size(ChatCapsuleActionSize),
                            action = trailingAction,
                            color = colors.content,
                            enabled = enabled,
                            pressedColor = colors.content,
                            presence = trailingPresence,
                        )
                    }
                    if (primaryAction != null) {
                        FallbackMessageAction(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .wrapContentSize(Alignment.BottomEnd, unbounded = true)
                                .padding(end = ChatInputActionsEnd, bottom = ChatInputActionsBottom)
                                .size(ChatCapsuleActionSize),
                            action = primaryAction,
                            color = colors.content,
                            enabled = enabled,
                            pressedColor = colors.pressedIcon,
                            presence = primaryPresence,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FallbackMessageAction(
    modifier: Modifier,
    action: CouiMessageInputAction,
    color: Color,
    enabled: Boolean,
    pressedColor: Color,
    presence: Float,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val actionEnabled = enabled && action.enabled
    val tint = when {
        !actionEnabled -> color.copy(alpha = color.alpha * 0.38f)
        pressed -> pressedColor
        else -> color
    }
    val clampedPresence = presence.coerceIn(0f, 1f)
    Box(
        modifier = modifier
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = actionEnabled,
                role = Role.Button,
                onClick = action.onClick,
            )
            .semantics { contentDescription = action.contentDescription },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            modifier = Modifier
                .size(24.dp)
                .graphicsLayer {
                    alpha = clampedPresence
                    val scale = chatInputActionIconScale(clampedPresence)
                    scaleX = scale
                    scaleY = scale
                },
            painter = action.icon,
            contentDescription = null,
            tint = tint,
        )
    }
}
