package io.github.qilaiwing.eta.ui.app

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import com.itos.coui.effect.LocalCouiContourGlowEnabled
import com.itos.coui.menu.ProvideCouiMenuBackdrop
import com.itos.coui.theme.CouiTheme
import io.github.qilaiwing.eta.data.model.AppearanceSettings
import io.github.qilaiwing.eta.data.model.AppearanceThemeMode
import io.github.qilaiwing.eta.data.model.DEFAULT_APPEARANCE_DENSITY_SCALE
import io.github.qilaiwing.eta.data.model.normalizeAppearanceDensityScale
import io.github.qilaiwing.eta.ui.components.LocalSteppedAnimationClock
import io.github.qilaiwing.eta.ui.components.rememberSteppedAnimationClock
import io.github.qilaiwing.eta.ui.coui.EtaColors
import io.github.qilaiwing.eta.ui.coui.EtaPaletteEngine
import io.github.qilaiwing.eta.ui.coui.EtaTheme
import io.github.qilaiwing.eta.ui.coui.EtaTypography
import io.github.qilaiwing.eta.ui.coui.LocalEtaColors
import io.github.qilaiwing.eta.ui.coui.LocalEtaDarkMode
import io.github.qilaiwing.eta.ui.coui.LocalEtaTypography

@Composable
fun AgentAppTheme(
    appearance: AppearanceSettings,
    provideGlassHost: Boolean = false,
    applyDensityScale: Boolean = true,
    onResolvedDarkModeChange: (Boolean) -> Unit = {},
    onResolvedSurfaceColorChange: (Int) -> Unit = {},
    content: @Composable () -> Unit,
) {
    val systemDark = isSystemInDarkTheme()
    val isDark = when (appearance.themeMode) {
        AppearanceThemeMode.SYSTEM -> systemDark
        AppearanceThemeMode.LIGHT -> false
        AppearanceThemeMode.DARK -> true
    }

    var lastNotifiedDarkMode by remember { mutableStateOf<Boolean?>(null) }
    SideEffect {
        if (lastNotifiedDarkMode != isDark) {
            lastNotifiedDarkMode = isDark
            onResolvedDarkModeChange(isDark)
        }
    }

    // 单一 AppearanceSettings 数据源驱动 COUI 主题与 Eta 语义 token。
    val palette = remember(appearance, isDark) {
        EtaPaletteEngine.generate(
            appearance = appearance,
            isDark = isDark,
        )
    }
    // 窗口底色跟随当前 palette surface（纯黑/炭灰/浅灰），
    // 转场与强制深色时不露主题 XML 的静态 windowBackground。
    val surfaceArgb = palette.colors.surface.toArgb()
    var lastNotifiedSurfaceArgb by remember { mutableStateOf<Int?>(null) }
    SideEffect {
        if (lastNotifiedSurfaceArgb != surfaceArgb) {
            lastNotifiedSurfaceArgb = surfaceArgb
            onResolvedSurfaceColorChange(surfaceArgb)
        }
    }

    val etaTypography = remember { EtaTypography.Default }
    val couiTypography = remember(etaTypography) { etaTypography.toCouiTypography() }

    CouiTheme(
        darkTheme = isDark,
        colorScheme = palette.couiColors,
        typography = couiTypography,
        // 经典观感：材质不染色（透明），与移除动态配色前的经典模式一致。
        materialTint = Color.Transparent,
    ) {
        CompositionLocalProvider(
            LocalEtaColors provides palette.colors,
            LocalEtaTypography provides etaTypography,
            LocalEtaDarkMode provides isDark,
        ) {
            val baseDensity = LocalDensity.current
            val effectiveScale = if (applyDensityScale) {
                normalizeAppearanceDensityScale(appearance.densityScale)
            } else {
                DEFAULT_APPEARANCE_DENSITY_SCALE
            }
            val appDensity = remember(baseDensity, effectiveScale) {
                if (effectiveScale == DEFAULT_APPEARANCE_DENSITY_SCALE) {
                    baseDensity
                } else {
                    Density(
                        density = baseDensity.density * effectiveScale,
                        fontScale = baseDensity.fontScale,
                    )
                }
            }
            CompositionLocalProvider(
                LocalAppearanceSettings provides appearance,
                LocalCouiContourGlowEnabled provides appearance.contourGlowEnabled,
                LocalResolvedDarkMode provides isDark,
                LocalPlatformDensity provides baseDensity,
                LocalDensity provides appDensity,
                LocalSteppedAnimationClock provides rememberSteppedAnimationClock(),
            ) {
                if (provideGlassHost) {
                    // COUI 窗口背景源：Menu / 材质 Dialog / BottomSheet 从根部采样。
                    // 仅在有 COUI 消费者时离屏录制（isolateWhenIdle=true），空闲时不额外消耗。
                    ProvideCouiMenuBackdrop { windowSource ->
                        Box(modifier = Modifier.fillMaxSize().then(windowSource)) {
                            content()
                        }
                    }
                } else {
                    content()
                }
            }
        }
    }
}

/**
 * 首页聊天舞台的局部 Eta 配色投影：
 * - 侧栏底色跟随主题基线页面底（`surface`，见 conversationPaneContainerColor），
 *   不再写死 pane 常量覆盖 `surfaceVariant`：浅色与页面底同为 demo 浅灰、
 *   深色炭灰、纯黑开关开时侧栏随背景同压纯黑；卡片/选中块取容器阶梯
 *   （浅纯白 / 深 `#242424` 起）与侧栏底保留级差；
 * - 深色仅保留摘要/操作图标的 ink alpha 阶梯，保证炭灰/纯黑底上可读。
 */
@Composable
internal fun HomeChatTheme(content: @Composable () -> Unit) {
    val homeColors = resolveHomeChatColors(
        baseColors = EtaTheme.colors,
        isDark = LocalResolvedDarkMode.current,
    )
    CompositionLocalProvider(
        LocalEtaColors provides homeColors,
        content = content,
    )
}

internal fun resolveHomeChatColors(
    baseColors: EtaColors,
    isDark: Boolean,
): EtaColors {
    if (!isDark) {
        return baseColors
    }
    // 画布与侧栏底同取 palette surface：经典炭灰 / 纯黑开关只压黑背景时同压纯黑，
    // 容器阶梯（#242424 / #292929）不动，卡片与选中块仍可辨。
    val canvas = baseColors.surface
    val ink = baseColors.onSurface.copy(alpha = 1f)
    return baseColors.copy(
        background = canvas,
        surface = canvas,
        // 深色阶梯（65% / 45%+），保证过程摘要、时间与细小操作图标在炭灰/纯黑底上清晰易读。
        onSurfaceVariantSummary = ink.copy(alpha = 0.65f),
        onSurfaceVariantActions = ink.copy(alpha = 0.48f),
    )
}
