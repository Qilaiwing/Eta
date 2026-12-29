package io.github.qilaiwing.eta.ui.screens.manga

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.qilaiwing.eta.R
import io.github.qilaiwing.eta.agent.manga.MangaAccountStore
import io.github.qilaiwing.eta.agent.manga.MangaConfig
import io.github.qilaiwing.eta.agent.manga.MangaConfigStore
import io.github.qilaiwing.eta.agent.manga.MangaConnectivityResult
import io.github.qilaiwing.eta.agent.manga.MangaConnectivityTester
import io.github.qilaiwing.eta.agent.manga.MangaErrorCode
import io.github.qilaiwing.eta.agent.manga.MangaException
import io.github.qilaiwing.eta.agent.manga.MangaReadingMode
import io.github.qilaiwing.eta.agent.manga.MangaRuntime
import io.github.qilaiwing.eta.agent.manga.MangaVaultLoadFailure
import io.github.qilaiwing.eta.ui.coui.EtaButton
import com.itos.coui.button.CouiButtonStyle
import com.itos.coui.dialog.CouiDialogAction
import com.itos.coui.layout.Item
import com.itos.coui.text.CouiTextKind
import com.itos.coui.text.Text as CouiText
import com.itos.coui.textfield.TextField
import com.itos.coui.theme.CouiTheme
import io.github.qilaiwing.eta.ui.components.ScaffoldPage
import io.github.qilaiwing.eta.ui.components.SecretVisibilityToggleButton
import io.github.qilaiwing.eta.ui.components.SecureTextField
import io.github.qilaiwing.eta.ui.components.etaFieldKeyboardOptions
import io.github.qilaiwing.eta.ui.components.StatusError
import io.github.qilaiwing.eta.ui.components.StatusWarning
import io.github.qilaiwing.eta.ui.coui.EtaConfirmDialog
import io.github.qilaiwing.eta.ui.coui.EtaDialog
import io.github.qilaiwing.eta.ui.coui.EtaDivider
import io.github.qilaiwing.eta.ui.coui.EtaDropdownItem
import io.github.qilaiwing.eta.ui.coui.EtaDropdownPreference
import io.github.qilaiwing.eta.ui.coui.EtaIcon
import io.github.qilaiwing.eta.ui.coui.EtaIconCategory
import io.github.qilaiwing.eta.ui.coui.EtaIconSizes
import io.github.qilaiwing.eta.ui.coui.EtaIcons
import io.github.qilaiwing.eta.ui.coui.EtaItemSummary
import io.github.qilaiwing.eta.ui.coui.EtaItemTitle
import io.github.qilaiwing.eta.ui.coui.EtaSettingsGroup
import io.github.qilaiwing.eta.ui.coui.EtaSwitchItem
import io.github.qilaiwing.eta.ui.coui.EtaText
import io.github.qilaiwing.eta.ui.coui.EtaTheme
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class DomainDialogTarget {
    API,
    IMAGE_HOST,
}

