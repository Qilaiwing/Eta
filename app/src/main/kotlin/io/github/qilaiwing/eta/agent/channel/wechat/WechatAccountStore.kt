package io.github.qilaiwing.eta.agent.channel.wechat

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.Immutable
import io.github.qilaiwing.eta.agent.common.crypto.AndroidKeyStoreAesGcmCipher
import io.github.qilaiwing.eta.agent.common.crypto.KeystoreFailureClassifier
import io.github.qilaiwing.eta.agent.common.crypto.SecretCipher
import io.github.qilaiwing.eta.agent.common.crypto.VaultEnvelope
import io.github.qilaiwing.eta.core.AndroidAgentLogger
import io.github.qilaiwing.eta.core.safeLogType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * 公开给 UI 的微信渠道状态。安全红线：严禁包含 bot_token。
 */
@Immutable
internal data class WechatChannelState(
    val loggedIn: Boolean = false,
    val ilinkBotId: String = "",
    val ilinkUserId: String = "",
    val baseUrl: String = WechatProtocol.DEFAULT_BASE_URL,
    val enabled: Boolean = false,
    val allowOthers: Boolean = false,
    /** token 已失效（errcode -14），需要重新扫码；失效后渠道自动停用。 */
    val tokenExpired: Boolean = false,
    val loggedInAtMs: Long = 0L,
)

@Serializable
private data class WechatVault(
    val botToken: String = "",
    val baseUrl: String = WechatProtocol.DEFAULT_BASE_URL,
    val ilinkBotId: String = "",
    val ilinkUserId: String = "",
    val loggedInAtMs: Long = 0L,
)

/**
 * 微信渠道账号与运行状态存储（`eta_wechat_channel`）：
 * - bot_token 仅经 [VaultEnvelope] + AndroidKeyStore AES-256-GCM 加密落盘（与 Pixiv/Manga 账号 Vault 同体系）；
 * - 开关、白名单策略、getupdates 游标、去重窗口为明文偏好（不含凭据）；
 * - 密文损坏/密钥失效时清理并回落未登录态，瞬态 Keystore 异常保留密文等待重试。
 */
internal object WechatAccountStore {
    private const val PREFS_NAME = "eta_wechat_channel"
    private const val KEY_VAULT = "vault_v1"
    private const val KEY_ENABLED = "enabled"
    private const val KEY_ALLOW_OTHERS = "allow_others"
    private const val KEY_TOKEN_EXPIRED = "token_expired"
    private const val KEY_CURSOR = "get_updates_buf"
    private const val KEY_SEEN_IDS = "seen_message_keys"
    private const val KEYSTORE_ALIAS = "eta_wechat_channel_v1"

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val lock = Any()
    private var prefs: SharedPreferences? = null
    private var cipher: SecretCipher = AndroidKeyStoreAesGcmCipher(alias = KEYSTORE_ALIAS)
    private var vault: WechatVault? = null
    private var vaultLoaded = false

    private val _state = MutableStateFlow(WechatChannelState())
    val state: StateFlow<WechatChannelState> = _state.asStateFlow()

    fun init(context: Context) {
        synchronized(lock) {
            if (prefs == null) {
                prefs = context.applicationContext
                    .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            }
            ensureVaultLoadedLocked()
            publishLocked()
        }
    }

    /** 当前 bot_token（仅供渠道宿主发请求，禁止日志/持久化到别处）。 */
    fun botToken(): String = synchronized(lock) {
        ensureVaultLoadedLocked()
        vault?.botToken.orEmpty()
    }

    fun saveLogin(
        botToken: String,
        baseUrl: String,
        ilinkBotId: String,
        ilinkUserId: String,
        nowMs: Long = System.currentTimeMillis(),
    ) {
        synchronized(lock) {
            val preferences = prefs ?: return
            val newVault = WechatVault(
                botToken = botToken,
                baseUrl = baseUrl.trim().ifBlank { WechatProtocol.DEFAULT_BASE_URL },
                ilinkBotId = ilinkBotId,
                ilinkUserId = ilinkUserId,
                loggedInAtMs = nowMs,
            )
            val sealed = VaultEnvelope.seal(
                json.encodeToString(newVault).toByteArray(Charsets.UTF_8),
                cipher,
            )
            preferences.edit()
                .putString(KEY_VAULT, sealed)
                .putBoolean(KEY_TOKEN_EXPIRED, false)
                // 换账号登录时旧游标/去重窗口对新 Bot 无意义，一并重置
                .remove(KEY_CURSOR)
                .remove(KEY_SEEN_IDS)
                .apply()
            vault = newVault
            vaultLoaded = true
            publishLocked()
        }
    }

