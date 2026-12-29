package io.github.qilaiwing.eta.ui.components.chat.shell

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.itos.coui.backdrop.CouiBackdrop
import com.itos.coui.messageinput.CouiMessageInputBarDefaults
import com.itos.coui.shape.CouiShape
import io.github.qilaiwing.eta.ui.coui.EtaGlassBorderAlpha
import io.github.qilaiwing.eta.ui.coui.EtaTheme
import io.github.qilaiwing.eta.ui.coui.etaInputGlassPanelSurface
import io.github.qilaiwing.eta.ui.coui.rememberEtaInputGlassFallbackColor

/** 聊天输入胶囊与输入栏上方胶囊共用的容器圆角半径（与 COUI MessageInputBar 一致）。 */
internal val ChatGlassCornerRadius: Dp = CouiMessageInputBarDefaults.cornerRadius

/** 输入栏上方胶囊统一形状：CouiShape(24, w=2.0)，与输入栏同径同权重。 */
internal val ChatGlassShape: CouiShape = CouiMessageInputBarDefaults.shape

/** 上方全宽胶囊（任务/表单/浏览器/队列）统一标题行最小高度。 */
internal val ChatAboveCapsuleHeaderMinHeight: Dp = 44.dp

/** 上方胶囊标题行与展开区统一横向内边距。 */
internal val ChatAboveCapsuleHorizontalPadding: Dp = 12.dp

/** 上方胶囊内部分隔线规格：内缩 12dp、0.5dp、outline alpha 0.35。 */
internal val ChatAboveCapsuleDividerInset: Dp = 12.dp
internal val ChatAboveCapsuleDividerThickness: Dp = 0.5.dp
internal const val ChatAboveCapsuleDividerAlpha: Float = 0.35f

/** 上方小 chip（文件/图片/中断/听写错误）统一描边强度，与玻璃降级描边一致。 */
internal const val ChatChipBorderAlpha: Float = EtaGlassBorderAlpha

/**
 * 上方胶囊降级底色：与输入栏降级完全同源（#FAFAFAFA/#FA1E1E1E），
 * 不再单独取 surfaceContainer 灰阶，
 * 避免无玻璃采样时胶囊与输入栏一灰一白。
 */
@Composable
internal fun rememberChatGlassSurfaceColor(): Color = rememberEtaInputGlassFallbackColor()

/**
 * 输入栏上方胶囊的唯一表面：COUI 玻璃面板（采样聊天正文 backdrop，
 * 材质/模糊/圆角与下方输入胶囊同一 modifier、不用轮廓光），无可用采样源时纯色降级。
 *
 * [backdrop] 必须是正文兄弟源（不含胶囊自身）；禁止把源挂到甲板容器，
 * 也禁止窗内胶囊使用窗口源。每个胶囊独立渲染器（由 couiGlassPanel 保证）。
 */
@Composable
internal fun Modifier.chatAboveCapsuleSurface(
    backdrop: CouiBackdrop?,
    isDark: Boolean = EtaTheme.isDark,
    shape: CouiShape = ChatGlassShape,
    fallbackColor: Color = rememberChatGlassSurfaceColor(),
    borderColor: Color = EtaTheme.colors.outline.copy(alpha = EtaGlassBorderAlpha),
    borderWidth: Dp = 0.5.dp,
): Modifier = etaInputGlassPanelSurface(
    backdrop = backdrop,
    shape = shape,
    fallbackColor = fallbackColor,
    borderColor = borderColor,
    borderWidth = borderWidth,
    dark = isDark,
)

/** 上方胶囊展开区分隔线（统一内缩/厚度/强度）。 */
@Composable
internal fun ChatAboveCapsuleDivider(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = ChatAboveCapsuleDividerInset)
            .height(ChatAboveCapsuleDividerThickness)
            .background(EtaTheme.colors.outline.copy(alpha = ChatAboveCapsuleDividerAlpha)),
    )
}
