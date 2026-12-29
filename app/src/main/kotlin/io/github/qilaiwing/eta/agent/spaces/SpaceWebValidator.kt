package io.github.qilaiwing.eta.agent.spaces

import android.annotation.SuppressLint
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.webkit.ConsoleMessage
import android.webkit.JavascriptInterface
import android.webkit.JsPromptResult
import android.webkit.JsResult
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import io.github.qilaiwing.eta.data.model.SpaceStateCodec
import java.io.ByteArrayInputStream
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject

/** validate 的 DOM 摘要：快速识别白屏/空容器，不回传完整 DOM。 */
internal data class SpaceDomSummary(
    val title: String,
    /** 可见文本前 500 字（空白折叠）。 */
    val visibleText: String,
    val buttonCount: Int,
    val linkCount: Int,
    val inputCount: Int,
    /** #app 子元素数，无 #app 时为 -1。 */
    val appChildCount: Int,
    val bodyChildCount: Int,
)

/** validate 结构化报告，工具层可直接映射为工具返回。 */
internal data class SpaceValidationReport(
    /** 页面成功加载、无 JS 错误且未超时。 */
    val ok: Boolean,
    val timedOut: Boolean,
    /** 主框架加载错误描述，无则 null。 */
    val loadError: String?,
    /** window.onerror/unhandledrejection 收集到的运行时错误（已截断）。 */
    val jsErrors: List<String>,
    /** console 输出（level/message/source/line），含 console.error。 */
    val consoleMessages: List<SpaceConsoleEntry>,
    /** alert/confirm/prompt 被调用的记录（validate 中自动取消，不阻塞）。 */
    val jsDialogs: List<String>,
    val domSummary: SpaceDomSummary?,
    /** 页面在 validate 期间调用 setState/patchState 的最终状态（不落库）。 */
    val resultingStateJson: String,
)

/**
 * 空间自检：隐藏 WebView 加载候选 HTML（与正式空间相同的 CSP/沙箱设置），
 * 桥为 mock——state 只在内存里流转、宿主动作直接 resolve、弹窗自动取消，
 * 绝不污染真实空间数据；origin 用一次性 validate 子域名，localStorage
 * 与真实空间隔离。收集 JS 错误、console、DOM 摘要后超时/完成即销毁。
 *
 * 工具层调用签名：
 * `SpaceWebValidator.validate(context, html, stateJson, isDark, themeColors, timeoutMs)`
 * 截图未做（隐藏 WebView 未 attach，draw 需额外离屏渲染管线，列后续）。
 */
internal object SpaceWebValidator {
    private const val DEFAULT_TIMEOUT_MS = 5_000L
    private const val MAX_TIMEOUT_MS = 15_000L
    private const val SETTLE_MS = 800L
    private const val MAX_COLLECTED = 50

    val DEFAULT_THEME_COLORS = SpaceHtmlDocument.ThemeColors(
        background = "#FFFFFF",
        surface = "#F2F2F7",
        text = "#111111",
        muted = "#666666",
        accent = "#0A84FF",
        border = "#D1D1D6",
    )

    suspend fun validate(
        context: Context,
        html: String,
        stateJson: String = SpaceStateCodec.EMPTY_STATE,
        isDark: Boolean = false,
        themeColors: SpaceHtmlDocument.ThemeColors = DEFAULT_THEME_COLORS,
        timeoutMs: Long = DEFAULT_TIMEOUT_MS,
    ): SpaceValidationReport {
        val appContext = context.applicationContext
        val initialState = SpaceStateCodec.normalize(stateJson) ?: SpaceStateCodec.EMPTY_STATE
        val session = ValidateSession(initialState)
        val document = SpaceHtmlDocument.build(html, isDark, themeColors)
        // 一次性 origin：validate 不读写任何真实空间的 localStorage。
        val validateSpaceId = "validate-" + UUID.randomUUID().toString()
        val baseUrl = SpaceHtmlDocument.baseUrlFor(validateSpaceId)
        val budget = timeoutMs.coerceIn(1_000L, MAX_TIMEOUT_MS)

        var timedOut = false
        try {
            val finished = withTimeoutOrNull(budget) {
                withContext(Dispatchers.Main) {
                    session.start(appContext, document, baseUrl, validateSpaceId)
                }
                session.awaitPageFinished()
                // load 后留短暂稳定期，让初始化脚本/首帧渲染与异步错误浮现。
                delay(SETTLE_MS)
                withContext(Dispatchers.Main) { session.collectDomSummary() }
                true
            }
            timedOut = finished == null
        } finally {
            // 超时/调用方取消都必须销毁隐藏 WebView，避免泄漏与桥残留。
            withContext(NonCancellable + Dispatchers.Main) { session.destroy() }
        }
        return session.report(timedOut = timedOut)
    }

