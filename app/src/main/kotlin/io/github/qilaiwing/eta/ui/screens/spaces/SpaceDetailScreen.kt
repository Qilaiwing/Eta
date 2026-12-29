package io.github.qilaiwing.eta.ui.screens.spaces

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import com.itos.coui.button.CouiButtonStyle
import com.itos.coui.dialog.CouiDialogAction
import com.itos.coui.layout.Scaffold
import com.itos.coui.layout.rememberCouiImeInsets
import com.itos.coui.textfield.TextField
import com.itos.coui.theme.CouiTheme
import com.itos.coui.topappbar.CouiTopAppBarDefaults
import io.github.qilaiwing.eta.R
import io.github.qilaiwing.eta.agent.spaces.clearSpaceWebStorage
import io.github.qilaiwing.eta.data.model.Space
import io.github.qilaiwing.eta.data.repository.SpaceRepository
import io.github.qilaiwing.eta.ui.components.EtaTopBarCapsuleButton
import io.github.qilaiwing.eta.ui.components.ListEmptyState
import io.github.qilaiwing.eta.ui.components.TopBarActionButton
import io.github.qilaiwing.eta.ui.components.TopBarBackdrop
import io.github.qilaiwing.eta.ui.components.TopBarBackButton
import io.github.qilaiwing.eta.ui.components.couiAdaptiveTopBarInsets
import io.github.qilaiwing.eta.ui.components.couiHorizontalScaffoldInsets
import io.github.qilaiwing.eta.ui.coui.EtaAnchoredMenu
import io.github.qilaiwing.eta.ui.coui.EtaConfirmDialog
import io.github.qilaiwing.eta.ui.coui.EtaDialog
import io.github.qilaiwing.eta.ui.coui.EtaDivider
import androidx.compose.foundation.layout.Column
import io.github.qilaiwing.eta.ui.coui.EtaIcon
import io.github.qilaiwing.eta.ui.coui.EtaIcons
import io.github.qilaiwing.eta.ui.coui.EtaMenuItem
import io.github.qilaiwing.eta.ui.coui.EtaText
import io.github.qilaiwing.eta.ui.coui.EtaTheme
import io.github.qilaiwing.eta.ui.layout.horizontalCutoutPadding
import kotlinx.coroutines.launch

/**
 * 空间详情：沙箱 WebView 渲染 Agent 生成的 HTML，顶栏居中标题 + 更多菜单
 * （在会话中继续修改 / 全屏 / 重命名 / 删除确认）。
 *
 * 全屏为沉浸式：隐藏系统栏与顶栏、WebView 占满内容区；退出方式为右上角悬浮
 * 「退出全屏」胶囊、系统返回（先退出全屏、不离页）与边缘滑动临时呼出系统栏。
 * 切后台（ON_PAUSE）恢复系统栏、回前台（ON_RESUME）与旋转后重申隐藏；
 * 离开页面（组合销毁）无条件恢复系统栏与默认手势行为。
 *
 * WebView 沙箱/桥/导航/弹窗/宿主动作全部在 SpaceWebViewHost 收口；
 * 本页收集数据层单一数据源 [SpaceRepository.observe] 的 StateFlow
 * （同 spaceId 全应用单实例）并把最新 Space 与该 StateFlow 一起传给
 * 宿主：外部 state 变化由宿主以 etaspace:state 事件推送不重载、
 * html 变化才重载文档、主题变化只推 CSS 变量，避免丢正在输入的现场。
 * 空间被外部删除时 StateFlow 发射 null，本页显示「空间不存在」空态
 * 并退出全屏，不崩溃也不强行离页（顶栏返回仍可用）。
 *
 * [onOpenChat] 为 EtaSpace.call("open_chat", {text}) 的跳回对话通道，
 * 由 AgentAppRoot 接到来源会话/新会话并预填输入栏（不自动发送）；
 * 未接线时回退到 [onContinueInChat]。
 */
