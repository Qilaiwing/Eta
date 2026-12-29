package io.github.qilaiwing.eta.ui.components.chat

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 上下文统计卡的纯几何/格式化契约：
 * - 圆环槽位本地 bounds 平移到窗口坐标作为捕获锚点，无效输入回落 null；
 * - 缩放原点落在圆环中心（卡片在圆环上方时 y 略大于 1），边缘夹取。
 */
class ChatStatsPopoverTest {

    @Test
    fun contextRingWindowAnchorTranslatesSlotBoundsToWindow() {
        val bar = IntRect(left = 0, top = 1800, right = 1080, bottom = 2100)
        val slot = Rect(left = 940f, top = 190f, right = 1064f, bottom = 314f)
        assertEquals(
            IntRect(left = 940, top = 1990, right = 1064, bottom = 2114),
            contextRingWindowAnchor(bar, slot),
        )
        assertNull(contextRingWindowAnchor(bar, null))
        assertNull(contextRingWindowAnchor(bar, Rect.Zero))
        assertNull(contextRingWindowAnchor(IntRect.Zero, slot))
    }

    @Test
    fun statsPopoverTransformOriginPointsAtRingCenter() {
        // 卡片居中于圆环上方且被右边缘夹取：原点 x 偏右、y 略大于 1（从圆环长出）。
        val anchor = IntRect(left = 940, top = 1990, right = 1064, bottom = 2114)
        val popupOffset = IntOffset(x = 1080 - 36 - 900, y = 1990 - 24 - 800)
        val origin = statsPopoverTransformOrigin(anchor, popupOffset, IntSize(width = 900, height = 800))
        assertEquals((1002f - popupOffset.x) / 900f, origin.pivotFractionX, 0.0001f)
        assertEquals((2052f - popupOffset.y) / 800f, origin.pivotFractionY, 0.0001f)
        // 尺寸未知时居中；极端几何夹取到安全范围。
        assertEquals(
            TransformOrigin.Center,
            statsPopoverTransformOrigin(anchor, popupOffset, IntSize.Zero),
        )
        val clamped = statsPopoverTransformOrigin(
            anchor = IntRect(left = -500, top = -900, right = -400, bottom = -800),
            popupOffset = IntOffset.Zero,
            popupSize = IntSize(width = 300, height = 200),
        )
        assertEquals(0f, clamped.pivotFractionX, 0.0001f)
        assertEquals(-0.5f, clamped.pivotFractionY, 0.0001f)
    }

}
