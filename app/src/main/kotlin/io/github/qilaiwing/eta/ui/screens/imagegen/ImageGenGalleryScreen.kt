package io.github.qilaiwing.eta.ui.screens.imagegen

import io.github.qilaiwing.eta.ui.coui.EtaIcons

import android.widget.Toast
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.qilaiwing.eta.R
import io.github.qilaiwing.eta.agent.imagegen.GeneratedImageRecord
import io.github.qilaiwing.eta.agent.imagegen.GeneratedImageStore
import io.github.qilaiwing.eta.ui.app.LocalHorizontalCutoutSides
import io.github.qilaiwing.eta.ui.components.ListEmptyState
import io.github.qilaiwing.eta.ui.components.LocalChatImagePreviewer
import io.github.qilaiwing.eta.ui.components.ScaffoldPage
import io.github.qilaiwing.eta.ui.components.TopBarActionButton
import io.github.qilaiwing.eta.ui.components.chat.rememberChatImageBitmap
import io.github.qilaiwing.eta.ui.coui.EtaConfirmDialog
import io.github.qilaiwing.eta.ui.coui.EtaMenu
import io.github.qilaiwing.eta.ui.coui.EtaMenuItem
import io.github.qilaiwing.eta.ui.coui.EtaText
import io.github.qilaiwing.eta.ui.coui.EtaTheme
import io.github.qilaiwing.eta.ui.layout.MaxPageContentWidth
import io.github.qilaiwing.eta.ui.layout.adaptiveGridColumnCount
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

private val GalleryGridMinColumnWidth = 172.dp
private val GalleryTileCornerRadius = 12.dp
private val GalleryGridSpacing = 6.dp

