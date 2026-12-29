package io.github.qilaiwing.eta.ui.screens.channel

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.itos.coui.button.CouiButtonStyle
import com.itos.coui.textfield.TextField
import io.github.qilaiwing.eta.R
import io.github.qilaiwing.eta.agent.channel.wechat.QrCodeEncoder
import io.github.qilaiwing.eta.agent.channel.wechat.WechatAccountStore
import io.github.qilaiwing.eta.agent.channel.wechat.WechatApiClient
import io.github.qilaiwing.eta.agent.channel.wechat.WechatChannelHost
import io.github.qilaiwing.eta.agent.channel.wechat.WechatProtocol
import io.github.qilaiwing.eta.ui.components.ScaffoldPage
import io.github.qilaiwing.eta.ui.coui.EtaButton
import io.github.qilaiwing.eta.ui.coui.EtaConfirmDialog
import io.github.qilaiwing.eta.ui.coui.EtaDivider
import io.github.qilaiwing.eta.ui.coui.EtaIconCategory
import io.github.qilaiwing.eta.ui.coui.EtaIconSizes
import io.github.qilaiwing.eta.ui.coui.EtaIcons
import io.github.qilaiwing.eta.ui.coui.EtaInfoItem
import io.github.qilaiwing.eta.ui.coui.EtaNavItem
import io.github.qilaiwing.eta.ui.coui.EtaSettingsGroup
import io.github.qilaiwing.eta.ui.coui.EtaSwitchItem
import io.github.qilaiwing.eta.ui.coui.EtaText
import io.github.qilaiwing.eta.ui.coui.EtaTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

/**
 * 微信渠道页：扫码登录（App 内渲染二维码 + 状态长轮询）、账号信息、
 * 启停开关、白名单策略与退出登录。
 */
@Composable
internal fun WechatChannelScreen(
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    LaunchedEffect(Unit) {
        WechatAccountStore.init(context)
    }
    val account by WechatAccountStore.state.collectAsStateWithLifecycle()
    val hostStatus by WechatChannelHost.status.collectAsStateWithLifecycle()
    val lastError by WechatChannelHost.lastError.collectAsStateWithLifecycle()
    var confirmLogout by remember { mutableStateOf(false) }
    val needsLogin = !account.loggedIn || account.tokenExpired

    ScaffoldPage(
        title = stringResource(R.string.wechat_channel_title),
        onBack = onBack,
        overlay = {
            EtaConfirmDialog(
                visible = confirmLogout,
                title = stringResource(R.string.wechat_logout_confirm_title),
                message = stringResource(R.string.wechat_logout_confirm_message),
                confirmText = stringResource(R.string.wechat_logout),
                cancelText = stringResource(R.string.action_cancel),
                destructive = true,
                onConfirm = {
                    confirmLogout = false
                    WechatChannelHost.logout(context)
                },
                onDismissRequest = { confirmLogout = false },
            )
        },
    ) {
        if (needsLogin) {
            item(key = "login") {
                WechatLoginSection(
                    tokenExpired = account.tokenExpired,
                    baseUrl = account.baseUrl,
                )
            }
        } else {
            item(key = "account") {
                EtaSettingsGroup(title = stringResource(R.string.wechat_account_title)) {
                    EtaInfoItem(
                        icon = EtaIcons.Ok,
                        iconCategory = EtaIconCategory.Permission,
                        title = stringResource(R.string.wechat_status_logged_in),
                        summary = hostStatusText(hostStatus),
                    )
                    EtaDivider(startIndent = EtaIconSizes.LeadingDividerIndent)
                    EtaInfoItem(
                        title = stringResource(R.string.wechat_account_user_id),
                        summary = account.ilinkUserId,
                    )
                    EtaDivider(startIndent = EtaIconSizes.LeadingDividerIndent)
                    EtaInfoItem(
                        title = stringResource(R.string.wechat_account_bot_id),
                        summary = account.ilinkBotId,
                    )
                    if (!lastError.isNullOrBlank()) {
                        EtaDivider(startIndent = EtaIconSizes.LeadingDividerIndent)
                        EtaInfoItem(
                            icon = EtaIcons.Warning,
                            iconCategory = EtaIconCategory.Warning,
                            title = lastError.orEmpty(),
                        )
                    }
                }
            }
            item(key = "controls") {
                EtaSettingsGroup {
                    EtaSwitchItem(
                        icon = EtaIcons.NewMessage,
                        iconCategory = EtaIconCategory.Permission,
                        title = stringResource(R.string.wechat_enable_title),
                        summary = stringResource(R.string.wechat_enable_summary),
                        checked = account.enabled,
                        onCheckedChange = { enabled ->
                            WechatChannelHost.setEnabled(context, enabled)
                        },
                    )
                    EtaDivider(startIndent = EtaIconSizes.LeadingDividerIndent)
                    EtaSwitchItem(
                        icon = EtaIcons.SharedMembers,
                        iconCategory = EtaIconCategory.Warning,
                        title = stringResource(R.string.wechat_allow_others_title),
                        summary = stringResource(R.string.wechat_allow_others_summary),
                        checked = account.allowOthers,
                        onCheckedChange = { allow ->
                            WechatAccountStore.setAllowOthers(allow)
                        },
                    )
                }
            }
            item(key = "logout") {
                EtaSettingsGroup {
                    EtaNavItem(
                        icon = EtaIcons.Logout,
                        iconCategory = EtaIconCategory.Danger,
                        title = stringResource(R.string.wechat_logout),
                        showChevron = false,
                        onClick = { confirmLogout = true },
                    )
                }
            }
        }
        item(key = "notice") {
            EtaSettingsGroup(title = stringResource(R.string.wechat_notice_title)) {
                // 说明为长文本，EtaInfoItem 标题最多两行，故直接用正文排版
                EtaText(
                    text = stringResource(R.string.wechat_notice_body),
                    color = EtaTheme.colors.onSurfaceVariantSummary,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                )
            }
        }
    }
}

