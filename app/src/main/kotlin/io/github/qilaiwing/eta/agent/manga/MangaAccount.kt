package io.github.qilaiwing.eta.agent.manga

import androidx.compose.runtime.Immutable
import kotlinx.serialization.Serializable

/**
 * 公开给 UI 与业务层的禁漫账号状态模型。
 *
 * 安全红线：此模型绝不包含任何密码、AVS Cookie 或敏感凭据字段。
 */
@Immutable
@Serializable
internal data class MangaAccount(
    val uid: String = "",
    val username: String = "",
    val level: Int = 0,
    val levelName: String = "",
    val coin: Int = 0,
    val albumFavorites: Int = 0,
    val albumFavoritesMax: Int = 0,
    val exp: Long = 0L,
    val expPercent: Int = 0,
    val expired: Boolean = false,
    val updatedAt: Long = 0L,
)

/**
 * 仅在 [MangaAccountStore] 内部经 AES-256-GCM 加密后落盘的同源非 AVS 伴随 Cookie。
 */
@Serializable
internal data class MangaStoredCookie(
    val name: String,
    val value: String,
    val domain: String,
    val path: String = "/",
    val expiresAt: Long = Long.MAX_VALUE,
    val secure: Boolean = true,
    val httpOnly: Boolean = false,
    val hostOnly: Boolean = false,
)

/**
 * 仅在 [MangaAccountStore] 内部经 AES-256-GCM 加密后落盘的账号 Vault。
 *
 * [rememberedUsername] / [rememberedPassword] 仅在用户于登录弹窗显式开启「记住密码」时写入，
 * 与会话 AVS 同处一个加密 Vault；关闭开关、凭据被服务端拒绝或显式退出都会清除密码。
 * 公开模型 [MangaAccount] 永远不携带这两个字段。
 */
@Serializable
internal data class MangaAccountVault(
    val uid: String = "",
    val username: String = "",
    val level: Int = 0,
    val levelName: String = "",
    val coin: Int = 0,
    val albumFavorites: Int = 0,
    val albumFavoritesMax: Int = 0,
    val exp: Long = 0L,
    val expPercent: Int = 0,
    val expired: Boolean = false,
    val updatedAt: Long = 0L,
    val avsCookie: String = "",
    val apiOrigin: String = "",
    val companionCookies: List<MangaStoredCookie> = emptyList(),
    val rememberedUsername: String = "",
    val rememberedPassword: String = "",
    val lastValidatedAt: Long = 0L,
) {
    fun toPublicAccount(): MangaAccount = MangaAccount(
        uid = uid,
        username = username,
        level = level,
        levelName = levelName,
        coin = coin,
        albumFavorites = albumFavorites,
        albumFavoritesMax = albumFavoritesMax,
        exp = exp,
        expPercent = expPercent,
        expired = expired,
        updatedAt = updatedAt,
    )

    companion object {
        fun from(
            account: MangaAccount,
            avsCookie: String,
            apiOrigin: String = "",
            companionCookies: List<MangaStoredCookie> = emptyList(),
            rememberedUsername: String = "",
            rememberedPassword: String = "",
            lastValidatedAt: Long = 0L,
        ): MangaAccountVault = MangaAccountVault(
            uid = account.uid,
            username = account.username,
            level = account.level,
            levelName = account.levelName,
            coin = account.coin,
            albumFavorites = account.albumFavorites,
            albumFavoritesMax = account.albumFavoritesMax,
            exp = account.exp,
            expPercent = account.expPercent,
            expired = account.expired,
            updatedAt = account.updatedAt,
            avsCookie = avsCookie,
            apiOrigin = apiOrigin.trim(),
            companionCookies = companionCookies,
            rememberedUsername = rememberedUsername.trim(),
            // 密码不做 trim：首尾空格可能是密码的一部分，须与登录时提交的原文一致
            rememberedPassword = rememberedPassword,
            lastValidatedAt = lastValidatedAt,
        )
    }
}
