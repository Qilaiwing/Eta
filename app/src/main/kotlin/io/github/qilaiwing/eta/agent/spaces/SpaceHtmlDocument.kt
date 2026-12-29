package io.github.qilaiwing.eta.agent.spaces

import java.net.URI
import java.security.MessageDigest

/**
 * 空间 HTML 文档组装（纯函数）：把 Agent 生成的 HTML 包进宿主文档，
 * 注入 CSP、主题变量、错误收集与 `window.EtaSpace` JS 桥包装。
 *
 * 安全策略（与宿主 WebView 设置双重收口，CSP 不放松）：
 * - CSP `default-src 'none'`：禁一切网络加载（脚本/样式/图片/字体/connect/frame），
 *   只放行内联 script/style 与 data: 图片/字体/媒体；表单提交与 base 改写禁用
 *   （`base-uri 'none'` 与每空间子域名 baseUrl 不冲突：baseUrl 由
 *   loadDataWithBaseURL 给定，不受页面 <base> 影响）。
 * - Origin 按空间隔离：baseUrl 为 `https://<label>.eta.space.local/`，
 *   label 由 spaceId 编码（见 [hostFor]），localStorage/DOM storage 天然
 *   按空间分开；同 host 不同路径不隔离 origin，故必须用子域名。
 * - JS 桥最小权限：页面只能经 EtaSpace 读写自己空间的状态、调用宿主白名单
 *   动作（EtaSpace.call），读不到其他空间、文件或设备信息。
 *
 * 主题与外部状态都不再靠重载文档：宿主经 [themePushScript] /
 * [statePushScript] 用 evaluateJavascript 推送，页面收到
 * `etaspace:theme` / `etaspace:state` 事件；只有 html 本身变化才重载。
 *
 * Agent 传完整文档或 HTML 片段都可：片段会被包进标准文档骨架；
 * 完整文档则在 <head> 后（无 head 时在 <html> 后、再不行在文档开头）插入宿主注入块，
 * 保证 CSP 与桥包装在页面脚本之前生效。用户自带的 viewport meta 会被合并
 * 去重（见 [mergeViewport]），保证只剩一条且带 viewport-fit=cover。
 */
internal object SpaceHtmlDocument {
    const val BRIDGE_NAME = "EtaSpaceBridge"

    /** 宿主主题色（CSS 色值字符串，如 #RRGGBB）。 */
    data class ThemeColors(
        val background: String,
        val surface: String,
        val text: String,
        val muted: String,
        val accent: String,
        val border: String,
    )

    /**
     * spaceId → DNS-safe 子域名 label：小写、非法字符折为 '-'、截断，
     * 再拼 spaceId 的 SHA-256 前 10 位十六进制，避免不同 id 清洗后撞名
     * （撞名即 localStorage 串味）。label 总长 ≤ 50 < 63，首字符为字母。
     */
    fun hostFor(spaceId: String): String {
        val cleaned = spaceId.lowercase()
            .map { ch -> if (ch in 'a'..'z' || ch in '0'..'9') ch else '-' }
            .joinToString("")
            .replace(Regex("-+"), "-")
            .trim('-')
            .take(36)
            .trim('-')
        val hash = MessageDigest.getInstance("SHA-256")
            .digest(spaceId.toByteArray(Charsets.UTF_8))
            .joinToString("") { byte -> "%02x".format(byte) }
            .take(10)
        return if (cleaned.isEmpty()) {
            "sp-$hash.eta.space.local"
        } else {
            "sp-$cleaned-$hash.eta.space.local"
        }
    }

    /** 每空间独立 origin 的 baseUrl，loadDataWithBaseURL 与内部导航判定共用。 */
    fun baseUrlFor(spaceId: String): String = "https://${hostFor(spaceId)}/"

