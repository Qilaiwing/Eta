package io.github.qilaiwing.eta.agent.channel.wechat

import android.content.Context
import io.github.qilaiwing.eta.R
import io.github.qilaiwing.eta.core.AndroidAgentLogger
import io.github.qilaiwing.eta.core.safeLogType
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * 微信渠道宿主：登录后长轮询 getupdates，入站消息串行交给 Agent 并经 sendmessage 回复。
 *
 * 保活与耗电：长轮询本身是 35 秒一轮的挂起请求，空闲时几乎不耗电；真正的保活靠
 * [WechatForegroundService]（specialUse 前台服务 + 常驻通知），与本地 MCP 服务同一模式，
 * 不使用 WorkManager（其最小周期与延迟不适合消息渠道）。进程被杀后由开机/应用启动时
 * [ensureRunning] 按已保存开关恢复；FGS 启动被系统拒绝时退化为进程内轮询并在下次
 * 前台打开时重试拉起，状态经 [status] 暴露给 UI。
 *
 * 安全：默认只响应扫码账号本人（白名单见 [WechatProtocol.isAllowed]）；回复必须携带
 * 入站消息的 context_token，Bot 不能主动发起；token 失效（errcode -14）立即停用并提示重扫。
 */
internal object WechatChannelHost {

    enum class Status {
        /** 未登录或已停用。 */
        STOPPED,

        /** 长轮询运行中。 */
        RUNNING,

        /** 正在处理一条消息（Agent 运行中）。 */
        PROCESSING,

        /** 网络异常退避重试中。 */
        BACKOFF,

        /** token 失效，需重新扫码。 */
        TOKEN_EXPIRED,
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lifecycleMutex = Mutex()
    private val api = WechatApiClient()
    private val dedup = WechatProtocol.DedupWindow()

    @Volatile
    private var pollJob: Job? = null

    @Volatile
    private var appContext: Context? = null

    private val _status = MutableStateFlow(Status.STOPPED)
    val status: StateFlow<Status> = _status.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    /**
     * 按已保存状态决定是否启动：已登录 + 已启用 + token 未失效才运行。
     * 应用启动、开机恢复、UI 开关变化后调用；幂等。
     */
    fun ensureRunning(context: Context) {
        val app = context.applicationContext
        appContext = app
        WechatAccountStore.init(app)
        val state = WechatAccountStore.state.value
        if (state.loggedIn && state.enabled && !state.tokenExpired) {
            start(app)
        } else {
            stop(app, notifyServer = false)
            if (state.tokenExpired) _status.value = Status.TOKEN_EXPIRED
        }
    }

    fun start(context: Context) {
        val app = context.applicationContext
        appContext = app
        WechatAccountStore.init(app)
        scope.launch {
            lifecycleMutex.withLock {
                if (pollJob?.isActive == true) return@withLock
                dedup.restore(WechatAccountStore.seenMessageKeys())
                // 先拉前台服务保活；被拒不阻断轮询（进程存活期间仍可收消息）
                WechatForegroundService.start(app)
                pollJob = scope.launch { pollLoop(app) }
            }
        }
    }

    /** 停止轮询并通知服务端下线（[notifyServer] 为真且已登录时发 notifystop）。 */
    fun stop(context: Context, notifyServer: Boolean = true) {
        val app = context.applicationContext
        scope.launch {
            lifecycleMutex.withLock {
                val job = pollJob
                pollJob = null
                job?.cancel()
                _status.value = Status.STOPPED
                WechatForegroundService.stop(app)
                if (notifyServer) {
                    val state = WechatAccountStore.state.value
                    val token = WechatAccountStore.botToken()
                    if (state.loggedIn && token.isNotBlank()) {
                        runCatching { api.notifyStop(state.baseUrl, token) }
                            .onFailure { failure ->
                                if (failure is CancellationException) throw failure
                                AndroidAgentLogger.warn(
                                    "WeChat notifystop failed: type=${failure.safeLogType()}",
                                )
                            }
                    }
                }
            }
        }
    }

    /** UI 开关：持久化后启停。 */
    fun setEnabled(context: Context, enabled: Boolean) {
        val app = context.applicationContext
        WechatAccountStore.init(app)
        WechatAccountStore.setEnabled(enabled)
        if (enabled) start(app) else stop(app)
    }

    /** 退出登录：先停渠道再清凭据。 */
    fun logout(context: Context) {
        val app = context.applicationContext
        stop(app)
        scope.launch {
            lifecycleMutex.withLock {
                WechatAccountStore.clearLogin()
                _status.value = Status.STOPPED
                _lastError.value = null
            }
        }
    }

