package io.github.qilaiwing.eta.ui.components.chat
import io.github.qilaiwing.eta.ui.coui.EtaIconSizes
import io.github.qilaiwing.eta.ui.components.chat.shell.ChatChipBorderAlpha
import io.github.qilaiwing.eta.ui.coui.EtaIcons

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import io.github.qilaiwing.eta.R
import io.github.qilaiwing.eta.agent.model.AgentFileReference
import io.github.qilaiwing.eta.agent.model.AgentFileReferenceKind
import io.github.qilaiwing.eta.ui.model.PendingFileReferenceUi
import androidx.compose.ui.window.PopupPositionProvider
import com.itos.coui.dialog.CouiDialogAction
import com.itos.coui.textfield.TextField
import io.github.qilaiwing.eta.ui.coui.EtaAnchoredMenu
import io.github.qilaiwing.eta.ui.coui.EtaColorIcon
import io.github.qilaiwing.eta.ui.coui.artifactKindForFileName
import io.github.qilaiwing.eta.ui.coui.category
import io.github.qilaiwing.eta.ui.coui.icon
import io.github.qilaiwing.eta.ui.coui.EtaDialog
import io.github.qilaiwing.eta.ui.coui.EtaIcon
import io.github.qilaiwing.eta.ui.coui.EtaMenuItem
import io.github.qilaiwing.eta.ui.coui.EtaText
import io.github.qilaiwing.eta.ui.coui.etaBorder
import io.github.qilaiwing.eta.ui.coui.etaSurface
import io.github.qilaiwing.eta.ui.coui.EtaTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

internal val ChatInputPopupMargin = 8.dp
internal val ChatInputPopupSafeMargin = 12.dp
internal val ChatInputPopupMaxHeight = 420.dp
internal val ChatInputActionIconSize = EtaIconSizes.Standard

internal data class InputBarPopupLayout(
    val gap: Dp,
    val maxHeight: Dp,
)

/**
 * 底部输入区弹窗需悬浮在整块输入容器上方，避免回退向上展开时压住按钮与输入栏本身。
 *
 * 与 `TopLayerHost` 注入给 `GlassPopupSurface` 的安全区（`systemBars ∪ displayCutout ∪ ime`）
 * 保持一致：先以相同边界判定实际对齐方向，当轻量菜单高度小于输入栏下方剩余空间而触发向下对齐时，
 * 反推 `gap` 使菜单底边始终停在输入栏上方 [ChatInputPopupMargin]。
 */
internal fun calculateInputBarPopupLayout(
    inputContainerTopPx: Float,
    anchorTopPx: Float,
    anchorBottomPx: Float,
    measuredHeightPx: Float,
    statusBarTopPx: Float,
    windowBottomPx: Float,
    safeMarginPx: Float,
    marginPx: Float,
    density: Float,
    defaultMaxHeightDp: Dp = ChatInputPopupMaxHeight,
): InputBarPopupLayout {
    val maxHeightDp = if (inputContainerTopPx > statusBarTopPx) {
        ((inputContainerTopPx - statusBarTopPx - marginPx - safeMarginPx) / density).dp
    } else {
        defaultMaxHeightDp
    }.coerceIn(96.dp, defaultMaxHeightDp)

    if (inputContainerTopPx <= 0f || anchorBottomPx <= 0f) {
        return InputBarPopupLayout(gap = 0.dp, maxHeight = maxHeightDp)
    }

    val targetBottomPx = inputContainerTopPx - marginPx
    val baseGapPx = (targetBottomPx - anchorBottomPx).coerceAtMost(0f)
    val gapPx = if (measuredHeightPx > 0f && anchorTopPx > 0f) {
        val minTopPx = statusBarTopPx + safeMarginPx
        val shiftedTop = anchorTopPx + baseGapPx
        val below = windowBottomPx - safeMarginPx - shiftedTop
        val above = targetBottomPx - minTopPx
        val willAlignTop = measuredHeightPx <= below || below >= above
        if (willAlignTop) {
            ((targetBottomPx - measuredHeightPx) - anchorTopPx).coerceAtMost(0f)
        } else {
            baseGapPx
        }
    } else {
        baseGapPx
    }
    return InputBarPopupLayout(gap = (gapPx / density).dp, maxHeight = maxHeightDp)
}

/**
 * 附件菜单宿主：不绑定具体触发按钮，供 COUI MessageInputBar 的 leadingAction 在胶囊内触发，
 * 同时保留图片/文件/文件夹/路径四种入口与路径输入弹窗。
 */
