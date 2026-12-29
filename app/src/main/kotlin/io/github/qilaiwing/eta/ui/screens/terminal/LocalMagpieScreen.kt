package io.github.qilaiwing.eta.ui.screens.terminal

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.text.format.Formatter
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.qilaiwing.eta.R
import io.github.qilaiwing.eta.agent.magpie.MagpieActionResult
import io.github.qilaiwing.eta.agent.magpie.MagpieGatewayHost
import io.github.qilaiwing.eta.agent.magpie.MagpieInstallProgress
import io.github.qilaiwing.eta.agent.magpie.MagpieInstallResult
import io.github.qilaiwing.eta.agent.magpie.MagpieInstallStage
import io.github.qilaiwing.eta.agent.magpie.MagpieInstaller
import io.github.qilaiwing.eta.agent.magpie.MagpieReleaseResolver
import io.github.qilaiwing.eta.agent.magpie.MagpieRunState
import io.github.qilaiwing.eta.agent.terminal.LinuxExecutionBackend
import io.github.qilaiwing.eta.ui.app.launchForegroundExecution
import io.github.qilaiwing.eta.ui.app.rememberExecutionNotificationRequest
import com.itos.coui.dialog.CouiDialogAction
import io.github.qilaiwing.eta.ui.components.EtaTopBarIconButton
import io.github.qilaiwing.eta.ui.components.ScaffoldPage
import io.github.qilaiwing.eta.ui.coui.EtaAnchoredMenu
import io.github.qilaiwing.eta.ui.coui.EtaConfirmDialog
import io.github.qilaiwing.eta.ui.coui.EtaDialog
import io.github.qilaiwing.eta.ui.coui.EtaIcon
import io.github.qilaiwing.eta.ui.coui.EtaIcons
import io.github.qilaiwing.eta.ui.coui.EtaInfoItem
import io.github.qilaiwing.eta.ui.coui.EtaLoadingIndicator
import io.github.qilaiwing.eta.ui.coui.EtaMenuItem
import io.github.qilaiwing.eta.ui.coui.EtaNavItem
import io.github.qilaiwing.eta.ui.coui.EtaSectionTitle
import io.github.qilaiwing.eta.ui.coui.EtaSettingsGroup
import io.github.qilaiwing.eta.ui.coui.EtaText
import io.github.qilaiwing.eta.ui.coui.EtaTextButton
import io.github.qilaiwing.eta.ui.coui.EtaTheme
import io.github.qilaiwing.eta.ui.coui.etaSurface
import io.github.qilaiwing.eta.ui.navigation.AppRoute
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val RunningIndicatorGreen = Color(0xFF22C55E)

private enum class MagpieBusyAction {
    INSTALLING,
    STARTING,
    STOPPING,
    CHECKING_UPDATE,
    SYNCING_PROVIDER,
    ROTATING_KEY,
    UNINSTALLING,
}

