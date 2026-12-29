/*
 * Ported from eta-flat (GPL-3.0), source:
 *   app/src/main/kotlin/io/github/mangi/eta/ui/screens/tools/AppInspectSettingsScreen.kt
 * Modified for Eta:
 * - package renamed; COUI / ColorOS 17 layout (ScaffoldPage + EtaSettingsGroup + EtaSwitchItem +
 *   EtaRadioButtonVisual + EtaCheckboxVisual + EtaButton), single-layer groups without nested cards
 * - full standard + advanced mode UI with risk confirmation dialog, sensitive-field redaction toggle,
 *   FLAG_SECURE allowance toggle, single allowlist entry card
 * - allowlist-only policy: every app is blocked by default; only apps on the allowlist can be inspected
 * - picker sheet uses EtaBottomSheet + EtaSearchBar + EtaSegmentedControl + COUI Checkbox rows; buttons
 *   inside the sheet sample an isolated solid-color backdrop rather than LocalCouiMenuBackdrop (which
 *   inside COUI BottomSheet records the sheet's own content and causes RenderNode self-recursion)
 * - Android 13 branch removed (Eta minSdk 34)
 * - layout redesign: status overview hero card, enable+mode group, standalone allowlist group,
 *   locked privacy rows in standard mode, maintenance (compatibility check) group; clearing the
 *   allowlist now asks for confirmation first
 */
package io.github.qilaiwing.eta.ui.screens.tools

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.itos.coui.backdrop.couiBackdrop
import com.itos.coui.backdrop.rememberCouiBackdrop
import com.itos.coui.button.CouiButtonColors
import com.itos.coui.button.CouiButtonDefaults
import com.itos.coui.button.CouiButtonStyle
import com.itos.coui.dialog.CouiDialogDefaults
import com.itos.coui.shape.CouiCapsuleShape
import com.itos.coui.text.CouiTextKind
import com.itos.coui.scroll.rememberCouiOverscrollEffect
import io.github.qilaiwing.eta.R
import io.github.qilaiwing.eta.agent.device.BoundedRootCommandExecutor
import io.github.qilaiwing.eta.agent.device.RootAccess
import io.github.qilaiwing.eta.agent.inspect.AppInspectAppEntry
import io.github.qilaiwing.eta.agent.inspect.AppInspectAppFilter
import io.github.qilaiwing.eta.agent.inspect.AppInspectAppPickerModel
import io.github.qilaiwing.eta.agent.inspect.AppInspectCalibrationProbe
import io.github.qilaiwing.eta.agent.inspect.AppInspectConfig
import io.github.qilaiwing.eta.agent.inspect.AppInspectPreferences
import io.github.qilaiwing.eta.agent.inspect.AppInspectTier
import io.github.qilaiwing.eta.agent.inspect.AppInspectToolExecutor
import io.github.qilaiwing.eta.core.AndroidAgentLogger
import io.github.qilaiwing.eta.ui.components.ScaffoldPage
import io.github.qilaiwing.eta.ui.components.StatusError
import io.github.qilaiwing.eta.ui.components.StatusSuccess
import io.github.qilaiwing.eta.ui.components.StatusWarning
import io.github.qilaiwing.eta.ui.coui.EtaBottomSheet
import io.github.qilaiwing.eta.ui.coui.EtaButton
import io.github.qilaiwing.eta.ui.coui.EtaCheckboxVisual
import io.github.qilaiwing.eta.ui.coui.EtaConfirmDialog
import io.github.qilaiwing.eta.ui.coui.EtaCouiText
import io.github.qilaiwing.eta.ui.coui.EtaDivider
import io.github.qilaiwing.eta.ui.coui.EtaIcon
import io.github.qilaiwing.eta.ui.coui.EtaIconCategory
import io.github.qilaiwing.eta.ui.coui.EtaIcons
import io.github.qilaiwing.eta.ui.coui.EtaIconSizes
import io.github.qilaiwing.eta.ui.coui.EtaInfoItem
import io.github.qilaiwing.eta.ui.coui.EtaItemSummary
import io.github.qilaiwing.eta.ui.coui.EtaItemTitle
import io.github.qilaiwing.eta.ui.coui.EtaLoadingIndicator
import io.github.qilaiwing.eta.ui.coui.EtaNavItem
import io.github.qilaiwing.eta.ui.coui.EtaRadioButtonVisual
import io.github.qilaiwing.eta.ui.coui.EtaSearchBar
import io.github.qilaiwing.eta.ui.coui.EtaSegmentedControl
import io.github.qilaiwing.eta.ui.coui.EtaSettingsGroup
import io.github.qilaiwing.eta.ui.coui.EtaSwitchItem
import io.github.qilaiwing.eta.ui.coui.EtaTextButton
import io.github.qilaiwing.eta.ui.coui.EtaTheme
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 兼容性检查结果：主文案面向用户，[detail] 为次行小字的错误码/原始信息。 */
private data class CalibrationResult(
    val ok: Boolean,
    val message: String,
    val detail: String? = null,
)

