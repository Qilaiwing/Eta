package io.github.qilaiwing.eta.agent.spaces

import io.github.qilaiwing.eta.agent.model.catalog.AgentToolSchema
import io.github.qilaiwing.eta.data.model.SpaceIcon
import org.json.JSONArray
import org.json.JSONObject

/**
 * 「空间」工具 Schema：单个 `space` 工具 + action 分发（与 jm_manga/pixiv 同形态）。
 *
 * 空间是长期保存、可反复打开的小应用/页面。HTML 必须自包含（内联 CSS/JS），
 * 渲染端沙箱禁网络与文件访问，外部 CDN/图片链接不会加载；主题变量由宿主注入。
 *
 * 持久化语义必须在描述里说死（A3）：只有显式 EtaSpace.setState(obj) 的 JSON
 * 会持久化，DOM/输入/勾选/滚动不会自动保存——旧文案「页面状态自动持久化」
 * 会误导模型漏写 setState 与初始化恢复。注入层已提供 bindStore 辅助函数
 * （宿主 WebView 层），描述中一并推荐。
 */
internal object SpaceToolCatalog {
    const val TOOL_NAME = "space"

    val names: Set<String> = setOf(TOOL_NAME)

    const val ACTION_CREATE = "create"
    const val ACTION_UPDATE = "update"
    const val ACTION_LIST = "list"
    const val ACTION_GET = "get"
    const val ACTION_DELETE = "delete"
    const val ACTION_PATCH_HTML = "patch_html"
    const val ACTION_HISTORY = "history"
    const val ACTION_ROLLBACK = "rollback"
    const val ACTION_VALIDATE = "validate"

