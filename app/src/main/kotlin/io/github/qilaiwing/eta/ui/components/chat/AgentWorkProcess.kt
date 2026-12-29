package io.github.qilaiwing.eta.ui.components.chat
import io.github.qilaiwing.eta.ui.coui.EtaIconCategory
import io.github.qilaiwing.eta.ui.coui.EtaIconSizes
import io.github.qilaiwing.eta.ui.coui.EtaIcons
import androidx.compose.ui.graphics.vector.ImageVector

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.qilaiwing.eta.R
import io.github.qilaiwing.eta.agent.overlay.toolDisplayName
import io.github.qilaiwing.eta.agent.terminal.files.FileActivityPayload
import io.github.qilaiwing.eta.ui.markdown.StreamingMarkdownState
import io.github.qilaiwing.eta.ui.model.AgentChatMessageUi
import io.github.qilaiwing.eta.ui.model.SystemNoticeCode
import io.github.qilaiwing.eta.ui.model.SystemNoticeMessageUi
import io.github.qilaiwing.eta.ui.model.ThinkingMessageUi
import io.github.qilaiwing.eta.ui.model.ToolActivityMessageUi
import io.github.qilaiwing.eta.ui.model.ToolActivityStatusUi
import io.github.qilaiwing.eta.ui.model.ToolSummaryMessageUi
import io.github.qilaiwing.eta.ui.coui.EtaIcon
import io.github.qilaiwing.eta.ui.coui.EtaText
import io.github.qilaiwing.eta.ui.coui.etaBorder
import io.github.qilaiwing.eta.ui.coui.etaSurface
import io.github.qilaiwing.eta.ui.coui.EtaTheme
import io.github.qilaiwing.eta.ui.components.rememberDrawPhasePulse
import io.github.qilaiwing.eta.ui.components.rememberSteppedPhase
import io.github.qilaiwing.eta.ui.components.StatusError
import io.github.qilaiwing.eta.ui.components.categoryForTool
import io.github.qilaiwing.eta.ui.components.color
import io.github.qilaiwing.eta.ui.components.iconForTool
import io.github.qilaiwing.eta.ui.components.label
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

/**
 * 把连续的思考与工具调用收束为一条可展开的工作过程：折叠时只是一行摘要，展开后是
 * 左侧带连线的时间线。工作过程与正文同样不加卡片外壳，让最终回答保持视觉主角。
 */
