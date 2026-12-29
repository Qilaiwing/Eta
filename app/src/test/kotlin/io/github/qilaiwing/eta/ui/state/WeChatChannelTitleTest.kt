package io.github.qilaiwing.eta.ui.state

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WeChatChannelTitleTest {

    @Test
    fun legacySuffixedTitlesNormalizeToPlainWeChat() {
        assertEquals("WeChat", normalizedWeChatChannelTitle("archive-wechat-a", "WeChat · 1234"))
        assertEquals("WeChat", normalizedWeChatChannelTitle("archive-wechat-a", "微信 · 1234"))
    }

    @Test
    fun plainWeChatTitleIsStillRecognizedAsChannel() {
        // 新会话标题纯 WeChat，本身即渠道标记，否则分组识别会丢失。
        assertEquals("WeChat", normalizedWeChatChannelTitle("archive-wechat-a", "WeChat"))
        assertEquals("WeChat", normalizedWeChatChannelTitle("archive-wechat-a", "微信"))
    }

    @Test
    fun nonChannelTitlesAreUntouched() {
        assertNull(normalizedWeChatChannelTitle("conv-1", "WeChat"))
        assertNull(normalizedWeChatChannelTitle("archive-wechat-a", "WeChatXYZ"))
        assertNull(normalizedWeChatChannelTitle("archive-wechat-a", "普通标题"))
        assertNull(normalizedWeChatChannelTitle("archive-wechat-a", ""))
    }
}
