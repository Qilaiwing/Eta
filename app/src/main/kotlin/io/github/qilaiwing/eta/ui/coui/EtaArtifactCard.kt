package io.github.qilaiwing.eta.ui.coui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.itos.coui.layout.CouiPageDefaults
import io.github.qilaiwing.eta.R
import java.util.Locale

/**
 * 产出物卡片统一组件：聊天流里「工具产出了什么」的卡（已发文件、下载完成、链接、
 * 来源、生图、禁漫/Pixiv 结果、富块文档/任务/表单）共用同一套外壳、行与卡头，
 * 不再各卡自绘半径/底色/描边/图标槽。
 *
 * 规格（对齐 COUI 分组族）：
 * - 外壳 [EtaArtifactCardShell]：半径 [CouiPageDefaults.shape]（24dp 连续曲率）、
 *   底色 [rememberEtaPageColors] 的 card、0.5dp 描边；整卡可点时带 [Role.Button]。
 * - 行 [EtaArtifactRow]：左槽 [EtaColorIcon]（28dp 槽 / 22dp 彩色字形）、标题与
 *   副标题各 1 行截断、右侧槽放徽标/状态/操作/chevron，可选底部进度条，
 *   最小高 60dp（嵌入大卡/抽屉分组时 [EtaArtifactRow] 的 embedded 形态无自有外壳）。
 * - 卡头 [EtaArtifactHeader]：无外壳版行首，供大卡在 shell 内作标题行。
 *
 * 图标一律经 [EtaArtifactKind] 映射到既有 [EtaIcons] 字形 + [EtaIconCategory] 类别色，
 * 与设置入口同一套语义编码；状态经 [EtaArtifactStatus] 统一文案与色调，
 * Cancelled 与 Failed 分开（取消是中性终态，不染红）。
 */

/** 产出物状态：生成中/排队/成功/失败/已取消/警告，文案与色调在此收敛。 */
enum class EtaArtifactStatus {
    Generating,
    Queued,
    Success,
    Failed,
    Cancelled,
    Warning,
}

/** 产出物类别：决定左槽字形与类别色，见 [EtaArtifactKind.icon] / [EtaArtifactKind.category]。 */
enum class EtaArtifactKind {
    Document,
    Code,
    ImageFile,
    Audio,
    Video,
    Archive,
    GenericFile,
    Folder,
    Link,
    GeneratedImage,
    Manga,
    Pixiv,
    Task,
    Chart,
    Download,
    Space,
}

/** 类别 → 既有字形（只用 [EtaIcons] 现有字形，不新造）。 */
val EtaArtifactKind.icon: ImageVector
    get() = when (this) {
        EtaArtifactKind.Document -> EtaIcons.Document
        EtaArtifactKind.Code -> EtaIcons.Code
        EtaArtifactKind.ImageFile -> EtaIcons.Image
        EtaArtifactKind.Audio -> EtaIcons.Music1
        EtaArtifactKind.Video -> EtaIcons.Videocam
        EtaArtifactKind.Archive -> EtaIcons.Compress
        EtaArtifactKind.GenericFile -> EtaIcons.File
        EtaArtifactKind.Folder -> EtaIcons.Folder
        EtaArtifactKind.Link -> EtaIcons.Router
        EtaArtifactKind.GeneratedImage -> EtaIcons.Ai
        EtaArtifactKind.Manga -> EtaIcons.BookCourseSchedule
        EtaArtifactKind.Pixiv -> EtaIcons.Palette
        EtaArtifactKind.Task -> EtaIcons.Tasks
        EtaArtifactKind.Chart -> EtaIcons.DigitalStatistics
        EtaArtifactKind.Download -> EtaIcons.Download
        EtaArtifactKind.Space -> EtaIcons.Widget
    }

/** 类别 → 类别色（与设置入口同编码：蓝=模型、紫=扩展、橙=工具、绿=完成类……）。 */
val EtaArtifactKind.category: EtaIconCategory
    get() = when (this) {
        EtaArtifactKind.Document -> EtaIconCategory.Memory
        EtaArtifactKind.Code -> EtaIconCategory.Tool
        EtaArtifactKind.ImageFile -> EtaIconCategory.Model
        EtaArtifactKind.Audio -> EtaIconCategory.Extension
        EtaArtifactKind.Video -> EtaIconCategory.Danger
        EtaArtifactKind.Archive -> EtaIconCategory.General
        EtaArtifactKind.GenericFile -> EtaIconCategory.Neutral
        EtaArtifactKind.Folder -> EtaIconCategory.Warning
        EtaArtifactKind.Link -> EtaIconCategory.Assistant
        EtaArtifactKind.GeneratedImage -> EtaIconCategory.Model
        EtaArtifactKind.Manga -> EtaIconCategory.Extension
        EtaArtifactKind.Pixiv -> EtaIconCategory.Extension
        EtaArtifactKind.Task -> EtaIconCategory.Permission
        EtaArtifactKind.Chart -> EtaIconCategory.Model
        EtaArtifactKind.Download -> EtaIconCategory.Permission
        EtaArtifactKind.Space -> EtaIconCategory.Extension
    }

