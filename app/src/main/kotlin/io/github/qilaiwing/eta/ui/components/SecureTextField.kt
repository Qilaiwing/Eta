package io.github.qilaiwing.eta.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicSecureTextField
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.itos.coui.icon.Icon
import com.itos.coui.textfield.CouiTextFieldDefaults
import com.itos.coui.theme.CouiTheme
import io.github.qilaiwing.eta.R
import io.github.qilaiwing.eta.ui.coui.EtaIconSizes
import io.github.qilaiwing.eta.ui.coui.EtaIcons
import io.github.qilaiwing.eta.ui.coui.EtaTheme

/**
 * Eta 敏感文本输入框（用于 API Key、Bearer Token、OAuth Client Secret 等密钥）。
 *
 * 安全路径基于 foundation 的 [BasicSecureTextField]（COUI 没有安全输入等价物）：
 * - 默认使用 [KeyboardType.Ascii] 并关闭自动纠错，避免 `KeyboardType.Password` 触发 ColorOS 安全键盘
 *   导致相邻输入框切换焦点时软键盘切出切入或无法粘贴密钥；
 * - 密文遮罩、禁复制/剪切及密码语义由 [BasicSecureTextField] 负责。
 *
 * 外观与 COUI `TextField(title = ...)` 同构：静态顶部标题（[CouiTextFieldDefaults.titleStyle]，
 * 不限行、完整换行）、[CouiTextFieldDefaults.titledContentPadding] 内边距、
 * [CouiTextFieldDefaults.colors] 配色、无自绘容器/描边，表面由外层 Group 卡片提供，
 * 与同页普通字段一致。COUI 的 `inputTextStyle()` 是 internal，正文按同规格 15sp/17sp 复刻，
 * 字体族取 COUI 同源的 `CouiTheme.typography.body.fontFamily`，跟随主题字体。
 *
 * 尾随显隐按钮（48dp 触控）通过 `offset` 与输入行中心对齐：标题高 + 4dp 间距后，
 * 按钮中心对准约 17sp 的输入行；offset 不参与布局测量，不会把字段撑高，
 * 且上限为底部内边距 11dp，标题换行时按钮也不会溢出字段底边。
 */
@Composable
internal fun SecureTextField(
    state: TextFieldState,
    label: String,
    modifier: Modifier = Modifier,
    visible: Boolean = false,
    enabled: Boolean = true,
    keyboardOptions: KeyboardOptions = KeyboardOptions(
        autoCorrectEnabled = false,
        keyboardType = KeyboardType.Ascii,
    ),
    inputTransformation: InputTransformation? = null,
    placeholder: String? = null,
    supportingText: String? = null,
    errorText: String? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
) {
    val interaction = remember { MutableInteractionSource() }
    val fieldColors = CouiTextFieldDefaults.colors()
    val contentColor = if (enabled) fieldColors.text else fieldColors.disabled
    val inputTextStyle = TextStyle(
        fontSize = 15.sp,
        lineHeight = 17.sp,
        fontFamily = CouiTheme.typography.body.fontFamily,
        color = contentColor,
    )
    var titleHeightPx by remember { mutableIntStateOf(0) }
    val density = LocalDensity.current
    // 按钮 48dp 中心对齐输入行中心：标题高（含下间距 4dp）+ 输入行半高 - 按钮半高。
    val trailingOffset = if (label.isEmpty()) {
        0.dp
    } else {
        with(density) { titleHeightPx.toDp() } + 8.dp - 24.dp
    }.coerceIn(0.dp, 11.dp)
    val helperText = errorText ?: supportingText
    BasicSecureTextField(
        state = state,
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = CouiTextFieldDefaults.minHeight)
            .semantics { contentDescription = label },
        enabled = enabled,
        interactionSource = interaction,
        keyboardOptions = keyboardOptions,
        inputTransformation = inputTransformation,
        textObfuscationMode = if (visible) TextObfuscationMode.Visible else TextObfuscationMode.Hidden,
        textStyle = inputTextStyle,
        cursorBrush = SolidColor(fieldColors.cursor),
        decorator = { inner ->
            Column(modifier = Modifier.padding(CouiTextFieldDefaults.titledContentPadding)) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        if (label.isNotEmpty()) {
                            BasicText(
                                text = label,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 4.dp)
                                    .onSizeChanged { titleHeightPx = it.height },
                                style = CouiTextFieldDefaults.titleStyle().copy(color = contentColor),
                            )
                        }
                        Box {
                            if (!placeholder.isNullOrEmpty() && state.text.isEmpty()) {
                                BasicText(
                                    text = placeholder,
                                    style = inputTextStyle.copy(
                                        color = if (enabled) fieldColors.placeholder else fieldColors.disabled,
                                    ),
                                    maxLines = 1,
                                )
                            }
                            inner()
                        }
                    }
                    if (trailingIcon != null) {
                        Box(modifier = Modifier.offset(y = trailingOffset)) {
                            trailingIcon()
                        }
                    }
                }
                if (!helperText.isNullOrEmpty()) {
                    BasicText(
                        text = helperText,
                        modifier = Modifier.padding(top = 6.dp),
                        style = EtaTheme.textStyles.footnote2.copy(
                            color = if (errorText != null) StatusError else EtaTheme.colors.onSurfaceVariantSummary,
                        ),
                    )
                }
            }
        },
    )
}

/**
 * 全站统一的密钥显隐按钮：48dp 触控区、24dp 图标。
 * 可见时显示 Hide 图标（点击隐藏），隐藏时显示 Show 图标（点击显示），
 * contentDescription 同步为「隐藏」/「显示」。所有密钥字段只用这一种规格，不要自绘。
 */
@Composable
internal fun SecretVisibilityToggleButton(
    visible: Boolean,
    enabled: Boolean = true,
    showContentDescription: String? = null,
    hideContentDescription: String? = null,
    onToggle: () -> Unit,
) {
    val colors = EtaTheme.colors
    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onToggle),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            modifier = Modifier.size(EtaIconSizes.Standard),
            imageVector = if (visible) EtaIcons.Hide else EtaIcons.Show,
            contentDescription = if (visible) {
                hideContentDescription ?: stringResource(R.string.page_hide_bb0e7e)
            } else {
                showContentDescription ?: stringResource(R.string.page_show_71b677)
            },
            tint = if (enabled) colors.onSurfaceVariantActions else colors.disabledOnSurface,
        )
    }
}