@Composable
internal fun SpaceDetailScreen(
    spaceId: String,
    onBack: () -> Unit,
    onContinueInChat: (Space) -> Unit,
    modifier: Modifier = Modifier,
    onOpenChat: ((Space, String) -> Unit)? = null,
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    // 数据层单一数据源：同 id 单实例 StateFlow，详情 UI 与宿主桥共用，
    // 桥 getState/真实 revision 都以它为准（见 SpaceWebViewHost）。
    val spaceFlow = remember(context, spaceId) {
        SpaceRepository.observe(context, spaceId)
    }
    val space by spaceFlow.collectAsStateWithLifecycle()
    // StateFlow 初值 null 与「空间已删除/不存在」同形：null 时直查一次
    // 仓库确认，查不到才算 loaded 的空态，避免首帧误报不存在。
    var confirmedMissing by remember(spaceId) { mutableStateOf(false) }
    val loaded = space != null || confirmedMissing
    var showMenu by remember { mutableStateOf(false) }
    var showRename by remember { mutableStateOf(false) }
    var showDelete by remember { mutableStateOf(false) }
    // rememberSaveable：旋转不重建 Activity 时状态本就保留，进程回收重建后也回到全屏，
    // 系统栏由下方 effect 按状态重申，避免「顶栏已藏、系统栏却在」的半吊子状态。
    var isFullscreen by rememberSaveable(spaceId) { mutableStateOf(false) }

    // 真正打开时记一次 last_opened_at（只供列表排序、不 bump revision）；
    // 以 spaceId 为 key，重组/旋转不重复刷，换空间才再记。
    LaunchedEffect(spaceId) {
        SpaceRepository.markOpened(context, spaceId)
    }
    LaunchedEffect(space) {
        confirmedMissing = if (space == null) {
            SpaceRepository.get(context, spaceId) == null
        } else {
            false
        }
    }

    val current = space

    // 空间被删除/不存在时自动退出全屏，空态回到带顶栏的普通页面。
    LaunchedEffect(loaded, current?.id) {
        if (loaded && current == null) isFullscreen = false
    }

    val activity = context.findActivity()
    val lifecycleOwner = LocalLifecycleOwner.current
    val orientation = LocalConfiguration.current.orientation
    // 进入/退出全屏与旋转（Activity 声明 configChanges 不重建）后重申系统栏状态；
    // 非全屏时 show 为幂等恢复，保证任何路径下系统栏都与顶栏可见性一致。
    LaunchedEffect(activity, isFullscreen, orientation) {
        activity?.setSpaceSystemBarsVisible(visible = !isFullscreen)
    }
    // 切后台先恢复系统栏（最近任务/其他窗口不被沉浸状态污染），回前台再隐藏。
    DisposableEffect(activity, lifecycleOwner, isFullscreen) {
        if (activity == null || !isFullscreen) {
            onDispose { }
        } else {
            val observer = LifecycleEventObserver { _, event ->
                when (event) {
                    Lifecycle.Event.ON_PAUSE ->
                        activity.setSpaceSystemBarsVisible(visible = true)
                    Lifecycle.Event.ON_RESUME ->
                        activity.setSpaceSystemBarsVisible(visible = false)
                    else -> Unit
                }
            }
            lifecycleOwner.lifecycle.addObserver(observer)
            onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
        }
    }
    // 离开页面无条件恢复（含全屏中被外部导航带走、Activity 重建换窗的情形）。
    DisposableEffect(activity) {
        onDispose { activity?.setSpaceSystemBarsVisible(visible = true) }
    }
    // 全屏中系统返回先退出全屏、不离页；非全屏时不拦截，交回导航返回。
    val fullscreenBackState = rememberNavigationEventState(NavigationEventInfo.None)
    NavigationBackHandler(
        state = fullscreenBackState,
        isBackEnabled = isFullscreen,
        onBackCompleted = { isFullscreen = false },
    )

    val surfaceColor = EtaTheme.colors.surface
    val imeInsets = rememberCouiImeInsets()
    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .background(surfaceColor)
            .windowInsetsPadding(imeInsets),
        containerColor = surfaceColor,
        windowInsets = couiHorizontalScaffoldInsets(),
        topBar = {
            if (!isFullscreen) {
                SpaceCenteredTopBar(
                    title = current?.title ?: stringResource(R.string.space_title),
                    onBack = onBack,
                    actions = {
                        if (current != null) {
                            SpaceOverflowMenu(
                                expanded = showMenu,
                                onExpandedChange = { showMenu = it },
                                onContinue = { onContinueInChat(current) },
                                onFullscreen = { isFullscreen = true },
                                onRename = { showRename = true },
                                onDelete = { showDelete = true },
                            )
                        }
                    },
                )
            }
        },
    ) { padding ->
        val layoutDirection = LocalLayoutDirection.current
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(
                    start = padding.calculateStartPadding(layoutDirection),
                    top = padding.calculateTopPadding(),
                    end = padding.calculateEndPadding(layoutDirection),
                ),
        ) {
            when {
                current != null -> SpaceWebView(
                    space = current,
                    spaceFlow = spaceFlow,
                    onOpenChat = { text ->
                        val openChat = onOpenChat
                        if (openChat != null) {
                            openChat(current, text)
                        } else {
                            onContinueInChat(current)
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                )
                loaded -> ListEmptyState(
                    title = stringResource(R.string.space_not_found),
                    imageVector = EtaIcons.Widget,
                    modifier = Modifier.align(Alignment.Center),
                )
                else -> Box(modifier = Modifier.fillMaxSize())
            }
            if (isFullscreen) {
                SpaceExitFullscreenButton(
                    onClick = { isFullscreen = false },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .horizontalCutoutPadding()
                        .padding(12.dp),
                )
            }
        }
    }

    val renameInputState = remember(current?.id, showRename) {
        TextFieldState(current?.title.orEmpty())
    }
    EtaDialog(
        visible = showRename && current != null,
        title = stringResource(R.string.space_rename),
        onDismissRequest = { showRename = false },
        confirmAction = CouiDialogAction(
            text = stringResource(R.string.action_save),
            enabled = renameInputState.text.isNotBlank() && current != null,
            style = CouiButtonStyle.Primary,
            onClick = {
                val target = current
                showRename = false
                if (target != null) {
                    scope.launch {
                        SpaceRepository.rename(context, target.id, renameInputState.text.toString())
                    }
                }
            },
        ),
        dismissAction = CouiDialogAction(
            text = stringResource(R.string.action_cancel),
            onClick = { showRename = false },
        ),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            TextField(
                state = renameInputState,
                minLines = 1,
                maxLines = 1,
                title = stringResource(R.string.space_rename_hint),
                modifier = Modifier.fillMaxWidth(),
            )
            EtaDivider()
        }
    }

    EtaConfirmDialog(
        visible = showDelete && current != null,
        title = stringResource(R.string.space_delete_title),
        message = stringResource(R.string.space_delete_message),
        confirmText = stringResource(R.string.action_delete),
        cancelText = stringResource(R.string.action_cancel),
        destructive = true,
        onDismissRequest = { showDelete = false },
        onConfirm = {
            val target = current
            showDelete = false
            if (target != null) {
                scope.launch {
                    if (SpaceRepository.delete(context, target.id)) {
                        // 清该空间 origin 的 DOM storage，防同 id 重建读到旧数据。
                        clearSpaceWebStorage(target.id)
                    }
                    Toast.makeText(
                        context,
                        resources.getString(R.string.space_deleted),
                        Toast.LENGTH_SHORT,
                    ).show()
                    onBack()
                }
            }
        },
    )
}