    /** URL 是否指向本空间自己的 origin（内部导航/主框架请求判定）。 */
    fun isInternalUrl(spaceId: String, url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        val uri = runCatching { URI(url) }.getOrNull() ?: return false
        return uri.scheme.equals("https", ignoreCase = true) &&
            uri.host.equals(hostFor(spaceId), ignoreCase = true) &&
            (uri.port == -1 || uri.port == 443)
    }

    /**
     * 组装文档。[initialRevision] 为数据层真实 revision（详情页传入当前空间的
     * revision），注入为 EtaSpace.revision 初值，页面首帧即可带
     * expectedRevision 做乐观锁；后续 revision 由 state 推送/异步结果更新。
     * validate 等无落库场景传默认 0。
     */
    fun build(
        html: String,
        isDark: Boolean,
        colors: ThemeColors,
        initialRevision: Long = 0L,
    ): String {
        val (withoutViewport, viewportContent) = mergeViewport(html.trim())
        val injection = injectionBlock(isDark, colors, viewportContent, initialRevision)
        val trimmed = withoutViewport
        val lower = trimmed.lowercase()
        return when {
            lower.contains("<head") -> {
                val headEnd = lower.indexOf('>', lower.indexOf("<head"))
                if (headEnd >= 0) {
                    trimmed.substring(0, headEnd + 1) + injection + trimmed.substring(headEnd + 1)
                } else {
                    injection + trimmed
                }
            }
            lower.contains("<html") -> {
                val htmlEnd = lower.indexOf('>', lower.indexOf("<html"))
                if (htmlEnd >= 0) {
                    trimmed.substring(0, htmlEnd + 1) +
                        "<head>" + injection + "</head>" +
                        trimmed.substring(htmlEnd + 1)
                } else {
                    injection + trimmed
                }
            }
            else -> "<!DOCTYPE html><html><head>" + injection +
                "</head><body>" + trimmed + "</body></html>"
        }
    }

    /**
     * 主题热更新脚本：只改 CSS 变量、color-scheme 与 data-eta-theme，
     * 并派发 etaspace:theme，不重载页面、不丢 DOM 现场。
     */
    fun themePushScript(isDark: Boolean, colors: ThemeColors): String {
        val theme = if (isDark) "dark" else "light"
        return "window.EtaSpace&&window.EtaSpace._applyTheme(" +
            jsonQuote(theme) + "," + themeColorsJson(colors) + ");"
    }

    /**
     * 外部状态推送脚本：[stateJson] 须为已规范化的 JSON 对象文本
     * （SpaceStateCodec 产出），直接内嵌为 JS 对象；[origin] 标记来源，
     * 宿主不会把本页自己 setState 的回声推回来（见宿主 revision/来源标记）。
     */
    fun statePushScript(stateJson: String, revision: Long, origin: String): String {
        val safeOrigin = origin.filter { it.isLetterOrDigit() || it == '-' || it == '_' }
            .take(32)
            .ifBlank { "host" }
        return "window.EtaSpace&&window.EtaSpace._applyState(" +
            stateJson + "," + revision + "," + jsonQuote(safeOrigin) + ");"
    }

    /**
     * 异步桥请求回调用脚本：[resultJson] 为 JSON 对象文本，以字符串形式
     * 传递再由 JS JSON.parse，避免把任意文本拼进脚本执行。
     */
    fun resolveScript(requestId: String, ok: Boolean, resultJson: String): String =
        "window.EtaSpace&&window.EtaSpace._resolveRequest(" +
            jsonQuote(requestId) + "," + ok + "," + jsonQuote(resultJson) + ");"

    /** JSON 字符串字面量转义（含 < 防 </script> 破出，evaluateJavascript 场景亦安全）。 */
    fun jsonQuote(value: String): String {
        val out = StringBuilder(value.length + 2)
        out.append('"')
        for (ch in value) {
            when (ch) {
                '"' -> out.append("\\\"")
                '\\' -> out.append("\\\\")
                '\n' -> out.append("\\n")
                '\r' -> out.append("\\r")
                '\t' -> out.append("\\t")
                '<' -> out.append("\\u003c")
                '>' -> out.append("\\u003e")
                '&' -> out.append("\\u0026")
                else -> {
                    if (ch < ' ') {
                        out.append("\\u%04x".format(ch.code))
                    } else {
                        out.append(ch)
                    }
                }
            }
        }
        out.append('"')
        return out.toString()
    }