    /** 退出登录：清密文与运行状态，并删除 Keystore 密钥。 */
    fun clearLogin() {
        synchronized(lock) {
            prefs?.edit()
                ?.remove(KEY_VAULT)
                ?.putBoolean(KEY_ENABLED, false)
                ?.putBoolean(KEY_TOKEN_EXPIRED, false)
                ?.remove(KEY_CURSOR)
                ?.remove(KEY_SEEN_IDS)
                ?.apply()
            vault = null
            vaultLoaded = true
            cipher.deleteKey()
            publishLocked()
        }
    }

    fun setEnabled(enabled: Boolean) {
        synchronized(lock) {
            prefs?.edit()?.putBoolean(KEY_ENABLED, enabled)?.apply()
            publishLocked()
        }
    }

    fun setAllowOthers(allow: Boolean) {
        synchronized(lock) {
            prefs?.edit()?.putBoolean(KEY_ALLOW_OTHERS, allow)?.apply()
            publishLocked()
        }
    }

    /** token 失效：标记并自动停用，UI 提示重新扫码；保留账号信息展示。 */
    fun markTokenExpired() {
        synchronized(lock) {
            prefs?.edit()
                ?.putBoolean(KEY_TOKEN_EXPIRED, true)
                ?.putBoolean(KEY_ENABLED, false)
                ?.apply()
            publishLocked()
        }
    }

    fun cursor(): String = synchronized(lock) {
        prefs?.getString(KEY_CURSOR, "").orEmpty()
    }

    fun saveCursor(cursor: String) {
        if (cursor.isBlank()) return
        synchronized(lock) {
            prefs?.edit()?.putString(KEY_CURSOR, cursor)?.apply()
        }
    }

    fun seenMessageKeys(): List<String> = synchronized(lock) {
        val raw = prefs?.getString(KEY_SEEN_IDS, "").orEmpty()
        if (raw.isBlank()) emptyList() else raw.split('\n').filter { it.isNotBlank() }
    }

    fun saveSeenMessageKeys(keys: List<String>) {
        synchronized(lock) {
            prefs?.edit()?.putString(KEY_SEEN_IDS, keys.joinToString("\n"))?.apply()
        }
    }

    private fun ensureVaultLoadedLocked() {
        if (vaultLoaded) return
        val preferences = prefs ?: return
        val sealed = preferences.getString(KEY_VAULT, null)
        if (sealed.isNullOrBlank()) {
            vault = null
            vaultLoaded = true
            return
        }
        try {
            val plain = VaultEnvelope.open(sealed, cipher)
            vault = json.decodeFromString<WechatVault>(plain.toString(Charsets.UTF_8))
            vaultLoaded = true
        } catch (failure: Throwable) {
            AndroidAgentLogger.warn(
                "WeChat vault load failed: type=${failure.safeLogType()}",
            )
            if (KeystoreFailureClassifier.isTransient(failure)) {
                // 瞬态异常保留密文，下次访问重试；本次按未登录展示
                vault = null
            } else {
                preferences.edit().remove(KEY_VAULT).apply()
                vault = null
                vaultLoaded = true
            }
        }
    }

    private fun publishLocked() {
        val preferences = prefs
        val current = vault
        _state.value = WechatChannelState(
            loggedIn = current != null && current.botToken.isNotBlank(),
            ilinkBotId = current?.ilinkBotId.orEmpty(),
            ilinkUserId = current?.ilinkUserId.orEmpty(),
            baseUrl = current?.baseUrl?.ifBlank { WechatProtocol.DEFAULT_BASE_URL }
                ?: WechatProtocol.DEFAULT_BASE_URL,
            enabled = preferences?.getBoolean(KEY_ENABLED, false) ?: false,
            allowOthers = preferences?.getBoolean(KEY_ALLOW_OTHERS, false) ?: false,
            tokenExpired = preferences?.getBoolean(KEY_TOKEN_EXPIRED, false) ?: false,
            loggedInAtMs = current?.loggedInAtMs ?: 0L,
        )
    }
}
