package io.github.qilaiwing.eta.ui.components.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import io.github.qilaiwing.eta.R
import io.github.qilaiwing.eta.core.AppStrings
import io.github.qilaiwing.eta.ui.coui.EtaIconSizes
import io.github.qilaiwing.eta.ui.coui.EtaIcons
import io.github.qilaiwing.eta.ui.model.AgentContextUsageUi
import io.github.qilaiwing.eta.ui.model.TokenUsageUi
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import com.itos.coui.layout.rememberCouiImeInsets
import com.itos.coui.menu.rememberCouiWindowBackdrop
import com.itos.coui.motion.couiScaleVisibility
import com.itos.coui.motion.rememberCouiScaleVisibility
import com.itos.coui.shape.CouiShape
import io.github.qilaiwing.eta.ui.coui.EtaAnchoredPopupPositionProvider
import io.github.qilaiwing.eta.ui.coui.EtaIcon
import io.github.qilaiwing.eta.ui.coui.EtaText
import io.github.qilaiwing.eta.ui.coui.EtaTextButton
import io.github.qilaiwing.eta.ui.coui.EtaTheme
import io.github.qilaiwing.eta.ui.coui.computeEtaTooltipPosition
import io.github.qilaiwing.eta.ui.coui.etaPopupGlassSurface
import io.github.qilaiwing.eta.ui.components.StatusWarning
import io.github.qilaiwing.eta.ui.components.color
import io.github.qilaiwing.eta.ui.components.label
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

/**
 * 单轮回答底部的轻量性能统计胶囊：
 * 平时仅展示最关键的速度/首字读数，点击弹出锚定统计卡片（模型用时、工具用时、TTFT、TPS）。
 */
@Composable
internal fun TurnStatsPill(
    usage: TokenUsageUi,
    modifier: Modifier = Modifier,
) {
    if (!usage.hasPerformanceStats) return
    var open by remember { mutableStateOf(false) }
    val steps = (usage.stepCount ?: 1).coerceAtLeast(1)
    val llmMs = usage.llmMs ?: 0L
    val toolMs = usage.toolMs ?: 0L
    val ttftSteps = usage.ttftSteps ?: if (usage.ttftMs != null) 1 else 0
    val avgTtftMs = if (ttftSteps > 0 && usage.ttftMs != null) usage.ttftMs / ttftSteps else null
    val decodeTokens = usage.decodeTokens ?: usage.outputTokens
    val tps = if (usage.decodeMs != null && usage.decodeMs > 0L && decodeTokens != null && decodeTokens > 0) {
        decodeTokens.toDouble() / (usage.decodeMs.toDouble() / 1_000.0)
    } else {
        null
    }
    val speedText = tps?.let { "${formatTokensPerSecond(it)} tok/s" }
    val avgTtftText = avgTtftMs?.let { statDurationText(it) }
    val llmTimeText = if (llmMs > 0L) statDurationText(llmMs) else null
    val pillLabel = when {
        avgTtftText != null && speedText != null -> "$avgTtftText · $speedText"
        speedText != null -> speedText
        llmTimeText != null -> llmTimeText
        avgTtftText != null -> "TTFT $avgTtftText"
        else -> return
    }

    val interactionSource = remember { MutableInteractionSource() }
    val restingTint = EtaTheme.colors.onSurfaceVariantActions
    val activeBg = if (open) {
        EtaTheme.colors.onSurface.copy(alpha = 0.06f)
    } else {
        Color.Transparent
    }
    val pillContent: @Composable () -> Unit = {
        Row(
            modifier = Modifier
                .height(AnswerActionSize)
                .padding(horizontal = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            EtaIcon(
                imageVector = EtaIcons.Gauge,
                contentDescription = null,
                modifier = Modifier.size(EtaIconSizes.Meta),
                tint = restingTint,
            )
            EtaText(
                text = pillLabel,
                style = EtaTheme.textStyles.footnote1.copy(
                    fontSize = 12.sp,
                    lineHeight = 18.sp,
                    fontFeatureSettings = "tnum",
                ),
                color = restingTint,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
    val statsBody: @Composable ColumnScope.() -> Unit = {
        Column(modifier = Modifier.fillMaxWidth()) {
            StatsSectionHeader(
                icon = EtaIcons.Gauge,
                title = stringResource(R.string.stats_session_title),
                value = formatTurnsAndSteps(turns = 1, steps = steps),
            )
            StatsSectionDivider()
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (llmMs > 0L) {
                    StatsDetailRow(
                        label = stringResource(R.string.stats_llm_time),
                        value = statDurationText(llmMs),
                    )
                }
                if (toolMs > 0L) {
                    StatsDetailRow(
                        label = stringResource(R.string.stats_tool_time),
                        value = statDurationText(toolMs),
                    )
                }
                if (avgTtftMs != null && avgTtftMs > 0L) {
                    StatsDetailRow(
                        label = stringResource(R.string.stats_avg_ttft),
                        value = statDurationText(avgTtftMs),
                    )
                }
                if (speedText != null) {
                    StatsDetailRow(
                        label = stringResource(R.string.stats_output_speed),
                        value = speedText,
                    )
                }
            }
        }
    }

    Box(modifier = modifier) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(activeBg, RoundedCornerShape(8.dp))
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    role = Role.Button,
                    onClick = { open = !open },
                ),
        ) {
            pillContent()
        }

        if (open) {
            ChatStatsPopoverPopup(expanded = open, onDismissRequest = { open = false }, content = statsBody)
        }
    }
}