@Composable
private fun hostStatusText(status: WechatChannelHost.Status): String = stringResource(
    when (status) {
        WechatChannelHost.Status.RUNNING -> R.string.wechat_status_running
        WechatChannelHost.Status.PROCESSING -> R.string.wechat_status_processing
        WechatChannelHost.Status.BACKOFF -> R.string.wechat_status_backoff
        WechatChannelHost.Status.TOKEN_EXPIRED -> R.string.wechat_token_expired
        WechatChannelHost.Status.STOPPED -> R.string.wechat_status_stopped
    },
)

/**
 * 扫码登录区：取二维码 -> App 内渲染 -> 长轮询状态；
 * 过期自动刷新，need_verifycode 时显示验证码输入，confirmed 后落盘并自动启用渠道。
 */
@Composable
private fun WechatLoginSection(
    tokenExpired: Boolean,
    baseUrl: String,
) {
    val context = LocalContext.current
    val api = remember { WechatApiClient() }
    var qrContent by remember { mutableStateOf<String?>(null) }
    var qrStatus by remember { mutableStateOf(WechatProtocol.QrStatus.WAIT) }
    var loginFailed by remember { mutableStateOf(false) }
    var refreshKey by remember { mutableIntStateOf(0) }
    var submittedVerifyCode by remember { mutableStateOf<String?>(null) }
    val verifyCodeState = remember { TextFieldState() }

    LaunchedEffect(refreshKey) {
        loginFailed = false
        qrStatus = WechatProtocol.QrStatus.WAIT
        submittedVerifyCode = null
        while (true) {
            val qr = try {
                val existingToken = WechatAccountStore.botToken()
                api.fetchQrCode(
                    baseUrl = baseUrl,
                    localTokens = listOfNotNull(existingToken.takeIf { it.isNotBlank() }),
                )
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Throwable) {
                loginFailed = true
                return@LaunchedEffect
            }
            qrContent = qr.imageContent
            var expired = false
            while (!expired) {
                val result = try {
                    api.pollQrStatus(
                        baseUrl = baseUrl,
                        qrcode = qr.qrcode,
                        verifyCode = submittedVerifyCode,
                    )
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (failure: Throwable) {
                    delay(QR_POLL_RETRY_MS)
                    continue
                }
                qrStatus = result.status
                when (result.status) {
                    WechatProtocol.QrStatus.CONFIRMED -> {
                        if (result.botToken.isBlank()) {
                            loginFailed = true
                            return@LaunchedEffect
                        }
                        WechatAccountStore.saveLogin(
                            botToken = result.botToken,
                            baseUrl = result.baseUrl,
                            ilinkBotId = result.ilinkBotId,
                            ilinkUserId = result.ilinkUserId,
                        )
                        // 扫码即表达连接意图，登录成功直接启用渠道
                        WechatChannelHost.setEnabled(context, enabled = true)
                        return@LaunchedEffect
                    }
                    WechatProtocol.QrStatus.EXPIRED -> expired = true
                    else -> delay(QR_POLL_INTERVAL_MS)
                }
            }
            // 二维码过期：稍候自动取新码
            delay(QR_REFRESH_DELAY_MS)
        }
    }

    EtaSettingsGroup(title = stringResource(R.string.wechat_login_title)) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (tokenExpired) {
                EtaText(
                    text = stringResource(R.string.wechat_token_expired),
                    color = EtaTheme.colors.error,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(12.dp))
            }
            EtaText(
                text = stringResource(R.string.wechat_login_hint),
                color = EtaTheme.colors.onSurfaceVariantSummary,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(16.dp))
            val content = qrContent
            val matrix = remember(content) { content?.let(QrCodeEncoder::encode) }
            when {
                loginFailed -> {
                    EtaText(
                        text = stringResource(R.string.wechat_login_failed),
                        color = EtaTheme.colors.error,
                        textAlign = TextAlign.Center,
                    )
                }
                matrix != null -> QrCodeView(matrix)
                content != null -> {
                    EtaText(
                        text = stringResource(R.string.wechat_login_link_fallback),
                        color = EtaTheme.colors.onSurfaceVariantSummary,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(8.dp))
                    EtaText(text = content, textAlign = TextAlign.Center)
                }
                else -> {
                    Box(
                        modifier = Modifier
                            .size(220.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color.White),
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
            EtaText(
                text = stringResource(
                    when {
                        loginFailed -> R.string.wechat_login_failed
                        qrStatus == WechatProtocol.QrStatus.SCANNED ->
                            R.string.wechat_login_scanned
                        qrStatus == WechatProtocol.QrStatus.NEED_VERIFY_CODE ->
                            R.string.wechat_login_need_verify_code
                        qrStatus == WechatProtocol.QrStatus.EXPIRED ->
                            R.string.wechat_login_expired
                        else -> R.string.wechat_login_waiting
                    },
                ),
                color = EtaTheme.colors.onSurfaceVariantSummary,
                textAlign = TextAlign.Center,
            )
            if (qrStatus == WechatProtocol.QrStatus.NEED_VERIFY_CODE) {
                Spacer(Modifier.height(12.dp))
                TextField(
                    state = verifyCodeState,
                    title = stringResource(R.string.wechat_login_verify_code_hint),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 1,
                    maxLines = 1,
                )
                Spacer(Modifier.height(8.dp))
                EtaButton(
                    text = stringResource(R.string.wechat_login_verify_code_submit),
                    style = CouiButtonStyle.Primary,
                    onClick = {
                        submittedVerifyCode = verifyCodeState.text.toString().trim()
                    },
                )
            }
            Spacer(Modifier.height(12.dp))
            EtaButton(
                text = stringResource(R.string.wechat_login_refresh),
                onClick = { refreshKey++ },
            )
        }
    }
}

/** 二维码渲染：白底黑码 + 4 模块静区，深浅主题下都保证可扫。 */
@Composable
private fun QrCodeView(matrix: QrCodeEncoder.Matrix) {
    Canvas(
        modifier = Modifier
            .size(220.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Color.White),
    ) {
        val quietZone = 4
        val moduleCount = matrix.size + quietZone * 2
        val moduleSize = size.minDimension / moduleCount
        for (y in 0 until matrix.size) {
            for (x in 0 until matrix.size) {
                if (matrix.isDark(x, y)) {
                    drawRect(
                        color = Color.Black,
                        topLeft = Offset(
                            (x + quietZone) * moduleSize,
                            (y + quietZone) * moduleSize,
                        ),
                        size = Size(moduleSize + 0.5f, moduleSize + 0.5f),
                    )
                }
            }
        }
    }
}

private const val QR_POLL_INTERVAL_MS = 1_000L
private const val QR_POLL_RETRY_MS = 2_000L
private const val QR_REFRESH_DELAY_MS = 1_000L
