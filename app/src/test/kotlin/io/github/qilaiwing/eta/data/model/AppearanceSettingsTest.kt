package io.github.qilaiwing.eta.data.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppearanceSettingsTest {
    @Test
    fun defaultsPreserveExistingAppearanceBehavior() {
        val settings = AppearanceSettings()

        assertEquals(AppearanceThemeMode.SYSTEM, settings.themeMode)
        assertFalse(settings.pureBlackEnabled)
        assertTrue(settings.progressiveBlurEnabled)
        assertTrue(settings.contourGlowEnabled)
        assertTrue(settings.swipeDismissEnabled)
        assertTrue(settings.predictiveBackEnabled)
    }

    @Test
    fun invalidPersistedEnumsFallBackToStableDefaults() {
        assertEquals(AppearanceThemeMode.SYSTEM, AppearanceThemeMode.fromPersistedValue("unknown"))
        assertEquals(AppearanceThemeMode.SYSTEM, AppearanceThemeMode.fromPersistedValue(null))
        assertEquals(AppearanceThemeMode.DARK, AppearanceThemeMode.fromPersistedValue("dark"))
    }
}
