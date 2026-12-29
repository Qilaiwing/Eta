package io.github.qilaiwing.eta.ui.coui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import com.itos.coui.icons.CouiIcons

/**
 * 设置行前置彩色图标：彩色实心字形、无底衬（COUI demo 风格），
 * 字形 [EtaIconSizes.LeadingGlyph]（22dp）居中于 [EtaIconSizes.LeadingTile]（28dp）槽，
 * 分隔线缩进用 [EtaIconSizes.LeadingDividerIndent]（60dp）与文字左缘对齐。
 *
 * 映射表内的 [EtaIcons] 字形改用 COUI Filled 对应图标、tint=Color.Unspecified
 * 保留其内置色（蓝/绿/橙/红/黄/中性，values-night 自动切换、深色自动提亮）；
 * 未列出的字形没有语义贴切的 Filled 对应（如 Processor、Terminal、Palette），
 * 用 [EtaIcon] 以 [category] 的饱和色渲染线形字形，与实心字形同等视觉重量。
 * 禁用态统一 alpha 0.45，避免看起来仍可点。
 *
 * 判等用 ImageVector 引用相等：[EtaIcons] getter 转发到 EtaIconVectors 的 lazy
 * 单例，同一字形恒为同一实例（Security 与 Security2 同实例，一并命中）；
 * 调用方传入的若是其他来源的同名矢量则不命中映射、走类别饱和色，属预期行为。
 * Warning 不映射：COUI Filled 的 Sos 字形是红色 SOS 药丸标，语义为紧急求助，
 * 不适合泛化警示，警示行走 Warning 类别黄的饱和线形。
 *
 * 供设置行组件与 ExtensionHub 等自绘 `Item` 行共用；放入 COUI `Item` 时
 * 需同时传 `iconSize = EtaIconSizes.LeadingTile`，与分隔线缩进保持同一槽宽基准。
 */
@Composable
fun EtaColorIcon(
    icon: ImageVector,
    category: EtaIconCategory = EtaIconCategory.Neutral,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
) {
    // Filled getter 是 @Composable（资源读取），映射必须在组合上下文求值。
    val filled: ImageVector? = when (icon) {
        EtaIcons.Security -> CouiIcons.Filled.ShieldCheck
        EtaIcons.Shield -> CouiIcons.Filled.ShieldUser
        EtaIcons.Accessibility -> CouiIcons.Filled.Accessibility
        EtaIcons.Lock -> CouiIcons.Filled.Lock
        EtaIcons.Mic -> CouiIcons.Filled.Microphone
        EtaIcons.Image -> CouiIcons.Filled.Photo
        EtaIcons.GridView -> CouiIcons.Filled.Grid
        EtaIcons.Widget -> CouiIcons.Filled.GridSliders
        EtaIcons.Tune -> CouiIcons.Filled.GridSliders
        EtaIcons.Maintenance -> CouiIcons.Filled.SettingDetail
        EtaIcons.Settings -> CouiIcons.Filled.Setting
        EtaIcons.Person -> CouiIcons.Filled.UserCircle
        EtaIcons.SharedMembers -> CouiIcons.Filled.Users
        EtaIcons.Ai -> CouiIcons.Filled.AI
        EtaIcons.AiWriting -> CouiIcons.Filled.WandSpark
        EtaIcons.MemoryFunction -> CouiIcons.Filled.BookOpen
        EtaIcons.BookCourseSchedule -> CouiIcons.Filled.BookOpen
        EtaIcons.GlobalVpn -> CouiIcons.Filled.Wifi
        EtaIcons.MoreConnections -> CouiIcons.Filled.Transfer
        EtaIcons.Replace -> CouiIcons.Filled.Transfer
        EtaIcons.SmallWindow -> CouiIcons.Filled.PanelEnterRight
        EtaIcons.Info -> CouiIcons.Filled.Info
        EtaIcons.Download -> CouiIcons.Filled.AppUpdate
        EtaIcons.Feedback -> CouiIcons.Filled.Pen
        EtaIcons.Favorites -> CouiIcons.Filled.Favorite
        EtaIcons.Router -> CouiIcons.Filled.CloudLink
        EtaIcons.Storage -> CouiIcons.Filled.SafeBox
        EtaIcons.Lightbulb -> CouiIcons.Filled.Sun
        EtaIcons.Scan -> CouiIcons.Filled.Scan
        else -> null
    }
    Box(
        modifier = modifier.size(EtaIconSizes.LeadingTile),
        contentAlignment = Alignment.Center,
    ) {
        if (filled != null) {
            EtaIcon(
                imageVector = filled,
                contentDescription = null,
                modifier = Modifier
                    .size(EtaIconSizes.LeadingGlyph)
                    .alpha(if (enabled) 1f else 0.45f),
                tint = Color.Unspecified,
            )
        } else {
            val glyph = category.glyphColor(EtaTheme.isDark)
            EtaIcon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(EtaIconSizes.LeadingGlyph),
                tint = if (enabled) glyph else glyph.copy(alpha = 0.45f),
            )
        }
    }
}
