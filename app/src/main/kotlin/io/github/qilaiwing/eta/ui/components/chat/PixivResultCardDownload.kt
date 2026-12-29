package io.github.qilaiwing.eta.ui.components.chat

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import io.github.qilaiwing.eta.R
import io.github.qilaiwing.eta.agent.pixiv.PixivCardBookmark
import io.github.qilaiwing.eta.agent.pixiv.PixivCardDownload
import io.github.qilaiwing.eta.ui.coui.EtaArtifactKind
import io.github.qilaiwing.eta.ui.coui.EtaArtifactRow
import io.github.qilaiwing.eta.ui.coui.EtaArtifactStatus
import io.github.qilaiwing.eta.ui.coui.EtaIconCategory
import io.github.qilaiwing.eta.ui.coui.EtaIcons
import io.github.qilaiwing.eta.ui.coui.formatArtifactSize

/**
 * Pixiv 下载完成 / 收藏完成：产出物行规格，嵌入 Pixiv 大卡 shell 内（embedded 无自有外壳），
 * 下载行整卡可点打开首个文件。
 */
@Composable
internal fun PixivDownloadCardBody(
    download: PixivCardDownload,
    onOpenFile: (contentUri: String, mimeType: String) -> Unit,
) {
    val savedSummary = stringResource(
        R.string.pixiv_card_saved_summary,
        download.pageCount,
        formatArtifactSize(download.totalBytes),
        download.relativeDir,
    )
    EtaArtifactRow(
        kind = EtaArtifactKind.Pixiv,
        title = download.title.ifBlank { "Pixiv #${download.illustId}" },
        subtitle = listOf(
            stringResource(R.string.pixiv_card_title_download),
            savedSummary,
            download.firstFileName.takeIf { it.isNotBlank() },
        ).filterNotNull().joinToString(" · "),
        badge = "#${download.illustId}",
        status = EtaArtifactStatus.Success,
        embedded = true,
        onClick = if (download.firstContentUri.isNotBlank()) {
            { onOpenFile(download.firstContentUri, download.firstMimeType) }
        } else {
            null
        },
    )
}

@Composable
internal fun PixivBookmarkDoneBody(bookmark: PixivCardBookmark) {
    EtaArtifactRow(
        icon = EtaIcons.Favorites,
        category = EtaIconCategory.Extension,
        title = stringResource(R.string.pixiv_card_title_bookmark),
        subtitle = listOf(
            bookmark.message.ifBlank {
                stringResource(R.string.pixiv_card_bookmark_done_default)
            },
            "#${bookmark.illustId}",
        ).joinToString(" · "),
        status = EtaArtifactStatus.Success,
        embedded = true,
    )
}