@Composable
internal fun AppInspectSettingsScreen(
    onBack: () -> Unit,
    loadInstalledApps: suspend (Context, Set<String>) -> Result<List<AppInspectLoadedApp>> =
        { context, allowlist -> AppInspectInstalledAppsLoader.load(context, allowlist) },
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    val currentLoader by rememberUpdatedState(loadInstalledApps)
    val rootState by RootAccess.state.collectAsStateWithLifecycle()
    val prefs: SharedPreferences = remember(context.applicationContext) {
        AppInspectPreferences.preferences(context)
    }

    var config by remember(prefs) {
        mutableStateOf(AppInspectConfig.fromPreferences(prefs))
    }
    var showAdvancedRiskDialog by remember { mutableStateOf(false) }
    var showClearAllowlistDialog by remember { mutableStateOf(false) }
    var calibrating by remember { mutableStateOf(false) }
    var calibrationResult by remember { mutableStateOf<CalibrationResult?>(null) }
    var hasCachedProfile by remember { mutableStateOf(false) }
    var installedApps by remember { mutableStateOf<List<AppInspectLoadedApp>?>(null) }
    var appsLoading by remember { mutableStateOf(false) }
    var appsLoadFailed by remember { mutableStateOf(false) }
    var showPicker by remember { mutableStateOf(false) }
    var pickerReloadKey by remember { mutableIntStateOf(0) }

    val binaryFile = remember(context.applicationContext) {
        File(context.applicationInfo.nativeLibraryDir, AppInspectToolExecutor.BINARY_NAME)
    }

    LaunchedEffect(Unit) {
        if (!rootState.isGranted && !rootState.isChecking) {
            RootAccess.refresh(context)
        }
        hasCachedProfile = withContext(Dispatchers.IO) {
            AppInspectCalibrationProbe.hasCachedProfile(context)
        }
    }

    LaunchedEffect(showPicker, pickerReloadKey) {
        if (!showPicker || installedApps != null) return@LaunchedEffect
        appsLoading = true
        appsLoadFailed = false
        try {
            val loaded = currentLoader(context, config.allowedPackages)
            loaded.onSuccess {
                installedApps = it
                appsLoadFailed = false
            }.onFailure {
                appsLoadFailed = true
            }
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (_: Throwable) {
            // 防御注入加载器或未捕获的 ROM 异常：转为错误态与重试入口，绝不闪退。
            appsLoadFailed = true
        } finally {
            appsLoading = false
        }
    }

    fun persist(updated: AppInspectConfig): Boolean {
        val saved = AppInspectConfig.saveToPreferences(prefs, updated)
        if (saved) {
            config = updated
        } else {
            Toast.makeText(
                context.applicationContext,
                resources.getString(R.string.settings_write_failed),
                Toast.LENGTH_SHORT,
            ).show()
        }
        return saved
    }

    fun saveAllowlist(selected: Set<String>) {
        val updated = AppInspectAppPickerModel.applySelectionToConfig(config, selected)
        if (persist(updated)) {
            Toast.makeText(
                context.applicationContext,
                resources.getString(R.string.app_inspect_packages_saved),
                Toast.LENGTH_SHORT,
            ).show()
        }
    }

    fun runCalibration() {
        if (calibrating || !rootState.isGranted) return
        calibrating = true
        calibrationResult = null
        scope.launch {
            val outcome = withContext(Dispatchers.IO) {
                val exec = BoundedRootCommandExecutor(
                    logger = AndroidAgentLogger,
                    rootAvailable = { RootAccess.isGranted },
                )
                try {
                    AppInspectCalibrationProbe.recalibrateNow(
                        context = context,
                        binaryFile = binaryFile,
                        runCommand = exec::execute,
                    )
                } finally {
                    exec.close()
                }
            }
            hasCachedProfile = withContext(Dispatchers.IO) {
                AppInspectCalibrationProbe.hasCachedProfile(context)
            }
            calibrationResult = if (outcome.ok) {
                CalibrationResult(
                    ok = true,
                    message = resources.getString(R.string.app_inspect_calibration_success),
                )
            } else {
                CalibrationResult(
                    ok = false,
                    message = resources.getString(R.string.app_inspect_calibration_failed_message),
                    detail = "${outcome.errorCode}: ${outcome.message}",
                )
            }
            calibrating = false
        }
    }

    val effectiveTier = config.effectiveTier
    val advancedActive = effectiveTier == AppInspectTier.ADVANCED
    // 每轮组合 stat 文件改为缓存：校准状态翻转时复检（校准完成可能刚装好引擎）。
    val engineReady = remember(binaryFile, calibrating) { binaryFile.isFile }
    val allowlistEmpty = config.allowedPackages.isEmpty()
    val colors = EtaTheme.colors

    ScaffoldPage(
        title = stringResource(R.string.app_inspect_settings_title),
        onBack = onBack,
        overlay = {
            // 数百应用的 map/去重/排序按输入缓存，弹窗关闭时也不再每轮重组重算，
            // 且新 list 不再连带击穿选择器内的过滤 remember。
            val entries = remember(installedApps, config.allowedPackages) {
                AppInspectAppPickerModel.normalizeEntries(
                    entries = installedApps?.map { it.entry }.orEmpty(),
                    configuredPackages = config.allowedPackages,
                )
            }
            val iconMap = remember(installedApps) {
                installedApps?.associate { it.entry.packageName to it.icon }.orEmpty()
            }
            AppInspectAppPickerSheet(
                visible = showPicker,
                entries = entries,
                icons = iconMap,
                loading = appsLoading,
                loadFailed = appsLoadFailed,
                initialSelected = config.allowedPackages,
                onDismiss = { showPicker = false },
                onRetry = {
                    installedApps = null
                    appsLoadFailed = false
                    pickerReloadKey += 1
                },
                onConfirm = { selected ->
                    showPicker = false
                    saveAllowlist(selected)
                },
            )
        },
    ) {
        // 状态概览卡：大状态文案 + Root / 读取组件 / 兼容性 / 放行名单四行迷你状态。
        item(key = "app_inspect_overview") {
            EtaSettingsGroup {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val statusText = stringResource(
                        when {
                            !config.enabled -> R.string.app_inspect_status_disabled
                            !rootState.isGranted -> R.string.app_inspect_status_root_required
                            advancedActive -> R.string.app_inspect_status_enabled_advanced
                            else -> R.string.app_inspect_status_enabled_standard
                        },
                    )
                    val statusTint = when {
                        !config.enabled -> colors.onSurfaceVariantSummary
                        !rootState.isGranted || advancedActive -> StatusWarning
                        else -> StatusSuccess
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        EtaIcon(
                            imageVector = EtaIcons.Security2,
                            contentDescription = null,
                            tint = statusTint,
                            modifier = Modifier.size(EtaIconSizes.Emphasis),
                        )
                        EtaCouiText(
                            text = statusText,
                            kind = CouiTextKind.SheetTitle,
                            color = colors.onSurface,
                            maxLines = 2,
                            // SheetTitle 默认居中，概览卡内需左对齐。
                            textAlign = TextAlign.Start,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    OverviewStatusRow(
                        label = stringResource(R.string.app_inspect_overview_root),
                        value = stringResource(
                            if (rootState.isGranted) R.string.app_inspect_root_granted
                            else R.string.app_inspect_root_not_granted,
                        ),
                        ok = rootState.isGranted,
                    )
                    OverviewStatusRow(
                        label = stringResource(R.string.app_inspect_overview_engine),
                        value = stringResource(
                            if (engineReady) R.string.app_inspect_engine_ready
                            else R.string.app_inspect_engine_missing,
                        ),
                        ok = engineReady,
                    )
                    OverviewStatusRow(
                        label = stringResource(R.string.app_inspect_overview_compatibility),
                        value = stringResource(
                            if (hasCachedProfile) R.string.app_inspect_calibration_cached
                            else R.string.app_inspect_calibration_not_run,
                        ),
                        ok = hasCachedProfile,
                    )
                    OverviewStatusRow(
                        label = stringResource(R.string.app_inspect_group_allowlist),
                        value = if (allowlistEmpty) {
                            stringResource(R.string.app_inspect_allowlist_none)
                        } else {
                            stringResource(
                                R.string.app_inspect_allowlist_count,
                                config.allowedPackages.size,
                            )
                        },
                        ok = !allowlistEmpty,
                    )
                    if (config.enabled && !rootState.isGranted) {
                        InspectStatusBanner(
                            text = stringResource(R.string.app_inspect_root_missing_notice),
                            tint = StatusWarning,
                            icon = EtaIcons.Warning,
                            containerColor = StatusWarning.copy(alpha = 0.14f),
                        )
                    }
                    if (config.enabled && allowlistEmpty) {
                        InspectStatusBanner(
                            text = stringResource(R.string.app_inspect_allowlist_empty_warning),
                            tint = StatusWarning,
                            icon = EtaIcons.Warning,
                            containerColor = StatusWarning.copy(alpha = 0.14f),
                        )
                    }
                }
            }
        }

        // 启用与模式：高级激活时 footer 提示切回标准将恢复隐私默认值。
        item(key = "app_inspect_enable_mode") {
            EtaSettingsGroup(
                title = stringResource(R.string.app_inspect_group_enable_mode),
                footer = if (advancedActive) {
                    stringResource(R.string.app_inspect_tier_switch_back_hint)
                } else {
                    null
                },
            ) {
                EtaSwitchItem(
                    title = stringResource(R.string.app_inspect_enable_title),
                    summary = stringResource(R.string.app_inspect_enable_summary),
                    checked = config.enabled,
                    onCheckedChange = { checked ->
                        if (checked && !rootState.isGranted) {
                            Toast.makeText(
                                context.applicationContext,
                                resources.getString(R.string.app_inspect_root_required_toast),
                                Toast.LENGTH_SHORT,
                            ).show()
                        } else {
                            persist(config.copy(enabled = checked))
                        }
                    },
                )
                EtaDivider()
                Column(modifier = Modifier.selectableGroup()) {
                    ModeRadioRow(
                        title = stringResource(R.string.app_inspect_tier_standard_title),
                        summary = stringResource(R.string.app_inspect_tier_standard_summary),
                        selected = !advancedActive,
                        onClick = {
                            if (config.tier != AppInspectTier.STANDARD || config.advancedRiskAccepted ||
                                config.allowSecureWindow || !config.redactSensitiveFields
                            ) {
                                persist(
                                    config.copy(
                                        tier = AppInspectTier.STANDARD,
                                        advancedRiskAccepted = false,
                                        allowSecureWindow = false,
                                        redactSensitiveFields = true,
                                    ),
                                )
                            }
                        },
                    )
                    EtaDivider()
                    ModeRadioRow(
                        title = stringResource(R.string.app_inspect_tier_advanced_title),
                        summary = stringResource(R.string.app_inspect_tier_advanced_summary),
                        selected = advancedActive,
                        badgeText = stringResource(
                            if (advancedActive) R.string.app_inspect_advanced_badge_active
                            else R.string.app_inspect_advanced_badge_confirm,
                        ),
                        highlighted = advancedActive,
                        onClick = {
                            if (!advancedActive) showAdvancedRiskDialog = true
                        },
                    )
                }
            }
        }

        // 放行名单独立成组：主体行打开选择器，清空降级为右对齐文字按钮并先确认。
        item(key = "app_inspect_allowlist") {
            EtaSettingsGroup(title = stringResource(R.string.app_inspect_group_allowlist)) {
                EtaNavItem(
                    title = stringResource(R.string.app_inspect_allowlist_label),
                    summary = stringResource(R.string.app_inspect_allowlist_summary),
                    value = if (allowlistEmpty) {
                        stringResource(R.string.app_inspect_allowlist_none)
                    } else {
                        stringResource(
                            R.string.app_inspect_allowlist_count,
                            config.allowedPackages.size,
                        )
                    },
                    valueColor = if (allowlistEmpty) StatusWarning else Color.Unspecified,
                    onClick = { showPicker = true },
                )
                if (allowlistEmpty) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .padding(bottom = 12.dp),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        EtaIcon(
                            imageVector = EtaIcons.Warning,
                            contentDescription = null,
                            tint = StatusWarning,
                            modifier = Modifier
                                .padding(top = 2.dp)
                                .size(EtaIconSizes.Meta),
                        )
                        EtaItemSummary(
                            text = stringResource(R.string.app_inspect_allowlist_empty_warning),
                            color = StatusWarning,
                            modifier = Modifier.weight(1f),
                        )
                    }
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp)
                            .padding(bottom = 8.dp),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        EtaTextButton(
                            text = stringResource(R.string.app_inspect_list_clear),
                            onClick = { showClearAllowlistDialog = true },
                            contentColor = colors.error,
                            minHeight = 36.dp,
                        )
                    }
                }
            }
        }

        // 隐私选项：标准模式为锁定行（Lock + 锁定值），高级模式恢复开关，危险状态用 Warning 图标区分。
        item(key = "app_inspect_privacy") {
            EtaSettingsGroup(title = stringResource(R.string.app_inspect_group_privacy)) {
                if (advancedActive) {
                    EtaSwitchItem(
                        title = stringResource(R.string.app_inspect_redact_sensitive_title),
                        summary = stringResource(R.string.app_inspect_redact_sensitive_summary_adv),
                        checked = config.effectiveRedactSensitiveFields,
                        onCheckedChange = { checked ->
                            if (advancedActive) {
                                persist(config.copy(redactSensitiveFields = checked))
                            }
                        },
                        icon = if (config.effectiveRedactSensitiveFields) {
                            EtaIcons.Shield
                        } else {
                            EtaIcons.Warning
                        },
                        iconCategory = if (config.effectiveRedactSensitiveFields) {
                            EtaIconCategory.Permission
                        } else {
                            EtaIconCategory.Warning
                        },
                    )
                    EtaDivider()
                    EtaSwitchItem(
                        title = stringResource(R.string.app_inspect_allow_secure_title),
                        summary = stringResource(R.string.app_inspect_allow_secure_summary_adv),
                        checked = config.effectiveAllowSecureWindow,
                        onCheckedChange = { checked ->
                            if (advancedActive) {
                                persist(config.copy(allowSecureWindow = checked))
                            }
                        },
                        icon = EtaIcons.Warning,
                        iconCategory = EtaIconCategory.Warning,
                    )
                } else {
                    EtaInfoItem(
                        title = stringResource(R.string.app_inspect_redact_sensitive_title),
                        summary = stringResource(R.string.app_inspect_redact_sensitive_summary_std),
                        icon = EtaIcons.Lock,
                        // 锁定行与隐私组同语义取 Permission（Lock 本身映射 Filled 内置色）。
                        iconCategory = EtaIconCategory.Permission,
                        trailing = {
                            EtaCouiText(
                                text = stringResource(R.string.app_inspect_privacy_locked_value),
                                kind = CouiTextKind.ItemValue,
                                color = colors.onSurfaceVariantSummary,
                                maxLines = 1,
                            )
                        },
                    )
                    EtaDivider()
                    EtaInfoItem(
                        title = stringResource(R.string.app_inspect_allow_secure_title),
                        summary = stringResource(R.string.app_inspect_allow_secure_summary_std),
                        icon = EtaIcons.Lock,
                        // 锁定行与隐私组同语义取 Permission（Lock 本身映射 Filled 内置色）。
                        iconCategory = EtaIconCategory.Permission,
                        trailing = {
                            EtaCouiText(
                                text = stringResource(R.string.app_inspect_privacy_locked_value),
                                kind = CouiTextKind.ItemValue,
                                color = colors.onSurfaceVariantSummary,
                                maxLines = 1,
                            )
                        },
                    )
                }
            }
        }

        // 维护：兼容性检查行（状态值 + 小按钮），结果横幅保留在组内。
        item(key = "app_inspect_maintenance") {
            EtaSettingsGroup(title = stringResource(R.string.app_inspect_group_maintenance)) {
                val calibrationEnabled = rootState.isGranted && !calibrating && engineReady
                EtaInfoItem(
                    title = stringResource(R.string.app_inspect_group_calibration),
                    summary = when {
                        !rootState.isGranted ->
                            stringResource(R.string.app_inspect_calibration_unavailable_root)
                        !engineReady ->
                            stringResource(R.string.app_inspect_calibration_unavailable_engine)
                        else -> stringResource(R.string.app_inspect_calibration_summary)
                    },
                    trailing = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            if (calibrating) {
                                EtaLoadingIndicator(size = 20.dp)
                            }
                            EtaCouiText(
                                text = stringResource(
                                    if (hasCachedProfile) R.string.app_inspect_calibration_cached
                                    else R.string.app_inspect_calibration_not_run,
                                ),
                                kind = CouiTextKind.ItemValue,
                                color = if (hasCachedProfile) {
                                    StatusSuccess
                                } else {
                                    colors.onSurfaceVariantSummary
                                },
                                maxLines = 1,
                            )
                            EtaTextButton(
                                text = stringResource(
                                    when {
                                        calibrating -> R.string.app_inspect_calibrating
                                        hasCachedProfile -> R.string.app_inspect_calibration_recheck
                                        else -> R.string.app_inspect_run_calibration
                                    },
                                ),
                                onClick = { runCalibration() },
                                enabled = calibrationEnabled,
                                minHeight = 36.dp,
                                horizontalPadding = 12.dp,
                            )
                        }
                    },
                )
                calibrationResult?.let { result ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                    ) {
                        InspectStatusBanner(
                            text = result.message,
                            detail = result.detail,
                            tint = if (result.ok) StatusSuccess else StatusError,
                            icon = if (result.ok) EtaIcons.Ok else EtaIcons.Error2,
                        )
                    }
                }
            }
        }
    }

    EtaConfirmDialog(
        visible = showAdvancedRiskDialog,
        title = stringResource(R.string.app_inspect_risk_dialog_title),
        message = stringResource(R.string.app_inspect_risk_dialog_summary) +
            "\n\n" + stringResource(R.string.app_inspect_risk_dialog_bullets),
        confirmText = stringResource(R.string.app_inspect_risk_dialog_confirm),
        destructive = true,
        onConfirm = {
            showAdvancedRiskDialog = false
            persist(
                config.copy(
                    tier = AppInspectTier.ADVANCED,
                    advancedRiskAccepted = true,
                ),
            )
        },
        onDismissRequest = { showAdvancedRiskDialog = false },
        cancelText = stringResource(R.string.action_cancel),
    )

    EtaConfirmDialog(
        visible = showClearAllowlistDialog,
        title = stringResource(R.string.app_inspect_allowlist_clear_title),
        message = stringResource(R.string.app_inspect_allowlist_clear_message),
        confirmText = stringResource(R.string.app_inspect_list_clear),
        destructive = true,
        onConfirm = {
            showClearAllowlistDialog = false
            saveAllowlist(emptySet())
        },
        onDismissRequest = { showClearAllowlistDialog = false },
        cancelText = stringResource(R.string.action_cancel),
    )
}

