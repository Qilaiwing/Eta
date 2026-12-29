package io.github.qilaiwing.eta.ui.components.chat
import androidx.compose.foundation.layout.PaddingValues
import io.github.qilaiwing.eta.ui.coui.EtaArtifactCardShell
import io.github.qilaiwing.eta.ui.coui.EtaArtifactHeader
import io.github.qilaiwing.eta.ui.coui.EtaArtifactKind
import io.github.qilaiwing.eta.ui.coui.EtaArtifactRow
import io.github.qilaiwing.eta.ui.coui.EtaArtifactStatus
import io.github.qilaiwing.eta.ui.coui.EtaIconSizes
import io.github.qilaiwing.eta.ui.coui.EtaIcons
import androidx.compose.ui.graphics.vector.ImageVector

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.qilaiwing.eta.R
import io.github.qilaiwing.eta.agent.imagegen.GeneratedImageActivityPayload
import io.github.qilaiwing.eta.agent.imagegen.GeneratedImageStore
import io.github.qilaiwing.eta.ui.model.ToolActivityMessageUi
import io.github.qilaiwing.eta.ui.model.ToolActivityStatusUi
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import io.github.qilaiwing.eta.ui.coui.EtaIcon
import io.github.qilaiwing.eta.ui.coui.EtaText
import io.github.qilaiwing.eta.ui.coui.etaBorder
import io.github.qilaiwing.eta.ui.coui.etaSurface
import io.github.qilaiwing.eta.ui.coui.EtaTheme
import io.github.qilaiwing.eta.ui.components.ChatImagePreviewer
import io.github.qilaiwing.eta.ui.components.LocalChatImagePreviewer
import io.github.qilaiwing.eta.ui.components.color
import io.github.qilaiwing.eta.ui.components.label
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

/**
 * 聊天流中的原生 AI 生图卡片（脱离工作过程折叠条，直接展示在对话正文）。
 *
 * - Running: 按比例自适应的呼吸加载占位卡片 + 实时计时与提示词预览；
 * - Success: 单图自适应比例 / 多图 2 列紧凑画廊 + 点击 120Hz 原位全屏预览 + 保存/分享/继续编辑；
 * - Failed: 清晰可读的错误卡片。
 */
@Composable
internal fun GeneratedImageMessageCard(
    message: ToolActivityMessageUi,
    assistantOverlay: Boolean = false,
    onEditImage: ((String) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val payload = remember(message.command) { GeneratedImageActivityPayload.decode(message.command) }
    val horizontalPad = if (assistantOverlay) 14.dp else 20.dp

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalPad, vertical = 6.dp),
    ) {
        when (message.status) {
            ToolActivityStatusUi.Running -> {
                GeneratingPlaceholderCard(
                    messageId = message.id,
                    payload = payload,
                    assistantOverlay = assistantOverlay,
                )
            }

            ToolActivityStatusUi.Success -> {
                val images = payload?.images.orEmpty()
                if (images.isNotEmpty()) {
                    GeneratedImagesGalleryCard(
                        messageId = message.id,
                        payload = payload!!,
                        assistantOverlay = assistantOverlay,
                        onEditImage = onEditImage,
                    )
                } else {
                    EtaArtifactRow(
                        kind = EtaArtifactKind.GeneratedImage,
                        title = message.resultSummary
                            ?: stringResource(R.string.imagegen_card_completed),
                        subtitle = payload?.prompt?.takeIf { it.isNotBlank() },
                        status = EtaArtifactStatus.Success,
                        modifier = Modifier.widthIn(max = 324.dp),
                    )
                }
            }

            ToolActivityStatusUi.Failed -> {
                EtaArtifactRow(
                    kind = EtaArtifactKind.GeneratedImage,
                    title = stringResource(R.string.imagegen_card_failed),
                    subtitle = payload?.errorMessage
                        ?: message.outcomeLine()
                        ?: message.resultSummary,
                    status = EtaArtifactStatus.Failed,
                    modifier = Modifier.widthIn(max = 324.dp),
                )
            }

            ToolActivityStatusUi.Cancelled -> {
                EtaArtifactRow(
                    kind = EtaArtifactKind.GeneratedImage,
                    title = stringResource(R.string.imagegen_card_cancelled),
                    subtitle = message.outcomeLine()
                        ?: payload?.prompt?.takeIf { it.isNotBlank() },
                    status = EtaArtifactStatus.Cancelled,
                    modifier = Modifier.widthIn(max = 324.dp),
                )
            }

            ToolActivityStatusUi.Unknown -> {
                EtaArtifactRow(
                    kind = EtaArtifactKind.GeneratedImage,
                    title = stringResource(R.string.tool_status_unknown),
                    subtitle = payload?.errorMessage
                        ?: message.outcomeLine()
                        ?: payload?.prompt?.takeIf { it.isNotBlank() },
                    status = EtaArtifactStatus.Warning,
                    modifier = Modifier.widthIn(max = 324.dp),
                )
            }
        }
    }
}

