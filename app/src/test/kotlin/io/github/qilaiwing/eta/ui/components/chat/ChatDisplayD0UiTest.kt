package io.github.qilaiwing.eta.ui.components.chat

import android.app.Application
import android.content.Context
import android.os.Looper
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.BroadcastFrameClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Recomposer
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.AbstractComposeView
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.qilaiwing.eta.EtaApp
import io.github.qilaiwing.eta.R
import io.github.qilaiwing.eta.data.model.AppearanceSettings
import io.github.qilaiwing.eta.data.model.AppearanceThemeMode
import io.github.qilaiwing.eta.ui.app.AgentAppTheme
import io.github.qilaiwing.eta.ui.coui.EtaTheme
import io.github.qilaiwing.eta.ui.markdown.MarkdownStyle
import io.github.qilaiwing.eta.ui.markdown.MarkdownTone
import io.github.qilaiwing.eta.ui.markdown.rememberMarkdownStyle
import io.github.qilaiwing.eta.ui.screens.settings.AppearanceSettingsScreen
import io.github.qilaiwing.eta.ui.model.AgentMessageUi
import io.github.qilaiwing.eta.ui.model.MessageSourceUi
import io.github.qilaiwing.eta.ui.model.SystemNoticeCode
import io.github.qilaiwing.eta.ui.model.SystemNoticeMessageUi
import io.github.qilaiwing.eta.ui.model.ThinkingMessageUi
import io.github.qilaiwing.eta.ui.model.ToolActivityMessageUi
import io.github.qilaiwing.eta.ui.model.ToolActivityStatusUi
import io.github.qilaiwing.eta.ui.model.ToolSummaryMessageUi
import io.github.qilaiwing.eta.ui.model.UserMessageUi
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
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
@Config(application = Application::class, sdk = [36], qualifiers = "en-rUS")
@LooperMode(LooperMode.Mode.PAUSED)
class ChatDisplayD0UiTest {
    private companion object {
        const val TestRootTestTag = "chat-display-test-root"
    }
    private fun shortAnswer() = AgentMessageUi(
        id = "answer-short",
        content = "Hi",
        renderMarkdown = false,
    )

    private fun longAnswer() = AgentMessageUi(
        id = "answer-long",
        content = "Long reply ".repeat(80).trim(),
        renderMarkdown = false,
    )

    @Test
    fun assistantReplyIsFullWidthPlainTextWithoutBubble() {
        // 助手回复无气泡：短回复也占满正文列宽（360 - 左右各 20 = 320dp），左缘对齐 20dp。
        val shortFixture = mountFixture {
            AgentAppTheme(
                appearance = AppearanceSettings(themeMode = AppearanceThemeMode.LIGHT),
            ) {
                ChatMessageItem(
                    message = shortAnswer(),
                    onSuggestionClick = {},
                    onRunTraceClick = {},
                    onOpenBrowser = {},
                    showBrowserShortcut = false,
                    showCopyAction = false,
                )
            }
        }
        shortFixture.use {
            val root = requireNotNull(it.findTagged(TestRootTestTag))
            val content = requireNotNull(it.findTagged(AssistantContentTestTag))
            val contentWidthDp = content.size.width / it.density
            assertTrue("plain reply must span full text width, width=$contentWidthDp", contentWidthDp >= 300f)
            val leftDp = (content.boundsInRoot.left - root.boundsInRoot.left) / it.density
            assertTrue("content should start at 20dp inset, left=$leftDp", leftDp in 15f..25f)
            assertTrue(it.texts().contains("Hi"))
        }

        val longFixture = mountFixture {
            AgentAppTheme(
                appearance = AppearanceSettings(themeMode = AppearanceThemeMode.LIGHT),
            ) {
                ChatMessageItem(
                    message = longAnswer(),
                    onSuggestionClick = {},
                    onRunTraceClick = {},
                    onOpenBrowser = {},
                    showBrowserShortcut = false,
                    showCopyAction = false,
                )
            }
        }
        longFixture.use {
            val root = requireNotNull(it.findTagged(TestRootTestTag))
            val content = requireNotNull(it.findTagged(AssistantContentTestTag))
            val widthDp = content.size.width / it.density
            assertTrue("long reply width=$widthDp should use full text width", widthDp in 300f..325f)
            assertTrue(
                "content must stay inside the container: contentRight=${content.boundsInRoot.right}, rootRight=${root.boundsInRoot.right}",
                content.boundsInRoot.right <= root.boundsInRoot.right + 0.5f,
            )
        }
    }

