package io.github.qilaiwing.eta.ui.components.chat

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SpeechDictationAnchorWriterTest {
    private fun apply(
        text: String,
        edit: SpeechDictationAnchorWriter.SpeechAnchorEdit?,
    ): Pair<String, IntRange> {
        if (edit == null) return text to IntRange.EMPTY
        val next = text.replaceRange(edit.replaceStart, edit.replaceEnd, edit.replacement)
        return next to (edit.selectionStart..edit.selectionEnd)
    }

    @Test
    fun partialSnapshotsReplaceAnchorSegmentAndCursorFollowsTail() {
        val writer = SpeechDictationAnchorWriter()
        var text = "前缀后缀"
        writer.begin(text, selectionStart = 2, selectionEnd = 2)
        assertEquals("", writer.lastWritten)

        var result = apply(text, writer.applyPreview(text, "你好"))
        text = result.first
        assertEquals("前缀你好后缀", text)
        assertEquals(4..4, result.second)
        assertTrue(writer.hasWrittenPartial)

        // 全量快照段替换：变长、变短都只动锚点段。
        result = apply(text, writer.applyPreview(text, "你好世界"))
        text = result.first
        assertEquals("前缀你好世界后缀", text)
        assertEquals(6..6, result.second)
        result = apply(text, writer.applyPreview(text, "你好"))
        text = result.first
        assertEquals("前缀你好后缀", text)
        assertEquals(4..4, result.second)

        // 相同快照不重复写入。
        assertNull(writer.applyPreview(text, "你好"))
    }

    @Test
    fun finalReplacesAnchorSegmentWithRefinedText() {
        val writer = SpeechDictationAnchorWriter()
        var text = ""
        writer.begin(text, selectionStart = 0, selectionEnd = 0)
        text = apply(text, writer.applyPreview(text, "配森代码")).first
        val result = apply(text, writer.applyFinal(text, "Python 代码"))
        assertEquals("Python 代码", result.first)
        assertEquals(9..9, result.second)
        assertFalse(writer.armed)
    }

    @Test
    fun cancelRollsBackOriginalTextAndSelection() {
        val writer = SpeechDictationAnchorWriter()
        var text = "把旧词换掉"
        writer.begin(text, selectionStart = 1, selectionEnd = 3)
        text = apply(text, writer.applyPreview(text, "新词组")).first
        assertEquals("把新词组换掉", text)

        val result = apply(text, writer.rollback(text))
        assertEquals("把旧词换掉", result.first)
        assertEquals(1..3, result.second)
        assertFalse(writer.armed)
    }

    @Test
    fun cancelBeforeAnyPartialRestoresSelectionOnly() {
        val writer = SpeechDictationAnchorWriter()
        val text = "已有草稿"
        writer.begin(text, selectionStart = 2, selectionEnd = 4)
        // 连接阶段空 preview 不应删掉选中原文。
        assertNull(writer.applyPreview(text, ""))
        assertFalse(writer.hasWrittenPartial)
        val result = apply(text, writer.rollback(text))
        assertEquals(text, result.first)
        assertEquals(2..4, result.second)
    }

    @Test
    fun userEditInsideSegmentDetachesAndStopsWriting() {
        val writer = SpeechDictationAnchorWriter()
        var text = ""
        writer.begin(text, selectionStart = 0, selectionEnd = 0)
        text = apply(text, writer.applyPreview(text, "识别文字")).first
        // 用户改动锚点段后，后续 preview 与 final 都不再覆盖。
        text = "识别文案"
        assertNull(writer.applyPreview(text, "识别文字继续"))
        assertTrue(writer.detached)
        assertNull(writer.applyFinal(text, "识别文字继续说完"))
        assertFalse(writer.armed)
    }

    @Test
    fun nonStreamingWithoutPartialFinalReplacesSelection() {
        val writer = SpeechDictationAnchorWriter()
        val text = "前选中后"
        writer.begin(text, selectionStart = 1, selectionEnd = 3)
        // 文件识别没有 partial：begin 后直接 final。
        val result = apply(text, writer.applyFinal(text, "识别结果"))
        assertEquals("前识别结果后", result.first)
        assertEquals(5..5, result.second)
    }

    @Test
    fun clearedSnapshotEmptiesSegmentAndRollbackStillRestores() {
        val writer = SpeechDictationAnchorWriter()
        var text = "原句"
        writer.begin(text, selectionStart = 0, selectionEnd = 2)
        text = apply(text, writer.applyPreview(text, "临时")).first
        text = apply(text, writer.applyPreview(text, "")).first
        assertEquals("", text)
        val result = apply(text, writer.rollback(text))
        assertEquals("原句", result.first)
        assertEquals(0..2, result.second)
    }

    @Test
    fun keepWrittenAndDisarmReleaseWithoutEditing() {
        val writer = SpeechDictationAnchorWriter()
        var text = ""
        writer.begin(text, selectionStart = 0, selectionEnd = 0)
        text = apply(text, writer.applyPreview(text, "保留这段")).first
        writer.keepWritten()
        assertFalse(writer.armed)
        assertNull(writer.rollback(text))

        writer.begin(text, selectionStart = 4, selectionEnd = 4)
        writer.disarm()
        assertFalse(writer.armed)
        assertNull(writer.applyPreview(text, "不应写入"))
    }
}
