package io.github.qilaiwing.eta.ui.components.chat

import io.github.qilaiwing.eta.ui.coui.EtaLoadingIndicator

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.qilaiwing.eta.R
import io.github.qilaiwing.eta.ui.components.rememberDrawPhasePulse
import io.github.qilaiwing.eta.agent.pixiv.PixivActivityPayload
import io.github.qilaiwing.eta.ui.model.ToolActivityMessageUi
import io.github.qilaiwing.eta.ui.model.ToolActivityStatusUi
import io.github.qilaiwing.eta.ui.screens.pixiv.PixivSettingsActivity
import io.github.qilaiwing.eta.ui.screens.pixiv.PixivViewerActivity
import io.github.qilaiwing.eta.ui.coui.EtaArtifactCardShell
import io.github.qilaiwing.eta.ui.coui.EtaArtifactKind
import io.github.qilaiwing.eta.ui.coui.EtaArtifactRow
import io.github.qilaiwing.eta.ui.coui.EtaArtifactStatus
import io.github.qilaiwing.eta.ui.coui.EtaText
import io.github.qilaiwing.eta.ui.coui.EtaTheme

/**
 * 聊天流中的原生 Pixiv 结果卡片（脱离工作过程折叠条，直接呈现在对话正文）。
 *
 * 支持形态：
 * - Running：呼吸渐变加载占位；
 * - 列表牌堆（search / ranking / artist / related / bookmarks）：接入 [DimensionDeckCard]（居中纵版牌堆，支持水平滑切与两级零 Token 分页），点击直达全屏看图；
 * - 单作品详情卡（illust）：预览图、标题、画师、统计、标签与全屏看图入口；
 * - 下载完成卡（download）：保存摘要与打开文件入口；
 * - 收藏结果 / 取消收藏确认卡（bookmark）：取消收藏接入仓库级 [io.github.qilaiwing.eta.agent.pixiv.PixivConfirmActionStore]；
 * - 未登录引导 / 错误卡：直达 [PixivSettingsActivity]。
 */