@Composable
internal fun MangaSettingsScreen(
    context: Context,
    onBack: () -> Unit,
    onSecureInputActiveChange: (Boolean) -> Unit = {},
) {
    val appContext = remember(context) { context.applicationContext }
    val configFlow = remember(appContext) { MangaConfigStore.configFlow(appContext) }
    val config by configFlow.collectAsStateWithLifecycle()
    val accountStore = remember(appContext) { MangaAccountStore.default(appContext) }
    val accountFlow = remember(accountStore) { accountStore.accountFlow }
    val account by accountFlow.collectAsStateWithLifecycle()
    val loadFailureFlow = remember(accountStore) { accountStore.loadFailureFlow }
    val loadFailure by loadFailureFlow.collectAsStateWithLifecycle()
    val mangaRepository = remember(appContext) { MangaRuntime.get(appContext) }
    val sessionValidating by remember(mangaRepository) { mangaRepository.sessionValidatingFlow }
        .collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current
    val coroutineScope = rememberCoroutineScope()

    var usedCacheBytes by remember { mutableLongStateOf(0L) }
    var testingConnectivity by remember { mutableStateOf(false) }
    var latestTestResult by remember { mutableStateOf<MangaConnectivityResult?>(null) }

    var editingTarget by remember { mutableStateOf<DomainDialogTarget?>(null) }
    var retainedTarget by remember { mutableStateOf<DomainDialogTarget?>(null) }
    if (editingTarget != null) retainedTarget = editingTarget
    var domainTextState by remember { mutableStateOf(TextFieldState("")) }
    var domainError by remember { mutableStateOf<String?>(null) }

    var showClearCacheDialog by remember { mutableStateOf(false) }

    // 账号登录 / 登出 / 签到状态
    var showLoginDialog by remember { mutableStateOf(false) }
    var usernameState by remember { mutableStateOf(TextFieldState("")) }
    var passwordState by remember { mutableStateOf(TextFieldState("")) }
    var passwordVisible by remember { mutableStateOf(false) }
    // 记住密码默认开启；每次打开登录弹窗都回到默认开，关闭则立即清除已保存密码
    var rememberPassword by remember { mutableStateOf(true) }
    var loggingIn by remember { mutableStateOf(false) }
    var loginError by remember { mutableStateOf<String?>(null) }
    var showLogoutDialog by remember { mutableStateOf(false) }
    var checkingIn by remember { mutableStateOf(false) }
    var checkinMessage by remember { mutableStateOf<String?>(null) }
    var refreshingAccount by remember { mutableStateOf(false) }
    var retryingVault by remember { mutableStateOf(false) }

    fun clearPasswordMemory() {
        passwordState.edit { replace(0, length, "") }
        passwordVisible = false
    }

    // 登录弹窗开启期间启用 FLAG_SECURE，关闭或页面销毁立即恢复并清空内存中的密码缓冲
    DisposableEffect(showLoginDialog) {
        onSecureInputActiveChange(showLoginDialog)
        onDispose {
            onSecureInputActiveChange(false)
            if (!showLoginDialog) {
                clearPasswordMemory()
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            clearPasswordMemory()
            onSecureInputActiveChange(false)
        }
    }

    LaunchedEffect(Unit) {
        usedCacheBytes = withContext(Dispatchers.IO) {
            MangaRuntime.get(appContext).usedCacheBytes()
        }
    }

    // 首次进入设置页也触发一次静默校验（受 5 分钟节流 + 单飞保护，重复调用不会产生额外请求）
    LaunchedEffect(mangaRepository) {
        runCatching { mangaRepository.verifySessionNow(force = false) }
    }

    // 进入页面 / ON_RESUME 后台静默校验会话（内部 5 分钟成功节流 + 60s 失败冷却 + 单飞合并），
    // 校验期间保留原已登录账号卡，绝不闪成未登录。
    DisposableEffect(lifecycleOwner, mangaRepository) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                coroutineScope.launch {
                    runCatching { mangaRepository.verifySessionNow(force = false) }
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val readingModes = remember { MangaReadingMode.entries }
    val readingModeLabels = listOf(
        stringResource(R.string.manga_reading_mode_vertical),
        stringResource(R.string.manga_reading_mode_ltr),
        stringResource(R.string.manga_reading_mode_rtl),
    )
    val cacheOptionsMb = MangaConfig.CACHE_LIMIT_OPTIONS_MB
    val cacheOptionLabels = remember(cacheOptionsMb) {
        cacheOptionsMb.map { mb ->
            if (mb >= 1024) "${mb / 1024} GB" else "$mb MB"
        }
    }
    val selectedCacheIndex = remember(config.maxDiskCacheMb) {
        cacheOptionsMb.indexOfFirst { it >= config.maxDiskCacheMb }
            .takeIf { it >= 0 } ?: cacheOptionsMb.lastIndex
    }

    val connectivitySummary = when {
        testingConnectivity -> stringResource(R.string.manga_settings_test_running)
        latestTestResult != null -> {
            val r = latestTestResult!!
            if (r.ok) {
                stringResource(
                    R.string.manga_settings_test_ok,
                    r.latencyMs,
                    r.apiDomain,
                    r.serverVersion.ifBlank { "-" },
                )
            } else {
                stringResource(R.string.manga_settings_test_failed, r.errorMessage.orEmpty())
            }
        }
        config.lastTestOk == true -> stringResource(
            R.string.manga_settings_test_ok_no_version,
            config.lastTestLatencyMs,
            config.lastTestMessage.ifBlank { "-" },
        )
        config.lastTestOk == false && config.lastTestMessage.isNotBlank() ->
            stringResource(R.string.manga_settings_test_failed, config.lastTestMessage)
        else -> stringResource(R.string.manga_settings_test_idle)
    }

    ScaffoldPage(
        title = stringResource(R.string.manga_settings_title),
        onBack = onBack,
        overlay = {
            val activeTarget = retainedTarget

            // 登录禁漫账号弹窗（含 FLAG_SECURE 防截屏与密码可见性切换）
            EtaDialog(
                visible = showLoginDialog,
                title = stringResource(R.string.manga_settings_account_login_dialog_title),
                message = stringResource(R.string.manga_settings_account_login_dialog_desc),
                onDismissRequest = {
                    if (!loggingIn) {
                        clearPasswordMemory()
                        loginError = null
                        showLoginDialog = false
                    }
                },
                onDismissFinished = {
                    if (!showLoginDialog) {
                        clearPasswordMemory()
                        loginError = null
                    }
                },
                confirmAction = CouiDialogAction(
                    text = stringResource(
                        if (loggingIn) {
                            R.string.manga_settings_account_login_submitting
                        } else {
                            R.string.manga_settings_account_login_submit
                        },
                    ),
                    enabled = !loggingIn,
                    style = CouiButtonStyle.Primary,
                    onClick = {
                        if (!loggingIn) {
                            val rawUser = usernameState.text.toString().trim()
                            val rawPass = passwordState.text.toString()
                            val remember = rememberPassword
                            if (rawUser.isEmpty() || rawPass.isEmpty()) {
                                loginError = appContext.getString(R.string.manga_settings_account_login_empty_error)
                            } else {
                                // 提交瞬间立即清空密码输入态内存，绝不留存
                                clearPasswordMemory()
                                loginError = null
                                loggingIn = true
                                coroutineScope.launch {
                                    val result = runCatching {
                                        withContext(Dispatchers.IO) {
                                            MangaRuntime.get(appContext)
                                                .login(rawUser, rawPass, rememberPassword = remember)
                                        }
                                    }
                                    loggingIn = false
                                    result.fold(
                                        onSuccess = { loggedAccount ->
                                            checkinMessage = null
                                            showLoginDialog = false
                                            Toast.makeText(
                                                appContext,
                                                appContext.getString(
                                                    R.string.manga_settings_account_login_success,
                                                    loggedAccount.username,
                                                ),
                                                Toast.LENGTH_SHORT,
                                            ).show()
                                            // 登录成功立即在后台刷新并受控确认会话，失败不反标登录失败
                                            launch(Dispatchers.IO) {
                                                runCatching {
                                                    MangaRuntime.get(appContext).verifySessionNow(force = true)
                                                }
                                            }
                                        },
                                        onFailure = { err ->
                                            loginError = mangaAccountErrorText(
                                                appContext,
                                                err,
                                                R.string.manga_settings_account_login_failed,
                                            )
                                        },
                                    )
                                }
                            }
                        }
                    },
                ),
                dismissAction = CouiDialogAction(
                    text = stringResource(R.string.action_cancel),
                    enabled = !loggingIn,
                    onClick = {
                        if (!loggingIn) {
                            clearPasswordMemory()
                            loginError = null
                            showLoginDialog = false
                        }
                    },
                ),
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    // 三行直接排在弹窗面上：用户名（COUI title 规格）→ 分隔线 → 密码
                    // （统一 SecureTextField + 显隐按钮）→ 分隔线 → 记住密码开关；不套白卡。
                    Column(modifier = Modifier.fillMaxWidth()) {
                        TextField(
                            state = usernameState,
                            enabled = !loggingIn,
                            title = stringResource(R.string.manga_settings_account_username_label),
                            keyboardOptions = etaFieldKeyboardOptions(KeyboardType.Ascii),
                            minLines = 1,
                            maxLines = 1,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        EtaDivider()
                        SecureTextField(
                            state = passwordState,
                            label = stringResource(R.string.manga_settings_account_password_label),
                            visible = passwordVisible,
                            enabled = !loggingIn,
                            keyboardOptions = MangaSecretKeyboardOptions,
                            trailingIcon = {
                                SecretVisibilityToggleButton(
                                    visible = passwordVisible,
                                    enabled = !loggingIn,
                                    showContentDescription = stringResource(R.string.manga_settings_account_show_password),
                                    hideContentDescription = stringResource(R.string.manga_settings_account_hide_password),
                                    onToggle = { passwordVisible = !passwordVisible },
                                )
                            },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        EtaDivider()
                        EtaSwitchItem(
                            title = stringResource(R.string.manga_settings_account_remember_password_title),
                            summary = stringResource(R.string.manga_settings_account_remember_password_summary),
                            checked = rememberPassword,
                            enabled = !loggingIn,
                            summaryMaxLines = 3,
                            onCheckedChange = { checked ->
                                rememberPassword = checked
                                if (!checked) {
                                    // 关闭即清除已保存密码（即使随后取消弹窗也生效）
                                    coroutineScope.launch(Dispatchers.IO) {
                                        runCatching { mangaRepository.clearRememberedPassword() }
                                    }
                                }
                            },
                        )
                        EtaDivider()
                    }
                    loginError?.let { err ->
                        EtaText(
                            text = err,
                            style = EtaTheme.textStyles.footnote1,
                            color = StatusError,
                            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp),
                        )
                    }
                }
            }

            // 退出登录二次确认弹窗
            EtaConfirmDialog(
                visible = showLogoutDialog,
                title = stringResource(R.string.manga_settings_account_logout_confirm_title),
                message = stringResource(R.string.manga_settings_account_logout_confirm_msg),
                confirmText = stringResource(R.string.manga_settings_account_logout_title),
                destructive = true,
                onConfirm = {
                    showLogoutDialog = false
                    checkinMessage = null
                    coroutineScope.launch {
                        withContext(NonCancellable + Dispatchers.IO) {
                            MangaRuntime.get(appContext).logout()
                        }
                        Toast.makeText(
                            appContext,
                            appContext.getString(R.string.manga_settings_account_logged_out),
                            Toast.LENGTH_SHORT,
                        ).show()
                    }
                },
                onDismissRequest = { showLogoutDialog = false },
                cancelText = stringResource(R.string.action_cancel),
            )

            // 自定义 API / 图床域名弹窗
            EtaDialog(
                visible = editingTarget != null,
                title = stringResource(
                    if (activeTarget == DomainDialogTarget.IMAGE_HOST) {
                        R.string.manga_settings_custom_image_title
                    } else {
                        R.string.manga_settings_custom_api_title
                    },
                ),
                message = stringResource(
                    if (activeTarget == DomainDialogTarget.IMAGE_HOST) {
                        R.string.manga_settings_custom_image_desc
                    } else {
                        R.string.manga_settings_custom_api_desc
                    },
                ),
                onDismissRequest = { editingTarget = null },
                onDismissFinished = {
                    if (editingTarget == null) {
                        retainedTarget = null
                        domainError = null
                    }
                },
                confirmAction = CouiDialogAction(
                    text = stringResource(R.string.action_save),
                    style = CouiButtonStyle.Primary,
                    onClick = {
                        val target = editingTarget
                        if (target != null) {
                            val raw = domainTextState.text.toString()
                            val validation = MangaConfig.validateOrigin(raw)
                            validation.fold(
                                onSuccess = { normalized ->
                                    MangaConfigStore.update(appContext) { cur ->
                                        if (target == DomainDialogTarget.API) {
                                            cur.copy(customApiDomain = normalized)
                                        } else {
                                            cur.copy(customImageHost = normalized)
                                        }
                                    }
                                    domainError = null
                                    editingTarget = null
                                },
                                onFailure = { err ->
                                    domainError = err.message
                                },
                            )
                        }
                    },
                ),
                dismissAction = CouiDialogAction(
                    text = stringResource(R.string.action_cancel),
                    onClick = { editingTarget = null },
                ),
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                    TextField(
                        state = domainTextState,
                        placeholder = "https://example.com",
                        title = stringResource(
                            if (activeTarget == DomainDialogTarget.IMAGE_HOST) {
                                R.string.manga_settings_custom_image_hint
                            } else {
                                R.string.manga_settings_custom_api_hint
                            },
                        ),
                        minLines = 1,
                        maxLines = 1,
                        keyboardOptions = MangaDomainKeyboardOptions,
                        modifier = Modifier.fillMaxWidth(),
                        )
                        EtaDivider()
                    }
                    if (activeTarget == DomainDialogTarget.API) {
                        EtaText(
                            text = stringResource(R.string.manga_settings_custom_api_security_note),
                            style = EtaTheme.textStyles.footnote1,
                            color = StatusWarning,
                        )
                    }
                    domainError?.let { err ->
                        EtaText(
                            text = err,
                            style = EtaTheme.textStyles.footnote1,
                            color = StatusError,
                        )
                    }
                    if (domainTextState.text.isNotBlank()) {
                        EtaButton(
                            onClick = {
                                val target = editingTarget
                                if (target != null) {
                                    MangaConfigStore.update(appContext) { cur ->
                                        if (target == DomainDialogTarget.API) {
                                            cur.copy(customApiDomain = "")
                                        } else {
                                            cur.copy(customImageHost = "")
                                        }
                                    }
                                    editingTarget = null
                                }
                            },
                            style = CouiButtonStyle.Secondary,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            CouiText(
                                text = stringResource(R.string.manga_settings_clear_override),
                                kind = CouiTextKind.Button,
                            )
                        }
                    }
                }
            }

            // 清理漫画缓存确认弹窗
            EtaConfirmDialog(
                visible = showClearCacheDialog,
                title = stringResource(R.string.manga_settings_cache_clear_confirm_title),
                message = stringResource(R.string.manga_settings_cache_clear_confirm_msg),
                confirmText = stringResource(R.string.manga_settings_cache_clear_title),
                destructive = true,
                onConfirm = {
                    showClearCacheDialog = false
                    coroutineScope.launch {
                        withContext(Dispatchers.IO) {
                            MangaRuntime.get(appContext).clearAllCaches()
                        }
                        usedCacheBytes = 0L
                        Toast.makeText(
                            appContext,
                            appContext.getString(R.string.manga_settings_cache_cleared),
                            Toast.LENGTH_SHORT,
                        ).show()
                    }
                },
                onDismissRequest = { showClearCacheDialog = false },
                cancelText = stringResource(R.string.action_cancel),
            )
        },
    ) {
        item(key = "section_account") {
            EtaSettingsGroup(title = stringResource(R.string.manga_settings_group_account)) {
                val acc = account
                when {
                    acc == null -> {
                        if (loadFailure == MangaVaultLoadFailure.TRANSIENT_KEYSTORE_ERROR) {
                            MangaSettingsRow(
                                title = stringResource(R.string.manga_settings_account_vault_unavailable_title),
                                summary = stringResource(R.string.manga_settings_account_vault_unavailable_summary),
                                icon = EtaIcons.Warning,
                                iconTint = StatusWarning,
                                enabled = !retryingVault,
                                onClick = {
                                    if (!retryingVault) {
                                        retryingVault = true
                                        coroutineScope.launch {
                                            val restored = withContext(Dispatchers.IO) {
                                                MangaRuntime.get(appContext).retryRestoreSessionFromStore()
                                            }
                                            retryingVault = false
                                            Toast.makeText(
                                                appContext,
                                                appContext.getString(
                                                    if (restored) {
                                                        R.string.manga_settings_account_vault_retry_ok
                                                    } else {
                                                        R.string.manga_settings_account_vault_retry_failed
                                                    },
                                                ),
                                                Toast.LENGTH_SHORT,
                                            ).show()
                                        }
                                    }
                                },
                            )
                            EtaDivider(startIndent = EtaIconSizes.LeadingDividerIndent)
                        }
                        MangaSettingsRow(
                            title = stringResource(R.string.manga_settings_account_login_title),
                            summary = stringResource(R.string.manga_settings_account_login_summary),
                            icon = EtaIcons.Login,
                            onClick = {
                                usernameState = TextFieldState("")
                                rememberPassword = true
                                clearPasswordMemory()
                                loginError = null
                                showLoginDialog = true
                            },
                        )
                    }
                    acc.expired -> {
                        MangaSettingsRow(
                            title = stringResource(
                                R.string.manga_settings_account_expired_title,
                                acc.username.ifBlank { "JM#${acc.uid}" },
                            ),
                            summary = if (sessionValidating) {
                                stringResource(R.string.manga_settings_account_session_verifying)
                            } else {
                                stringResource(R.string.manga_settings_account_expired_summary)
                            },
                            icon = EtaIcons.Warning,
                            iconTint = StatusWarning,
                            onClick = {
                                usernameState = TextFieldState(acc.username)
                                rememberPassword = true
                                clearPasswordMemory()
                                loginError = null
                                showLoginDialog = true
                            },
                        )
                        EtaDivider(startIndent = EtaIconSizes.LeadingDividerIndent)
                        MangaSettingsRow(
                            title = stringResource(R.string.manga_settings_account_logout_title),
                            summary = stringResource(R.string.manga_settings_account_logout_summary),
                            icon = EtaIcons.Logout,
                            onClick = { showLogoutDialog = true },
                        )
                    }
                    else -> {
                        MangaSettingsRow(
                            title = acc.username.ifBlank { "JM#${acc.uid}" },
                            summary = if (sessionValidating) {
                                stringResource(R.string.manga_settings_account_session_verifying)
                            } else {
                                stringResource(
                                    R.string.manga_settings_account_profile_summary,
                                    acc.level,
                                    acc.coin,
                                    acc.albumFavorites,
                                    acc.albumFavoritesMax,
                                )
                            },
                            icon = EtaIcons.AccountCircle,
                            iconTint = EtaTheme.colors.primary,
                        )
                        EtaDivider(startIndent = EtaIconSizes.LeadingDividerIndent)
                        MangaSettingsRow(
                            title = stringResource(R.string.manga_settings_account_checkin_title),
                            summary = when {
                                checkingIn -> stringResource(R.string.manga_settings_account_checkin_running)
                                !checkinMessage.isNullOrBlank() -> checkinMessage!!
                                else -> stringResource(R.string.manga_settings_account_checkin_summary)
                            },
                            icon = EtaIcons.EventAvailable,
                            enabled = !checkingIn,
                            onClick = {
                                if (!checkingIn) {
                                    checkingIn = true
                                    coroutineScope.launch {
                                        val res = runCatching {
                                            withContext(Dispatchers.IO) {
                                                MangaRuntime.get(appContext).dailyCheckin()
                                            }
                                        }
                                        checkingIn = false
                                        res.fold(
                                            onSuccess = { chk ->
                                                checkinMessage = chk.message
                                                Toast.makeText(appContext, chk.message, Toast.LENGTH_SHORT).show()
                                                // 签到刚刚验证过登录态有效，此处仅尽力刷新金币与经验值，绝不因偶发波动反标会话过期
                                                launch(Dispatchers.IO) {
                                                    runCatching {
                                                        MangaRuntime.get(appContext)
                                                            .refreshAccount(markExpiredOnAuthFailure = false)
                                                    }
                                                }
                                            },
                                            onFailure = { err ->
                                                val errText = mangaAccountErrorText(
                                                    appContext,
                                                    err,
                                                    R.string.manga_settings_account_checkin_failed,
                                                )
                                                checkinMessage = errText
                                                Toast.makeText(appContext, errText, Toast.LENGTH_SHORT).show()
                                            },
                                        )
                                    }
                                }
                            },
                        )
                        EtaDivider(startIndent = EtaIconSizes.LeadingDividerIndent)
                        MangaSettingsRow(
                            title = stringResource(R.string.manga_settings_account_refresh_title),
                            summary = stringResource(R.string.manga_settings_account_refresh_summary),
                            icon = EtaIcons.Refresh,
                            enabled = !refreshingAccount,
                            onClick = {
                                if (!refreshingAccount) {
                                    refreshingAccount = true
                                    coroutineScope.launch {
                                        val res = runCatching {
                                            withContext(Dispatchers.IO) {
                                                MangaRuntime.get(appContext).refreshAccount()
                                            }
                                        }
                                        refreshingAccount = false
                                        res.fold(
                                            onSuccess = {
                                                Toast.makeText(
                                                    appContext,
                                                    appContext.getString(R.string.manga_settings_account_refresh_done),
                                                    Toast.LENGTH_SHORT,
                                                ).show()
                                            },
                                            onFailure = { err ->
                                                Toast.makeText(
                                                    appContext,
                                                    mangaAccountErrorText(
                                                        appContext,
                                                        err,
                                                        R.string.manga_settings_account_refresh_failed,
                                                    ),
                                                    Toast.LENGTH_SHORT,
                                                ).show()
                                            },
                                        )
                                    }
                                }
                            },
                        )
                        EtaDivider(startIndent = EtaIconSizes.LeadingDividerIndent)
                        MangaSettingsRow(
                            title = stringResource(R.string.manga_settings_account_logout_title),
                            summary = stringResource(R.string.manga_settings_account_logout_summary),
                            icon = EtaIcons.Logout,
                            iconTint = StatusError,
                            onClick = { showLogoutDialog = true },
                        )
                    }
                }
            }
        }

        item(key = "section_network") {
            EtaSettingsGroup(title = stringResource(R.string.manga_settings_group_network)) {
                MangaSettingsRow(
                    title = stringResource(R.string.manga_settings_custom_api_title),
                    summary = config.customApiDomain.ifBlank {
                        stringResource(R.string.manga_settings_custom_api_empty)
                    },
                    icon = EtaIcons.Cloud,
                    onClick = {
                        domainTextState = TextFieldState(config.customApiDomain)
                        domainError = null
                        editingTarget = DomainDialogTarget.API
                    },
                )
                EtaDivider(startIndent = EtaIconSizes.LeadingDividerIndent)
                MangaSettingsRow(
                    title = stringResource(R.string.manga_settings_custom_image_title),
                    summary = config.customImageHost.ifBlank {
                        stringResource(R.string.manga_settings_custom_image_empty)
                    },
                    icon = EtaIcons.Image,
                    onClick = {
                        domainTextState = TextFieldState(config.customImageHost)
                        domainError = null
                        editingTarget = DomainDialogTarget.IMAGE_HOST
                    },
                )
                EtaDivider(startIndent = EtaIconSizes.LeadingDividerIndent)
                MangaSettingsRow(
                    title = stringResource(R.string.manga_settings_test_title),
                    summary = connectivitySummary,
                    icon = EtaIcons.NetworkCheck,
                    enabled = !testingConnectivity,
                    onClick = {
                        if (!testingConnectivity) {
                            testingConnectivity = true
                            coroutineScope.launch {
                                val result = MangaConnectivityTester.testAndRecord(appContext)
                                latestTestResult = result
                                testingConnectivity = false
                            }
                        }
                    },
                )
            }
        }

        item(key = "section_reading") {
            EtaSettingsGroup(title = stringResource(R.string.manga_settings_group_reading)) {
                EtaDropdownPreference(
                    title = stringResource(R.string.manga_settings_reading_mode_title),
                    items = readingModeLabels.map { EtaDropdownItem(text = it) },
                    selectedIndex = config.readingModeEnum.ordinal,
                    onSelectedIndexChange = { idx ->
                        readingModes.getOrNull(idx)?.let { mode ->
                            MangaConfigStore.update(appContext) {
                                it.copy(defaultReadingMode = mode.wireValue)
                            }
                        }
                    },
                )
                EtaDivider(startIndent = EtaIconSizes.LeadingDividerIndent)
                EtaDropdownPreference(
                    title = stringResource(R.string.manga_settings_cache_limit_title),
                    items = cacheOptionLabels.map { EtaDropdownItem(text = it) },
                    selectedIndex = selectedCacheIndex,
                    onSelectedIndexChange = { idx ->
                        cacheOptionsMb.getOrNull(idx)?.let { mb ->
                            MangaConfigStore.update(appContext) {
                                it.copy(maxDiskCacheMb = mb)
                            }
                            coroutineScope.launch {
                                val updatedBytes = withContext(Dispatchers.IO) {
                                    val repo = MangaRuntime.get(appContext)
                                    repo.diskCache.evictToLimit()
                                    repo.usedCacheBytes()
                                }
                                usedCacheBytes = updatedBytes
                            }
                        }
                    },
                )
                EtaDivider(startIndent = EtaIconSizes.LeadingDividerIndent)
                MangaSettingsRow(
                    title = stringResource(R.string.manga_settings_cache_clear_title),
                    summary = stringResource(
                        R.string.manga_settings_cache_used,
                        formatByteSize(usedCacheBytes),
                    ),
                    icon = EtaIcons.CleaningServices,
                    onClick = { showClearCacheDialog = true },
                )
            }
        }
    }
}

