package io.github.qilaiwing.eta.ui.components
import io.github.qilaiwing.eta.ui.coui.EtaIconCategory
import io.github.qilaiwing.eta.ui.coui.EtaIcons
import androidx.compose.ui.graphics.vector.ImageVector

/**
 * 工具活动图标映射：按工具语义选字形，不按动作动词一律放大镜——
 * 搜索类按搜索对象区分（网页=地球、文件=文件夹、个人=人、应用=网格），
 * 点击类用光标、长按保留震动、滑动/滚动用上下双箭头、终端用终端字形；
 * 仅无更贴切字形时才借用（如网页阅读与漫画共用书本、呈现/打开链接共用转发箭头）。
 */
internal fun iconForTool(toolId: String): ImageVector = when (toolId) {
    "observe", "observe_screen" -> EtaIcons.Scan
    "click", "tap", "tap_element" -> EtaIcons.Cursor
    "tap_area" -> EtaIcons.Location
    "long_press", "long_press_element" -> EtaIcons.HapticIntensity
    "swipe" -> EtaIcons.SwapVert
    "scroll", "scroll_element" -> EtaIcons.SwapVert
    "clipboard", "paste_text" -> EtaIcons.Paste
    "get_clipboard", "set_clipboard" -> EtaIcons.Paste
    "type_text", "input_text" -> EtaIcons.Keyboard
    "replace_text" -> EtaIcons.Replace
    "clear_text" -> EtaIcons.Clear
    "wait", "wait_text", "wait_for_text", "wait_for_package" -> EtaIcons.Waiting
    "search_apps" -> EtaIcons.GridView
    "get_current_context" -> EtaIcons.MyDevice
    "open_app", "launch_app" -> EtaIcons.GridView
    "open_uri" -> EtaIcons.Forward
    "app_functions" -> EtaIcons.Widget
    "browser_use", "网页浏览", "網頁瀏覽", "Web browsing", "Browse web" -> EtaIcons.GlobalVpn
    "web_search", "web_search_call", "网页搜索", "網頁搜尋", "Web search" -> EtaIcons.GlobalVpn
    "browser_read" -> EtaIcons.BookCourseSchedule
    "fetch_url" -> EtaIcons.Document
    "browser_interact" -> EtaIcons.Cursor
    "browser_screenshot" -> EtaIcons.ScreenCapture
    "file_search", "file_search_call", "文件搜索", "檔案搜尋", "File search" -> EtaIcons.Folder
    "code_interpreter", "code_interpreter_call", "代码执行", "程式碼執行", "Code execution", "Code interpreter" ->
        EtaIcons.Processor
    "computer", "computer_call", "计算机操作", "電腦操作", "Computer use" -> EtaIcons.Computer
    "jm_manga" -> EtaIcons.BookCourseSchedule
    "pixiv" -> EtaIcons.Image
    "space" -> EtaIcons.Widget
    "image_generation", "image_generation_call", "generate_image", "图像生成", "影像生成", "圖片生成", "Image generation" ->
        EtaIcons.Image
    "mcp_call", "MCP 工具", "MCP tool" -> EtaIcons.MoreConnections
    "memory_get", "memory_write", "character_memory_get", "character_memory_write",
    "mind_read", "mind_update",
        -> EtaIcons.MemoryFunction
    "mind_write_brief" -> EtaIcons.Document
    "mind_forget" -> EtaIcons.Clear
    "release_gui" -> EtaIcons.MyDevice
    "present_to_user" -> EtaIcons.Forward
    "press_key" -> EtaIcons.Keyboard
    "open_system_panel" -> EtaIcons.SmallWindow
    "read_image" -> EtaIcons.Image
    "skills_list", "skills_read", "skills_read_resource",
    "skills_list_curated", "skills_inspect_github", "skills_install_from_github",
        -> EtaIcons.Widget
    "device_info", "device_status", "set_device_state", "get_device_environment" ->
        EtaIcons.MyDevice
    "device_control", "get_setting", "set_setting" -> EtaIcons.Settings
    "calendar", "search_calendar_events" -> EtaIcons.Date
    "alarm", "set_alarm", "set_timer", "list_alarms", "list_active_timers" ->
        EtaIcons.Alarm
    "note", "search_notes", "search_coloros_notes" -> EtaIcons.Notes
    "personal_search" -> EtaIcons.Person
    "personal_activity", "get_health_summary", "recent_app_activity", "app_usage_summary" ->
        EtaIcons.DigitalStatistics
    "read_credentials", "read_sms_code" -> EtaIcons.Key
    "network_info", "wifi_credentials" -> EtaIcons.Wlan
    "media_control" -> EtaIcons.Play
    "set_volume" -> EtaIcons.VolumeUp
    "top_memory_apps", "top_storage_apps" -> EtaIcons.Layers
    "recent_notifications", "search_notification_history" -> EtaIcons.Notifications
    "inspect_app", "app_inspect", "app_state_control" -> EtaIcons.Security
    "get_logcat" -> EtaIcons.File
    "get_current_location", "search_saved_places" -> EtaIcons.Location
    "search_contacts" -> EtaIcons.Contacts
    "search_call_history" -> EtaIcons.Phone
    "search_messages" -> EtaIcons.Annotation
    "search_media", "search_qq_chat_images", "search_wechat_chat_images" ->
        EtaIcons.Image
    "search_audio" -> EtaIcons.Music
    "search_recordings", "search_coloros_recordings", "search_recording_summaries" ->
        EtaIcons.Mic
    "search_files" -> EtaIcons.Folder
    "search_downloads" -> EtaIcons.Download
    "search_clipboard_history" -> EtaIcons.Paste
    "search_system_memories", "search_coloros_memories" -> EtaIcons.MemoryFunction
    "search_personal_orders" -> EtaIcons.Store
    "terminal", "terminal_job", "terminal_daemon", "run_command" -> EtaIcons.Terminal
    "subagent", "subagent_profile" -> EtaIcons.SharedMembers
    "update_task_list" -> EtaIcons.Tasks
    "ask_user_question" -> EtaIcons.Annotation
    "read_file", "stat_file" -> EtaIcons.File
    "write_file", "edit_file" -> EtaIcons.Edit
    "list_directory", "glob_files", "grep_files" -> EtaIcons.Folder
    else -> when {
        toolId in io.github.qilaiwing.eta.agent.context.PersonalSearchTools.names -> EtaIcons.DigitalStatistics
        toolId in io.github.qilaiwing.eta.agent.model.catalog.AgentPhoneToolCatalog.names -> when {
            "calendar" in toolId -> EtaIcons.Date
            "alarm" in toolId -> EtaIcons.Alarm
            "note" in toolId -> EtaIcons.Notes
            else -> EtaIcons.MyDevice
        }
        toolId.startsWith("mcp_") -> EtaIcons.MoreConnections
        else -> EtaIcons.Maintenance
    }
}