    private class ValidateSession(initialStateJson: String) {
        private val mainHandler = Handler(Looper.getMainLooper())
        private val destroyed = AtomicBoolean(false)
        private var webView: WebView? = null
        private var pageFinishedContinuation: kotlinx.coroutines.CancellableContinuation<Unit>? = null

        @Volatile
        private var stateJson: String = initialStateJson

        @Volatile
        private var loadError: String? = null

        @Volatile
        private var pageFinished: Boolean = false

        private val jsErrors = mutableListOf<String>()
        private val consoleMessages = mutableListOf<SpaceConsoleEntry>()
        private val jsDialogs = mutableListOf<String>()
        private var domSummary: SpaceDomSummary? = null

        suspend fun awaitPageFinished() {
            if (pageFinished || loadError != null) return
            suspendCancellableCoroutine { continuation ->
                // start() 与本函数之间 onPageFinished 可能已在主线程先到。
                if (pageFinished || loadError != null) {
                    continuation.resume(Unit)
                    return@suspendCancellableCoroutine
                }
                pageFinishedContinuation = continuation
                continuation.invokeOnCancellation { pageFinishedContinuation = null }
            }
        }

        private fun resumePageFinished() {
            pageFinished = true
            val continuation = pageFinishedContinuation
            pageFinishedContinuation = null
            if (continuation != null && continuation.isActive) continuation.resume(Unit)
        }

