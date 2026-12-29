package io.github.qilaiwing.eta.ui.coui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.itos.coui.backdrop.CouiBackdrop
import com.itos.coui.effect.CouiFloatingMaterial
import com.itos.coui.effect.CouiFloatingShadow
import com.itos.coui.effect.CouiGlassPanelDefaults
import com.itos.coui.effect.LocalCouiContourGlowEnabled
import com.itos.coui.effect.couiGlassPanel
import com.itos.coui.floatingtoolbar.CouiFloatingToolbarDefaults
import com.itos.coui.topappbar.CouiTopAppBarButtonDefaults
import com.itos.coui.shape.CouiShape

/**
 * Eta 统一玻璃面板表面：真机 API 34+ 且渲染器可用、且调用方提供了不含自身的
 * backdrop 采样源时走 COUI `couiGlassPanel`（背景模糊 + 边缘光 + 轮廓光 + 投影，
 * 每节点独立渲染器）；否则降级为纯色 + 0.5dp 描边 + 柔和投影，形状与层级一致。
 *
 * [material]/[shadow] 为 null 时使用 COUI 玻璃面板默认材质（弹窗/菜单类浮层）；
 * 聊天输入栏上方胶囊由调用方传入输入栏同款材质（blur 25）。
 * 调用方不要在外层裁剪，否则会裁掉投影与外光晕；内容裁剪由本表面负责。
 */
@Composable
internal fun Modifier.etaGlassPanelSurface(
    backdrop: CouiBackdrop?,
    shape: CouiShape,
    fallbackColor: Color,
    borderColor: Color = EtaTheme.colors.outline.copy(alpha = EtaGlassBorderAlpha),
    borderWidth: Dp = 0.5.dp,
    dark: Boolean = EtaTheme.isDark,
    material: CouiFloatingMaterial? = null,
    shadow: CouiFloatingShadow? = null,
    fallbackShadowElevation: Dp = 6.dp,
    // 单层投影：Compose shadow 的 ambient+spot 是两路独立投影（ambient 四周均匀、
    // spot 向下偏移），深色下肉眼即「两层光晕」。统一只留 spot 一路，ambient 恒透明。
    fallbackShadowAmbientAlpha: Float = 0f,
    fallbackShadowSpotAlpha: Float = 0.14f,
    contourGlowEnabled: Boolean = LocalCouiContourGlowEnabled.current,
    // 弹窗类大卡片关渲染器投影：胶囊/面板投影预设（elevation 24dp、远光源）在大圆角卡上
    // 形成均匀灰并在投影网格矩形边界截断，浅色下即卡片外一圈直角灰矩形（像遮罩）。
    // 关后改走与降级路径同参的 Compose 圆角柔和投影，材质模糊/边缘光保留。
    rendererShadowEnabled: Boolean = true,
    // 浅色玻璃分支补细描边：玻璃材质本身无描边，近白面贴浅灰背景（#F0F1F2）
    // 只剩微弱明度差、边界黏在一起；描边画在玻璃表面之后，不进 backdrop
    // 采样源（采样源为正文兄弟层），不会引起条纹回归。深色不启用。
    glassBorderEnabled: Boolean = false,
): Modifier {
    val safeBackdrop = rememberEtaSafeBackdrop(backdrop)
    val density = LocalDensity.current.density
    return if (safeBackdrop != null) {
        val panelShadow = if (rendererShadowEnabled) {
            shadow
        } else {
            (shadow ?: CouiGlassPanelDefaults.shadow(dark, density, contourGlowEnabled)).copy(
                elevation = 0f,
                color = Color.Transparent,
                causticColor = Color.Transparent,
            )
        }
        val base = if (rendererShadowEnabled) {
            this
        } else {
            this.shadow(
                elevation = fallbackShadowElevation,
                shape = shape,
                clip = false,
                ambientColor = Color.Black.copy(alpha = fallbackShadowAmbientAlpha),
                spotColor = Color.Black.copy(alpha = fallbackShadowSpotAlpha),
            )
        }
        val glass = base.couiGlassPanel(
            backdrop = safeBackdrop,
            dark = dark,
            shape = shape,
            material = material,
            shadow = panelShadow,
            contourGlowEnabled = contourGlowEnabled,
        )
        // 轮廓光关闭时玻璃面失去边缘光/内光晕，补细描边保边界（浅色不黏背景、深色可辨）。
        if (glassBorderEnabled || !contourGlowEnabled) {
            glass.border(borderWidth, borderColor, shape)
        } else {
            glass
        }
    } else {
        this
            .shadow(
                elevation = fallbackShadowElevation,
                shape = shape,
                clip = false,
                ambientColor = Color.Black.copy(alpha = fallbackShadowAmbientAlpha),
                spotColor = Color.Black.copy(alpha = fallbackShadowSpotAlpha),
            )
            .clip(shape)
            .background(fallbackColor, shape)
            .border(borderWidth, borderColor, shape)
    }
}