@Composable
private fun GeneratingPlaceholderCard(
    messageId: String,
    payload: GeneratedImageActivityPayload?,
    assistantOverlay: Boolean,
) {
    var elapsedSeconds by remember(messageId) { mutableIntStateOf(0) }
    LaunchedEffect(messageId) {
        while (true) {
            delay(1_000L)
            elapsedSeconds += 1
        }
    }
    val requestedCount = payload?.requestedCount ?: 1
    val isEditing = (payload?.referenceCount ?: 0) > 0
    val actionLabel = when {
        isEditing && requestedCount > 1 -> stringResource(R.string.imagegen_card_editing_multiple, requestedCount)
        isEditing -> stringResource(R.string.imagegen_card_editing)
        requestedCount > 1 -> stringResource(R.string.imagegen_card_generating_multiple, requestedCount)
        else -> stringResource(R.string.imagegen_card_generating)
    }
    val elapsedLabel = if (elapsedSeconds > 0) {
        stringResource(R.string.imagegen_card_elapsed_seconds, elapsedSeconds)
    } else {
        stringResource(R.string.imagegen_card_please_wait)
    }
    // 占位统一为产出物状态行：生成中徽标 + 耗时/提示词副标题。
    EtaArtifactRow(
        kind = EtaArtifactKind.GeneratedImage,
        title = actionLabel,
        subtitle = listOfNotNull(
            elapsedLabel,
            payload?.prompt?.trim()?.takeIf { it.isNotEmpty() },
        ).joinToString(" · "),
        status = EtaArtifactStatus.Generating,
        modifier = Modifier.widthIn(max = if (assistantOverlay) 260.dp else 324.dp),
    )
}