        @SuppressLint("SetJavaScriptEnabled")
        fun start(context: Context, document: String, baseUrl: String, validateSpaceId: String) {
            val view = WebView(context)
            webView = view
            view.settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                databaseEnabled = false
                allowFileAccess = false
                allowContentAccess = false
                @Suppress("DEPRECATION")
                allowFileAccessFromFileURLs = false
                @Suppress("DEPRECATION")
                allowUniversalAccessFromFileURLs = false
                blockNetworkLoads = true
                blockNetworkImage = true
                javaScriptCanOpenWindowsAutomatically = false
                setSupportMultipleWindows(false)
                mediaPlaybackRequiresUserGesture = true
                mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                setGeolocationEnabled(false)
                useWideViewPort = true
                loadWithOverviewMode = true
                cacheMode = WebSettings.LOAD_NO_CACHE
            }
            view.webViewClient = object : WebViewClient() {
                override fun shouldInterceptRequest(
                    view: WebView?,
                    request: WebResourceRequest?,
                ): WebResourceResponse = WebResourceResponse(
                    "text/plain",
                    "UTF-8",
                    ByteArrayInputStream(ByteArray(0)),
                )

                override fun shouldOverrideUrlLoading(
                    view: WebView?,
                    request: WebResourceRequest?,
                ): Boolean = true

                override fun onPageFinished(view: WebView?, url: String?) {
                    resumePageFinished()
                }

                override fun onReceivedError(
                    view: WebView?,
                    request: WebResourceRequest?,
                    error: WebResourceError?,
                ) {
                    if (request?.isForMainFrame == true) {
                        loadError = error?.description?.toString() ?: "load error"
                        resumePageFinished()
                    }
                }

                override fun onRenderProcessGone(
                    view: WebView?,
                    detail: RenderProcessGoneDetail?,
                ): Boolean {
                    loadError = "render process gone"
                    resumePageFinished()
                    return true
                }
            }
            view.webChromeClient = object : WebChromeClient() {
                override fun onConsoleMessage(consoleMessage: ConsoleMessage?): Boolean {
                    val message = consoleMessage ?: return true
                    synchronized(consoleMessages) {
                        if (consoleMessages.size < MAX_COLLECTED) {
                            consoleMessages += SpaceConsoleEntry(
                                spaceId = validateSpaceId,
                                timestampMs = System.currentTimeMillis(),
                                level = message.messageLevel().name.lowercase(),
                                message = message.message().take(2_000),
                                source = message.sourceId().orEmpty().take(300),
                                line = message.lineNumber(),
                            )
                        }
                    }
                    return true
                }

                override fun onJsAlert(
                    view: WebView?,
                    url: String?,
                    message: String?,
                    result: JsResult?,
                ): Boolean {
                    recordDialog("alert", message)
                    result?.confirm()
                    return true
                }

                override fun onJsConfirm(
                    view: WebView?,
                    url: String?,
                    message: String?,
                    result: JsResult?,
                ): Boolean {
                    recordDialog("confirm", message)
                    result?.cancel()
                    return true
                }

                override fun onJsPrompt(
                    view: WebView?,
                    url: String?,
                    message: String?,
                    defaultValue: String?,
                    result: JsPromptResult?,
                ): Boolean {
                    recordDialog("prompt", message)
                    result?.cancel()
                    return true
                }
            }
            view.addJavascriptInterface(MockBridge(), SpaceHtmlDocument.BRIDGE_NAME)
            // 未 attach 的 WebView 给一个手机尺寸布局，innerWidth/innerHeight
            // 与响应式断点才接近真机打开时的表现。
            view.measure(
                android.view.View.MeasureSpec.makeMeasureSpec(1080, android.view.View.MeasureSpec.EXACTLY),
                android.view.View.MeasureSpec.makeMeasureSpec(1920, android.view.View.MeasureSpec.EXACTLY),
            )
            view.layout(0, 0, 1080, 1920)
            view.loadDataWithBaseURL(baseUrl, document, "text/html", "UTF-8", null)
        }

        private fun recordDialog(kind: String, message: String?) {
            synchronized(jsDialogs) {
                if (jsDialogs.size < MAX_COLLECTED) {
                    jsDialogs += kind + ": " + message.orEmpty().take(200)
                }
            }
        }

        suspend fun collectDomSummary() {
            val view = webView ?: return
            if (destroyed.get()) return
            val script = """
                (function () {
                  var app = document.getElementById('app');
                  var text = (document.body ? document.body.innerText : '') || '';
                  return JSON.stringify({
                    title: document.title || '',
                    visibleText: text.replace(/\s+/g, ' ').trim().slice(0, 500),
                    buttonCount: document.querySelectorAll('button').length,
                    linkCount: document.querySelectorAll('a').length,
                    inputCount: document.querySelectorAll('input,textarea,select').length,
                    appChildCount: app ? app.children.length : -1,
                    bodyChildCount: document.body ? document.body.children.length : 0
                  });
                })()
            """.trimIndent()
            val raw = suspendCancellableCoroutine<String?> { continuation ->
                view.evaluateJavascript(script) { value ->
                    if (continuation.isActive) continuation.resume(value)
                }
            }
            // evaluateJavascript 回传的是 JSON 编码后的字符串字面量，需先解一层。
            val decoded = raw?.let {
                runCatching { JSONObject("{\"v\":$it}").optString("v") }.getOrNull()
            } ?: return
            val json = runCatching { JSONObject(decoded) }.getOrNull() ?: return
            domSummary = SpaceDomSummary(
                title = json.optString("title").take(200),
                visibleText = json.optString("visibleText").take(500),
                buttonCount = json.optInt("buttonCount"),
                linkCount = json.optInt("linkCount"),
                inputCount = json.optInt("inputCount"),
                appChildCount = json.optInt("appChildCount", -1),
                bodyChildCount = json.optInt("bodyChildCount"),
            )
        }

