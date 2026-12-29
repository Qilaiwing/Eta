package io.github.qilaiwing.eta.ui.screens.spaces

import android.annotation.SuppressLint
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.Message
import android.view.HapticFeedbackConstants
import android.view.View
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
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.itos.coui.button.CouiButtonStyle
import com.itos.coui.dialog.CouiDialogAction
import com.itos.coui.textfield.TextField
import io.github.qilaiwing.eta.R
import io.github.qilaiwing.eta.agent.spaces.SpaceConsoleLogs
import io.github.qilaiwing.eta.agent.spaces.SpaceHtmlDocument
import io.github.qilaiwing.eta.agent.spaces.mergeSpaceStatePatch
import io.github.qilaiwing.eta.data.model.Space
import io.github.qilaiwing.eta.data.model.SpaceStateCodec
import io.github.qilaiwing.eta.data.repository.SpaceRepository
import io.github.qilaiwing.eta.data.repository.SpaceRevisionConflictException
import io.github.qilaiwing.eta.ui.coui.EtaConfirmDialog
import io.github.qilaiwing.eta.ui.coui.EtaDialog
import io.github.qilaiwing.eta.ui.coui.EtaDivider
import io.github.qilaiwing.eta.ui.coui.EtaText
import io.github.qilaiwing.eta.ui.coui.EtaTheme
import java.io.ByteArrayInputStream
import java.security.MessageDigest
import java.util.Collections
import java.util.Locale
import java.util.WeakHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * 空间 WebView 宿主：沙箱设置、JS 桥、导航拦截、原生弹窗、宿主动作与
 * 状态/主题热推送都在这里收口，[SpaceDetailScreen] 只管顶栏与菜单。
 *
 * 沙箱策略（与 SpaceHtmlDocument 的 CSP 双重收口，不放松）：
 * - 网络：blockNetworkLoads + shouldInterceptRequest 拦截一切子资源请求，
 *   页面只能用内联脚本/样式与 data: 资源；主框架内部 origin 请求回当前
 *   文档（location.reload 可用），外部主框架导航一律拦截、确认后交外部
 *   浏览器，绝不让 WebView 自己跳走变白屏；
 * - Origin：baseUrl 为每空间子域名 https://<label>.eta.space.local/，
 *   DOM storage 按空间隔离（同 host 不同路径不隔离 origin）；
 * - 文件：allowFileAccess 与跨源文件访问全关；地理位置/数据库关；
 *   多窗口仅为捕获 target=_blank（哑 WebView 只取 URL 后即销毁）；
 * - JS 桥：getState/setState 同步版 + invokeAsync 异步通道
 *   （setStateAsync/patchState/EtaSpace.call 白名单动作），参数长度校验、
 *   per-space 分动作限流、未知动作拒绝；http_request 不开放。
 *
 * 状态单一事实源为数据层 [SpaceRepository.observe] 的 StateFlow
 * （详情页与宿主共用同 id 单实例）：桥 getState 读 StateFlow value
 * （本页未落库写入优先，保证 setState 后同步读回不回退），revision
 * 为数据层真实 revision（文档注入初值 + state 推送/异步结果更新）。
 * 外部 state 变化以 etaspace:state 事件推送不重载，html 变化才重载；
 * 本页写入的 StateFlow 回声按写入值队列抑制。setState/patchState/
 * setStateAsync 全部走 Repository 的只更 state 列路径
 * （NonCancellable），经应用级 Scope 串行队列执行，页面退出不丢
 * 最后一笔；expectedRevision 以真实 revision 做乐观锁，冲突回
 * REVISION_CONFLICT 并附最新 state/revision。
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
internal fun SpaceWebView(
    space: Space,
    spaceFlow: StateFlow<Space?>,
    onOpenChat: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val isDark = EtaTheme.isDark
    val colors = EtaTheme.colors
    val themeColors = remember(colors) {
        SpaceHtmlDocument.ThemeColors(
            background = colors.surface.toCssHex(),
            surface = colors.surfaceVariant.toCssHex(),
            text = colors.onSurface.toCssHex(),
            muted = colors.onSurfaceVariantSummary.toCssHex(),
            accent = colors.primary.toCssHex(),
            border = colors.outline.toCssHex(),
        )
    }
    val controller = remember(space.id) {
        SpaceHostController(
            spaceId = space.id,
            appContext = context.applicationContext,
            spaceFlow = spaceFlow,
            initialSpace = space,
        )
    }
    val generationState = remember(space.id) { mutableStateOf(0) }
    val generation = generationState.value

    SideEffect {
        controller.onOpenChat = onOpenChat
        controller.hostContext = context
        controller.onRequestRecreate = {
            controller.loadedHtmlHash.set(null)
            controller.loadError = null
            generationState.value += 1
            Toast.makeText(
                context,
                resources.getString(R.string.space_webview_restarted),
                Toast.LENGTH_SHORT,
            ).show()
        }
    }
    DisposableEffect(space.id) {
        onDispose { controller.dispose() }
    }

    // StateFlow 每次发射都交给宿主对账：外部改 state 推送事件不重载，
    // 本页写入回声被抑制，真实 revision 在此同步（html 重载见下方 hash）。
    LaunchedEffect(space) {
        controller.onExternalSpace(space)
    }
    // 主题热更新：只推 CSS 变量 + etaspace:theme，不重载丢现场。
    val pageReady = controller.pageReady
    LaunchedEffect(isDark, themeColors, pageReady, generation) {
        if (pageReady) controller.pushTheme(isDark, themeColors)
    }

    // 文档只随 html 内容（hash）重组装/重载；主题与 state 变化走推送。
    val htmlHash = remember(space.html) { sha256Hex(space.html) }
    // initialRevision 只在文档（重）组装时捕获当刻真实 revision 注入页面；
    // 之后 revision 变化走 state 推送/异步结果，不因 revision 本身重载。
    val document = remember(space.id, htmlHash) {
        SpaceHtmlDocument.build(
            space.html,
            isDark,
            themeColors,
            initialRevision = space.revision,
        )
    }
    SideEffect { controller.currentDocument.set(document) }

    Box(modifier = modifier) {
        key(space.id, generation) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { factoryContext -> controller.createWebView(factoryContext) },
                update = { view ->
                    view.setBackgroundColor(colors.surface.toArgb())
                    if (controller.loadedHtmlHash.get() != htmlHash) {
                        controller.loadedHtmlHash.set(htmlHash)
                        controller.currentDocument.set(document)
                        controller.pageReady = false
                        controller.cancelAllDialogs()
                        view.loadDataWithBaseURL(
                            SpaceHtmlDocument.baseUrlFor(space.id),
                            document,
                            "text/html",
                            "UTF-8",
                            null,
                        )
                    }
                },
                onRelease = { view -> controller.destroyView(view) },
            )
        }
        val loadError = controller.loadError
        if (loadError != null) {
            SpaceLoadErrorOverlay(
                message = loadError,
                onRetry = {
                    controller.loadError = null
                    controller.loadedHtmlHash.set(null)
                    generationState.value += 1
                },
                modifier = Modifier.fillMaxSize(),
            )
        }
    }

    SpaceHostDialogs(controller = controller, spaceTitle = space.title)
}