/** 按文件名扩展名粗分文件类别；目录恒为 [EtaArtifactKind.Folder]。 */
fun artifactKindForFileName(fileName: String, isDirectory: Boolean = false): EtaArtifactKind {
    if (isDirectory) return EtaArtifactKind.Folder
    val extension = fileName.substringAfterLast('.', "").lowercase(Locale.US)
    return when (extension) {
        in DOCUMENT_EXTENSIONS -> EtaArtifactKind.Document
        in CODE_EXTENSIONS -> EtaArtifactKind.Code
        in IMAGE_EXTENSIONS -> EtaArtifactKind.ImageFile
        in AUDIO_EXTENSIONS -> EtaArtifactKind.Audio
        in VIDEO_EXTENSIONS -> EtaArtifactKind.Video
        in ARCHIVE_EXTENSIONS -> EtaArtifactKind.Archive
        else -> EtaArtifactKind.GenericFile
    }
}

private val DOCUMENT_EXTENSIONS = setOf(
    "txt", "md", "markdown", "pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx",
    "odt", "ods", "odp", "rtf", "csv", "epub", "log",
)
private val CODE_EXTENSIONS = setOf(
    "kt", "kts", "java", "py", "js", "ts", "tsx", "jsx", "c", "h", "cpp", "hpp",
    "cs", "go", "rs", "swift", "sh", "bash", "zsh", "json", "xml", "yaml", "yml",
    "toml", "ini", "gradle", "html", "css", "sql", "rb", "php", "lua",
)
private val IMAGE_EXTENSIONS = setOf(
    "png", "jpg", "jpeg", "gif", "webp", "bmp", "svg", "heic", "heif", "avif", "ico",
)
private val AUDIO_EXTENSIONS = setOf(
    "mp3", "wav", "flac", "ogg", "m4a", "aac", "opus", "mid", "midi",
)
private val VIDEO_EXTENSIONS = setOf(
    "mp4", "mkv", "webm", "mov", "avi", "flv", "m4v", "3gp", "ts",
)
private val ARCHIVE_EXTENSIONS = setOf(
    "zip", "rar", "7z", "tar", "gz", "bz2", "xz", "apk", "jar", "iso", "dmg",
)

/**
 * 产出物大小的唯一格式化入口（B/KB/MB/GB/TB，一位小数）。
 * 旧的 formatDownloadSize / formatFileSize 等各自实现逐步收敛到这里。
 */
fun formatArtifactSize(bytes: Long): String {
    if (bytes < 1024L) return "${bytes.coerceAtLeast(0L)} B"
    val units = arrayOf("KB", "MB", "GB", "TB")
    var value = bytes.toDouble()
    var unitIndex = -1
    while (value >= 1024.0 && unitIndex < units.lastIndex) {
        value /= 1024.0
        unitIndex++
    }
    return String.format(Locale.US, "%.1f %s", value, units[unitIndex])
}

/** 状态色调：成功绿、失败红、警告黄、取消/排队中性、生成中主色（与 StatusColors 对齐）。 */
@Composable
fun EtaArtifactStatus.toneColor(): Color = when (this) {
    EtaArtifactStatus.Generating -> EtaTheme.colors.primary
    EtaArtifactStatus.Queued -> EtaTheme.colors.onSurfaceVariantSummary
    EtaArtifactStatus.Success -> Color(0xFF34A853)
    EtaArtifactStatus.Failed -> EtaTheme.colors.error
    EtaArtifactStatus.Cancelled -> EtaTheme.colors.onSurfaceVariantSummary
    EtaArtifactStatus.Warning -> Color(0xFFF9AB00)
}

@Composable
fun EtaArtifactStatus.label(): String = stringResource(
    when (this) {
        EtaArtifactStatus.Generating -> R.string.artifact_status_generating
        EtaArtifactStatus.Queued -> R.string.artifact_status_queued
        EtaArtifactStatus.Success -> R.string.tool_status_success
        EtaArtifactStatus.Failed -> R.string.tool_status_failed
        EtaArtifactStatus.Cancelled -> R.string.status_cancelled
        EtaArtifactStatus.Warning -> R.string.artifact_status_warning
    },
)