    fun appendTo(target: JSONArray) {
        val properties = JSONObject()
            .put(
                "action",
                JSONObject()
                    .put("type", "string")
                    .put(
                        "enum",
                        JSONArray(
                            listOf(
                                ACTION_CREATE, ACTION_UPDATE, ACTION_LIST, ACTION_GET,
                                ACTION_DELETE, ACTION_PATCH_HTML, ACTION_HISTORY, ACTION_ROLLBACK,
                                ACTION_VALIDATE,
                            ),
                        ),
                    )
                    .put(
                        "description",
                        "create=新建空间；update=按 space_id 修改已有空间（只传要改的字段）；" +
                            "list=列出全部空间（不含 HTML）；get=按 space_id 读取单个空间；" +
                            "delete=删除空间（须 confirm=true）；" +
                            "patch_html=精确替换 HTML 片段（old_text/new_text）；" +
                            "history=列历史版本（最近 10 版）；rollback=回滚到 target_revision 版；" +
                            "validate=隐藏沙箱试运行自检（传 space_id 查已存空间，或传 html 查候选代码，" +
                            "返回 JS 错误/console/DOM 摘要，不落库）。写完或改完 html 后建议 validate。",
                    ),
            )
            .put(
                "space_id",
                JSONObject()
                    .put("type", "string")
                    .put(
                        "description",
                        "update/get/delete/patch_html/history/rollback 必填：目标空间 id（create/list 返回）；" +
                            "validate 时与 html 二选一。",
                    ),
            )
            .put(
                "title",
                JSONObject()
                    .put("type", "string")
                    .put("description", "空间标题（create 必填，最多 80 字）。"),
            )
            .put(
                "icon",
                JSONObject()
                    .put("type", "string")
                    .put("enum", JSONArray(SpaceIcon.entries.map { it.wireValue }))
                    .put("description", "空间图标（可选，默认 widget）。"),
            )
            .put(
                "html",
                JSONObject()
                    .put("type", "string")
                    .put(
                        "description",
                        "自包含 HTML 文档（create 必填，最多 512KB）。只能用内联 <style>/<script>，" +
                            "沙箱禁网络与文件访问，外部链接/CDN 不会加载，不要做需要联网取数的页面。" +
                            "宿主注入主题 CSS 变量 --eta-bg/--eta-surface/--eta-text/--eta-muted/" +
                            "--eta-accent/--eta-border 与 EtaSpace.theme（'light'/'dark'），" +
                            "请用变量配色以适配深浅色。移动端优先：加 viewport meta、触控目标足够大。" +
                            "渲染不可信文本（网页/文件/通知内容）必须用 textContent，禁止拼 innerHTML。",
                    ),
            )
            .put(
                "state",
                JSONObject()
                    .put("type", "object")
                    .put(
                        "description",
                        "初始/替换状态对象（可选，最多 256KB）。create 时为初始状态；" +
                            "update 时省略则保留用户已有状态，传入则整体替换。与 state_patch 二选一。",
                    ),
            )
            .put(
                "state_patch",
                JSONObject()
                    .put("type", "object")
                    .put(
                        "description",
                        "update 局部合并状态（JSON Merge Patch：对象递归合并、null 删键、" +
                            "数组整体替换）。只改几个字段时用它，不要全量覆盖 state。与 state 二选一。",
                    ),
            )
            .put(
                "include_html",
                JSONObject()
                    .put("type", "boolean")
                    .put(
                        "description",
                        "仅 get：是否回传完整 html（默认 true）。只看状态/元数据时传 false 省上下文。",
                    ),
            )
            .put(
                "state_keys",
                JSONObject()
                    .put("type", "array")
                    .put("items", JSONObject().put("type", "string"))
                    .put("description", "仅 get：只回传这些顶层 state 键（可选）。"),
            )
            .put(
                "expected_revision",
                JSONObject()
                    .put("type", "integer")
                    .put(
                        "description",
                        "乐观锁（update/patch_html/rollback 可选）：填上次 get/list 返回的 revision，" +
                            "若已被用户或其它写入改动则返回 REVISION_CONFLICT 并附最新 revision/state，" +
                            "据此合并后重试，不要盲目覆盖。",
                    ),
            )
            .put(
                "old_text",
                JSONObject()
                    .put("type", "string")
                    .put(
                        "description",
                        "patch_html 必填：要在当前 html 中精确替换的片段，必须唯一出现" +
                            "（不唯一/找不到会报错，先 get 确认原文）。改一小处优先用它，不要重传全文。",
                    ),
            )
            .put(
                "new_text",
                JSONObject()
                    .put("type", "string")
                    .put("description", "patch_html 必填：替换后的文本（可为空串表示删除该片段）。"),
            )
            .put(
                "target_revision",
                JSONObject()
                    .put("type", "integer")
                    .put(
                        "description",
                        "rollback 必填：要恢复的历史 revision（先 history 查看）。" +
                            "只恢复 html/title/icon，不动当前 state；回滚前当前版也会存为快照。",
                    ),
            )
            .put(
                "confirm",
                JSONObject()
                    .put("type", "boolean")
                    .put(
                        "description",
                        "delete 必填且须为 true。仅在用户明确要求删除、或清理自己刚建的临时空间时删除；" +
                            "不确定先问用户，不要删用户长期使用的数据。",
                    ),
            )
        target.put(
            AgentToolSchema.function(
                name = TOOL_NAME,
                description = "创建与维护「空间」：长期保存、可反复打开的专属小应用/页面" +
                    "（如计数器、清单、计算器、小游戏、离线看板）。用户可在侧栏「空间」中打开。" +
                    "适合需要反复使用、带交互与状态的内容；一次性文本回答不要建空间。" +
                    "修改已有空间前先 list/get 确认 id、revision 与现状，小改动用 patch_html/state_patch。" +
                    "【状态持久化——务必照此写】系统只持久化你显式传给 EtaSpace.setState(obj) 的 JSON 对象" +
                    "（≤256KB）；DOM 勾选、输入框文字、当前页码、滚动位置都不会自动保存！" +
                    "每次状态变化必须在事件处理中调用 setState，脚本初始化时用 EtaSpace.getState() 读回恢复界面。" +
                    "标准模板：let state=Object.assign({count:0},EtaSpace.getState());" +
                    "function render(){/* 按 state 渲染 DOM */}" +
                    "function save(){EtaSpace.setState(state);}" +
                    "btn.onclick=()=>{state.count++;save();render();};render();" +
                    "外部更新状态后页面会收到 window 的 'etaspace:state' 事件（detail 为最新 state 对象），" +
                    "建议监听并合并后 render，不要覆盖用户正在输入的未保存内容；" +
                    "也可用 EtaSpace.bindStore(defaultState, render) 自动完成读取/渲染/保存/外部更新重渲染。" +
                    "沙箱禁网络：页面不能自己联网取数，数据只能来自初始 state 或本工具后续 update/state_patch。",
                parameters = JSONObject()
                    .put("type", "object")
                    .put("properties", properties)
                    .put("required", JSONArray(listOf("action"))),
            ),
        )
    }
}
