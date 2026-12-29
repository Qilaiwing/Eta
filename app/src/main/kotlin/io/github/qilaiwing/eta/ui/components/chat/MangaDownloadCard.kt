package io.github.qilaiwing.eta.ui.components.chat

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.qilaiwing.eta.R
import io.github.qilaiwing.eta.agent.manga.MangaDownloadSummary
import io.github.qilaiwing.eta.agent.manga.MangaExportFormat
import io.github.qilaiwing.eta.ui.coui.EtaArtifactKind
import io.github.qilaiwing.eta.ui.coui.EtaArtifactRow
import io.github.qilaiwing.eta.ui.coui.formatArtifactSize
import java.util.Locale

/**
 * 禁漫下载完成卡：产出物行规格（封面左槽 + 标题 + 范围/页数/大小副标题 + 格式徽标），
 * 有 contentUri 时整卡可点打开文件。
 */
@Composable
internal fun MangaDownloadCard(
    summary: MangaDownloadSummary,
    maxCardWidth: Dp,
) {
    val context = LocalContext.current
    val appContext = remember(context) { context.applicationContext }

    val exportFormat = remember(summary.format) { MangaExportFormat.fromWireValue(summary.format) }
    val formatBadge = exportFormat.extension.uppercase(Locale.US)
    val scopeLabel = when {
        summary.downloadScope == MangaDownloadSummary.SCOPE_CHAPTER && summary.chapterTitle.isNotBlank() ->
            summary.chapterTitle
        summary.chapterCount > 1 ->
            stringResource(R.string.manga_card_chapters_count, summary.chapterCount)
        else ->
            stringResource(R.string.manga_card_download_scope_album_single)
    }
    val pageLabel = stringResource(R.string.manga_card_pages_count, summary.pageCount)
    val displayPath = summary.relativePath.ifBlank { summary.fileName }
    val subtitle = buildString {
        append(stringResource(R.string.manga_card_download_done))
        append(" · ")
        append(scopeLabel)
        append(" · ")
        append(pageLabel)
        if (summary.fileSizeBytes > 0L) {
            append(" · ")
            append(formatArtifactSize(summary.fileSizeBytes))
        }
        if (displayPath.isNotBlank()) {
            append(" · ")
            append(displayPath.substringAfterLast('/'))
        }
    }

    EtaArtifactRow(
        kind = EtaArtifactKind.Manga,
        title = summary.albumTitle,
        subtitle = subtitle,
        badge = formatBadge,
        modifier = Modifier
            .widthIn(max = maxCardWidth)
            .fillMaxWidth(),
        onClick = if (summary.contentUri.isNotBlank()) {
            {
                val opened = runCatching {
                    val intent = Intent(Intent.ACTION_VIEW).apply {
                        setDataAndType(Uri.parse(summary.contentUri), exportFormat.mimeType)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        if (context !is android.app.Activity) {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                    }
                    context.startActivity(intent)
                }.isSuccess
                if (!opened) {
                    Toast.makeText(
                        appContext,
                        appContext.getString(R.string.manga_card_download_no_app, displayPath),
                        Toast.LENGTH_LONG,
                    ).show()
                }
            }
        } else {
            null
        },
        leadingContent = {
            MangaCoverThumbnail(
                albumId = summary.albumId,
                modifier = Modifier
                    .width(36.dp)
                    .aspectRatio(3f / 4f)
                    .clip(RoundedCornerShape(8.dp)),
            )
        },
    )
}