private enum class SpaceMenuAction { Continue, Fullscreen, Rename, Delete }

@Composable
private fun SpaceOverflowMenu(
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    onContinue: () -> Unit,
    onFullscreen: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
) {
    val items = listOf(
        EtaMenuItem(
            value = SpaceMenuAction.Continue,
            text = stringResource(R.string.space_continue_in_chat),
            icon = EtaIcons.NewMessage,
        ),
        EtaMenuItem(
            value = SpaceMenuAction.Fullscreen,
            text = stringResource(R.string.space_fullscreen),
            icon = EtaIcons.FullScreen,
        ),
        EtaMenuItem(
            value = SpaceMenuAction.Rename,
            text = stringResource(R.string.space_rename),
            icon = EtaIcons.Edit,
        ),
        EtaMenuItem(
            value = SpaceMenuAction.Delete,
            text = stringResource(R.string.action_delete),
            icon = EtaIcons.Delete,
        ),
    )
    EtaAnchoredMenu(
        expanded = expanded,
        onExpandedChange = onExpandedChange,
        items = items,
        onItemClick = { item ->
            onExpandedChange(false)
            when (item.value) {
                SpaceMenuAction.Continue -> onContinue()
                SpaceMenuAction.Fullscreen -> onFullscreen()
                SpaceMenuAction.Rename -> onRename()
                SpaceMenuAction.Delete -> onDelete()
            }
        },
    ) { open ->
        TopBarActionButton(
            icon = EtaIcons.More,
            contentDescription = stringResource(R.string.action_more),
            onClick = open,
        )
    }
}

