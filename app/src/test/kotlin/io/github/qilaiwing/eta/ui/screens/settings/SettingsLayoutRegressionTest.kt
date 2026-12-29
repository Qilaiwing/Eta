package io.github.qilaiwing.eta.ui.screens.settings

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import io.github.qilaiwing.eta.EtaApp
import io.github.qilaiwing.eta.R
import io.github.qilaiwing.eta.data.model.AnthropicProviderSetting
import io.github.qilaiwing.eta.data.model.AppearanceSettings
import io.github.qilaiwing.eta.data.model.OpenAiCompatibleProviderSetting
import io.github.qilaiwing.eta.ui.app.AgentAppTheme
import io.github.qilaiwing.eta.ui.components.SettingsSearchField
import io.github.qilaiwing.eta.ui.coui.ComposeTestHarness
import io.github.qilaiwing.eta.ui.coui.EtaItemSummary
import io.github.qilaiwing.eta.data.mind.MindVolume
import io.github.qilaiwing.eta.ui.model.AgentMemoryUiState
import io.github.qilaiwing.eta.ui.model.MindVolumeUiState
import io.github.qilaiwing.eta.ui.screens.memory.AgentMemoryScreen
import io.github.qilaiwing.eta.ui.screens.providers.filterProviders
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode

/**
 * 设置页布局回归：
 * - 独立搜索框使用 COUI 卡片表面，具备可见高度、可输入与稳定无障碍描述；
 * - 模型提供商搜索过滤逻辑保持名称/本地化名称/Base URL/协议匹配；
 * - Mind Studio 三卷页签、原文文档卡与保存/放弃栏保持明确间距且互不重叠；
 * - COUI 摘要文本按可用宽度换行，不再因 `softWrap = false` 溢出相邻控件。
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = EtaApp::class, sdk = [36])
@LooperMode(LooperMode.Mode.PAUSED)
class SettingsLayoutRegressionTest {

    private fun ComposeTestHarness.textNode(text: String): SemanticsNode? =
        allNodes.firstOrNull { node ->
            node.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text == text }
        }

    private fun ComposeTestHarness.textNodeContaining(part: String): SemanticsNode? =
        allNodes.firstOrNull { node ->
            node.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text.contains(part) }
        }

    @Test
    fun settingsSearchFieldUsesCouiSearchBarFallbackExpandEditClearAndCancel() {
        ComposeTestHarness().use { h ->
            var query by mutableStateOf("")
            h.setContent {
                AgentAppTheme(appearance = AppearanceSettings(), provideGlassHost = true) {
                    Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                        SettingsSearchField(
                            label = "Search providers",
                            value = query,
                            onChange = { query = it },
                        )
                    }
                }
            }
            h.pump()
            val density = h.activity.resources.displayMetrics.density
            val searchRoot = h.allNodes.firstOrNull { node ->
                node.config.getOrNull(SemanticsProperties.TestTag) == "eta_search_bar"
            } ?: error("未找到 COUI SearchBar 降级容器语义节点：${h.allTexts}")
            val rootBounds = searchRoot.boundsInRoot
            assertTrue("搜索栏宽度应大于 0：$rootBounds", rootBounds.width > 0f)
            assertTrue(
                "搜索栏高度应保持 COUI 52dp 行高：${rootBounds.height}px @ ${density}x",
                rootBounds.height >= 50f * density,
            )

            // 收起态：点击胶囊展开（COUI SearchBar 语义：点击收起态胶囊触发 onExpandedChange(true)）
            val collapsed = h.allNodes.firstOrNull { node ->
                node.config.contains(SemanticsActions.OnClick) &&
                    node.config.getOrNull(SemanticsProperties.ContentDescription)
                        .orEmpty().any { it == "Search providers" }
            } ?: error("未找到收起态搜索胶囊：${h.allTexts}")
            assertTrue(h.onClick(collapsed))
            h.pump()

            val editable = h.allNodes.firstOrNull { node ->
                node.config.contains(SemanticsActions.SetText) &&
                    node.config.getOrNull(SemanticsProperties.ContentDescription)
                        .orEmpty().any { it == "Search providers" }
            } ?: error("未找到展开后的搜索输入框语义节点：${h.allTexts}")
            val editableBounds = editable.boundsInRoot
            assertTrue(
                "展开后输入框应保持可读的单行高度：${editableBounds.height}px @ ${density}x",
                editableBounds.height >= 30f * density,
            )
            val invoked = editable.config[SemanticsActions.SetText].action?.invoke(AnnotatedString("OpenAI"))
            assertEquals(true, invoked)
            h.pump()
            assertEquals("OpenAI", query)

            // 清除按钮清空查询但保持展开
            val clearDescription = h.activity.getString(R.string.page_clear_84fcd7)
            val clearNode = h.allNodes.firstOrNull { node ->
                node.config.contains(SemanticsActions.OnClick) &&
                    node.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty().contains(clearDescription)
            } ?: error("未找到搜索清除按钮：$clearDescription / ${h.allTexts}")
            assertTrue(h.onClick(clearNode))
            h.pump()
            assertEquals("", query)
            assertTrue(
                "清除后应保持展开可继续输入",
                h.allNodes.any { it.config.contains(SemanticsActions.SetText) },
            )

            // 输入后点击取消：COUI 语义收起并清空 query
            val editableAgain = h.allNodes.firstOrNull { it.config.contains(SemanticsActions.SetText) }
                ?: error("清除后未找到输入框")
            editableAgain.config[SemanticsActions.SetText].action?.invoke(AnnotatedString("Anthropic"))
            h.pump()
            assertEquals("Anthropic", query)
            val cancelText = h.activity.getString(R.string.action_cancel)
            val cancelNode = h.allNodes.firstOrNull { node ->
                node.config.contains(SemanticsActions.OnClick) &&
                    node.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text == cancelText }
            } ?: error("未找到取消按钮：$cancelText / ${h.allTexts}")
            assertTrue(h.onClick(cancelNode))
            h.pump()
            assertEquals("", query)
            assertTrue(
                "取消后应回到收起态",
                h.allNodes.none { it.config.contains(SemanticsActions.SetText) } &&
                    h.allNodes.any { node ->
                        node.config.contains(SemanticsActions.OnClick) &&
                            node.config.getOrNull(SemanticsProperties.ContentDescription)
                                .orEmpty().any { it == "Search providers" }
                    },
            )
        }
    }

    @Test
    fun searchBarBackendUsesCouiOnDeviceAndFallbackUnderRobolectric() {
        assertEquals(
            io.github.qilaiwing.eta.ui.coui.EtaSearchBarBackend.Fallback,
            io.github.qilaiwing.eta.ui.coui.etaSearchBarBackend(robolectric = true, rendererAvailable = true),
        )
        assertEquals(
            io.github.qilaiwing.eta.ui.coui.EtaSearchBarBackend.Coui,
            io.github.qilaiwing.eta.ui.coui.etaSearchBarBackend(robolectric = false, rendererAvailable = true),
        )
        assertEquals(
            io.github.qilaiwing.eta.ui.coui.EtaSearchBarBackend.Fallback,
            io.github.qilaiwing.eta.ui.coui.etaSearchBarBackend(robolectric = false, rendererAvailable = false),
        )
    }

    @Test
    fun providerFilterMatchesNameLocalizedNameUrlProtocolAndBlankQuery() {
        val openAi = OpenAiCompatibleProviderSetting(
            id = "openai",
            name = "OpenAI",
            baseUrl = "https://api.openai.com/v1",
        )
        val anthropic = AnthropicProviderSetting(
            id = "anthropic",
            name = "Anthropic",
            baseUrl = "https://api.anthropic.com",
        )
        val providers = listOf(openAi, anthropic)
        assertEquals(providers, filterProviders(providers, "   ", emptyMap()))
        assertEquals(listOf(openAi), filterProviders(providers, "openai", emptyMap()))
        assertEquals(listOf(anthropic), filterProviders(providers, "Anthropic", emptyMap()))
        assertEquals(listOf(openAi), filterProviders(providers, "api.openai.com", emptyMap()))
        assertEquals(listOf(openAi), filterProviders(providers, "开放", mapOf("openai" to "开放AI")))
        assertTrue(filterProviders(providers, "no-such-provider", emptyMap()).isEmpty())
    }

    @Test
    fun mindStudioRawDocumentCardAndSaveBarHaveSpacingWithoutOverlap() {
        ComposeTestHarness().use { h ->
            val state = AgentMemoryUiState(
                isLoading = false,
                enabled = true,
                activeVolume = MindVolume.MEMORY,
                isRawMarkdownMode = true,
                volumes = mapOf(
                    MindVolume.MEMORY to MindVolumeUiState(
                        volume = MindVolume.MEMORY,
                        savedContent = "# Memory",
                        draft = "# Memory\n\nUnsaved edit",
                        draftBytes = 24,
                    ),
                ),
            )
            h.setContent {
                AgentAppTheme(appearance = AppearanceSettings(), provideGlassHost = true) {
                    AgentMemoryScreen(state = state, onAction = {})
                }
            }
            h.pump(frames = 8)
            val focusTab = h.textNode(h.activity.getString(R.string.mind_tab_focus))
                ?: error("未找到跟进页签节点：${h.allTexts}")
            val memoryTab = h.textNode(h.activity.getString(R.string.mind_tab_memory))
                ?: error("未找到记忆页签节点：${h.allTexts}")
            val rapportTab = h.textNode(h.activity.getString(R.string.mind_tab_rapport))
                ?: error("未找到偏好页签节点：${h.allTexts}")
            assertTrue(
                "三卷页签应横向排列且互不重叠：focus=${focusTab.boundsInRoot}, " +
                    "memory=${memoryTab.boundsInRoot}, rapport=${rapportTab.boundsInRoot}",
                focusTab.boundsInRoot.right <= memoryTab.boundsInRoot.left + 1f &&
                    memoryTab.boundsInRoot.right <= rapportTab.boundsInRoot.left + 1f,
            )

            val documentTitle = h.textNode("MEMORY.md")
                ?: error("未找到 MEMORY.md 标题节点：${h.allTexts}")
            assertTrue(
                "原文文档卡应位于页签下方：tab=${memoryTab.boundsInRoot}, document=${documentTitle.boundsInRoot}",
                documentTitle.boundsInRoot.top >= memoryTab.boundsInRoot.bottom,
            )

            val unsaved = h.textNode(h.activity.getString(R.string.memory_unsaved_changes))
            val discard = h.textNode(h.activity.getString(R.string.memory_discard))
            val save = h.textNode(h.activity.getString(R.string.memory_save))
            assertNotNull("存在未保存变更时应显示提示", unsaved)
            assertNotNull("存在未保存变更时应显示放弃按钮", discard)
            assertNotNull("存在未保存变更时应显示保存按钮", save)
            val screenHeight = h.activity.window.decorView.height.toFloat()
            assertTrue(
                "保存/放弃栏应位于文档卡下方且互不重叠：" +
                    "document=${documentTitle.boundsInRoot}, unsaved=${unsaved!!.boundsInRoot}, " +
                    "discard=${discard!!.boundsInRoot}, save=${save!!.boundsInRoot}",
                save.boundsInRoot.top >= documentTitle.boundsInRoot.bottom &&
                    unsaved.boundsInRoot.right <= discard.boundsInRoot.left + 1f &&
                    discard.boundsInRoot.right <= save.boundsInRoot.left + 1f &&
                    save.boundsInRoot.bottom <= screenHeight,
            )
        }
    }

    @Test
    fun etaSettingsGroupLongFooterWrapsWithinScreen() {
        ComposeTestHarness().use { h ->
            val longFooter = "这是一段很长的分组说明文字，用于确认设置分组页脚在窄屏与宽屏下都会按可用宽度换行，而不会超出屏幕边界。".repeat(3)
            h.setContent {
                AgentAppTheme(appearance = AppearanceSettings(), provideGlassHost = true) {
                    androidx.compose.foundation.layout.Column {
                        io.github.qilaiwing.eta.ui.coui.EtaSettingsGroup(
                            title = "Long group",
                            footer = longFooter,
                        ) {
                            io.github.qilaiwing.eta.ui.coui.EtaInfoItem(title = "Row", summary = "Summary")
                        }
                    }
                }
            }
            h.pump()
            val density = h.activity.resources.displayMetrics.density
            val screenWidth = h.activity.window.decorView.width.toFloat()
            val node = h.textNodeContaining("这是一段很长的分组说明文字")
                ?: error("未找到分组页脚节点：${h.allTexts}")
            val bounds = node.boundsInRoot
            assertTrue(
                "分组页脚不能超出屏幕宽度：right=${bounds.right}, screen=$screenWidth",
                bounds.right <= screenWidth + 1f && bounds.left >= 0f,
            )
            assertTrue(
                "长分组页脚应换行为多行：height=${bounds.height}px",
                bounds.height > 30f * density,
            )
        }
    }

    @Test
    fun etaItemSummaryWrapsLongTextWithinAvailableWidth() {
        ComposeTestHarness().use { h ->
            val longText = "很长的设置摘要文本需要在卡片宽度内自动换行而不是越过布局边界覆盖尾部控件 ".repeat(4)
            h.setContent {
                AgentAppTheme(appearance = AppearanceSettings(), provideGlassHost = true) {
                    Box(modifier = Modifier.width(220.dp).padding(16.dp)) {
                        EtaItemSummary(text = longText)
                    }
                }
            }
            h.pump()
            val density = h.activity.resources.displayMetrics.density
            val node = h.textNodeContaining("很长的设置摘要文本")
                ?: error("未找到摘要文本节点：${h.allTexts}")
            val bounds = node.boundsInRoot
            assertTrue(
                "摘要文本宽度不能超过容器可用宽度：${bounds.width}px > 220dp",
                bounds.width <= 220f * density + 1f,
            )
            assertTrue(
                "长摘要应换行为多行：height=${bounds.height}px",
                bounds.height > 30f * density,
            )
        }
    }
}
