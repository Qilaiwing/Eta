package io.github.qilaiwing.eta.ui.coui

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * COUI 迁移收尾守卫（对照 COUI-Kit 17.0.2 接入规范）：
 * - EtaButton 不得默认采样窗口源（BottomSheet 内自采样递归、Dialog 内双重模糊）；
 * - EtaBottomSheet 不得暴露 COUI 17.0.2 尚不支持的 placement 参数；
 * - BottomSheet 正文不得重复加 navigationBarsPadding（Sheet 自带底栏/IME 避让）；
 * - EtaSwitchItem 整行须拥有 Role.Switch 语义，尾部滑块只保留拖动；
 * - 设置分组/页脚走 COUI 原生 Group/Footer，密钥框与 COUI TextField title 形态同构；
 * - 交互卡片控件走 COUI 组件，不再 Canvas/BasicTextField 自绘；
 * - 页面骨架统一 IME 避让，摘要菜单/Tooltip 使用捕获锚点定位；
 * - 已删除的死代码与过渡组件不得回潮；
 * - 侧栏底栏圆钮与搜索胶囊同一底栏玻璃管线（EtaGlassIconButton/etaDockGlassSurface），尺寸单源；
 * - 会话顶栏模型胶囊与左右顶栏按钮同一管线（EtaTopBarCapsuleButton），不自建 backdrop/Secondary 材质；
 * - 模型切换两分支无遮罩、分组名左对齐、列表裁剪在滚动之外；
 * - 空状态无建议卡（与上游一致）。
 */
class CouiMigrationCompletionGuardTest {
    private fun mainSource(relativePath: String): String {
        val path = "src/main/kotlin/io/github/qilaiwing/eta/$relativePath"
        val file = listOf(File(path), File("app/$path")).firstOrNull { it.isFile }
            ?: error("Source not found: $path (cwd=${File(".").absolutePath})")
        return file.readText()
    }

    @Test
    fun etaButtonDoesNotSampleWindowBackdropByDefault() {
        val source = mainSource("ui/coui/EtaPrimitives.kt")
        assertFalse(
            "EtaButton must not fall back to the window backdrop in overlays",
            source.contains("rememberCouiWindowBackdrop"),
        )
    }

    @Test
    fun etaBottomSheetDoesNotExposeUnsupportedPlacement() {
        val source = mainSource("ui/coui/EtaOverlays.kt")
        val sheetSection = source.substringAfter("fun EtaBottomSheet(")
        assertFalse(
            "COUI 17.0.2 BottomSheet has no placement; EtaBottomSheet must not accept and drop it",
            sheetSection.contains("placement: CouiDialogPlacement"),
        )
    }

    @Test
    fun bottomSheetContentsDoNotRepeatNavigationBarsPadding() {
        val sheetFiles = listOf(
            "ui/components/AgentModelPicker.kt",
            "ui/components/chat/ContextCompactionSheet.kt",
            "ui/components/chat/FileActivityCard.kt",
            "ui/components/chat/MangaDetailSheet.kt",
            "ui/components/chat/MessageSourcesSheet.kt",
            "ui/components/chat/SubagentActivitySheet.kt",
            "ui/screens/projects/MoveToProjectSheet.kt",
            "ui/screens/projects/ProjectEditorSheet.kt",
            "ui/screens/providers/RemoteModelImportSheet.kt",
            "ui/screens/voice/SpeechAccountVoiceSheet.kt",
        )
        for (file in sheetFiles) {
            assertFalse(
                "$file is BottomSheet content and must not add navigationBarsPadding",
                mainSource(file).contains(".navigationBarsPadding()"),
            )
        }
    }

    @Test
    fun etaSwitchItemRowOwnsSwitchSemantics() {
        val source = mainSource("ui/coui/EtaSettingsComponents.kt")
        val switchItem = source.substringAfter("fun EtaSwitchItem(")
        assertTrue(
            "EtaSwitchItem row must be toggleable with Role.Switch",
            switchItem.contains("toggleable(checked, source, null, interactive, Role.Switch)"),
        )
        assertTrue(
            "EtaSwitchItem trailing switch must keep drag only (onCheckedChange = null)",
            switchItem.contains("onCheckedChange = null"),
        )
    }

    @Test
    fun settingsGroupAndFooterUseNativeCouiComponents() {
        val source = mainSource("ui/coui/EtaSettingsComponents.kt")
        val group = source.substringAfter("fun EtaSettingsGroup(").substringBefore("fun EtaTextFieldSurface(")
        assertTrue("EtaSettingsGroup must delegate to COUI Group", group.contains("Group("))
        assertFalse("EtaSettingsGroup must not hand-draw the card", group.contains("colors.card"))
        val footer = source.substringAfter("fun EtaFooter(").substringBefore("internal fun EtaCouiText(")
        assertTrue("EtaFooter must delegate to COUI Footer", footer.contains("Footer("))
    }