/**
 * 输入框右下角上下文圆环弹出的统计卡片：
 * 整合当前上下文窗口占用、会话累计 Token 明细（含缓存命中率）以及整场会话性能统计。
 */
@Composable
internal fun ContextUsageStatsPopoverPopup(
    usage: AgentContextUsageUi,
    summaryText: String,
    detailText: String,
    canCompact: Boolean,
    onCompact: () -> Unit,
    onDismissRequest: () -> Unit,
    show: Boolean = true,
    capturedAnchor: IntRect? = null,
) {
    val stats = usage.sessionStats
    val cacheHit = if (stats.promptTokens > 0L && stats.cachedTokens > 0L) {
        formatCacheHitPercent(stats.cachedTokens, stats.promptTokens)
    } else {
        null
    }
    val avgTtftMs = if (stats.ttftSteps > 0) stats.ttftMs / stats.ttftSteps else null
    val sessionSpeed = if (stats.decodeMs > 0L && stats.decodeTokens > 0L) {
        "${formatTokensPerSecond(stats.decodeTokens.toDouble() / (stats.decodeMs.toDouble() / 1_000.0))} tok/s"
    } else {
        null
    }

    // 整张统计卡包成单一 Column，标题/明细/操作区同属一个滚动与测量单元。
    val body: @Composable ColumnScope.() -> Unit = {
        Column(modifier = Modifier.fillMaxWidth()) {
            // 重新设计：顶部上下文窗口总览（大百分比 + 用量条 + 已用/剩余），
            // 下方依次 Token 分项、会话性能，层级一眼可分。
            ContextUsageHeader(usage = usage, detailText = detailText)
            if (stats.hasTokenUsage) {
                Spacer(Modifier.height(14.dp))
                StatsSectionHeader(
                    icon = EtaIcons.Database,
                    title = stringResource(R.string.stats_token_usage),
                    value = "${formatExactTokenCount(stats.totalTokens)} tok",
                )
                StatsSectionDivider()
            }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (stats.hasTokenUsage) {
                    if (stats.promptTokens > 0L || stats.outputTokens > 0L) {
                        if (cacheHit != null) {
                            StatsDetailRow(label = stringResource(R.string.stats_cache_hit), value = "$cacheHit%")
                        }
                        StatsDetailRow(
                            label = stringResource(R.string.stats_cache_miss),
                            value = "${formatExactTokenCount(stats.uncachedInputTokens)} tok",
                        )
                        if (stats.hasCacheWriteTokens || stats.cacheWriteTokens > 0L) {
                            StatsDetailRow(
                                label = stringResource(R.string.stats_cache_write),
                                value = "${formatExactTokenCount(stats.cacheWriteTokens)} tok",
                            )
                        }
                        if (stats.cachedTokens > 0L) {
                            StatsDetailRow(
                                label = stringResource(R.string.stats_cache_read),
                                value = "${formatExactTokenCount(stats.cachedTokens)} tok",
                            )
                        }
                        StatsOutputRow(
                            outputTokens = stats.outputTokens,
                            reasoningTokens = stats.reasoningTokens,
                        )
                    }
                    if (stats.compactionCount > 0) {
                        val lastIn = stats.lastCompactionPromptTokens ?: stats.compactionPromptTokens
                        val lastCached = stats.lastCompactionCachedTokens ?: stats.compactionCachedTokens
                        val lastHit = formatCacheHitPercent(lastCached, lastIn)
                        val label = when {
                            stats.compactionCount == 1 && stats.lastCompactionArchiveId.isNotBlank() ->
                                stringResource(R.string.stats_last_compaction_id, stats.lastCompactionArchiveId)
                            stats.compactionCount == 1 -> stringResource(R.string.stats_last_compaction)
                            else -> pluralStringResource(
                                R.plurals.stats_compaction_requests,
                                stats.compactionCount,
                                stats.compactionCount,
                            )
                        }
                        val lastHitLabel = lastHit?.let { stringResource(R.string.stats_hit_percent, it) }
                        val detailValue = buildString {
                            append("${formatExactTokenCount(lastIn)} tok")
                            lastHitLabel?.let { append(" · "); append(it) }
                        }
                        StatsDetailRow(label = label, value = detailValue)
                        if (stats.compactionCount > 1) {
                            StatsDetailRow(
                                label = stringResource(R.string.stats_compaction_total),
                                value = "${formatExactTokenCount(stats.compactionPromptTokens + stats.compactionOutputTokens)} tok",
                            )
                        }
                        stats.lastCompactionPaybackTurns?.let { paybackTurns ->
                            val paybackValue = if (stats.lastCompactionPaidBack) {
                                pluralStringResource(
                                    R.plurals.stats_payback_done,
                                    stats.lastCompactionTurnsAfter,
                                    stats.lastCompactionTurnsAfter,
                                )
                            } else {
                                stringResource(
                                    R.string.stats_payback_needed,
                                    paybackTurns,
                                    stats.lastCompactionTurnsAfter,
                                )
                            }
                            StatsDetailRow(label = stringResource(R.string.stats_compaction_payback), value = paybackValue)
                        }
                    }
                    if (stats.subagentCount > 0) {
                        val subLabel = if (stats.subagentCount == 1) {
                            stringResource(R.string.stats_subagent_single)
                        } else {
                            pluralStringResource(
                                R.plurals.stats_subagent_count,
                                stats.subagentCount,
                                stats.subagentCount,
                            )
                        }
                        val subHit = formatCacheHitPercent(stats.subagentCachedTokens, stats.subagentPromptTokens)
                        val subHitLabel = subHit?.let { stringResource(R.string.stats_hit_percent, it) }
                        val subValue = buildString {
                            append("${formatExactTokenCount(stats.subagentPromptTokens)} tok")
                            subHitLabel?.let { append(" · "); append(it) }
                        }
                        StatsDetailRow(label = subLabel, value = subValue)
                    }
                    if (stats.ttlOrPrefixMissTokens > 5_000L) {
                        StatsDetailRow(
                            label = stringResource(R.string.stats_non_incremental_miss),
                            value = "${formatExactTokenCount(stats.ttlOrPrefixMissTokens)} tok",
                        )
                    }
                }
            }

            if (stats.hasPerformanceStats) {
                Spacer(Modifier.height(14.dp))
                StatsSectionHeader(
                    icon = EtaIcons.Gauge,
                    title = stringResource(R.string.stats_session_title),
                    value = formatTurnsAndSteps(turns = stats.turns, steps = stats.steps),
                )
                StatsSectionDivider()
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (stats.llmMs > 0L) {
                        StatsDetailRow(
                            label = stringResource(R.string.stats_llm_time),
                            value = statDurationText(stats.llmMs),
                        )
                    }
                    if (stats.toolMs > 0L) {
                        StatsDetailRow(
                            label = stringResource(R.string.stats_tool_time),
                            value = statDurationText(stats.toolMs),
                        )
                    }
                    if (avgTtftMs != null && avgTtftMs > 0L) {
                        StatsDetailRow(
                            label = stringResource(R.string.stats_avg_ttft),
                            value = statDurationText(avgTtftMs),
                        )
                    }
                    if (sessionSpeed != null) {
                        StatsDetailRow(
                            label = stringResource(R.string.stats_output_speed),
                            value = sessionSpeed,
                        )
                    }
                }
            }

            if (canCompact) {
                Spacer(Modifier.height(12.dp))
                val compactLabel = stringResource(R.string.context_compact_action)
                EtaTextButton(
                    text = compactLabel,
                    onClick = {
                        onDismissRequest()
                        onCompact()
                    },
                    minWidth = 0.dp,
                    minHeight = 34.dp,
                    primary = true,
                    insideMargin = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
    ChatStatsPopoverPopup(
        expanded = show,
        onDismissRequest = onDismissRequest,
        capturedAnchor = capturedAnchor,
        content = body,
    )
}

/**
 * 统计弹层：常驻组合 + COUI 缩放显隐动效，表面为玻璃面板（窗口源采样，
 * 形状 CouiShape(18)，阴影与表面同形），无可用源时纯色降级。
 * 退场期间不可聚焦/不可外点关闭，避免残影拦截触摸。
 *
 * [capturedAnchor] 非空（上下文圆环路径）时按圆环窗口坐标定位：居中于圆环上方、
 * 边缘夹取、扣除 IME，缩放原点落在圆环中心；为空（TurnStatsPill 路径）时保持
 * 原有父布局锚定与居中缩放，胶囊自身即锚点、位置本就正确。样式与 13c5c7c 一致，
 * 只改位置；窗口层钉死无遮罩/无模糊去灰晕。
 */
@Composable
internal fun ChatStatsPopoverPopup(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    capturedAnchor: IntRect? = null,
    minWidth: Dp = 256.dp,
    maxWidth: Dp = 328.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    val visibility = rememberCouiScaleVisibility(expanded)
    if (!visibility.isPresent) return
    val density = LocalDensity.current
    val imeBottomPx = rememberCouiImeInsets().getBottom(density)
    val marginPx = with(density) { 12.dp.roundToPx() }
    val gapPx = with(density) { 8.dp.roundToPx() }
    val anchor = capturedAnchor?.takeIf { it != IntRect.Zero }
    val positionProvider = remember(density, anchor, imeBottomPx, marginPx, gapPx) {
        if (anchor != null) {
            EtaAnchoredPopupPositionProvider(
                capturedAnchor = anchor,
                imeBottomPx = imeBottomPx,
                marginPx = marginPx,
                gapPx = gapPx,
                tooltip = true,
                preferAbove = true,
            )
        } else {
            StatsPopoverPositionProvider(density)
        }
    }
    val windowSize = LocalWindowInfo.current.containerSize
    var popupSize by remember { mutableStateOf(IntSize.Zero) }
    // 圆环路径用同一缩放/透明/前景模糊状态自绘图层，只把原点换到圆环中心，
    // 卡片像从圆环长出来；其余路径保持 COUI 居中缩放。
    val visibilityModifier = if (anchor != null) {
        Modifier.graphicsLayer {
            val scale = visibility.scale.value
            scaleX = scale
            scaleY = scale
            alpha = visibility.alpha.value
            renderEffect = visibility.foregroundBlurEffect
            val popupOffset = computeEtaTooltipPosition(
                anchor = anchor,
                window = IntRect(
                    left = 0,
                    top = 0,
                    right = windowSize.width,
                    bottom = (windowSize.height - imeBottomPx).coerceAtLeast(0),
                ),
                popupSize = popupSize,
                marginPx = marginPx,
                gapPx = gapPx,
                preferAbove = true,
            )
            transformOrigin = statsPopoverTransformOrigin(anchor, popupOffset, popupSize)
        }
    } else {
        Modifier.couiScaleVisibility(visibility)
    }

    Popup(
        popupPositionProvider = positionProvider,
        onDismissRequest = onDismissRequest,
        properties = PopupProperties(
            focusable = expanded,
            dismissOnBackPress = expanded,
            dismissOnClickOutside = expanded,
            // 钉死无遮罩/无窗口模糊：灰晕只可能来自窗口层 dim/blurBehind，
            // 背景处理只由卡片自身玻璃材质承担（深浅色一致）。
            scrimAlpha = 0f,
            blurBehindRadius = 0.dp,
        ),
    ) {
        Column(
            modifier = Modifier
                .then(visibilityModifier)
                .onSizeChanged { popupSize = it }
                .widthIn(min = minWidth, max = maxWidth)
                .etaPopupGlassSurface(
                    backdrop = rememberCouiWindowBackdrop(),
                    shape = CouiShape(18.dp),
                    fallbackColor = EtaTheme.colors.surfaceContainer,
                )
                .padding(horizontal = 16.dp, vertical = 14.dp),
            content = content,
        )
    }
}

/**
 * 缩放原点：锚点（圆环）中心在卡片坐标系中的相对位置。
 * 圆环在卡片下方时 y 略大于 1（卡片从圆环处长出），翻到下方时 y 为负小量；
 * 夹取范围防止极端几何把原点甩到远处。卡片尺寸未知时居中。
 */
internal fun statsPopoverTransformOrigin(
    anchor: IntRect,
    popupOffset: IntOffset,
    popupSize: IntSize,
): TransformOrigin {
    if (popupSize.width <= 0 || popupSize.height <= 0) return TransformOrigin.Center
    val anchorCenterX = (anchor.left + anchor.right) / 2f
    val anchorCenterY = (anchor.top + anchor.bottom) / 2f
    return TransformOrigin(
        pivotFractionX = ((anchorCenterX - popupOffset.x) / popupSize.width).coerceIn(0f, 1f),
        pivotFractionY = ((anchorCenterY - popupOffset.y) / popupSize.height).coerceIn(-0.5f, 1.5f),
    )
}

/**
 * 圆环槽位窗口锚点：槽位本地 bounds（相对输入栏容器）平移到窗口坐标。
 * 容器窗口 bounds 或槽位 bounds 无效时返回 null，弹层回落父布局锚定。
 */
internal fun contextRingWindowAnchor(barWindowBounds: IntRect, slotLocalBounds: Rect?): IntRect? {
    if (slotLocalBounds == null || slotLocalBounds == Rect.Zero) return null
    if (barWindowBounds == IntRect.Zero) return null
    return IntRect(
        left = barWindowBounds.left + slotLocalBounds.left.roundToInt(),
        top = barWindowBounds.top + slotLocalBounds.top.roundToInt(),
        right = barWindowBounds.left + slotLocalBounds.right.roundToInt(),
        bottom = barWindowBounds.top + slotLocalBounds.bottom.roundToInt(),
    )
}

/**
 * 上下文窗口总览：标题行（上下文用量 + 大百分比）、用量条（水位色：
 * <70% 主色、70–90% 警告、≥90% 错误）、已用/窗口与剩余两行等宽数字。
 * 无窗口数据时退回说明文案，不画空条。
 */
@Composable
private fun ContextUsageHeader(
    usage: AgentContextUsageUi,
    detailText: String,
) {
    val colors = EtaTheme.colors
    val progress = usage.progress
    val used = usage.contextTokens
    val window = usage.contextWindow
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            EtaIcon(
                imageVector = EtaIcons.Database,
                contentDescription = null,
                modifier = Modifier.size(EtaIconSizes.Meta),
                tint = colors.onSurface,
            )
            Spacer(Modifier.width(6.dp))
            EtaText(
                text = stringResource(R.string.ui_contextual_usage_d12810),
                style = EtaTheme.textStyles.footnote1.copy(
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    fontWeight = FontWeight.Medium,
                ),
                color = colors.onSurface,
                maxLines = 1,
            )
        }
        if (progress != null) {
            EtaText(
                text = "${(progress * 100f).roundToInt()}%",
                style = EtaTheme.textStyles.footnote1.copy(
                    fontSize = 20.sp,
                    lineHeight = 24.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFeatureSettings = "tnum",
                ),
                color = colors.onSurface,
                maxLines = 1,
            )
        }
    }
    if (progress != null && used != null && window != null && window > 0) {
        val barColor = when {
            progress >= 0.9f -> colors.error
            progress >= 0.7f -> StatusWarning
            else -> colors.primary
        }
        Spacer(Modifier.height(10.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(colors.onSurface.copy(alpha = 0.10f), RoundedCornerShape(4.dp)),
        ) {
            if (progress > 0f) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(progress.coerceIn(0f, 1f))
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(4.dp))
                        .background(barColor, RoundedCornerShape(4.dp)),
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        StatsDetailRow(
            label = stringResource(R.string.stats_context_used),
            value = "${formatExactTokenCount(used)} / ${formatExactTokenCount(window)} tok",
        )
        Spacer(Modifier.height(6.dp))
        StatsDetailRow(
            label = stringResource(R.string.stats_context_remaining),
            value = "${formatExactTokenCount((window - used).coerceAtLeast(0))} tok",
        )
    } else {
        Spacer(Modifier.height(8.dp))
        EtaText(
            text = detailText,
            style = EtaTheme.textStyles.footnote1.copy(
                fontSize = 12.sp,
                lineHeight = 18.sp,
            ),
            color = colors.onSurfaceVariantSummary,
        )
    }
}

@Composable
private fun StatsSectionHeader(
    icon: ImageVector,
    title: String,
    value: String?,
) {
    val primaryColor = EtaTheme.colors.onSurface
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f, fill = false),
        ) {
            EtaIcon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(EtaIconSizes.Meta),
                tint = primaryColor,
            )
            Spacer(Modifier.width(6.dp))
            EtaText(
                text = title,
                style = EtaTheme.textStyles.footnote1.copy(
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    fontWeight = FontWeight.Medium,
                ),
                color = primaryColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (!value.isNullOrBlank()) {
            Spacer(Modifier.width(16.dp))
            EtaText(
                text = value,
                style = EtaTheme.textStyles.footnote1.copy(
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    fontWeight = FontWeight.Medium,
                    fontFeatureSettings = "tnum",
                ),
                color = primaryColor,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun StatsSectionDivider() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp, bottom = 10.dp)
            .height(0.5.dp)
            .background(EtaTheme.colors.dividerLine),
    )
}

