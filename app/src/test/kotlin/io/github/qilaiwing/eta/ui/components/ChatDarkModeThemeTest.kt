package io.github.qilaiwing.eta.ui.components

import android.app.Application
import android.content.res.Configuration
import android.os.Looper
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.compose.runtime.BroadcastFrameClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Recomposer
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalConfiguration
import io.github.qilaiwing.eta.data.model.AppearanceSettings
import io.github.qilaiwing.eta.data.model.AppearanceThemeMode
import io.github.qilaiwing.eta.ui.app.AgentAppTheme
import io.github.qilaiwing.eta.ui.app.HomeChatTheme
import io.github.qilaiwing.eta.ui.components.pane.conversationPaneContainerColor
import io.github.qilaiwing.eta.ui.coui.EtaTheme
import io.github.qilaiwing.eta.ui.markdown.MarkdownStyle
import io.github.qilaiwing.eta.ui.markdown.MarkdownTone
import io.github.qilaiwing.eta.ui.markdown.rememberMarkdownStyle
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode
import org.robolectric.shadows.ShadowLooper

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [36])
@LooperMode(LooperMode.Mode.PAUSED)
class ChatDarkModeThemeTest {

    @Test
    fun systemLightToDarkSwitchUpdatesMarkdownStyleWithoutRestart() {
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup().visible()
        val activity = controller.get()
        val frameClock = BroadcastFrameClock()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate + frameClock)
        val recomposer = Recomposer(scope.coroutineContext)

        var configuration by mutableStateOf(
            Configuration(activity.resources.configuration).apply {
                uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or Configuration.UI_MODE_NIGHT_NO
            },
        )
        var capturedStyle: MarkdownStyle? = null
        var capturedHomeSurface = Color.Unspecified
        var capturedHomePane = Color.Unspecified