@Composable
internal fun PixivResultCard(
    message: ToolActivityMessageUi,
    assistantOverlay: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val appContext = remember(context) { context.applicationContext }
    val payload = remember(message.command) { PixivActivityPayload.decodeOrNull(message.command) }

    val horizontalPad = if (assistantOverlay) 14.dp else 20.dp
    val maxWidth = if (assistantOverlay) 300.dp else 380.dp

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalPad, vertical = 6.dp),
    ) {
        EtaArtifactCardShell(
            modifier = Modifier
                .widthIn(max = maxWidth)
                .fillMaxWidth(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(
                if (assistantOverlay) 11.dp else 14.dp,
            ),
        ) {
            // 状态优先于 payload：运行必占位、失败/取消/未知必状态卡，
            // 不让残留 payload 把终态渲染成正常结果。
            when {
            message.status == ToolActivityStatusUi.Running -> {
                PixivRunningPlaceholder(
                    label = message.argumentsSummary.ifBlank { stringResource(R.string.pixiv_card_running_default) },
                )
            }

            message.status == ToolActivityStatusUi.Failed -> {
                PixivErrorCardBody(
                    title = payload?.let { headerTitleForAction(it.action) }
                        ?: stringResource(R.string.pixiv_card_title_search),
                    message = payload?.errorMessage?.takeIf { it.isNotBlank() }
                        ?: message.outcomeLine()
                        ?: message.resultSummary
                        ?: message.argumentsSummary.ifBlank {
                            stringResource(R.string.pixiv_card_request_failed)
                        },
                    authRequired = payload?.authRequired == true,
                    onOpenSettings = { PixivSettingsActivity.launch(context) },
                )
            }

            message.status == ToolActivityStatusUi.Cancelled -> {
                EtaArtifactRow(
                    kind = EtaArtifactKind.Pixiv,
                    title = payload?.let { headerTitleForAction(it.action) }
                        ?: stringResource(R.string.pixiv_card_title_search),
                    subtitle = message.outcomeLine() ?: message.argumentsSummary
                        .takeIf { it.isNotBlank() },
                    status = EtaArtifactStatus.Cancelled,
                    embedded = true,
                )
            }

            message.status == ToolActivityStatusUi.Unknown -> {
                PixivErrorCardBody(
                    title = payload?.let { headerTitleForAction(it.action) }
                        ?: stringResource(R.string.pixiv_card_title_search),
                    message = payload?.errorMessage?.takeIf { it.isNotBlank() }
                        ?: message.outcomeLine()
                        ?: stringResource(R.string.tool_status_unknown),
                    authRequired = payload?.authRequired == true,
                    onOpenSettings = { PixivSettingsActivity.launch(context) },
                )
            }

            payload == null -> {
                PixivErrorCardBody(
                    title = stringResource(R.string.pixiv_card_title_search),
                    message = message.argumentsSummary.ifBlank { stringResource(R.string.pixiv_card_parse_error) },
                    authRequired = false,
                    onOpenSettings = { PixivSettingsActivity.launch(context) },
                )
            }

            payload.confirmRequired && payload.bookmark != null -> {
                PixivRemoveBookmarkConfirmBody(
                    messageId = message.id,
                    bookmark = payload.bookmark,
                    appContext = appContext,
                    onOpenSettings = { PixivSettingsActivity.launch(context) },
                )
            }

            payload.authRequired || payload.errorMessage.isNotBlank() -> {
                PixivErrorCardBody(
                    title = headerTitleForAction(payload.action),
                    message = payload.errorMessage.ifBlank {
                        message.argumentsSummary.ifBlank { stringResource(R.string.pixiv_card_request_failed) }
                    },
                    authRequired = payload.authRequired,
                    onOpenSettings = { PixivSettingsActivity.launch(context) },
                )
            }

            payload.action == PixivActivityPayload.ACTION_DOWNLOAD && payload.download != null -> {
                PixivDownloadCardBody(
                    download = payload.download,
                    onOpenFile = { uriStr, mime ->
                        runCatching {
                            val intent = Intent(Intent.ACTION_VIEW).apply {
                                setDataAndType(Uri.parse(uriStr), mime.ifBlank { "image/*" })
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                            context.startActivity(intent)
                        }.onFailure {
                            Toast.makeText(
                                appContext,
                                appContext.getString(R.string.pixiv_card_open_file_failed),
                                Toast.LENGTH_SHORT,
                            ).show()
                        }
                    },
                )
            }

            payload.action == PixivActivityPayload.ACTION_BOOKMARK && payload.bookmark != null -> {
                PixivBookmarkDoneBody(bookmark = payload.bookmark)
            }

            payload.action == PixivActivityPayload.ACTION_ILLUST && payload.detail != null -> {
                PixivSingleIllustCardBody(
                    detail = payload.detail,
                    appContext = appContext,
                    onOpenViewer = { PixivViewerActivity.launch(context, payload.detail.id) },
                )
            }

            else -> {
                PixivGridCardBody(
                    messageId = message.id,
                    payload = payload,
                    assistantOverlay = assistantOverlay,
                    appContext = appContext,
                    onOpenIllust = { illustId -> PixivViewerActivity.launch(context, illustId) },
                )
            }
        }
        }
    }
}

@Composable
private fun PixivRunningPlaceholder(label: String) {
    val pulse = rememberDrawPhasePulse(active = true, minAlpha = 0.35f, maxAlpha = 0.85f, periodMs = 1_700)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
    ) {
        EtaLoadingIndicator(size = 18.dp)
        EtaText(
            text = label,
            style = EtaTheme.textStyles.body2,
            color = EtaTheme.colors.onSurfaceVariantSummary,
            modifier = Modifier.graphicsLayer { alpha = pulse?.value ?: 0.85f },
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