@Composable
private fun StatsDetailRow(
    label: String,
    value: String,
) {
    val labelColor = EtaTheme.colors.onSurfaceVariantSummary
    val valueColor = EtaTheme.colors.onSurface.copy(alpha = 0.82f)
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        EtaText(
            text = label,
            style = EtaTheme.textStyles.footnote1.copy(
                fontSize = 12.sp,
                lineHeight = 18.sp,
            ),
            color = labelColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        Spacer(Modifier.width(16.dp))
        EtaText(
            text = value,
            style = EtaTheme.textStyles.footnote1.copy(
                fontSize = 12.sp,
                lineHeight = 18.sp,
                fontFeatureSettings = "tnum",
            ),
            color = valueColor,
            textAlign = TextAlign.End,
            maxLines = 1,
        )
    }
}

@Composable
private fun StatsOutputRow(
    outputTokens: Long,
    reasoningTokens: Long,
) {
    val labelColor = EtaTheme.colors.onSurfaceVariantSummary
    val valueColor = EtaTheme.colors.onSurface.copy(alpha = 0.82f)
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        EtaText(
            text = stringResource(R.string.stats_output),
            style = EtaTheme.textStyles.footnote1.copy(
                fontSize = 12.sp,
                lineHeight = 18.sp,
            ),
            color = labelColor,
        )
        Spacer(Modifier.width(16.dp))
        val reasoningSuffix = if (reasoningTokens > 0L) {
            stringResource(R.string.stats_output_reasoning_suffix, formatExactTokenCount(reasoningTokens))
        } else {
            null
        }
        val text = buildAnnotatedString {
            withStyle(SpanStyle(color = valueColor)) {
                append("${formatExactTokenCount(outputTokens)} tok")
            }
            if (reasoningSuffix != null) {
                withStyle(SpanStyle(color = labelColor)) {
                    append(reasoningSuffix)
                }
            }
        }
        EtaText(
            text = text,
            style = EtaTheme.textStyles.footnote1.copy(
                fontSize = 12.sp,
                lineHeight = 18.sp,
                fontFeatureSettings = "tnum",
            ),
            textAlign = TextAlign.End,
            maxLines = 1,
        )
    }
}

