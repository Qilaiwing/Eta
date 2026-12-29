package io.github.qilaiwing.eta.ui.coui

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * EtaIcons 的统一显示尺寸 token（纯数值，不依赖 Composable 上下文）。
 *
 * 图标矢量的光学主体已统一到 24×24 viewport 的约 16–19.5 单位，因此调用方不再需要为不同
 * 图标单独补偿尺寸；按语义场景选用以下五档通用字形尺寸，另有设置行前置图标的槽宽与
 * 槽内字形尺寸（彩色实心/饱和色字形无底衬，见 EtaColorIcon）：
 *
 * - [Meta]：元数据、徽标、紧凑标签，16dp（不建议低于 14dp）；
 * - [Inline]：正文/卡片行内状态与操作，18dp；
 * - [ListAction]：列表项尾部动作、输入框尾随图标、紧凑工具栏，20dp；
 * - [Standard]：顶栏、对话框、导航与默认图标尺寸，24dp；
 * - [Emphasis]：空状态、媒体播放主按钮、强调卡片，28dp；
 * - [LeadingGlyph]：设置行前置彩色字形，22dp（COUI demo 风格实心字形，视觉重量明显
 *   小于行高、与 16–17sp 标题协调；只供 EtaColorIcon 槽内及同类入口行使用，
 *   不要给裸图标随手套用）；
 * - [LeadingTile]：设置行前置图标槽宽，28dp（字形 [LeadingGlyph] 居中于槽内），
 *   不是字形尺寸档位，不要直接给裸图标用；
 * - [LeadingDividerIndent]：带前置图标行的分隔线缩进，60dp
 *   （行内边距 16 + 槽宽 [LeadingTile] 28 + COUI Item 图标间距 16，与文字左缘对齐）。
 */
object EtaIconSizes {
    val Meta: Dp = 16.dp
    val Inline: Dp = 18.dp
    val ListAction: Dp = 20.dp
    val Standard: Dp = 24.dp
    val Emphasis: Dp = 28.dp
    val LeadingGlyph: Dp = 22.dp
    val LeadingTile: Dp = 28.dp
    val LeadingDividerIndent: Dp = 60.dp
}
