package io.github.qilaiwing.eta.ui.coui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.itos.coui.backdrop.CouiBackdrop
import com.itos.coui.motion.couiTouchMotion
import com.itos.coui.motion.rememberCouiTouchMotion
import com.itos.coui.shape.CouiShape

/**
 * 玻璃圆形图标按钮：与侧栏底栏搜索胶囊同一 [etaDockGlassSurface] 材质管线
 * （背景模糊 + 边缘光 + 投影，渲染器不可用时纯色 + 描边降级；浅色为小控件玻璃预设、
 * 深色保持面板默认质感），供侧栏底栏等需要与相邻玻璃胶囊协调的圆钮使用；
 * 普通图标按钮仍用 [EtaIconButton]（COUI Button 管线）。
 *
 * - 形状为半径 = [size]/2 的 [CouiShape]（cornerWeight 2），与胶囊端部同曲率；
 * - 按压缩放补回 COUI Button 的按压感（无 ripple，避免在玻璃上叠状态层）；
 * - 拖动年糕形变与会话页顶栏按钮同源：COUI `rememberCouiTouchMotion` +
 *   `couiTouchMotion` 只观察不消费，点击照常触发，形变经 graphicsLayer
 *   作用于整钮（玻璃表面随钮一起动）；
 * - [contentDescription] 挂在按钮语义节点上（Role.Button），图标本身不再重复描述；
 * - [badge] 为右上角徽标槽（如权限提醒黄点），在按钮盒内按 [BoxScope] 对齐。
 *
 * [backdrop] 必须是采样源不含本按钮自身的 backdrop（与 [etaDockGlassSurface] 相同约束）。
 */
@Composable
fun EtaGlassIconButton(
    onClick: () -> Unit,
    backdrop: CouiBackdrop?,
    icon: ImageVector,
    tint: Color,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    size: Dp = 44.dp,
    iconSize: Dp = EtaIconSizes.ListAction,
    fallbackColor: Color = EtaTheme.colors.surfaceContainerHigh,
    badge: @Composable BoxScope.() -> Unit = {},
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.92f else 1f,
        animationSpec = spring(dampingRatio = 0.7f, stiffness = 600f),
        label = "EtaGlassIconButtonPressScale",
    )
    // 与顶栏 TopAppBarButton 内部同一形变单元（rememberCouiTouchMotion）；
    // enabled 为 false 时释放形变且不再接收拖动。
    val touchMotion = rememberCouiTouchMotion(enabled)
    val descriptionModifier = if (contentDescription != null) {
        Modifier.semantics(mergeDescendants = true) {
            this.contentDescription = contentDescription
        }
    } else {
        Modifier
    }
    Box(
        modifier = modifier
            .size(size)
            .graphicsLayer {
                translationX = touchMotion.translationX.value
                translationY = touchMotion.translationY.value
                scaleX = touchMotion.scaleX.value * pressScale
                scaleY = touchMotion.scaleY.value * pressScale
            }
            .etaDockGlassSurface(
                backdrop = backdrop,
                shape = CouiShape(size / 2, cornerWeight = 2f),
                fallbackColor = fallbackColor,
                capsule = false,
            )
            .then(descriptionModifier)
            .couiTouchMotion(touchMotion, enabled)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        EtaIcon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(iconSize),
            tint = if (enabled || !tint.isSpecified) tint else tint.copy(alpha = tint.alpha * 0.45f),
        )
        badge()
    }
}