private class StatsPopoverPositionProvider(
    density: Density,
) : PopupPositionProvider {
    private val marginPx = with(density) { 12.dp.roundToPx() }
    private val verticalGapPx = with(density) { 8.dp.roundToPx() }

    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset {
        val minX = marginPx
        val maxX = (windowSize.width - popupContentSize.width - marginPx).coerceAtLeast(minX)
        val preferredX = if (layoutDirection == LayoutDirection.Rtl) {
            anchorBounds.right - popupContentSize.width
        } else {
            anchorBounds.left
        }
        val x = preferredX.coerceIn(minX, maxX)

        val aboveY = anchorBounds.top - popupContentSize.height - verticalGapPx
        val belowY = anchorBounds.bottom + verticalGapPx
        val y = if (aboveY >= marginPx || belowY + popupContentSize.height > windowSize.height - marginPx) {
            aboveY.coerceAtLeast(marginPx)
        } else {
            belowY.coerceAtMost((windowSize.height - popupContentSize.height - marginPx).coerceAtLeast(marginPx))
        }
        return IntOffset(x, y)
    }
}

@Composable
private fun formatTurnsAndSteps(turns: Int, steps: Int): String {
    val turnsText = pluralStringResource(R.plurals.stats_turns_count, turns, turns)
    val stepsText = pluralStringResource(R.plurals.stats_steps_count, steps, steps)
    return stringResource(R.string.stats_turns_steps_join, turnsText, stepsText)
}