@Composable
private fun GeneratedImagesGalleryCard(
    messageId: String,
    payload: GeneratedImageActivityPayload,
    assistantOverlay: Boolean,
    onEditImage: ((String) -> Unit)?,
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val previewer = LocalChatImagePreviewer.current.takeUnless { assistantOverlay }
    val imageBounds = remember(messageId) { mutableStateMapOf<Int, Rect>() }
    val imagePaths = remember(payload.images) { payload.images.map { it.filePath } }
    var promptExpanded by rememberSaveable(messageId) { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }

    val surfaceBg = EtaTheme.colors.surfaceContainerHigh
    val titleColor = EtaTheme.colors.onSurface
    val summaryColor = EtaTheme.colors.onSurfaceVariantSummary
    val borderColor = EtaTheme.colors.outline.copy(alpha = 0.14f)
    val maxWidth = if (assistantOverlay) 276.dp else 324.dp

    val openPreviewAt: (Int) -> Unit = { idx ->
        previewer?.open(
            images = imagePaths,
            initialIndex = idx,
            groupKey = messageId,
            sourceBoundsProvider = { page -> imageBounds[page] },
            sourceCornerRadius = 16.dp,
            onEditImage = onEditImage?.let { editCb ->
                { path -> editCb(toAttachableUri(path)) }
            },
        )
    }

    EtaArtifactCardShell(
        modifier = Modifier
            .widthIn(max = maxWidth)
            .fillMaxWidth(),
        contentPadding = PaddingValues(12.dp),
    ) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        EtaArtifactHeader(
            kind = EtaArtifactKind.GeneratedImage,
            title = stringResource(R.string.imagegen_card_title),
            subtitle = listOfNotNull(
                payload.model.takeIf { it.isNotBlank() },
                payload.images.firstOrNull()
                    ?.takeIf { it.width > 0 && it.height > 0 }
                    ?.let { "${it.width}×${it.height}" },
                stringResource(R.string.imagegen_card_image_count, payload.images.size),
            ).joinToString(" · "),
            status = EtaArtifactStatus.Success,
        )
        if (payload.images.size == 1) {
            val item = payload.images.first()
            val ratio = if (item.width > 0 && item.height > 0) {
                (item.width.toFloat() / item.height.toFloat()).coerceIn(0.62f, 1.85f)
            } else {
                parsePlaceholderRatio(payload.aspectRatio)
            }
            GeneratedImageTile(
                filePath = item.filePath,
                groupKey = messageId,
                index = 0,
                previewer = previewer,
                surfaceBg = surfaceBg,
                borderColor = borderColor,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(ratio),
                onBoundsChanged = { rect -> imageBounds[0] = rect },
                onClick = { openPreviewAt(0) },
            )
        } else {
            val rows = payload.images.chunked(2)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                rows.forEachIndexed { rowIdx, rowItems ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        rowItems.forEachIndexed { colIdx, item ->
                            val globalIdx = rowIdx * 2 + colIdx
                            GeneratedImageTile(
                                filePath = item.filePath,
                                groupKey = messageId,
                                index = globalIdx,
                                previewer = previewer,
                                surfaceBg = surfaceBg,
                                borderColor = borderColor,
                                modifier = Modifier
                                    .weight(1f)
                                    .aspectRatio(1f),
                                onBoundsChanged = { rect -> imageBounds[globalIdx] = rect },
                                onClick = { openPreviewAt(globalIdx) },
                            )
                        }
                        if (rowItems.size == 1) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }

        // 图片下方轻巧操作栏（单图或多图首图快捷保存/分享/继续编辑 + 提示词折叠）
        if (!assistantOverlay) {
            val firstPath = payload.images.first().filePath
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ImageCardChipButton(
                    icon = EtaIcons.Download,
                    label = when {
                        saving -> stringResource(R.string.imagegen_card_saving)
                        payload.images.size > 1 -> stringResource(R.string.imagegen_card_save_all)
                        else -> stringResource(R.string.action_save)
                    },
                    enabled = !saving,
                    surfaceBg = surfaceBg,
                    contentColor = titleColor,
                    onClick = {
                        if (saving) return@ImageCardChipButton
                        saving = true
                        scope.launch {
                            val okCount = withContext(Dispatchers.IO) {
                                payload.images.count { img ->
                                    GeneratedImageStore.saveToSystemGallery(context, img.filePath).isSuccess
                                }
                            }
                            saving = false
                            if (okCount > 0) {
                                haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                                val msg = if (okCount == 1) {
                                    resources.getString(R.string.imagegen_card_saved_single)
                                } else {
                                    resources.getString(R.string.imagegen_card_saved_multiple, okCount)
                                }
                                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                            } else {
                                Toast.makeText(
                                    context,
                                    resources.getString(R.string.imagegen_card_save_failed),
                                    Toast.LENGTH_SHORT,
                                ).show()
                            }
                        }
                    },
                )
                ImageCardChipButton(
                    icon = EtaIcons.Share,
                    label = stringResource(R.string.imagegen_card_action_share),
                    surfaceBg = surfaceBg,
                    contentColor = titleColor,
                    onClick = {
                        scope.launch {
                            val res = withContext(Dispatchers.IO) {
                                GeneratedImageStore.shareImage(context, firstPath)
                            }
                            if (res.isFailure) {
                                Toast.makeText(
                                    context,
                                    resources.getString(R.string.imagegen_card_share_failed),
                                    Toast.LENGTH_SHORT,
                                ).show()
                            }
                        }
                    },
                )
                if (onEditImage != null) {
                    ImageCardChipButton(
                        icon = EtaIcons.AiWriting,
                        label = stringResource(R.string.imagegen_card_action_edit),
                        surfaceBg = surfaceBg,
                        contentColor = titleColor,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onEditImage(toAttachableUri(firstPath))
                            Toast.makeText(
                                context,
                                resources.getString(R.string.imagegen_card_edit_loaded_hint),
                                Toast.LENGTH_SHORT,
                            ).show()
                        },
                    )
                }
                Spacer(modifier = Modifier.weight(1f))
                if (payload.prompt.isNotBlank()) {
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable { promptExpanded = !promptExpanded }
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        EtaText(
                            text = stringResource(R.string.imagegen_card_prompt_label),
                            fontSize = 11.sp,
                            color = summaryColor,
                        )
                        EtaIcon(
                            imageVector = if (promptExpanded) EtaIcons.CollapseList else EtaIcons.ExpandList,
                            contentDescription = null,
                            tint = summaryColor,
                            modifier = Modifier.size(EtaIconSizes.Meta),
                        )
                    }
                }
            }

            AnimatedVisibility(visible = promptExpanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(surfaceBg)
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (payload.model.isNotBlank()) {
                        val meta = buildString {
                            append(payload.model)
                            payload.images.firstOrNull()?.takeIf { it.width > 0 && it.height > 0 }?.let {
                                append(" · ${it.width}×${it.height}")
                            }
                        }
                        EtaText(
                            text = meta,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            color = summaryColor,
                        )
                    }
                    EtaText(
                        text = payload.prompt,
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                        color = titleColor.copy(alpha = 0.88f),
                    )
                }
            }
        }
    }
    }
}

