package io.github.qilaiwing.eta.ui.screens.memory

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.qilaiwing.eta.R
import com.itos.coui.button.CouiButtonDefaults
import com.itos.coui.button.CouiButtonStyle
import com.itos.coui.dialog.CouiDialogAction
import com.itos.coui.scroll.couiVerticalScroll
import com.itos.coui.text.CouiTextKind
import io.github.qilaiwing.eta.ui.components.SettingsTextField
import io.github.qilaiwing.eta.ui.coui.EtaBottomSheet
import io.github.qilaiwing.eta.ui.coui.EtaConfirmDialog
import io.github.qilaiwing.eta.ui.coui.EtaCouiText
import io.github.qilaiwing.eta.ui.coui.EtaDialog
import io.github.qilaiwing.eta.ui.coui.EtaDivider
import io.github.qilaiwing.eta.ui.coui.EtaIcon
import io.github.qilaiwing.eta.ui.coui.EtaIconCategory
import io.github.qilaiwing.eta.ui.coui.EtaIconSizes
import io.github.qilaiwing.eta.ui.coui.EtaIcons
import io.github.qilaiwing.eta.ui.coui.EtaLoadingIndicator
import io.github.qilaiwing.eta.ui.coui.EtaSettingsGroup
import io.github.qilaiwing.eta.ui.coui.EtaSwitchItem
import io.github.qilaiwing.eta.ui.coui.EtaText
import io.github.qilaiwing.eta.ui.coui.EtaTextButton
import io.github.qilaiwing.eta.ui.coui.EtaTheme
import io.github.qilaiwing.eta.ui.coui.etaSurface
import io.github.qilaiwing.eta.data.mind.MindSettings
import io.github.qilaiwing.eta.data.mind.MindVolume
import io.github.qilaiwing.eta.ui.components.EtaMonospace
import io.github.qilaiwing.eta.ui.markdown.MarkdownTone
import io.github.qilaiwing.eta.ui.markdown.StaticMarkdown
import io.github.qilaiwing.eta.ui.model.MindBriefReaderUi
import io.github.qilaiwing.eta.ui.model.MindBriefSummaryUi
import io.github.qilaiwing.eta.ui.model.MindHistoryEntryUi
import io.github.qilaiwing.eta.ui.model.MindStructuredItemUi
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.delay