/** 概览卡迷你状态行：Ok/Warning 图标 + 标签 + 右侧状态值。 */
@Composable
private fun OverviewStatusRow(
    label: String,
    value: String,
    ok: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = EtaTheme.colors
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        EtaIcon(
            imageVector = if (ok) EtaIcons.Ok else EtaIcons.Warning,
            contentDescription = null,
            tint = if (ok) StatusSuccess else StatusWarning,
            modifier = Modifier.size(EtaIconSizes.Meta),
        )
        EtaItemSummary(
            text = label,
            color = colors.onSurfaceVariantSummary,
            maxLines = 1,
            modifier = Modifier.weight(1f),
        )
        EtaCouiText(
            text = value,
            kind = CouiTextKind.ItemValue,
            color = if (ok) colors.onSurface else StatusWarning,
            maxLines = 1,
        )
    }
}

/**
 * COUI 单选行：整行可点、单一 Role.RadioButton 语义，尾部 EtaRadioButtonVisual，不叠加嵌套卡片。
 * [badgeText] 为标题旁的警告徽标；[highlighted]（高级模式激活）时行背景与标题用 errorContainer/error
 * 做持续标识。
 */
@Composable
private fun ModeRadioRow(
    title: String,
    summary: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    badgeText: String? = null,
    highlighted: Boolean = false,
) {
    val colors = EtaTheme.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .selectable(
                selected = selected,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.RadioButton,
                onClick = onClick,
            )
            .background(
                if (highlighted) colors.errorContainer.copy(alpha = 0.5f) else Color.Transparent,
            )
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                EtaItemTitle(
                    text = title,
                    color = when {
                        highlighted -> colors.error
                        selected -> colors.primary
                        else -> colors.onSurface
                    },
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (badgeText != null) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Row(
                        modifier = Modifier
                            .clip(CouiCapsuleShape)
                            .background(
                                if (highlighted) colors.errorContainer
                                else colors.surfaceContainerHigh,
                            )
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        EtaIcon(
                            imageVector = EtaIcons.Warning,
                            contentDescription = null,
                            tint = if (highlighted) colors.error else StatusWarning,
                            modifier = Modifier.size(EtaIconSizes.Meta),
                        )
                        EtaCouiText(
                            text = badgeText,
                            kind = CouiTextKind.GroupFooter,
                            color = if (highlighted) {
                                colors.onErrorContainer
                            } else {
                                colors.onSurfaceVariantSummary
                            },
                            maxLines = 1,
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
            EtaItemSummary(text = summary)
        }
        EtaRadioButtonVisual(
            selected = selected,
            modifier = Modifier.size(24.dp),
        )
    }
}

@Composable
private fun InspectStatusBanner(
    text: String,
    tint: Color,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    detail: String? = null,
    containerColor: Color? = null,
) {
    val colors = EtaTheme.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(containerColor ?: colors.surfaceContainerHigh)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        EtaIcon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier
                .padding(top = 1.dp)
                .size(EtaIconSizes.Inline),
        )
        Column(modifier = Modifier.weight(1f)) {
            EtaCouiText(
                text = text,
                kind = CouiTextKind.ItemSummary,
                color = colors.onSurface,
            )
            if (detail != null) {
                EtaCouiText(
                    text = detail,
                    kind = CouiTextKind.GroupFooter,
                    color = colors.onSurfaceVariantSummary,
                )
            }
        }
    }
}

