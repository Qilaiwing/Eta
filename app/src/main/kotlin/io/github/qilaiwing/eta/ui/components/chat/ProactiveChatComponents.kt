package io.github.qilaiwing.eta.ui.components.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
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
import com.itos.coui.scroll.couiVerticalScroll
import com.itos.coui.text.CouiTextKind
import io.github.qilaiwing.eta.ui.coui.EtaBottomSheet
import io.github.qilaiwing.eta.ui.coui.EtaCouiText
import io.github.qilaiwing.eta.ui.coui.EtaIcon
import io.github.qilaiwing.eta.ui.coui.EtaIcons
import io.github.qilaiwing.eta.ui.coui.EtaLoadingIndicator
import io.github.qilaiwing.eta.ui.coui.EtaText
import io.github.qilaiwing.eta.ui.coui.EtaTheme
import io.github.qilaiwing.eta.ui.coui.etaBorder
import io.github.qilaiwing.eta.ui.coui.etaSurface
import io.github.qilaiwing.eta.data.mind.PendingActionProposal
import io.github.qilaiwing.eta.ui.components.StatusError
import io.github.qilaiwing.eta.ui.markdown.MarkdownTone
import io.github.qilaiwing.eta.ui.markdown.StaticMarkdown
import io.github.qilaiwing.eta.ui.model.MindBriefReaderUi
import io.github.qilaiwing.eta.ui.model.MindBriefSummaryUi
import io.github.qilaiwing.eta.ui.model.ProactiveConversationLeadUi
import io.github.qilaiwing.eta.ui.model.ProactiveDispatchUi
import io.github.qilaiwing.eta.ui.model.ProactiveHomeCallbacks
import io.github.qilaiwing.eta.ui.model.ProactivePendingActionUi
import io.github.qilaiwing.eta.ui.model.QuietDeskFocusOverviewUi
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Agent 先开口会话顶部的轻量溯源胶囊：
 * 保持与 [ContextCompactionMarker] 同频的克制单行密度，点开查看触发缘由与关联研究简报。
 */