/** 玻璃表面降级描边与小 chip 共用的描边强度。 */
internal const val EtaGlassBorderAlpha: Float = 0.35f

/** 顶栏浅色轮廓规格（模型胶囊实面同值）：0.5dp + outline alpha 0.5。 */
internal val EtaTopBarBorderWidth: Dp = 0.5.dp
internal const val EtaTopBarBorderAlpha: Float = 0.5f

/**
 * 输入栏与上方胶囊共用的唯一降级底色：与 COUI 输入胶囊一致
 * （浅色 #FAFAFAFA / 深色 #FA1E1E1E），alpha 始终 0xFA。
 */
internal fun etaInputGlassFallbackColor(dark: Boolean): Color =
    Color(if (dark) 0xFA1E1E1E else 0xFAFAFAFA)

/** 当前主题下的 [etaInputGlassFallbackColor]。 */
@Composable
internal fun rememberEtaInputGlassFallbackColor(dark: Boolean = EtaTheme.isDark): Color =
    etaInputGlassFallbackColor(dark = dark)

/**
 * 输入栏与上方胶囊共用表面：与会话页顶栏胶囊/按钮同一 COUI
 * TopAppBarButton 材质管线（见函数内说明），浅深色一致；
 * 降级底色由调用方传 [rememberEtaInputGlassFallbackColor]。
 */
@Composable
internal fun Modifier.etaInputGlassPanelSurface(
    backdrop: CouiBackdrop?,
    shape: CouiShape,
    fallbackColor: Color,
    borderColor: Color = EtaTheme.colors.outline.copy(alpha = EtaGlassBorderAlpha),
    borderWidth: Dp = 0.5.dp,
    dark: Boolean = EtaTheme.isDark,
): Modifier {
    val density = LocalDensity.current.density
    // 与会话页顶栏胶囊/按钮同一材质管线：直接取 COUI TopAppBarButton 的
    // CouiToolbarStyle 胶囊材质（混色/边缘光/内光晕/themeTint 全同源），
    // 浅深色都一致，不再用 MessageInputBar 材质。唯一保留项：blurRadius
    // 顶栏小钮为 0，大面积输入栏/胶囊若为 0 正文文字会锐利透出，故保留
    // 25 模糊（与此前一致、防条纹）；extension=4dp 防 patch 边界镜像条纹。
    // 投影采用 demo 顶栏默认渲染器投影（关轮廓光时预设更深，边界分离）；
    // 轮廓由顶栏材质边缘光承担，玻璃分支不再补画硬描边，降级分支保留
    // 顶栏同值细描边（浅色 0.5dp + outline alpha 0.5）。
    val toolbarStyle = CouiTopAppBarButtonDefaults.style(dark = dark)
    val effectiveBorderColor = if (dark) borderColor
        else EtaTheme.colors.outline.copy(alpha = EtaTopBarBorderAlpha)
    val effectiveBorderWidth = if (dark) borderWidth else EtaTopBarBorderWidth
    return etaGlassPanelSurface(
        backdrop = backdrop,
        shape = shape,
        fallbackColor = fallbackColor,
        borderColor = effectiveBorderColor,
        borderWidth = effectiveBorderWidth,
        dark = dark,
        glassBorderEnabled = false,
        material = toolbarStyle.material(true).copy(
            blurRadius = 25f,
            extension = (4f * density + 0.5f).toInt(),
        ),
        shadow = toolbarStyle.shadow(true),
        contourGlowEnabled = toolbarStyle.contourGlowEnabled,
        fallbackShadowElevation = if (dark) 5.dp else 4.dp,
        fallbackShadowAmbientAlpha = 0f,
        fallbackShadowSpotAlpha = if (dark) 0.10f else 0.08f,
        rendererShadowEnabled = true,
    )
}

/**
 * 侧栏底栏三件套（工具圆钮 + 搜索胶囊 + 设置圆钮）表面：与会话页顶栏
 * 胶囊/按钮同一 COUI TopAppBarButton 材质管线——搜索胶囊取胶囊材质、
 * 圆钮取圆形材质（[capsule] 区分 stroke/内光晕），浅深色一致。
 * 同输入栏保留 blur 25（大胶囊正文透出）与 extension=4dp；
 * 投影采用 demo 顶栏默认渲染器投影，关轮廓光时靠它分离边界。
 * 降级：浅色近白底 + 顶栏同值细描边，深色调用方底色。
 */
