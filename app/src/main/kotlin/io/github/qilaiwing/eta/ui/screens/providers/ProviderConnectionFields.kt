package io.github.qilaiwing.eta.ui.screens.providers

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.qilaiwing.eta.R
import io.github.qilaiwing.eta.agent.model.provider.ProviderUrls
import io.github.qilaiwing.eta.data.model.ApiProtocol
import io.github.qilaiwing.eta.data.model.ProviderAuthModes
import io.github.qilaiwing.eta.data.model.ProviderSetting
import io.github.qilaiwing.eta.data.provider.allowedProtocols
import com.itos.coui.textfield.TextField
import io.github.qilaiwing.eta.ui.components.SecretVisibilityToggleButton
import io.github.qilaiwing.eta.ui.components.etaFieldKeyboardOptions
import io.github.qilaiwing.eta.ui.coui.EtaDivider
import io.github.qilaiwing.eta.ui.coui.EtaDropdownItem
import io.github.qilaiwing.eta.ui.coui.EtaDropdownPreference
import io.github.qilaiwing.eta.ui.coui.EtaSwitchItem
import io.github.qilaiwing.eta.ui.coui.EtaText
import io.github.qilaiwing.eta.ui.coui.EtaTheme
import io.github.qilaiwing.eta.ui.components.SecureTextField
import io.github.qilaiwing.eta.ui.components.rememberDraftTextFieldState

