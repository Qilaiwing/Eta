package io.github.qilaiwing.eta.ui.coui

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import com.itos.coui.theme.CouiColorScheme
import io.github.qilaiwing.eta.data.model.AppearanceSettings

/** 一次解析得到的 Eta + COUI 双主题配色。 */
@Immutable
data class EtaPalette(
    val colors: EtaColors,
    val couiColors: CouiColorScheme,
    val isDark: Boolean,
)

/**
 * Eta 配色引擎：按 [AppearanceSettings] 在经典浅色/深色基线间选择，并生成
 * [EtaColors] 与 COUI [CouiColorScheme]；深色纯黑开关在此只压黑背景（background/surface），容器阶梯不动。
 */
object EtaPaletteEngine {

    fun generate(
        appearance: AppearanceSettings,
        isDark: Boolean,
    ): EtaPalette {
        val baseColors = if (isDark) EtaBaselineDark else EtaBaselineLight
        // 纯黑：原始语义——只把页面 background/surface 压到纯黑，
        // surfaceVariant/容器阶梯保持深色基线（#242424/#292929/#2D2D2D）不变。
        val etaColors = if (appearance.pureBlackEnabled && isDark) {
            baseColors.copy(
                background = Color.Black,
                surface = Color.Black,
            )
        } else {
            baseColors
        }
        return EtaPalette(
            colors = etaColors,
            couiColors = etaColors.toCouiColorScheme(),
            isDark = isDark,
        )
    }

    /**
     * 语义色到 COUI 角色映射：页面背景取 Eta surface（与 ScaffoldPage 页面底同源），
     * 卡片/弹窗表面取 surfaceContainer，通用容器（搜索胶囊降级底、菜单子菜单）高一阶取
     * surfaceContainerHigh，避免坐在卡片上时同色消失。
     */
    fun EtaColors.toCouiColorScheme(): CouiColorScheme = CouiColorScheme(
        accent = primary,
        onAccent = onPrimary,
        surface = surfaceContainer,
        container = surfaceContainerHigh,
        onSurface = onSurface,
        onSurfaceVariant = onSurfaceVariantSummary,
        outlineVariant = dividerLine,
        accentOnSurface = primary,
        menuSurface = surfaceContainerHigh,
        checkboxAccent = primary,
        menuCheckboxAccent = primary,
        background = surface,
        card = surfaceContainer,
    )

    /**
     * 经典浅色/深色基线，数值与 Miuix `lightColorScheme()` / `darkColorScheme()` 一致；
     * 页面底浅色采用 COUI demo 原生预设 `#F0F1F2`；深色恢复 Eta 炭灰
     * `#141414`，纯黑开关开启时只把画布压到纯黑，容器阶梯保持基线。
     * 顶栏按钮仍用 demo 默认材质/投影，关轮廓光时靠默认投影与材质混色
     * 分离边界。barMaterialBase 不传（Unspecified），与 demo 原生预设一致，
     * 顶栏材质走 systemMaterial 混色基准。
     */
    val EtaBaselineLight: EtaColors = EtaColors(
        primary = Color(0xFF3482FF),
        onPrimary = Color.White,
        primaryVariant = Color(0xFF3482FF),
        onPrimaryVariant = Color(0xFFAECDFF),
        error = Color(0xFFE94634),
        onError = Color(0xFFFFFFFF),
        errorContainer = Color(0xFFFDF6F4),
        onErrorContainer = Color(0xFF410002),
        disabledPrimary = Color(0xFFC2D9FF),
        disabledOnPrimary = Color(0xFFF3F8FF),
        disabledPrimaryButton = Color(0xFFC2D9FF),
        disabledOnPrimaryButton = Color(0xFFFFFFFF),
        disabledPrimarySlider = Color(0xFFB8CFF5),
        primaryContainer = Color(0xFF5D9BFF),
        onPrimaryContainer = Color.White,
        secondary = Color(0xFFE6E6E6),
        onSecondary = Color.White,
        secondaryVariant = Color(0xFFF0F0F0),
        onSecondaryVariant = Color(0xFF303030),
        disabledSecondary = Color(0xFFF0F0F0),
        disabledOnSecondary = Color(0xFFFCFCFC),
        disabledSecondaryVariant = Color(0xFFF2F2F2),
        disabledOnSecondaryVariant = Color(0xFFB2B2B2),
        secondaryContainer = Color(0xFFF0F0F0),
        onSecondaryContainer = Color(0xFFA9A9A9),
        secondaryContainerVariant = Color(0xFFF0F0F0),
        onSecondaryContainerVariant = Color(0xFFA8A8A8),
        tertiaryContainer = Color(0xFFEAF2FF),
        onTertiaryContainer = Color(0xFF3482FF),
        tertiaryContainerVariant = Color(0xFFEAF2FF),
        background = Color.White,
        onBackground = Color.Black,
        onBackgroundVariant = Color(0xFF8C93B0),
        surface = Color(0xFFF0F1F2),
        onSurface = Color.Black,
        surfaceVariant = Color.White,
        onSurfaceSecondary = Color(0xCC000000),
        onSurfaceVariantSummary = Color(0x99000000),
        onSurfaceVariantActions = Color(0x66000000),
        disabledOnSurface = Color(0xFFB2B2B2),
        surfaceContainer = Color.White,
        onSurfaceContainer = Color.Black,
        onSurfaceContainerVariant = Color(0xFF959595),
        surfaceContainerHigh = Color(0xFFF0F0F0),
        onSurfaceContainerHigh = Color(0xFFA2A2A2),
        surfaceContainerHighest = Color(0xFFE8E8E8),
        onSurfaceContainerHighest = Color.Black,
        outline = Color(0xFFD9D9D9),
        dividerLine = Color(0xFFD6D6DC),
        windowDimming = Color.Black.copy(alpha = 0.3f),
        sliderKeyPoint = Color(0x4DA3B3CD),
        sliderKeyPointForeground = Color(0xFF6EB5FF),
        sliderBackground = Color(0x0F000000),
    )

