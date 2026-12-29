package io.github.qilaiwing.eta.ui.coui

import android.os.Build
import android.view.ViewTreeObserver
import android.view.Window
import android.view.WindowManager
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogWindowProvider
import com.itos.coui.backdrop.CouiBackdrop
import com.itos.coui.button.CouiButtonDefaults
import com.itos.coui.dialog.CouiDialogAction
import com.itos.coui.dialog.CouiDialogDefaults
import com.itos.coui.dialog.CouiDialogMaterial
import com.itos.coui.dialog.CouiDialogPlacement
import com.itos.coui.dialog.Dialog
import com.itos.coui.menu.rememberCouiWindowBackdrop
import com.itos.coui.sheet.BottomSheet
import com.itos.coui.sheet.CouiSheetButton
import com.itos.coui.theme.CouiTheme
import kotlinx.coroutines.delay

/**
 * Eta 的 COUI 浮层适配层：
 * - [EtaDialog] / [EtaConfirmDialog]：常驻组合的 COUI `Dialog`，统一手机底部、大屏居中、材质与窗口源；
 * - [EtaBottomSheet]：常驻组合的 COUI `BottomSheet`，保留 Boolean 与 `MutableState<Boolean>` 两种显隐入口；
 * - 材质在 API 33+ 且具备窗口源时自动启用；Robolectric 下无 GPU 着色器/网格能力，强制回退不透明表面。
 */

/**
 * Eta 浮层（Dialog/Sheet）内容表面色，供内部搜索栏/分类标签的局部 backdrop 源匹配容器底色；
 * null 表示当前不在 Eta 浮层内（落到页面背景色）。
 */
internal val LocalEtaOverlaySurfaceColor = staticCompositionLocalOf<Color?> { null }

/** 当前位于 EtaBottomSheet 内容中：COUI BottomSheet 已提供容器 backdrop，ChipTabRow 可直接省略显式源（SearchBar 默认优先 toolbar 源会泄漏穿透，须显式传源，见 EtaSearchBar）。 */
internal val LocalEtaInBottomSheet = staticCompositionLocalOf { false }

/** 大屏（窗口宽度 ≥ 600dp）使用居中弹层，手机使用底部弹层，与 COUI 推荐一致。 */
internal fun etaDialogPlacementForWidth(width: Dp): CouiDialogPlacement =
    if (width >= 600.dp) CouiDialogPlacement.Center else CouiDialogPlacement.Bottom

@Composable
fun rememberEtaDialogPlacement(): CouiDialogPlacement =
    etaDialogPlacementForWidth(LocalWindowInfo.current.containerDpSize.width)

/** Robolectric 的 Android 图形桩无法构造 MeshSpecification / RuntimeShader，浮层材质在此环境强制退化。 */
internal fun isRobolectricRuntime(): Boolean =
    Build.FINGERPRINT.startsWith("robolectric") ||
        System.getProperty("robolectric.version") != null

/** 纯函数便于单测：仅当 API 33+、窗口源有效且非 Robolectric 时启用 COUI 浮层材质。 */
internal fun etaDialogMaterialFor(
    dark: Boolean,
    backdrop: CouiBackdrop?,
    materialSupported: Boolean = CouiDialogDefaults.isMaterialSupported(),
    robolectric: Boolean = isRobolectricRuntime(),
): CouiDialogMaterial? =
    if (materialSupported && backdrop != null && !robolectric) {
        CouiDialogDefaults.material(dark)
    } else {
        null
    }

@Composable
fun rememberEtaDialogMaterial(
    backdrop: CouiBackdrop? = rememberCouiWindowBackdrop(),
    dark: Boolean = CouiTheme.isDark,
): CouiDialogMaterial? = remember(dark, backdrop) {
    etaDialogMaterialFor(dark = dark, backdrop = backdrop)
}

/**
 * Eta 弹窗：直接对接 COUI `Dialog`，调用方须保持常驻组合并通过 [visible] 控制显隐。
 *
 * @param visible 是否可见；`false` 时保留退场动画，不要在外部用 `if (visible)` 包裹。
 * @param confirmAction 主操作（必填，COUI 要求至少一个操作）。
 * @param dismissAction 可选取消操作。
 * @param neutralAction 可选第三操作（破坏性操作默认配色）。
 * @param onDismissFinished 退场动画结束后的回调（兼容旧 GlassDialog 的延迟清理语义）。
 * @param content 自定义正文，和 [message] 共用滚动区。
 */
