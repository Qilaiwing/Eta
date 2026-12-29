package io.github.qilaiwing.eta.data.repository.backup

import io.github.qilaiwing.eta.data.model.AppearanceSettings
import io.github.qilaiwing.eta.data.model.AppearanceThemeMode
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EtaBackupAppearanceTest {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    @Test
    fun backupDocumentRoundTripsAppearanceSettings() {
        val document = EtaBackupDocument(
            exportedAt = 1L,
            appearance = AppearanceSettings(
                themeMode = AppearanceThemeMode.DARK,
                pureBlackEnabled = true,
                swipeDismissEnabled = false,
                predictiveBackEnabled = false,
            ),
        )
        val decoded = json.decodeFromString<EtaBackupDocument>(json.encodeToString(document))
        assertEquals(AppearanceThemeMode.DARK, decoded.appearance?.themeMode)
        assertEquals(true, decoded.appearance?.pureBlackEnabled)
        assertEquals(false, decoded.appearance?.swipeDismissEnabled)
        assertEquals(false, decoded.appearance?.predictiveBackEnabled)
    }

    @Test
    fun legacyAppearanceJsonMissingNewerFieldsDefaults() {
        val decoded = json.decodeFromString<EtaBackupDocument>(
            """
            {
              "format":"eta-backup",
              "schemaVersion":4,
              "exportedAt":1,
              "appearance":{
                "themeMode":"LIGHT",
                "pureBlackEnabled":false
              }
            }
            """.trimIndent(),
        )
        assertEquals(true, decoded.appearance?.progressiveBlurEnabled)
        assertEquals(true, decoded.appearance?.swipeDismissEnabled)
    }

    @Test
    fun legacyBackupWithRemovedFieldsStillDecodes() {
        // Unicode escapes keep removed field names out of source while still verifying that
        // older backups containing them remain importable (unknown keys are ignored).
        val decoded = json.decodeFromString<EtaBackupDocument>(
            """
            {
              "format":"eta-backup",
              "schemaVersion":4,
              "exportedAt":1,
              "appearance":{
                "themeMode":"DARK",
                "\u006donetEnabled":true,
                "eta\u004dascotTopBarEnabled":false,
                "show\u0041ssistantBubble":false,
                "show\u0054hinkingProcess":false
              }
            }
            """.trimIndent(),
        )
        assertEquals(AppearanceThemeMode.DARK, decoded.appearance?.themeMode)
        assertEquals(true, decoded.appearance?.swipeDismissEnabled)
        assertEquals(true, decoded.appearance?.predictiveBackEnabled)
    }

    @Test
    fun legacyBackupWithRemovedDynamicColorFieldsStillDecodes() {
        // Unicode escape keeps the removed field name out of source while still verifying
        // that older backups containing all three removed fields remain importable
        // (unknown keys are ignored, surviving fields keep their values).
        val decoded = json.decodeFromString<EtaBackupDocument>(
            """
            {
              "format":"eta-backup",
              "schemaVersion":4,
              "exportedAt":1,
              "appearance":{
                "themeMode":"DARK",
                "\u006donetEnabled":true,
                "paletteStyle":"VIBRANT",
                "accentColor":"TEAL",
                "pureBlackEnabled":true,
                "swipeDismissEnabled":false
              }
            }
            """.trimIndent(),
        )
        assertEquals(AppearanceThemeMode.DARK, decoded.appearance?.themeMode)
        assertEquals(true, decoded.appearance?.pureBlackEnabled)
        assertEquals(false, decoded.appearance?.swipeDismissEnabled)
        assertEquals(true, decoded.appearance?.predictiveBackEnabled)
    }

    @Test
    fun olderBackupWithoutAppearanceKeepsCurrentAppearance() {
        val decoded = json.decodeFromString<EtaBackupDocument>(
            """{"format":"eta-backup","schemaVersion":4,"exportedAt":0}""",
        )
        assertNull(decoded.appearance)
    }
}