@Composable
internal fun AgentWorkProcess(
    id: String,
    messages: List<AgentChatMessageUi>,
    assistantOverlay: Boolean = false,
    onOpenBrowser: () -> Unit,
    currentBrowserMessageId: String?,
    retainedStreamingStates: Map<String, StreamingMarkdownState>,
    modifier: Modifier = Modifier,
    active: Boolean = false,
) {
    val running = messages.any { message ->
        (message is ThinkingMessageUi && message.isStreaming) ||
            (message is ToolActivityMessageUi && message.status == ToolActivityStatusUi.Running) ||
            (message is SystemNoticeMessageUi && message.code == SystemNoticeCode.ModelRetry && message.running)
    }
    val steps = remember(messages) { messages.toWorkSteps() }
    // null 表示自动模式；用户点过之后只认手动选择。
    var manualExpanded by rememberSaveable(id) { mutableStateOf<Boolean?>(null) }
    val onExpandItem = LocalOnChatItemExpand.current

    // 以“是否仍是本轮末尾的工作过程”判定收起，而不是 running：思考结束到工具开始之间
    // running 会短暂为 false，按它收起会造成反复开合。展开态在组合期同步推导，与正文
    // 条目插入落在同一帧，不经 LaunchedEffect 晚一帧收起。语音浮层空间有限，自动模式不展开。
    val bodyVisible = manualExpanded ?: (active && !assistantOverlay)

    Column(
        modifier = modifier
            .testTag(AgentWorkProcessTestTag)
            .fillMaxWidth()
            .padding(horizontal = if (assistantOverlay) 16.dp else 20.dp, vertical = 2.dp),
    ) {
        AgentWorkHeader(
            messages = messages,
            working = active || running,
            expanded = bodyVisible,
            onClick = {
                val nextExpanded = !bodyVisible
                if (nextExpanded) onExpandItem()
                manualExpanded = nextExpanded
            },
        )
        AnimatedVisibility(
            visible = bodyVisible,
            enter = ExpandDownEnter,
            exit = CollapseUpExit,
        ) {
            Column(modifier = Modifier.padding(bottom = 6.dp)) {
                steps.forEachIndexed { index, step ->
                    key(step.key) {
                        AgentWorkStepNode(
                            step = step,
                            isLast = index == steps.lastIndex,
                            onOpenBrowser = onOpenBrowser,
                            currentBrowserMessageId = currentBrowserMessageId,
                            retainedStreamingStates = retainedStreamingStates,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AgentWorkHeader(
    messages: List<AgentChatMessageUi>,
    working: Boolean,
    expanded: Boolean,
    onClick: () -> Unit,
) {
    val runningTool = messages.lastOrNull { message ->
        message is ToolActivityMessageUi && message.status == ToolActivityStatusUi.Running
    } as? ToolActivityMessageUi
    val activeRetry = messages.lastOrNull { message ->
        message is SystemNoticeMessageUi && message.code == SystemNoticeCode.ModelRetry && message.running
    } as? SystemNoticeMessageUi
    val summary = remember(messages) { messages.workSummary() }
    val text = when {
        runningTool != null -> {
            val runningPayload = remember(runningTool.command) {
                FileActivityPayload.decode(runningTool.command)
            }
            val actionLabel = if (runningPayload != null) {
                rememberFileActivityRowPresentation(
                    payload = runningPayload,
                    argumentsSummary = runningTool.argumentsSummary,
                    outcome = null,
                    running = true,
                    failed = false,
                ).title
            } else if (runningTool.isTerminalTool()) {
                extractTerminalFirstCommand(runningTool.command)?.let { cmd ->
                    "${toolDisplayName(runningTool.toolName)} · $cmd"
                } ?: runningTool.argumentsSummary.ifBlank { toolDisplayName(runningTool.toolName) }
            } else {
                runningTool.argumentsSummary.ifBlank { toolDisplayName(runningTool.toolName) }
            }
            pluralStringResource(
                R.plurals.work_processing_step,
                summary.toolCount,
                summary.toolCount,
            ) + " · " + actionLabel
        }
        activeRetry != null -> rememberModelRetryStatusText(activeRetry)
        working -> stringResource(R.string.work_analyzing)
        else -> workSummaryText(summary)
    }
    val colors = EtaTheme.colors
    val mutedInk = colors.onSurfaceVariantSummary
    // 折叠头完成态是多工具汇总、无单一工具域，取 Assistant 类别青；运行态仍 primary。
    val iconInk = EtaIconCategory.Assistant.glyphColor(EtaTheme.isDark)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = WorkRowHeight)
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(modifier = Modifier.width(WorkGutterWidth), contentAlignment = Alignment.Center) {
            val headerIcon = when {
                runningTool != null -> iconForTool(runningTool.toolName)
                activeRetry != null -> EtaIcons.Refresh
                working -> EtaIcons.MemoryFunction
                else -> EtaIcons.MultiSelect
            }
            EtaIcon(
                imageVector = (headerIcon),
                contentDescription = null,
                modifier = Modifier.size(EtaIconSizes.Meta),
                tint = if (working) colors.primary else iconInk,
            )
        }
        Spacer(modifier = Modifier.width(WorkGutterGap))
        ShimmerText(
            text = text,
            active = working,
            style = EtaTheme.textStyles.body2.copy(fontSize = 13.5.sp),
            color = mutedInk,
            modifier = Modifier.weight(1f, fill = false),
        )
        ExpandChevron(
            expanded = expanded,
            contentDescription = stringResource(
                if (expanded) R.string.work_collapse else R.string.work_expand,
            ),
            modifier = Modifier.padding(start = 4.dp, end = 4.dp),
        )
    }
}

@Composable
private fun workSummaryText(summary: AgentWorkSummary): String {
    val parts = buildList {
        if (summary.thinkingCount > 0) {
            add(pluralStringResource(R.plurals.work_summary_thinking, summary.thinkingCount, summary.thinkingCount))
        }
        if (summary.toolCount > 0) {
            add(pluralStringResource(R.plurals.work_summary_tools, summary.toolCount, summary.toolCount))
        }
        if (summary.failedCount > 0) {
            add(pluralStringResource(R.plurals.work_summary_failed, summary.failedCount, summary.failedCount))
        }
    }
    return parts.joinToString(" · ").ifEmpty { stringResource(R.string.work_completed) }
}

@Composable
private fun AgentWorkStepNode(
    step: AgentWorkStep,
    isLast: Boolean,
    onOpenBrowser: () -> Unit,
    currentBrowserMessageId: String?,
    retainedStreamingStates: Map<String, StreamingMarkdownState>,
) {
    when (step) {
        is AgentWorkStep.ToolGroup -> WorkTimelineNode(
            icon = iconForTool(step.toolName),
            color = categoryForTool(step.toolName).glyphColor(EtaTheme.isDark),
            tone = when {
                step.running -> WorkNodeTone.Running
                step.failedCount > 0 -> WorkNodeTone.Failed
                step.calls.none { it.status == ToolActivityStatusUi.Success } &&
                    step.calls.any {
                        it.status == ToolActivityStatusUi.Cancelled ||
                            it.status == ToolActivityStatusUi.Unknown
                    } -> WorkNodeTone.Neutral
                else -> WorkNodeTone.Done
            },
            isLast = isLast,
        ) {
            ToolGroupRow(group = step, onOpenBrowser = onOpenBrowser)
        }

        is AgentWorkStep.Single -> when (val message = step.message) {
            is ToolActivityMessageUi -> if (message.toolName == io.github.qilaiwing.eta.agent.userform.AskUserQuestionToolCatalog.TOOL_NAME) {
                UserQuestionWorkStepNode(message = message, isLast = isLast)
            } else {
                WorkTimelineNode(
                    icon = iconForTool(message.toolName),
                    color = categoryForTool(message.toolName).glyphColor(EtaTheme.isDark),
                    tone = message.status.nodeTone(),
                    isLast = isLast,
                ) {
                    ToolActivityRow(
                        message = message,
                        onOpenBrowser = onOpenBrowser,
                        showBrowserShortcut = message.id == currentBrowserMessageId,
                    )
                }
            }

            is ThinkingMessageUi -> WorkTimelineNode(
                icon = EtaIcons.MemoryFunction,
                color = EtaIconCategory.Memory.glyphColor(EtaTheme.isDark),
                tone = if (message.isStreaming) WorkNodeTone.Running else WorkNodeTone.Done,
                isLast = isLast,
            ) {
                ThinkingRow(
                    message = message,
                    retainedStreamingState = retainedStreamingStates[message.id],
                    compact = true,
                )
            }

            is ToolSummaryMessageUi -> WorkTimelineNode(
                icon = EtaIcons.Maintenance,
                color = EtaIconCategory.Tool.glyphColor(EtaTheme.isDark),
                tone = WorkNodeTone.Done,
                isLast = isLast,
            ) {
                ChatMessageItem(
                    message = message,
                    onSuggestionClick = {},
                    onRunTraceClick = {},
                    onOpenBrowser = onOpenBrowser,
                    showBrowserShortcut = false,
                    compact = true,
                )
            }

            is SystemNoticeMessageUi -> if (message.code == SystemNoticeCode.ModelRetry) {
                WorkTimelineNode(
                    icon = EtaIcons.Refresh,
                    color = EtaIconCategory.Tool.glyphColor(EtaTheme.isDark),
                    tone = if (message.running) WorkNodeTone.Running else WorkNodeTone.Done,
                    isLast = isLast,
                ) {
                    ModelRetryInlineRow(message = message)
                }
            }

            else -> Unit
        }
    }
}

internal enum class WorkNodeTone { Running, Done, Failed, Neutral }

internal fun ToolActivityStatusUi.nodeTone(): WorkNodeTone = when (this) {
    ToolActivityStatusUi.Running -> WorkNodeTone.Running
    ToolActivityStatusUi.Failed -> WorkNodeTone.Failed
    ToolActivityStatusUi.Success -> WorkNodeTone.Done
    // 已取消/未知是中性终态，不再冒充完成（Done 的类别色）。
    ToolActivityStatusUi.Cancelled, ToolActivityStatusUi.Unknown -> WorkNodeTone.Neutral
}

/**
 * 时间线节点：左侧固定宽度的槽位放轻量状态图标，细导引线在绘制阶段画出，不参与测量。
 * 已完成节点去掉灰底圆球外壳以降低视觉噪音，字形以工具类别饱和色（[color]）着色；
 * 仅运行或失败态保留柔和光晕，分别用 primary / error 状态色，不走类别色。
 */
@Composable
internal fun WorkTimelineNode(
    icon: ImageVector,
    color: Color,
    tone: WorkNodeTone,
    isLast: Boolean,
    connectTop: Boolean = true,
    content: @Composable () -> Unit,
) {
    val colors = EtaTheme.colors
    val isDark = colors.surface.luminance() < 0.5f
    val lineColor = colors.onSurface.copy(alpha = if (isDark) 0.12f else 0.085f)
    val hasHalo = tone == WorkNodeTone.Running || tone == WorkNodeTone.Failed
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .drawBehind {
                val x = WorkGutterWidth.toPx() / 2f
                val stroke = 1.dp.toPx()
                val visualSize = (if (hasHalo) WorkNodeHaloSize else WorkDoneIconSize).toPx()
                val gap = (if (hasHalo) 2.5.dp else 3.5.dp).toPx()
                val nodeTop = (WorkRowHeight.toPx() - visualSize) / 2f
                val nodeBottom = nodeTop + visualSize
                if (connectTop && nodeTop - gap > 0f) {
                    drawLine(
                        color = lineColor,
                        start = Offset(x, 0f),
                        end = Offset(x, nodeTop - gap),
                        strokeWidth = stroke,
                        cap = StrokeCap.Round,
                    )
                }
                if (!isLast && size.height > nodeBottom + gap) {
                    drawLine(
                        color = lineColor,
                        start = Offset(x, nodeBottom + gap),
                        end = Offset(x, size.height),
                        strokeWidth = stroke,
                        cap = StrokeCap.Round,
                    )
                }
            },
    ) {
        Box(
            modifier = Modifier
                .width(WorkGutterWidth)
                .height(WorkRowHeight),
            contentAlignment = Alignment.Center,
        ) {
            WorkNodeBadge(icon = icon, color = color, tone = tone, isDark = isDark)
        }
        Spacer(modifier = Modifier.width(WorkGutterGap))
        Box(modifier = Modifier.weight(1f)) {
            content()
        }
    }
}

@Composable
private fun WorkNodeBadge(icon: ImageVector, color: Color, tone: WorkNodeTone, isDark: Boolean) {
    val colors = EtaTheme.colors
    val pulse = rememberDrawPhasePulse(active = tone == WorkNodeTone.Running)
    when (tone) {
        WorkNodeTone.Running -> Box(
            modifier = Modifier
                .size(WorkNodeHaloSize)
                .graphicsLayer { alpha = pulse?.value ?: 1f }
                .clip(CircleShape)
                .background(colors.primary.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center,
        ) {
            EtaIcon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(EtaIconSizes.Meta),
                tint = colors.primary,
            )
        }
        WorkNodeTone.Failed -> Box(
            modifier = Modifier
                .size(WorkNodeHaloSize)
                .clip(CircleShape)
                .background(StatusError.copy(alpha = 0.10f)),
            contentAlignment = Alignment.Center,
        ) {
            EtaIcon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(EtaIconSizes.Meta),
                tint = StatusError,
            )
        }
        WorkNodeTone.Done -> EtaIcon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(EtaIconSizes.Meta),
            tint = color,
        )
        WorkNodeTone.Neutral -> EtaIcon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(EtaIconSizes.Meta),
            tint = colors.onSurfaceVariantActions,
        )
    }
}

/**
 * 进行中的标题用一道扫过的高光提示“正在发生”。高光在绘制阶段以 SrcAtop 叠在字形上，
 * 动画只使绘制失效；离屏层限定在这一行文字范围内。
 */
@Composable
internal fun ShimmerText(
    text: String,
    active: Boolean,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
) {
    val shimmerModifier = if (active) {
        val highlight = EtaTheme.colors.onSurface
        val progress = rememberSteppedPhase(1_600)
        Modifier
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithContent {
                drawContent()
                // 系统关闭动画时只显示静态文字
                val phase = progress.value ?: return@drawWithContent
                val band = maxOf(size.width * 0.35f, 72.dp.toPx())
                val center = -band + (size.width + band * 2f) * phase
                drawRect(
                    brush = Brush.horizontalGradient(
                        colors = listOf(Color.Transparent, highlight, Color.Transparent),
                        startX = center - band,
                        endX = center + band,
                    ),
                    blendMode = BlendMode.SrcAtop,
                )
            }
    } else {
        Modifier
    }
    EtaText(
        text = text,
        style = style,
        color = color,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier.then(shimmerModifier),
    )
}

@Composable
internal fun ExpandChevron(
    expanded: Boolean,
    contentDescription: String?,
    modifier: Modifier = Modifier,
) {
    val rotation by animateFloatAsState(
        targetValue = if (expanded) 90f else 0f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "expand_chevron",
    )
    EtaIcon(
        imageVector = EtaIcons.ChevronForward,
        contentDescription = contentDescription,
        modifier = modifier
            .size(EtaIconSizes.Meta)
            .graphicsLayer { rotationZ = rotation },
        tint = EtaTheme.colors.onSurfaceVariantActions,
    )
}

/** 时间线标题行与节点槽位共用的几何尺寸，保证图标中心与首行文字中线对齐。 */
internal val WorkRowHeight: Dp = 30.dp
internal val WorkGutterWidth: Dp = 18.dp
internal val WorkGutterGap: Dp = 8.dp
private val WorkNodeHaloSize: Dp = 18.dp
private val WorkDoneIconSize: Dp = EtaIconSizes.Meta

/**
 * 工作过程内联卡片（命令块、结果块与归档任务清单）共用的外观规格。
 *
 * 命令卡与归档任务清单用 `surfaceVariant` + 10dp 圆角 + 0.5dp 描边承载「标题栏 / 分隔线 / 内容」，
 * 工具结果块用 `surfaceContainer` + 同半径圆角与同组内容内边距；两处不引入玻璃材质或外阴影。
 */
internal object WorkProcessCardStyle {
    val CornerRadius: Dp = 10.dp
    val BorderWidth: Dp = 0.5.dp
    const val BorderAlpha: Float = 0.5f
    val DividerThickness: Dp = 0.5.dp
    const val DividerAlpha: Float = 0.45f
    val HeaderMinHeight: Dp = 36.dp
    val HeaderStartPadding: Dp = 12.dp
    val ContentHorizontalPadding: Dp = 12.dp
    val ContentVerticalPadding: Dp = 10.dp
}

/** 命令块与归档任务清单共用的浅底描边卡片容器。 */
@Composable
internal fun Modifier.workProcessCardSurface(): Modifier {
    val colors = EtaTheme.colors
    return etaSurface(
        color = colors.surfaceVariant,
        cornerRadius = WorkProcessCardStyle.CornerRadius,
    ).etaBorder(
        width = WorkProcessCardStyle.BorderWidth,
        color = colors.outline.copy(alpha = WorkProcessCardStyle.BorderAlpha),
        cornerRadius = WorkProcessCardStyle.CornerRadius,
    )
}

/** 工具结果块共用的纯底色卡片容器（无描边）。 */
@Composable
internal fun Modifier.workProcessResultCardSurface(): Modifier {
    val colors = EtaTheme.colors
    return etaSurface(
        color = colors.surfaceContainer,
        cornerRadius = WorkProcessCardStyle.CornerRadius,
    )
}

/** 工作过程卡片标题栏与正文之间缩进对齐的分隔线。 */
@Composable
internal fun WorkProcessCardDivider(modifier: Modifier = Modifier) {
    val colors = EtaTheme.colors
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = WorkProcessCardStyle.ContentHorizontalPadding)
            .height(WorkProcessCardStyle.DividerThickness)
            .background(colors.outline.copy(alpha = WorkProcessCardStyle.DividerAlpha)),
    )
}

/**
 * 用户点击展开列表中的折叠项（工作过程、思考或工具详情）时触发，
 * 让聊天列表立即释放底部自动跟底，避免展开块被拉到底部而向上顶飞。
 */
internal const val AgentWorkProcessTestTag = "agent-work-process"

internal val LocalOnChatItemExpand = staticCompositionLocalOf<() -> Unit> { {} }

internal val ExpandDownEnter: EnterTransition = fadeIn(tween(160)) + expandVertically(
    animationSpec = spring(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = Spring.StiffnessMediumLow,
    ),
    expandFrom = Alignment.Top,
)

internal val CollapseUpExit: ExitTransition = fadeOut(tween(120)) + shrinkVertically(
    animationSpec = spring(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = Spring.StiffnessMediumLow,
    ),
    shrinkTowards = Alignment.Top,
)