/**
 * 工具活动类别色映射：与 [iconForTool] 同分支顺序维护（新增工具两处同步），
 * 按工具域分组取 [EtaIconCategory] 饱和色，供时间线完成态节点、折叠头与
 * 工具摘要胶囊着色；运行/失败态仍用 primary/error 状态色，不走类别色。
 *
 * 分组：设备/GUI 操作=Assistant 青、浏览器/网页=Model 蓝、文件/终端/代码=Tool 橙、
 * 记忆/个人数据=Memory 青绿、媒体/生图/漫画/Pixiv/空间与 MCP/技能扩展=Extension 紫、
 * 系统/权限/应用透视=Permission 绿、通讯=General 靛、未知工具兜底 Neutral。
 */
internal fun categoryForTool(toolId: String): EtaIconCategory = when (toolId) {
    "observe", "observe_screen" -> EtaIconCategory.Assistant
    "click", "tap", "tap_element" -> EtaIconCategory.Assistant
    "tap_area" -> EtaIconCategory.Assistant
    "long_press", "long_press_element" -> EtaIconCategory.Assistant
    "swipe" -> EtaIconCategory.Assistant
    "scroll", "scroll_element" -> EtaIconCategory.Assistant
    "clipboard", "paste_text" -> EtaIconCategory.Assistant
    "get_clipboard", "set_clipboard" -> EtaIconCategory.Assistant
    "type_text", "input_text" -> EtaIconCategory.Assistant
    "replace_text" -> EtaIconCategory.Assistant
    "clear_text" -> EtaIconCategory.Assistant
    "wait", "wait_text", "wait_for_text", "wait_for_package" -> EtaIconCategory.Assistant
    "search_apps" -> EtaIconCategory.Assistant
    "get_current_context" -> EtaIconCategory.Assistant
    "open_app", "launch_app" -> EtaIconCategory.Assistant
    "open_uri" -> EtaIconCategory.Assistant
    "app_functions" -> EtaIconCategory.Assistant
    "browser_use", "网页浏览", "網頁瀏覽", "Web browsing", "Browse web" -> EtaIconCategory.Model
    "web_search", "web_search_call", "网页搜索", "網頁搜尋", "Web search" -> EtaIconCategory.Model
    "browser_read" -> EtaIconCategory.Model
    "fetch_url" -> EtaIconCategory.Model
    "browser_interact" -> EtaIconCategory.Model
    "browser_screenshot" -> EtaIconCategory.Model
    "file_search", "file_search_call", "文件搜索", "檔案搜尋", "File search" -> EtaIconCategory.Tool
    "code_interpreter", "code_interpreter_call", "代码执行", "程式碼執行", "Code execution", "Code interpreter" ->
        EtaIconCategory.Tool
    "computer", "computer_call", "计算机操作", "電腦操作", "Computer use" -> EtaIconCategory.Tool
    "jm_manga" -> EtaIconCategory.Extension
    "pixiv" -> EtaIconCategory.Extension
    "space" -> EtaIconCategory.Extension
    "image_generation", "image_generation_call", "generate_image", "图像生成", "影像生成", "圖片生成", "Image generation" ->
        EtaIconCategory.Extension
    "mcp_call", "MCP 工具", "MCP tool" -> EtaIconCategory.Extension
    "memory_get", "memory_write", "character_memory_get", "character_memory_write",
    "mind_read", "mind_update", "mind_write_brief", "mind_forget" ->
        EtaIconCategory.Memory
    "release_gui" -> EtaIconCategory.Assistant
    "present_to_user" -> EtaIconCategory.General
    "press_key" -> EtaIconCategory.Assistant
    "open_system_panel" -> EtaIconCategory.Assistant
    "read_image" -> EtaIconCategory.Extension
    "skills_list", "skills_read", "skills_read_resource",
    "skills_list_curated", "skills_inspect_github", "skills_install_from_github",
        -> EtaIconCategory.Extension
    "device_info", "device_status", "set_device_state", "get_device_environment" ->
        EtaIconCategory.Permission
    "device_control", "get_setting", "set_setting" -> EtaIconCategory.Permission
    "calendar", "search_calendar_events" -> EtaIconCategory.Memory
    "alarm", "set_alarm", "set_timer", "list_alarms", "list_active_timers" ->
        EtaIconCategory.Memory
    "note", "search_notes", "search_coloros_notes" -> EtaIconCategory.Memory
    "personal_search" -> EtaIconCategory.Memory
    "personal_activity", "get_health_summary", "recent_app_activity", "app_usage_summary" ->
        EtaIconCategory.Memory
    "read_credentials", "read_sms_code" -> EtaIconCategory.Permission
    "network_info", "wifi_credentials" -> EtaIconCategory.Permission
    "media_control" -> EtaIconCategory.Assistant
    "set_volume" -> EtaIconCategory.Assistant
    "top_memory_apps", "top_storage_apps" -> EtaIconCategory.Permission
    "recent_notifications", "search_notification_history" -> EtaIconCategory.Memory
    "inspect_app", "app_inspect", "app_state_control" -> EtaIconCategory.Permission
    "get_logcat" -> EtaIconCategory.Tool
    "get_current_location", "search_saved_places" -> EtaIconCategory.Memory
    "search_contacts" -> EtaIconCategory.General
    "search_call_history" -> EtaIconCategory.General
    "search_messages" -> EtaIconCategory.General
    "search_media", "search_qq_chat_images", "search_wechat_chat_images" ->
        EtaIconCategory.Extension
    "search_audio" -> EtaIconCategory.Extension
    "search_recordings", "search_coloros_recordings", "search_recording_summaries" ->
        EtaIconCategory.Extension
    "search_files" -> EtaIconCategory.Tool
    "search_downloads" -> EtaIconCategory.Tool
    "search_clipboard_history" -> EtaIconCategory.Memory
    "search_system_memories", "search_coloros_memories" -> EtaIconCategory.Memory
    "search_personal_orders" -> EtaIconCategory.Memory
    "terminal", "terminal_job", "terminal_daemon", "run_command" -> EtaIconCategory.Tool
    "subagent", "subagent_profile" -> EtaIconCategory.Model
    "update_task_list" -> EtaIconCategory.General
    "ask_user_question" -> EtaIconCategory.General
    "read_file", "stat_file" -> EtaIconCategory.Tool
    "write_file", "edit_file" -> EtaIconCategory.Tool
    "list_directory", "glob_files", "grep_files" -> EtaIconCategory.Tool
    else -> when {
        toolId in io.github.qilaiwing.eta.agent.context.PersonalSearchTools.names ->
            EtaIconCategory.Memory
        toolId in io.github.qilaiwing.eta.agent.model.catalog.AgentPhoneToolCatalog.names -> when {
            "calendar" in toolId -> EtaIconCategory.Memory
            "alarm" in toolId -> EtaIconCategory.Memory
            "note" in toolId -> EtaIconCategory.Memory
            else -> EtaIconCategory.Assistant
        }
        toolId.startsWith("mcp_") -> EtaIconCategory.Extension
        else -> EtaIconCategory.Neutral
    }
}