@Composable
internal fun AgentAttachmentPickerMenu(
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    onAttachImage: (String) -> Unit,
    onAttachFiles: (List<String>) -> Unit,
    onAttachFolder: (String) -> Unit,
    onAttachFilePath: (String) -> Unit,
    onTriggerReference: (() -> Unit)? = null,
    onTriggerCommand: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    anchorContent: @Composable () -> Unit = {},
) {
    val context = LocalContext.current
    var showPathDialog by remember { mutableStateOf(false) }
    val pathInputState = remember { TextFieldState() }
    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(),
    ) { uris ->
        uris.forEach { uri ->
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }
            onAttachImage(uri.toString())
        }
    }
    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris ->
        if (uris.isNotEmpty()) onAttachFiles(uris.map { it.toString() })
    }
    val folderPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree(),
    ) { uri ->
        if (uri != null) onAttachFolder(uri.toString())
    }

    // 斜杠命令/引用快捷入口与附件项同菜单（上游 GlassTransformPopup 分组对位到 COUI EtaAnchoredMenu）；
    // 文案沿用上游硬编码，图标 Link 在 COUI 图标集无对应，以 Annotation 近似引用语义。
    val options = buildList {
        add(stringResource(R.string.attachment_image))
        add(stringResource(R.string.attachment_file))
        add(stringResource(R.string.attachment_folder))
        add(stringResource(R.string.attachment_enter_path))
        if (onTriggerReference != null) add("引用上下文 (@)")
        if (onTriggerCommand != null) add("快捷命令 (/)")
    }
    val optionIcons = buildList {
        add(EtaIcons.Image)
        add(EtaIcons.File)
        add(EtaIcons.Folder)
        add(EtaIcons.Edit)
        if (onTriggerReference != null) add(EtaIcons.Annotation)
        if (onTriggerCommand != null) add(EtaIcons.Widget)
    }
    val menuItems = remember(options) {
        options.mapIndexed { index, option ->
            EtaMenuItem(value = index, text = option, icon = optionIcons[index])
        }
    }
    val onSelectOption: (Int) -> Unit = { index ->
        when (index) {
            0 -> photoPicker.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
            )
            1 -> filePicker.launch(arrayOf("*/*"))
            2 -> folderPicker.launch(null)
            3 -> {
                pathInputState.clearText()
                showPathDialog = true
            }
            else -> {
                // 4/5 为引用/命令快捷入口（存在性与 options 构建顺序一致）。
                var cursor = 4
                if (onTriggerReference != null) {
                    if (index == cursor) onTriggerReference()
                    cursor++
                }
                if (onTriggerCommand != null && index == cursor) onTriggerCommand()
            }
        }
    }

    EtaAnchoredMenu(
        expanded = expanded,
        onExpandedChange = onExpandedChange,
        items = menuItems,
        onItemClick = { item ->
            onExpandedChange(false)
            onSelectOption(item.value)
        },
        modifier = modifier,
    ) { _ ->
        anchorContent()
    }

    EtaDialog(
        visible = showPathDialog,
        onDismissRequest = { showPathDialog = false },
        title = stringResource(R.string.ui_input_file_path_36d474),
        message = stringResource(R.string.ui_supports_files_and_folders_under_internal_storage_or_520786),
        confirmAction = CouiDialogAction(
            text = stringResource(R.string.attachment_add),
            enabled = pathInputState.text.toString().trim().startsWith('/'),
            onClick = {
                val path = pathInputState.text.toString().trim()
                showPathDialog = false
                onAttachFilePath(path)
            },
        ),
        dismissAction = CouiDialogAction(
            text = stringResource(R.string.action_cancel),
            onClick = { showPathDialog = false },
        ),
    ) {
        TextField(
            state = pathInputState,
            minLines = 1,
            maxLines = 1,
            title = stringResource(R.string.ui_absolute_path_9ac6fc),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp),
        )
    }
}

