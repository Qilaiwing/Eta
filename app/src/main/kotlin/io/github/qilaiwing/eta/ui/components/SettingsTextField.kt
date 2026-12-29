package io.github.qilaiwing.eta.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.itos.coui.textfield.TextField
import io.github.qilaiwing.eta.ui.coui.EtaSearchBar
import io.github.qilaiwing.eta.ui.coui.EtaText
import io.github.qilaiwing.eta.ui.coui.EtaTheme

/**
 * 设置页单行/多行文本输入：普通输入使用 COUI `TextField`（`TextFieldState` 重载，支持
 * [InputTransformation] 与草稿同步），密钥输入复用 MIT 的安全输入包装 [SecureTextField] 并附带显隐按钮。
 *
 * COUI `TextField` 是无边框输入行，本身不绘制卡片背景；普通字段需要放在 `Group`/`EtaSettingsGroup`
 * 等卡片表面内。独立于分组之外的搜索框请使用 [SettingsSearchField]，它自带同规格 COUI 卡片表面。
 *
 * 带标题的 COUI 字段自带 contentPadding（横 16 / 上 10 / 下 11），本组件不再叠加任何
 * 外层 padding，调用方应直接把字段作 Group 子项（字段间用 `EtaDivider` 分隔），
 * 不要再包 `padding(horizontal = 16)` 的 Column，否则文字距卡边会变成 32dp。
 *
 * 单行字段不再逐字 trim（旧 `TrimWhitespace` transformation 会让尾随空格打不出来）；
 * 需要去空白的调用方在 `onChange`/保存时自行 `trim()`（现有单行调用方均已如此）。
 *
 * [minLines]/[maxLines] 为 null 时按 [singleLine] 取默认：单行 1/1，多行短文本 2/4；
 * 长文本传 4/10、代码/JSON 传 4/12。[stateKey] 是密钥显隐状态的稳定标识，
 * 标题文案会随状态变化（如「API Key（可选）」）时必须传稳定值，避免显隐被重置。
 */
@Composable
internal fun SettingsTextField(
    label: String,
    value: String,
    secret: Boolean = false,
    singleLine: Boolean = true,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
    keyboardOptions: KeyboardOptions? = null,
    placeholder: String? = null,
    supportingText: String? = null,
    errorText: String? = null,
    minLines: Int? = null,
    maxLines: Int? = null,
    stateKey: String = label,
    inputTransformation: InputTransformation? = null,
    onChange: (String) -> Unit,
) {
    var visible by rememberSaveable(stateKey) { mutableStateOf(false) }
    val fieldState = rememberDraftTextFieldState(value, onChange)
    val resolvedMinLines = minLines ?: if (singleLine) 1 else 2
    val resolvedMaxLines = maxOf(maxLines ?: if (singleLine) 1 else 4, resolvedMinLines)
    val resolvedKeyboardOptions = keyboardOptions ?: KeyboardOptions(
        autoCorrectEnabled = false,
        keyboardType = if (secret) KeyboardType.Ascii else KeyboardType.Text,
    )
    if (secret) {
        SecureTextField(
            state = fieldState,
            inputTransformation = inputTransformation,
            label = label,
            enabled = enabled,
            modifier = modifier.fillMaxWidth(),
            visible = visible,
            keyboardOptions = resolvedKeyboardOptions,
            placeholder = placeholder,
            supportingText = supportingText,
            errorText = errorText,
            trailingIcon = {
                SecretVisibilityToggleButton(
                    visible = visible,
                    enabled = enabled,
                    onToggle = { visible = !visible },
                )
            },
        )
    } else {
        Column(modifier = modifier.fillMaxWidth()) {
            TextField(
                modifier = Modifier.fillMaxWidth(),
                state = fieldState,
                enabled = enabled,
                minLines = resolvedMinLines,
                maxLines = resolvedMaxLines,
                keyboardOptions = resolvedKeyboardOptions,
                inputTransformation = inputTransformation,
                title = label,
                placeholder = placeholder,
            )
            val helperText = errorText ?: supportingText
            if (!helperText.isNullOrEmpty()) {
                EtaText(
                    text = helperText,
                    style = EtaTheme.textStyles.footnote2,
                    color = if (errorText != null) StatusError else EtaTheme.colors.onSurfaceVariantSummary,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 11.dp),
                )
            }
        }
    }
}

/**
 * 设置页字段键盘选项工厂：统一关闭自动纠错（URL/ID/Key/代码均不应被纠错改写），
 * [keyboardType] 按用途传 Uri（Base URL/Endpoint）、Ascii（ID/Key/Bucket）、Number（数字）；
 * 长表单字段 [imeAction] 串 Next、末字段 Done。多行散文（试听文本/风格）请直接传
 * `KeyboardOptions(autoCorrectEnabled = true)` 保留纠错。
 */
internal fun etaFieldKeyboardOptions(
    keyboardType: KeyboardType,
    imeAction: ImeAction = ImeAction.Next,
): KeyboardOptions = KeyboardOptions(
    autoCorrectEnabled = false,
    keyboardType = keyboardType,
    imeAction = imeAction,
)

/**
 * 设置页/弹层统一搜索框：直接封装 COUI 常驻 `SearchBar`（[EtaSearchBar]）。
 *
 * - 真机 API 34+ 走 COUI 双胶囊模糊材质搜索栏（收起胶囊 → 点击展开 → 输入/清除/取消/IME 搜索）；
 * - Robolectric 或渲染器不可用时自动降级为同规格 COUI 风格静态搜索栏，交互与语义保持一致；
 * - `SearchBar` 自带 16dp 横向外边距，调用方外层不要再叠加水平 16dp padding。
 */
@Composable
internal fun SettingsSearchField(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onChange: (String) -> Unit,
) {
    EtaSearchBar(
        query = value,
        onQueryChange = onChange,
        placeholder = label,
        modifier = modifier.fillMaxWidth(),
        enabled = enabled,
    )
}
