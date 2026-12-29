package io.github.qilaiwing.eta.ui.components.chat

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import io.github.qilaiwing.eta.agent.imagegen.ImageGenToolCatalog
import io.github.qilaiwing.eta.agent.manga.MangaToolCatalog
import io.github.qilaiwing.eta.agent.pixiv.PixivToolCatalog
import io.github.qilaiwing.eta.agent.spaces.SpaceToolCatalog
import io.github.qilaiwing.eta.agent.tasklist.AgentTaskListToolCatalog
import io.github.qilaiwing.eta.agent.userform.AskUserQuestionToolCatalog
import io.github.qilaiwing.eta.ui.coui.EtaPaletteEngine
import io.github.qilaiwing.eta.ui.model.AgentChatMessageUi
import io.github.qilaiwing.eta.ui.model.AgentMessageUi
import io.github.qilaiwing.eta.ui.model.SuggestionChipsMessageUi
import io.github.qilaiwing.eta.ui.model.SystemNoticeCode
import io.github.qilaiwing.eta.ui.model.SystemNoticeMessageUi
import io.github.qilaiwing.eta.ui.model.ThinkingMessageUi
import io.github.qilaiwing.eta.ui.model.ToolActivityMessageUi
import io.github.qilaiwing.eta.ui.model.ToolActivityStatusUi
import io.github.qilaiwing.eta.ui.model.ToolSummaryMessageUi
import io.github.qilaiwing.eta.ui.model.UserMessageUi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatDisplayFilterTest {
    private fun tool(
        id: String,
        name: String = "run_command",
        status: ToolActivityStatusUi = ToolActivityStatusUi.Running,
        command: String? = null,
    ) = ToolActivityMessageUi(
        id = id,
        toolName = name,
        status = status,
        argumentsSummary = "args-$id",
        command = command,
        resultSummary = "result-$id",
    )

    private val user = UserMessageUi(id = "user-1", content = "hello")
    private val thinking = ThinkingMessageUi(id = "think-1", content = "secret thinking", isStreaming = true)
    private val tool = tool("tool-1")
    private val toolSummary = ToolSummaryMessageUi(id = "summary-1", tools = listOf("read_file"))
    private val answer = AgentMessageUi(id = "answer-1", content = "final answer")

    @Test
    fun filterKeepsWorkProcessMessages() {
        val messages = listOf(user, thinking, tool, toolSummary, answer)
        assertEquals(messages, messages.filterForChatDisplay())
    }

    @Test
    fun filterOnlyDropsHiddenUserAndBlankAssistantMessages() {
        val messages = listOf<AgentChatMessageUi>(
            user,
            thinking,
            tool,
            tool("edit-tool", "edit_file", ToolActivityStatusUi.Success),
            tool("image-tool", ImageGenToolCatalog.TOOL_NAME, ToolActivityStatusUi.Success),
            tool("ask-tool", AskUserQuestionToolCatalog.TOOL_NAME, ToolActivityStatusUi.Success),
            tool("task-tool", AgentTaskListToolCatalog.TOOL_NAME, ToolActivityStatusUi.Success),
            toolSummary,
            SystemNoticeMessageUi(id = "notice-1", code = SystemNoticeCode.Stopped),
            SuggestionChipsMessageUi(id = "chips-1", prompts = listOf("next")),
            answer,
            AgentMessageUi(id = "blank-1", content = "", isStreaming = true),
            UserMessageUi(id = "hidden-user", content = "hidden", hiddenFromUi = true),
        )
        val filtered = messages.filterForChatDisplay()
        // 思考、工具、媒体结果卡、提问与任务清单全部保留；
        // 仅空正文助手消息与隐藏用户消息被过滤。
        assertEquals(
            listOf(
                "user-1",
                "think-1",
                "tool-1",
                "edit-tool",
                "image-tool",
                "ask-tool",
                "task-tool",
                "summary-1",
                "notice-1",
                "chips-1",
                "answer-1",
            ),
            filtered.map { it.id },
        )
        // 保留空正文时只多出 blank-1，隐藏用户消息仍被过滤。
        assertTrue(
            messages.filterForChatDisplay(dropBlankAssistant = false).any { it.id == "blank-1" },
        )
        assertFalse(
            messages.filterForChatDisplay(dropBlankAssistant = false).any { it.id == "hidden-user" },
        )
    }

    @Test
    fun standaloneResultToolsAreRecognizedInEveryStatus() {
        val mediaNames = listOf(
            ImageGenToolCatalog.TOOL_NAME,
            MangaToolCatalog.TOOL_NAME,
            PixivToolCatalog.TOOL_NAME,
        )
        for (name in mediaNames) {
            for (status in ToolActivityStatusUi.entries) {
                val message = tool("media-$name-$status", name, status)
                assertTrue("$name/$status must be standalone", message.isStandaloneResultTool())
            }
        }
        // 提问、任务清单、空间与普通过程工具不属于独立结果卡谓词。
        for (name in listOf(
            AskUserQuestionToolCatalog.TOOL_NAME,
            AgentTaskListToolCatalog.TOOL_NAME,
            SpaceToolCatalog.TOOL_NAME,
            "edit_file",
            "write_file",
            "run_command",
            "read_file",
        )) {
            val message = tool("process-$name", name, ToolActivityStatusUi.Success)
            assertFalse("$name must not be standalone", message.isStandaloneResultTool())
        }
    }

    @Test
    fun mediaPayloadIsNeverShownAsCommandBlock() {
        val payload = "{\"schema\":\"media_payload\",\"action\":\"search\"}"
        for (name in listOf(
            ImageGenToolCatalog.TOOL_NAME,
            MangaToolCatalog.TOOL_NAME,
            PixivToolCatalog.TOOL_NAME,
        )) {
            assertFalse(
                "$name payload must not render as command",
                tool("media-$name", name, ToolActivityStatusUi.Success, command = payload)
                    .shouldShowToolCommandBlock(),
            )
        }
        assertTrue(
            tool("cmd-1", "run_command", ToolActivityStatusUi.Success, command = "ls -la")
                .shouldShowToolCommandBlock(),
        )
        assertFalse(
            tool("cmd-2", "run_command", ToolActivityStatusUi.Success, command = "  ")
                .shouldShowToolCommandBlock(),
        )
        assertFalse(
            tool(
                "file-1",
                "edit_file",
                ToolActivityStatusUi.Success,
                command = "{\"schema\":\"eta_file_activity_v1\",\"tool\":\"edit_file\"}",
            ).shouldShowToolCommandBlock(),
        )
    }

    @Test
    fun spacePayloadIsNeverShownAsCommandBlock() {
        // 去卡片前持久化的空间 payload JSON 展开时不得当命令块展示。
        val payload =
            "{\"version\":1,\"action\":\"create\",\"spaceId\":\"space-1\",\"title\":\"Counter\"}"
        for (status in ToolActivityStatusUi.entries) {
            assertFalse(
                "space/$status payload must not render as command",
                tool("space-$status", SpaceToolCatalog.TOOL_NAME, status, command = payload)
                    .shouldShowToolCommandBlock(),
            )
        }
    }

    @Test
    fun userBubbleCornerTokensAndSharedPadding() {
        // 用户气泡靠右：小收角在右下角；助手无气泡，不再有镜像 token。
        assertEquals(22.dp, UserBubbleCorners.topStart)
        assertEquals(22.dp, UserBubbleCorners.topEnd)
        assertEquals(4.dp, UserBubbleCorners.bottomEnd)
        assertEquals(22.dp, UserBubbleCorners.bottomStart)
        assertEquals(14.dp, OverlayUserBubbleCorners.topStart)
        assertEquals(14.dp, OverlayUserBubbleCorners.topEnd)
        assertEquals(4.dp, OverlayUserBubbleCorners.bottomEnd)
        assertEquals(14.dp, OverlayUserBubbleCorners.bottomStart)

        assertEquals(UserBubbleShape, userBubbleShape(assistantOverlay = false))
        assertEquals(OverlayUserBubbleShape, userBubbleShape(assistantOverlay = true))
        assertEquals(
            RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp, bottomEnd = 4.dp, bottomStart = 22.dp),
            UserBubbleShape,
        )
        assertEquals(
            RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp, bottomEnd = 4.dp, bottomStart = 14.dp),
            OverlayUserBubbleShape,
        )

        // 内边距与上游一致：主界面 16x10.5，浮层 14x9。
        assertEquals(ChatBubblePaddingHorizontal, chatBubbleHorizontalPadding(assistantOverlay = false))
        assertEquals(ChatBubblePaddingVertical, chatBubbleVerticalPadding(assistantOverlay = false))
        assertEquals(OverlayChatBubblePaddingHorizontal, chatBubbleHorizontalPadding(assistantOverlay = true))
        assertEquals(OverlayChatBubblePaddingVertical, chatBubbleVerticalPadding(assistantOverlay = true))
        assertEquals(16.dp, chatBubbleHorizontalPadding(assistantOverlay = false))
        assertEquals(10.5.dp, chatBubbleVerticalPadding(assistantOverlay = false))
        assertEquals(14.dp, chatBubbleHorizontalPadding(assistantOverlay = true))
        assertEquals(9.dp, chatBubbleVerticalPadding(assistantOverlay = true))
    }

    @Test
    fun userBubblePaletteFollowsUpstreamColors() {
        val light = EtaPaletteEngine.EtaBaselineLight
        val dark = EtaPaletteEngine.EtaBaselineDark

        // 主界面：surfaceContainer 底 + onSurfaceContainer 文字，浅深一致口径。
        val userLight = userBubblePalette(light)
        assertEquals(light.surfaceContainer, userLight.container)
        assertEquals(light.onSurfaceContainer, userLight.content)
        val userDark = userBubblePalette(dark)
        assertEquals(dark.surfaceContainer, userDark.container)
        assertEquals(dark.onSurfaceContainer, userDark.content)

        // 浮层：固定灰底 + onSurface 文字。
        val overlayLight = userBubblePalette(light, assistantOverlay = true, isDark = false)
        assertEquals(Color(0xFFE5E7EA), overlayLight.container)
        assertEquals(light.onSurface, overlayLight.content)
        val overlayDark = userBubblePalette(dark, assistantOverlay = true, isDark = true)
        assertEquals(Color(0xFF37393D), overlayDark.container)
        assertEquals(dark.onSurface, overlayDark.content)
        assertEquals(Color(0xFFE5E7EA), overlayUserBubbleColor(isDark = false))
        assertEquals(Color(0xFF37393D), overlayUserBubbleColor(isDark = true))
    }

    @Test
    fun userBubbleWidthsKeepUpstreamCaps() {
        assertEquals(316.dp, chatBubbleTokenMaxWidth(assistantOverlay = false, wideScreen = false))
        assertEquals(520.dp, chatBubbleTokenMaxWidth(assistantOverlay = false, wideScreen = true))
        assertEquals(248.dp, chatBubbleTokenMaxWidth(assistantOverlay = true, wideScreen = false))
        assertEquals(248.dp, chatBubbleTokenMaxWidth(assistantOverlay = true, wideScreen = true))
    }
}
