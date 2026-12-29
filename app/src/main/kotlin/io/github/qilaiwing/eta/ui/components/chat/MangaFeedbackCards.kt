package io.github.qilaiwing.eta.ui.components.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.qilaiwing.eta.R
import io.github.qilaiwing.eta.agent.manga.MangaCheckinPayload
import io.github.qilaiwing.eta.agent.manga.MangaFavoriteActionPayload
import io.github.qilaiwing.eta.ui.components.StatusError
import io.github.qilaiwing.eta.ui.components.StatusSuccess
import io.github.qilaiwing.eta.ui.components.StatusWarning
import androidx.compose.foundation.layout.PaddingValues
import io.github.qilaiwing.eta.ui.coui.EtaArtifactCardShell
import io.github.qilaiwing.eta.ui.coui.EtaArtifactHeader
import io.github.qilaiwing.eta.ui.coui.EtaArtifactKind
import io.github.qilaiwing.eta.ui.coui.EtaArtifactRow
import io.github.qilaiwing.eta.ui.coui.EtaArtifactStatus
import io.github.qilaiwing.eta.ui.coui.EtaIcon
import io.github.qilaiwing.eta.ui.coui.EtaIconCategory
import io.github.qilaiwing.eta.ui.coui.EtaIconSizes
import io.github.qilaiwing.eta.ui.coui.EtaIcons
import io.github.qilaiwing.eta.ui.coui.EtaText
import io.github.qilaiwing.eta.ui.coui.EtaTheme

@Composable
internal fun MangaErrorCard(
    detail: String,
    maxCardWidth: androidx.compose.ui.unit.Dp,
    onOpenSettings: () -> Unit,
) {
    val summaryColor = EtaTheme.colors.onSurfaceVariantSummary
    val accent = EtaTheme.colors.primary

    EtaArtifactCardShell(
        modifier = Modifier
            .widthIn(max = maxCardWidth)
            .fillMaxWidth(),
        borderColor = StatusError.copy(alpha = 0.28f),
        contentPadding = PaddingValues(14.dp),
    ) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        EtaArtifactHeader(
            icon = EtaIcons.Error2,
            category = EtaIconCategory.Extension,
            title = stringResource(R.string.manga_card_error_title),
            iconTint = StatusError,
        )
        EtaText(
            text = detail,
            fontSize = 12.sp,
            color = summaryColor,
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .background(accent.copy(alpha = 0.14f))
                .clickable(onClick = onOpenSettings)
                .padding(horizontal = 12.dp, vertical = 7.dp),
        ) {
            EtaIcon(
                imageVector = EtaIcons.Settings,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(EtaIconSizes.Meta),
            )
            EtaText(
                text = stringResource(R.string.manga_card_open_settings),
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = accent,
            )
        }
    }
    }
}

@Composable
internal fun MangaLoginRequiredCard(
    detail: String,
    maxCardWidth: androidx.compose.ui.unit.Dp,
    onGoLogin: () -> Unit,
) {
    val accent = EtaTheme.colors.primary
    val summaryColor = EtaTheme.colors.onSurfaceVariantSummary

    EtaArtifactCardShell(
        modifier = Modifier
            .widthIn(max = maxCardWidth)
            .fillMaxWidth(),
        borderColor = StatusWarning.copy(alpha = 0.35f),
        contentPadding = PaddingValues(14.dp),
    ) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        EtaArtifactHeader(
            icon = EtaIcons.Lock,
            category = EtaIconCategory.Extension,
            title = stringResource(R.string.manga_card_login_required_title),
            iconTint = StatusWarning,
        )
        EtaText(
            text = detail,
            fontSize = 12.sp,
            color = summaryColor,
            lineHeight = 17.sp,
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .background(accent.copy(alpha = 0.14f))
                .clickable(onClick = onGoLogin)
                .padding(horizontal = 12.dp, vertical = 7.dp),
        ) {
            EtaIcon(
                imageVector = EtaIcons.Login,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(EtaIconSizes.Meta),
            )
            EtaText(
                text = stringResource(R.string.manga_card_go_login),
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = accent,
            )
        }
    }
    }
}

@Composable
internal fun MangaFavoriteResultCard(
    favoriteAction: MangaFavoriteActionPayload,
    maxCardWidth: androidx.compose.ui.unit.Dp,
) {
    val titleText = when (favoriteAction.action) {
        "create" -> stringResource(R.string.manga_card_folder_created_title)
        "move" -> stringResource(R.string.manga_card_folder_moved_title)
        else -> if (favoriteAction.alreadyInState) {
            stringResource(R.string.manga_card_favorite_already_added_title)
        } else {
            stringResource(R.string.manga_card_favorite_added_title)
        }
    }
    val subText = favoriteAction.message.ifBlank {
        buildString {
            if (favoriteAction.albumId.isNotBlank()) append("JM${favoriteAction.albumId}")
            if (favoriteAction.folderName.isNotBlank()) {
                if (isNotEmpty()) append(" · ")
                append(favoriteAction.folderName)
            }
        }
    }

    EtaArtifactCardShell(
        modifier = Modifier
            .widthIn(max = maxCardWidth)
            .fillMaxWidth(),
        contentPadding = PaddingValues(14.dp),
    ) {
        EtaArtifactHeader(
            icon = if (favoriteAction.action == "create" || favoriteAction.action == "move") {
                EtaIcons.Folder
            } else {
                EtaIcons.BookmarkAdded
            },
            category = EtaIconCategory.Extension,
            title = titleText,
            subtitle = subText.takeIf { it.isNotBlank() },
            status = EtaArtifactStatus.Success,
        )
    }
}

@Composable
internal fun MangaCheckinCard(
    checkin: MangaCheckinPayload,
    maxCardWidth: androidx.compose.ui.unit.Dp,
) {
    val summaryColor = EtaTheme.colors.onSurfaceVariantSummary
    val badgeColor = if (checkin.alreadyCheckedIn) EtaTheme.colors.primary else StatusSuccess

    EtaArtifactCardShell(
        modifier = Modifier
            .widthIn(max = maxCardWidth)
            .fillMaxWidth(),
        borderColor = badgeColor.copy(alpha = 0.30f),
        contentPadding = PaddingValues(14.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            EtaArtifactHeader(
                icon = EtaIcons.EventAvailable,
                category = EtaIconCategory.Extension,
                title = stringResource(
                    if (checkin.alreadyCheckedIn) {
                        R.string.manga_card_checkin_already_title
                    } else {
                        R.string.manga_card_checkin_done_title
                    },
                ),
                status = EtaArtifactStatus.Success,
            )
            if (checkin.message.isNotBlank()) {
                EtaText(
                    text = checkin.message,
                    fontSize = 12.sp,
                    color = summaryColor,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** 禁漫取消终态卡：产出物状态行，中性色，不与失败混同。 */
@Composable
internal fun MangaCancelledCard(
    detail: String?,
    maxCardWidth: androidx.compose.ui.unit.Dp,
) {
    EtaArtifactRow(
        kind = EtaArtifactKind.Manga,
        title = stringResource(R.string.manga_card_cancelled_title),
        subtitle = detail?.takeIf { it.isNotBlank() },
        status = EtaArtifactStatus.Cancelled,
        modifier = Modifier
            .widthIn(max = maxCardWidth)
            .fillMaxWidth(),
    )
}