    @Test
    fun secureTextFieldMatchesCouiTextFieldTitleForm() {
        val source = mainSource("ui/components/SecureTextField.kt")
        assertTrue(source.contains("CouiTextFieldDefaults.titledContentPadding"))
        assertTrue(source.contains("BasicSecureTextField"))
        assertFalse("Floating label metrics must not return", source.contains("SecureLabelFloatingSp"))
    }

    @Test
    fun interactiveUiCardUsesCouiControls() {
        val source = mainSource("ui/markdown/rich/EtaInteractiveUiCard.kt")
        assertTrue(source.contains("EtaSlider("))
        assertTrue(source.contains("TextField("))
        assertFalse("Slider must not be hand-drawn on Canvas", source.contains("Canvas("))
        assertFalse("Text input must not use BasicTextField", source.contains("BasicTextField"))
    }

    @Test
    fun pageScaffoldsOwnImeInsets() {
        val source = mainSource("ui/components/ScaffoldPage.kt")
        assertTrue(source.contains("rememberCouiImeInsets()"))
        assertTrue(source.contains("windowInsetsPadding(imeInsets)"))
    }

    @Test
    fun summaryMenuAndTooltipUseCapturedAnchor() {
        val menu = mainSource("ui/coui/EtaMenu.kt")
        assertTrue(menu.contains("capturedAnchor = anchorBounds"))
        val tooltip = mainSource("ui/coui/EtaTooltip.kt")
        assertTrue(tooltip.contains("capturedAnchor = anchorBounds"))
        assertFalse("Tooltip must use COUI IME insets", tooltip.contains("WindowInsets.ime"))
    }

    @Test
    fun removedDeadComponentsStayRemoved() {
        val controls = mainSource("ui/coui/EtaControls.kt")
        assertFalse(controls.contains("fun EtaRadioButton("))
        assertFalse(controls.contains("fun EtaProgressBar("))
        for (removed in listOf(
            "ui/components/DialogActions.kt",
            "ui/components/ToolChip.kt",
            "ui/components/FeatureCard.kt",
        )) {
            val path = "src/main/kotlin/io/github/qilaiwing/eta/$removed"
            assertFalse(
                "$removed was removed as dead/transitional code",
                File(path).isFile || File("app/$path").isFile,
            )
        }
    }

    @Test
    fun topBarModelHeaderKeepsOriginalSubtitleAndOnlyCouiPopupAndNewConversationPill() {
        val source = mainSource("ui/components/AgentModelPicker.kt")
        // 有标题/角色态恢复原版模型副行，不回潮小胶囊与档位短标签。
        assertTrue(source.contains("private fun ModelSubtitleRow("))
        assertFalse("titled/character header must not return to the pill chip", source.contains("ModelPillChip"))
        assertFalse(
            "reasoning effort short label must not return to the top bar",
            source.contains("reasoningEffortShortLabelRes"),
        )
        // 选择浮层保持 COUI 菜单规格；新对话模型胶囊与左右顶栏按钮同一管线
        // （EtaTopBarCapsuleButton 胶囊变体），不回潮自建 backdrop 源 + 次级配色，
        // 否则浅色下胶囊底色与两侧顶栏按钮不一致。
        assertTrue("model picker popup must keep COUI menu shape", source.contains("CouiMenuDefaults.shape"))
        val pill = source.substringAfter("private fun NewConversationModelPill(")
            .substringBefore("private fun ModelSubtitleRow(")
        assertTrue(
            "new conversation pill must use the top bar capsule button pipeline",
            pill.contains("EtaTopBarCapsuleButton("),
        )
        assertFalse(
            "new conversation pill must not return to secondary button colors",
            source.contains("CouiButtonDefaults.secondaryColors"),
        )
        assertFalse(
            "new conversation pill must not build its own backdrop source",
            source.contains("rememberCouiBackdrop"),
        )
        val topBarButtons = mainSource("ui/components/TopBarButtons.kt")
        val capsuleButton = topBarButtons.substringAfter("internal fun EtaTopBarCapsuleButton(")
            .substringBefore("fun TopBarBackButton(")
        assertTrue(
            "capsule button must delegate to the shared top bar button text variant",
            capsuleButton.contains("text = true"),
        )
    }