@Composable
internal fun LocalMagpieScreen(
    context: Context,
    onNavigate: (AppRoute) -> Unit,
    onBack: () -> Unit,
) {
    val appContext = context.applicationContext
    val scope = rememberCoroutineScope()
    val requestExecutionNotifications = rememberExecutionNotificationRequest()
    val snapshot by MagpieGatewayHost.snapshot.collectAsStateWithLifecycle()

    var busy by remember { mutableStateOf<MagpieBusyAction?>(null) }
    var installProgress by remember { mutableStateOf<MagpieInstallProgress?>(null) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var latestVersion by remember { mutableStateOf<String?>(null) }
    var checkedUpToDate by remember { mutableStateOf(false) }

    var showMoreMenu by remember { mutableStateOf(false) }
    var showLogsDialog by remember { mutableStateOf(false) }
    var logsText by remember { mutableStateOf("") }
    var showRotateKeyDialog by remember { mutableStateOf(false) }
    var showUninstallDialog by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        MagpieGatewayHost.refresh(appContext)
    }
    LifecycleResumeEffect(Unit) {
        scope.launch { MagpieGatewayHost.refresh(appContext) }
        onPauseOrDispose { }
    }

    val isRunning = snapshot.runState == MagpieRunState.RUNNING_MANAGED ||
        snapshot.runState == MagpieRunState.RUNNING_EXTERNAL
    val isManagedRunning = snapshot.runState == MagpieRunState.RUNNING_MANAGED
    val isExternal = snapshot.runState == MagpieRunState.RUNNING_EXTERNAL
    val hasUpdate = snapshot.installedVersion != null &&
        latestVersion != null &&
        MagpieReleaseResolver.isNewerVersion(latestVersion!!, snapshot.installedVersion!!)

    fun runInstallOrUpdate(isUpdate: Boolean) {
        if (busy != null) return
        busy = MagpieBusyAction.INSTALLING
        statusMessage = null
        val targetDistribution = snapshot.distribution
        val targetBackend = snapshot.backend
        val operation: suspend () -> Unit = {
            try {
                val wasRunningManaged = snapshot.runState == MagpieRunState.RUNNING_MANAGED
                if (wasRunningManaged) {
                    MagpieGatewayHost.stop(appContext)
                }
                val installer = MagpieInstaller(appContext, targetDistribution)
                val result = installer.installOrUpdate { update ->
                    withContext(Dispatchers.Main.immediate) { installProgress = update }
                }
                statusMessage = when (result) {
                    is MagpieInstallResult.Installed -> {
                        latestVersion = null
                        checkedUpToDate = true
                        if (wasRunningManaged) {
                            MagpieGatewayHost.start(appContext)
                        }
                        context.getString(
                            if (isUpdate) R.string.magpie_msg_updated else R.string.magpie_msg_installed,
                            result.version,
                        )
                    }
                    MagpieInstallResult.EnvironmentNotReady ->
                        context.getString(R.string.magpie_status_env_required)
                    is MagpieInstallResult.UnsupportedAbi ->
                        context.getString(R.string.linux_unsupported_abi, result.abi)
                    is MagpieInstallResult.InsufficientSpace ->
                        context.getString(
                            R.string.linux_insufficient_space,
                            Formatter.formatShortFileSize(context, result.requiredBytes),
                            Formatter.formatShortFileSize(context, result.availableBytes),
                        )
                    is MagpieInstallResult.Failed ->
                        context.getString(R.string.magpie_msg_install_failed, result.stage.displayName(context))
                }
                MagpieGatewayHost.refresh(appContext)
            } finally {
                installProgress = null
                busy = null
            }
        }
        if (targetBackend == LinuxExecutionBackend.PROOT) {
            requestExecutionNotifications()
            scope.launchForegroundExecution(
                context = appContext,
                onUnavailable = {
                    busy = null
                    statusMessage = context.getString(R.string.capability_background_failed)
                },
                block = operation,
            )
        } else {
            scope.launch { operation() }
        }
    }

    fun startGateway() {
        if (busy != null) return
        if (snapshot.backend == LinuxExecutionBackend.PROOT) {
            requestExecutionNotifications()
        }
        busy = MagpieBusyAction.STARTING
        statusMessage = null
        scope.launch {
            try {
                val result = MagpieGatewayHost.start(appContext)
                statusMessage = when (result) {
                    MagpieActionResult.Success -> context.getString(R.string.magpie_msg_started)
                    is MagpieActionResult.Failed -> when (result.code) {
                        "EXITED_EARLY" -> context.getString(R.string.magpie_msg_start_exited_early)
                        "BACKGROUND_START_NOT_ALLOWED" -> context.getString(R.string.capability_background_failed)
                        else -> result.message?.takeIf { it.isNotBlank() }
                            ?: context.getString(R.string.magpie_msg_start_failed)
                    }
                }
            } finally {
                busy = null
            }
        }
    }

    fun stopGateway() {
        if (busy != null) return
        busy = MagpieBusyAction.STOPPING
        statusMessage = null
        scope.launch {
            try {
                val result = MagpieGatewayHost.stop(appContext)
                statusMessage = when (result) {
                    MagpieActionResult.Success -> context.getString(R.string.magpie_msg_stopped)
                    is MagpieActionResult.Failed -> context.getString(R.string.magpie_msg_stop_failed)
                }
            } finally {
                busy = null
            }
        }
    }

    fun openWebUi() {
        scope.launch {
            val url = if (isExternal) {
                MagpieGatewayHost.WEB_UI_BASE_URL
            } else {
                MagpieGatewayHost.webAccessUrl(appContext)
            }
            if (url == null) {
                Toast.makeText(appContext, context.getString(R.string.magpie_msg_open_web_failed), Toast.LENGTH_SHORT).show()
                return@launch
            }
            val opened = runCatching {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
            }.isSuccess
            if (!opened) {
                Toast.makeText(appContext, context.getString(R.string.magpie_msg_open_web_failed), Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun connectOrSyncProvider() {
        if (busy != null) return
        busy = MagpieBusyAction.SYNCING_PROVIDER
        statusMessage = null
        scope.launch {
            try {
                val result = MagpieGatewayHost.ensureLocalProviderAndSync(appContext)
                statusMessage = when {
                    !result.syncAttempted -> context.getString(R.string.magpie_msg_provider_created_offline)
                    result.syncError -> context.getString(R.string.magpie_msg_provider_sync_failed)
                    else -> context.getString(R.string.magpie_msg_provider_synced, result.syncedModels)
                }
            } finally {
                busy = null
            }
        }
    }

    fun checkForUpdate() {
        if (busy != null) return
        busy = MagpieBusyAction.CHECKING_UPDATE
        statusMessage = null
        scope.launch {
            try {
                val result = MagpieReleaseResolver.fetchLatest()
                val current = snapshot.installedVersion
                if (result.isSuccess && current != null) {
                    val fetched = result.getOrThrow().version
                    if (MagpieReleaseResolver.isNewerVersion(fetched, current)) {
                        latestVersion = fetched
                        checkedUpToDate = false
                    } else {
                        latestVersion = null
                        checkedUpToDate = true
                    }
                } else {
                    statusMessage = context.getString(R.string.magpie_msg_check_update_failed)
                }
            } finally {
                busy = null
            }
        }
    }

    fun openLogs() {
        scope.launch {
            val result = MagpieGatewayHost.readLogs(appContext)
            logsText = if (result.ok && result.text.isNotBlank()) {
                result.text
            } else {
                context.getString(R.string.magpie_logs_empty)
            }
            showLogsDialog = true
        }
    }

    val modeDistribution = snapshot.runningDistribution ?: snapshot.distribution
    val modeBackend = snapshot.runningBackend ?: snapshot.backend
    val environmentTag = "${modeDistribution.displayName()} (${modeBackend.wireName})"
    val subtitleText = if (isExternal) {
        stringResource(R.string.magpie_status_running_external)
    } else {
        listOfNotNull(
            snapshot.installedVersion?.takeIf { it.isNotBlank() }?.let { "v$it" },
            environmentTag,
        ).joinToString(" · ")
    }

    val statusLineText = when {
        busy == MagpieBusyAction.INSTALLING ->
            installProgress?.summary(context) ?: stringResource(R.string.magpie_action_installing)
        busy == MagpieBusyAction.STARTING || snapshot.runState == MagpieRunState.STARTING ->
            stringResource(R.string.magpie_status_starting)
        isManagedRunning -> stringResource(R.string.magpie_status_running)
        isExternal -> stringResource(R.string.magpie_status_running_external)
        snapshot.requiresRoot -> stringResource(R.string.capability_linux_root_lost)
        !snapshot.environmentReady -> stringResource(R.string.magpie_status_env_required)
        !snapshot.installed -> stringResource(R.string.magpie_status_not_installed)
        else -> stringResource(R.string.magpie_status_stopped)
    }

    val primaryActionText: String? = when {
        busy == MagpieBusyAction.INSTALLING -> stringResource(R.string.magpie_action_installing)
        busy == MagpieBusyAction.STARTING || snapshot.runState == MagpieRunState.STARTING ->
            stringResource(R.string.magpie_action_starting)
        busy == MagpieBusyAction.STOPPING -> stringResource(R.string.magpie_action_stopping)
        isManagedRunning -> stringResource(R.string.magpie_action_stop)
        isExternal -> null
        snapshot.requiresRoot -> stringResource(R.string.capability_enhancements)
        !snapshot.environmentReady -> stringResource(R.string.magpie_action_open_linux)
        !snapshot.installed -> stringResource(R.string.magpie_action_install)
        else -> stringResource(R.string.magpie_action_start)
    }
    val actionEmphasized = !isManagedRunning

    ScaffoldPage(
        title = stringResource(R.string.magpie_title),
        onBack = onBack,
        actions = {
            if (snapshot.installed) {
                val rotateKeyText = stringResource(R.string.magpie_rotate_key_title)
                val uninstallText = stringResource(R.string.magpie_uninstall_title)
                EtaAnchoredMenu(
                    expanded = showMoreMenu,
                    onExpandedChange = { showMoreMenu = it },
                    items = listOf(
                        EtaMenuItem(value = MagpieMoreAction.ROTATE_KEY, text = rotateKeyText),
                        EtaMenuItem(value = MagpieMoreAction.UNINSTALL, text = uninstallText),
                    ),
                    onItemClick = { item ->
                        showMoreMenu = false
                        when (item.value) {
                            MagpieMoreAction.ROTATE_KEY -> showRotateKeyDialog = true
                            MagpieMoreAction.UNINSTALL -> showUninstallDialog = true
                        }
                    },
                ) { open ->
                    EtaTopBarIconButton(
                        icon = EtaIcons.More,
                        contentDescription = stringResource(R.string.action_more),
                        onClick = { if (busy == null) open() },
                        tint = EtaTheme.colors.onSurface,
                    )
                }
            }
        },
        overlay = {
            EtaDialog(
                visible = showLogsDialog,
                onDismissRequest = { showLogsDialog = false },
                title = stringResource(R.string.magpie_logs_title),
                confirmAction = CouiDialogAction(
                    text = stringResource(android.R.string.ok),
                    onClick = { showLogsDialog = false },
                ),
            ) {
                EtaText(
                    text = logsText,
                    style = EtaTheme.textStyles.footnote1.copy(fontFamily = FontFamily.Monospace),
                    color = EtaTheme.colors.onSurfaceVariantSummary,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp)
                        .verticalScroll(rememberScrollState()),
                )
            }
            EtaConfirmDialog(
                visible = showRotateKeyDialog,
                title = stringResource(R.string.magpie_rotate_key_confirm_title),
                message = stringResource(R.string.magpie_rotate_key_confirm_message),
                confirmText = stringResource(R.string.magpie_rotate_key_action),
                cancelText = stringResource(R.string.action_cancel),
                onDismissRequest = { showRotateKeyDialog = false },
                onConfirm = {
                    showRotateKeyDialog = false
                    busy = MagpieBusyAction.ROTATING_KEY
                    statusMessage = null
                    scope.launch {
                        try {
                            val res = MagpieGatewayHost.rotateWebKey(appContext)
                            statusMessage = when (res) {
                                MagpieActionResult.Success -> context.getString(R.string.magpie_msg_key_rotated)
                                is MagpieActionResult.Failed -> context.getString(R.string.magpie_msg_start_failed)
                            }
                        } finally {
                            busy = null
                        }
                    }
                },
            )
            EtaConfirmDialog(
                visible = showUninstallDialog,
                title = stringResource(R.string.magpie_uninstall_confirm_title),
                message = stringResource(R.string.magpie_uninstall_confirm_message),
                confirmText = stringResource(R.string.magpie_uninstall_action),
                cancelText = stringResource(R.string.action_cancel),
                destructive = true,
                onDismissRequest = { showUninstallDialog = false },
                onConfirm = {
                    showUninstallDialog = false
                    busy = MagpieBusyAction.UNINSTALLING
                    statusMessage = null
                    val targetDistribution = snapshot.distribution
                    scope.launch {
                        try {
                            if (snapshot.runState == MagpieRunState.RUNNING_MANAGED) {
                                MagpieGatewayHost.stop(appContext)
                            }
                            val ok = MagpieInstaller(appContext, targetDistribution).uninstall()
                            latestVersion = null
                            checkedUpToDate = false
                            MagpieGatewayHost.refresh(appContext)
                            statusMessage = if (ok) {
                                context.getString(R.string.magpie_msg_uninstalled)
                            } else {
                                context.getString(R.string.magpie_msg_stop_failed)
                            }
                        } finally {
                            busy = null
                        }
                    }
                },
            )
        },
    ) {
        item(key = "status-card") {
            MagpieStatusCard(
                title = MagpieGatewayHost.LOCAL_PROVIDER_NAME,
                subtitle = subtitleText,
                statusText = statusLineText,
                running = isRunning,
                busy = busy != null || snapshot.runState == MagpieRunState.STARTING,
                message = statusMessage,
                actionText = primaryActionText,
                actionEmphasized = actionEmphasized,
                actionEnabled = busy == null && snapshot.runState != MagpieRunState.STARTING,
                onAction = {
                    when {
                        isManagedRunning -> stopGateway()
                        snapshot.requiresRoot -> onNavigate(AppRoute.SystemEnhance)
                        !snapshot.environmentReady -> onNavigate(AppRoute.LinuxEnvironment)
                        !snapshot.installed -> runInstallOrUpdate(isUpdate = false)
                        else -> startGateway()
                    }
                },
            )
        }

        if (snapshot.installed || isExternal) {
            item(key = "manage-title") {
                EtaSectionTitle(stringResource(R.string.magpie_group_manage))
            }
            item(key = "manage-card") {
                EtaSettingsGroup {
                    EtaNavItem(
                        title = stringResource(R.string.magpie_open_web_title),
                        summary = stringResource(R.string.magpie_open_web_summary),
                        enabled = isRunning && busy == null,
                        onClick = { openWebUi() },
                    )
                    val providerSummary = when {
                        !snapshot.providerLinked -> stringResource(R.string.magpie_provider_link_summary_unlinked)
                        snapshot.providerEnabled -> stringResource(
                            R.string.magpie_provider_link_summary_linked,
                            snapshot.providerModelCount,
                        )
                        else -> stringResource(
                            R.string.magpie_provider_link_summary_disabled,
                            snapshot.providerModelCount,
                        )
                    }
                    EtaNavItem(
                        title = stringResource(R.string.magpie_provider_link_title),
                        summary = providerSummary,
                        enabled = busy == null,
                        showChevron = false,
                        onClick = {
                            if (snapshot.providerLinked) {
                                onNavigate(AppRoute.ModelProviderDetail(MagpieGatewayHost.LOCAL_PROVIDER_ID))
                            } else {
                                connectOrSyncProvider()
                            }
                        },
                        trailing = {
                            EtaTextButton(
                                text = when {
                                    busy == MagpieBusyAction.SYNCING_PROVIDER ->
                                        stringResource(R.string.magpie_provider_syncing)
                                    snapshot.providerLinked ->
                                        stringResource(R.string.magpie_provider_action_sync)
                                    else ->
                                        stringResource(R.string.magpie_provider_action_connect)
                                },
                                enabled = busy == null,
                                minWidth = 0.dp,
                                minHeight = 32.dp,
                                insideMargin = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                onClick = { connectOrSyncProvider() },
                            )
                        },
                    )
                }
            }

            item(key = "maintenance-title") {
                EtaSectionTitle(stringResource(R.string.magpie_group_maintenance))
            }
            item(key = "maintenance-card") {
                EtaSettingsGroup {
                    val copiedText = stringResource(R.string.magpie_copied)
                    EtaNavItem(
                        title = stringResource(R.string.magpie_gateway_url_title),
                        summary = MagpieGatewayHost.GATEWAY_BASE_URL,
                        showChevron = false,
                        trailing = {
                            EtaIcon(
                                imageVector = EtaIcons.Copy,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                                tint = EtaTheme.colors.onSurfaceVariantActions,
                            )
                        },
                        onClick = {
                            val clip = ClipData.newPlainText("Magpie Gateway", MagpieGatewayHost.GATEWAY_BASE_URL)
                            context.getSystemService(ClipboardManager::class.java).setPrimaryClip(clip)
                            Toast.makeText(appContext, copiedText, Toast.LENGTH_SHORT).show()
                        },
                    )

                    if (snapshot.installed) {
                        val currentVer = snapshot.installedVersion.orEmpty()
                        val versionSummary = when {
                            hasUpdate -> stringResource(R.string.magpie_version_update_available, currentVer, latestVersion!!)
                            checkedUpToDate && currentVer.isNotBlank() ->
                                stringResource(R.string.magpie_version_up_to_date, currentVer)
                            currentVer.isNotBlank() -> "v$currentVer"
                            else -> stringResource(R.string.magpie_status_stopped)
                        }
                        EtaInfoItem(
                            title = stringResource(R.string.magpie_version_title),
                            summary = versionSummary,
                            trailing = {
                                EtaTextButton(
                                    text = when {
                                        busy == MagpieBusyAction.CHECKING_UPDATE ->
                                            stringResource(R.string.magpie_action_checking)
                                        hasUpdate -> stringResource(R.string.magpie_action_update)
                                        else -> stringResource(R.string.magpie_action_check_update)
                                    },
                                    enabled = busy == null,
                                    minWidth = 0.dp,
                                    minHeight = 32.dp,
                                    insideMargin = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                    onClick = {
                                        if (hasUpdate) runInstallOrUpdate(isUpdate = true) else checkForUpdate()
                                    },
                                )
                            },
                        )
                        EtaNavItem(
                            title = stringResource(R.string.magpie_logs_title),
                            enabled = busy == null,
                            onClick = { openLogs() },
                        )
                    }
                }
            }
        }
    }
}

private enum class MagpieMoreAction {
    ROTATE_KEY,
    UNINSTALL,
}

@Composable
private fun MagpieStatusCard(
    title: String,
    subtitle: String,
    statusText: String,
    running: Boolean,
    busy: Boolean,
    message: String?,
    actionText: String?,
    actionEmphasized: Boolean,
    actionEnabled: Boolean,
    onAction: () -> Unit,
) {
    Column(
        modifier = Modifier
            .padding(horizontal = 12.dp)
            .padding(top = 8.dp, bottom = 12.dp)
            .fillMaxWidth()
            .etaSurface(color = EtaTheme.colors.surfaceContainer, cornerRadius = 16.dp)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Image(
                painter = painterResource(R.drawable.provider_logo_magpie),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape),
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                EtaText(text = title, style = EtaTheme.textStyles.headline1)
                EtaText(
                    text = subtitle,
                    style = EtaTheme.textStyles.footnote1,
                    color = EtaTheme.colors.onSurfaceVariantSummary,
                )
            }
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (busy) {
                EtaLoadingIndicator(size = 16.dp)
            } else {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(
                            if (running) RunningIndicatorGreen
                            else EtaTheme.colors.onSurfaceVariantSummary.copy(alpha = 0.35f),
                        ),
                )
            }
            EtaText(
                text = statusText,
                style = EtaTheme.textStyles.body2,
                color = EtaTheme.colors.onSurfaceVariantSummary,
                modifier = Modifier.weight(1f),
            )
        }
        message?.let {
            EtaText(
                text = it,
                style = EtaTheme.textStyles.footnote1,
                color = EtaTheme.colors.onSurfaceVariantSummary,
            )
        }
        actionText?.let {
            EtaTextButton(
                text = it,
                enabled = actionEnabled,
                onClick = onAction,
                modifier = Modifier.fillMaxWidth(),
                primary = actionEmphasized,
            )
        }
    }
}