    private suspend fun pollLoop(context: Context) {
        val state = WechatAccountStore.state.value
        val token = WechatAccountStore.botToken()
        if (!state.loggedIn || token.isBlank()) {
            _status.value = Status.STOPPED
            return
        }
        runCatching { api.notifyStart(state.baseUrl, token) }
            .onFailure { failure ->
                if (failure is CancellationException) throw failure
                AndroidAgentLogger.warn(
                    "WeChat notifystart failed: type=${failure.safeLogType()}",
                )
            }
        var cursor = WechatAccountStore.cursor()
        var backoffMs = INITIAL_BACKOFF_MS
        _status.value = Status.RUNNING
        _lastError.value = null
        while (true) {
            val current = WechatAccountStore.state.value
            if (!current.enabled || !current.loggedIn) {
                _status.value = Status.STOPPED
                return
            }
            try {
                val pollStartedAtMs = System.currentTimeMillis()
                val result = api.getUpdates(current.baseUrl, token, cursor)
                if (result.tokenExpired) {
                    onTokenExpired(context)
                    return
                }
                if (result.ret != 0 || result.errcode != 0) {
                    throw WechatApiClient.WechatApiException(
                        "getupdates ret=${result.ret} errcode=${result.errcode}",
                    )
                }
                backoffMs = INITIAL_BACKOFF_MS
                _status.value = Status.RUNNING
                _lastError.value = null
                if (result.nextCursor != cursor) {
                    cursor = result.nextCursor
                    WechatAccountStore.saveCursor(cursor)
                }
                // 串行处理：保证同一会话多轮顺序，且 Agent 不并发抢占设备
                for (message in result.messages) {
                    handleMessage(context, current, token, message)
                }
                if (result.messages.isEmpty()) {
                    // 服务端快速空返回时补足最小间隔，避免忙循环唤醒 CPU/射频
                    val waitMs = EMPTY_POLL_MIN_INTERVAL_MS -
                        (System.currentTimeMillis() - pollStartedAtMs)
                    if (waitMs > 0) delay(waitMs)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Throwable) {
                AndroidAgentLogger.warn(
                    "WeChat getupdates failed: type=${failure.safeLogType()}",
                )
                _status.value = Status.BACKOFF
                _lastError.value = failure.message
                delay(backoffMs + (0..BACKOFF_JITTER_MS).random())
                backoffMs = (backoffMs * 2).coerceAtMost(MAX_BACKOFF_MS)
            }
        }
    }

    private fun onTokenExpired(context: Context) {
        WechatAccountStore.markTokenExpired()
        _status.value = Status.TOKEN_EXPIRED
        _lastError.value = context.getString(R.string.wechat_token_expired)
        WechatForegroundService.stop(context)
        AndroidAgentLogger.warn("WeChat bot token expired; channel disabled until re-login")
    }

    private suspend fun handleMessage(
        context: Context,
        state: WechatChannelState,
        token: String,
        message: WechatProtocol.InboundMessage,
    ) {
        if (!WechatProtocol.isAllowed(message, state.ilinkUserId, state.allowOthers)) {
            AndroidAgentLogger.debug { "WeChat message ignored by allowlist" }
            return
        }
        if (!dedup.markIfNew(message.dedupKey)) {
            AndroidAgentLogger.debug { "WeChat duplicate message ignored" }
            return
        }
        WechatAccountStore.saveSeenMessageKeys(dedup.snapshot())
        if (message.contextToken.isBlank()) {
            // 无 context_token 无法回复（协议要求原样回传），直接丢弃避免无谓消耗模型
            AndroidAgentLogger.warn("WeChat message without context_token ignored")
            return
        }
        val prompt = buildPrompt(context, message)
        if (prompt.isBlank()) return

        _status.value = Status.PROCESSING
        val typingTicket = runCatching {
            api.fetchTypingTicket(state.baseUrl, token, message.fromUserId, message.contextToken)
        }.getOrDefault("")
        if (typingTicket.isNotBlank()) {
            runCatching {
                api.sendTyping(state.baseUrl, token, message.fromUserId, typingTicket, typing = true)
            }
        }
        try {
            val outcome = WechatAgentRunner.run(context, message, prompt)
            val replyText = when (outcome) {
                is WechatAgentRunner.Outcome.Reply -> outcome.text
                is WechatAgentRunner.Outcome.Failure -> outcome.message
            }
            sendReply(context, state, token, message, replyText)
        } finally {
            if (typingTicket.isNotBlank()) {
                runCatching {
                    api.sendTyping(
                        state.baseUrl, token, message.fromUserId, typingTicket, typing = false,
                    )
                }
            }
            if (_status.value == Status.PROCESSING) _status.value = Status.RUNNING
        }
    }

    /**
     * 组装给 Agent 的提示文本。一期只做文本收发：图片/文件/视频/无转写语音
     * 以占位说明告知 Agent（媒体 CDN AES-128-ECB 下载留待二期），不假装已看到内容。
     */
    private fun buildPrompt(
        context: Context,
        message: WechatProtocol.InboundMessage,
    ): String {
        val parts = mutableListOf<String>()
        message.textContent.takeIf { it.isNotBlank() }?.let(parts::add)
        if (message.hasMedia) {
            parts += context.getString(R.string.wechat_media_placeholder)
        }
        return parts.joinToString("\n").trim()
    }

    private suspend fun sendReply(
        context: Context,
        state: WechatChannelState,
        token: String,
        message: WechatProtocol.InboundMessage,
        replyText: String,
    ) {
        val chunks = WechatProtocol.chunkText(replyText)
        for ((index, chunk) in chunks.withIndex()) {
            val response = runCatching {
                api.sendText(
                    baseUrl = state.baseUrl,
                    botToken = token,
                    toUserId = message.fromUserId,
                    contextToken = message.contextToken,
                    text = chunk,
                    clientId = "eta-${UUID.randomUUID()}",
                )
            }.getOrElse { failure ->
                if (failure is CancellationException) throw failure
                AndroidAgentLogger.warn(
                    "WeChat sendmessage failed: type=${failure.safeLogType()}",
                )
                _lastError.value = context.getString(R.string.wechat_send_failed)
                return
            }
            val errcode = WechatProtocol.errcodeOf(response)
            if (errcode == WechatProtocol.ERRCODE_TOKEN_EXPIRED) {
                onTokenExpired(context)
                return
            }
            if (errcode != 0) {
                AndroidAgentLogger.warn("WeChat sendmessage errcode=$errcode chunk=$index")
                _lastError.value = context.getString(R.string.wechat_send_failed)
                return
            }
        }
    }

    private const val INITIAL_BACKOFF_MS = 2_000L
    private const val MAX_BACKOFF_MS = 60_000L
    private const val EMPTY_POLL_MIN_INTERVAL_MS = 8_000L
    private const val BACKOFF_JITTER_MS = 1_000L
}
