package io.github.qilaiwing.eta.ui.screens.channel

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.qilaiwing.eta.R
import io.github.qilaiwing.eta.agent.channel.wechat.WechatAccountStore
import io.github.qilaiwing.eta.agent.channel.wechat.WechatChannelHost
import io.github.qilaiwing.eta.ui.components.ScaffoldPage
import io.github.qilaiwing.eta.ui.coui.EtaIconCategory
import io.github.qilaiwing.eta.ui.coui.EtaIcons
import io.github.qilaiwing.eta.ui.coui.EtaNavItem
import io.github.qilaiwing.eta.ui.coui.EtaSettingsGroup
import io.github.qilaiwing.eta.ui.navigation.AppRoute

/**
 * 消息渠道列表页：每个外部消息平台一个独立渠道，会话彼此隔离。
 * 目前只有微信（iLink Bot），后续渠道在此并列添加。
 */
@Composable
internal fun MessageChannelsScreen(
    onNavigate: (AppRoute) -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    LaunchedEffect(Unit) {
        WechatAccountStore.init(context)
    }
    val account by WechatAccountStore.state.collectAsStateWithLifecycle()
    val hostStatus by WechatChannelHost.status.collectAsStateWithLifecycle()
    val wechatValue = when {
        account.tokenExpired -> stringResource(R.string.wechat_token_expired)
        !account.loggedIn -> stringResource(R.string.wechat_status_not_logged_in)
        hostStatus == WechatChannelHost.Status.RUNNING ||
            hostStatus == WechatChannelHost.Status.PROCESSING ->
            stringResource(R.string.wechat_status_running)
        account.enabled -> stringResource(R.string.wechat_status_backoff)
        else -> stringResource(R.string.wechat_status_stopped)
    }

    ScaffoldPage(
        title = stringResource(R.string.message_channels_title),
        onBack = onBack,
    ) {
        item(key = "channels") {
            EtaSettingsGroup(
                footer = stringResource(R.string.message_channels_footer),
            ) {
                EtaNavItem(
                    icon = EtaIcons.NewMessage,
                    iconCategory = EtaIconCategory.Permission,
                    title = stringResource(R.string.wechat_channel_title),
                    summary = stringResource(R.string.wechat_channel_summary),
                    value = wechatValue,
                    onClick = { onNavigate(AppRoute.WechatChannel) },
                )
            }
        }
    }
}
