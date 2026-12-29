package io.github.qilaiwing.eta.agent.channel.wechat

import java.util.Base64
import org.json.JSONArray
import org.json.JSONObject

/**
 * 微信 iLink Bot 协议（openclaw-weixin 插件同款）的纯逻辑层：请求体构造、响应解析、
 * 游标推进、消息去重、白名单过滤与回复分片。无 Android 依赖，可直接单测。
 *
 * 协议要点（已核实）：
 * - 基地址 [DEFAULT_BASE_URL]，登录确认后服务端可能下发新的 `baseurl`，后续请求改用该地址；
 * - 通用头 `iLink-App-Id: bot`、`iLink-App-ClientVersion`（0x00MMNNPP 编码整数）；
 * - POST 额外带 `Content-Type: application/json`、`AuthorizationType: ilink_bot_token`、
 *   `X-WECHAT-UIN`（随机 uint32 的十进制字符串再 Base64），登录后加 `Authorization: Bearer <bot_token>`；
 * - 二维码状态 GET 只带通用头；
 * - `sendmessage` 字段缺失会静默失败，必须带全；`context_token` 只能来自入站消息，
 *   Bot 不能主动发起对话。
 */
internal object WechatProtocol {
    const val DEFAULT_BASE_URL = "https://ilinkai.weixin.qq.com"

    /** 与官方插件对齐的渠道版本；升级时同步改 [CLIENT_VERSION_CODE]。 */
    const val CHANNEL_VERSION = "2.4.9"

    /** 2.4.9 -> 0x00020409 = 132105。 */
    val CLIENT_VERSION_CODE: Int = encodeClientVersion(2, 4, 9)

    const val BOT_AGENT = "Eta"

    /** getupdates 长轮询的服务端等待时长（毫秒），客户端读超时须大于它。 */
    const val LONG_POLL_TIMEOUT_MS = 35_000L

    /** errcode -14：bot_token 失效，必须重新扫码登录。 */
    const val ERRCODE_TOKEN_EXPIRED = -14

    /** 单条微信文本的安全分片上限（协议上限未公开，取保守值）。 */
    const val MAX_TEXT_CHUNK_CHARS = 1_500

    fun encodeClientVersion(major: Int, minor: Int, patch: Int): Int =
        ((major and 0xFF) shl 16) or ((minor and 0xFF) shl 8) or (patch and 0xFF)

    /** `X-WECHAT-UIN`：随机 uint32 的十进制字符串再 Base64。 */
    fun wechatUinHeader(randomUint32: Long): String {
        val decimal = (randomUint32 and 0xFFFF_FFFFL).toString()
        return Base64.getEncoder().encodeToString(decimal.toByteArray(Charsets.UTF_8))
    }

    /** 通用头；[botToken] 非空时附带 Bearer 鉴权。 */
    fun commonHeaders(botToken: String?): Map<String, String> = buildMap {
        put("iLink-App-Id", "bot")
        put("iLink-App-ClientVersion", CLIENT_VERSION_CODE.toString())
        if (!botToken.isNullOrBlank()) {
            put("Authorization", "Bearer $botToken")
        }
    }

    /** POST 专用头（在通用头之上追加）。 */
    fun postHeaders(botToken: String?, randomUint32: Long): Map<String, String> =
        commonHeaders(botToken) + mapOf(
            "Content-Type" to "application/json",
            "AuthorizationType" to "ilink_bot_token",
            "X-WECHAT-UIN" to wechatUinHeader(randomUint32),
        )

    /** 登录后各 POST 共用的 `base_info`。 */
    fun baseInfo(): JSONObject = JSONObject()
        .put("channel_version", CHANNEL_VERSION)
        .put("bot_agent", BOT_AGENT)

    /** 取登录二维码：`local_token_list` 带上本机已有 token（重扫时帮助服务端识别旧会话）。 */
    fun qrCodeRequestBody(localTokens: List<String>): JSONObject = JSONObject()
        .put("local_token_list", JSONArray(localTokens.filter { it.isNotBlank() }))

    fun notifyBody(): JSONObject = JSONObject().put("base_info", baseInfo())

    fun getUpdatesBody(cursor: String): JSONObject = JSONObject()
        .put("get_updates_buf", cursor)
        .put("base_info", baseInfo())

    /**
     * 发送文本消息的请求体。字段按官方插件行为补全（缺任一字段服务端静默丢弃）：
     * `client_id` 幂等键、`message_type=2`（Bot 发出）、`message_state=2`（已完成）、
     * `from_user_id` 为空串、`context_token` 原样回传入站消息携带的值。
     */
    fun sendTextBody(
        toUserId: String,
        contextToken: String,
        text: String,
        clientId: String,
    ): JSONObject {
        val item = JSONObject()
            .put("type", MessageItemType.TEXT)
            .put("text_item", JSONObject().put("text", text))
        val msg = JSONObject()
            .put("from_user_id", "")
            .put("to_user_id", toUserId)
            .put("client_id", clientId)
            .put("message_type", MessageType.BOT)
            .put("message_state", MESSAGE_STATE_FINISHED)
            .put("context_token", contextToken)
            .put("item_list", JSONArray().put(item))
        return JSONObject()
            .put("msg", msg)
            .put("base_info", baseInfo())
    }