@Composable
internal fun ProactiveOriginMarker(
    lead: ProactiveConversationLeadUi,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = EtaTheme.colors
    val pillShape = RoundedCornerShape(percent = 50)
    val label = lead.originSummary.trim().ifEmpty {
        stringResource(R.string.mind_proactive_origin_fallback)
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier
                .clip(pillShape)
                .background(colors.surfaceContainer)
                .border(0.5.dp, colors.outline.copy(alpha = 0.45f), pillShape)
                .clickable(role = Role.Button, onClick = onClick)
                .padding(start = 12.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            EtaIcon(
                imageVector = EtaIcons.Ai,
                contentDescription = null,
                modifier = Modifier.size(13.dp),
                tint = colors.primary.copy(alpha = 0.88f),
            )
            Spacer(modifier = Modifier.width(6.dp))
            EtaText(
                text = label,
                style = EtaTheme.textStyles.footnote1,
                color = colors.onSurfaceVariantSummary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            Spacer(modifier = Modifier.width(4.dp))
            EtaIcon(
                imageVector = EtaIcons.ChevronForward,
                contentDescription = null,
                modifier = Modifier.size(13.dp),
                tint = colors.onSurfaceVariantActions,
            )
        }
    }
}

/**
 * Agent 先开口会话首条回复下方的内联操作区：
 * 按需承载待拍板动作卡片、研究简报入口与「不用盯这事了」负反馈，不弹任何有用/无用调查问卷。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ProactiveLeadActionBlock(
    lead: ProactiveConversationLeadUi,
    callbacks: ProactiveHomeCallbacks,
    onOpenBrief: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val briefSlug = lead.briefSlug?.takeIf { it.isNotBlank() }
    val dispatchId = lead.dispatchId?.takeIf { it.isNotBlank() }
    val pendingAction = lead.pendingAction
    if (briefSlug == null && dispatchId == null && pendingAction == null) return

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (pendingAction != null) {
            PendingActionProposalStrip(
                proposal = pendingAction,
                onApprove = {
                    if (dispatchId != null) callbacks.onApprovePendingAction(dispatchId)
                },
                onReject = {
                    if (dispatchId != null) callbacks.onRejectPendingAction(dispatchId)
                },
            )
        }

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (briefSlug != null) {
                ProactiveActionChip(
                    icon = EtaIcons.Document,
                    label = stringResource(R.string.mind_proactive_action_view_brief),
                    emphasized = false,
                    onClick = { onOpenBrief(briefSlug) },
                )
            }
            if (dispatchId != null) {
                if (!lead.isDismissed) {
                    ProactiveActionChip(
                        icon = EtaIcons.Close1,
                        label = stringResource(R.string.mind_proactive_action_stop_tracking),
                        emphasized = false,
                        muted = true,
                        onClick = { callbacks.onMuteDispatchTopic(dispatchId) },
                    )
                } else {
                    Box(
                        modifier = Modifier.padding(vertical = 6.dp, horizontal = 2.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        EtaText(
                            text = stringResource(R.string.mind_proactive_action_stopped_feedback),
                            style = EtaTheme.textStyles.footnote2,
                            color = EtaTheme.colors.onSurfaceVariantSummary.copy(alpha = 0.75f),
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PendingActionProposalStrip(
    proposal: ProactivePendingActionUi,
    onApprove: () -> Unit,
    onReject: () -> Unit,
) {
    val colors = EtaTheme.colors
    val isDark = colors.surface.luminance() < 0.5f
    val isFailed = proposal.status == PendingActionProposal.STATUS_FAILED
    val containerColor = when {
        proposal.isPending -> colors.primary.copy(alpha = if (isDark) 0.11f else 0.06f)
        isFailed -> StatusError.copy(alpha = 0.07f)
        else -> colors.surfaceContainer
    }
    val borderColor = when {
        proposal.isPending -> colors.primary.copy(alpha = if (isDark) 0.28f else 0.18f)
        isFailed -> StatusError.copy(alpha = 0.24f)
        else -> colors.outline.copy(alpha = 0.42f)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .etaSurface(color = containerColor, cornerRadius = 14.dp)
            .etaBorder(width = 0.5.dp, color = borderColor, cornerRadius = 14.dp)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        EtaText(
            text = proposal.title,
            style = EtaTheme.textStyles.body2.copy(fontWeight = FontWeight.Medium),
            color = colors.onSurface,
        )
        if (proposal.summary.isNotBlank()) {
            EtaText(
                text = proposal.summary,
                style = EtaTheme.textStyles.footnote1.copy(lineHeight = 18.sp),
                color = colors.onSurfaceVariantSummary,
            )
        }
        if (proposal.isPending) {
            Spacer(modifier = Modifier.height(2.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val interactionSource = remember { MutableInteractionSource() }
                Row(
                    modifier = Modifier
                        .etaSurface(
                            color = colors.primary.copy(alpha = if (isDark) 0.22f else 0.13f),
                            cornerRadius = 11.dp,
                        )
                        .etaBorder(
                            width = 0.5.dp,
                            color = colors.primary.copy(alpha = 0.34f),
                            cornerRadius = 11.dp,
                        )
                        .clickable(
                            interactionSource = interactionSource,
                            indication = null,
                            enabled = !proposal.isBusy,
                            role = Role.Button,
                            onClick = onApprove,
                        )
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (proposal.isBusy) {
                        EtaLoadingIndicator(size = 12.dp)
                    } else {
                        EtaIcon(
                            imageVector = EtaIcons.Ok,
                            contentDescription = null,
                            modifier = Modifier.size(13.dp),
                            tint = colors.primary,
                        )
                    }
                    EtaText(
                        text = if (proposal.isBusy) {
                            stringResource(R.string.mind_proactive_pending_running)
                        } else {
                            stringResource(R.string.mind_proactive_action_approve_format, proposal.title)
                        },
                        style = EtaTheme.textStyles.footnote1.copy(fontWeight = FontWeight.Medium),
                        color = colors.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                if (!proposal.isBusy) {
                    ProactiveActionChip(
                        icon = EtaIcons.Close1,
                        label = stringResource(R.string.mind_proactive_action_reject),
                        emphasized = false,
                        muted = true,
                        onClick = onReject,
                    )
                }
            }
        } else {
            val statusText = proposal.resultMessage?.takeIf { it.isNotBlank() } ?: when (proposal.status) {
                PendingActionProposal.STATUS_APPROVED,
                PendingActionProposal.STATUS_EXECUTED,
                -> stringResource(R.string.mind_proactive_pending_executed)
                PendingActionProposal.STATUS_REJECTED -> stringResource(R.string.mind_proactive_pending_rejected)
                PendingActionProposal.STATUS_EXPIRED -> stringResource(R.string.mind_proactive_pending_expired)
                PendingActionProposal.STATUS_FAILED -> stringResource(R.string.mind_proactive_pending_failed)
                else -> proposal.status
            }
            val statusTint = when {
                isFailed -> StatusError
                proposal.status == PendingActionProposal.STATUS_EXECUTED ||
                    proposal.status == PendingActionProposal.STATUS_APPROVED -> colors.primary
                else -> colors.onSurfaceVariantSummary
            }
            val statusIcon = when (proposal.status) {
                PendingActionProposal.STATUS_APPROVED,
                PendingActionProposal.STATUS_EXECUTED,
                -> EtaIcons.Ok
                PendingActionProposal.STATUS_REJECTED -> EtaIcons.Close1
                else -> EtaIcons.Info
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier.padding(top = 2.dp),
            ) {
                EtaIcon(
                    imageVector = statusIcon,
                    contentDescription = null,
                    modifier = Modifier.size(13.dp),
                    tint = statusTint,
                )
                EtaText(
                    text = statusText,
                    style = EtaTheme.textStyles.footnote1,
                    color = statusTint,
                )
            }
        }
    }
}

@Composable
private fun ProactiveActionChip(
    icon: ImageVector,
    label: String,
    emphasized: Boolean,
    muted: Boolean = false,
    onClick: () -> Unit,
) {
    val colors = EtaTheme.colors
    val isDark = colors.surface.luminance() < 0.5f
    val ink = colors.onSurface.copy(alpha = 1f)
    val fill = when {
        emphasized -> colors.primary.copy(alpha = if (isDark) 0.18f else 0.11f)
        else -> ink.copy(alpha = if (isDark) 0.06f else 0.035f)
    }
    val border = when {
        emphasized -> colors.primary.copy(alpha = 0.30f)
        else -> ink.copy(alpha = if (isDark) 0.11f else 0.07f)
    }
    val contentColor = when {
        emphasized -> colors.primary
        muted -> colors.onSurfaceVariantSummary
        else -> colors.onSurface.copy(alpha = 0.88f)
    }
    val interactionSource = remember { MutableInteractionSource() }

    Row(
        modifier = Modifier
            .etaSurface(color = fill, cornerRadius = 11.dp)
            .etaBorder(width = 0.5.dp, color = border, cornerRadius = 11.dp)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = 11.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        EtaIcon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(13.dp),
            tint = contentColor,
        )
        EtaText(
            text = label,
            style = EtaTheme.textStyles.footnote1.copy(
                fontWeight = if (emphasized) FontWeight.Medium else FontWeight.Normal,
            ),
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * 首页空状态「桌角留笺 (Quiet Desk)」：
 * 最多展示 2 张轻量留笺，点击进入 Agent 先开口会话，右上角 `×` 静默忽略并记录主题负反馈。
 */
@Composable
internal fun QuietDeskNoteList(
    dispatches: List<ProactiveDispatchUi>,
    compact: Boolean,
    onOpenDispatch: (String) -> Unit,
    onDismissDispatch: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val visibleNotes = remember(dispatches) { dispatches.take(2) }
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 10.dp),
    ) {
        visibleNotes.forEach { item ->
            QuietDeskNoteCard(
                item = item,
                compact = compact,
                onOpen = { onOpenDispatch(item.id) },
                onDismiss = { onDismissDispatch(item.id) },
            )
        }
    }
}

