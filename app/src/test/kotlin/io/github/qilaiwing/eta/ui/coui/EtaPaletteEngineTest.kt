package io.github.qilaiwing.eta.ui.coui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import io.github.qilaiwing.eta.data.model.AppearanceSettings
import io.github.qilaiwing.eta.ui.coui.EtaPaletteEngine.toCouiColorScheme
import kotlin.math.max
import kotlin.math.min
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EtaPaletteEngineTest {

    @Test
    fun lightPageBackgroundIsDemoGrayAndCardsStayWhite() {
        // 浅色页面底采用 COUI demo 原生预设 #F0F1F2，纯白卡片靠明度差立起。
        val classic = EtaPaletteEngine.generate(AppearanceSettings(), isDark = false)
        assertEquals(Color(0xFFF0F1F2), classic.colors.surface)
        assertEquals(Color(0xFFF0F1F2), classic.couiColors.background)
        assertEquals(Color.White, classic.colors.surfaceContainer)
        assertEquals(Color.White, classic.couiColors.card)
        assertTrue(classic.colors.surface.luminance() < classic.colors.surfaceContainer.luminance())
    }

    @Test
    fun classicLightAndDarkProduceValidThemes() {
        val light = EtaPaletteEngine.generate(AppearanceSettings(), isDark = false)
        val dark = EtaPaletteEngine.generate(AppearanceSettings(), isDark = true)
        assertFalse(light.isDark)
        assertTrue(dark.isDark)
        assertValidPalette("classic light", light)
        assertValidPalette("classic dark", dark)
        assertNotEquals("light/dark must differ", light.colors.primary, dark.colors.primary)
        assertTrue("light background must be bright", light.colors.surface.luminance() > 0.7f)
        assertTrue("dark background must be dark", dark.colors.surface.luminance() < 0.05f)
        // 纯黑深色同样是合法配色（只压黑背景，容器阶梯保持基线）。
        val pureBlack = EtaPaletteEngine.generate(
            AppearanceSettings(pureBlackEnabled = true),
            isDark = true,
        )
        assertValidPalette("classic pure black", pureBlack)
    }

    private fun assertValidPalette(label: String, palette: EtaPalette) {
        val c = palette.colors
        val keyColors = mapOf(
            "primary" to c.primary,
            "onPrimary" to c.onPrimary,
            "background" to c.background,
            "onBackground" to c.onBackground,
            "surface" to c.surface,
            "onSurface" to c.onSurface,
            "surfaceVariant" to c.surfaceVariant,
            "surfaceContainer" to c.surfaceContainer,
            "surfaceContainerHigh" to c.surfaceContainerHigh,
            "surfaceContainerHighest" to c.surfaceContainerHighest,
            "onSurfaceVariantSummary" to c.onSurfaceVariantSummary,
            "onSurfaceVariantActions" to c.onSurfaceVariantActions,
            "onSurfaceSecondary" to c.onSurfaceSecondary,
            "error" to c.error,
            "outline" to c.outline,
            "dividerLine" to c.dividerLine,
            "disabledOnSecondaryVariant" to c.disabledOnSecondaryVariant,
            "onSurfaceContainer" to c.onSurfaceContainer,
            "secondaryContainer" to c.secondaryContainer,
            "disabledOnSurface" to c.disabledOnSurface,
            "tertiaryContainer" to c.tertiaryContainer,
            "onSurfaceContainerVariant" to c.onSurfaceContainerVariant,
            "onError" to c.onError,
            "onTertiaryContainer" to c.onTertiaryContainer,
            "onBackgroundVariant" to c.onBackgroundVariant,
            "onSecondaryVariant" to c.onSecondaryVariant,
        )
        val translucentRoles = setOf("onSurfaceVariantSummary", "onSurfaceVariantActions", "onSurfaceSecondary")
        assertEquals("Used role list", 26, EtaColors.UsedRoleNames.size)
        for ((name, color) in keyColors) {
            assertTrue("$label $name unspecified", color != Color.Unspecified)
            if (name in translucentRoles) {
                // Miuix 的 summary/actions/secondary 文本角色以 onSurface 叠加透明度（0.8 / 0.65 / 0.45）。
                assertTrue("$label $name alpha=${color.alpha}", color.alpha in 0.4f..1f)
            } else {
                assertEquals("$label $name alpha", 1f, color.alpha, 0.0001f)
            }
            assertTrue("$label $name listed in UsedRoleNames", name in EtaColors.UsedRoleNames)
        }
        // 语义对比度：正文对背景、强调色上的文字对强调色均满足可读性。
        assertTrue(
            "$label onSurface/background contrast too low: ${contrast(c.onSurface, c.surface)}",
            contrast(c.onSurface, c.surface) >= 4.5f,
        )
        assertTrue(
            "$label onBackground/background contrast too low: ${contrast(c.onBackground, c.background)}",
            contrast(c.onBackground, c.background) >= 4.5f,
        )
        assertTrue(
            "$label onAccent/accent contrast too low: ${contrast(palette.couiColors.onAccent, palette.couiColors.accent)}",
            contrast(palette.couiColors.onAccent, palette.couiColors.accent) >= 3.0f,
        )
        // CouiColorScheme 映射一致。
        val coui = palette.couiColors
        assertEquals("$label accent", c.primary, coui.accent)
        assertEquals("$label onAccent", c.onPrimary, coui.onAccent)
        assertEquals("$label controlAccent", c.primary, coui.controlAccent)
        assertEquals("$label background", c.surface, coui.background)
        assertEquals("$label surface", c.surfaceContainer, coui.surface)
        assertEquals("$label container", c.surfaceContainerHigh, coui.container)
        assertEquals("$label card", c.surfaceContainer, coui.card)
        assertEquals("$label menuSurface", c.surfaceContainerHigh, coui.menuSurface)
        assertEquals("$label onSurface", c.onSurface, coui.onSurface)
        assertEquals("$label onSurfaceVariant", c.onSurfaceVariantSummary, coui.onSurfaceVariant)
        assertEquals("$label outlineVariant", c.dividerLine, coui.outlineVariant)
        // barMaterialBase 与 demo 原生预设一致不传（Unspecified），顶栏材质走 systemMaterial。
        assertEquals("$label barMaterialBase unspecified", Color.Unspecified, coui.barMaterialBase)
        assertEquals("$label accentOnSurface", c.primary, coui.accentOnSurface)
        assertEquals("$label checkboxAccent", c.primary, coui.checkboxAccent)
        assertEquals("$label menuCheckboxAccent", c.primary, coui.menuCheckboxAccent)
    }

    @Test
    fun pureBlackOverridesDarkBackgroundAndSurfaceInDarkMode() {
        val base = AppearanceSettings(pureBlackEnabled = true)
        val pureDark = EtaPaletteEngine.generate(base, isDark = true)
        assertEquals(Color.Black, pureDark.colors.background)
        assertEquals(Color.Black, pureDark.colors.surface)
        assertEquals(Color.Black, pureDark.couiColors.background)
        assertNotEquals("Cards must remain distinguishable in pure black", Color.Black, pureDark.colors.surfaceContainer)
        assertNotEquals("Container surface must remain distinguishable", Color.Black, pureDark.couiColors.container)
        // 原始语义：纯黑只控背景，surfaceVariant/容器阶梯保持深色基线不变。
        assertEquals(Color(0xFF242424), pureDark.colors.surfaceVariant)
        assertEquals(Color(0xFF242424), pureDark.colors.surfaceContainer)
        assertEquals(Color(0xFF292929), pureDark.colors.surfaceContainerHigh)
        assertEquals(Color(0xFF2D2D2D), pureDark.colors.surfaceContainerHighest)
        assertNotEquals("Cards must remain distinguishable in pure black", Color.Black, pureDark.couiColors.card)
        assertNotEquals("Menus must remain distinguishable in pure black", Color.Black, pureDark.couiColors.menuSurface)

        val normalDark = EtaPaletteEngine.generate(base.copy(pureBlackEnabled = false), isDark = true)
        // 经典深色炭灰画布，纯黑开关只负责压黑背景。
        assertEquals(Color(0xFF141414), normalDark.colors.background)
        assertEquals(Color(0xFF141414), normalDark.colors.surface)
        // 纯黑容器与未开时完全一致，阶梯顺序不倒置，卡片可辨。
        assertEquals(normalDark.colors.surfaceVariant, pureDark.colors.surfaceVariant)
        assertEquals(normalDark.colors.surfaceContainer, pureDark.colors.surfaceContainer)
        assertEquals(normalDark.colors.surfaceContainerHigh, pureDark.colors.surfaceContainerHigh)
        assertEquals(normalDark.colors.surfaceContainerHighest, pureDark.colors.surfaceContainerHighest)
        assertTrue(
            pureDark.colors.surfaceVariant.luminance() <= pureDark.colors.surfaceContainer.luminance() &&
                pureDark.colors.surfaceContainer.luminance() < pureDark.colors.surfaceContainerHigh.luminance() &&
                pureDark.colors.surfaceContainerHigh.luminance() < pureDark.colors.surfaceContainerHighest.luminance(),
        )

        // 纯黑只作用于深色：浅色下不压黑。
        val pureLight = EtaPaletteEngine.generate(base, isDark = false)
        assertNotEquals(Color.Black, pureLight.colors.background)
        assertNotEquals(Color.Black, pureLight.colors.surface)
        assertEquals(EtaPaletteEngine.EtaBaselineLight, pureLight.colors)

        // 未开纯黑的经典深色画布为炭灰，容器阶梯为基线档。
        assertEquals(Color(0xFF141414), normalDark.colors.background)
        assertEquals(Color(0xFF141414), normalDark.colors.surface)
        assertEquals(Color(0xFF242424), normalDark.colors.surfaceContainer)
    }

    @Test
    fun classicBaselineLightAndDark() {
        val settings = AppearanceSettings(pureBlackEnabled = false)
        val light = EtaPaletteEngine.generate(settings, isDark = false)
        val dark = EtaPaletteEngine.generate(settings, isDark = true)
        assertEquals(EtaPaletteEngine.EtaBaselineLight, light.colors)
        assertEquals(EtaPaletteEngine.EtaBaselineDark, dark.colors)
        assertEquals(EtaPaletteEngine.EtaBaselineLight.toCouiColorScheme(), light.couiColors)
        assertEquals(EtaPaletteEngine.EtaBaselineDark.toCouiColorScheme(), dark.couiColors)
        // 经典浅色主色与 Miuix 默认 #3482FF 一致，深色 #277AF7。
        assertEquals(Color(0xFF3482FF), light.colors.primary)
        assertEquals(Color(0xFF277AF7), dark.colors.primary)
    }

    @Test
    fun etaColorsMirrorAllMiuixColorRoles() {
        // 53 个角色：data class 主构造函数参数数量守卫，防止迁移中遗漏字段。
        assertEquals(53, EtaColors::class.java.declaredConstructors.first { it.parameterCount == 53 }.parameterCount)
        val palette = EtaPaletteEngine.generate(
            AppearanceSettings(),
            isDark = true,
        )
        assertNotNull(palette.colors.copy())
        assertEquals(palette.colors, palette.colors.copy(surface = palette.colors.surface))
    }

    private fun contrast(foreground: Color, background: Color): Float {
        val bg = background.compositeOver(Color.Black)
        val fg = foreground.compositeOver(bg)
        val l1 = fg.luminance()
        val l2 = bg.luminance()
        return (max(l1, l2) + 0.05f) / (min(l1, l2) + 0.05f)
    }

    private fun Color.compositeOver(background: Color): Color {
        if (alpha >= 0.999f) return this
        val a = alpha
        return Color(
            red = red * a + background.red * (1f - a),
            green = green * a + background.green * (1f - a),
            blue = blue * a + background.blue * (1f - a),
            alpha = 1f,
        )
    }
}