@Composable
private fun SpaceLoadErrorOverlay(
    message: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier.background(EtaTheme.colors.surface),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            EtaText(
                text = stringResource(R.string.space_load_error),
                style = EtaTheme.textStyles.headline1,
                color = EtaTheme.colors.onSurface,
                maxLines = 2,
            )
            BasicText(
                text = message,
                style = EtaTheme.textStyles.body2.copy(
                    color = EtaTheme.colors.onSurfaceVariantSummary,
                    textAlign = TextAlign.Center,
                ),
                maxLines = 3,
                modifier = Modifier.padding(top = 8.dp),
            )
            Box(
                modifier = Modifier
                    .padding(top = 20.dp)
                    .background(EtaTheme.colors.primary)
                    .clickable(onClick = onRetry)
                    .padding(horizontal = 20.dp, vertical = 10.dp),
            ) {
                EtaText(
                    text = stringResource(R.string.space_retry),
                    style = EtaTheme.textStyles.button,
                    color = EtaTheme.colors.surface,
                    maxLines = 1,
                )
            }
        }
    }
}

/** 宿主弹窗队列 UI：一次只展示队首，JS 弹窗/外链确认共用一条队列。 */
@Composable
private fun SpaceHostDialogs(controller: SpaceHostController, spaceTitle: String) {
    val dialog = controller.dialogs.firstOrNull()
    when (dialog) {
        is SpaceHostDialog.JsAlert -> EtaDialog(
            visible = true,
            title = spaceTitle,
            message = dialog.message,
            onDismissRequest = { controller.completeDialog(dialog, confirmed = true) },
            confirmAction = CouiDialogAction(
                text = stringResource(android.R.string.ok),
                onClick = { controller.completeDialog(dialog, confirmed = true) },
            ),
        )
        is SpaceHostDialog.JsConfirm -> EtaConfirmDialog(
            visible = true,
            title = spaceTitle,
            message = dialog.message,
            confirmText = stringResource(android.R.string.ok),
            cancelText = stringResource(R.string.action_cancel),
            onConfirm = { controller.completeDialog(dialog, confirmed = true) },
            onDismissRequest = { controller.completeDialog(dialog, confirmed = false) },
        )
        is SpaceHostDialog.JsPrompt -> {
            val inputState = remember(dialog.id) { TextFieldState(dialog.defaultValue) }
            EtaDialog(
                visible = true,
                title = spaceTitle,
                message = dialog.message.takeIf { it.isNotBlank() },
                onDismissRequest = { controller.completeDialog(dialog, confirmed = false) },
                confirmAction = CouiDialogAction(
                    text = stringResource(android.R.string.ok),
                    style = CouiButtonStyle.Primary,
                    onClick = {
                        controller.completeDialog(
                            dialog,
                            confirmed = true,
                            promptValue = inputState.text.toString(),
                        )
                    },
                ),
                dismissAction = CouiDialogAction(
                    text = stringResource(R.string.action_cancel),
                    onClick = { controller.completeDialog(dialog, confirmed = false) },
                ),
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    TextField(
                        state = inputState,
                        minLines = 1,
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    EtaDivider()
                }
            }
        }
        is SpaceHostDialog.ExternalUrl -> EtaConfirmDialog(
            visible = true,
            title = stringResource(R.string.space_external_link_title),
            message = stringResource(
                R.string.space_external_link_message,
                dialog.url.take(300),
            ),
            confirmText = stringResource(R.string.space_external_link_open),
            cancelText = stringResource(R.string.action_cancel),
            onConfirm = { controller.completeDialog(dialog, confirmed = true) },
            onDismissRequest = { controller.completeDialog(dialog, confirmed = false) },
        )
        null -> Unit
    }
}

private sealed interface SpaceHostDialog {
    val id: Long
    val completed: AtomicBoolean

    class JsAlert(
        override val id: Long,
        val message: String,
        val result: JsResult,
    ) : SpaceHostDialog {
        override val completed = AtomicBoolean(false)
    }

    class JsConfirm(
        override val id: Long,
        val message: String,
        val result: JsResult,
    ) : SpaceHostDialog {
        override val completed = AtomicBoolean(false)
    }

    class JsPrompt(
        override val id: Long,
        val message: String,
        val defaultValue: String,
        val result: JsPromptResult,
    ) : SpaceHostDialog {
        override val completed = AtomicBoolean(false)
    }

    class ExternalUrl(
        override val id: Long,
        val url: String,
        val onResult: (Boolean, String?) -> Unit,
    ) : SpaceHostDialog {
        override val completed = AtomicBoolean(false)
    }
}

