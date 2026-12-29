package io.github.qilaiwing.eta.agent.channel.wechat

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class QrCodeEncoderTest {

    @Test
    fun encodesShortUrlAsVersion1() {
        val matrix = QrCodeEncoder.encode("https://example.com/a")
        assertNotNull(matrix)
        // 版本 1 边长 21；该 URL 22 字节超出 V1-M 容量(14) 与 V2-M(26)? 22<=26 应为版本 2 边长 25
        assertEquals(25, matrix!!.size)
    }

    @Test
    fun finderPatternsAndTimingAreCorrect() {
        val matrix = QrCodeEncoder.encode("HELLO")!!
        assertEquals(21, matrix.size)
        // 左上定位图形：外圈深、内圈浅、中心 3x3 深
        assertTrue(matrix.isDark(0, 0))
        assertTrue(matrix.isDark(6, 0))
        assertTrue(matrix.isDark(0, 6))
        assertFalse(matrix.isDark(1, 1))
        assertTrue(matrix.isDark(3, 3))
        assertFalse(matrix.isDark(7, 0)) // 分隔区
        assertFalse(matrix.isDark(0, 7))
        // 右上 / 左下定位图形
        assertTrue(matrix.isDark(20, 0))
        assertTrue(matrix.isDark(0, 20))
        // 定时图形交替
        assertTrue(matrix.isDark(8, 6))
        assertFalse(matrix.isDark(9, 6))
        assertTrue(matrix.isDark(10, 6))
        // 暗模块
        assertTrue(matrix.isDark(8, 21 - 8))
    }

    @Test
    fun formatInfoDecodesToLevelM() {
        val matrix = QrCodeEncoder.encode("https://ilinkai.weixin.qq.com/qr/abc")!!
        // 读取第一份格式信息（环绕左上定位图形），还原 15 位
        var bits = 0
        for (i in 0..5) if (matrix.isDark(i, 8)) bits = bits or (1 shl i)
        if (matrix.isDark(7, 8)) bits = bits or (1 shl 6)
        if (matrix.isDark(8, 8)) bits = bits or (1 shl 7)
        if (matrix.isDark(8, 7)) bits = bits or (1 shl 8)
        for (i in 9..14) if (matrix.isDark(8, 14 - i)) bits = bits or (1 shl i)
        val unmasked = bits xor 0x5412
        val data = unmasked ushr 10
        // 高 2 位为纠错等级指示：M = 00；低 3 位为掩码号
        assertEquals(0, data ushr 3)
        // BCH 校验：15 位除以生成多项式 0x537 余数为 0
        var remainder = unmasked
        for (i in 14 downTo 10) {
            if ((remainder ushr i) and 1 != 0) {
                remainder = remainder xor (0x537 shl (i - 10))
            }
        }
        assertEquals(0, remainder)
    }

    @Test
    fun longUrlUsesHigherVersionAndOverflowReturnsNull() {
        val medium = QrCodeEncoder.encode("https://example.com/" + "a".repeat(120))
        assertNotNull(medium)
        assertTrue(medium!!.size > 25)
        assertNull(QrCodeEncoder.encode(""))
        assertNull(QrCodeEncoder.encode("a".repeat(300)))
    }

    @Test
    fun encodingIsDeterministic() {
        val a = QrCodeEncoder.encode("https://example.com/login?token=xyz")!!
        val b = QrCodeEncoder.encode("https://example.com/login?token=xyz")!!
        assertEquals(a.size, b.size)
        for (y in 0 until a.size) {
            for (x in 0 until a.size) {
                assertEquals(a.isDark(x, y), b.isDark(x, y))
            }
        }
    }
}