private fun MagpieInstallProgress.summary(context: Context): String = when (stage) {
    MagpieInstallStage.CHECKING -> context.getString(R.string.magpie_stage_checking)
    MagpieInstallStage.RESOLVING -> context.getString(R.string.magpie_stage_resolving)
    MagpieInstallStage.DOWNLOADING -> if (totalBytes > 0L) {
        context.getString(
            R.string.magpie_stage_downloading_percent,
            (downloadedBytes * 100L / totalBytes).coerceIn(0L, 100L),
        )
    } else {
        context.getString(R.string.magpie_stage_downloading)
    }
    MagpieInstallStage.ACTIVATING -> context.getString(R.string.magpie_stage_activating)
    MagpieInstallStage.VERIFYING -> context.getString(R.string.magpie_stage_verifying)
    MagpieInstallStage.COMPLETE -> context.getString(R.string.magpie_stage_complete)
}

private fun MagpieInstallStage.displayName(context: Context): String = context.getString(
    when (this) {
        MagpieInstallStage.CHECKING -> R.string.magpie_stage_checking
        MagpieInstallStage.RESOLVING -> R.string.magpie_stage_resolving
        MagpieInstallStage.DOWNLOADING -> R.string.magpie_stage_downloading
        MagpieInstallStage.ACTIVATING -> R.string.magpie_stage_activating
        MagpieInstallStage.VERIFYING -> R.string.magpie_stage_verifying
        MagpieInstallStage.COMPLETE -> R.string.magpie_stage_complete
    },
)