    @Test
    fun assistantSourcesAndActionsStayBelowContent() {
        val message = AgentMessageUi(
            id = "answer-actions",
            content = "Short answer",
            renderMarkdown = false,
            sources = listOf(MessageSourceUi(url = "https://example.com", title = "Example")),
        )
        val fixture = mountFixture {
            AgentAppTheme(
                appearance = AppearanceSettings(themeMode = AppearanceThemeMode.LIGHT),
            ) {
                ChatMessageItem(
                    message = message,
                    onSuggestionClick = {},
                    onRunTraceClick = {},
                    onOpenBrowser = {},
                    showBrowserShortcut = false,
                    showCopyAction = true,
                    showMessageActions = false,
                )
            }
        }
        fixture.use {
            val context = fixture.context
            val content = requireNotNull(it.findTagged(AssistantContentTestTag))
            val copy = requireNotNull(it.findByContentDescription(context.getString(R.string.copy_answer)))
            val sourceText = context.getString(R.string.chat_sources_pill, 1)
            val source = requireNotNull(it.findByText(sourceText))
            assertTrue(
                "copy action must stay below content: copy=${copy.boundsInRoot.top}, contentBottom=${content.boundsInRoot.bottom}",
                copy.boundsInRoot.top >= content.boundsInRoot.bottom - 1f,
            )
            assertTrue(
                "sources must stay below content: source=${source.boundsInRoot.top}, contentBottom=${content.boundsInRoot.bottom}",
                source.boundsInRoot.top >= content.boundsInRoot.bottom - 1f,
            )
            assertTrue(it.texts().contains("Short answer"))
        }
    }

    @Test
    fun assistantOverlayStaysCompactAndContainsMarkdownCode() {
        val overlayFixture = mountFixture(width = 300.dp) {
            AgentAppTheme(
                appearance = AppearanceSettings(themeMode = AppearanceThemeMode.LIGHT),
            ) {
                ChatMessageItem(
                    message = longAnswer(),
                    onSuggestionClick = {},
                    onRunTraceClick = {},
                    onOpenBrowser = {},
                    showBrowserShortcut = false,
                    showCopyAction = false,
                    assistantOverlay = true,
                )
            }
        }
        overlayFixture.use {
            val root = requireNotNull(it.findTagged(TestRootTestTag))
            val content = requireNotNull(it.findTagged(AssistantContentTestTag))
            val widthDp = content.size.width / it.density
            // 浮层左右各 16dp：300 - 32 = 268dp 正文宽。
            assertTrue("overlay content width=$widthDp must stay compact", widthDp in 250f..270f)
            assertTrue(
                "overlay content must not overflow: contentRight=${content.boundsInRoot.right}, rootRight=${root.boundsInRoot.right}",
                content.boundsInRoot.right <= root.boundsInRoot.right + 0.5f,
            )
        }

        val markdownFixture = mountFixture {
            AgentAppTheme(
                appearance = AppearanceSettings(themeMode = AppearanceThemeMode.LIGHT),
            ) {
                ChatMessageItem(
                    message = AgentMessageUi(
                        id = "markdown-code",
                        content = "Title\n\n```kotlin\nval x = 1 // " + "longtoken".repeat(30) + "\n```",
                        renderMarkdown = true,
                    ),
                    onSuggestionClick = {},
                    onRunTraceClick = {},
                    onOpenBrowser = {},
                    showBrowserShortcut = false,
                    showCopyAction = false,
                )
            }
        }
        markdownFixture.use {
            it.pumpUntil { fixture -> fixture.texts().any { text -> text.contains("Title") } }
            val root = requireNotNull(it.findTagged(TestRootTestTag))
            val content = requireNotNull(it.findTagged(AssistantContentTestTag))
            assertTrue(
                "markdown content must not overflow container: contentRight=${content.boundsInRoot.right}, rootRight=${root.boundsInRoot.right}",
                content.boundsInRoot.right <= root.boundsInRoot.right + 0.5f,
            )
        }
    }