@Composable
private fun QuietDeskNoteCard(
    item: ProactiveDispatchUi,
    compact: Boolean,
    onOpen: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = EtaTheme.colors
    val isDark = colors.surface.luminance() < 0.5f
    val ink = colors.onSurface.copy(alpha = 1f)
    val fill = ink.copy(alpha = if (isDark) 0.055f else 0.028f)
    val border = ink.copy(alpha = if (isDark) 0.10f else 0.065f)
    val interactionSource = remember { MutableInteractionSource() }
    val dismissDesc = stringResource(R.string.mind_inbox_dismiss_desc)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .etaSurface(color = fill, cornerRadius = 15.dp)
            .etaBorder(width = 0.5.dp, color = border, cornerRadius = 15.dp)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onOpen,
            )
            .padding(
                start = 14.dp,
                end = 8.dp,
                top = if (compact) 10.dp else 12.dp,
                bottom = if (compact) 10.dp else 12.dp,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(5.dp)
                .clip(CircleShape)
                .background(colors.primary),
        )
        Spacer(modifier = Modifier.width(10.dp))
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            EtaText(
                text = item.title,
                style = EtaTheme.textStyles.body2.copy(
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                ),
                color = colors.onSurface.copy(alpha = 0.92f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (item.preview.isNotBlank()) {
                EtaText(
                    text = item.preview,
                    style = EtaTheme.textStyles.footnote1.copy(fontSize = 12.5.sp),
                    color = colors.onSurfaceVariantSummary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(modifier = Modifier.width(6.dp))
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(CircleShape)
                .clickable(
                    role = Role.Button,
                    onClickLabel = dismissDesc,
                    onClick = onDismiss,
                ),
            contentAlignment = Alignment.Center,
        ) {
            EtaIcon(
                imageVector = EtaIcons.Close1,
                contentDescription = dismissDesc,
                modifier = Modifier.size(13.dp),
                tint = colors.onSurfaceVariantActions,
            )
        }
    }
}

/** 无未读留笺但存在活跃关注课题时，在空态问候语下方展示的一行淡色提示。 */
@Composable
internal fun QuietDeskFocusSubtitle(
    activeCount: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (activeCount <= 0) return
    val colors = EtaTheme.colors
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(percent = 50))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        EtaText(
            text = stringResource(R.string.mind_quiet_desk_focus_line, activeCount),
            style = EtaTheme.textStyles.footnote1.copy(fontSize = 13.sp),
            color = colors.onSurfaceVariantSummary,
        )
        EtaIcon(
            imageVector = EtaIcons.ChevronForward,
            contentDescription = null,
            modifier = Modifier.size(12.dp),
            tint = colors.onSurfaceVariantActions,
        )
    }
}