@Composable
internal fun MindItemEditorDialog(
    show: Boolean,
    sessionKey: Int = 0,
    title: String,
    initialText: String,
    onRequestForget: (() -> Unit)? = null,
    onDismiss: () -> Unit,
    onDismissFinished: (() -> Unit)? = null,
    onConfirm: (String) -> Unit,
) {
    var draft by remember(sessionKey) { mutableStateOf(initialText) }

    EtaDialog(
        visible = show,
        title = title,
        onDismissRequest = onDismiss,
        onDismissFinished = onDismissFinished,
        confirmAction = CouiDialogAction(
            text = stringResource(R.string.memory_save),
            style = CouiButtonStyle.Primary,
            enabled = draft.trim().isNotEmpty(),
            onClick = { onConfirm(draft.trim()) },
        ),
        dismissAction = CouiDialogAction(
            text = stringResource(R.string.action_cancel),
            onClick = onDismiss,
        ),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            // 包一层无间距 Column：字段与分隔线相邻，不被外层 spacedBy 撑开。
            Column(modifier = Modifier.fillMaxWidth()) {
                SettingsTextField(
                    label = stringResource(R.string.mind_item_input_hint),
                    value = draft,
                    singleLine = false,
                    minLines = 2,
                    maxLines = 6,
                    onChange = { draft = it },
                )
                EtaDivider()
            }
            if (onRequestForget != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(role = Role.Button, onClick = onRequestForget)
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        EtaIcon(
                            imageVector = EtaIcons.Delete,
                            contentDescription = null,
                            modifier = Modifier.size(13.dp),
                            tint = EtaTheme.colors.error,
                        )
                        EtaText(
                            text = stringResource(R.string.mind_item_forget_action),
                            style = EtaTheme.textStyles.footnote1.copy(fontWeight = FontWeight.Medium),
                            color = EtaTheme.colors.error,
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun MindForgetItemDialog(
    item: MindStructuredItemUi?,
    onDismiss: () -> Unit,
    onConfirm: (MindStructuredItemUi) -> Unit,
) {
    var retainedItem by remember { mutableStateOf(item) }
    if (item != null) retainedItem = item
    val target = item ?: retainedItem

    EtaDialog(
        visible = item != null,
        title = stringResource(R.string.mind_item_forget_title),
        message = stringResource(R.string.mind_item_forget_summary),
        onDismissRequest = onDismiss,
        onDismissFinished = { if (item == null) retainedItem = null },
        confirmAction = CouiDialogAction(
            text = stringResource(R.string.mind_item_forget_action),
            style = CouiButtonStyle.Primary,
            colors = CouiButtonDefaults.primaryColors(EtaTheme.colors.error),
            enabled = target != null,
            onClick = { if (target != null) onConfirm(target) },
        ),
        dismissAction = CouiDialogAction(
            text = stringResource(R.string.action_cancel),
            onClick = onDismiss,
        ),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            if (target != null && target.text.isNotBlank()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .etaSurface(
                            color = EtaTheme.colors.surfaceContainer,
                            cornerRadius = 14.dp,
                        )
                        .padding(horizontal = 14.dp, vertical = 11.dp),
                ) {
                    EtaText(
                        text = target.text,
                        style = EtaTheme.textStyles.body2,
                        color = EtaTheme.colors.onSurface,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
internal fun MindConflictDialog(
    show: Boolean,
    volumeLabel: String,
    onKeepDraft: () -> Unit,
    onReloadLatest: () -> Unit,
) {
    EtaDialog(
        visible = show,
        title = stringResource(R.string.mind_conflict_title),
        message = stringResource(R.string.mind_conflict_summary, volumeLabel),
        onDismissRequest = onKeepDraft,
        confirmAction = CouiDialogAction(
            text = stringResource(R.string.mind_conflict_reload),
            style = CouiButtonStyle.Primary,
            onClick = onReloadLatest,
        ),
        dismissAction = CouiDialogAction(
            text = stringResource(R.string.mind_conflict_keep_draft),
            onClick = onKeepDraft,
        ),
    )
}

@Composable
internal fun MindBriefDetailSheet(
    briefSummary: MindBriefSummaryUi?,
    readBrief: suspend (String) -> MindBriefReaderUi?,
    onExportBrief: (String) -> Unit,
    onDeleteBrief: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val show = briefSummary != null
    var retainedSummary by remember { mutableStateOf(briefSummary) }
    if (briefSummary != null) retainedSummary = briefSummary
    val activeSummary = briefSummary ?: retainedSummary
    var loadedBrief by remember(activeSummary?.slug, show) { mutableStateOf<MindBriefReaderUi?>(null) }
    var isLoading by remember(activeSummary?.slug, show) { mutableStateOf(show) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    LaunchedEffect(show, activeSummary?.slug) {
        val slug = activeSummary?.slug
        if (!show || slug.isNullOrBlank()) {
            isLoading = false
            return@LaunchedEffect
        }
        isLoading = true
        loadedBrief = readBrief(slug)
        isLoading = false
    }

    val colors = EtaTheme.colors
    val isDark = colors.surface.luminance() < 0.5f
    @Suppress("DEPRECATION")
    val clipboardManager = LocalClipboardManager.current
    val copyText = loadedBrief?.content?.trim().orEmpty()
    var copied by remember(copyText) { mutableStateOf(false) }
    LaunchedEffect(copied) {
        if (copied) {
            delay(1_400L)
            copied = false
        }
    }

    val density = LocalDensity.current
    val maxSheetHeight = with(density) { LocalWindowInfo.current.containerSize.height.toDp() } * 0.78f
    EtaBottomSheet(
        visible = show,
        title = loadedBrief?.title?.takeIf { it.isNotBlank() }
            ?: activeSummary?.title
            ?: stringResource(R.string.mind_brief_sheet_title),
        onDismissRequest = onDismiss,
        scrollableContent = false,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = maxSheetHeight)
                .couiVerticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val slug = activeSummary?.slug
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (!slug.isNullOrBlank()) {
                    Box(
                        modifier = Modifier
                            .etaSurface(color = colors.surfaceContainer, cornerRadius = 6.dp)
                            .padding(horizontal = 7.dp, vertical = 3.dp),
                    ) {
                        EtaText(
                            text = "$slug.md",
                            style = EtaTheme.textStyles.footnote2.copy(fontFamily = EtaMonospace),
                            color = colors.onSurfaceVariantSummary,
                            maxLines = 1,
                        )
                    }
                }
                Spacer(modifier = Modifier.weight(1f))
                if (!slug.isNullOrBlank() && loadedBrief != null) {
                    HeaderActionPill(
                        icon = EtaIcons.Download,
                        label = stringResource(R.string.mind_brief_export_workspace),
                        isDark = isDark,
                        highlighted = false,
                        onClick = { onExportBrief(slug) },
                    )
                }
                if (copyText.isNotEmpty()) {
                    HeaderActionPill(
                        icon = if (copied) EtaIcons.Ok else EtaIcons.Copy,
                        label = stringResource(if (copied) R.string.copy_copied else R.string.ui_copy_4edd1d),
                        isDark = isDark,
                        highlighted = copied,
                        onClick = {
                            @Suppress("DEPRECATION")
                            clipboardManager.setText(AnnotatedString(copyText))
                            copied = true
                        },
                    )
                }
                if (!slug.isNullOrBlank()) {
                    Box(
                        modifier = Modifier
                            .etaSurface(
                                color = colors.onSurface.copy(alpha = if (isDark) 0.09f else 0.059f),
                                cornerRadius = 16.dp,
                            )
                            .clickable { showDeleteConfirm = true }
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        EtaIcon(
                            imageVector = EtaIcons.Delete,
                            contentDescription = stringResource(R.string.action_delete),
                            modifier = Modifier.size(14.dp),
                            tint = colors.error,
                        )
                    }
                }
            }
            MindSheetCard {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                ) {
                    when {
                        isLoading -> Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            EtaLoadingIndicator(size = 16.dp)
                            EtaText(
                                text = stringResource(R.string.mind_brief_loading),
                                style = EtaTheme.textStyles.body2,
                                color = colors.onSurfaceVariantSummary,
                            )
                        }
                        loadedBrief != null -> SelectionContainer {
                            StaticMarkdown(
                                content = loadedBrief!!.content,
                                tone = MarkdownTone.Answer,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        else -> EtaText(
                            text = stringResource(R.string.mind_brief_not_found),
                            style = EtaTheme.textStyles.body2,
                            color = colors.onSurfaceVariantSummary,
                        )
                    }
                }
            }
        }
    }

    EtaConfirmDialog(
        visible = showDeleteConfirm && activeSummary != null,
        title = stringResource(R.string.mind_brief_delete_title),
        message = activeSummary?.let {
            stringResource(R.string.mind_brief_delete_summary, it.title)
        },
        confirmText = stringResource(R.string.action_delete),
        cancelText = stringResource(R.string.action_cancel),
        destructive = true,
        onDismissRequest = { showDeleteConfirm = false },
        onConfirm = {
            val slug = activeSummary?.slug
            showDeleteConfirm = false
            onDismiss()
            if (!slug.isNullOrBlank()) onDeleteBrief(slug)
        },
    )
}

@Composable
private fun HeaderActionPill(
    icon: ImageVector,
    label: String,
    isDark: Boolean,
    highlighted: Boolean,
    onClick: () -> Unit,
) {
    val colors = EtaTheme.colors
    Row(
        modifier = Modifier
            .etaSurface(
                color = colors.onSurface.copy(alpha = if (isDark) 0.09f else 0.059f),
                cornerRadius = 16.dp,
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        EtaIcon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(13.dp),
            tint = if (highlighted) colors.primary else colors.onSurfaceSecondary,
        )
        EtaText(
            text = label,
            style = EtaTheme.textStyles.footnote1,
            color = if (highlighted) colors.primary else colors.onSurfaceSecondary,
            maxLines = 1,
        )
    }
}

@Composable
internal fun MindHistorySheet(
    show: Boolean,
    volume: MindVolume,
    volumeLabel: String,
    entries: List<MindHistoryEntryUi>,
    readHistoryContent: suspend (MindVolume, String) -> String?,
    onRollback: (MindVolume, String) -> Unit,
    onDismiss: () -> Unit,
) {
    var selectedSnapshotId by remember(show, volume) { mutableStateOf<String?>(null) }
    var previewContent by remember(show, volume) { mutableStateOf<String?>(null) }
    var loadingPreview by remember(show, volume) { mutableStateOf(false) }

    LaunchedEffect(show, volume, selectedSnapshotId) {
        val snapId = selectedSnapshotId
        if (!show || snapId == null) {
            previewContent = null
            loadingPreview = false
            return@LaunchedEffect
        }
        loadingPreview = true
        previewContent = readHistoryContent(volume, snapId)
        loadingPreview = false
    }

    val density = LocalDensity.current
    val maxSheetHeight = with(density) { LocalWindowInfo.current.containerSize.height.toDp() } * 0.78f
    val colors = EtaTheme.colors
    val isDark = colors.surface.luminance() < 0.5f
    EtaBottomSheet(
        visible = show,
        title = stringResource(R.string.mind_history_sheet_title, volumeLabel),
        onDismissRequest = onDismiss,
        scrollableContent = false,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = maxSheetHeight)
                .couiVerticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (entries.isEmpty()) {
                MindSheetCard {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 22.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        EtaText(
                            text = stringResource(R.string.mind_history_empty),
                            style = EtaTheme.textStyles.body2,
                            color = colors.onSurfaceVariantSummary,
                        )
                    }
                }
            } else {
                MindSheetCard {
                    entries.forEach { entry ->
                        val isExpanded = selectedSnapshotId == entry.snapshotId
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    if (isExpanded) {
                                        selectedSnapshotId = null
                                        previewContent = null
                                        loadingPreview = false
                                    } else {
                                        previewContent = null
                                        loadingPreview = true
                                        selectedSnapshotId = entry.snapshotId
                                    }
                                }
                                .padding(horizontal = 16.dp, vertical = 13.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    EtaText(
                                        text = formatHistoryTimestamp(entry.createdAtMs),
                                        style = EtaTheme.textStyles.body2.copy(
                                            fontWeight = FontWeight.Medium,
                                            fontFeatureSettings = "tnum",
                                        ),
                                        color = colors.onSurface,
                                    )
                                    val meta = "${historyReasonLabel(entry.reason)} · " + stringResource(
                                        R.string.mind_history_meta_lines,
                                        entry.lineCount,
                                        formatStudioBytes(entry.byteSize),
                                    )
                                    EtaText(
                                        text = meta,
                                        style = EtaTheme.textStyles.footnote2,
                                        color = colors.onSurfaceVariantSummary,
                                    )
                                }
                                Row(
                                    modifier = Modifier
                                        .etaSurface(
                                            color = colors.primary.copy(alpha = if (isDark) 0.18f else 0.10f),
                                            cornerRadius = 12.dp,
                                        )
                                        .clickable {
                                            onRollback(volume, entry.snapshotId)
                                            onDismiss()
                                        }
                                        .padding(horizontal = 11.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    EtaIcon(
                                        imageVector = EtaIcons.Reset,
                                        contentDescription = null,
                                        modifier = Modifier.size(13.dp),
                                        tint = colors.primary,
                                    )
                                    EtaText(
                                        text = stringResource(R.string.mind_history_rollback_action),
                                        style = EtaTheme.textStyles.footnote1.copy(fontWeight = FontWeight.Medium),
                                        color = colors.primary,
                                    )
                                }
                            }
                            AnimatedVisibility(visible = isExpanded) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 10.dp)
                                        .etaSurface(
                                            color = EtaTheme.colors.surfaceContainer,
                                            cornerRadius = 12.dp,
                                        )
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                ) {
                                    when {
                                        loadingPreview -> EtaLoadingIndicator(size = 16.dp)
                                        !previewContent.isNullOrBlank() -> EtaText(
                                            text = previewContent!!,
                                            style = EtaTheme.textStyles.footnote1.copy(
                                                fontFamily = EtaMonospace,
                                                lineHeight = 18.sp,
                                            ),
                                            color = colors.onSurface.copy(alpha = 0.88f),
                                            maxLines = 18,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        else -> EtaText(
                                            text = stringResource(R.string.mind_section_empty_hint),
                                            style = EtaTheme.textStyles.footnote1,
                                            color = colors.onSurfaceVariantSummary,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            EtaText(
                text = stringResource(R.string.mind_history_sheet_subtitle),
                style = EtaTheme.textStyles.footnote2,
                color = colors.onSurfaceVariantSummary,
                modifier = Modifier.padding(horizontal = 12.dp),
            )
        }
    }
}

@Composable
internal fun MindScopeSettingsSheet(
    show: Boolean,
    memoryEnabled: Boolean,
    mindSettings: MindSettings,
    onSetMemoryEnabled: (Boolean) -> Unit,
    onSetMindEnabled: (Boolean) -> Unit,
    onSetMultiSourceEnabled: (Boolean) -> Unit,
    onSetProactiveNotificationsEnabled: (Boolean) -> Unit,
    onUpdateExcludedPackages: (Set<String>) -> Unit,
    onDismiss: () -> Unit,
) {
    val initialPackagesText = remember(show, mindSettings.excludedPackages) {
        mindSettings.excludedPackages.sorted().joinToString("\n")
    }
    var excludedDraft by remember(show, initialPackagesText) { mutableStateOf(initialPackagesText) }

    val density = LocalDensity.current
    val maxSheetHeight = with(density) { LocalWindowInfo.current.containerSize.height.toDp() } * 0.78f
    EtaBottomSheet(
        visible = show,
        title = stringResource(R.string.mind_scope_sheet_title),
        onDismissRequest = onDismiss,
        scrollableContent = false,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = maxSheetHeight)
                .couiVerticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            EtaSettingsGroup {
                EtaSwitchItem(
                    icon = EtaIcons.Ai,
                    iconCategory = EtaIconCategory.Memory,
                    title = stringResource(R.string.mind_scope_master_title),
                    summary = stringResource(R.string.mind_scope_master_summary),
                    checked = mindSettings.enabled,
                    onCheckedChange = onSetMindEnabled,
                )
                EtaDivider(startIndent = EtaIconSizes.LeadingDividerIndent)
                EtaSwitchItem(
                    icon = EtaIcons.MemoryFunction,
                    iconCategory = EtaIconCategory.Memory,
                    title = stringResource(R.string.mind_scope_memory_title),
                    summary = stringResource(R.string.mind_scope_memory_summary),
                    checked = memoryEnabled,
                    onCheckedChange = onSetMemoryEnabled,
                )
                EtaDivider(startIndent = EtaIconSizes.LeadingDividerIndent)
                EtaSwitchItem(
                    icon = EtaIcons.MoreConnections,
                    iconCategory = EtaIconCategory.Memory,
                    title = stringResource(R.string.mind_scope_multisource_title),
                    summary = stringResource(R.string.mind_scope_multisource_summary),
                    checked = mindSettings.multiSourceDigestEnabled,
                    enabled = mindSettings.enabled,
                    onCheckedChange = onSetMultiSourceEnabled,
                )
                EtaDivider(startIndent = EtaIconSizes.LeadingDividerIndent)
                EtaSwitchItem(
                    icon = EtaIcons.Notifications,
                    iconCategory = EtaIconCategory.Memory,
                    title = stringResource(R.string.mind_scope_notifications_title),
                    summary = stringResource(R.string.mind_scope_notifications_summary),
                    checked = mindSettings.proactiveNotificationsEnabled,
                    enabled = mindSettings.enabled,
                    onCheckedChange = onSetProactiveNotificationsEnabled,
                )
            }

            EtaCouiText(
                text = stringResource(R.string.mind_scope_excluded_title),
                kind = CouiTextKind.GroupTitle,
                color = EtaTheme.colors.onSurfaceVariantSummary,
                modifier = Modifier.padding(start = 16.dp, top = 6.dp, end = 16.dp, bottom = 2.dp),
            )
            // 包一层无间距 Column：字段与分隔线相邻，不被外层 spacedBy 撑开。
            Column(modifier = Modifier.fillMaxWidth()) {
                SettingsTextField(
                    label = stringResource(R.string.mind_scope_excluded_placeholder),
                    value = excludedDraft,
                    singleLine = false,
                    minLines = 3,
                    maxLines = 7,
                    onChange = { excludedDraft = it },
                )
                EtaDivider()
            }
            EtaText(
                text = stringResource(R.string.mind_scope_excluded_summary),
                style = EtaTheme.textStyles.footnote2,
                color = EtaTheme.colors.onSurfaceVariantSummary,
                modifier = Modifier.padding(horizontal = 12.dp),
            )
            AnimatedVisibility(visible = excludedDraft != initialPackagesText) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    EtaTextButton(
                        text = stringResource(R.string.mind_scope_excluded_save),
                        primary = true,
                        onClick = {
                            val parsed = excludedDraft
                                .split('\n', ',', '，', ';', ' ')
                                .map { it.trim() }
                                .filter { it.isNotEmpty() }
                                .toSet()
                            excludedDraft = parsed.sorted().joinToString("\n")
                            onUpdateExcludedPackages(parsed)
                        },
                        minHeight = 36.dp,
                    )
                }
            }
        }
    }
}

@Composable
private fun historyReasonLabel(reason: String): String = when {
    reason.contains("manual", ignoreCase = true) -> stringResource(R.string.mind_history_reason_manual)
    reason.contains("pulse", ignoreCase = true) ||
        reason.contains("consolidat", ignoreCase = true) -> stringResource(R.string.mind_history_reason_pulse)
    reason.contains("rollback", ignoreCase = true) -> stringResource(R.string.mind_history_reason_rollback)
    reason.contains("forget", ignoreCase = true) ||
        reason.contains("delete", ignoreCase = true) -> stringResource(R.string.mind_history_reason_forget)
    else -> stringResource(R.string.mind_history_reason_update)
}

private fun formatHistoryTimestamp(epochMs: Long): String {
    if (epochMs <= 0L) return "—"
    return runCatching {
        DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(epochMs))
    }.getOrDefault("—")
}

internal fun formatStudioBytes(bytes: Int): String = when {
    bytes < 1_024 -> "$bytes B"
    bytes < 1_024 * 1_024 -> "%.1f KiB".format(bytes / 1_024.0)
    bytes % (1_024 * 1_024) == 0 -> "${bytes / (1_024 * 1_024)} MiB"
    else -> "%.2f MiB".format(bytes / (1_024.0 * 1_024.0))
}

/** COUI 卡片表面：圆角与 surfaceContainer 与设置分组同族。 */
@Composable
private fun MindSheetCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .etaSurface(color = EtaTheme.colors.surfaceContainer, cornerRadius = 16.dp),
        content = content,
    )
}