/**
 * 空间详情居中顶栏：左右各留 40dp 等宽槽（返回钮隐藏/菜单缺席时槽位仍占位），
 * 标题在安全区内严格居中、单行省略；高度与标题样式取 COUI 紧凑顶栏默认值，
 * 背景渐进模糊与顶栏按钮材质由 [TopBarBackdrop] 提供（与首页自定义顶栏同路）。
 */
@Composable
private fun SpaceCenteredTopBar(
    title: String,
    onBack: () -> Unit,
    actions: @Composable () -> Unit,
) {
    val titleColor = CouiTopAppBarDefaults.colors(dark = CouiTheme.isDark).titleColor
    TopBarBackdrop(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(couiAdaptiveTopBarInsets())
                .height(CouiTopAppBarDefaults.height)
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier.size(40.dp),
                contentAlignment = Alignment.Center,
            ) {
                TopBarBackButton(onClick = onBack)
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                BasicText(
                    text = title,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = CouiTopAppBarDefaults.titleTextStyle().copy(
                        color = titleColor,
                        textAlign = TextAlign.Center,
                    ),
                    modifier = Modifier.semantics { heading() },
                )
            }
            Box(
                modifier = Modifier.size(40.dp),
                contentAlignment = Alignment.Center,
            ) {
                actions()
            }
        }
    }
}

/** 全屏悬浮退出胶囊：常驻右上角保证可发现（系统返回与边缘呼出系统栏为另外两条退出路径）。 */
@Composable
private fun SpaceExitFullscreenButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val exitText = stringResource(R.string.space_exit_fullscreen)
    EtaTopBarCapsuleButton(
        onClick = onClick,
        modifier = modifier,
        contentDescription = exitText,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            EtaIcon(
                imageVector = EtaIcons.FullscreenExit,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                tint = EtaTheme.colors.onSurface,
            )
            Spacer(modifier = Modifier.width(6.dp))
            EtaText(
                text = exitText,
                style = EtaTheme.textStyles.button,
                color = EtaTheme.colors.onSurface,
                maxLines = 1,
            )
        }
    }
}

/**
 * 沉浸式系统栏开关：隐藏时边缘滑动仅临时呼出（自动再藏），恢复时回到默认
 * 滑动呼出并常驻。主窗口无其他代码改 systemBarsBehavior，恢复值即默认值。
 */
private fun Activity.setSpaceSystemBarsVisible(visible: Boolean) {
    val controller = WindowCompat.getInsetsController(window, window.decorView)
    if (visible) {
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_BARS_BY_SWIPE
        controller.show(WindowInsetsCompat.Type.systemBars())
    } else {
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())
    }
}

private fun Context.findActivity(): Activity? {
    var current: Context = this
    while (current is ContextWrapper) {
        if (current is Activity) return current
        current = current.baseContext
    }
    return null
}