@Composable
private fun MangaSettingsRow(
    title: String,
    icon: ImageVector,
    summary: String? = null,
    iconTint: Color = Color.Unspecified,
    enabled: Boolean = true,
    onClick: (() -> Unit)? = null,
) {
    val dark = CouiTheme.isDark
    val colors = EtaTheme.colors
    // 默认取扩展类别饱和紫（与 ExtensionHub 入口同色系）；显式 iconTint 的状态行不变。
    val resolvedTint = iconTint.takeIf { it.isSpecified }
        ?: if (enabled) {
            EtaIconCategory.Extension.glyphColor(EtaTheme.isDark)
        } else {
            colors.disabledOnSurface
        }
    Item(
        modifier = Modifier.fillMaxWidth(),
        iconSize = EtaIconSizes.LeadingTile,
        icon = {
            EtaIcon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(EtaIconSizes.LeadingGlyph),
                tint = resolvedTint,
            )
        },
        title = { EtaItemTitle(text = title, enabled = enabled) },
        summary = summary?.takeIf { it.isNotBlank() }?.let { text ->
            { EtaItemSummary(text = text, enabled = enabled, maxLines = 3) }
        },
        trailing = {
            if (onClick != null) {
                EtaIcon(
                    imageVector = EtaIcons.ChevronForward,
                    contentDescription = null,
                    modifier = Modifier.size(EtaIconSizes.Inline),
                    tint = if (enabled) colors.onSurfaceVariantActions else colors.disabledOnSurface,
                )
            }
        },
        onClick = if (enabled) onClick else null,
        enabled = enabled,
        dark = dark,
    )
}

