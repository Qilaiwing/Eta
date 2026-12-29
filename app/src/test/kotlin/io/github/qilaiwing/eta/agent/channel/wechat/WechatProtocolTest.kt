package io.github.qilaiwing.eta.agent.channel.wechat

import java.util.Base64
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WechatProtocolTest {

    @Test
    fun clientVersionEncoding() {
        assertEquals(132105, WechatProtocol.encodeClientVersion(2, 4, 9))
        assertEquals(132105, WechatProtocol.CLIENT_VERSION_CODE)
        assertEquals(0x00010000, WechatProtocol.encodeClientVersion(1, 0, 0))
    }

    @Test
    fun wechatUinHeaderIsBase64OfDecimal() {
        val header = WechatProtocol.wechatUinHeader(123456789L)
        assertEquals("123456789", String(Base64.getDecoder().decode(header), Charsets.UTF_8))
        // 超出 uint32 的高位被截断
        val truncated = WechatProtocol.wechatUinHeader(0x1_0000_0001L)
        assertEquals("1", String(Base64.getDecoder().decode(truncated), Charsets.UTF_8))
    }

    @Test
    fun headersFollowProtocol() {
        val common = WechatProtocol.commonHeaders(botToken = null)
        assertEquals("bot", common["iLink-App-Id"])
        assertEquals("132105", common["iLink-App-ClientVersion"])
        assertFalse(common.containsKey("Authorization"))

        val post = WechatProtocol.postHeaders(botToken = "token-1", randomUint32 = 42L)
        assertEquals("Bearer token-1", post["Authorization"])
        assertEquals("application/json", post["Content-Type"])
        assertEquals("ilink_bot_token", post["AuthorizationType"])
        assertEquals("42", String(Base64.getDecoder().decode(post.getValue("X-WECHAT-UIN")), Charsets.UTF_8))
    }

    @Test
    fun sendTextBodyCarriesAllRequiredFields() {
        val body = WechatProtocol.sendTextBody(
            toUserId = "user-1",
            contextToken = "ctx-1",
            text = "你好",
            clientId = "eta-1",
        )
        val msg = body.getJSONObject("msg")
        assertEquals("", msg.getString("from_user_id"))
        assertEquals("user-1", msg.getString("to_user_id"))
        assertEquals("eta-1", msg.getString("client_id"))
        assertEquals(2, msg.getInt("message_type"))
        assertEquals(2, msg.getInt("message_state"))
        assertEquals("ctx-1", msg.getString("context_token"))
        val item = msg.getJSONArray("item_list").getJSONObject(0)
        assertEquals(1, item.getInt("type"))
        assertEquals("你好", item.getJSONObject("text_item").getString("text"))
        assertEquals(
            WechatProtocol.CHANNEL_VERSION,
            body.getJSONObject("base_info").getString("channel_version"),
        )
    }

    @Test
    fun parseQrCodeAndStatus() {
        val qr = WechatProtocol.parseQrCode(
            JSONObject("""{"qrcode":"abc","qrcode_img_content":"https://example.com/qr"}"""),
        )
        assertNotNull(qr)
        assertEquals("abc", qr!!.qrcode)
        assertNull(WechatProtocol.parseQrCode(JSONObject("""{"qrcode":"abc"}""")))

        assertEquals(
            WechatProtocol.QrStatus.WAIT,
            WechatProtocol.parseQrStatus(JSONObject("""{"status":"wait"}""")).status,
        )
        // 协议原文拼写 scaned
        assertEquals(
            WechatProtocol.QrStatus.SCANNED,
            WechatProtocol.parseQrStatus(JSONObject("""{"status":"scaned"}""")).status,
        )
        assertEquals(
            WechatProtocol.QrStatus.NEED_VERIFY_CODE,
            WechatProtocol.parseQrStatus(JSONObject("""{"status":"need_verifycode"}""")).status,
        )
        val confirmed = WechatProtocol.parseQrStatus(
            JSONObject(
                """{"status":"confirmed","bot_token":"t","baseurl":"https://x.example",""" +
                    """"ilink_bot_id":"bot-1","ilink_user_id":"user-1"}""",
            ),
        )
        assertEquals(WechatProtocol.QrStatus.CONFIRMED, confirmed.status)
        assertEquals("t", confirmed.botToken)
        assertEquals("https://x.example", confirmed.baseUrl)
        assertEquals("bot-1", confirmed.ilinkBotId)
        assertEquals("user-1", confirmed.ilinkUserId)
    }

    @Test
    fun parseUpdatesAdvancesCursorAndDetectsExpiry() {
        val json = JSONObject(
            """
            {"ret":0,"msgs":[
              {"from_user_id":"user-1","to_user_id":"bot-1","message_type":1,
               "context_token":"ctx","create_time_ms":1000,
               "item_list":[{"type":1,"text_item":{"text":"hi"}}]}
            ],"get_updates_buf":"cursor-2","longpolling_timeout_ms":35000}
            """.trimIndent(),
        )
        val result = WechatProtocol.parseUpdates(json, previousCursor = "cursor-1")
        assertEquals("cursor-2", result.nextCursor)
        assertEquals(1, result.messages.size)
        assertEquals("hi", result.messages[0].textContent)
        assertFalse(result.tokenExpired)

        // 服务端未下发新游标时保留旧游标，不回退
        val noCursor = WechatProtocol.parseUpdates(
            JSONObject("""{"ret":0,"msgs":[],"get_updates_buf":""}"""),
            previousCursor = "cursor-9",
        )
        assertEquals("cursor-9", noCursor.nextCursor)

        val expired = WechatProtocol.parseUpdates(
            JSONObject("""{"ret":0,"errcode":-14,"msgs":[]}"""),
            previousCursor = "cursor-1",
        )
        assertTrue(expired.tokenExpired)
    }

    @Test
    fun allowlistDefaultsToOwnerOnly() {
        val owner = message(from = "owner", type = 1)
        val stranger = message(from = "stranger", type = 1)
        val botEcho = message(from = "owner", type = 2)
        assertTrue(WechatProtocol.isAllowed(owner, ownerUserId = "owner", allowOthers = false))
        assertFalse(WechatProtocol.isAllowed(stranger, ownerUserId = "owner", allowOthers = false))
        assertTrue(WechatProtocol.isAllowed(stranger, ownerUserId = "owner", allowOthers = true))
        // Bot 自己发出的消息永不处理，避免回声循环
        assertFalse(WechatProtocol.isAllowed(botEcho, ownerUserId = "owner", allowOthers = true))
        assertFalse(WechatProtocol.isAllowed(owner, ownerUserId = "", allowOthers = false))
    }

    @Test
    fun dedupWindowEvictsOldest() {
        val window = WechatProtocol.DedupWindow(capacity = 3)
        assertTrue(window.markIfNew("a"))
        assertTrue(window.markIfNew("b"))
        assertFalse(window.markIfNew("a"))
        assertTrue(window.markIfNew("c"))
        assertTrue(window.markIfNew("d")) // 淘汰 a
        assertTrue(window.markIfNew("a")) // a 已被淘汰，视为新消息
        assertEquals(listOf("c", "d", "a"), window.snapshot())

        val restored = WechatProtocol.DedupWindow(capacity = 3)
        restored.restore(window.snapshot())
        assertFalse(restored.markIfNew("d"))
    }

    @Test
    fun dedupKeyPrefersServerId() {
        val withId = WechatProtocol.parseMessage(
            JSONObject(
                """{"from_user_id":"u","message_type":1,"create_time_ms":5,"message_id":"m-1",""" +
                    """"item_list":[{"type":1,"text_item":{"text":"x"}}]}""",
            ),
        )!!
        assertEquals("id:m-1", withId.dedupKey)
        val sameContent = message(from = "u", type = 1)
        assertEquals(sameContent.dedupKey, message(from = "u", type = 1).dedupKey)
    }

    @Test
    fun chunkTextSplitsOnBoundaries() {
        assertEquals(emptyList<String>(), WechatProtocol.chunkText("  "))
        assertEquals(listOf("short"), WechatProtocol.chunkText("short"))
        val long = "第一句。".repeat(200) + "\n" + "第二段".repeat(200)
        val chunks = WechatProtocol.chunkText(long, maxChars = 300)
        assertTrue(chunks.size > 1)
        assertTrue(chunks.all { it.length <= 300 && it.isNotBlank() })
        assertEquals(long.replace("\n", ""), chunks.joinToString("").replace("\n", ""))
    }

    @Test
    fun mediaItemsAreFlaggedAndVoiceTranscriptUsed() {
        val image = WechatProtocol.parseMessage(
            JSONObject(
                """{"from_user_id":"u","message_type":1,"item_list":[{"type":2,"image_item":{}}]}""",
            ),
        )!!
        assertTrue(image.hasMedia)
        assertEquals("", image.textContent)

        val voice = WechatProtocol.parseMessage(
            JSONObject(
                """{"from_user_id":"u","message_type":1,""" +
                    """"item_list":[{"type":3,"voice_item":{"text":"转写文本"}}]}""",
            ),
        )!!
        assertFalse(voice.hasMedia)
        assertEquals("转写文本", voice.textContent)
    }

    private fun message(from: String, type: Int): WechatProtocol.InboundMessage =
        WechatProtocol.InboundMessage(
            fromUserId = from,
            toUserId = "bot-1",
            messageType = type,
            contextToken = "ctx",
            createTimeMs = 1000L,
            items = listOf(WechatProtocol.MessageItem(type = 1, text = "hi")),
        )
}