/** 溯源缘由与关联研究简报阅读抽屉。 */
@Composable
internal fun ProactiveOriginAndBriefSheet(
    show: Boolean,
    originSummary: String,
    briefSlug: String?,
    loadBrief: suspend (String) -> MindBriefReaderUi?,
    exportBrief: suspend (String) -> String?,
    onDismiss: () -> Unit,
) {
    var loadedBrief by remember(show, briefSlug) { mutableStateOf<MindBriefReaderUi?>(null) }
    var isLoadingBrief by remember(show, briefSlug) { mutableStateOf(!briefSlug.isNullOrBlank()) }
    var exportedSlug by remember(show, briefSlug) { mutableStateOf<String?>(null) }
    var exportFailed by remember(show, briefSlug) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(show, briefSlug) {
        if (!show || briefSlug.isNullOrBlank()) {
            isLoadingBrief = false
            return@LaunchedEffect
        }
        isLoadingBrief = true
        loadedBrief = loadBrief(briefSlug)
        isLoadingBrief = false
    }

    val copyText = loadedBrief?.content?.trim()?.takeIf { it.isNotEmpty() }
        ?: originSummary.trim()

    val density = LocalDensity.current
    val maxSheetHeight = with(density) { LocalWindowInfo.current.containerSize.height.toDp() } * 0.78f
    val colors = EtaTheme.colors
    EtaBottomSheet(
        visible = show,
        title = loadedBrief?.title?.takeIf { it.isNotBlank() && originSummary.isBlank() }
            ?: stringResource(
                if (originSummary.isNotBlank()) {
                    R.string.mind_proactive_origin_sheet_title
                } else {
                    R.string.mind_brief_sheet_title
                },
            ),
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
            BriefSheetHeaderActions(
                copyContent = copyText,
                canExport = loadedBrief != null,
                exportedSlug = exportedSlug,
                exportFailed = exportFailed,
                onExport = {
                    val slug = loadedBrief?.slug ?: return@BriefSheetHeaderActions
                    scope.launch {
                        val result = exportBrief(slug)
                        if (result != null) {
                            exportedSlug = result
                            exportFailed = false
                        } else {
                            exportFailed = true
                        }
                    }
                },
            )
            if (originSummary.isNotBlank()) {
                ProactiveSheetCard {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 13.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        EtaText(
                            text = stringResource(R.string.mind_proactive_origin_section),
                            style = EtaTheme.textStyles.footnote2.copy(fontWeight = FontWeight.Medium),
                            color = colors.onSurfaceVariantSummary,
                        )
                        EtaText(
                            text = originSummary,
                            style = EtaTheme.textStyles.body2.copy(lineHeight = 20.sp),
                            color = colors.onSurface,
                        )
                    }
                }
            }

            if (!briefSlug.isNullOrBlank()) {
                ProactiveSheetCard {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                    ) {
                        when {
                            isLoadingBrief -> Row(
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
    }
}

@Composable
private fun BriefSheetHeaderActions(
    copyContent: String,
    canExport: Boolean,
    exportedSlug: String?,
    exportFailed: Boolean,
    onExport: () -> Unit,
) {
    val colors = EtaTheme.colors
    val isDark = colors.surface.luminance() < 0.5f
    @Suppress("DEPRECATION")
    val clipboardManager = LocalClipboardManager.current
    var copied by remember(copyContent) { mutableStateOf(false) }
    LaunchedEffect(copied) {
        if (copied) {
            delay(1_400L)
            copied = false
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Spacer(modifier = Modifier.weight(1f))
            if (canExport) {
                val exported = exportedSlug != null
                Row(
                    modifier = Modifier
                        .etaSurface(
                            color = colors.onSurface.copy(alpha = if (isDark) 0.09f else 0.059f),
                            cornerRadius = 16.dp,
                        )
                        .clickable(enabled = !exported, onClick = onExport)
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    EtaIcon(
                        imageVector = if (exported) EtaIcons.Ok else EtaIcons.Download,
                        contentDescription = null,
                        modifier = Modifier.size(13.dp),
                        tint = if (exported) colors.primary else colors.onSurfaceSecondary,
                    )
                    EtaText(
                        text = stringResource(R.string.mind_brief_export_workspace),
                        style = EtaTheme.textStyles.footnote1,
                        color = if (exported) colors.primary else colors.onSurfaceSecondary,
                        maxLines = 1,
                    )
                }
            }
            if (copyContent.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .etaSurface(
                            color = colors.onSurface.copy(alpha = if (isDark) 0.09f else 0.059f),
                            cornerRadius = 16.dp,
                        )
                        .clickable {
                            @Suppress("DEPRECATION")
                            clipboardManager.setText(AnnotatedString(copyContent))
                            copied = true
                        }
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    EtaIcon(
                        imageVector = if (copied) EtaIcons.Ok else EtaIcons.Copy,
                        contentDescription = null,
                        modifier = Modifier.size(13.dp),
                        tint = if (copied) colors.primary else colors.onSurfaceSecondary,
                    )
                    EtaText(
                        text = stringResource(if (copied) R.string.copy_copied else R.string.ui_copy_4edd1d),
                        style = EtaTheme.textStyles.footnote1,
                        color = if (copied) colors.primary else colors.onSurfaceSecondary,
                        maxLines = 1,
                    )
                }
            }
        }
        if (exportedSlug != null) {
            EtaText(
                text = stringResource(R.string.mind_brief_exported_hint, exportedSlug),
                style = EtaTheme.textStyles.footnote2,
                color = colors.primary,
            )
        } else if (exportFailed) {
            EtaText(
                text = stringResource(R.string.mind_brief_export_failed),
                style = EtaTheme.textStyles.footnote2,
                color = StatusError,
            )
        }
    }
}

/** 首页空态点击「正在替你留心 N 项关注课题」弹出的活跃关注与简报概览抽屉。 */
@Composable
internal fun QuietDeskFocusOverviewSheet(
    show: Boolean,
    overview: QuietDeskFocusOverviewUi,
    onSelectBrief: (MindBriefSummaryUi) -> Unit,
    onDismiss: () -> Unit,
) {
    val density = LocalDensity.current
    val maxSheetHeight = with(density) { LocalWindowInfo.current.containerSize.height.toDp() } * 0.72f
    val colors = EtaTheme.colors
    EtaBottomSheet(
        visible = show,
        title = stringResource(R.string.mind_quiet_desk_sheet_title),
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
            if (overview.activeItems.isEmpty() && overview.recentBriefs.isEmpty()) {
                EtaText(
                    text = stringResource(R.string.mind_quiet_desk_sheet_empty),
                    style = EtaTheme.textStyles.body2,
                    color = colors.onSurfaceVariantSummary,
                )
            } else {
                if (overview.activeItems.isNotEmpty()) {
                    EtaCouiText(
                        text = stringResource(R.string.mind_quiet_desk_sheet_topics),
                        kind = CouiTextKind.GroupTitle,
                        color = colors.onSurfaceVariantSummary,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    )
                    ProactiveSheetCard {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 13.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            overview.activeItems.forEach { topic ->
                                Row(
                                    verticalAlignment = Alignment.Top,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .padding(top = 8.dp)
                                            .size(4.5.dp)
                                            .clip(CircleShape)
                                            .background(colors.primary.copy(alpha = 0.65f)),
                                    )
                                    EtaText(
                                        text = topic,
                                        style = EtaTheme.textStyles.body2.copy(lineHeight = 20.sp),
                                        color = colors.onSurface,
                                    )
                                }
                            }
                        }
                    }
                }

                if (overview.recentBriefs.isNotEmpty()) {
                    EtaCouiText(
                        text = stringResource(R.string.mind_quiet_desk_sheet_briefs),
                        kind = CouiTextKind.GroupTitle,
                        color = colors.onSurfaceVariantSummary,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    )
                    ProactiveSheetCard {
                        overview.recentBriefs.forEach { brief ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onSelectBrief(brief) }
                                    .padding(horizontal = 16.dp, vertical = 13.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                EtaIcon(
                                    imageVector = EtaIcons.Document,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                    tint = colors.primary,
                                )
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    EtaText(
                                        text = brief.title,
                                        style = EtaTheme.textStyles.body2.copy(fontWeight = FontWeight.Medium),
                                        color = colors.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    if (brief.summary.isNotBlank()) {
                                        EtaText(
                                            text = brief.summary,
                                            style = EtaTheme.textStyles.footnote2,
                                            color = colors.onSurfaceVariantSummary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                                EtaIcon(
                                    imageVector = EtaIcons.ChevronForward,
                                    contentDescription = null,
                                    modifier = Modifier.size(14.dp),
                                    tint = colors.onSurfaceVariantActions,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/** COUI 卡片表面：替代旧玻璃卡片，圆角与 surfaceContainer 与设置分组同族。 */
@Composable
private fun ProactiveSheetCard(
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