@Composable
private fun AppInspectAppPickerSheet(
    visible: Boolean,
    entries: List<AppInspectAppEntry>,
    icons: Map<String, Bitmap?>,
    loading: Boolean,
    loadFailed: Boolean,
    initialSelected: Set<String>,
    onDismiss: () -> Unit,
    onRetry: () -> Unit,
    onConfirm: (Set<String>) -> Unit,
) {
    val colors = EtaTheme.colors
    val title = stringResource(R.string.app_inspect_picker_title)
    var selected by remember { mutableStateOf(initialSelected) }
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(AppInspectAppFilter.ALL) }
    var searchExpanded by remember { mutableStateOf(false) }

    // 每次重新打开时同步外部放行名单并清空上次临时搜索；关闭动画期间保留旧内容不闪烁。
    LaunchedEffect(visible) {
        if (visible) {
            selected = initialSelected
            query = ""
            filter = AppInspectAppFilter.ALL
            searchExpanded = false
        }
    }

    // 仅「已选」筛选依赖 selected：其他筛选下点选应用不重过滤全部已装应用。
    val filterSelectedKey = if (filter == AppInspectAppFilter.SELECTED) selected else emptySet()
    val visibleEntries = remember(entries, query, filter, filterSelectedKey) {
        AppInspectAppPickerModel.filterEntries(entries, query, filter, selected)
    }
    val visiblePackages = remember(visibleEntries) { visibleEntries.map { it.packageName } }
    val hasVisible = visiblePackages.isNotEmpty()
    // 「全部」筛选下已选含系统应用时计数行警告色，提醒全选范围包含系统应用。
    val selectedIncludesSystem = filter == AppInspectAppFilter.ALL &&
        entries.any { it.isSystem && it.packageName in selected }
    val density = LocalDensity.current
    val sheetHeight = run {
        // 浮层刚创建/测试环境下 containerSize 可能为 0：回退到固定 640dp，保证 LazyColumn 始终有确定且充足的视口。
        val containerHeightPx = LocalWindowInfo.current.containerSize.height
        val windowHeight = if (containerHeightPx > 0) {
            with(density) { containerHeightPx.toDp() }
        } else {
            640.dp
        }
        (windowHeight * 0.88f).coerceIn(360.dp, 780.dp)
    }
    val filters = remember {
        listOf(
            AppInspectAppFilter.ALL to R.string.app_inspect_picker_filter_all,
            AppInspectAppFilter.USER to R.string.app_inspect_picker_filter_user,
            AppInspectAppFilter.SYSTEM to R.string.app_inspect_picker_filter_system,
            AppInspectAppFilter.SELECTED to R.string.app_inspect_picker_filter_selected,
        )
    }
    val filterLabels = filters.map { (_, labelRes) -> stringResource(labelRes) }
    val selectedIndex = filters.indexOfFirst { it.first == filter }.coerceAtLeast(0)
    val batchActionsLabel = stringResource(R.string.app_inspect_picker_actions_button)

    EtaBottomSheet(
        visible = visible,
        onDismissRequest = onDismiss,
        title = title,
        draggable = false,
        scrollableContent = false,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .height(sheetHeight),
        ) {
            EtaSearchBar(
                query = query,
                onQueryChange = { query = it },
                placeholder = stringResource(R.string.app_inspect_picker_search_hint),
                modifier = Modifier.fillMaxWidth(),
                expanded = searchExpanded,
                onExpandedChange = { next -> searchExpanded = next },
                // 与底部“取消”区分，避免搜索栏与 Sheet 同时出现两个“取消”按钮。
                cancelText = stringResource(R.string.app_inspect_picker_clear_search),
                clearDescription = stringResource(R.string.app_inspect_picker_clear_search),
            )
            EtaSegmentedControl(
                labels = filterLabels,
                selectedIndex = selectedIndex,
                onSelected = { index ->
                    filters.getOrNull(index)?.let { filter = it.first }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(top = 6.dp),
                small = true,
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(top = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                // 计数与批量范围提示合并为一行小字；含系统应用时整行警告色并追加提示。
                val countText = stringResource(
                    R.string.app_inspect_picker_selected_count,
                    selected.size,
                    visibleEntries.size,
                ) + " · " + stringResource(R.string.app_inspect_picker_scope_hint) +
                    if (selectedIncludesSystem) {
                        " · " + stringResource(R.string.app_inspect_picker_includes_system)
                    } else {
                        ""
                    }
                EtaCouiText(
                    text = countText,
                    kind = CouiTextKind.ItemSummary,
                    color = if (selectedIncludesSystem) StatusWarning else colors.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth(),
                )
                // EtaTextButton 底层 EtaButton 默认 backdrop=null、不采样窗口源，Sheet 内无自采样风险。
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics { contentDescription = batchActionsLabel },
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    EtaTextButton(
                        text = stringResource(R.string.app_inspect_picker_select_all_visible),
                        onClick = {
                            selected = AppInspectAppPickerModel.selectAllVisible(selected, visiblePackages)
                        },
                        enabled = hasVisible,
                        horizontalPadding = 6.dp,
                        modifier = Modifier.weight(1f),
                    )
                    EtaTextButton(
                        text = stringResource(R.string.app_inspect_picker_invert_visible),
                        onClick = {
                            selected = AppInspectAppPickerModel.invertVisible(selected, visiblePackages)
                        },
                        enabled = hasVisible,
                        horizontalPadding = 6.dp,
                        modifier = Modifier.weight(1f),
                    )
                    EtaTextButton(
                        text = stringResource(R.string.app_inspect_picker_clear_selection),
                        onClick = {
                            selected = AppInspectAppPickerModel.clearVisible(selected, visiblePackages)
                        },
                        enabled = hasVisible,
                        horizontalPadding = 6.dp,
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            // 列表区占据固定高度 Sheet 的剩余空间，高度有界，独立滚动。
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(top = 4.dp),
            ) {
                when {
                    loading -> Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.padding(horizontal = 24.dp),
                        ) {
                            EtaLoadingIndicator(size = 24.dp)
                            EtaCouiText(
                                text = stringResource(R.string.app_inspect_picker_loading),
                                kind = CouiTextKind.ItemSummary,
                                color = colors.onSurfaceVariantSummary,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                    loadFailed -> Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            EtaCouiText(
                                text = stringResource(R.string.app_inspect_picker_load_failed),
                                kind = CouiTextKind.ItemSummary,
                                color = StatusError,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            SheetBackdropButton(
                                text = stringResource(R.string.app_inspect_picker_retry),
                                onClick = onRetry,
                                style = CouiButtonStyle.Secondary,
                                modifier = Modifier.widthIn(min = 120.dp),
                            )
                        }
                    }
                    visibleEntries.isEmpty() -> Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            EtaIcon(
                                imageVector = if (entries.isEmpty()) {
                                    EtaIcons.GridView
                                } else {
                                    EtaIcons.Search
                                },
                                contentDescription = null,
                                tint = colors.onSurfaceVariantSummary,
                                modifier = Modifier.size(EtaIconSizes.Emphasis),
                            )
                            EtaCouiText(
                                text = stringResource(
                                    if (entries.isEmpty()) R.string.app_inspect_picker_empty_all
                                    else R.string.app_inspect_picker_empty,
                                ),
                                kind = CouiTextKind.ItemSummary,
                                color = colors.onSurfaceVariantSummary,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            if (entries.isNotEmpty() &&
                                (query.isNotEmpty() || filter != AppInspectAppFilter.ALL)
                            ) {
                                EtaTextButton(
                                    text = stringResource(R.string.app_inspect_picker_clear_search),
                                    onClick = {
                                        query = ""
                                        filter = AppInspectAppFilter.ALL
                                    },
                                    minHeight = 36.dp,
                                )
                            }
                        }
                    }
                    else -> LazyColumn(
                        overscrollEffect = rememberCouiOverscrollEffect(),
                        contentPadding = PaddingValues(vertical = 4.dp),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        itemsIndexed(
                            items = visibleEntries,
                            key = { _, entry -> entry.packageName },
                            contentType = { _, _ -> "app_inspect_app" },
                        ) { index, entry ->
                            val checked = entry.packageName in selected
                            AppPickerRow(
                                entry = entry,
                                icon = icons[entry.packageName],
                                checked = checked,
                                onToggle = {
                                    selected = AppInspectAppPickerModel.toggle(selected, entry.packageName)
                                },
                            )
                            if (index < visibleEntries.lastIndex) {
                                // 起点 72dp = 行左 padding 20 + 图标 40 + 间距 12，与文字左对齐。
                                EtaDivider(startIndent = 72.dp, endIndent = 16.dp)
                            }
                        }
                    }
                }
            }

            // 底部固定操作栏（COUI 胶囊按钮 + 隔离背景源）
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SheetBackdropButton(
                    text = stringResource(R.string.app_inspect_picker_cancel),
                    onClick = onDismiss,
                    style = CouiButtonStyle.Secondary,
                    modifier = Modifier.weight(1f).heightIn(min = 46.dp),
                )
                SheetBackdropButton(
                    text = stringResource(R.string.app_inspect_picker_confirm_count, selected.size),
                    onClick = { onConfirm(selected) },
                    style = CouiButtonStyle.Primary,
                    modifier = Modifier.weight(1f).heightIn(min = 46.dp),
                )
            }
        }
    }
}

