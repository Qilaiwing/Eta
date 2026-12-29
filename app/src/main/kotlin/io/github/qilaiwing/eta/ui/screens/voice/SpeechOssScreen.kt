package io.github.qilaiwing.eta.ui.screens.voice

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import io.github.qilaiwing.eta.R
import io.github.qilaiwing.eta.data.model.SpeechCredentialField
import io.github.qilaiwing.eta.ui.components.ScaffoldPage
import io.github.qilaiwing.eta.ui.components.SettingsTextField
import io.github.qilaiwing.eta.ui.components.etaFieldKeyboardOptions
import io.github.qilaiwing.eta.ui.coui.EtaDivider
import io.github.qilaiwing.eta.ui.components.SpeechLifecycle

@Composable
internal fun SpeechOssScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val store = remember { SpeechSettingsStore(context, scope) }
    SpeechLifecycle { store.stop() }
    val settings = store.settings

    ScaffoldPage(
        title = stringResource(R.string.speech_oss_title),
        onBack = onBack,
            ) {
        if (!store.loaded) {
            item(key = "loading") { SpeechLoadingState(store.message) }
            return@ScaffoldPage
        }
        item(key = "note") {
            SpeechNote(stringResource(R.string.speech_oss_note))
        }
        item(key = "storage") {
            SpeechGroupCard(title = stringResource(R.string.speech_group_storage)) {
                SpeechFieldColumn {
                    SettingsTextField(
                        label = stringResource(R.string.speech_oss_region),
                        value = settings.oss.region,
                        enabled = store.loaded && !store.saving,
                        keyboardOptions = etaFieldKeyboardOptions(KeyboardType.Ascii),
                        placeholder = "cn-hangzhou",
                        onChange = { store.edit(settings.copy(oss = settings.oss.copy(region = it.trim()))) },
                    )
                    EtaDivider()
                    SettingsTextField(
                        label = "Endpoint",
                        value = settings.oss.endpoint,
                        enabled = store.loaded && !store.saving,
                        keyboardOptions = etaFieldKeyboardOptions(KeyboardType.Uri),
                        placeholder = "https://oss-cn-hangzhou.aliyuncs.com",
                        onChange = { store.edit(settings.copy(oss = settings.oss.copy(endpoint = it.trim()))) },
                    )
                    EtaDivider()
                    SettingsTextField(
                        label = "Bucket",
                        value = settings.oss.bucket,
                        enabled = store.loaded && !store.saving,
                        keyboardOptions = etaFieldKeyboardOptions(KeyboardType.Ascii),
                        onChange = { store.edit(settings.copy(oss = settings.oss.copy(bucket = it.trim()))) },
                    )
                    EtaDivider()
                    SettingsTextField(
                        label = stringResource(R.string.speech_oss_prefix),
                        value = settings.oss.prefix,
                        enabled = store.loaded && !store.saving,
                        keyboardOptions = etaFieldKeyboardOptions(KeyboardType.Ascii, ImeAction.Done),
                        onChange = { store.edit(settings.copy(oss = settings.oss.copy(prefix = it.trim()))) },
                    )
                }
            }
        }
        item(key = "credentials") {
            SpeechGroupCard(title = stringResource(R.string.speech_group_credentials)) {
                SpeechFieldColumn {
                    SettingsTextField(
                        label = "AccessKey ID",
                        value = store.credentials.ossAccessKeyId,
                        secret = true,
                        enabled = store.loaded && !store.saving,
                        keyboardOptions = etaFieldKeyboardOptions(KeyboardType.Ascii),
                        onChange = { store.credential(SpeechCredentialField.OSS_KEY_ID, it.trim()) },
                    )
                    EtaDivider()
                    SettingsTextField(
                        label = "AccessKey Secret",
                        value = store.credentials.ossAccessKeySecret,
                        secret = true,
                        enabled = store.loaded && !store.saving,
                        keyboardOptions = etaFieldKeyboardOptions(KeyboardType.Ascii, ImeAction.Done),
                        onChange = { store.credential(SpeechCredentialField.OSS_KEY_SECRET, it.trim()) },
                    )
                }
            }
        }
        item(key = "save") {
            SpeechSaveBlock(store) {}
        }
    }
}