@Composable
private fun GeneratedImageTile(
    filePath: String,
    groupKey: Any,
    index: Int,
    previewer: ChatImagePreviewer?,
    surfaceBg: Color,
    borderColor: Color,
    modifier: Modifier = Modifier,
    onBoundsChanged: (Rect) -> Unit,
    onClick: () -> Unit,
) {
    val bitmap = rememberChatImageBitmap(source = filePath, maxDimensionPx = 1600)
    val fileMissing = remember(filePath, bitmap) { bitmap == null && !File(filePath.removePrefix("file://")).isFile }

    Box(
        modifier = modifier
            .onGloballyPositioned { coords ->
                if (coords.isAttached) onBoundsChanged(coords.boundsInWindow())
            }
            .graphicsLayer {
                alpha = if (previewer?.isPresenting(groupKey, index) == true) 0f else 1f
            }
            .etaSurface(color = surfaceBg, cornerRadius = 16.dp)
            .etaBorder(0.75.dp, borderColor, 16.dp)
            .clickable(enabled = bitmap != null && previewer != null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        when {
            bitmap != null -> {
                Image(
                    bitmap = bitmap,
                    contentDescription = stringResource(R.string.imagegen_generated_image_desc),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            fileMissing -> {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.padding(12.dp),
                ) {
                    EtaIcon(
                        imageVector = EtaIcons.Image,
                        contentDescription = null,
                        tint = EtaTheme.colors.onSurfaceVariantSummary,
                        modifier = Modifier.size(EtaIconSizes.Standard),
                    )
                    EtaText(
                        text = stringResource(R.string.imagegen_card_image_missing),
                        fontSize = 11.sp,
                        color = EtaTheme.colors.onSurfaceVariantSummary,
                    )
                }
            }
            else -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(surfaceBg),
                )
            }
        }
    }
}

@Composable
private fun ImageCardChipButton(
    icon: ImageVector,
    label: String,
    surfaceBg: Color,
    contentColor: Color,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(surfaceBg)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        EtaIcon(
            imageVector = icon,
            contentDescription = label,
            tint = contentColor.copy(alpha = if (enabled) 0.85f else 0.4f),
            modifier = Modifier.size(EtaIconSizes.Meta),
        )
        EtaText(
            text = label,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            color = contentColor.copy(alpha = if (enabled) 0.88f else 0.4f),
        )
    }
}

private fun toAttachableUri(path: String): String =
    if (path.startsWith("data:", ignoreCase = true) || path.startsWith("file://", ignoreCase = true) || path.startsWith("content://", ignoreCase = true)) {
        path
    } else {
        File(path).toURI().toString()
    }

private fun parsePlaceholderRatio(ratio: String?): Float = when (ratio?.trim()) {
    "16:9" -> 16f / 9f
    "9:16" -> 9f / 16f
    "4:3" -> 4f / 3f
    "3:4" -> 3f / 4f
    "3:2" -> 3f / 2f
    "2:3" -> 2f / 3f
    else -> 1f
}