@Composable
fun EtaDialog(
    visible: Boolean,
    onDismissRequest: () -> Unit,
    confirmAction: CouiDialogAction,
    modifier: Modifier = Modifier,
    title: String? = null,
    message: String? = null,
    dismissAction: CouiDialogAction? = null,
    neutralAction: CouiDialogAction? = null,
    placement: CouiDialogPlacement = rememberEtaDialogPlacement(),
    backdrop: CouiBackdrop? = rememberCouiWindowBackdrop(),
    material: CouiDialogMaterial? = rememberEtaDialogMaterial(backdrop),
    onDismissFinished: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit = {},
) {
    if (onDismissFinished != null) {
        var wasShown by remember { mutableStateOf(false) }
        LaunchedEffect(visible) {
            if (visible) {
                wasShown = true
            } else if (wasShown) {
                delay(EtaDialogExitDelayMs)
                wasShown = false
                onDismissFinished()
            }
        }
    }
    val dialogSurface = CouiDialogDefaults.themeColors(CouiTheme.isDark).surface
    Dialog(
        modifier = modifier,
        visible = visible,
        onDismissRequest = onDismissRequest,
        confirmAction = confirmAction,
        dark = CouiTheme.isDark,
        title = title,
        message = message,
        dismissAction = dismissAction,
        neutralAction = neutralAction,
        placement = placement,
        material = material,
        backdrop = backdrop,
        content = {
            CompositionLocalProvider(LocalEtaOverlaySurfaceColor provides dialogSurface) {
                content()
            }
        },
    )
}

/** 确认/提示弹窗 Eta 包装：手机底部、大屏居中，自动接入窗口源与材质（不可用时回退纯色）。 */
@Composable
fun EtaConfirmDialog(
    visible: Boolean,
    title: String,
    confirmText: String,
    onConfirm: () -> Unit,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    message: String? = null,
    cancelText: String? = null,
    confirmEnabled: Boolean = true,
    cancelEnabled: Boolean = true,
    destructive: Boolean = false,
    placement: CouiDialogPlacement = rememberEtaDialogPlacement(),
    backdrop: CouiBackdrop? = rememberCouiWindowBackdrop(),
    material: CouiDialogMaterial? = rememberEtaDialogMaterial(backdrop),
) {
    val confirmAction = CouiDialogAction(
        text = confirmText,
        onClick = onConfirm,
        enabled = confirmEnabled,
        style = com.itos.coui.button.CouiButtonStyle.Primary,
        colors = if (destructive) {
            CouiButtonDefaults.primaryColors(EtaTheme.colors.error)
        } else {
            null
        },
    )
    val dismissAction = cancelText?.takeIf { it.isNotBlank() }?.let { label ->
        CouiDialogAction(text = label, onClick = onDismissRequest, enabled = cancelEnabled)
    }
    EtaDialog(
        visible = visible,
        onDismissRequest = onDismissRequest,
        confirmAction = confirmAction,
        modifier = modifier,
        title = title,
        message = message,
        dismissAction = dismissAction,
        placement = placement,
        backdrop = backdrop,
        material = material,
    )
}

private const val EtaDialogExitDelayMs = 320L

/**
 * Eta 底部抽屉：常驻组合，通过 [visible] 控制显隐；关闭、返回键、下拉与点击遮罩统一走 [onDismissRequest]。
 * 正文需要自带滚动容器（如 `LazyColumn`）时传 `scrollableContent = false`。
 * 注意：COUI 17.0.2 的 `BottomSheet` 尚无 `placement` 参数（17.0.3-alpha2 起才有大屏居中），
 * 因此这里不暴露 placement，避免参数被静默忽略；升级 COUI 后再补回并透传。
 * 正文不要再加 `navigationBarsPadding()` / `imePadding()`，BottomSheet 自带底栏与 IME 避让。
 * [dimAmount] 非 null 时覆盖 COUI 默认遮罩强度（浅色 0.2 / 深色 0.6），传 0f 去遮罩；
 * 遮罩点击关闭与 dim 无关（COUI scrim clickable 独立于背景 alpha），去遮罩不影响外点/返回关闭。
 * 去灰晕分工：COUI 自绘 SheetScrim 的 alpha 由 colors.dimAmount 决定（此处 copy 覆盖），
 * 窗口层 dim/blurBehind 由 [EtaSheetWindowDimGuard] 在每帧 pre-draw 前重申清除——
 * 只清一次或只在重组时清都会被 Compose Dialog 按 DialogProperties 重应用窗口参数覆盖。
 */