@Composable
internal fun PendingFileReferenceStrip(
    references: List<PendingFileReferenceUi>,
    onRemoveReference: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState()
    var previousCount by remember { mutableIntStateOf(references.size) }
    LaunchedEffect(references.size) {
        if (references.size > previousCount && references.isNotEmpty()) {
            listState.animateScrollToItem(references.lastIndex)
        }
        previousCount = references.size
    }
    LazyRow(
        state = listState,
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items(
            items = references,
            key = { it.id },
        ) { pending ->
            val reference = pending.reference
            Row(
                modifier = Modifier
                    .animateItem(
                        fadeInSpec = null,
                        placementSpec = spring(
                            dampingRatio = Spring.DampingRatioNoBouncy,
                            stiffness = Spring.StiffnessMediumLow,
                        ),
                        fadeOutSpec = tween(durationMillis = 120),
                    )
                    .attachmentItemEntrance()
                    .height(42.dp)
                    .widthIn(max = 250.dp)
                    .etaSurface(
                        color = EtaTheme.colors.surfaceContainerHigh,
                        cornerRadius = 12.dp,
                    )
                    .etaBorder(
                        width = 0.5.dp,
                        color = EtaTheme.colors.outline.copy(alpha = ChatChipBorderAlpha),
                        cornerRadius = 12.dp,
                    )
                    .padding(start = 12.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val pendingKind = artifactKindForFileName(
                    reference.displayName,
                    isDirectory = reference.kind == AgentFileReferenceKind.Directory,
                )
                EtaColorIcon(icon = pendingKind.icon, category = pendingKind.category)
                EtaText(
                    text = reference.displayName +
                        if (reference.kind == AgentFileReferenceKind.Directory) "/" else "",
                    style = EtaTheme.textStyles.body2,
                    color = EtaTheme.colors.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .clickable { onRemoveReference(pending.id) },
                    contentAlignment = Alignment.Center,
                ) {
                    EtaIcon(
                        imageVector = EtaIcons.Close1,
                        contentDescription = stringResource(R.string.ui_remove_file_reference_04bbfc),
                        modifier = Modifier.size(EtaIconSizes.Meta),
                        tint = EtaTheme.colors.onSurfaceVariantActions,
                    )
                }
            }
        }
    }
}

/**
 * 附件胶囊与缩略图的入场动效：在 graphicsLayer 阶段驱动缩放、纵向微移与透明度，避免引发组合期重组。
 */
internal fun Modifier.attachmentItemEntrance(): Modifier = composed {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        progress.animateTo(
            targetValue = 1f,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = 420f,
            ),
        )
    }
    graphicsLayer {
        val p = progress.value
        alpha = p
        val scale = 0.9f + 0.1f * p
        scaleX = scale
        scaleY = scale
        translationY = (1f - p) * 6.dp.toPx()
    }
}

/**
 * 已发文件引用条：独立于文字气泡、右对齐排布（与上游一致）。
 * 高 38dp（浮层 34dp）、最大宽 280dp（浮层 248dp）、圆角 14dp（浮层 10dp），
 * surfaceContainer 底（浮层固定灰）、无描边，编辑高亮时 1dp primary 描边。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SentFileReferenceFlow(
    references: List<AgentFileReference>,
    assistantOverlay: Boolean = false,
    overlaySurfaceColor: Color = EtaTheme.colors.surfaceContainer,
    highlightBorder: Boolean = false,
    highlightColor: Color = EtaTheme.colors.primary,
    modifier: Modifier = Modifier,
) {
    val colors = EtaTheme.colors
    val cornerRadius = if (assistantOverlay) 10.dp else 14.dp
    val surfaceColor = if (assistantOverlay) overlaySurfaceColor else colors.surfaceContainer
    val textColor = if (assistantOverlay) colors.onSurface else colors.onSurfaceContainer
    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        references.forEach { reference ->
            val isDirectory = reference.kind == AgentFileReferenceKind.Directory
            Row(
                modifier = Modifier
                    .height(if (assistantOverlay) 34.dp else 38.dp)
                    .widthIn(max = if (assistantOverlay) 248.dp else 280.dp)
                    .etaSurface(color = surfaceColor, cornerRadius = cornerRadius)
                    .then(
                        if (highlightBorder) {
                            Modifier.etaBorder(
                                width = 1.dp,
                                color = highlightColor,
                                cornerRadius = cornerRadius,
                            )
                        } else {
                            Modifier
                        },
                    )
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                EtaIcon(
                    imageVector = if (isDirectory) EtaIcons.Folder else EtaIcons.File,
                    contentDescription = null,
                    modifier = Modifier.size(17.dp),
                    tint = colors.primary,
                )
                EtaText(
                    text = reference.displayName + if (isDirectory) "/" else "",
                    style = EtaTheme.textStyles.body2,
                    color = textColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

internal class InputPopupPositionProvider(
    private val inputContainerTopPx: Int,
    private val windowHorizontalInsetPx: Int? = null,
    private val alignToEnd: Boolean = true,
    private val marginPx: Int = 0,
) : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset {
        val physicalEnd = if (layoutDirection == LayoutDirection.Ltr) alignToEnd else !alignToEnd
        val requestedX = when {
            windowHorizontalInsetPx != null && physicalEnd ->
                windowSize.width - popupContentSize.width - marginPx - windowHorizontalInsetPx

            windowHorizontalInsetPx != null ->
                marginPx + windowHorizontalInsetPx

            physicalEnd -> anchorBounds.right - popupContentSize.width - marginPx
            else -> anchorBounds.left + marginPx
        }
        val maxX = (windowSize.width - popupContentSize.width - marginPx).coerceAtLeast(marginPx)
        val requestedY = inputContainerTopPx - popupContentSize.height - marginPx
        val maxY = (windowSize.height - popupContentSize.height - marginPx).coerceAtLeast(marginPx)
        val minY = marginPx.coerceAtMost(maxY)
        return IntOffset(
            x = requestedX.coerceIn(marginPx, maxX),
            y = requestedY.coerceIn(minY, maxY),
        )
    }
}