    /** getconfig：换取 typing_ticket（字段按官方插件行为，联调时核对）。 */
    fun getConfigBody(ilinkUserId: String, contextToken: String): JSONObject = JSONObject()
        .put("ilink_user_id", ilinkUserId)
        .put("context_token", contextToken)
        .put("base_info", baseInfo())

    /** sendtyping：status 1=正在输入，2=取消（字段按官方插件行为，联调时核对）。 */
    fun sendTypingBody(ilinkUserId: String, typingTicket: String, typing: Boolean): JSONObject =
        JSONObject()
            .put("ilink_user_id", ilinkUserId)
            .put("typing_ticket", typingTicket)
            .put("status", if (typing) 1 else 2)
            .put("base_info", baseInfo())

    object MessageType {
        const val USER = 1
        const val BOT = 2
    }

    object MessageItemType {
        const val TEXT = 1
        const val IMAGE = 2
        const val VOICE = 3
        const val FILE = 4
        const val VIDEO = 5
    }

    private const val MESSAGE_STATE_FINISHED = 2

    // ---- 响应模型 ----

    data class QrCode(val qrcode: String, val imageContent: String)

    enum class QrStatus { WAIT, SCANNED, NEED_VERIFY_CODE, EXPIRED, CONFIRMED, UNKNOWN }

    data class QrStatusResult(
        val status: QrStatus,
        val botToken: String = "",
        val baseUrl: String = "",
        val ilinkBotId: String = "",
        val ilinkUserId: String = "",
    )

    data class MessageItem(
        val type: Int,
        val text: String = "",
    )

    data class InboundMessage(
        val fromUserId: String,
        val toUserId: String,
        val messageType: Int,
        val contextToken: String,
        val createTimeMs: Long,
        val items: List<MessageItem>,
        /** 服务端消息标识（字段名未完全公开，防御性读取多个候选键）；为空时用内容指纹去重。 */
        val serverMessageId: String = "",
    ) {
        /** 去重键：优先服务端 ID，否则用发送者+时间+正文指纹。 */
        val dedupKey: String
            get() = if (serverMessageId.isNotBlank()) {
                "id:$serverMessageId"
            } else {
                val body = items.joinToString("|") { "${it.type}:${it.text}" }
                "fp:$fromUserId:$createTimeMs:${body.hashCode()}"
            }

        val textContent: String
            get() = items.filter { it.type == MessageItemType.TEXT || it.type == MessageItemType.VOICE }
                .map { it.text.trim() }
                .filter { it.isNotEmpty() }
                .joinToString("\n")

        val hasMedia: Boolean
            get() = items.any {
                it.type == MessageItemType.IMAGE ||
                    it.type == MessageItemType.FILE ||
                    it.type == MessageItemType.VIDEO ||
                    (it.type == MessageItemType.VOICE && it.text.isBlank())
            }
    }

    data class UpdatesResult(
        val ret: Int,
        val errcode: Int,
        val messages: List<InboundMessage>,
        val nextCursor: String,
        val longPollingTimeoutMs: Long,
    ) {
        val tokenExpired: Boolean get() = errcode == ERRCODE_TOKEN_EXPIRED || ret == ERRCODE_TOKEN_EXPIRED
    }

    // ---- 响应解析（全部防御性：未知字段忽略，类型不符按缺省处理） ----

    fun parseQrCode(json: JSONObject): QrCode? {
        val qrcode = json.optString("qrcode").trim()
        val content = json.optString("qrcode_img_content").trim()
        if (qrcode.isEmpty() || content.isEmpty()) return null
        return QrCode(qrcode = qrcode, imageContent = content)
    }

    fun parseQrStatus(json: JSONObject): QrStatusResult {
        val status = when (json.optString("status").trim().lowercase()) {
            "wait" -> QrStatus.WAIT
            // 协议原文拼写为 scaned（少一个 n），同时兼容 scanned。
            "scaned", "scanned" -> QrStatus.SCANNED
            "need_verifycode" -> QrStatus.NEED_VERIFY_CODE
            "expired" -> QrStatus.EXPIRED
            "confirmed" -> QrStatus.CONFIRMED
            else -> QrStatus.UNKNOWN
        }
        return QrStatusResult(
            status = status,
            botToken = json.optString("bot_token").trim(),
            baseUrl = json.optString("baseurl").trim(),
            ilinkBotId = json.optString("ilink_bot_id").trim(),
            ilinkUserId = json.optString("ilink_user_id").trim(),
        )
    }