@Composable
fun EtaBottomSheet(
    visible: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    title: String? = null,
    backdrop: CouiBackdrop? = rememberCouiWindowBackdrop(),
    material: CouiDialogMaterial? = rememberEtaDialogMaterial(backdrop),
    leadingButton: CouiSheetButton? = null,
    trailingButton: CouiSheetButton? = null,
    draggable: Boolean = true,
    dismissOnClickOutside: Boolean = true,
    showDragHandle: Boolean = false,
    scrollableContent: Boolean = true,
    nestedScrollEnabled: Boolean = false,
    fullPageOverscroll: Boolean = false,
    sheetHeight: Dp? = null,
    dimAmount: Float? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val state = remember { mutableStateOf(visible) }
    SideEffect {
        if (state.value != visible) state.value = visible
    }
    EtaBottomSheet(
        visible = state,
        onDismissRequest = onDismissRequest,
        modifier = modifier,
        title = title,
        backdrop = backdrop,
        material = material,
        leadingButton = leadingButton,
        trailingButton = trailingButton,
        draggable = draggable,
        dismissOnClickOutside = dismissOnClickOutside,
        showDragHandle = showDragHandle,
        scrollableContent = scrollableContent,
        nestedScrollEnabled = nestedScrollEnabled,
        fullPageOverscroll = fullPageOverscroll,
        sheetHeight = sheetHeight,
        dimAmount = dimAmount,
        content = content,
    )
}

/** 由调用方直接持有 `MutableState<Boolean>` 的 COUI BottomSheet 版本，避免额外的状态镜像。 */
@Composable
fun EtaBottomSheet(
    visible: MutableState<Boolean>,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    title: String? = null,
    backdrop: CouiBackdrop? = rememberCouiWindowBackdrop(),
    material: CouiDialogMaterial? = rememberEtaDialogMaterial(backdrop),
    leadingButton: CouiSheetButton? = null,
    trailingButton: CouiSheetButton? = null,
    draggable: Boolean = true,
    dismissOnClickOutside: Boolean = true,
    showDragHandle: Boolean = false,
    scrollableContent: Boolean = true,
    nestedScrollEnabled: Boolean = false,
    fullPageOverscroll: Boolean = false,
    sheetHeight: Dp? = null,
    dimAmount: Float? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    // Robolectric 下 COUI BottomSheet 顶部按钮会构造 TopAppBarButton -> CouiFloatingRenderer，
    // 触发 android.graphics.MeshSpecification 失败；测试环境把文字按钮降级为正文操作行，真机保持原样。
    val robolectric = isRobolectricRuntime()
    val useFallbackButtons = robolectric && (leadingButton != null || trailingButton != null)
    val sheetColors = CouiDialogDefaults.themeColors(CouiTheme.isDark).let { themeColors ->
        if (dimAmount != null) themeColors.copy(dimAmount = dimAmount) else themeColors
    }
    val sheetSurface = sheetColors.surface
    BottomSheet(
        modifier = modifier,
        visible = visible,
        onDismissRequest = onDismissRequest,
        dark = CouiTheme.isDark,
        colors = sheetColors,
        sheetHeight = sheetHeight,
        draggable = draggable,
        dismissOnClickOutside = dismissOnClickOutside,
        backdrop = backdrop,
        material = material,
        showDragHandle = showDragHandle,
        nestedScrollEnabled = nestedScrollEnabled,
        fullPageOverscroll = fullPageOverscroll,
        scrollableContent = scrollableContent,
        leadingButton = if (useFallbackButtons) null else leadingButton,
        titleContent = title?.takeIf { it.isNotEmpty() }?.let { text ->
            {
                com.itos.coui.text.Text(
                    text = text,
                    kind = com.itos.coui.text.CouiTextKind.SheetTitle,
                )
            }
        },
        trailingButton = if (useFallbackButtons) null else trailingButton,
        content = {
            if (dimAmount != null) {
                EtaSheetWindowDimGuard()
            }
            CompositionLocalProvider(
                LocalEtaOverlaySurfaceColor provides sheetSurface,
                LocalEtaInBottomSheet provides true,
            ) {
                content()
            }
            if (useFallbackButtons) {
                androidx.compose.foundation.layout.Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp),
                ) {
                    listOfNotNull(leadingButton, trailingButton).forEach { button ->
                        val label = button.label?.takeIf { it.isNotBlank() }
                        if (label != null) {
                            EtaButton(
                                modifier = Modifier.weight(1f),
                                onClick = button.onClick,
                                enabled = button.enabled,
                                style = com.itos.coui.button.CouiButtonStyle.Secondary,
                            ) {
                                com.itos.coui.text.Text(
                                    text = label,
                                    kind = com.itos.coui.text.CouiTextKind.Button,
                                )
                            }
                        }
                    }
                }
            }
        },
    )
}