private val MangaSecretKeyboardOptions = KeyboardOptions(
    autoCorrectEnabled = false,
    keyboardType = KeyboardType.Ascii,
)

private val MangaDomainKeyboardOptions = KeyboardOptions(
    autoCorrectEnabled = false,
    keyboardType = KeyboardType.Uri,
)

/**
 * 账号相关错误按 [MangaException.code] 映射三语文案，不再直接展示硬编码中文 err.message：
 * 凭据被拒 / 网络或节点不可用 / 通用失败（[fallbackRes]）。
 */
private fun mangaAccountErrorText(context: Context, err: Throwable, fallbackRes: Int): String {
    val res = when ((err as? MangaException)?.code) {
        MangaErrorCode.AUTH_ERROR,
        MangaErrorCode.AUTH_REQUIRED,
        MangaErrorCode.INVALID_ARGUMENT -> R.string.manga_settings_account_login_credential_error
        MangaErrorCode.NETWORK,
        MangaErrorCode.DOMAIN_UNAVAILABLE,
        MangaErrorCode.HTTP_ERROR -> R.string.manga_settings_account_login_network_error
        else -> fallbackRes
    }
    return context.getString(res)
}

private fun formatByteSize(bytes: Long): String {
    if (bytes < 1024L) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return String.format(Locale.US, "%.1f KB", kb)
    val mb = kb / 1024.0
    if (mb < 1024.0) return String.format(Locale.US, "%.1f MB", mb)
    val gb = mb / 1024.0
    return String.format(Locale.US, "%.2f GB", gb)
}
