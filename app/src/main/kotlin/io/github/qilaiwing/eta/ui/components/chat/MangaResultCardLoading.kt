package io.github.qilaiwing.eta.ui.components.chat

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import io.github.qilaiwing.eta.R
import io.github.qilaiwing.eta.ui.coui.EtaArtifactKind
import io.github.qilaiwing.eta.ui.coui.EtaArtifactRow
import io.github.qilaiwing.eta.ui.coui.EtaArtifactStatus
import kotlinx.coroutines.delay

/** 禁漫运行占位：产出物状态行（生成中徽标带转圈 + 已耗时副标题）。 */
@Composable
internal fun MangaLoadingCard(
    messageId: String,
    isDownload: Boolean,
    maxCardWidth: Dp,
) {
    var elapsedSeconds by remember(messageId) { mutableIntStateOf(0) }
    LaunchedEffect(messageId) {
        while (true) {
            delay(1_000L)
            elapsedSeconds += 1
        }
    }
    EtaArtifactRow(
        kind = if (isDownload) EtaArtifactKind.Download else EtaArtifactKind.Manga,
        title = stringResource(
            if (isDownload) {
                R.string.manga_card_downloading
            } else {
                R.string.manga_card_loading
            },
        ),
        subtitle = if (elapsedSeconds > 0) {
            stringResource(
                if (isDownload) {
                    R.string.manga_card_downloading_elapsed
                } else {
                    R.string.manga_card_loading_elapsed
                },
                elapsedSeconds,
            )
        } else {
            null
        },
        status = EtaArtifactStatus.Generating,
        modifier = Modifier
            .widthIn(max = maxCardWidth)
            .fillMaxWidth(),
    )
}