    @Test
    fun paneDockButtonsShareGlassPanelPipelineWithSearchCapsule() {
        val chrome = mainSource("ui/components/pane/ConversationPaneChrome.kt")
        assertTrue(
            "dock button size must derive from the dock height (single source)",
            chrome.contains("val DockButtonSize = BottomDockHeight"),
        )
        val dockButton = chrome.substringAfter("private fun PaneDockCircleButton(")
        assertTrue(
            "dock circle buttons must use the glass panel pipeline, not COUI Button",
            dockButton.contains("EtaGlassIconButton(") && !dockButton.contains("EtaIconButton("),
        )
        val glassButton = mainSource("ui/coui/EtaGlassIconButton.kt")
        assertTrue(
            "EtaGlassIconButton must render through the shared dock glass surface",
            glassButton.contains("etaDockGlassSurface("),
        )
        assertTrue(
            "search capsule must share the dock glass surface with the circle buttons",
            chrome.contains(".etaDockGlassSurface("),
        )
        val glassPanel = mainSource("ui/coui/EtaGlassPanel.kt")
        val dockSurface = glassPanel.substringAfter("fun Modifier.etaDockGlassSurface(")
        assertTrue(
            "dock glass surface must stay on the etaGlassPanelSurface pipeline",
            dockSurface.contains("etaGlassPanelSurface("),
        )
    }

    @Test
    fun modelPickerHasNoScrimLeftAlignedGroupsAndClippedLists() {
        val picker = mainSource("ui/components/AgentModelPicker.kt")
        assertTrue("sheet branch must drop the dim", picker.contains("dimAmount = 0f"))
        assertTrue("popup branch must pin scrimAlpha to zero", picker.contains("scrimAlpha = 0f"))
        // 入场无回弹：不用 COUI scale-visibility 弹簧（bounce 0.35 即点开弹动）。
        assertFalse("model popup must not use bouncy scale visibility", picker.contains("couiScaleVisibility"))
        assertTrue("model popup enter must be a no-bounce tween", picker.contains("FastOutSlowInEasing"))
        // 弹窗表面显式接入轮廓光开关（Eta 自绘 Popup，非 COUI Menu 组件）。
        val glassPanel = mainSource("ui/coui/EtaGlassPanel.kt")
        val popupSurface = glassPanel.substringAfter("fun Modifier.etaPopupGlassSurface(")
        assertTrue(
            "popup surface must read the contour glow switch explicitly",
            popupSurface.contains("contourGlowEnabled: Boolean = LocalCouiContourGlowEnabled.current"),
        )
        assertTrue(
            "popup surface must pass contour glow through to the glass panel",
            popupSurface.contains("contourGlowEnabled = contourGlowEnabled"),
        )
        val label = picker.substringAfter("private fun ModelProviderLabel(")
            .substringBefore("private fun ModelPickerOptionRow(")
        assertTrue("provider label must be start aligned", label.contains("TextAlign.Start"))
        assertFalse("provider label must not be centered", label.contains("TextAlign.Center"))
        // 浮层分支：clipToBounds 必须在 couiVerticalScroll 之前（裁剪在滚动之外）。
        val popupContent = picker.substringAfter("private fun ModelPickerPopupContent(")
        val clipIndex = popupContent.indexOf(".clipToBounds()")
        val scrollIndex = popupContent.indexOf(".couiVerticalScroll(")
        assertTrue(
            "popup list clip must sit outside the scroll modifier",
            clipIndex >= 0 && scrollIndex > clipIndex,
        )
        // Sheet 分支：LazyColumn 修饰链含 clipToBounds。
        val sheetContent = picker.substringAfter("internal fun ModelPickerSheetContent(")
            .substringBefore("private class PendingModelSelection")
        assertTrue("sheet list must clip to bounds", sheetContent.contains(".clipToBounds()"))
        // EtaBottomSheet 两重载都暴露 dimAmount 且默认 null（其余调用不变）。
        val overlays = mainSource("ui/coui/EtaOverlays.kt")
        assertTrue(
            "both EtaBottomSheet overloads must accept dimAmount",
            overlays.split("dimAmount: Float? = null").size - 1 == 2,
        )
    }

    @Test
    fun aboveCapsuleSharesTopBarMaterialWithControllableContourGlow() {
        val glassPanel = mainSource("ui/coui/EtaGlassPanel.kt")
        val inputSurface = glassPanel.substringAfter("fun Modifier.etaInputGlassPanelSurface(")
            .substringBefore("fun Modifier.etaDockGlassSurface(")
        // 胶囊材质与顶栏 TopAppBarButton 同源；轮廓光由外观开关经
        // LocalCouiContourGlowEnabled 控制，toolbarStyle 内部读 Local。
        assertTrue(
            "capsule material must come from top bar toolbar style",
            inputSurface.contains("CouiTopAppBarButtonDefaults.style(dark = dark)"),
        )
        assertTrue(
            "capsule contour glow must follow the appearance switch",
            inputSurface.contains("contourGlowEnabled = toolbarStyle.contourGlowEnabled"),
        )
        // 条纹修复：材质 extension 扩采样区，避免 blur 在 patch 边界 MIRROR 镜像。
        assertTrue(
            "capsule material must expand sampling patch via extension",
            inputSurface.contains("extension = (4f * density + 0.5f).toInt()"),
        )
        // 上一版弹窗玻璃材质已还原，不再保留 etaPopupGlassPanelSurface。
        assertFalse(glassPanel.contains("etaPopupGlassPanelSurface"))
    }