    val EtaBaselineDark: EtaColors = EtaColors(
        primary = Color(0xFF277AF7),
        onPrimary = Color.White,
        primaryVariant = Color(0xFF0073DD),
        onPrimaryVariant = Color(0xFF99C7F1),
        error = Color(0xFFF12522),
        onError = Color.White,
        errorContainer = Color(0xFF2E0603),
        onErrorContainer = Color(0xFFFFDAD6),
        disabledPrimary = Color(0xFF253E64),
        disabledOnPrimary = Color(0xFF677993),
        disabledPrimaryButton = Color(0xFF253E64),
        disabledOnPrimaryButton = Color(0xFF677893),
        disabledPrimarySlider = Color(0xFF44587C),
        primaryContainer = Color(0xFF338FE4),
        onPrimaryContainer = Color.White,
        secondary = Color(0xFF505050),
        onSecondary = Color.White,
        secondaryVariant = Color(0xFF434343),
        onSecondaryVariant = Color(0xFFD9D9D9),
        disabledSecondary = Color(0xFF3F3F3F),
        disabledOnSecondary = Color(0xFF797979),
        disabledSecondaryVariant = Color(0xFF404040),
        disabledOnSecondaryVariant = Color(0xFF707170),
        secondaryContainer = Color(0xFF434343),
        onSecondaryContainer = Color(0xFF7C7C7C),
        secondaryContainerVariant = Color(0xFF4F4F4F),
        onSecondaryContainerVariant = Color(0xFF959595),
        tertiaryContainer = Color(0xFF2B3B54),
        onTertiaryContainer = Color(0xFF4788ff),
        tertiaryContainerVariant = Color(0xFF505050),
        background = Color(0xFF141414),
        onBackground = Color(0xE6FFFFFF),
        onBackgroundVariant = Color(0xFF787E96),
        surface = Color(0xFF141414),
        onSurface = Color(0xFFF2F2F2),
        surfaceVariant = Color(0xFF242424),
        onSurfaceSecondary = Color(0xCCFFFFFF),
        onSurfaceVariantSummary = Color(0x80FFFFFF),
        onSurfaceVariantActions = Color(0x66FFFFFF),
        disabledOnSurface = Color(0xFF666666),
        surfaceContainer = Color(0xFF242424),
        onSurfaceContainer = Color(0xE6FFFFFF),
        onSurfaceContainerVariant = Color(0xFF737373),
        surfaceContainerHigh = Color(0xFF292929),
        onSurfaceContainerHigh = Color(0xFF666666),
        surfaceContainerHighest = Color(0xFF2D2D2D),
        onSurfaceContainerHighest = Color(0xFFE9E9E9),
        outline = Color(0xFF404040),
        dividerLine = Color(0xFF47474D),
        windowDimming = Color.Black.copy(alpha = 0.6f),
        sliderKeyPoint = Color(0x4D7A8AA6),
        sliderKeyPointForeground = Color(0xFF5DAAFF),
        sliderBackground = Color(0x26FFFFFF),
    )
}