private class SpaceHostController(
    private val spaceId: String,
    private val appContext: Context,
    private val spaceFlow: StateFlow<Space?>,
    initialSpace: Space,
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val stateLock = Any()

    /** 数据层真实 revision：StateFlow 发射与本页异步写入确认后更新。 */
    private val knownRevision = AtomicLong(initialSpace.revision)

    /** 页面当前已知 state（初值/外部推送/本页乐观写入），stateLock 保护。 */
    private var deliveredStateJson: String =
        SpaceStateCodec.normalize(initialSpace.stateJson) ?: SpaceStateCodec.EMPTY_STATE

    /** 本页最新未确认写入（getState 同步读回优先于 StateFlow 旧值）。 */
    private val pendingState = AtomicReference<String?>(null)

    /** 本页已投递写入值队列（stateLock 保护）：StateFlow 回声按值匹配抑制。 */
    private val ownWrites = ArrayDeque<String>()

    private val destroyed = AtomicBoolean(false)
    private val writeDispatcher = Dispatchers.IO.limitedParallelism(1)
    private val pendingRequests = AtomicInteger(0)
    private val dialogSeq = AtomicLong(0L)
    private val rateWindows = HashMap<String, ArrayDeque<Long>>()
    private val destroyedViews: MutableSet<WebView> =
        Collections.synchronizedSet(Collections.newSetFromMap(WeakHashMap()))
    private val renderGoneViews: MutableSet<WebView> =
        Collections.synchronizedSet(Collections.newSetFromMap(WeakHashMap()))

    val dialogs: SnapshotStateList<SpaceHostDialog> = mutableStateListOf()
    var pageReady by mutableStateOf(false)
    var loadError by mutableStateOf<String?>(null)
    val loadedHtmlHash = AtomicReference<String?>(null)
    val currentDocument = AtomicReference<String?>(null)

    @Volatile
    var hostContext: Context = appContext

    @Volatile
    var onOpenChat: (String) -> Unit = {}

    @Volatile
    var onRequestRecreate: () -> Unit = {}

    @Volatile
    private var webViewRef: WebView? = null

    @Volatile
    private var pendingPush: PendingPush? = null

    @Volatile
    private var lastToast: Toast? = null

    // ---- WebView 生命周期 ----

    @SuppressLint("SetJavaScriptEnabled")
    fun createWebView(context: Context): WebView {
        val view = WebView(context)
        view.overScrollMode = View.OVER_SCROLL_NEVER
        view.settings.apply {
            javaScriptEnabled = true
            // 每空间子域名 origin 隔离下才开 DOM storage；WebSQL 数据库仍关。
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
            loadsImagesAutomatically = true
            builtInZoomControls = false
            displayZoomControls = false
            setSupportZoom(false)
            javaScriptCanOpenWindowsAutomatically = false
            // 仅为捕获 target=_blank 的 URL 走确认流程，哑窗口不展示即销毁。
            setSupportMultipleWindows(true)
            mediaPlaybackRequiresUserGesture = true
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            setGeolocationEnabled(false)
            useWideViewPort = true
            loadWithOverviewMode = true
            cacheMode = WebSettings.LOAD_NO_CACHE
        }
        view.webViewClient = SpaceWebViewClient()
        view.webChromeClient = SpaceWebChromeClient()
        view.addJavascriptInterface(SpaceBridge(), SpaceHtmlDocument.BRIDGE_NAME)
        webViewRef = view
        return view
    }

    fun destroyView(view: WebView) {
        if (!destroyedViews.add(view)) return
        if (webViewRef === view) webViewRef = null
        val renderGone = renderGoneViews.contains(view)
        runCatching { view.stopLoading() }
        runCatching { view.removeJavascriptInterface(SpaceHtmlDocument.BRIDGE_NAME) }
        view.webChromeClient = null
        if (!renderGone) runCatching { view.loadUrl("about:blank") }
        runCatching { view.removeAllViews() }
        runCatching { view.destroy() }
    }

    /**
     * 离开页面：拆桥与弹窗。未落库 state 已在应用级 Scope 串行队列中
     * （NonCancellable），不随组合销毁取消，无需在此 flush 重写一遍
     * （重写会多 bump 一次 revision，制造无谓的乐观锁冲突）。
     */
    fun dispose() {
        if (!destroyed.compareAndSet(false, true)) return
        cancelAllDialogs()
        webViewRef?.let { destroyView(it) }
    }

    // ---- 状态通道 ----

    /**
     * StateFlow 发射对账（详情页 LaunchedEffect 驱动）：
     * - 真实 revision 在此同步（只进不退，防旧发射覆盖）；
     * - 命中本页写入队列即回声：清队列与 pending，不推送；
     * - state 值未变（如重命名只 bump revision）：只同步 revision，
     *   不派发 etaspace:state 打扰页面现场；
     * - 本页写入在途时外部值先不推：本页写入后落库将覆盖它，
     *   推了反而让页面与 DB 不一致；本页写入失败时再推最新值对账；
     * - 其余外部 state 变化推送 etaspace:state，不重载文档。
     */
    fun onExternalSpace(space: Space) {
        if (destroyed.get()) return
        val normalized = SpaceStateCodec.normalize(space.stateJson)
            ?: SpaceStateCodec.EMPTY_STATE
        var push: PendingPush? = null
        synchronized(stateLock) {
            if (space.revision < knownRevision.get()) return
            knownRevision.set(space.revision)
            val ownIndex = ownWrites.indexOf(normalized)
            when {
                ownIndex >= 0 -> {
                    repeat(ownIndex + 1) { ownWrites.removeFirst() }
                    deliveredStateJson = normalized
                    if (pendingState.get() == normalized) pendingState.set(null)
                }
                normalized == deliveredStateJson -> Unit
                pendingState.get() != null -> Unit
                else -> {
                    deliveredStateJson = normalized
                    push = PendingPush(normalized, space.revision, origin = "host")
                }
            }
        }
        push?.let { deliverPush(it) }
    }

    fun pushTheme(isDark: Boolean, colors: SpaceHtmlDocument.ThemeColors) {
        evaluate(SpaceHtmlDocument.themePushScript(isDark, colors))
    }

    private fun pushState(stateJson: String, stateRevision: Long, origin: String) {
        evaluate(SpaceHtmlDocument.statePushScript(stateJson, stateRevision, origin))
    }

    /** 页面未就绪（加载中/重载中）时先排队，onPageFinished 后补推最新一份。 */
    private fun deliverPush(push: PendingPush) {
        if (pageReady) {
            pushState(push.stateJson, push.revision, push.origin)
        } else {
            pendingPush = push
        }
    }

    /**
     * 把数据层最新 state 推给页面对账（写入失败/冲突后调用）：
     * 优先用调用方给的最新空间（冲突异常携带），否则读 StateFlow value。
     */
    private fun pushLatestState(latest: Space? = null, origin: String = "rollback") {
        val space = latest ?: spaceFlow.value ?: return
        val normalized = SpaceStateCodec.normalize(space.stateJson)
            ?: SpaceStateCodec.EMPTY_STATE
        knownRevision.updateAndGet { current -> maxOf(current, space.revision) }
        val shouldPush = synchronized(stateLock) {
            if (normalized == deliveredStateJson) {
                false
            } else {
                deliveredStateJson = normalized
                true
            }
        }
        if (shouldPush) {
            deliverPush(PendingPush(normalized, space.revision, origin))
        }
    }

    private fun evaluate(script: String) {
        mainHandler.post {
            if (destroyed.get()) return@post
            val view = webViewRef ?: return@post
            if (destroyedViews.contains(view) || renderGoneViews.contains(view)) return@post
            runCatching { view.evaluateJavascript(script, null) }
        }
    }

    /**
     * 桥 getState 的数据源：本页未确认写入优先（setState 后同步读回
     * 不回退到落库前的旧值），否则读 StateFlow value 的真实 state，
     * StateFlow 暂为 null（空间已删）时回退页面已知值。
     */
    private fun currentStateJson(): String =
        pendingState.get()
            ?: spaceFlow.value?.stateJson?.let { SpaceStateCodec.normalize(it) }
            ?: synchronized(stateLock) { deliveredStateJson }

    /** 登记一次本页乐观写入（stateLock 内调用）：更新已知值、pending 与回声队列。 */
    private fun registerOwnWriteLocked(normalizedJson: String) {
        deliveredStateJson = normalizedJson
        pendingState.set(normalizedJson)
        ownWrites.addLast(normalizedJson)
        // 回声理论上逐笔到达；封顶防异常路径（等值无 bump 等）无限积压，
        // 被挤掉的最旧回声至多多推一次同值事件，无害。
        while (ownWrites.size > MAX_OWN_WRITES) ownWrites.removeFirst()
    }

    private fun clearPendingIf(writtenJson: String) {
        if (pendingState.get() == writtenJson) pendingState.set(null)
    }

    /**
     * 同步 setState：乐观登记后投递应用级串行队列落库
     * （Repository.updateState 只更 state 列、NonCancellable），
     * 立即返回是否受理；失败 Toast 并推最新 state 让页面对账，
     * 绝不假报已持久化。空间已删（StateFlow 为 null）直接拒绝。
     */
    private fun acceptStateWrite(normalizedJson: String): Boolean {
        if (destroyed.get() || spaceFlow.value == null) return false
        synchronized(stateLock) {
            if (normalizedJson == deliveredStateJson && pendingState.get() == null) {
                return true
            }
            registerOwnWriteLocked(normalizedJson)
        }
        persistSetState(normalizedJson, expectedRevision = null, needLatest = false) { outcome ->
            clearPendingIf(normalizedJson)
            when (outcome) {
                is StateWriteOutcome.Success ->
                    knownRevision.updateAndGet { maxOf(it, outcome.revision) }
                else -> {
                    if (!destroyed.get()) {
                        toast(appContext.getString(R.string.space_state_save_failed))
                    }
                    pushLatestState()
                }
            }
        }
        return true
    }

    /** 状态写入结果：成功带真实 revision/state，冲突带最新完整空间。 */
    private sealed interface StateWriteOutcome {
        data class Success(val revision: Long, val stateJson: String) : StateWriteOutcome
        data class Conflict(val latest: Space) : StateWriteOutcome
        object NotFound : StateWriteOutcome
        data class Failed(val code: String) : StateWriteOutcome
    }

    private data class PendingPush(
        val stateJson: String,
        val revision: Long,
        val origin: String,
    )

    /**
     * 应用级 Scope + 串行 dispatcher 执行写入：本页多笔写入严格按序
     * 落库（同步/异步混排不倒序），页面销毁不取消；Repository 内部
     * 再以 NonCancellable 包短事务，双保险不丢最后一笔。
     */
    private fun launchStateWrite(block: suspend () -> Unit) {
        appScope.launch(writeDispatcher) {
            withContext(NonCancellable) { block() }
        }
    }

    /**
     * setState/setStateAsync 落库：expectedRevision 非 null 时由数据层
     * 以真实 revision 做乐观锁，冲突抛 [SpaceRevisionConflictException]
     * 并携带最新空间。[needLatest] 时成功后回读真实 revision/state
     * 供 Promise resolve（同步版靠 StateFlow 回声同步 revision，不回读）。
     */
    private fun persistSetState(
        json: String,
        expectedRevision: Long?,
        needLatest: Boolean,
        onDone: (StateWriteOutcome) -> Unit,
    ) {
        launchStateWrite {
            val outcome = try {
                val ok = SpaceRepository.updateState(
                    appContext,
                    spaceId,
                    json,
                    expectedRevision = expectedRevision,
                )
                when {
                    !ok -> StateWriteOutcome.NotFound
                    needLatest -> {
                        val latest = SpaceRepository.get(appContext, spaceId)
                        StateWriteOutcome.Success(
                            revision = latest?.revision
                                ?: expectedRevision?.plus(1L)
                                ?: knownRevision.get(),
                            stateJson = latest?.stateJson
                                ?.let { SpaceStateCodec.normalize(it) }
                                ?: json,
                        )
                    }
                    else -> StateWriteOutcome.Success(knownRevision.get(), json)
                }
            } catch (conflict: SpaceRevisionConflictException) {
                StateWriteOutcome.Conflict(conflict.latest)
            } catch (error: Exception) {
                logPersistFailure(error)
                StateWriteOutcome.Failed("PERSIST_FAILED")
            }
            onDone(outcome)
        }
    }

    /**
     * patchState 落库：Merge Patch 在数据层事务内对最新 state 合并
     * （Repository.patchState），不在宿主先读后全量覆盖；
     * 返回合并后的真实 revision/state，冲突同 [persistSetState]。
     */
    private fun persistPatchState(
        patchJson: String,
        expectedRevision: Long?,
        onDone: (StateWriteOutcome) -> Unit,
    ) {
        launchStateWrite {
            val outcome = try {
                val updated = SpaceRepository.patchState(
                    appContext,
                    spaceId,
                    patchJson,
                    expectedRevision = expectedRevision,
                )
                if (updated == null) {
                    StateWriteOutcome.NotFound
                } else {
                    StateWriteOutcome.Success(
                        revision = updated.revision,
                        stateJson = SpaceStateCodec.normalize(updated.stateJson)
                            ?: SpaceStateCodec.EMPTY_STATE,
                    )
                }
            } catch (conflict: SpaceRevisionConflictException) {
                StateWriteOutcome.Conflict(conflict.latest)
            } catch (error: IllegalArgumentException) {
                StateWriteOutcome.Failed(
                    if (error.message == "space_state_invalid") {
                        "STATE_INVALID"
                    } else {
                        "PERSIST_FAILED"
                    },
                )
            } catch (error: Exception) {
                logPersistFailure(error)
                StateWriteOutcome.Failed("PERSIST_FAILED")
            }
            onDone(outcome)
        }
    }

    private fun logPersistFailure(error: Exception) {
        SpaceConsoleLogs.append(
            spaceId = spaceId,
            level = "error",
            message = "state persist failed: ${error.javaClass.simpleName}",
            source = "host",
        )
    }

    // ---- 弹窗队列 ----

    private fun enqueueDialog(dialog: SpaceHostDialog) {
        mainHandler.post {
            if (destroyed.get() || dialogs.size >= MAX_DIALOG_QUEUE) {
                cancelDialog(dialog)
                return@post
            }
            dialogs.add(dialog)
        }
    }

    fun completeDialog(
        dialog: SpaceHostDialog,
        confirmed: Boolean,
        promptValue: String? = null,
    ) {
        if (!dialog.completed.compareAndSet(false, true)) return
        mainHandler.post { dialogs.remove(dialog) }
        when (dialog) {
            is SpaceHostDialog.JsAlert -> dialog.result.confirm()
            is SpaceHostDialog.JsConfirm ->
                if (confirmed) dialog.result.confirm() else dialog.result.cancel()
            is SpaceHostDialog.JsPrompt ->
                if (confirmed) {
                    dialog.result.confirm(promptValue.orEmpty().take(MAX_PROMPT_LENGTH))
                } else {
                    dialog.result.cancel()
                }
            is SpaceHostDialog.ExternalUrl -> {
                if (confirmed) {
                    val launched = launchExternalUrl(dialog.url)
                    dialog.onResult(launched, if (launched) null else "NO_BROWSER")
                } else {
                    dialog.onResult(false, "CANCELLED")
                }
            }
        }
    }

    private fun cancelDialog(dialog: SpaceHostDialog) {
        if (!dialog.completed.compareAndSet(false, true)) return
        when (dialog) {
            is SpaceHostDialog.JsAlert -> runCatching { dialog.result.confirm() }
            is SpaceHostDialog.JsConfirm -> runCatching { dialog.result.cancel() }
            is SpaceHostDialog.JsPrompt -> runCatching { dialog.result.cancel() }
            is SpaceHostDialog.ExternalUrl -> dialog.onResult(false, "CANCELLED")
        }
    }

    fun cancelAllDialogs() {
        mainHandler.post {
            val queued = dialogs.toList()
            dialogs.clear()
            queued.forEach { cancelDialog(it) }
        }
    }

    // ---- 外链与宿主动作 ----

    /**
     * 外链统一入口（链接点击 / window.open / EtaSpace.call）：
     * 仅 http/https、非本空间 origin、长度受限；确认弹窗后 ACTION_VIEW，
     * 无浏览器兜底 Toast。结果经 [onResult] 回报（ok, 错误码）。
     */
    fun requestExternalUrl(url: String, onResult: (Boolean, String?) -> Unit) {
        val trimmed = url.trim()
        when {
            trimmed.length > MAX_URL_LENGTH -> onResult(false, "URL_TOO_LONG")
            SpaceHtmlDocument.isInternalUrl(spaceId, trimmed) ->
                onResult(false, "INTERNAL_URL")
            !isHttpUrl(trimmed) -> onResult(false, "INVALID_URL")
            destroyed.get() -> onResult(false, "DESTROYED")
            else -> enqueueDialog(
                SpaceHostDialog.ExternalUrl(dialogSeq.incrementAndGet(), trimmed, onResult),
            )
        }
    }

    private fun isHttpUrl(url: String): Boolean {
        val uri = runCatching { Uri.parse(url) }.getOrNull() ?: return false
        val scheme = uri.scheme?.lowercase(Locale.US)
        return (scheme == "http" || scheme == "https") && !uri.host.isNullOrBlank()
    }

    private fun launchExternalUrl(url: String): Boolean {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
        val context = hostContext
        if (context !is Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            context.startActivity(intent)
            true
        } catch (error: ActivityNotFoundException) {
            toast(appContext.getString(R.string.space_no_browser))
            false
        } catch (error: SecurityException) {
            toast(appContext.getString(R.string.space_no_browser))
            false
        }
    }

    private fun toast(message: String) {
        mainHandler.post {
            if (destroyed.get()) return@post
            lastToast?.cancel()
            lastToast = Toast.makeText(
                appContext,
                message.take(MAX_TOAST_LENGTH),
                Toast.LENGTH_SHORT,
            ).also { it.show() }
        }
    }

    /** per-space 分动作滑动窗口限流（本宿主实例即本空间打开期间）。 */
    private fun tryAcquireRate(action: String, limitPerMinute: Int): Boolean {
        val now = System.currentTimeMillis()
        synchronized(rateWindows) {
            val window = rateWindows.getOrPut(action) { ArrayDeque() }
            while (window.isNotEmpty() && now - window.first() >= RATE_WINDOW_MS) {
                window.removeFirst()
            }
            if (window.size >= limitPerMinute) return false
            window.addLast(now)
            return true
        }
    }

    // ---- JS 桥 ----

    private inner class SpaceBridge {
        @JavascriptInterface
        fun getStateJson(): String = currentStateJson()

        @JavascriptInterface
        fun setStateJson(json: String?): Boolean {
            if (destroyed.get()) return false
            val normalized = SpaceStateCodec.normalize(json) ?: return false
            return acceptStateWrite(normalized)
        }

        /**
         * 异步通道：kind = set_state / patch_state / call。
         * 返回 false 表示请求格式非法（JS 侧立即 reject REJECTED）；
         * 返回 true 后结果经 _resolveRequest 回调 Promise。
         */
        @JavascriptInterface
        fun invokeAsync(requestId: String?, kind: String?, payloadJson: String?): Boolean {
            if (destroyed.get()) return false
            val id = requestId?.takeIf { REQUEST_ID_REGEX.matches(it) } ?: return false
            val payloadText = payloadJson.orEmpty()
            if (payloadText.length > MAX_INVOKE_PAYLOAD_LENGTH) return false
            if (pendingRequests.incrementAndGet() > MAX_PENDING_REQUESTS) {
                pendingRequests.decrementAndGet()
                return false
            }
            val handle = RequestHandle(id)
            val payload = runCatching { JSONObject(payloadText) }.getOrNull()
            if (payload == null) {
                resolve(handle, ok = false, result = errorResult("PAYLOAD_INVALID"))
                return true
            }
            when (kind) {
                "set_state" -> handleSetStateAsync(handle, payload)
                "patch_state" -> handlePatchState(handle, payload)
                "call" -> handleCall(handle, payload)
                else -> resolve(handle, ok = false, result = errorResult("UNKNOWN_KIND"))
            }
            return true
        }

        @JavascriptInterface
        fun reportJsError(json: String?) {
            if (!tryAcquireRate("js_error", limitPerMinute = 120)) return
            val parsed = runCatching { JSONObject(json.orEmpty()) }.getOrNull() ?: return
            val kind = parsed.optString("kind").take(32).ifBlank { "error" }
            val message = parsed.optString("message").take(1_000)
            val source = parsed.optString("source").take(300)
            val line = parsed.optInt("line")
            val stack = parsed.optString("stack").take(2_000)
            SpaceConsoleLogs.append(
                spaceId = spaceId,
                level = "error",
                message = buildString {
                    append(kind).append(": ").append(message)
                    if (stack.isNotEmpty()) append('\n').append(stack)
                },
                source = source.ifBlank { kind },
                line = line,
            )
        }
    }

    private inner class RequestHandle(val id: String) {
        val completed = AtomicBoolean(false)
    }

    private fun resolve(handle: RequestHandle, ok: Boolean, result: JSONObject) {
        if (!handle.completed.compareAndSet(false, true)) return
        pendingRequests.decrementAndGet()
        evaluate(SpaceHtmlDocument.resolveScript(handle.id, ok, result.toString()))
    }

    private fun errorResult(code: String): JSONObject = JSONObject().put("code", code)

    private fun stateResult(stateJson: String, stateRevision: Long): JSONObject =
        JSONObject()
            .put("ok", true)
            .put("revision", stateRevision)
            .put("state", JSONObject(stateJson))

    private fun expectedRevisionOf(payload: JSONObject): Long? =
        if (payload.has("expectedRevision") && !payload.isNull("expectedRevision")) {
            payload.optLong("expectedRevision")
        } else {
            null
        }

    private fun handleSetStateAsync(handle: RequestHandle, payload: JSONObject) {
        val normalized = SpaceStateCodec.normalize(payload.optJSONObject("state")?.toString())
        if (normalized == null) {
            resolve(handle, ok = false, result = errorResult("STATE_INVALID"))
            return
        }
        val expectedRevision = expectedRevisionOf(payload)
        // 等值且无在途写入、乐观锁也对得上：不写库不 bump，直接以真实
        // revision resolve；expectedRevision 对不上时仍走数据层拿冲突结果。
        val shortcut = synchronized(stateLock) {
            if (normalized == deliveredStateJson && pendingState.get() == null &&
                (expectedRevision == null || expectedRevision == knownRevision.get())
            ) {
                true
            } else {
                registerOwnWriteLocked(normalized)
                false
            }
        }
        if (shortcut) {
            resolve(handle, ok = true, result = stateResult(normalized, knownRevision.get()))
            return
        }
        persistSetState(normalized, expectedRevision, needLatest = true) { outcome ->
            completeAsyncWrite(handle, writtenJson = normalized, outcome = outcome)
        }
    }

    private fun handlePatchState(handle: RequestHandle, payload: JSONObject) {
        val patch = payload.optJSONObject("patch")
        if (patch == null) {
            resolve(handle, ok = false, result = errorResult("STATE_INVALID"))
            return
        }
        // 先按页面已知值预测合并结果，仅用于乐观登记（getState/回声抑制）；
        // 真正合并在数据层事务内对最新 state 做，结果以落库返回为准。
        val predicted = mergeSpaceStatePatch(JSONObject(currentStateJson()), patch)
            .toString()
            .let { SpaceStateCodec.normalize(it) }
        if (predicted == null) {
            resolve(handle, ok = false, result = errorResult("STATE_INVALID"))
            return
        }
        synchronized(stateLock) { registerOwnWriteLocked(predicted) }
        persistPatchState(patch.toString(), expectedRevisionOf(payload)) { outcome ->
            completeAsyncWrite(handle, writtenJson = predicted, outcome = outcome)
        }
    }

    /**
     * setStateAsync/patchState 落库结果回 Promise：成功带真实
     * revision/state；冲突 reject REVISION_CONFLICT 并附最新
     * state/revision 供页面合并重试，同时把最新 state 推给页面对账
     * （此前被在途写入抑制的外部值在此补推）；其余失败同理附当前值。
     */
    private fun completeAsyncWrite(
        handle: RequestHandle,
        writtenJson: String,
        outcome: StateWriteOutcome,
    ) {
        clearPendingIf(writtenJson)
        when (outcome) {
            is StateWriteOutcome.Success -> {
                knownRevision.updateAndGet { maxOf(it, outcome.revision) }
                synchronized(stateLock) {
                    deliveredStateJson = outcome.stateJson
                    // patch 实际合并结果与预测不同（外部并发合并）时，
                    // 把回声抑制目标换成实际值，避免自己的回声被当外部推送。
                    if (outcome.stateJson != writtenJson) {
                        ownWrites.remove(writtenJson)
                        if (outcome.stateJson !in ownWrites) {
                            ownWrites.addLast(outcome.stateJson)
                        }
                    }
                }
                resolve(
                    handle,
                    ok = true,
                    result = stateResult(outcome.stateJson, outcome.revision),
                )
            }
            is StateWriteOutcome.Conflict -> {
                synchronized(stateLock) { ownWrites.remove(writtenJson) }
                pushLatestState(latest = outcome.latest, origin = "host")
                resolve(
                    handle,
                    ok = false,
                    result = errorResult("REVISION_CONFLICT")
                        .put("revision", outcome.latest.revision)
                        .put(
                            "state",
                            JSONObject(
                                SpaceStateCodec.normalize(outcome.latest.stateJson)
                                    ?: SpaceStateCodec.EMPTY_STATE,
                            ),
                        ),
                )
            }
            StateWriteOutcome.NotFound -> {
                synchronized(stateLock) { ownWrites.remove(writtenJson) }
                resolve(
                    handle,
                    ok = false,
                    result = errorResult("SPACE_NOT_FOUND")
                        .put("revision", knownRevision.get())
                        .put("state", JSONObject(currentStateJson())),
                )
            }
            is StateWriteOutcome.Failed -> {
                synchronized(stateLock) { ownWrites.remove(writtenJson) }
                pushLatestState()
                resolve(
                    handle,
                    ok = false,
                    result = errorResult(outcome.code)
                        .put("revision", knownRevision.get())
                        .put("state", JSONObject(currentStateJson())),
                )
            }
        }
    }

    /**
     * EtaSpace.call 白名单动作。http_request 明确不做（需授权 UI 与域名
     * 白名单，列后续），未知动作一律拒绝；每动作限流 + 参数长度校验。
     */
    private fun handleCall(handle: RequestHandle, payload: JSONObject) {
        val action = payload.optString("action").trim()
        val actionPayload = payload.opt("payload")
        val limit = ACTION_RATE_LIMITS[action]
        if (limit == null) {
            resolve(
                handle,
                ok = false,
                result = errorResult(
                    if (action == "http_request") "UNSUPPORTED_ACTION" else "UNKNOWN_ACTION",
                ),
            )
            return
        }
        if (!tryAcquireRate("call:$action", limit)) {
            resolve(handle, ok = false, result = errorResult("RATE_LIMITED"))
            return
        }
        fun textField(vararg keys: String): String? = when (actionPayload) {
            is String -> actionPayload
            is JSONObject -> keys.firstNotNullOfOrNull { key ->
                actionPayload.optString(key).takeIf { it.isNotEmpty() }
            }
            else -> null
        }
        fun reject(code: String) = resolve(handle, ok = false, result = errorResult(code))
        fun accept() = resolve(handle, ok = true, result = JSONObject().put("ok", true))

        when (action) {
            "toast" -> {
                val message = textField("message", "text")?.trim()
                if (message.isNullOrEmpty()) {
                    reject("INVALID_PARAMS")
                } else {
                    toast(message)
                    accept()
                }
            }
            "clipboard_write" -> {
                val text = textField("text", "value")
                when {
                    text == null -> reject("INVALID_PARAMS")
                    text.length > MAX_CLIPBOARD_LENGTH -> reject("PAYLOAD_TOO_LARGE")
                    else -> mainHandler.post {
                        val clipboard =
                            appContext.getSystemService(ClipboardManager::class.java)
                        if (clipboard == null || destroyed.get()) {
                            reject("UNAVAILABLE")
                        } else {
                            clipboard.setPrimaryClip(ClipData.newPlainText(spaceId, text))
                            accept()
                        }
                    }
                }
            }
            "open_external_url" -> {
                val url = textField("url", "href")?.trim()
                if (url.isNullOrEmpty()) {
                    reject("INVALID_PARAMS")
                } else {
                    requestExternalUrl(url) { ok, errorCode ->
                        if (ok) accept() else reject(errorCode ?: "CANCELLED")
                    }
                }
            }
            "open_chat" -> {
                val text = textField("text", "message", "prompt")?.trim()
                when {
                    text.isNullOrEmpty() -> reject("INVALID_PARAMS")
                    text.length > MAX_OPEN_CHAT_LENGTH -> reject("PAYLOAD_TOO_LARGE")
                    else -> mainHandler.post {
                        if (destroyed.get()) {
                            reject("DESTROYED")
                        } else {
                            runCatching { onOpenChat(text) }
                                .onSuccess { accept() }
                                .onFailure { reject("UNAVAILABLE") }
                        }
                    }
                }
            }
            "haptic" -> {
                val type = textField("type", "style")?.lowercase(Locale.US)
                val constant = when (type) {
                    "medium", "virtual_key" -> HapticFeedbackConstants.VIRTUAL_KEY
                    "heavy", "long_press" -> HapticFeedbackConstants.LONG_PRESS
                    "tick", "clock_tick" -> HapticFeedbackConstants.CLOCK_TICK
                    else -> HapticFeedbackConstants.KEYBOARD_TAP
                }
                mainHandler.post {
                    val view = webViewRef
                    if (view == null || destroyed.get()) {
                        reject("UNAVAILABLE")
                    } else {
                        view.performHapticFeedback(constant)
                        accept()
                    }
                }
            }
            "share_text" -> {
                val text = textField("text", "value")
                val title = (actionPayload as? JSONObject)
                    ?.optString("title")?.take(MAX_SHARE_TITLE_LENGTH)
                when {
                    text.isNullOrEmpty() -> reject("INVALID_PARAMS")
                    text.length > MAX_CLIPBOARD_LENGTH -> reject("PAYLOAD_TOO_LARGE")
                    else -> mainHandler.post {
                        if (destroyed.get()) {
                            reject("DESTROYED")
                        } else {
                            val send = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, text)
                                if (!title.isNullOrBlank()) putExtra(Intent.EXTRA_TITLE, title)
                            }
                            val chooser = Intent.createChooser(send, title)
                            val context = hostContext
                            if (context !is Activity) {
                                chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                            try {
                                context.startActivity(chooser)
                                accept()
                            } catch (error: ActivityNotFoundException) {
                                reject("UNAVAILABLE")
                            }
                        }
                    }
                }
            }
            else -> reject("UNKNOWN_ACTION")
        }
    }

    // ---- WebViewClient / WebChromeClient ----

    private inner class SpaceWebViewClient : WebViewClient() {
        override fun shouldInterceptRequest(
            view: WebView?,
            request: WebResourceRequest?,
        ): WebResourceResponse {
            val url = request?.url?.toString()
            // 主框架内部 origin（location.reload / 内部跳转）回当前文档，
            // 避免撞空响应白屏；其余一切请求空响应，页面完全离线。
            if (request?.isForMainFrame == true &&
                SpaceHtmlDocument.isInternalUrl(spaceId, url)
            ) {
                val document = currentDocument.get()
                if (document != null) {
                    return WebResourceResponse(
                        "text/html",
                        "UTF-8",
                        ByteArrayInputStream(document.toByteArray(Charsets.UTF_8)),
                    ).apply {
                        responseHeaders = mapOf("Cache-Control" to "no-store")
                    }
                }
            }
            return WebResourceResponse(
                "text/plain",
                "UTF-8",
                ByteArrayInputStream(ByteArray(0)),
            )
        }

        override fun shouldOverrideUrlLoading(
            view: WebView?,
            request: WebResourceRequest?,
        ): Boolean {
            val url = request?.url?.toString().orEmpty()
            if (url == "about:blank") return false
            if (request?.isForMainFrame != true) return true
            if (SpaceHtmlDocument.isInternalUrl(spaceId, url)) return false
            if (isHttpUrl(url)) {
                requestExternalUrl(url) { _, _ -> }
            } else {
                toast(appContext.getString(R.string.space_link_blocked))
            }
            return true
        }

        override fun onPageStarted(view: WebView?, url: String?, favicon: android.graphics.Bitmap?) {
            pageReady = false
        }

        override fun onPageFinished(view: WebView?, url: String?) {
            if (destroyed.get()) return
            loadError = null
            pageReady = true
            pendingPush?.let { push ->
                pendingPush = null
                pushState(push.stateJson, push.revision, push.origin)
            }
        }

        override fun onReceivedError(
            view: WebView?,
            request: WebResourceRequest?,
            error: WebResourceError?,
        ) {
            if (request?.isForMainFrame != true || destroyed.get()) return
            val description = error?.description?.toString().orEmpty()
                .ifBlank { "error ${error?.errorCode ?: 0}" }
            SpaceConsoleLogs.append(
                spaceId = spaceId,
                level = "error",
                message = "main frame load error: $description",
                source = "host",
            )
            mainHandler.post {
                if (!destroyed.get()) loadError = description
            }
        }

        override fun onRenderProcessGone(
            view: WebView?,
            detail: RenderProcessGoneDetail?,
        ): Boolean {
            // 返回 true 表示宿主接管：旧 WebView 已绑死渲染进程，必须销毁重建，
            // state 在宿主内存/Room 里，重建后页面经 getState 恢复。
            if (view != null) renderGoneViews.add(view)
            pageReady = false
            cancelAllDialogs()
            SpaceConsoleLogs.append(
                spaceId = spaceId,
                level = "error",
                message = "render process gone (crash=${detail?.didCrash() == true}), recreating",
                source = "host",
            )
            mainHandler.post {
                if (!destroyed.get()) onRequestRecreate()
            }
            return true
        }
    }

    private inner class SpaceWebChromeClient : WebChromeClient() {
        override fun onConsoleMessage(consoleMessage: ConsoleMessage?): Boolean {
            val message = consoleMessage ?: return true
            if (tryAcquireRate("console", limitPerMinute = 600)) {
                SpaceConsoleLogs.append(
                    spaceId = spaceId,
                    level = message.messageLevel()?.name?.lowercase(Locale.US) ?: "log",
                    message = message.message().orEmpty(),
                    source = message.sourceId().orEmpty(),
                    line = message.lineNumber(),
                )
            }
            return true
        }

        override fun onJsAlert(
            view: WebView?,
            url: String?,
            message: String?,
            result: JsResult?,
        ): Boolean {
            if (result == null) return false
            enqueueDialog(
                SpaceHostDialog.JsAlert(
                    dialogSeq.incrementAndGet(),
                    message.orEmpty().take(MAX_DIALOG_MESSAGE_LENGTH),
                    result,
                ),
            )
            return true
        }

        override fun onJsConfirm(
            view: WebView?,
            url: String?,
            message: String?,
            result: JsResult?,
        ): Boolean {
            if (result == null) return false
            enqueueDialog(
                SpaceHostDialog.JsConfirm(
                    dialogSeq.incrementAndGet(),
                    message.orEmpty().take(MAX_DIALOG_MESSAGE_LENGTH),
                    result,
                ),
            )
            return true
        }

        override fun onJsPrompt(
            view: WebView?,
            url: String?,
            message: String?,
            defaultValue: String?,
            result: JsPromptResult?,
        ): Boolean {
            if (result == null) return false
            enqueueDialog(
                SpaceHostDialog.JsPrompt(
                    dialogSeq.incrementAndGet(),
                    message.orEmpty().take(MAX_DIALOG_MESSAGE_LENGTH),
                    defaultValue.orEmpty().take(MAX_PROMPT_LENGTH),
                    result,
                ),
            )
            return true
        }

        /**
         * target=_blank / 原生 window.open：哑 WebView 只捕获目标 URL，
         * 走与链接点击相同的确认流程后立即销毁，永不展示、JS 关闭。
         */
        override fun onCreateWindow(
            view: WebView?,
            isDialog: Boolean,
            isUserGesture: Boolean,
            resultMsg: Message?,
        ): Boolean {
            val transport = resultMsg?.obj as? WebView.WebViewTransport ?: return false
            val dummy = WebView(hostContext)
            dummy.settings.javaScriptEnabled = false
            dummy.settings.blockNetworkLoads = true
            val captured = AtomicBoolean(false)
            dummy.webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(
                    dummyView: WebView?,
                    request: WebResourceRequest?,
                ): Boolean {
                    if (captured.compareAndSet(false, true)) {
                        val url = request?.url?.toString().orEmpty()
                        mainHandler.post {
                            runCatching { dummy.destroy() }
                            when {
                                url.isBlank() || url == "about:blank" -> Unit
                                SpaceHtmlDocument.isInternalUrl(spaceId, url) -> Unit
                                isHttpUrl(url) -> requestExternalUrl(url) { _, _ -> }
                                else -> toast(
                                    appContext.getString(R.string.space_link_blocked),
                                )
                            }
                        }
                    }
                    return true
                }

                override fun shouldInterceptRequest(
                    dummyView: WebView?,
                    request: WebResourceRequest?,
                ): WebResourceResponse = WebResourceResponse(
                    "text/plain",
                    "UTF-8",
                    ByteArrayInputStream(ByteArray(0)),
                )
            }
            transport.webView = dummy
            resultMsg.sendToTarget()
            // 兜底：目标 URL 迟迟不来（如 window.open() 无参）超时销毁防泄漏。
            mainHandler.postDelayed(
                {
                    if (captured.compareAndSet(false, true)) {
                        runCatching { dummy.destroy() }
                    }
                },
                CREATE_WINDOW_TIMEOUT_MS,
            )
            return true
        }
    }

    private companion object {
        /** 应用级 Scope：页面退出/组合销毁不取消 state 落库。 */
        val appScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        const val RATE_WINDOW_MS = 60_000L
        const val MAX_DIALOG_QUEUE = 8
        const val MAX_OWN_WRITES = 32
        const val MAX_PENDING_REQUESTS = 64
        const val MAX_INVOKE_PAYLOAD_LENGTH = 320_000
        const val MAX_URL_LENGTH = 2_048
        const val MAX_TOAST_LENGTH = 200
        const val MAX_CLIPBOARD_LENGTH = 32_768
        const val MAX_OPEN_CHAT_LENGTH = 4_000
        const val MAX_SHARE_TITLE_LENGTH = 100
        const val MAX_DIALOG_MESSAGE_LENGTH = 2_000
        const val MAX_PROMPT_LENGTH = 4_000
        const val CREATE_WINDOW_TIMEOUT_MS = 5_000L

        val REQUEST_ID_REGEX = Regex("[A-Za-z0-9_-]{1,64}")

        /** 白名单动作与每分钟上限；不在表内即拒绝（含 http_request）。 */
        val ACTION_RATE_LIMITS = mapOf(
            "toast" to 30,
            "clipboard_write" to 30,
            "open_external_url" to 12,
            "open_chat" to 12,
            "haptic" to 60,
            "share_text" to 12,
        )
    }
}

private fun Color.toCssHex(): String =
    String.format(Locale.US, "#%06X", toArgb() and 0xFFFFFF)

private fun sha256Hex(value: String): String =
    MessageDigest.getInstance("SHA-256")
        .digest(value.toByteArray(Charsets.UTF_8))
        .joinToString("") { byte -> "%02x".format(byte) }