/**
 * Sheet 窗口层去灰晕守卫（仅 dimAmount 非 null 时挂载）。
 *
 * 灰晕真根因不在 COUI 自绘 SheetScrim：EtaBottomSheet 已把 colors.dimAmount
 * copy 为目标值，dimAmount = 0 时 scrim 是 alpha 0 的黑矩形。真正的灰晕来自
 * 窗口层：COUI BottomSheet 用 Compose `Dialog` 承载且 DialogProperties 未声明
 * 无遮罩，平台 Dialog 主题默认带 FLAG_DIM_BEHIND + dimAmount 0.32（新版
 * Compose 还会按 properties 重应用 blurBehind），COUI 只在
 * DisposableEffect(window) 里一次性 clearFlags，之后每次 Dialog 重组
 * updateParameters 都会把窗口参数写回，入场动画期间持续重组即持续恢复灰晕；
 * 上一版在内容 SideEffect 里重申同样不可靠——内容 lambda 被跳过重组时
 * SideEffect 不执行，且与 Dialog 自身 SideEffect 的先后不保证。
 *
 * 本守卫改挂 decorView 的 OnPreDrawListener：每帧绘制前最后一刻检查并清除
 * FLAG_DIM_BEHIND / FLAG_BLUR_BEHIND、dimAmount 与 backgroundBlurRadius，
 * 无论 Compose 何时重应用窗口参数，本帧呈现前都会被纠正；状态已正确时
 * 不做任何写入，避免触发额外布局。遮罩视觉只剩 COUI 自绘 SheetScrim 一层，
 * dimAmount = 0 时彻底无遮罩、无窗口模糊（深浅色一致）。
 * COUI 若暴露 DialogProperties 透传（scrimAlpha/blurBehindRadius）后可删除。
 */
@Composable
private fun EtaSheetWindowDimGuard() {
    val view = LocalView.current
    DisposableEffect(view) {
        val window = (view.parent as? DialogWindowProvider)?.window
        if (window == null) {
            onDispose { }
        } else {
            clearEtaSheetWindowDim(window)
            val observer = window.decorView.viewTreeObserver
            val listener = ViewTreeObserver.OnPreDrawListener {
                clearEtaSheetWindowDim(window)
                true
            }
            observer.addOnPreDrawListener(listener)
            onDispose {
                if (observer.isAlive) observer.removeOnPreDrawListener(listener)
            }
        }
    }
}

/** 清除窗口 dim/blurBehind（幂等：已清除时不写入，避免 pre-draw 触发布局循环）。 */
private fun clearEtaSheetWindowDim(window: Window) {
    val attrs = window.attributes
    val dimFlags = WindowManager.LayoutParams.FLAG_DIM_BEHIND or
        WindowManager.LayoutParams.FLAG_BLUR_BEHIND
    if ((attrs.flags and dimFlags) == 0 && attrs.dimAmount == 0f && attrs.blurBehindRadius == 0) {
        return
    }
    window.clearFlags(dimFlags)
    window.setDimAmount(0f)
    window.setBackgroundBlurRadius(0)
}

/** 常用默认按钮工厂，避免页面重复构造 [CouiSheetButton] 时写错 enabled 时机。 */
@Composable
fun etaSheetButton(
    label: String,
    enabled: Boolean = true,
    onClick: () -> Unit,
): CouiSheetButton = CouiSheetButton(label = label, onClick = onClick, enabled = enabled)