/**
 * 产出物大卡外壳：COUI 分组半径 + 页面 card 底 + 0.5dp 描边。
 * [containerColor] / [borderColor] 仅供状态染色（如失败红描边、气泡内半透明底）覆盖，
 * 默认值即统一规格；[onClick] 非空时整卡可点并带 [Role.Button] 语义。
 */
@Composable
fun EtaArtifactCardShell(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    enabled: Boolean = true,
    containerColor: Color? = null,
    borderColor: Color? = null,
    contentPadding: PaddingValues = PaddingValues(14.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = CouiPageDefaults.shape
    var shellModifier = modifier
        .etaSurface(color = containerColor ?: rememberEtaPageColors().card, shape = shape)
        .etaBorder(
            width = 0.5.dp,
            color = borderColor ?: EtaTheme.colors.outline.copy(alpha = 0.24f),
            shape = shape,
        )
    if (onClick != null) {
        shellModifier = shellModifier.clickable(
            enabled = enabled,
            role = Role.Button,
            onClick = onClick,
        )
    }
    Column(
        modifier = shellModifier.padding(contentPadding),
        content = content,
    )
}

/**
 * 无外壳卡头：[EtaColorIcon] 左槽 + 标题/副标题 + 右侧徽标/状态/操作槽。
 * 大卡在 [EtaArtifactCardShell] 内用它作标题行，与行卡共用同一排版。
 */
@Composable
fun EtaArtifactHeader(
    icon: ImageVector,
    category: EtaIconCategory,
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    badge: String? = null,
    status: EtaArtifactStatus? = null,
    titleColor: Color? = null,
    subtitleColor: Color? = null,
    iconTint: Color? = null,
    trailingContent: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (iconTint != null) {
            // 状态染色卡头（错误红/警告黄）：同槽宽的裸字形，不走类别色。
            Box(
                modifier = Modifier.size(EtaIconSizes.LeadingTile),
                contentAlignment = Alignment.Center,
            ) {
                EtaIcon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(EtaIconSizes.LeadingGlyph),
                    tint = iconTint,
                )
            }
        } else {
            EtaColorIcon(icon = icon, category = category)
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            EtaText(
                text = title,
                style = EtaTheme.textStyles.body2.copy(
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                ),
                color = titleColor ?: EtaTheme.colors.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                EtaText(
                    text = subtitle,
                    style = EtaTheme.textStyles.footnote2.copy(fontSize = 11.5.sp),
                    color = subtitleColor ?: EtaTheme.colors.onSurfaceVariantSummary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (badge != null || status != null || trailingContent != null) {
            Spacer(modifier = Modifier.width(8.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (badge != null) EtaArtifactBadge(text = badge)
                if (status != null) EtaArtifactStatusPill(status = status)
                trailingContent?.invoke()
            }
        }
    }
}

/** [EtaArtifactHeader] 的类别版：图标与类别色由 [kind] 决定。 */
@Composable
fun EtaArtifactHeader(
    kind: EtaArtifactKind,
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    badge: String? = null,
    status: EtaArtifactStatus? = null,
    titleColor: Color? = null,
    subtitleColor: Color? = null,
    trailingContent: (@Composable () -> Unit)? = null,
) {
    EtaArtifactHeader(
        icon = kind.icon,
        category = kind.category,
        title = title,
        modifier = modifier,
        subtitle = subtitle,
        badge = badge,
        status = status,
        titleColor = titleColor,
        subtitleColor = subtitleColor,
        trailingContent = trailingContent,
    )
}

/**
 * 产出物行卡：一行说清「产出了什么 + 状态/去向」。
 *
 * - 默认带 [EtaArtifactCardShell] 外壳；[embedded] 时无自有外壳，供大卡内部
 *   （Pixiv 下载完成）与抽屉分组（来源列表）复用同一行规格而不套娃。
 * - [onClick] 非空时整卡可点（[Role.Button]）且默认显示 chevron；
 *   不可点时不画 chevron，避免误导。
 * - [progress] 非空时在行下方画进度条（0f..1f）；[leadingContent] 供封面缩略图
 *   等特殊左槽覆盖默认 [EtaColorIcon]，其余排版不变。
 */
@Composable
fun EtaArtifactRow(
    icon: ImageVector,
    category: EtaIconCategory,
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    badge: String? = null,
    status: EtaArtifactStatus? = null,
    progress: Float? = null,
    onClick: (() -> Unit)? = null,
    enabled: Boolean = true,
    embedded: Boolean = false,
    showChevron: Boolean = onClick != null,
    containerColor: Color? = null,
    borderColor: Color? = null,
    titleColor: Color? = null,
    subtitleColor: Color? = null,
    leadingContent: (@Composable () -> Unit)? = null,
    trailingContent: (@Composable () -> Unit)? = null,
) {
    val rowContent: @Composable () -> Unit = {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = if (embedded) 32.dp else 36.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (leadingContent != null) {
                    leadingContent()
                } else {
                    EtaColorIcon(icon = icon, category = category, enabled = enabled)
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    EtaText(
                        text = title,
                        style = EtaTheme.textStyles.body2.copy(
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                        ),
                        color = titleColor ?: EtaTheme.colors.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (!subtitle.isNullOrBlank()) {
                        EtaText(
                            text = subtitle,
                            style = EtaTheme.textStyles.footnote2.copy(fontSize = 11.5.sp),
                            color = subtitleColor ?: EtaTheme.colors.onSurfaceVariantSummary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (badge != null || status != null || trailingContent != null || showChevron) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (badge != null) EtaArtifactBadge(text = badge)
                        if (status != null) EtaArtifactStatusPill(status = status)
                        trailingContent?.invoke()
                        if (showChevron) {
                            EtaIcon(
                                imageVector = EtaIcons.ChevronForward,
                                contentDescription = null,
                                modifier = Modifier.size(EtaIconSizes.Inline),
                                tint = subtitleColor ?: EtaTheme.colors.onSurfaceVariantActions,
                            )
                        }
                    }
                }
            }
            if (progress != null) {
                Spacer(modifier = Modifier.height(8.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(EtaTheme.colors.surfaceContainerHighest),
                ) {
                    val fraction = progress.coerceIn(0f, 1f)
                    if (fraction > 0f) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(fraction)
                                .fillMaxHeight()
                                .clip(CircleShape)
                                .background(EtaTheme.colors.primary),
                        )
                    }
                }
            }
        }
    }
    if (embedded) {
        var embeddedModifier = modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
        if (onClick != null) {
            embeddedModifier = embeddedModifier.clickable(
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            )
        }
        Box(
            modifier = embeddedModifier.padding(horizontal = 16.dp, vertical = 10.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            rowContent()
        }
    } else {
        EtaArtifactCardShell(
            modifier = modifier.fillMaxWidth().heightIn(min = 60.dp),
            onClick = onClick,
            enabled = enabled,
            containerColor = containerColor,
            borderColor = borderColor,
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
        ) {
            rowContent()
        }
    }
}

/** [EtaArtifactRow] 的类别版：图标与类别色由 [kind] 决定。 */
@Composable
fun EtaArtifactRow(
    kind: EtaArtifactKind,
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    badge: String? = null,
    status: EtaArtifactStatus? = null,
    progress: Float? = null,
    onClick: (() -> Unit)? = null,
    enabled: Boolean = true,
    embedded: Boolean = false,
    showChevron: Boolean = onClick != null,
    containerColor: Color? = null,
    borderColor: Color? = null,
    titleColor: Color? = null,
    subtitleColor: Color? = null,
    leadingContent: (@Composable () -> Unit)? = null,
    trailingContent: (@Composable () -> Unit)? = null,
) {
    EtaArtifactRow(
        icon = kind.icon,
        category = kind.category,
        title = title,
        modifier = modifier,
        subtitle = subtitle,
        badge = badge,
        status = status,
        progress = progress,
        onClick = onClick,
        enabled = enabled,
        embedded = embedded,
        showChevron = showChevron,
        containerColor = containerColor,
        borderColor = borderColor,
        titleColor = titleColor,
        subtitleColor = subtitleColor,
        leadingContent = leadingContent,
        trailingContent = trailingContent,
    )
}

/** 中性徽标（格式、序号等短标签）。 */
@Composable
fun EtaArtifactBadge(text: String, modifier: Modifier = Modifier) {
    EtaText(
        text = text,
        style = EtaTheme.textStyles.footnote2.copy(
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
        ),
        color = EtaTheme.colors.onSurfaceVariantSummary,
        maxLines = 1,
        modifier = modifier
            .clip(CircleShape)
            .background(EtaTheme.colors.surfaceContainerHighest)
            .padding(horizontal = 7.dp, vertical = 3.dp),
    )
}

/** 状态徽标：生成中带转圈，取消为中性色（不与失败混同）。 */
@Composable
fun EtaArtifactStatusPill(status: EtaArtifactStatus, modifier: Modifier = Modifier) {
    val tone = status.toneColor()
    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(tone.copy(alpha = 0.12f))
            .padding(horizontal = 7.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (status == EtaArtifactStatus.Generating || status == EtaArtifactStatus.Queued) {
            EtaLoadingIndicator(size = 11.dp, color = tone)
        }
        EtaText(
            text = status.label(),
            style = EtaTheme.textStyles.footnote2.copy(
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
            ),
            color = tone,
            maxLines = 1,
        )
    }
}