    private fun themeColorsJson(colors: ThemeColors): String {
        fun safe(value: String): String = value.filter { it.isLetterOrDigit() || it in "#(),.% " }
        return "{" +
            "\"--eta-bg\":" + jsonQuote(safe(colors.background)) + "," +
            "\"--eta-surface\":" + jsonQuote(safe(colors.surface)) + "," +
            "\"--eta-text\":" + jsonQuote(safe(colors.text)) + "," +
            "\"--eta-muted\":" + jsonQuote(safe(colors.muted)) + "," +
            "\"--eta-accent\":" + jsonQuote(safe(colors.accent)) + "," +
            "\"--eta-border\":" + jsonQuote(safe(colors.border)) +
            "}"
    }

    private val viewportMetaRegex = Regex(
        """<meta\b[^>]*\bname\s*=\s*(?:"viewport"|'viewport'|viewport(?=[\s/>]))[^>]*>""",
        RegexOption.IGNORE_CASE,
    )
    private val contentAttrRegex = Regex(
        """\bcontent\s*=\s*(?:"([^"]*)"|'([^']*)')""",
        RegexOption.IGNORE_CASE,
    )

    /**
     * 合并去重 viewport：摘掉用户文档里全部 viewport meta，属性合并
     * （用户值优先），补齐 width/initial-scale 并强制 viewport-fit=cover
     * （全面屏 safe-area 变量才有值）。属性名/值做白名单清洗防注入破出。
     * 返回（摘除后的 HTML, 合并后的 content 值）。
     */
    private fun mergeViewport(html: String): Pair<String, String> {
        val merged = linkedMapOf(
            "width" to "device-width",
            "initial-scale" to "1",
        )
        val stripped = viewportMetaRegex.replace(html) { match ->
            val content = contentAttrRegex.find(match.value)?.let { found ->
                found.groupValues[1].ifEmpty { found.groupValues[2] }
            }.orEmpty()
            for (pair in content.split(',')) {
                val eq = pair.indexOf('=')
                if (eq <= 0) continue
                val key = pair.substring(0, eq).trim().lowercase()
                    .filter { it.isLetterOrDigit() || it == '-' }
                val value = pair.substring(eq + 1).trim()
                    .filter { it.isLetterOrDigit() || it in ".-_ " }
                    .trim()
                if (key.isNotEmpty() && value.isNotEmpty()) merged[key] = value
            }
            ""
        }
        merged["viewport-fit"] = "cover"
        val content = merged.entries.joinToString(", ") { (key, value) -> "$key=$value" }
        return stripped to content
    }