        fun destroy() {
            if (!destroyed.compareAndSet(false, true)) return
            resumePageFinished()
            val view = webView
            webView = null
            if (view != null) {
                view.stopLoading()
                view.removeJavascriptInterface(SpaceHtmlDocument.BRIDGE_NAME)
                view.webChromeClient = null
                view.webViewClient = WebViewClient()
                view.removeAllViews()
                view.destroy()
            }
        }

        fun report(timedOut: Boolean): SpaceValidationReport {
            val errors = synchronized(jsErrors) { jsErrors.toList() }
            return SpaceValidationReport(
                ok = !timedOut && loadError == null && errors.isEmpty(),
                timedOut = timedOut,
                loadError = loadError,
                jsErrors = errors,
                consoleMessages = synchronized(consoleMessages) { consoleMessages.toList() },
                jsDialogs = synchronized(jsDialogs) { jsDialogs.toList() },
                domSummary = domSummary,
                resultingStateJson = stateJson,
            )
        }

        /** Mock 桥：与正式桥同名同签名，state 只改内存、动作直接 resolve。 */
        private inner class MockBridge {
            @JavascriptInterface
            fun getStateJson(): String = stateJson

            @JavascriptInterface
            fun setStateJson(json: String?): Boolean {
                val normalized = SpaceStateCodec.normalize(json) ?: return false
                stateJson = normalized
                return true
            }

            @JavascriptInterface
            fun invokeAsync(requestId: String?, kind: String?, payloadJson: String?): Boolean {
                val id = requestId?.takeIf { it.isNotBlank() } ?: return false
                val payload = runCatching { JSONObject(payloadJson.orEmpty()) }.getOrNull()
                    ?: JSONObject()
                val result = JSONObject()
                when (kind) {
                    "set_state" -> {
                        val normalized = SpaceStateCodec.normalize(
                            payload.optJSONObject("state")?.toString(),
                        )
                        if (normalized == null) {
                            resolve(id, false, JSONObject().put("code", "STATE_INVALID"))
                            return true
                        }
                        stateJson = normalized
                        result.put("ok", true)
                            .put("revision", 0)
                            .put("state", JSONObject(normalized))
                    }
                    "patch_state" -> {
                        val patch = payload.optJSONObject("patch")
                        if (patch == null) {
                            resolve(id, false, JSONObject().put("code", "STATE_INVALID"))
                            return true
                        }
                        val merged = mergeSpaceStatePatch(JSONObject(stateJson), patch)
                        val normalized = SpaceStateCodec.normalize(merged.toString())
                        if (normalized == null) {
                            resolve(id, false, JSONObject().put("code", "STATE_INVALID"))
                            return true
                        }
                        stateJson = normalized
                        result.put("ok", true)
                            .put("revision", 0)
                            .put("state", JSONObject(normalized))
                    }
                    "call" -> {
                        // validate 不执行真实宿主动作（不弹 Toast/不外开链接）。
                        result.put("ok", true).put("mock", true)
                    }
                    else -> {
                        resolve(id, false, JSONObject().put("code", "UNKNOWN_KIND"))
                        return true
                    }
                }
                resolve(id, true, result)
                return true
            }

            @JavascriptInterface
            fun reportJsError(json: String?) {
                val parsed = runCatching { JSONObject(json.orEmpty()) }.getOrNull() ?: return
                val kind = parsed.optString("kind").take(32)
                val message = parsed.optString("message").take(1_000)
                val source = parsed.optString("source").take(300)
                val line = parsed.optInt("line")
                val location = if (source.isNotEmpty() && line > 0) " ($source:$line)" else ""
                synchronized(jsErrors) {
                    if (jsErrors.size < MAX_COLLECTED) {
                        jsErrors += (if (kind.isNotEmpty()) "$kind: " else "") + message + location
                    }
                }
            }

            private fun resolve(requestId: String, ok: Boolean, result: JSONObject) {
                mainHandler.post {
                    if (destroyed.get()) return@post
                    webView?.evaluateJavascript(
                        SpaceHtmlDocument.resolveScript(requestId, ok, result.toString()),
                        null,
                    )
                }
            }
        }
    }
}
