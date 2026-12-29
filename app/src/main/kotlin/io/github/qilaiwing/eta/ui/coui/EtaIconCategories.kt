package io.github.qilaiwing.eta.ui.coui

import androidx.compose.ui.graphics.Color

/**
 * 入口/工具图标的类别色板：每个类别一对固定色相（浅色字形 / 深色字形）。
 *
 * 彩色实心字形、无底衬（COUI demo 风格）：有 COUI Filled 对应字形的入口直接用其
 * 内置色（见 EtaColorIcon 映射表）；没有对应字形的入口用本色板的饱和色渲染线形
 * 字形，工具卡完成态、侧栏入口同样按类别取色。色值明度对齐 COUI
 * 内置 tint 色板（蓝 #0080FF、绿 #00BD13、橙 #FF7700、红 #EB3B2F、黄 #FFB200），
 * 使饱和线形与实心字形并排时视觉重量一致；深色档整体提亮一档保证对比度。
 * Warning 浅色取深一档 #E5A100：纯黄 #FFB200 在白底上对比不足。
 *
 * 固定色相、不随主题动态取色：类别色承担的是跨页面稳定的语义编码
 * （蓝=模型、紫=扩展、橙=工具、绿=权限……），用户靠颜色位置记忆定位入口；
 * 若随壁纸种子色漂移，同一入口每次换主题就换色，编码失效且相邻类别可能撞色。
 * 因此只按深浅模式切换明度档，保证对比度，不跟随主题强调色。
 *
 * 调用方只选类别，不直接传颜色；新设置行按所属分组选类别，同组同色。
 */
enum class EtaIconCategory(
    private val lightGlyph: Color,
    private val darkGlyph: Color,
) {
    /** 模型与推理（蓝，对齐 COUI 内置蓝）。 */
    Model(Color(0xFF0080FF), Color(0xFF1A8CFF)),

    /** 会话与记忆（青绿）。 */
    Memory(Color(0xFF00A693), Color(0xFF17C3B2)),

    /** 扩展与插件（紫）。 */
    Extension(Color(0xFF7F3DFF), Color(0xFF9D6BFF)),

    /** 工具与环境（橙，对齐 COUI 内置橙）。 */
    Tool(Color(0xFFFF7700), Color(0xFFF08222)),

    /** 通用设置（靛）。 */
    General(Color(0xFF5550D8), Color(0xFF7A74F0)),

    /** 系统助手与手势接管（青）。 */
    Assistant(Color(0xFF00A3CC), Color(0xFF1AB6E8)),

    /** 权限与无障碍（绿，对齐 COUI 内置绿）。 */
    Permission(Color(0xFF00BD13), Color(0xFF24B232)),

    /** 关于与版本（中性灰）。 */
    About(Color(0xFF616161), Color(0xFFBDBDBD)),

    /** 危险/删除类入口（红，对齐 COUI 内置红）。 */
    Danger(Color(0xFFEB3B2F), Color(0xFFEB493D)),

    /** 警告/需注意入口（黄；浅色深一档保对比）。 */
    Warning(Color(0xFFE5A100), Color(0xFFFFB200)),

    /** 未分类默认（中性灰，与 [About] 同色但语义独立）。 */
    Neutral(Color(0xFF616161), Color(0xFFBDBDBD)),
    ;

    /** 当前模式下的饱和字形色。 */
    fun glyphColor(isDark: Boolean): Color = if (isDark) darkGlyph else lightGlyph
}