    fun parseUpdates(json: JSONObject, previousCursor: String): UpdatesResult {
        val msgs = json.optJSONArray("msgs")
        val messages = buildList {
            if (msgs != null) {
                for (i in 0 until msgs.length()) {
                    val obj = msgs.optJSONObject(i) ?: continue
                    parseMessage(obj)?.let(::add)
                }
            }
        }
        // 游标只前进不后退：服务端未下发新游标（空串）时保留旧游标，避免重复拉取全量。
        val next = json.optString("get_updates_buf")
        return UpdatesResult(
            ret = json.optInt("ret", 0),
            errcode = json.optInt("errcode", 0),
            messages = messages,
            nextCursor = if (next.isNotBlank()) next else previousCursor,
            longPollingTimeoutMs = json.optLong("longpolling_timeout_ms", LONG_POLL_TIMEOUT_MS),
        )
    }

    fun parseMessage(json: JSONObject): InboundMessage? {
        val from = json.optString("from_user_id").trim()
        if (from.isEmpty()) return null
        val itemsJson = json.optJSONArray("item_list")
        val items = buildList {
            if (itemsJson != null) {
                for (i in 0 until itemsJson.length()) {
                    val item = itemsJson.optJSONObject(i) ?: continue
                    add(parseItem(item))
                }
            }
        }
        return InboundMessage(
            fromUserId = from,
            toUserId = json.optString("to_user_id").trim(),
            messageType = json.optInt("message_type", MessageType.USER),
            contextToken = json.optString("context_token"),
            createTimeMs = json.optLong("create_time_ms", 0L),
            items = items,
            serverMessageId = listOf("message_id", "msg_id", "id")
                .firstNotNullOfOrNull { key ->
                    json.opt(key)?.toString()?.trim()?.takeIf { it.isNotEmpty() && it != "0" }
                }.orEmpty(),
        )
    }

    private fun parseItem(json: JSONObject): MessageItem {
        val type = json.optInt("type", 0)
        val text = when (type) {
            MessageItemType.TEXT -> json.optJSONObject("text_item")?.optString("text").orEmpty()
            // 语音条目可能带服务端转写文本；有则当文本处理，无则按媒体占位。
            MessageItemType.VOICE -> json.optJSONObject("voice_item")?.optString("text").orEmpty()
            else -> ""
        }
        return MessageItem(type = type, text = text)
    }

    /** 通用响应是否成功：ret/errcode 缺省或为 0 视为成功。 */
    fun isSuccess(json: JSONObject): Boolean =
        json.optInt("ret", 0) == 0 && json.optInt("errcode", 0) == 0

    fun errcodeOf(json: JSONObject): Int {
        val errcode = json.optInt("errcode", 0)
        return if (errcode != 0) errcode else json.optInt("ret", 0)
    }

    // ---- 过滤 / 去重 / 分片 ----

    /**
     * 白名单判定：默认只响应扫码账号本人（[ownerUserId]）；
     * [allowOthers] 打开后响应所有人。Bot 自己发出的消息（message_type=2）永不处理。
     */
    fun isAllowed(message: InboundMessage, ownerUserId: String, allowOthers: Boolean): Boolean {
        if (message.messageType == MessageType.BOT) return false
        if (message.fromUserId.isBlank()) return false
        if (allowOthers) return true
        return ownerUserId.isNotBlank() && message.fromUserId == ownerUserId
    }

    /** 有界去重集合：保留最近 [capacity] 个键，超出淘汰最旧。 */
    class DedupWindow(private val capacity: Int = 512) {
        private val keys = LinkedHashSet<String>()

        /** 首次见到返回 true 并记录；重复返回 false。 */
        @Synchronized
        fun markIfNew(key: String): Boolean {
            if (!keys.add(key)) return false
            while (keys.size > capacity) {
                val eldest = keys.iterator().next()
                keys.remove(eldest)
            }
            return true
        }

        @Synchronized
        fun snapshot(): List<String> = keys.toList()

        @Synchronized
        fun restore(saved: Collection<String>) {
            keys.clear()
            saved.forEach { keys.add(it) }
            while (keys.size > capacity) {
                keys.remove(keys.iterator().next())
            }
        }
    }

    /**
     * 回复文本分片：优先在换行处切分，其次句末标点，最后硬切；不产生空片。
     */
    fun chunkText(text: String, maxChars: Int = MAX_TEXT_CHUNK_CHARS): List<String> {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return emptyList()
        if (trimmed.length <= maxChars) return listOf(trimmed)
        val chunks = mutableListOf<String>()
        var rest = trimmed
        while (rest.length > maxChars) {
            val window = rest.substring(0, maxChars)
            val cut = maxOf(
                window.lastIndexOf('\n'),
                window.lastIndexOf('。'),
                window.lastIndexOf('！'),
                window.lastIndexOf('？'),
                window.lastIndexOf(". "),
            ).takeIf { it >= maxChars / 3 }?.plus(1) ?: maxChars
            chunks += rest.substring(0, cut).trim()
            rest = rest.substring(cut).trimStart()
        }
        if (rest.isNotEmpty()) chunks += rest
        return chunks.filter { it.isNotEmpty() }
    }
}