/**
 * BottomSheet 内的安全 EtaButton：
 * EtaButton 在浮层内默认回退到 rememberCouiWindowBackdrop()（COUI BottomSheet 内为 menu-window 背景源，
 * 记录整个 Sheet 内容），按钮采样包含自身的 RenderNode 会造成 prepareTreeImpl 无限递归栈溢出。
 * 这里给 EtaButton 显式传入只绘制兄弟纯色背景层（不含按钮自身）的独立 backdrop，既保留 COUI 胶囊材质又杜绝自采样。
 */
@Composable
private fun SheetBackdropButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    style: CouiButtonStyle = CouiButtonStyle.Secondary,
) {
    val dark = EtaTheme.isDark
    val surfaceColor = CouiDialogDefaults.themeColors(dark).surface
    val backdrop = rememberCouiBackdrop()
    val colors: CouiButtonColors = when (style) {
        CouiButtonStyle.Primary -> CouiButtonDefaults.primaryColors(dark)
        CouiButtonStyle.Secondary -> CouiButtonDefaults.secondaryColors(dark)
        CouiButtonStyle.Transparent -> CouiButtonDefaults.transparentColors(dark)
    }
    Box(modifier = modifier) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .clip(CouiCapsuleShape)
                .couiBackdrop(backdrop)
                .background(surfaceColor),
        )
        EtaButton(
            modifier = Modifier.fillMaxWidth().heightIn(min = 40.dp),
            onClick = onClick,
            enabled = enabled,
            backdrop = backdrop,
            dark = dark,
            style = style,
            colors = colors,
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
        ) {
            EtaCouiText(
                text = text,
                kind = CouiTextKind.Button,
                color = if (enabled) colors.content else colors.disabledContent,
                maxLines = 2,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun AppPickerRow(
    entry: AppInspectAppEntry,
    icon: Bitmap?,
    checked: Boolean,
    onToggle: () -> Unit,
) {
    val colors = EtaTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .toggleable(
                value = checked,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                enabled = true,
                role = Role.Checkbox,
                onValueChange = { onToggle() },
            )
            .background(if (checked) colors.primary.copy(alpha = 0.06f) else Color.Transparent)
            .padding(start = 20.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppIcon(icon)
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            EtaItemTitle(
                text = entry.label,
                maxLines = 1,
            )
            EtaItemSummary(
                text = entry.packageName,
                maxLines = 1,
            )
        }
        if (entry.isSystem) {
            Spacer(modifier = Modifier.width(8.dp))
            EtaCouiText(
                text = stringResource(R.string.app_inspect_picker_system_badge),
                kind = CouiTextKind.GroupFooter,
                color = colors.onSurfaceVariantSummary,
                maxLines = 1,
                modifier = Modifier
                    .clip(CouiCapsuleShape)
                    .background(colors.surfaceContainerHigh)
                    .padding(horizontal = 8.dp, vertical = 3.dp),
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        EtaCheckboxVisual(checked = checked)
    }
}

@Composable
private fun AppIcon(icon: Bitmap?) {
    Box(
        modifier = Modifier.size(40.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (icon != null) {
            val image = remember(icon) { icon.asImageBitmap() }
            Image(
                bitmap = image,
                contentDescription = null,
                modifier = Modifier.size(40.dp),
            )
        } else {
            EtaIcon(
                imageVector = EtaIcons.GridView,
                contentDescription = null,
                tint = EtaTheme.colors.onSurfaceVariantSummary,
                modifier = Modifier.size(EtaIconSizes.ListAction),
            )
        }
    }
}