    @Test
    fun userBubblePaletteFollowsUpstreamSurfaceContainer() {
        // 用户气泡配色与上游一致：surfaceContainer 底 + onSurfaceContainer 文字。
        var appearance by mutableStateOf(
            AppearanceSettings(themeMode = AppearanceThemeMode.LIGHT),
        )
        var capturedPalette: ChatBubblePalette? = null
        var capturedContainer = Color.Unspecified
        var capturedContent = Color.Unspecified
        var capturedDark = false
        val fixture = mountFixture {
            AgentAppTheme(appearance = appearance) {
                val colors = EtaTheme.colors
                capturedDark = EtaTheme.isDark
                capturedPalette = userBubblePalette(colors)
                capturedContainer = colors.surfaceContainer
                capturedContent = colors.onSurfaceContainer
                ChatMessageItem(
                    message = UserMessageUi(id = "user-1", content = "hello"),
                    onSuggestionClick = {},
                    onRunTraceClick = {},
                    onOpenBrowser = {},
                    showBrowserShortcut = false,
                )
            }
        }
        fixture.use {
            assertNotNull("user bubble must show", it.findTagged(UserBubbleTestTag))
            val lightPalette = requireNotNull(capturedPalette)
            assertFalse(capturedDark)
            assertEquals(capturedContainer, lightPalette.container)
            assertEquals(capturedContent, lightPalette.content)

            appearance = appearance.copy(themeMode = AppearanceThemeMode.DARK)
            it.pumpFrames()
            assertNotNull(it.findTagged(UserBubbleTestTag))
            val darkPalette = requireNotNull(capturedPalette)
            assertTrue(capturedDark)
            assertEquals(capturedContainer, darkPalette.container)
            assertEquals(capturedContent, darkPalette.content)
        }
    }

    @Test
    fun systemNoticeRendersAsPlainAssistantContentAndCompactionMarkerStaysUnwrapped() {
        val fixture = mountFixture {
            AgentAppTheme(
                appearance = AppearanceSettings(themeMode = AppearanceThemeMode.DARK),
            ) {
                androidx.compose.foundation.layout.Column {
                    ChatMessageItem(
                        message = SystemNoticeMessageUi(id = "stopped-1", code = SystemNoticeCode.Stopped),
                        onSuggestionClick = {},
                        onRunTraceClick = {},
                        onOpenBrowser = {},
                        showBrowserShortcut = false,
                        showCopyAction = false,
                    )
                    ChatMessageItem(
                        message = SystemNoticeMessageUi(
                            id = "compact-1",
                            code = SystemNoticeCode.ContextCompaction,
                        ),
                        onSuggestionClick = {},
                        onRunTraceClick = {},
                        onOpenBrowser = {},
                        showBrowserShortcut = false,
                        showCopyAction = false,
                    )
                }
            }
        }
        fixture.use {
            val contents = it.allTagged(AssistantContentTestTag)
            assertEquals(
                "only the system notice renders as assistant content; compaction marker stays centered",
                1,
                contents.size,
            )
            assertTrue(it.texts().any { text -> text.contains("Stopped") || text.contains("stopped", ignoreCase = true) })
        }
    }

    @Test
    fun darkThemeMarkdownStyleFollowsThemeWithoutForcedLightPalette() {
        var capturedStyle: MarkdownStyle? = null
        var capturedOnSurface = Color.Unspecified
        var capturedPrimary = Color.Unspecified
        val fixture = mountFixture {
            AgentAppTheme(
                appearance = AppearanceSettings(
                    themeMode = AppearanceThemeMode.DARK,
                ),
            ) {
                val colors = EtaTheme.colors
                capturedStyle = rememberMarkdownStyle(MarkdownTone.Answer)
                capturedOnSurface = colors.onSurface
                capturedPrimary = colors.primary
            }
        }
        fixture.use {
            val style = requireNotNull(capturedStyle)
            assertTrue("dark surface ink must be light", capturedOnSurface.luminance() > 0.5f)
            assertTrue("markdown style must report dark in dark theme", style.isDark)
            assertTrue("markdown body must be light on dark", style.textColor.luminance() > 0.5f)
            assertTrue("markdown headings must be light on dark", style.strongColor.luminance() > 0.5f)
            assertTrue("markdown quote must be light on dark", style.quoteTextColor.luminance() > 0.4f)
            assertEquals("code background is ink alpha 0.07 in dark", 0.07f, style.codeBackground.alpha, 0.001f)
            assertTrue("markdown code ink must be light", style.code.color.luminance() > 0.5f)
            assertEquals(capturedPrimary, style.inline.linkColor)
            assertEquals("inline code background alpha 0.12 in dark", 0.12f, style.inline.codeBackground.alpha, 0.001f)
        }
    }