@Composable
private fun statDurationText(ms: Long): String {
    val clampedMs = ms.coerceAtLeast(0L)
    val seconds = clampedMs / 1_000.0
    if (seconds < 60.0) {
        val tenths = (seconds * 10.0).roundToLong()
        val whole = tenths / 10L
        val decimal = tenths % 10L
        val secValue = if (decimal == 0L) whole.toString() else "$whole.$decimal"
        return stringResource(R.string.stats_duration_seconds, secValue)
    }
    val totalSeconds = seconds.roundToLong()
    val minutes = totalSeconds / 60L
    val remSeconds = totalSeconds % 60L
    return stringResource(R.string.stats_duration_min_sec, minutes, remSeconds)
}

internal fun formatStatDuration(ms: Long): String {
    val clampedMs = ms.coerceAtLeast(0L)
    val seconds = clampedMs / 1_000.0
    if (seconds < 60.0) {
        val tenths = (seconds * 10.0).roundToLong()
        val whole = tenths / 10L
        val decimal = tenths % 10L
        val secValue = if (decimal == 0L) whole.toString() else "$whole.$decimal"
        return AppStrings.get(R.string.stats_duration_seconds, "%1\$s秒", secValue)
    }
    val totalSeconds = seconds.roundToLong()
    val minutes = totalSeconds / 60L
    val remSeconds = totalSeconds % 60L
    return AppStrings.get(R.string.stats_duration_min_sec, "%1\$d分%2\$d秒", minutes, remSeconds)
}

