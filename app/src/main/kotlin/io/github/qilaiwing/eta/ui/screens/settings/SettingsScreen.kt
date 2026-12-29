package io.github.qilaiwing.eta.ui.screens.settings

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.provider.Settings
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import io.github.qilaiwing.eta.BuildConfig
import io.github.qilaiwing.eta.EtaApp
import io.github.qilaiwing.eta.R
import io.github.qilaiwing.eta.agent.accessibility.AccessibilityProtectionClient
import io.github.qilaiwing.eta.agent.accessibility.AgentAccessibilityService
import io.github.qilaiwing.eta.agent.device.RootAccess
import io.github.qilaiwing.eta.agent.inspect.AppInspectConfig
import io.github.qilaiwing.eta.agent.inspect.AppInspectPreferences
import io.github.qilaiwing.eta.agent.inspect.AppInspectTier
import io.github.qilaiwing.eta.agent.virtualdisplay.VirtualDisplayPresentationMode
import io.github.qilaiwing.eta.agent.voice.AssistantControlClient
import io.github.qilaiwing.eta.agent.voice.AssistantRoleHelper
import io.github.qilaiwing.eta.config.PowerAssistantTarget
import io.github.qilaiwing.eta.config.Prefs
import io.github.qilaiwing.eta.data.datastore.SettingsDataStore
import io.github.qilaiwing.eta.data.mind.MindMarkdownStructuredCodec
import io.github.qilaiwing.eta.data.mind.MindSettings
import io.github.qilaiwing.eta.data.mind.MindVaultRepository
import io.github.qilaiwing.eta.data.mind.MindVolume
import io.github.qilaiwing.eta.data.model.ReasoningEffort
import io.github.qilaiwing.eta.data.model.StartupConversationMode
import io.github.qilaiwing.eta.data.model.enabledModel
import io.github.qilaiwing.eta.data.provider.BuiltinProviders
import io.github.qilaiwing.eta.data.repository.ProviderRepository
import io.github.qilaiwing.eta.data.repository.RuntimeConfigRepository
import io.github.qilaiwing.eta.ui.state.EnhancementSettingsHistory
import io.github.qilaiwing.eta.ui.components.LanguagePreference
import io.github.qilaiwing.eta.ui.components.ScaffoldPage
import io.github.qilaiwing.eta.ui.coui.EtaDivider
import io.github.qilaiwing.eta.ui.coui.EtaDropdownItem
import io.github.qilaiwing.eta.ui.coui.EtaDropdownPreference
import io.github.qilaiwing.eta.ui.coui.EtaIconCategory
import io.github.qilaiwing.eta.ui.coui.EtaIconSizes
import io.github.qilaiwing.eta.ui.coui.EtaIcons
import io.github.qilaiwing.eta.ui.coui.EtaNavItem
import io.github.qilaiwing.eta.ui.coui.EtaSettingsGroup
import io.github.qilaiwing.eta.ui.coui.EtaSwitchItem
import io.github.qilaiwing.eta.ui.coui.EtaTheme
import io.github.qilaiwing.eta.ui.model.AgentModelPickerProjector
import io.github.qilaiwing.eta.ui.navigation.AppRoute
import io.github.qilaiwing.eta.ui.screens.extensions.ExtensionHubActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.runtime.setValue

private data class SettingsSystemStatus(
    val accessibilityGranted: Boolean = false,
    val accessibilityProtectionEnabled: Boolean = false,
    val activeFocusCount: Int = 0,
)

@Volatile
private var cachedSettingsSystemStatus: SettingsSystemStatus? = null

@Volatile
private var cachedSettingsSystemStatusAtMillis: Long = 0L

// 返回设置页时条目会重新组合：Mind/记忆开关先用上次值作初始值，
// 避免 DataStore 首帧回填（默认开/关翻转）触发整页二次重组。
@Volatile
private var cachedMindSettings: MindSettings? = null

@Volatile
private var cachedMemoryEnabled: Boolean? = null

/**
 * 模块配置界面。
 *
 * 开关默认值由 [Prefs.Keys.BOOLEAN_DEFAULTS] 统一定义。Eta Runtime 自己消费的开关写入
 * App 本地配置；仅 Hook 消费的开关通过 RemotePreferences 提交到 LSPosed。
 */
@Composable
internal fun SettingsScreen(
    context: Context,
    onNavigate: (AppRoute) -> Unit,
    onBack: () -> Unit,
    selectedRoute: AppRoute? = null,
) {
    SettingsPageContent(
        context = context,
        selectedRoute = selectedRoute,
        onNavigate = onNavigate,
        onBack = onBack,
    )
}