    @Test
    fun streamingWorkProcessShowsOnceThinkingOrToolAppears() {
        val messages = listOf(
            UserMessageUi(id = "user-1", content = "hello"),
            ThinkingMessageUi(id = "think-1", content = "SECRET_THINKING", isStreaming = true),
            ToolActivityMessageUi(
                id = "tool-1",
                toolName = "run_command",
                status = ToolActivityStatusUi.Running,
                argumentsSummary = "SECRET_TOOL_ARGS",
            ),
            ToolSummaryMessageUi(id = "summary-1", tools = listOf("read_file")),
        )
        val fixture = mountFixture {
            AgentAppTheme(
                appearance = AppearanceSettings(themeMode = AppearanceThemeMode.LIGHT),
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    AgentConversationMessages(
                        visibleMessages = messages,
                        scrollState = rememberLazyListState(),
                        isStreaming = true,
                        bottomInset = 0.dp,
                        keepBottomAnchored = true,
                        onBottomAnchorChanged = {},
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
        fixture.use {
            assertTrue(it.texts().contains("hello"))
            assertNotNull("work process must be shown while streaming", it.findTagged(AgentWorkProcessTestTag))
        }
    }

    @Test
    fun streamingTextIsShownWhileStreaming() {
        val messages = listOf(
            UserMessageUi(id = "user-1", content = "hello"),
            ToolActivityMessageUi(
                id = "tool-1",
                toolName = "run_command",
                status = ToolActivityStatusUi.Running,
                argumentsSummary = "SECRET_TOOL_ARGS",
            ),
            AgentMessageUi(id = "answer-1", content = "Partial reply", isStreaming = true, renderMarkdown = false),
        )
        val fixture = mountFixture {
            AgentAppTheme(
                appearance = AppearanceSettings(themeMode = AppearanceThemeMode.LIGHT),
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    AgentConversationMessages(
                        visibleMessages = messages,
                        scrollState = rememberLazyListState(),
                        isStreaming = true,
                        bottomInset = 0.dp,
                        keepBottomAnchored = true,
                        onBottomAnchorChanged = {},
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
        fixture.use {
            assertTrue(it.texts().contains("Partial reply"))
            assertNotNull(it.findTagged(AssistantContentTestTag))
        }
    }

    @Test
    fun historicalWorkProcessIsAlwaysShown() {
        val messages = listOf(
            UserMessageUi(id = "user-1", content = "question"),
            ThinkingMessageUi(id = "think-1", content = "SECRET_THINKING", isStreaming = false),
            ToolActivityMessageUi(
                id = "tool-1",
                toolName = "run_command",
                status = ToolActivityStatusUi.Success,
                argumentsSummary = "SECRET_TOOL_ARGS",
            ),
            AgentMessageUi(id = "answer-1", content = "Final answer", renderMarkdown = false),
        )
        val fixture = mountFixture {
            AgentAppTheme(
                appearance = AppearanceSettings(themeMode = AppearanceThemeMode.LIGHT),
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    AgentConversationMessages(
                        visibleMessages = messages,
                        scrollState = rememberLazyListState(),
                        isStreaming = false,
                        bottomInset = 0.dp,
                        keepBottomAnchored = true,
                        onBottomAnchorChanged = {},
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
        fixture.use {
            assertNotNull(it.findTagged(AgentWorkProcessTestTag))
            assertTrue(it.texts().contains("Final answer"))
            assertNotNull(it.findTagged(AssistantContentTestTag))
        }
    }

    @Test
    @Config(application = EtaApp::class, sdk = [36])
    fun appearanceScreenHasNoConversationDisplayGroup() {
        val fixture = mountFixture(width = 360.dp, height = 1200.dp) {
            AgentAppTheme(
                appearance = AppearanceSettings(themeMode = AppearanceThemeMode.LIGHT),
                provideGlassHost = true,
            ) {
                AppearanceSettingsScreen(onBack = {})
            }
        }
        fixture.use {
            val texts = it.texts()
            assertTrue(texts.any { text -> text.contains("Appearance") })
            assertFalse(texts.any { text -> text.contains("Conversation Display") })
            assertFalse(texts.any { text -> text.contains("Show Assistant Reply Bubble") })
            assertFalse(texts.any { text -> text.contains("Show Thinking Process") })
        }
    }

    @Test
    fun pureThinkingStreamingShowsWorkProcess() {
        val fixture = mountFixture {
            AgentAppTheme(
                appearance = AppearanceSettings(themeMode = AppearanceThemeMode.LIGHT),
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    AgentConversationMessages(
                        visibleMessages = listOf(
                            UserMessageUi(id = "user-1", content = "question"),
                            ThinkingMessageUi(id = "think-1", content = "SECRET_THINKING", isStreaming = true),
                        ),
                        scrollState = rememberLazyListState(),
                        isStreaming = true,
                        bottomInset = 0.dp,
                        keepBottomAnchored = true,
                        onBottomAnchorChanged = {},
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
        fixture.use {
            assertNotNull(it.findTagged(AgentWorkProcessTestTag))
        }
    }

    private fun mountFixture(
        width: Dp = 360.dp,
        height: Dp = 640.dp,
        content: @Composable () -> Unit,
    ): UiFixture {
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup().visible()
        val activity = controller.get()
        val frameClock = BroadcastFrameClock()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate + frameClock)
        val recomposer = Recomposer(scope.coroutineContext)
        scope.launch { recomposer.runRecomposeAndApplyChanges() }
        val composeView = ComposeView(activity).apply {
            setParentCompositionContext(recomposer)
            setContent {
                Box(
                    modifier = Modifier
                        .testTag(TestRootTestTag)
                        .requiredWidth(width)
                        .requiredHeight(height),
                ) {
                    content()
                }
            }
        }
        activity.setContentView(composeView)
        val fixture = UiFixture(controller, activity, recomposer, scope, frameClock)
        fixture.pumpFrames()
        return fixture
    }

    private inner class UiFixture(
        private val controller: org.robolectric.android.controller.ActivityController<ComponentActivity>,
        private val activity: ComponentActivity,
        private val recomposer: Recomposer,
        private val scope: CoroutineScope,
        private val frameClock: BroadcastFrameClock,
    ) : AutoCloseable {
        val context: Context get() = activity
        val density: Float get() = activity.resources.displayMetrics.density

        fun pumpFrames() {
            val looper = shadowOf(Looper.getMainLooper())
            repeat(8) {
                Snapshot.sendApplyNotifications()
                looper.idle()
                ShadowLooper.idleMainLooper(16, TimeUnit.MILLISECONDS)
                frameClock.sendFrame(SystemClock.uptimeMillis() * 1_000_000L)
                measureAndLayoutActivity(activity)
                looper.idle()
            }
        }

        fun pumpUntil(predicate: (UiFixture) -> Boolean) {
            val deadline = System.currentTimeMillis() + 2_000L
            while (System.currentTimeMillis() < deadline) {
                pumpFrames()
                if (predicate(this)) return
                Thread.sleep(16)
            }
            pumpFrames()
        }

        fun nodes(): List<SemanticsNode> = collectSemanticsNodes(activity.window.decorView)

        fun findTagged(tag: String): SemanticsNode? =
            nodes().firstOrNull { node -> node.config.getOrNull(SemanticsProperties.TestTag) == tag }

        fun allTagged(tag: String): List<SemanticsNode> =
            nodes().filter { node -> node.config.getOrNull(SemanticsProperties.TestTag) == tag }

        fun findByText(text: String): SemanticsNode? =
            nodes().firstOrNull { node ->
                node.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text == text }
            }

        fun findByContentDescription(description: String): SemanticsNode? =
            nodes().firstOrNull { node ->
                node.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty().any { it == description }
            }

        fun texts(): List<String> =
            nodes().flatMap { node ->
                node.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } +
                    node.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()
            }

        override fun close() {
            recomposer.cancel()
            scope.cancel()
            ShadowLooper.idleMainLooper(100, TimeUnit.MILLISECONDS)
            controller.pause().stop().destroy()
            ShadowLooper.idleMainLooper(100, TimeUnit.MILLISECONDS)
        }
    }

    private fun measureAndLayoutActivity(activity: ComponentActivity) {
        val decor = activity.window.decorView
        forceLayoutTree(decor)
        val widthSpec = View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY)
        val heightSpec = View.MeasureSpec.makeMeasureSpec(2400, View.MeasureSpec.EXACTLY)
        decor.measure(widthSpec, heightSpec)
        decor.layout(0, 0, 1080, 2400)
    }

    private fun forceLayoutTree(view: View) {
        view.forceLayout()
        if (view is ViewGroup) {
            for (index in 0 until view.childCount) forceLayoutTree(view.getChildAt(index))
        }
    }

    private fun collectSemanticsNodes(root: View): List<SemanticsNode> {
        val result = mutableListOf<SemanticsNode>()
        fun visitView(view: View) {
            if (view is AbstractComposeView) {
                val child = view.getChildAt(0)
                if (child != null) {
                    runCatching {
                        val ownerField = child.javaClass.getMethod("getSemanticsOwner")
                        val semanticsOwner = ownerField.invoke(child)
                        val rootNode = semanticsOwner.javaClass
                            .getMethod("getUnmergedRootSemanticsNode")
                            .invoke(semanticsOwner) as SemanticsNode
                        fun collect(node: SemanticsNode) {
                            result.add(node)
                            node.children.forEach(::collect)
                        }
                        collect(rootNode)
                    }
                }
            }
            if (view is ViewGroup) {
                for (index in 0 until view.childCount) visitView(view.getChildAt(index))
            }
        }
        visitView(root)
        return result
    }
}