@Composable
internal fun ImageGenGalleryScreen(
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val previewer = LocalChatImagePreviewer.current
    var records by remember { mutableStateOf<List<GeneratedImageRecord>>(emptyList()) }
    var totalBytes by remember { mutableStateOf(0L) }
    var confirmClearAll by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<GeneratedImageRecord?>(null) }
    var retainedDelete by remember { mutableStateOf<GeneratedImageRecord?>(null) }
    var menuRecord by remember { mutableStateOf<GeneratedImageRecord?>(null) }
    var retainedMenuRecord by remember { mutableStateOf<GeneratedImageRecord?>(null) }
    var menuAnchor by remember { mutableStateOf<Rect?>(null) }
    if (pendingDelete != null) retainedDelete = pendingDelete
    if (menuRecord != null) retainedMenuRecord = menuRecord

    fun reload() {
        scope.launch {
            val (list, bytes) = withContext(Dispatchers.IO) {
                GeneratedImageStore.listRecords(context) to GeneratedImageStore.totalStorageBytes(context)
            }
            records = list
            totalBytes = bytes
        }
    }

    LaunchedEffect(Unit) { reload() }

    val imagePaths = remember(records) { records.map { it.filePath } }

    val saveSingle: (GeneratedImageRecord) -> Unit = { rec ->
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                GeneratedImageStore.saveToSystemGallery(context, rec.filePath)
            }
            if (result.isSuccess) {
                haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                Toast.makeText(
                    context,
                    resources.getString(R.string.ui_misc_image_saved_gallery),
                    Toast.LENGTH_SHORT,
                ).show()
            } else {
                Toast.makeText(
                    context,
                    resources.getString(R.string.ui_misc_save_failed_retry),
                    Toast.LENGTH_SHORT,
                ).show()
            }
        }
    }

    val shareSingle: (GeneratedImageRecord) -> Unit = { rec ->
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                GeneratedImageStore.shareImage(context, rec.filePath)
            }
            if (result.isFailure) {
                Toast.makeText(
                    context,
                    resources.getString(R.string.ui_misc_share_failed),
                    Toast.LENGTH_SHORT,
                ).show()
            }
        }
    }

    val deleteSingle: (GeneratedImageRecord) -> Unit = { rec ->
        scope.launch {
            val ok = withContext(Dispatchers.IO) { GeneratedImageStore.deleteRecord(context, rec.filePath) }
            pendingDelete = null
            reload()
            val msg = resources.getString(
                if (ok) R.string.imagegen_gallery_deleted else R.string.imagegen_gallery_delete_failed,
            )
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
        }
    }

    val clearAll: () -> Unit = {
        scope.launch {
            val count = withContext(Dispatchers.IO) { GeneratedImageStore.clearAll(context) }
            confirmClearAll = false
            reload()
            val msg = if (count > 0) {
                resources.getQuantityString(R.plurals.imagegen_gallery_cleared, count, count)
            } else {
                resources.getString(R.string.imagegen_gallery_nothing_to_clear)
            }
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val layoutDirection = LocalLayoutDirection.current
        val cutoutPadding = WindowInsets.displayCutout
            .union(WindowInsets.navigationBars)
            .only(LocalHorizontalCutoutSides.current)
            .asPaddingValues()
        val cutoutHorizontal = cutoutPadding.calculateStartPadding(layoutDirection) +
            cutoutPadding.calculateEndPadding(layoutDirection)
        val effectiveWidth = (maxWidth.coerceAtMost(MaxPageContentWidth) - cutoutHorizontal).coerceAtLeast(0.dp)
        val columns = adaptiveGridColumnCount(
            availableWidth = effectiveWidth,
            minColumnWidth = GalleryGridMinColumnWidth,
            minColumns = 2,
            maxColumns = 4,
        )
        // 列数变化时重建坐标表并在当帧布局期重新采集可见项，删除或清空后剔除越界旧索引。
        val itemBounds = remember(columns) { mutableStateMapOf<Int, Rect>() }
        val itemBitmaps = remember { HashMap<Int, ImageBitmap>() }
        LaunchedEffect(records.size, itemBounds) {
            itemBounds.keys.removeAll { it >= records.size }
            itemBitmaps.keys.removeAll { it >= records.size }
        }
        val openAt: (Int) -> Unit = { idx ->
            previewer?.open(
                images = imagePaths,
                initialIndex = idx,
                groupKey = "image_gen_gallery",
                sourceBoundsProvider = { page -> itemBounds[page] },
                placeholderBitmapProvider = { page -> itemBitmaps[page] },
                sourceCornerRadius = GalleryTileCornerRadius,
            )
        }
        val rows = remember(records, columns) { records.chunked(columns) }

        ScaffoldPage(
            title = stringResource(R.string.image_gen_gallery_title),
            onBack = onBack,
            actions = {
                if (records.isNotEmpty()) {
                    TopBarActionButton(
                        icon = EtaIcons.Delete,
                        contentDescription = stringResource(R.string.imagegen_gallery_clear_all_desc),
                        onClick = { confirmClearAll = true },
                    )
                }
            },
            overlay = {
                val activeMenu = menuRecord ?: retainedMenuRecord
                val activeAnchor = menuAnchor
                if (activeAnchor != null) {
                    EtaMenu(
                        expanded = menuRecord != null,
                        onDismissRequest = { menuRecord = null },
                        items = listOf(
                            EtaMenuItem(
                                value = GalleryMenuAction.SAVE,
                                text = stringResource(R.string.action_save),
                                icon = EtaIcons.Download,
                            ),
                            EtaMenuItem(
                                value = GalleryMenuAction.SHARE,
                                text = stringResource(R.string.ui_misc_share),
                                icon = EtaIcons.Share,
                            ),
                            EtaMenuItem(
                                value = GalleryMenuAction.DELETE,
                                text = stringResource(R.string.action_delete),
                                icon = EtaIcons.Delete,
                            ),
                        ),
                        onItemClick = { item ->
                            val target = activeMenu
                            menuRecord = null
                            if (target != null) {
                                when (item.value) {
                                    GalleryMenuAction.SAVE -> saveSingle(target)
                                    GalleryMenuAction.SHARE -> shareSingle(target)
                                    GalleryMenuAction.DELETE -> pendingDelete = target
                                }
                            }
                        },
                        anchorBounds = IntRect(
                            left = activeAnchor.left.roundToInt(),
                            top = activeAnchor.top.roundToInt(),
                            right = activeAnchor.right.roundToInt(),
                            bottom = activeAnchor.bottom.roundToInt(),
                        ),
                    )
                }
                EtaConfirmDialog(
                    visible = confirmClearAll,
                    title = stringResource(R.string.imagegen_gallery_clear_title),
                    message = pluralStringResource(
                        R.plurals.imagegen_gallery_clear_message,
                        records.size,
                        records.size,
                        formatImageStorageSize(totalBytes),
                    ),
                    confirmText = stringResource(R.string.imagegen_action_clear),
                    cancelText = stringResource(R.string.action_cancel),
                    destructive = true,
                    onConfirm = clearAll,
                    onDismissRequest = { confirmClearAll = false },
                )
                val activeDelete = pendingDelete ?: retainedDelete
                EtaConfirmDialog(
                    visible = pendingDelete != null,
                    title = stringResource(R.string.imagegen_gallery_delete_title),
                    message = stringResource(R.string.imagegen_gallery_delete_message),
                    confirmText = stringResource(R.string.action_delete),
                    cancelText = stringResource(R.string.action_cancel),
                    confirmEnabled = activeDelete != null,
                    destructive = true,
                    onConfirm = { activeDelete?.let(deleteSingle) },
                    onDismissRequest = { pendingDelete = null },
                )
            },
        ) {
            if (records.isEmpty()) {
                item(key = "empty") {
                    ListEmptyState(
                        imageVector = EtaIcons.Image,
                        title = stringResource(R.string.imagegen_gallery_empty_title),
                        summary = stringResource(R.string.imagegen_gallery_empty_summary),
                    )
                }
            } else {
                item(key = "summary") {
                    EtaText(
                        text = pluralStringResource(
                            R.plurals.imagegen_gallery_header_summary,
                            records.size,
                            records.size,
                            formatImageStorageSize(totalBytes),
                        ),
                        fontSize = 12.sp,
                        color = EtaTheme.colors.onSurfaceVariantSummary,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                    )
                }
                items(rows.size, key = { idx -> rows[idx].joinToString("|") { it.id } }) { rowIdx ->
                    val rowItems = rows[rowIdx]
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = GalleryGridSpacing / 2),
                        horizontalArrangement = Arrangement.spacedBy(GalleryGridSpacing),
                    ) {
                        rowItems.forEachIndexed { colIdx, item ->
                            val globalIdx = rowIdx * columns + colIdx
                            GalleryImageTile(
                                record = item,
                                index = globalIdx,
                                modifier = Modifier.weight(1f),
                                onBoundsChanged = { itemBounds[globalIdx] = it },
                                onBitmapReady = { itemBitmaps[globalIdx] = it },
                                onClick = { openAt(globalIdx) },
                                onLongClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    menuAnchor = itemBounds[globalIdx]
                                    menuRecord = item
                                },
                            )
                        }
                        repeat(columns - rowItems.size) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun GalleryImageTile(
    record: GeneratedImageRecord,
    index: Int,
    modifier: Modifier = Modifier,
    onBoundsChanged: (Rect) -> Unit,
    onBitmapReady: (ImageBitmap) -> Unit,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val previewer = LocalChatImagePreviewer.current
    val bitmap = rememberChatImageBitmap(record.filePath, maxDimensionPx = 560)
    if (bitmap != null) onBitmapReady(bitmap)

    Box(
        modifier = modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(GalleryTileCornerRadius))
            .background(EtaTheme.colors.surfaceContainerHigh)
            .onGloballyPositioned { coords ->
                if (coords.isAttached) onBoundsChanged(coords.boundsInWindow())
            }
            .graphicsLayer {
                alpha = if (previewer?.isPresenting("image_gen_gallery", index) == true) 0f else 1f
            }
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick,
            ),
    ) {
        if (bitmap != null) {
            Image(
                bitmap = bitmap,
                contentDescription = record.prompt.ifBlank { stringResource(R.string.imagegen_generated_image_desc) },
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

private enum class GalleryMenuAction {
    SAVE,
    SHARE,
    DELETE,
}