    @Test
    fun inputBarAttachConstantContextRingFixedStopRedWithoutDisc() {
        val inputBar = mainSource("ui/components/chat/AgentChatInputBar.kt")
        // 附件恒定：上下文圆环永不借左侧附件位。
        assertFalse("context ring must never take the leading slot", inputBar.contains("contextAsLeading"))
        assertFalse(inputBar.contains("ChatInputLeadingOverlay.ContextRing"))
        // 流式打字插话时圆环留 trailing 原位，停止走自绘第四槽。
        assertTrue(inputBar.contains("showExtraStopSlot"))
        assertTrue(inputBar.contains("chat_input_extra_stop_slot"))
        // 停止只留红色图标，无圆形底盘/遮罩。
        assertTrue(
            "stop icon must be error tinted in all three slots",
            inputBar.split("tint = EtaTheme.colors.error").size - 1 == 3,
        )
        assertFalse("stop must not draw a resting disc", inputBar.contains("restingBackgroundColor"))
        // 发送出现不带动界面：右侧槽位宽度预留 + 布局让位恒定，
        // 槽位图标只做 demo 同款淡入缩放（固定尺寸、无 SizeTransform）。
        assertTrue(inputBar.contains("reserveTrailingSlot"))
        assertTrue(inputBar.contains("layoutPrimaryPresence = 1f"))
        val couiInput = mainSource("ui/components/chat/AgentChatCouiInput.kt")
        assertTrue(
            "slot transition must keep a fixed slot size like COUI MessageInputBar",
            couiInput.contains("sizeTransform = null"),
        )
    }

    @Test
    fun popupsAndSheetHaveNoWindowDimOrBlurBehind() {
        // Popup 类浮层（模型/菜单/tooltip/上下文统计卡）钉死无遮罩/无窗口模糊。
        for (path in listOf(
            "ui/components/AgentModelPicker.kt",
            "ui/coui/EtaMenu.kt",
            "ui/coui/EtaTooltip.kt",
            "ui/components/chat/ChatStatsPopover.kt",
        )) {
            val source = mainSource(path)
            assertTrue("$path must pin scrimAlpha to zero", source.contains("scrimAlpha = 0f"))
            assertTrue("$path must pin blurBehindRadius to zero", source.contains("blurBehindRadius = 0"))
        }
        // Sheet 分支：pre-draw 守卫每帧清除窗口 dim/blurBehind（只清一次会被
        // Compose Dialog 重应用窗口参数覆盖，上一版 SideEffect 重申已证无效）。
        val overlays = mainSource("ui/coui/EtaOverlays.kt")
        assertTrue(overlays.contains("EtaSheetWindowDimGuard"))
        assertTrue(overlays.contains("addOnPreDrawListener"))
        assertTrue(overlays.contains("FLAG_DIM_BEHIND"))
        assertTrue(overlays.contains("FLAG_BLUR_BEHIND"))
        assertTrue(overlays.contains("setBackgroundBlurRadius(0)"))
        // Sheet 材质还原 13c5c7c 的 Dialog 规格，不再保留 Sheet 材质分支。
        assertFalse(overlays.contains("etaSheetMaterialFor"))
        assertTrue(overlays.contains("rememberEtaDialogMaterial(backdrop)"))
        // 上下文弹窗锚定圆环上方（位置修正保留，样式还原）。
        val stats = mainSource("ui/components/chat/ChatStatsPopover.kt")
        assertTrue(stats.contains("capturedAnchor"))
        assertTrue(stats.contains("EtaAnchoredPopupPositionProvider"))
        assertTrue(stats.contains("shape = CouiShape(18.dp)"))
        assertFalse(stats.contains("etaPopupGlassPanelSurface"))
    }

    @Test
    fun emptyChatHasNoSuggestionCards() {
        // 建议卡（新会话四快捷功能）已按上游删除，空状态仅保留 Logo/问候与 QuietDesk 留笺。
        val body = mainSource("ui/components/chat/AgentChatBody.kt")
        assertFalse("suggestion card must stay deleted", body.contains("SuggestionCard"))
        assertFalse("suggestion item must stay deleted", body.contains("SuggestionItem"))
        assertFalse("empty suggestions flag must stay deleted", body.contains("showEmptySuggestions"))
    }

}