    private fun injectionBlock(
        isDark: Boolean,
        colors: ThemeColors,
        viewportContent: String,
        initialRevision: Long,
    ): String {
        val theme = if (isDark) "dark" else "light"
        // 颜色来自宿主主题（非页面输入），仍做字符白名单过滤防注入破出 style 块。
        fun safe(value: String): String = value.filter { it.isLetterOrDigit() || it in "#(),.% " }
        return """
            <meta charset="utf-8">
            <meta name="viewport" content="$viewportContent">
            <meta http-equiv="Content-Security-Policy" content="default-src 'none'; script-src 'unsafe-inline'; style-src 'unsafe-inline'; img-src data:; font-src data:; media-src data:; connect-src 'none'; frame-src 'none'; form-action 'none'; base-uri 'none'">
            <style>
              :root {
                color-scheme: $theme;
                --eta-bg: ${safe(colors.background)};
                --eta-surface: ${safe(colors.surface)};
                --eta-text: ${safe(colors.text)};
                --eta-muted: ${safe(colors.muted)};
                --eta-accent: ${safe(colors.accent)};
                --eta-border: ${safe(colors.border)};
                --eta-keyboard-inset: 0px;
                --eta-safe-top: env(safe-area-inset-top, 0px);
                --eta-safe-bottom: env(safe-area-inset-bottom, 0px);
                --eta-safe-left: env(safe-area-inset-left, 0px);
                --eta-safe-right: env(safe-area-inset-right, 0px);
              }
              html { -webkit-text-size-adjust: 100%; text-size-adjust: 100%; }
              html, body { background: var(--eta-bg); color: var(--eta-text); }
            </style>
            <script>
              (function () {
                document.documentElement.setAttribute('data-eta-theme', '$theme');
                var bridge = window.$BRIDGE_NAME;
                var currentTheme = '$theme';
                var currentRevision = ${initialRevision.coerceAtLeast(0L)};
                var stateCache = null;
                var pending = {};
                var seq = 0;

                function clone(value) {
                  try { return JSON.parse(JSON.stringify(value)); } catch (e) { return {}; }
                }
                function isStateObject(value) {
                  return !!value && typeof value === 'object' && !Array.isArray(value);
                }
                function report(kind, message, source, line, column, stack) {
                  try {
                    if (!bridge || !bridge.reportJsError) return;
                    bridge.reportJsError(JSON.stringify({
                      kind: String(kind || 'error').slice(0, 32),
                      message: String(message || '').slice(0, 1000),
                      source: String(source || '').slice(0, 300),
                      line: line || 0,
                      column: column || 0,
                      stack: String(stack || '').slice(0, 2000)
                    }));
                  } catch (e) { /* 错误收集本身绝不能再抛错 */ }
                }
                window.addEventListener('error', function (event) {
                  var target = event && event.target;
                  if (target && target !== window && (target.src || target.href)) {
                    report('resource', 'resource blocked or failed: ' +
                      String(target.src || target.href).slice(0, 300), '', 0, 0, '');
                    return;
                  }
                  report('error', event && event.message, event && event.filename,
                    event && event.lineno, event && event.colno,
                    event && event.error && event.error.stack);
                }, true);
                window.addEventListener('unhandledrejection', function (event) {
                  var reason = event && event.reason;
                  report('unhandledrejection',
                    reason && reason.message ? reason.message : String(reason || ''),
                    '', 0, 0, reason && reason.stack);
                });
                document.addEventListener('visibilitychange', function () {
                  var name = document.hidden ? 'etaspace:pause' : 'etaspace:resume';
                  window.dispatchEvent(new Event(name));
                });

                // 软键盘高度变量：visualViewport 变化时写 --eta-keyboard-inset，
                // 固定底栏可用 bottom: var(--eta-keyboard-inset) 避让键盘。
                function updateKeyboardInset() {
                  try {
                    var vv = window.visualViewport;
                    var inset = 0;
                    if (vv) {
                      inset = Math.max(0, window.innerHeight - vv.height - vv.offsetTop);
                    }
                    document.documentElement.style.setProperty(
                      '--eta-keyboard-inset', Math.round(inset) + 'px');
                  } catch (e) { /* 旧内核无 visualViewport 时保持 0 */ }
                }
                if (window.visualViewport) {
                  window.visualViewport.addEventListener('resize', updateKeyboardInset);
                  window.visualViewport.addEventListener('scroll', updateKeyboardInset);
                }
                window.addEventListener('resize', updateKeyboardInset);
                updateKeyboardInset();

                function request(kind, payload) {
                  return new Promise(function (resolve, reject) {
                    if (!bridge || !bridge.invokeAsync) {
                      var unavailable = new Error('EtaSpace bridge unavailable');
                      unavailable.code = 'BRIDGE_UNAVAILABLE';
                      reject(unavailable);
                      return;
                    }
                    seq += 1;
                    var id = 'r' + seq + '-' + Date.now().toString(36);
                    var timer = setTimeout(function () {
                      delete pending[id];
                      var timeout = new Error('EtaSpace request timed out');
                      timeout.code = 'TIMEOUT';
                      reject(timeout);
                    }, 30000);
                    pending[id] = { resolve: resolve, reject: reject, timer: timer };
                    var accepted = false;
                    try {
                      accepted = bridge.invokeAsync(id, kind, JSON.stringify(payload || {}));
                    } catch (e) { accepted = false; }
                    if (!accepted) {
                      clearTimeout(timer);
                      delete pending[id];
                      var rejected = new Error('EtaSpace request rejected');
                      rejected.code = 'REJECTED';
                      reject(rejected);
                    }
                  });
                }

                function getState() {
                  try {
                    var raw = bridge ? bridge.getStateJson() : '{}';
                    var parsed = JSON.parse(raw || '{}');
                    if (isStateObject(parsed)) {
                      stateCache = parsed;
                      return clone(parsed);
                    }
                  } catch (e) { /* 落到缓存 */ }
                  return stateCache ? clone(stateCache) : {};
                }
                function setState(state) {
                  try {
                    if (!bridge || !isStateObject(state)) return false;
                    var previous = stateCache;
                    stateCache = clone(state);
                    var accepted = bridge.setStateJson(JSON.stringify(state));
                    if (!accepted) stateCache = previous;
                    return !!accepted;
                  } catch (e) { return false; }
                }
                function settleState(promise) {
                  return promise.then(function (result) {
                    if (result && isStateObject(result.state)) stateCache = clone(result.state);
                    if (result && typeof result.revision === 'number') {
                      currentRevision = result.revision;
                    }
                    return result;
                  });
                }

                var api = {
                  getState: getState,
                  setState: setState,
                  // Promise 版：落库确认后才 resolve，失败 reject（err.code 区分原因，
                  // REVISION_CONFLICT 时 err.state/err.revision 为最新值供重试合并）。
                  setStateAsync: function (state, expectedRevision) {
                    if (!isStateObject(state)) {
                      var invalid = new Error('state must be an object');
                      invalid.code = 'STATE_INVALID';
                      return Promise.reject(invalid);
                    }
                    return settleState(request('set_state', {
                      state: state,
                      expectedRevision: typeof expectedRevision === 'number'
                        ? expectedRevision : null
                    }));
                  },
                  // JSON Merge Patch 局部更新（null 删除键、对象递归合并、数组整体替换），
                  // 在宿主侧对最新 state 合并后落库，resolve 同 setStateAsync。
                  patchState: function (partial, expectedRevision) {
                    if (!isStateObject(partial)) {
                      var invalid = new Error('patch must be an object');
                      invalid.code = 'STATE_INVALID';
                      return Promise.reject(invalid);
                    }
                    return settleState(request('patch_state', {
                      patch: partial,
                      expectedRevision: typeof expectedRevision === 'number'
                        ? expectedRevision : null
                    }));
                  },
                  // 宿主白名单动作：toast/clipboard_write/open_external_url/
                  // open_chat/haptic/share_text，返回 Promise。
                  call: function (action, payload) {
                    if (typeof action !== 'string' || !action) {
                      var invalid = new Error('action must be a string');
                      invalid.code = 'ACTION_INVALID';
                      return Promise.reject(invalid);
                    }
                    return request('call', { action: action, payload: payload || {} });
                  },
                  onStateChange: function (callback) {
                    var listener = function (event) { callback(event.detail, event); };
                    window.addEventListener('etaspace:state', listener);
                    return function () { window.removeEventListener('etaspace:state', listener); };
                  },
                  onThemeChange: function (callback) {
                    var listener = function (event) { callback(event.detail, event); };
                    window.addEventListener('etaspace:theme', listener);
                    return function () { window.removeEventListener('etaspace:theme', listener); };
                  },
                  // 官方样板：读取→渲染→变更保存。render(state) 每次状态变化调用；
                  // update(patch|fn) 合并后渲染并 setState 持久化；外部更新
                  // （etaspace:state）自动重渲染；dispose() 解除监听。
                  bindStore: function (defaultState, render) {
                    var defaults = isStateObject(defaultState) ? clone(defaultState) : {};
                    var state = Object.assign({}, defaults, getState());
                    function emit() {
                      if (typeof render === 'function') render(clone(state));
                    }
                    var listener = function (event) {
                      state = Object.assign({}, defaults, clone(event.detail || {}));
                      emit();
                    };
                    window.addEventListener('etaspace:state', listener);
                    emit();
                    return {
                      getState: function () { return clone(state); },
                      update: function (patch) {
                        var partial = typeof patch === 'function' ? patch(clone(state)) : patch;
                        if (isStateObject(partial)) state = Object.assign({}, state, partial);
                        emit();
                        setState(state);
                        return clone(state);
                      },
                      set: function (next) {
                        state = Object.assign({}, defaults, isStateObject(next) ? next : {});
                        emit();
                        setState(state);
                        return clone(state);
                      },
                      dispose: function () {
                        window.removeEventListener('etaspace:state', listener);
                      }
                    };
                  },
                  _applyState: function (nextState, revision, origin) {
                    if (!isStateObject(nextState)) return;
                    stateCache = clone(nextState);
                    if (typeof revision === 'number') currentRevision = revision;
                    var event;
                    try {
                      event = new CustomEvent('etaspace:state', { detail: clone(nextState) });
                    } catch (e) {
                      event = document.createEvent('CustomEvent');
                      event.initCustomEvent('etaspace:state', false, false, clone(nextState));
                    }
                    event.etaOrigin = origin || 'host';
                    event.etaRevision = currentRevision;
                    window.dispatchEvent(event);
                  },
                  _applyTheme: function (theme, colors) {
                    currentTheme = theme === 'dark' ? 'dark' : 'light';
                    var root = document.documentElement;
                    root.setAttribute('data-eta-theme', currentTheme);
                    root.style.setProperty('color-scheme', currentTheme);
                    if (colors && typeof colors === 'object') {
                      for (var key in colors) {
                        if (Object.prototype.hasOwnProperty.call(colors, key)) {
                          root.style.setProperty(key, colors[key]);
                        }
                      }
                    }
                    window.dispatchEvent(new CustomEvent('etaspace:theme', {
                      detail: { theme: currentTheme, colors: colors || {} }
                    }));
                  },
                  _resolveRequest: function (id, ok, resultJson) {
                    var entry = pending[id];
                    if (!entry) return;
                    delete pending[id];
                    clearTimeout(entry.timer);
                    var result = {};
                    try { result = JSON.parse(resultJson || '{}'); } catch (e) { result = {}; }
                    if (ok) {
                      entry.resolve(result);
                    } else {
                      var error = new Error(result.message || result.code ||
                        'EtaSpace request failed');
                      error.code = result.code || 'FAILED';
                      if (typeof result.revision === 'number') error.revision = result.revision;
                      if (isStateObject(result.state)) error.state = result.state;
                      entry.reject(error);
                    }
                  }
                };
                Object.defineProperty(api, 'theme', {
                  enumerable: true,
                  get: function () { return currentTheme; }
                });
                Object.defineProperty(api, 'revision', {
                  enumerable: true,
                  get: function () { return currentRevision; }
                });
                window.EtaSpace = api;

                // window.open / target=_blank 不静默：统一走宿主确认后外部打开。
                window.open = function (url) {
                  if (url) {
                    api.call('open_external_url', { url: String(url) })
                      .catch(function () { /* 用户取消/无浏览器已由宿主提示 */ });
                  }
                  return null;
                };
                document.addEventListener('click', function (event) {
                  var target = event && event.target;
                  var anchor = target && target.closest
                    ? target.closest('a[target="_blank"]') : null;
                  if (anchor && anchor.href) {
                    event.preventDefault();
                    api.call('open_external_url', { url: anchor.href })
                      .catch(function () { /* 同上 */ });
                  }
                }, true);
              })();
            </script>
        """.trimIndent()
    }
}