@Composable
private fun SettingsPageContent(
    context: Context,
    selectedRoute: AppRoute?,
    onNavigate: (AppRoute) -> Unit,
    onBack: () -> Unit,
) {
    val coroutineScope = rememberCoroutineScope()
    val enhancementHistory = remember(context.applicationContext) { EnhancementSettingsHistory(context) }
    var hasConnectedFramework by remember { mutableStateOf(enhancementHistory.hasConnected) }

    // 无障碍状态走异步查询，避免首帧进入设置页时在主线程触发同步 Binder IPC。
    var systemStatus by remember {
        mutableStateOf(cachedSettingsSystemStatus ?: SettingsSystemStatus())
    }
    val accessibilityGranted = systemStatus.accessibilityGranted
    val accessibilityProtectionEnabled = systemStatus.accessibilityProtectionEnabled
    var accessibilityProtectionPending by remember { mutableStateOf(false) }

    // Provider / Model 选中状态展示
    val initialProviders = remember { ProviderRepository.cachedProviders() }
    val initialProviderId = remember { RuntimeConfigRepository.cachedSelectedProviderId() }
    val initialModelId = remember { RuntimeConfigRepository.cachedSelectedModelId() }
    val initialStartupMode = remember {
        RuntimeConfigRepository.cachedStartupConversationMode()
            ?: StartupConversationMode.NEW_CONVERSATION
    }
    val providers by ProviderRepository.providersFlow().collectAsStateWithLifecycle(initialValue = initialProviders)
    val selectedProviderId by RuntimeConfigRepository.selectedProviderIdFlow()
        .collectAsStateWithLifecycle(initialValue = initialProviderId)
    val selectedModelId by RuntimeConfigRepository.selectedModelIdFlow()
        .collectAsStateWithLifecycle(initialValue = initialModelId)
    val startupConversationMode by RuntimeConfigRepository.startupConversationModeFlow()
        .collectAsStateWithLifecycle(initialValue = initialStartupMode)
    remember(context.applicationContext) {
        SettingsDataStore.init(context.applicationContext)
        true
    }
    val mindSettings by SettingsDataStore.mindSettingsFlow()
        .collectAsStateWithLifecycle(initialValue = cachedMindSettings ?: MindSettings())
    val memoryEnabled by SettingsDataStore.memoryEnabledFlow()
        .collectAsStateWithLifecycle(initialValue = cachedMemoryEnabled ?: true)
    LaunchedEffect(mindSettings) { cachedMindSettings = mindSettings }
    LaunchedEffect(memoryEnabled) { cachedMemoryEnabled = memoryEnabled }
    val mindEntryBadge: String? = when {
        !mindSettings.enabled && !memoryEnabled ->
            stringResource(R.string.mind_settings_summary_disabled)
        mindSettings.enabled && systemStatus.activeFocusCount > 0 ->
            stringResource(R.string.mind_settings_badge_tracking, systemStatus.activeFocusCount)
        else -> null
    }
    val startupConversationModes = StartupConversationMode.entries
    val startupConversationItems = listOf(
        stringResource(R.string.settings_startup_conversation_new),
        stringResource(R.string.settings_startup_conversation_resume),
    )
    val onStartupConversationModeSelect: (Int) -> Unit = { index ->
        startupConversationModes.getOrNull(index)?.let { mode ->
            coroutineScope.launch {
                RuntimeConfigRepository.setStartupConversationMode(mode)
            }
        }
    }
    val selectedProvider = remember(providers, selectedProviderId) {
        providers.find { it.id == selectedProviderId }
    }
    val selectedModel = remember(selectedProvider, selectedModelId) {
        selectedProvider?.models?.find { it.id == selectedModelId }
    }
    val providerSummary = selectedProvider?.let { provider ->
        val providerDisplayName = BuiltinProviders.defaultNameRes(provider.id, provider.name)?.let { stringResource(it) } ?: provider.name
        "$providerDisplayName / ${selectedModel?.displayName ?: stringResource(R.string.settings_model_not_selected)}"
    } ?: stringResource(R.string.settings_not_configured)

    // prefs 绑定到 XposedService：service 到达时切换到 RemotePreferences（跨进程提交到
    // LSPosed 数据库）；未就绪时保持 null，UI 禁止修改。
    var prefs by remember {
        mutableStateOf(Prefs.cachedRemotePreferencesForUi(EtaApp.serviceInstance))
    }
    val agentPrefs = remember { Prefs.localAgentPreferences() }
    val rootState by RootAccess.state.collectAsStateWithLifecycle()
    val appInspectPrefs = remember(context.applicationContext) {
        AppInspectPreferences.preferences(context)
    }
    var appInspectConfig by remember(appInspectPrefs) {
        mutableStateOf(AppInspectConfig.fromPreferences(appInspectPrefs))
    }
    DisposableEffect(appInspectPrefs) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
            appInspectConfig = AppInspectConfig.fromPreferences(appInspectPrefs)
        }
        appInspectPrefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { appInspectPrefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    val appInspectSummary = when {
        !appInspectConfig.enabled -> stringResource(R.string.app_inspect_status_disabled)
        !rootState.isGranted -> stringResource(R.string.app_inspect_status_root_required)
        appInspectConfig.effectiveTier == AppInspectTier.ADVANCED ->
            stringResource(R.string.app_inspect_status_enabled_advanced)
        else -> stringResource(R.string.app_inspect_status_enabled_standard)
    }
    val pickerState = remember(providers, selectedProviderId, selectedModelId) {
        AgentModelPickerProjector.project(providers, selectedProviderId, selectedModelId)
    }
    val effectivePrimary = remember(providers, pickerState.selectedModel?.id) {
        providers.enabledModel(pickerState.selectedModel?.id)
    }
    val effectiveCapabilities = remember(effectivePrimary) {
        effectivePrimary?.let { (provider, model) ->
            RuntimeConfigRepository.reasoningCapabilities(provider, model)
        }
    }
    // 全局默认是跨模型的期望档位，开放完整档位集，不被当前主模型能力绑架；
    // 当前模型的有效投影只作辅助说明，发送时再归一化。
    val effortOptions = remember {
        listOf(
            ReasoningEffort.OFF,
            ReasoningEffort.DEFAULT,
            ReasoningEffort.MINIMAL,
            ReasoningEffort.LOW,
            ReasoningEffort.MEDIUM,
            ReasoningEffort.HIGH,
            ReasoningEffort.XHIGH,
            ReasoningEffort.MAX,
        )
    }
    val providerDefaultLabel = stringResource(R.string.conversation_title_settings_reasoning_provider_default)
    val effortLabels = remember(effortOptions, providerDefaultLabel) {
        effortOptions.map { effort ->
            when (effort) {
                ReasoningEffort.DEFAULT -> providerDefaultLabel
                else -> effort.displayName
            }
        }
    }
    var savedDefaultEffort by remember(agentPrefs) {
        mutableStateOf(Prefs.defaultReasoningEffort(agentPrefs))
    }
    var virtualDisplayPresentationMode by remember(agentPrefs) {
        mutableStateOf(Prefs.virtualDisplayPresentationMode(agentPrefs))
    }
    DisposableEffect(agentPrefs) {
        val targetPrefs = agentPrefs ?: return@DisposableEffect onDispose {}
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { changedPrefs, key ->
            when (key) {
                Prefs.Keys.AGENT_DEFAULT_REASONING_EFFORT -> {
                    savedDefaultEffort = Prefs.defaultReasoningEffort(changedPrefs)
                }
                Prefs.Keys.AGENT_VIRTUAL_DISPLAY_PRESENTATION_MODE -> {
                    virtualDisplayPresentationMode = Prefs.virtualDisplayPresentationMode(changedPrefs)
                }
            }
        }
        targetPrefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { targetPrefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    val virtualDisplayPresentationModes = VirtualDisplayPresentationMode.entries
    val virtualDisplayPresentationItems = listOf(
        stringResource(R.string.settings_virtual_display_mode_fluid_cloud),
        stringResource(R.string.settings_virtual_display_mode_floating_overlay),
    )
    val onVirtualDisplayPresentationSelect: (Int) -> Unit = { index ->
        val mode = virtualDisplayPresentationModes.getOrNull(index)
        val targetPrefs = agentPrefs
        if (mode != null && targetPrefs != null) {
            // 乐观更新 + 后台 commit：同步落盘/Binder 不占点击帧，失败回滚并提示。
            val previous = virtualDisplayPresentationMode
            virtualDisplayPresentationMode = mode
            Prefs.commitStringAsync(
                prefs = targetPrefs,
                key = Prefs.Keys.AGENT_VIRTUAL_DISPLAY_PRESENTATION_MODE,
                value = mode.wireValue,
            ) { ok ->
                if (ok) {
                    Prefs.reconcileAgentPreferencesAsync(EtaApp.serviceInstance)
                } else {
                    if (virtualDisplayPresentationMode == mode) {
                        virtualDisplayPresentationMode = previous
                    }
                    Toast.makeText(
                        context.applicationContext,
                        context.getString(R.string.settings_write_failed),
                        Toast.LENGTH_SHORT,
                    ).show()
                }
            }
        }
    }
    val effectiveSelectedEffort = remember(effectiveCapabilities, effectivePrimary, savedDefaultEffort) {
        effectiveCapabilities?.normalize(savedDefaultEffort)
            ?: when {
                effectivePrimary?.model?.effectiveReasoning == false -> ReasoningEffort.OFF
                savedDefaultEffort == ReasoningEffort.OFF -> ReasoningEffort.OFF
                else -> ReasoningEffort.DEFAULT
            }
    }
    val selectedEffortIndex = remember(effortOptions, savedDefaultEffort) {
        effortOptions.indexOf(savedDefaultEffort).takeIf { it >= 0 } ?: 0
    }
    val effectiveEffortLabel = when (effectiveSelectedEffort) {
        ReasoningEffort.DEFAULT -> providerDefaultLabel
        else -> effectiveSelectedEffort.displayName
    }
    val defaultEffortSummary = stringResource(
        R.string.settings_default_reasoning_effort_current_model,
        effectiveEffortLabel,
    )
    val onDefaultEffortSelect: (Int) -> Unit = { index ->
        val chosen = effortOptions.getOrNull(index)
        val targetPrefs = agentPrefs
        if (chosen != null && targetPrefs != null) {
            val previous = savedDefaultEffort
            savedDefaultEffort = chosen
            Prefs.commitStringAsync(
                targetPrefs,
                Prefs.Keys.AGENT_DEFAULT_REASONING_EFFORT,
                chosen.wireValue,
            ) { ok ->
                if (ok) {
                    Prefs.reconcileAgentPreferencesAsync(EtaApp.serviceInstance)
                } else {
                    if (savedDefaultEffort == chosen) savedDefaultEffort = previous
                    Toast.makeText(
                        context.applicationContext,
                        context.getString(R.string.settings_write_failed),
                        Toast.LENGTH_SHORT,
                    ).show()
                }
            }
        }
    }
    val defaultEffortTitle = stringResource(R.string.settings_default_reasoning_effort)
    val defaultEffortEnabled = agentPrefs != null
    var powerAssistantTarget by remember(prefs) {
        mutableStateOf(prefs?.let(Prefs::powerAssistantTarget) ?: enhancementHistory.powerTarget())
    }
    val openAssistantSettings: () -> Unit = {
        if (!AssistantRoleHelper.openSystemSettings(context)) {
            Toast.makeText(context, context.getString(R.string.settings_open_assistant_failed), Toast.LENGTH_SHORT).show()
        }
    }
    val lifecycleOwner = LocalLifecycleOwner.current
    val refreshSystemStatuses: () -> Unit = {
        coroutineScope.launch {
            val snapshot = withContext(Dispatchers.IO) {
                val activeFocusCount = runCatching {
                    val focusSnap = MindVaultRepository.snapshot(context, MindVolume.FOCUS)
                    MindMarkdownStructuredCodec.parse(focusSnap.content)
                        .findSection(MindMarkdownStructuredCodec.FOCUS_SECTION_ACTIVE)
                        ?.items
                        ?.size
                        ?: 0
                }.getOrDefault(0)
                SettingsSystemStatus(
                    accessibilityGranted = isAgentAccessibilityEnabled(context),
                    accessibilityProtectionEnabled = AccessibilityProtectionClient.isEnabled(context),
                    activeFocusCount = activeFocusCount,
                )
            }
            cachedSettingsSystemStatus = snapshot
            cachedSettingsSystemStatusAtMillis = System.currentTimeMillis()
            systemStatus = snapshot
        }
    }
    LaunchedEffect(Unit) {
        // 进二级页返回时本页重新组合且正处转场动画：系统状态（无障碍/焦点计数）
        // 延后到转场落定后再刷新，缓存尚新则直接跳过，避免动画中途整页二次重组卡一下。
        // 从系统设置切回走 ON_RESUME 立即刷新，不受此延后影响。
        val cacheAgeMillis = System.currentTimeMillis() - cachedSettingsSystemStatusAtMillis
        if (cachedSettingsSystemStatus == null || cacheAgeMillis > 15_000L) {
            delay(400L)
            refreshSystemStatuses()
        }
    }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                refreshSystemStatuses()
                appInspectConfig = AppInspectConfig.fromPreferences(appInspectPrefs)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    DisposableEffect(prefs) {
        val targetPrefs = prefs ?: return@DisposableEffect onDispose {}
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { changedPrefs, key ->
            if (key == Prefs.Keys.POWER_KEY_ASSISTANT_TARGET || key == Prefs.Keys.POWER_KEY_TAKEOVER) {
                powerAssistantTarget = Prefs.powerAssistantTarget(changedPrefs)
            }
        }
        targetPrefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { targetPrefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    DisposableEffect(Unit) {
        var lastService = EtaApp.serviceInstance
        val initialCached = Prefs.cachedRemotePreferencesForUi(lastService)
        if (initialCached != null) {
            prefs = initialCached
            hasConnectedFramework = true
        }
        val listener = object : EtaApp.ServiceStateListener {
            override fun onServiceStateChanged(service: io.github.libxposed.service.XposedService?) {
                if (service === lastService && prefs != null) return
                lastService = service
                coroutineScope.launch {
                    val resolvedPrefs = withContext(Dispatchers.IO) {
                        Prefs.remotePreferencesForUi(service).also { connected ->
                            if (connected != null) {
                                enhancementHistory.captureConnected(connected)
                            }
                            Prefs.reconcileAgentPreferences(service)
                            RuntimeConfigRepository.ensureDefaults(service)
                        }
                    }
                    prefs = resolvedPrefs
                    if (resolvedPrefs != null) {
                        hasConnectedFramework = true
                    }
                }
            }
        }
        EtaApp.addServiceStateListener(listener, notifyImmediately = initialCached == null)
        onDispose { EtaApp.removeServiceStateListener(listener) }
    }
    val powerAssistantTargets = PowerAssistantTarget.entries
    val powerAssistantItems = powerAssistantTargets.map { target -> target.displayName() }
    val onPowerTargetSelect: (Int) -> Unit = { index ->
        val target = powerAssistantTargets.getOrNull(index)
        val targetPrefs = prefs
        if (target != null && targetPrefs != null) {
            val previous = powerAssistantTarget
            powerAssistantTarget = target
            Prefs.commitStringAsync(
                prefs = targetPrefs,
                key = Prefs.Keys.POWER_KEY_ASSISTANT_TARGET,
                value = target.persistedValue,
            ) { ok ->
                if (ok) {
                    enhancementHistory.recordCommittedTarget(target)
                    val autoConfigDefault = Prefs.Keys.BOOLEAN_DEFAULTS
                        .getValue(Prefs.Keys.ASSISTANT_AUTO_CONFIG)
                    AssistantControlClient.syncSelection(
                        context = context,
                        target = target,
                        autoConfig = targetPrefs.getBoolean(
                            Prefs.Keys.ASSISTANT_AUTO_CONFIG,
                            autoConfigDefault,
                        ),
                    )
                } else {
                    if (powerAssistantTarget == target) powerAssistantTarget = previous
                    Toast.makeText(
                        context.applicationContext,
                        context.getString(R.string.settings_write_failed),
                        Toast.LENGTH_SHORT,
                    ).show()
                }
            }
        }
    }
    val onAccessibilityProtectionToggle: (Boolean) -> Unit = { enabled ->
        if (!accessibilityProtectionPending) {
            accessibilityProtectionPending = true
            AccessibilityProtectionClient.setEnabled(
                context = context,
                enabled = enabled,
            ) { result ->
                accessibilityProtectionPending = false
                val updated = systemStatus.copy(
                    accessibilityProtectionEnabled = result.enabled,
                    accessibilityGranted = isAgentAccessibilityEnabled(context),
                )
                cachedSettingsSystemStatus = updated
                systemStatus = updated
                val failureMessage = when (result.status) {
                    AccessibilityProtectionClient.ControlStatus.APPLIED -> null
                    AccessibilityProtectionClient.ControlStatus.UNAVAILABLE ->
                        context.getString(R.string.accessibility_protection_unavailable)
                    AccessibilityProtectionClient.ControlStatus.REJECTED ->
                        context.getString(R.string.accessibility_protection_rejected)
                }
                if (failureMessage != null) {
                    Toast.makeText(
                        context.applicationContext,
                        failureMessage,
                        Toast.LENGTH_SHORT,
                    ).show()
                }
            }
        }
    }

    ScaffoldPage(
        title = stringResource(R.string.ui_set_up_7debf9),
        onBack = onBack,
    ) {
        item(key = "section_agent") {
            EtaSettingsGroup(title = stringResource(R.string.settings_llm_providers)) {
                EtaNavItem(
                    icon = EtaIcons.Router,
                    iconCategory = EtaIconCategory.Model,
                    title = stringResource(R.string.ui_model_provider_e8c7f5),
                    summary = providerSummary,
                    onClick = { onNavigate(AppRoute.ModelProviders) },
                    highlighted = selectedRoute.matchesSettingsEntry(AppRoute.ModelProviders),
                )
                EtaDivider(startIndent = EtaIconSizes.LeadingDividerIndent)
                EtaDropdownPreference(
                    icon = EtaIcons.Processor,
                    iconCategory = EtaIconCategory.Model,
                    title = defaultEffortTitle,
                    summary = defaultEffortSummary,
                    items = effortLabels.map { label -> EtaDropdownItem(text = label) },
                    selectedIndex = selectedEffortIndex,
                    enabled = defaultEffortEnabled,
                    onSelectedIndexChange = onDefaultEffortSelect,
                )
            }
        }

        item(key = "section_conversation_memory") {
            EtaSettingsGroup(title = stringResource(R.string.settings_conversation_memory)) {
                EtaDropdownPreference(
                    icon = EtaIcons.NewMessage,
                    iconCategory = EtaIconCategory.Memory,
                    title = stringResource(R.string.settings_startup_conversation),
                    items = startupConversationItems.map { label -> EtaDropdownItem(text = label) },
                    selectedIndex = startupConversationModes.indexOf(startupConversationMode).coerceAtLeast(0),
                    onSelectedIndexChange = onStartupConversationModeSelect,
                )
                EtaDivider(startIndent = EtaIconSizes.LeadingDividerIndent)
                SwitchPref(
                    context = context,
                    prefs = agentPrefs,
                    icon = EtaIcons.Compress,
                    iconCategory = EtaIconCategory.Memory,
                    title = stringResource(R.string.settings_auto_compaction),
                    summary = stringResource(R.string.settings_auto_compaction_summary),
                    key = Prefs.Keys.AGENT_AUTO_COMPACTION_ENABLED,
                    history = enhancementHistory,
                )
                EtaDivider(startIndent = EtaIconSizes.LeadingDividerIndent)
                EtaNavItem(
                    icon = EtaIcons.AiWriting,
                    iconCategory = EtaIconCategory.Memory,
                    title = stringResource(R.string.conversation_title_settings_title),
                    onClick = { onNavigate(AppRoute.ConversationTitleSettings) },
                    highlighted = selectedRoute.matchesSettingsEntry(AppRoute.ConversationTitleSettings),
                )
                EtaDivider(startIndent = EtaIconSizes.LeadingDividerIndent)
                EtaNavItem(
                    icon = EtaIcons.MemoryFunction,
                    iconCategory = EtaIconCategory.Memory,
                    title = stringResource(R.string.mind_studio_title),
                    summary = stringResource(R.string.mind_settings_entry_summary),
                    value = mindEntryBadge,
                    onClick = { onNavigate(AppRoute.Memory) },
                    highlighted = selectedRoute.matchesSettingsEntry(AppRoute.Memory),
                )
            }
        }

        item(key = "section_extensions") {
            EtaSettingsGroup(title = stringResource(R.string.settings_extensions)) {
                EtaNavItem(
                    icon = EtaIcons.Widget,
                    iconCategory = EtaIconCategory.Extension,
                    title = stringResource(R.string.route_skills),
                    summary = stringResource(R.string.settings_skills_summary),
                    onClick = { onNavigate(AppRoute.Skills) },
                    highlighted = selectedRoute.matchesSettingsEntry(AppRoute.Skills),
                )
                EtaDivider(startIndent = EtaIconSizes.LeadingDividerIndent)
                EtaNavItem(
                    icon = EtaIcons.MoreConnections,
                    iconCategory = EtaIconCategory.Extension,
                    title = stringResource(R.string.route_mcp_servers),
                    summary = stringResource(R.string.settings_mcp_servers_summary),
                    onClick = { onNavigate(AppRoute.McpServers) },
                    highlighted = selectedRoute.matchesSettingsEntry(AppRoute.McpServers),
                )
                EtaDivider(startIndent = EtaIconSizes.LeadingDividerIndent)
                EtaNavItem(
                    icon = EtaIcons.NewMessage,
                    iconCategory = EtaIconCategory.Permission,
                    title = stringResource(R.string.message_channels_title),
                    summary = stringResource(R.string.message_channels_summary),
                    onClick = { onNavigate(AppRoute.MessageChannels) },
                    highlighted = selectedRoute.matchesSettingsEntry(AppRoute.MessageChannels),
                )
                EtaDivider(startIndent = EtaIconSizes.LeadingDividerIndent)
                EtaNavItem(
                    icon = EtaIcons.SharedMembers,
                    iconCategory = EtaIconCategory.Extension,
                    title = stringResource(R.string.ui_misc_route_subagents),
                    summary = stringResource(R.string.settings_subagents_summary),
                    onClick = { onNavigate(AppRoute.Subagents) },
                    highlighted = selectedRoute.matchesSettingsEntry(AppRoute.Subagents),
                )
                EtaDivider(startIndent = EtaIconSizes.LeadingDividerIndent)
                EtaNavItem(
                    icon = EtaIcons.Person,
                    iconCategory = EtaIconCategory.Extension,
                    title = stringResource(R.string.conversation_dock_characters),
                    summary = stringResource(R.string.settings_characters_summary),
                    onClick = { onNavigate(AppRoute.Characters) },
                    highlighted = selectedRoute.matchesSettingsEntry(AppRoute.Characters),
                )
                EtaDivider(startIndent = EtaIconSizes.LeadingDividerIndent)
                EtaNavItem(
                    icon = EtaIcons.Schedule,
                    iconCategory = EtaIconCategory.Extension,
                    title = stringResource(R.string.route_scheduled_tasks),
                    onClick = { onNavigate(AppRoute.ScheduledTasks) },
                    highlighted = selectedRoute.matchesSettingsEntry(AppRoute.ScheduledTasks),
                )
                EtaDivider(startIndent = EtaIconSizes.LeadingDividerIndent)
                EtaNavItem(
                    icon = EtaIcons.GridView,
                    iconCategory = EtaIconCategory.Extension,
                    title = stringResource(R.string.extension_hub_title),
                    summary = stringResource(R.string.extension_hub_hero_subtitle),
                    onClick = { ExtensionHubActivity.launch(context) },
                )
            }
        }

        item(key = "section_tools") {
            EtaSettingsGroup(title = stringResource(R.string.ui_tool_a72ef1)) {
                EtaNavItem(
                    icon = EtaIcons.Maintenance,
                    iconCategory = EtaIconCategory.Tool,
                    title = stringResource(R.string.settings_tools_list),
                    onClick = { onNavigate(AppRoute.Tools) },
                    highlighted = selectedRoute.matchesSettingsEntry(AppRoute.Tools),
                )
                EtaDivider(startIndent = EtaIconSizes.LeadingDividerIndent)
                EtaNavItem(
                    icon = EtaIcons.GlobalVpn,
                    iconCategory = EtaIconCategory.Tool,
                    title = stringResource(R.string.web_tools_settings_title),
                    onClick = { onNavigate(AppRoute.WebToolsSettings) },
                    highlighted = selectedRoute.matchesSettingsEntry(AppRoute.WebToolsSettings),
                )
                EtaDivider(startIndent = EtaIconSizes.LeadingDividerIndent)
                EtaNavItem(
                    icon = EtaIcons.Security,
                    iconCategory = EtaIconCategory.Tool,
                    title = stringResource(R.string.app_inspect_settings_title),
                    summary = appInspectSummary,
                    onClick = { onNavigate(AppRoute.AppInspectSettings) },
                    highlighted = selectedRoute.matchesSettingsEntry(AppRoute.AppInspectSettings),
                )
                EtaDivider(startIndent = EtaIconSizes.LeadingDividerIndent)
                EtaNavItem(
                    icon = EtaIcons.Image,
                    iconCategory = EtaIconCategory.Tool,
                    title = stringResource(R.string.image_gen_settings_title),
                    onClick = { onNavigate(AppRoute.ImageGenSettings) },
                    highlighted = selectedRoute.matchesSettingsEntry(AppRoute.ImageGenSettings),
                )
                EtaDivider(startIndent = EtaIconSizes.LeadingDividerIndent)
                SwitchPref(
                    context = context,
                    prefs = agentPrefs,
                    icon = EtaIcons.Computer,
                    iconCategory = EtaIconCategory.Tool,
                    title = stringResource(R.string.settings_virtual_display_title),
                    summary = stringResource(R.string.settings_virtual_display_summary),
                    key = Prefs.Keys.AGENT_VIRTUAL_DISPLAY_ENABLED,
                    history = enhancementHistory,
                )
                EtaDivider(startIndent = EtaIconSizes.LeadingDividerIndent)
                EtaDropdownPreference(
                    icon = EtaIcons.SmallWindow,
                    iconCategory = EtaIconCategory.Tool,
                    title = stringResource(R.string.settings_virtual_display_mode_title),
                    items = virtualDisplayPresentationItems.map { label -> EtaDropdownItem(text = label) },
                    selectedIndex = virtualDisplayPresentationModes
                        .indexOf(virtualDisplayPresentationMode)
                        .coerceAtLeast(0),
                    enabled = agentPrefs != null,
                    onSelectedIndexChange = onVirtualDisplayPresentationSelect,
                )
                EtaDivider(startIndent = EtaIconSizes.LeadingDividerIndent)
                EtaNavItem(
                    icon = EtaIcons.Terminal,
                    iconCategory = EtaIconCategory.Tool,
                    title = stringResource(R.string.ui_linux_tool_environment_314d22),
                    onClick = { onNavigate(AppRoute.LinuxEnvironment) },
                    highlighted = selectedRoute.matchesSettingsEntry(AppRoute.LinuxEnvironment),
                )
            }
        }

        item(key = "section_general") {
            EtaSettingsGroup(title = stringResource(R.string.settings_general)) {
                EtaNavItem(
                    icon = EtaIcons.Palette,
                    iconCategory = EtaIconCategory.General,
                    title = stringResource(R.string.appearance_title),
                    summary = stringResource(R.string.appearance_summary),
                    onClick = { onNavigate(AppRoute.AppearanceSettings) },
                    highlighted = selectedRoute.matchesSettingsEntry(AppRoute.AppearanceSettings),
                )
                EtaDivider(startIndent = EtaIconSizes.LeadingDividerIndent)
                EtaNavItem(
                    icon = EtaIcons.Mic,
                    iconCategory = EtaIconCategory.General,
                    title = stringResource(R.string.speech_settings_title),
                    onClick = { onNavigate(AppRoute.SpeechSettings) },
                    highlighted = selectedRoute.matchesSettingsEntry(AppRoute.SpeechSettings),
                )
                EtaDivider(startIndent = EtaIconSizes.LeadingDividerIndent)
                LanguagePreference()
                EtaDivider(startIndent = EtaIconSizes.LeadingDividerIndent)
                SwitchPref(
                    context = context,
                    prefs = agentPrefs,
                    icon = EtaIcons.Lightbulb,
                    iconCategory = EtaIconCategory.General,
                    title = stringResource(R.string.settings_keep_screen_on),
                    key = Prefs.Keys.AGENT_KEEP_SCREEN_ON_ENABLED,
                    history = enhancementHistory,
                )
                EtaDivider(startIndent = EtaIconSizes.LeadingDividerIndent)
                EtaNavItem(
                    icon = EtaIcons.Storage,
                    iconCategory = EtaIconCategory.General,
                    title = stringResource(R.string.data_backup_title),
                    onClick = { onNavigate(AppRoute.DataBackup) },
                    highlighted = selectedRoute.matchesSettingsEntry(AppRoute.DataBackup),
                )
            }
        }

        item(key = "section_assistant_takeover") {
            EtaSettingsGroup(title = stringResource(R.string.ui_system_assistant_takes_over_f46043)) {
                EtaNavItem(
                    icon = EtaIcons.Ai,
                    iconCategory = EtaIconCategory.Assistant,
                    title = stringResource(R.string.ui_eta_system_assistant_003e9b),
                    onClick = openAssistantSettings,
                )
                EtaDivider(startIndent = EtaIconSizes.LeadingDividerIndent)
                EtaNavItem(
                    icon = EtaIcons.SmallWindow,
                    iconCategory = EtaIconCategory.Assistant,
                    title = stringResource(R.string.assistant_overlay_settings_title),
                    onClick = { onNavigate(AppRoute.AssistantOverlaySettings) },
                    highlighted = selectedRoute.matchesSettingsEntry(AppRoute.AssistantOverlaySettings),
                )
                if (prefs != null || hasConnectedFramework) {
                    EtaDivider(startIndent = EtaIconSizes.LeadingDividerIndent)
                    EtaDropdownPreference(
                        icon = EtaIcons.Power,
                        iconCategory = EtaIconCategory.Assistant,
                        title = stringResource(R.string.ui_long_press_the_power_button_1958d0),
                        items = powerAssistantItems.map { label -> EtaDropdownItem(text = label) },
                        selectedIndex = powerAssistantTargets.indexOf(powerAssistantTarget),
                        onSelectedIndexChange = onPowerTargetSelect,
                        enabled = prefs != null,
                    )
                    EtaDivider(startIndent = EtaIconSizes.LeadingDividerIndent)
                    SwitchPref(
                        context = context,
                        prefs = prefs,
                        icon = EtaIcons.Replace,
                        iconCategory = EtaIconCategory.Assistant,
                        title = stringResource(R.string.ui_automatically_set_default_assistant_f86963),
                        summary = stringResource(R.string.settings_auto_default_assistant_summary),
                        key = Prefs.Keys.ASSISTANT_AUTO_CONFIG,
                        onCommitted = { autoConfig ->
                            val currentTarget = prefs?.let(Prefs::powerAssistantTarget) ?: powerAssistantTarget
                            AssistantControlClient.syncSelection(
                                context = context,
                                target = currentTarget,
                                autoConfig = autoConfig,
                            )
                        },
                    )
                }
            }
        }

        if (prefs != null || hasConnectedFramework) {
            item(key = "section_circle_to_search") {
                EtaSettingsGroup(title = stringResource(R.string.ui_search_in_one_turn_179584)) {
                    SwitchPref(
                        context = context,
                        prefs = prefs,
                        icon = EtaIcons.Scan,
                        iconCategory = EtaIconCategory.Assistant,
                        title = stringResource(R.string.ui_long_press_on_the_gesture_bar_triggers_a_circle_to_s_b80117),
                        key = Prefs.Keys.GESTURE_BAR_CIRCLE_TO_SEARCH,
                    )
                    EtaDivider(startIndent = EtaIconSizes.LeadingDividerIndent)
                    SwitchPref(
                        context = context,
                        prefs = prefs,
                        icon = EtaIcons.HapticIntensity,
                        iconCategory = EtaIconCategory.Assistant,
                        title = stringResource(R.string.ui_long_press_with_two_fingers_to_trigger_a_circle_sear_ab597a),
                        key = Prefs.Keys.DOUBLE_FINGER_CIRCLE_TO_SEARCH,
                    )
                }
            }
        }

        item(key = "section_permissions") {
            EtaSettingsGroup(title = stringResource(R.string.settings_permissions_enhancements)) {
                EtaNavItem(
                    icon = EtaIcons.Shield,
                    iconCategory = EtaIconCategory.Permission,
                    title = stringResource(R.string.ui_permission_health_3048bb),
                    onClick = { onNavigate(AppRoute.Permissions) },
                    highlighted = selectedRoute.matchesSettingsEntry(AppRoute.Permissions),
                )
                EtaDivider(startIndent = EtaIconSizes.LeadingDividerIndent)
                val accessibilityEnabled = accessibilityGranted || AgentAccessibilityService.isAvailable()
                EtaNavItem(
                    icon = EtaIcons.Accessibility,
                    iconCategory = EtaIconCategory.Permission,
                    title = stringResource(R.string.ui_accessibility_enhancement_tools_8fd257),
                    value = stringResource(
                        if (accessibilityEnabled) R.string.status_enabled else R.string.status_disabled,
                    ),
                    valueColor = if (accessibilityEnabled) {
                        EtaTheme.colors.onSurfaceVariantActions
                    } else {
                        EtaTheme.colors.primary
                    },
                    onClick = {
                        runCatching {
                            context.startActivity(
                                Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS),
                            )
                        }
                    },
                )
                if (prefs != null || hasConnectedFramework) {
                    EtaDivider(startIndent = EtaIconSizes.LeadingDividerIndent)
                    EtaSwitchItem(
                        icon = EtaIcons.Lock,
                        iconCategory = EtaIconCategory.Permission,
                        title = stringResource(R.string.ui_enforce_accessibility_55e838),
                        summary = stringResource(R.string.settings_enforce_accessibility_summary),
                        checked = accessibilityProtectionEnabled,
                        onCheckedChange = onAccessibilityProtectionToggle,
                        enabled = prefs != null && !accessibilityProtectionPending,
                    )
                }
                EtaDivider(startIndent = EtaIconSizes.LeadingDividerIndent)
                EtaNavItem(
                    icon = EtaIcons.Tune,
                    iconCategory = EtaIconCategory.Permission,
                    title = stringResource(R.string.capability_enhancements),
                    onClick = { onNavigate(AppRoute.SystemEnhance) },
                    highlighted = selectedRoute.matchesSettingsEntry(AppRoute.SystemEnhance),
                )
            }
        }

        item(key = "section_about") {
            EtaSettingsGroup {
                EtaNavItem(
                    icon = EtaIcons.Info,
                    iconCategory = EtaIconCategory.About,
                    title = stringResource(R.string.ui_about_bed172),
                    value = BuildConfig.VERSION_NAME,
                    onClick = { onNavigate(AppRoute.About) },
                    highlighted = selectedRoute.matchesSettingsEntry(AppRoute.About),
                )
            }
        }
    }
}

@Composable
private fun SwitchPref(
    context: Context,
    prefs: SharedPreferences?,
    icon: ImageVector? = null,
    iconCategory: EtaIconCategory = EtaIconCategory.Neutral,
    title: String,
    summary: String? = null,
    key: String,
    history: EnhancementSettingsHistory = remember(context.applicationContext) {
        EnhancementSettingsHistory(context)
    },
    onCommitted: ((Boolean) -> Unit)? = null,
) {
    val enabled = prefs != null
    val default = Prefs.Keys.BOOLEAN_DEFAULTS[key] ?: true
    var checked by remember(prefs, key) {
        mutableStateOf(prefs?.getBoolean(key, default) ?: history.checked(key, default))
    }
    DisposableEffect(prefs, key) {
        val targetPrefs = prefs ?: return@DisposableEffect onDispose {}
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { changedPrefs, changedKey ->
            if (changedKey == key) {
                checked = changedPrefs.getBoolean(key, default)
            }
        }
        targetPrefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { targetPrefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    val onToggle: (Boolean) -> Unit = { value ->
        val targetPrefs = prefs
        if (targetPrefs != null) {
            // 乐观更新先行：commit 同步落盘（远端 prefs 等 Binder）移后台串行队列，
            // 开关动画不再等写入；失败回滚到原值并提示。
            val previous = checked
            checked = value
            Prefs.commitBooleanAsync(targetPrefs, key, value) { ok ->
                if (ok) {
                    history.recordCommittedBoolean(key, value)
                    if (key in Prefs.Keys.LOCAL_AGENT_KEYS) {
                        Prefs.reconcileAgentPreferencesAsync(EtaApp.serviceInstance)
                    }
                    onCommitted?.invoke(value)
                } else {
                    if (checked == value) checked = previous
                    Toast.makeText(
                        context.applicationContext,
                        context.getString(R.string.settings_write_failed),
                        Toast.LENGTH_SHORT,
                    ).show()
                }
            }
        }
    }

    EtaSwitchItem(
        title = title,
        summary = summary,
        checked = checked,
        onCheckedChange = onToggle,
        enabled = enabled,
        icon = icon,
        iconCategory = iconCategory,
    )
}

@Composable
private fun PowerAssistantTarget.displayName(): String =
    when (this) {
        PowerAssistantTarget.OEM -> stringResource(R.string.power_assistant_system_default)
        PowerAssistantTarget.GEMINI -> "Gemini"
        PowerAssistantTarget.ETA -> "Eta"
    }

private fun isAgentAccessibilityEnabled(context: Context): Boolean {
    val expected = ComponentName(
        context,
        AgentAccessibilityService::class.java,
    ).flattenToString()
    val enabledServices = Settings.Secure.getString(
        context.contentResolver,
        Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
    ).orEmpty()
    return enabledServices.split(':').any { it.equals(expected, ignoreCase = true) }
}

internal fun AppRoute?.matchesSettingsEntry(entry: AppRoute): Boolean =
    this?.settingsMasterEntry() == entry

private fun AppRoute.settingsMasterEntry(): AppRoute? = when (this) {
    AppRoute.ModelProviders,
    is AppRoute.ModelProviderDetail,
    is AppRoute.ModelProviderNew,
    is AppRoute.ModelEditor,
    AppRoute.CommunityCatalog,
    is AppRoute.CommunityCatalogProvider,
    -> AppRoute.ModelProviders

    AppRoute.ConversationTitleSettings -> AppRoute.ConversationTitleSettings
    AppRoute.Memory -> AppRoute.Memory
    AppRoute.Skills -> AppRoute.Skills

    AppRoute.McpServers,
    is AppRoute.McpServerDetail,
    AppRoute.McpServerHost,
    AppRoute.McpServerCalls,
    -> AppRoute.McpServers

    AppRoute.MessageChannels,
    AppRoute.WechatChannel,
    -> AppRoute.MessageChannels

    AppRoute.Subagents -> AppRoute.Subagents

    AppRoute.Characters,
    is AppRoute.CharacterDetail,
    is AppRoute.CharacterEditor,
    AppRoute.CharacterPersona,
    is AppRoute.CharacterMemory,
    -> AppRoute.Characters

    AppRoute.ScheduledTasks,
    is AppRoute.ScheduledTaskDetail,
    is AppRoute.ScheduledTaskEditor,
    -> AppRoute.ScheduledTasks

    AppRoute.Tools -> AppRoute.Tools
    AppRoute.WebToolsSettings -> AppRoute.WebToolsSettings
    AppRoute.AppInspectSettings -> AppRoute.AppInspectSettings

    AppRoute.ImageGenSettings,
    AppRoute.ImageGenGallery,
    -> AppRoute.ImageGenSettings

    AppRoute.LinuxEnvironment,
    AppRoute.LocalMagpie,
    AppRoute.SharedFolders,
    is AppRoute.LinuxFiles,
    -> AppRoute.LinuxEnvironment

    AppRoute.AppearanceSettings -> AppRoute.AppearanceSettings
    AppRoute.About -> AppRoute.About

    AppRoute.SpeechSettings,
    AppRoute.SpeechRecognition,
    AppRoute.SpeechSynthesis,
    AppRoute.SpeechOss,
    -> AppRoute.SpeechSettings

    AppRoute.DataBackup -> AppRoute.DataBackup
    AppRoute.AssistantOverlaySettings -> AppRoute.AssistantOverlaySettings
    AppRoute.Permissions -> AppRoute.Permissions
    AppRoute.SystemEnhance -> AppRoute.SystemEnhance

    AppRoute.Home,
    is AppRoute.Browser,
    AppRoute.Terminal,
    AppRoute.Workspace,
    AppRoute.Settings,
    AppRoute.Spaces,
    is AppRoute.SpaceDetail,
    -> null
}