@Composable
internal fun ProviderConnectionFields(
    provider: ProviderSetting,
    isNew: Boolean,
    draft: ProviderConfigDraft,
    onDraftChange: (ProviderConfigDraft) -> Unit,
    loginState: ProviderLoginState,
    enabled: Boolean,
    browserError: String?,
    onOpenBrowser: () -> Unit,
    onManageUsage: () -> Unit,
    onLogin: () -> Unit,
    onDisconnect: () -> Unit,
    onCancel: () -> Unit,
) {
    val nameState = rememberDraftTextFieldState(draft.name) { onDraftChange(draft.copy(name = it)) }
    val baseUrlState = rememberDraftTextFieldState(draft.baseUrl) { onDraftChange(draft.copy(baseUrl = it)) }
    val apiKeyState = rememberDraftTextFieldState(draft.apiKey) { onDraftChange(draft.copy(apiKey = it)) }
    val vertexProjectState = rememberDraftTextFieldState(draft.vertexProject) { onDraftChange(draft.copy(vertexProject = it)) }
    val vertexLocationState = rememberDraftTextFieldState(draft.vertexLocation) { onDraftChange(draft.copy(vertexLocation = it)) }
    var apiKeyVisible by remember(provider.id) { mutableStateOf(false) }
    val oauth = ProviderAuthModes.isOAuth(draft.authMode)
    val accountMode = providerAccountAuthMode(provider)
    val protocolOptions = remember(provider.id, provider.isBuiltIn, isNew) {
        provider.allowedProtocols(isNew)
    }
    val selectedProtocolIndex = protocolOptions.indexOf(draft.protocol).coerceAtLeast(0)
    val endpointPreview = remember(draft.protocol, draft.baseUrl, draft.vertexProject, draft.vertexLocation) {
        ProviderUrls.previewInferenceUrl(
            protocol = draft.protocol,
            baseUrl = draft.baseUrl,
            vertexProject = draft.vertexProject,
            vertexLocation = draft.vertexLocation,
        )
    }
    val authMethodTitle = stringResource(R.string.provider_i18n_auth_method)
    val accountLoginLabel = stringResource(R.string.provider_i18n_auth_account_login)
    TextField(
        state = nameState,
        title = stringResource(R.string.ui_name_1be7ae),
        enabled = enabled,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
        modifier = Modifier.fillMaxWidth(),
        minLines = 1,
        maxLines = 1,
    )
    EtaDivider()
    if (!oauth) {
        EtaDropdownPreference(
            title = stringResource(R.string.provider_i18n_api_protocol),
            items = remember(protocolOptions) {
                protocolOptions.map { EtaDropdownItem(text = it.displayName) }
            },
            selectedIndex = selectedProtocolIndex,
            enabled = enabled,
            summary = protocolSummaryText(draft.protocol),
            onSelectedIndexChange = { index ->
                protocolOptions.getOrNull(index)?.let { selected ->
                    onDraftChange(draft.withProtocol(selected, provider.id.takeIf { provider.isBuiltIn }))
                }
            },
        )
        EtaDivider()
    }
    if (accountMode != null) {
        EtaDropdownPreference(
            title = authMethodTitle,
            items = listOf(EtaDropdownItem(text = "API Key"), EtaDropdownItem(text = accountLoginLabel)),
            selectedIndex = if (oauth) 1 else 0,
            enabled = enabled,
            onSelectedIndexChange = { index ->
                onDraftChange(draft.withAuthMode(if (index == 0) ProviderAuthModes.API_KEY else accountMode, provider))
            },
        )
        EtaDivider()
    }
    if (oauth) {
        ProviderAccountControls(
            state = loginState,
            authMode = draft.authMode,
            enabled = enabled,
            browserError = browserError,
            onOpenBrowser = onOpenBrowser,
            onManageUsage = onManageUsage,
            onLogin = onLogin,
            onDisconnect = onDisconnect,
            onCancel = onCancel,
        )
    } else {
        TextField(
            state = baseUrlState,
            title = "Base URL",
            placeholder = draft.protocol.placeholderBaseUrl,
            enabled = enabled,
            keyboardOptions = etaFieldKeyboardOptions(KeyboardType.Uri),
            modifier = Modifier.fillMaxWidth(),
            minLines = 1,
            maxLines = 1,
        )
        endpointPreview?.let { preview ->
            EtaText(
                text = "POST $preview",
                style = EtaTheme.textStyles.footnote2.copy(fontFamily = FontFamily.Monospace),
                color = EtaTheme.colors.onSurfaceVariantSummary,
                softWrap = true,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 11.dp),
            )
        }
        EtaDivider()
        SecureTextField(
            state = apiKeyState,
            label = "API Key",
            enabled = enabled,
            visible = apiKeyVisible,
            keyboardOptions = etaFieldKeyboardOptions(
                KeyboardType.Ascii,
                if (draft.protocol.isVertexAi) ImeAction.Next else ImeAction.Done,
            ),
            trailingIcon = {
                SecretVisibilityToggleButton(
                    visible = apiKeyVisible,
                    enabled = enabled,
                    onToggle = { apiKeyVisible = !apiKeyVisible },
                )
            },
            modifier = Modifier.fillMaxWidth(),
        )
        if (draft.protocol.isVertexAi) {
            EtaDivider()
            TextField(
                state = vertexProjectState,
                title = "Project ID / Number",
                placeholder = "my-project-123",
                enabled = enabled,
                keyboardOptions = etaFieldKeyboardOptions(KeyboardType.Ascii),
                modifier = Modifier.fillMaxWidth(),
                minLines = 1,
                maxLines = 1,
            )
            EtaDivider()
            TextField(
                state = vertexLocationState,
                title = "Location",
                placeholder = "us-central1",
                enabled = enabled,
                keyboardOptions = etaFieldKeyboardOptions(KeyboardType.Ascii, ImeAction.Done),
                modifier = Modifier.fillMaxWidth(),
                minLines = 1,
                maxLines = 1,
            )
        }
    }
    if (draft.protocol.supportsHostedWebSearch) {
        EtaDivider()
        EtaSwitchItem(
            title = if (draft.protocol.isGemini) "Google Search" else stringResource(R.string.ui_server_side_web_search_ddb8e0),
            summary = if (draft.protocol.isGemini) null
            else stringResource(R.string.ui_allows_the_model_to_call_web_searches_provided_by_th_2f752f),
            checked = draft.hostedWebSearchEnabled,
            enabled = enabled,
            onCheckedChange = { onDraftChange(draft.copy(hostedWebSearchEnabled = it)) },
        )
    }
}

@Composable
private fun protocolSummaryText(protocol: ApiProtocol): String = stringResource(
    when (protocol) {
        ApiProtocol.OPENAI_RESPONSES -> R.string.provider_i18n_protocol_responses_summary
        ApiProtocol.ANTHROPIC_MESSAGES -> R.string.provider_i18n_protocol_messages_summary
        ApiProtocol.OPENAI_CHAT_COMPLETIONS -> R.string.provider_i18n_protocol_chat_summary
        ApiProtocol.GEMINI_INTERACTIONS -> R.string.provider_i18n_protocol_gemini_summary
        ApiProtocol.GEMINI_GENERATE_CONTENT -> R.string.provider_i18n_protocol_gemini_generate_summary
        ApiProtocol.GEMINI_VERTEX_AI -> R.string.provider_i18n_protocol_vertex_summary
    },
)

