package io.github.qilaiwing.eta.agent.channel.wechat

import java.io.IOException
import java.security.SecureRandom
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONObject

/**
 * iLink Bot HTTP 客户端（OkHttp）。所有方法返回解析后的 [JSONObject]，
 * 网络/HTTP 错误以 [WechatApiException] 抛出；业务 errcode 由调用方按 [WechatProtocol] 判定。
 *
 * 注意：bot_token 只出现在 Authorization 头中，禁止写入日志。
 */
internal class WechatApiClient(
    private val httpClient: OkHttpClient = defaultHttpClient(),
    private val randomUint32: () -> Long = { SecureRandom().nextInt().toLong() and 0xFFFF_FFFFL },
) {
    class WechatApiException(message: String, val httpCode: Int = 0) : IOException(message)

    /** POST /ilink/bot/get_bot_qrcode?bot_type=3（未登录，无 Bearer）。 */
    suspend fun fetchQrCode(baseUrl: String, localTokens: List<String>): WechatProtocol.QrCode {
        val json = post(
            baseUrl = baseUrl,
            path = "/ilink/bot/get_bot_qrcode?bot_type=3",
            body = WechatProtocol.qrCodeRequestBody(localTokens),
            botToken = null,
        )
        return WechatProtocol.parseQrCode(json)
            ?: throw WechatApiException("get_bot_qrcode response missing qrcode fields")
    }

    /**
     * GET /ilink/bot/get_qrcode_status?qrcode=...（长轮询，只带通用头）。
     * [verifyCode] 非空时附带 `verify_code` 查询参数（need_verifycode 场景，联调核对参数名）。
     */
    suspend fun pollQrStatus(
        baseUrl: String,
        qrcode: String,
        verifyCode: String? = null,
    ): WechatProtocol.QrStatusResult {
        val path = buildString {
            append("/ilink/bot/get_qrcode_status?qrcode=")
            append(java.net.URLEncoder.encode(qrcode, Charsets.UTF_8.name()))
            if (!verifyCode.isNullOrBlank()) {
                append("&verify_code=")
                append(java.net.URLEncoder.encode(verifyCode.trim(), Charsets.UTF_8.name()))
            }
        }
        val request = Request.Builder()
            .url(joinUrl(baseUrl, path))
            .get()
            .apply {
                WechatProtocol.commonHeaders(botToken = null).forEach { (k, v) -> header(k, v) }
            }
            .build()
        return WechatProtocol.parseQrStatus(executeJson(request))
    }

    suspend fun notifyStart(baseUrl: String, botToken: String): JSONObject =
        post(baseUrl, "/ilink/bot/msg/notifystart", WechatProtocol.notifyBody(), botToken)

    suspend fun notifyStop(baseUrl: String, botToken: String): JSONObject =
        post(baseUrl, "/ilink/bot/msg/notifystop", WechatProtocol.notifyBody(), botToken)

    /** POST /ilink/bot/getupdates：35 秒长轮询，读超时单独放宽。 */
    suspend fun getUpdates(
        baseUrl: String,
        botToken: String,
        cursor: String,
    ): WechatProtocol.UpdatesResult {
        val json = post(
            baseUrl = baseUrl,
            path = "/ilink/bot/getupdates",
            body = WechatProtocol.getUpdatesBody(cursor),
            botToken = botToken,
            readTimeoutMs = WechatProtocol.LONG_POLL_TIMEOUT_MS + 15_000L,
        )
        return WechatProtocol.parseUpdates(json, previousCursor = cursor)
    }

    suspend fun sendText(
        baseUrl: String,
        botToken: String,
        toUserId: String,
        contextToken: String,
        text: String,
        clientId: String,
    ): JSONObject = post(
        baseUrl = baseUrl,
        path = "/ilink/bot/sendmessage",
        body = WechatProtocol.sendTextBody(toUserId, contextToken, text, clientId),
        botToken = botToken,
    )

    /** 换取 typing_ticket；失败返回空串（typing 为可选增强，静默降级）。 */
    suspend fun fetchTypingTicket(
        baseUrl: String,
        botToken: String,
        ilinkUserId: String,
        contextToken: String,
    ): String {
        val json = post(
            baseUrl = baseUrl,
            path = "/ilink/bot/getconfig",
            body = WechatProtocol.getConfigBody(ilinkUserId, contextToken),
            botToken = botToken,
        )
        return json.optString("typing_ticket").trim()
    }

    suspend fun sendTyping(
        baseUrl: String,
        botToken: String,
        ilinkUserId: String,
        typingTicket: String,
        typing: Boolean,
    ): JSONObject = post(
        baseUrl = baseUrl,
        path = "/ilink/bot/sendtyping",
        body = WechatProtocol.sendTypingBody(ilinkUserId, typingTicket, typing),
        botToken = botToken,
    )

    private suspend fun post(
        baseUrl: String,
        path: String,
        body: JSONObject,
        botToken: String?,
        readTimeoutMs: Long? = null,
    ): JSONObject {
        val request = Request.Builder()
            .url(joinUrl(baseUrl, path))
            .post(body.toString().toRequestBody(JSON_MEDIA_TYPE))
            .apply {
                WechatProtocol.postHeaders(botToken, randomUint32()).forEach { (k, v) -> header(k, v) }
            }
            .build()
        val client = if (readTimeoutMs == null) {
            httpClient
        } else {
            httpClient.newBuilder()
                .readTimeout(readTimeoutMs, TimeUnit.MILLISECONDS)
                .callTimeout(readTimeoutMs + 10_000L, TimeUnit.MILLISECONDS)
                .build()
        }
        return executeJson(request, client)
    }

    private suspend fun executeJson(
        request: Request,
        client: OkHttpClient = httpClient,
    ): JSONObject = suspendCancellableCoroutine { continuation ->
        val call = client.newCall(request)
        continuation.invokeOnCancellation { call.cancel() }
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                if (continuation.isActive) continuation.resumeWithException(e)
            }

            override fun onResponse(call: Call, response: Response) {
                response.use {
                    val text = it.body?.string().orEmpty()
                    if (!continuation.isActive) return
                    if (!it.isSuccessful) {
                        continuation.resumeWithException(
                            WechatApiException("iLink HTTP ${it.code}", httpCode = it.code),
                        )
                        return
                    }
                    val json = runCatching { JSONObject(text) }.getOrNull()
                    if (json == null) {
                        continuation.resumeWithException(
                            WechatApiException("iLink response is not JSON"),
                        )
                    } else {
                        continuation.resume(json)
                    }
                }
            }
        })
    }

    companion object {
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        fun joinUrl(baseUrl: String, path: String): String {
            val base = baseUrl.trim().trimEnd('/')
                .ifBlank { WechatProtocol.DEFAULT_BASE_URL }
            return base + if (path.startsWith("/")) path else "/$path"
        }

        private fun defaultHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .build()
    }
}