        try {
            mount(activity, scope, recomposer) {
                CompositionLocalProvider(LocalConfiguration provides configuration) {
                    AgentAppTheme(appearance = AppearanceSettings(themeMode = AppearanceThemeMode.SYSTEM)) {
                        HomeChatTheme {
                            capturedHomeSurface = EtaTheme.colors.surface
                            capturedHomePane = conversationPaneContainerColor()
                            capturedStyle = rememberMarkdownStyle(MarkdownTone.Answer)
                        }
                    }
                }
            }
            pumpFrames(frameClock)

            val lightStyle = requireNotNull(capturedStyle)
            assertFalse("Initial style must be light", lightStyle.isDark)
            assertTrue(capturedHomeSurface.luminance() > 0.8f)
            assertTrue(
                "Light mode text color should be dark ink, got ${lightStyle.textColor}",
                lightStyle.textColor.luminance() < 0.1f,
            )

            // 模拟跟随系统时从浅色切换到深色，不重建 Activity
            configuration = Configuration(configuration).apply {
                uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or Configuration.UI_MODE_NIGHT_YES
            }
            pumpFrames(frameClock)

            val darkStyle = requireNotNull(capturedStyle)
            assertTrue("MarkdownStyle must switch to dark on live uiMode change", darkStyle.isDark)
            assertNotEquals("Home dark surface must avoid pure black", Color.Black, capturedHomeSurface)
            assertEquals(
                "Home dark pane must follow baseline canvas",
                capturedHomeSurface,
                capturedHomePane,
            )
            assertTrue(
                "Dark mode text color must switch to bright ink, got ${darkStyle.textColor}",
                darkStyle.textColor.luminance() > 0.5f,
            )
            assertTrue(
                "Dark mode inline strong color must switch to bright ink, got ${darkStyle.inline.strongColor}",
                darkStyle.inline.strongColor.luminance() > 0.5f,
            )
        } finally {
            recomposer.cancel()
            scope.cancel()
            ShadowLooper.idleMainLooper(100, TimeUnit.MILLISECONDS)
            controller.pause().stop().destroy()
            ShadowLooper.idleMainLooper(100, TimeUnit.MILLISECONDS)
        }
    }

    @Test
    fun darkModeSeparatesChatCanvasFromSidePaneAndAvoidsPureBlackByDefault() {
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup().visible()
        val activity = controller.get()
        val frameClock = BroadcastFrameClock()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate + frameClock)
        val recomposer = Recomposer(scope.coroutineContext)

        var appearance by mutableStateOf(
            AppearanceSettings(themeMode = AppearanceThemeMode.DARK),
        )
        var settingsSurface = Color.Unspecified
        var homeBackground = Color.Unspecified
        var homeCanvas = Color.Unspecified
        var homePane = Color.Unspecified
        var homeContainer = Color.Unspecified
        var homeContainerHigh = Color.Unspecified
        var homeSummary = Color.Unspecified

        try {
            mount(activity, scope, recomposer) {
                AgentAppTheme(appearance = appearance) {
                    settingsSurface = EtaTheme.colors.surface
                    HomeChatTheme {
                        val homeColors = EtaTheme.colors
                        homeBackground = homeColors.background
                        homeCanvas = homeColors.surface
                        homePane = conversationPaneContainerColor()
                        homeContainer = homeColors.surfaceContainer
                        homeContainerHigh = homeColors.surfaceContainerHigh
                        homeSummary = homeColors.onSurfaceVariantSummary
                    }
                }
            }
            pumpFrames(frameClock)

            // 经典深色：设置页、聊天画布与侧栏底同为炭灰（侧栏跟随基线），
            // 卡片容器阶梯在其上抬升
            assertEquals(Color(0xFF141414), settingsSurface)
            assertEquals("Settings and chat canvas must share the classic dark baseline", settingsSurface, homeCanvas)
            assertEquals("Default dark chat canvas is charcoal, not pure black", Color(0xFF141414), homeCanvas)
            assertEquals("Side pane must follow baseline canvas", homeCanvas, homePane)
            assertTrue(
                "Container ladder must ascend above pane: pane(${homePane.luminance()}) < container(${homeContainer.luminance()}) < containerHigh(${homeContainerHigh.luminance()})",
                homePane.luminance() < homeContainer.luminance() &&
                    homeContainer.luminance() < homeContainerHigh.luminance(),
            )
            assertTrue("Summary ink alpha should keep dark readability", homeSummary.alpha >= 0.64f)

            // 纯黑：只控背景，设置页、聊天画布与侧栏底同压纯黑，
            // 容器阶梯保持深色基线、抬升区分不变
            appearance = AppearanceSettings(
                themeMode = AppearanceThemeMode.DARK,
                pureBlackEnabled = true,
            )
            pumpFrames(frameClock)
            assertEquals(Color.Black, settingsSurface)
            assertEquals(Color.Black, homeCanvas)
            assertEquals("Pure black side pane follows background", Color.Black, homePane)
            assertTrue(homePane.luminance() < homeContainer.luminance())
            assertEquals(Color(0xFF242424), homeContainer)
            assertTrue(
                "Pure black ladder must ascend: pane(=canvas) < container < containerHigh",
                homePane.luminance() < homeContainer.luminance() &&
                    homeContainer.luminance() < homeContainerHigh.luminance(),
            )

            // 经典浅色：侧栏跟随基线页面底 demo 浅灰 #F0F1F2（与画布同色），
            // 低于纯白卡片/玻璃控件，确保灰底白卡与玻璃按钮通透
            appearance = AppearanceSettings(
                themeMode = AppearanceThemeMode.LIGHT,
            )
            pumpFrames(frameClock)
            assertEquals(Color(0xFFF0F1F2), homePane)
            assertEquals(homeCanvas, homePane)
            assertTrue(
                "Light side pane (${homePane.luminance()}) must sit below card white (${homeBackground.luminance()})",
                homePane.luminance() < homeBackground.luminance(),
            )
        } finally {
            recomposer.cancel()
            scope.cancel()
            ShadowLooper.idleMainLooper(100, TimeUnit.MILLISECONDS)
            controller.pause().stop().destroy()
            ShadowLooper.idleMainLooper(100, TimeUnit.MILLISECONDS)
        }
    }

    private fun mount(
        activity: ComponentActivity,
        scope: CoroutineScope,
        recomposer: Recomposer,
        content: @Composable () -> Unit,
    ) {
        scope.launch { recomposer.runRecomposeAndApplyChanges() }
        val composeView = ComposeView(activity).apply {
            setParentCompositionContext(recomposer)
            setContent(content)
        }
        activity.setContentView(composeView)
    }

    private fun pumpFrames(frameClock: BroadcastFrameClock) {
        val looper = shadowOf(Looper.getMainLooper())
        repeat(4) {
            Snapshot.sendApplyNotifications()
            looper.idle()
            ShadowLooper.idleMainLooper(16, TimeUnit.MILLISECONDS)
            frameClock.sendFrame(SystemClock.uptimeMillis() * 1_000_000L)
            looper.idle()
        }
    }
}