internal fun formatTokensPerSecond(tps: Double): String {
    val clamped = tps.coerceAtLeast(0.0)
    if (clamped >= 10.0) {
        return clamped.roundToInt().toString()
    }
    val tenths = (clamped * 10.0).roundToInt()
    val whole = tenths / 10
    val decimal = tenths % 10
    return if (decimal == 0) whole.toString() else "$whole.$decimal"
}

internal fun formatExactTokenCount(tokens: Long, locale: Locale = Locale.getDefault()): String =
    NumberFormat.getIntegerInstance(locale).format(tokens.coerceAtLeast(0L))

internal fun formatExactTokenCount(tokens: Int, locale: Locale = Locale.getDefault()): String =
    formatExactTokenCount(tokens.toLong(), locale)

internal fun formatCacheHitPercent(cachedTokens: Long, promptTokens: Long): String? {
    if (promptTokens <= 0L || cachedTokens < 0L) return null
    if (cachedTokens >= promptTokens) return "100"
    val ratio = cachedTokens.toDouble() / promptTokens.toDouble() * 100.0
    val rounded = ratio.roundToInt()
    if (rounded < 100) return rounded.toString()
    val oneDecimal = (ratio * 10.0).toInt() / 10.0
    return if (oneDecimal < 100.0) "%.1f".format(Locale.US, oneDecimal) else "99.9"
}

internal fun formatCacheHitPercent(cachedTokens: Int, promptTokens: Int): String? =
    formatCacheHitPercent(cachedTokens.toLong(), promptTokens.toLong())
