package io.github.qilaiwing.eta.agent.spaces

/**
 * 空间控制台日志环形缓冲：宿主 WebChromeClient.onConsoleMessage 与注入的
 * window.onerror/unhandledrejection 收集器统一写入这里，工具层（validate /
 * 调试读取）经 [SpaceConsoleLogs.snapshot] 读取，不必依赖 UI 层。
 *
 * 每空间保留最近 [MAX_ENTRIES_PER_SPACE] 条；空间数本身也有上限，超出时
 * 淘汰最久未写入的空间，避免长期运行无界增长。全部方法线程安全：
 * onConsoleMessage 在主线程、JS 桥回调在桥线程、工具读取在 IO 线程。
 */
internal data class SpaceConsoleEntry(
    val spaceId: String,
    val timestampMs: Long,
    /** console 级别小写名（log/info/warning/error/debug）或 js 错误的 "error"。 */
    val level: String,
    val message: String,
    /** 来源：console 的 sourceId，或 "window.onerror" / "unhandledrejection"。 */
    val source: String,
    val line: Int,
)

internal object SpaceConsoleLogs {
    const val MAX_ENTRIES_PER_SPACE = 200
    private const val MAX_SPACES = 50
    private const val MAX_MESSAGE_LENGTH = 2_000

    private val lock = Any()
    // LinkedHashMap 插入序即写入序：写入时先 remove 再 put 把空间移到队尾，
    // 淘汰时删队首即最久未写入者。
    private val buffers = LinkedHashMap<String, ArrayDeque<SpaceConsoleEntry>>()

    fun append(
        spaceId: String,
        level: String,
        message: String,
        source: String = "",
        line: Int = 0,
        timestampMs: Long = System.currentTimeMillis(),
    ) {
        if (spaceId.isBlank()) return
        val entry = SpaceConsoleEntry(
            spaceId = spaceId,
            timestampMs = timestampMs,
            level = level.lowercase().take(16).ifBlank { "log" },
            message = message.take(MAX_MESSAGE_LENGTH),
            source = source.take(300),
            line = line,
        )
        synchronized(lock) {
            val buffer = buffers.remove(spaceId) ?: ArrayDeque()
            buffer.addLast(entry)
            while (buffer.size > MAX_ENTRIES_PER_SPACE) buffer.removeFirst()
            buffers[spaceId] = buffer
            while (buffers.size > MAX_SPACES) {
                val eldest = buffers.keys.firstOrNull() ?: break
                buffers.remove(eldest)
            }
        }
    }

    /** 读取某空间最近 [limit] 条日志（时间升序）；无记录返回空列表。 */
    fun snapshot(spaceId: String, limit: Int = MAX_ENTRIES_PER_SPACE): List<SpaceConsoleEntry> {
        if (limit <= 0) return emptyList()
        synchronized(lock) {
            val buffer = buffers[spaceId] ?: return emptyList()
            return buffer.takeLast(limit.coerceAtMost(MAX_ENTRIES_PER_SPACE))
        }
    }

    fun clear(spaceId: String) {
        synchronized(lock) { buffers.remove(spaceId) }
    }
}