@Composable
internal fun Modifier.etaDockGlassSurface(
    backdrop: CouiBackdrop?,
    shape: CouiShape,
    fallbackColor: Color,
    dark: Boolean = EtaTheme.isDark,
    capsule: Boolean = true,
): Modifier {
    val density = LocalDensity.current.density
    val toolbarStyle = CouiTopAppBarButtonDefaults.style(dark = dark)
    return etaGlassPanelSurface(
        backdrop = backdrop,
        shape = shape,
        fallbackColor = if (dark) fallbackColor else EtaTheme.colors.background,
        borderColor = EtaTheme.colors.outline.copy(
            alpha = if (dark) EtaGlassBorderAlpha else EtaTopBarBorderAlpha,
        ),
        dark = dark,
        material = toolbarStyle.material(capsule).copy(
            blurRadius = 25f,
            extension = (4f * density + 0.5f).toInt(),
        ),
        shadow = toolbarStyle.shadow(capsule),
        contourGlowEnabled = toolbarStyle.contourGlowEnabled,
        fallbackShadowElevation = if (dark) 5.dp else 4.dp,
        fallbackShadowAmbientAlpha = 0f,
        fallbackShadowSpotAlpha = if (dark) 0.10f else 0.08f,
        rendererShadowEnabled = true,
    )
}

/**
 * 模型/上下文弹窗专用表面：几何与 13c5c7c 一致，只修灰晕材质。
 * 默认面板材质（blur 120 + LUMINOSITY #C8C8C8 + OVERLAY #6E6E6E）在浅色下
 * 把整张卡压成灰底（截图灰晕即此，非窗口 dim——Popup 已钉 scrimAlpha=0）；
 * 浅色改悬浮工具栏预设（COLOR_DODGE 提亮 + LUMINOSITY #F5F5F5 + blur 25）
 * 近白呈现，降级底色 background 近白；深色保持默认面板质感不变。
 * 两分支均关渲染器投影（卡片外灰矩形即其网格截断），改 Compose 圆角柔和投影。
 *
 * 轮廓光显式读取并透传 [LocalCouiContourGlowEnabled]：模型弹窗是 Eta 自绘
 * Popup（借 COUI Menu 规格/材质原语，并非 COUI Menu 组件），不能只靠
 * couiGlassPanel 的默认参数间接读取。关闭时除关掉材质边缘光/内光晕外，
 * 再以更实的细描边与略深的单层柔影保边界，避免近白/深灰卡与背景黏连。
 */
@Composable
internal fun Modifier.etaPopupGlassSurface(
    backdrop: CouiBackdrop?,
    shape: CouiShape,
    fallbackColor: Color,
    borderColor: Color = EtaTheme.colors.outline.copy(alpha = EtaGlassBorderAlpha),
    dark: Boolean = EtaTheme.isDark,
    contourGlowEnabled: Boolean = LocalCouiContourGlowEnabled.current,
): Modifier {
    val lightStyle = CouiFloatingToolbarDefaults.style(dark = false)
    // 关轮廓光时调用方传入的 outlineVariant 太淡（浅色近白卡上几乎不可见），
    // 改用主题 outline 的实 alpha + 0.75dp 描边；开时保持原规格不变。
    val effectiveBorderColor = if (contourGlowEnabled) {
        borderColor
    } else {
        EtaTheme.colors.outline.copy(alpha = if (dark) 0.75f else 0.85f)
    }
    val effectiveBorderWidth = if (contourGlowEnabled) 0.5.dp else 0.75.dp
    return if (dark) {
        etaGlassPanelSurface(
            backdrop = backdrop, shape = shape, fallbackColor = fallbackColor,
            borderColor = effectiveBorderColor, borderWidth = effectiveBorderWidth, dark = true,
            fallbackShadowElevation = 8.dp,
            fallbackShadowAmbientAlpha = 0f,
            fallbackShadowSpotAlpha = if (contourGlowEnabled) 0.16f else 0.22f,
            contourGlowEnabled = contourGlowEnabled,
            rendererShadowEnabled = false,
        )
    } else {
        etaGlassPanelSurface(
            backdrop = backdrop, shape = shape,
            fallbackColor = EtaTheme.colors.background,
            borderColor = if (contourGlowEnabled) {
                EtaTheme.colors.outline.copy(alpha = 0.5f)
            } else {
                effectiveBorderColor
            },
            borderWidth = effectiveBorderWidth,
            dark = false,
            material = lightStyle.material, shadow = lightStyle.shadow,
            fallbackShadowElevation = 6.dp,
            fallbackShadowAmbientAlpha = 0f,
            fallbackShadowSpotAlpha = if (contourGlowEnabled) 0.10f else 0.14f,
            contourGlowEnabled = contourGlowEnabled,
            rendererShadowEnabled = false,
        )
    }
}
