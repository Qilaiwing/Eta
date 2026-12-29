package io.github.qilaiwing.eta.ui.components.chat

/**
 * 听写锚点写入器：把流式 preview（全量快照）与 final 校对文本写进输入草稿的固定锚点段，
 * 而不是只在胶囊上方展示。纯逻辑、无 Compose 依赖，便于单测；调用方把返回的
 * [SpeechAnchorEdit] 应用到 TextFieldState（replace + selection）。
 *
 * 生命周期：[begin] 捕获 anchor=选区起点、original=选中原文、lastWritten=""；
 * [applyPreview] 段替换写入、光标跟段尾；段被用户改动（与上次写入不一致）则 detached
 * 停写，之后 preview/final 都不再覆盖用户编辑；[applyFinal] 用校对后文本替换锚点段；
 * [rollback] 恢复 original 与原选区（取消/无 partial 错误）；[keepWritten] 保留已写
 * partial 并解除武装（有 partial 时出错）；[disarm] 直接解除（已发送/草稿被外部同步覆盖）。
 * 非流式引擎没有 partial：begin 后直接 applyFinal 替换原选区即可。
 */
internal class SpeechDictationAnchorWriter {
    /** 一次段替换指令：把 [replaceStart, replaceEnd) 换成 [replacement]，选区落到 [selectionStart, selectionEnd)。 */
    internal data class SpeechAnchorEdit(
        val replaceStart: Int,
        val replaceEnd: Int,
        val replacement: String,
        val selectionStart: Int,
        val selectionEnd: Int,
    )

    private var anchor: Int = 0
    private var original: String = ""
    private var originalSelectionStart: Int = 0
    private var originalSelectionEnd: Int = 0

    /** 上次写入锚点段的文本；begin 后为 ""，尚未写入时锚点段仍是 original。 */
    var lastWritten: String = ""
        private set

    /** 是否已把至少一次非空 preview 写进草稿。 */
    var hasWrittenPartial: Boolean = false
        private set

    /** 锚点段被用户改动后停写，不再覆盖。 */
    var detached: Boolean = false
        private set

    /** 是否处于一次听写会话中（begin 后、结算前）。 */
    var armed: Boolean = false
        private set

    fun begin(text: String, selectionStart: Int, selectionEnd: Int) {
        val start = selectionStart.coerceIn(0, text.length)
        val end = selectionEnd.coerceIn(start, text.length)
        anchor = start
        original = text.substring(start, end)
        originalSelectionStart = start
        originalSelectionEnd = end
        lastWritten = ""
        hasWrittenPartial = false
        detached = false
        armed = true
    }

    /**
     * 写入全量 preview 快照。空 preview 且尚未写入时是 no-op（非流式引擎/连接阶段
     * 不应先删掉选中原文）；已写入后空快照表示识别清空，段随之清空。
     */
    fun applyPreview(currentText: String, preview: String): SpeechAnchorEdit? {
        if (!armed || detached) return null
        if (preview.isEmpty() && !hasWrittenPartial) return null
        if (!segmentIntact(currentText)) {
            detached = true
            return null
        }
        if (preview == lastWritten && hasWrittenPartial) return null
        val edit = segmentEdit(replacement = preview)
        lastWritten = preview
        if (preview.isNotEmpty()) hasWrittenPartial = true
        return edit
    }

    /** final（校对后）文本替换锚点段并解除武装；detached 时不覆盖用户编辑，返回 null。 */
    fun applyFinal(currentText: String, finalText: String): SpeechAnchorEdit? {
        if (!armed) return null
        armed = false
        if (detached) return null
        if (!segmentIntact(currentText)) {
            detached = true
            return null
        }
        val edit = segmentEdit(replacement = finalText)
        lastWritten = finalText
        return edit
    }

    /** 取消回滚：锚点段恢复 original、选区恢复听写开始时的选区，并解除武装。 */
    fun rollback(currentText: String): SpeechAnchorEdit? {
        if (!armed) return null
        armed = false
        if (detached) return null
        if (!segmentIntact(currentText)) {
            detached = true
            return null
        }
        return SpeechAnchorEdit(
            replaceStart = anchor,
            replaceEnd = anchor + segmentLength(),
            replacement = original,
            selectionStart = originalSelectionStart,
            selectionEnd = originalSelectionEnd,
        )
    }

    /** 保留已写入的 partial（出错但已有文字）：只解除武装，不改草稿。 */
    fun keepWritten() {
        armed = false
    }

    /** 直接解除武装（草稿已发送或被外部同步覆盖，锚点失效）。 */
    fun disarm() {
        armed = false
    }

    private fun segmentLength(): Int = if (hasWrittenPartial) lastWritten.length else original.length

    private fun segmentText(): String = if (hasWrittenPartial) lastWritten else original

    private fun segmentIntact(currentText: String): Boolean {
        val end = anchor + segmentLength()
        if (anchor < 0 || end > currentText.length) return false
        return currentText.substring(anchor, end) == segmentText()
    }

    private fun segmentEdit(replacement: String): SpeechAnchorEdit = SpeechAnchorEdit(
        replaceStart = anchor,
        replaceEnd = anchor + segmentLength(),
        replacement = replacement,
        selectionStart = anchor + replacement.length,
        selectionEnd = anchor + replacement.length,
    )
}
