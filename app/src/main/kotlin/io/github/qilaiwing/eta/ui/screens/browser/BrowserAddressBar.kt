package io.github.qilaiwing.eta.ui.screens.browser

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.itos.coui.backdrop.CouiBackdrop
import com.itos.coui.icons.CouiIcons
import com.itos.coui.shape.CouiShape
import io.github.qilaiwing.eta.R
import io.github.qilaiwing.eta.agent.browser.BrowserSessionSnapshot
import io.github.qilaiwing.eta.agent.browser.BrowserViewportMode
import io.github.qilaiwing.eta.ui.coui.EtaAnchoredMenu
import io.github.qilaiwing.eta.ui.coui.EtaGlassIconButton
import io.github.qilaiwing.eta.ui.coui.EtaIcon
import io.github.qilaiwing.eta.ui.coui.EtaIconSizes
import io.github.qilaiwing.eta.ui.coui.EtaIcons
import io.github.qilaiwing.eta.ui.coui.EtaMenuItem
import io.github.qilaiwing.eta.ui.coui.EtaText
import io.github.qilaiwing.eta.ui.coui.EtaTheme
import io.github.qilaiwing.eta.ui.coui.etaDockGlassSurface

/**
 * 内置浏览器顶栏（重设计）：与会话页顶栏/侧栏底栏同一 COUI 玻璃语言——
 * 返回/前进/刷新/更多为玻璃圆钮（拖动年糕形变、轮廓光开关跟随、demo 默认投影），
 * URL 为同规格玻璃胶囊（模型胶囊同高 40dp），聚焦编辑时两侧按钮收起、胶囊展开，
 * 胶囊内出现主色圆形提交钮；加载时顶栏下沿一条主色进度线。
 * [backdrop] 为页面底采样源（不含顶栏自身），玻璃材质据此采样。
 */
@Composable
internal fun BrowserAddressBar(
    snapshot: BrowserSessionSnapshot,
    address: TextFieldState,
    focused: Boolean,
    onFocusChange: (Boolean) -> Unit,
    actionPending: Boolean,
    authMode: Boolean = false,
    backdrop: CouiBackdrop? = null,
    onExit: () -> Unit,
    onGo: () -> Unit,
    onBack: () -> Unit,
    onForward: () -> Unit,
    onRefreshOrStop: () -> Unit,
    onToggleViewportMode: () -> Unit,
    onOpenExternal: () -> Unit,
    onClosePage: () -> Unit,
    onClearData: () -> Unit,
) {
    val colors = EtaTheme.colors
    val addressLabel = stringResource(R.string.browser_search_or_address)
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AnimatedVisibility(
                visible = !focused,
                enter = fadeIn() + expandHorizontally(),
                exit = fadeOut() + shrinkHorizontally(),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    EtaGlassIconButton(
                        onClick = if (snapshot.canGoBack) onBack else onExit,
                        backdrop = backdrop,
                        icon = CouiIcons.Filled.Back,
                        tint = colors.onSurface,
                        contentDescription = stringResource(
                            if (snapshot.canGoBack) R.string.browser_back else R.string.action_back,
                        ),
                        enabled = !snapshot.canGoBack || !actionPending,
                        size = 40.dp,
                        iconSize = EtaIconSizes.ListAction,
                    )
                    Spacer(Modifier.width(8.dp))
                    EtaGlassIconButton(
                        onClick = onForward,
                        backdrop = backdrop,
                        icon = EtaIcons.NextForward,
                        tint = colors.onSurface,
                        contentDescription = stringResource(R.string.browser_forward),
                        enabled = snapshot.canGoForward && !actionPending,
                        size = 40.dp,
                        iconSize = EtaIconSizes.ListAction,
                    )
                    Spacer(Modifier.width(8.dp))
                }
            }
            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(40.dp)
                    .etaDockGlassSurface(
                        backdrop = backdrop,
                        shape = CouiShape(20.dp, cornerWeight = 2f),
                        fallbackColor = colors.surfaceContainerHigh,
                        capsule = true,
                    )
                    .padding(start = 14.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                EtaIcon(
                    imageVector = if (snapshot.url.startsWith("https://")) EtaIcons.Lock else EtaIcons.GlobalVpn,
                    contentDescription = null,
                    modifier = Modifier.size(EtaIconSizes.Meta),
                    tint = colors.onSurfaceVariantSummary,
                )
                Spacer(Modifier.width(8.dp))
                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (address.text.isEmpty()) {
                        EtaText(
                            text = addressLabel,
                            style = EtaTheme.textStyles.body2,
                            color = colors.onSurfaceVariantSummary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    BasicTextField(
                        state = address,
                        lineLimits = TextFieldLineLimits.SingleLine,
                        textStyle = EtaTheme.textStyles.body2.copy(color = colors.onSurface),
                        cursorBrush = SolidColor(colors.primary),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text, imeAction = ImeAction.Go),
                        onKeyboardAction = { onGo() },
                        modifier = Modifier
                            .fillMaxWidth()
                            .semantics { contentDescription = addressLabel }
                            .onFocusChanged { onFocusChange(it.isFocused) },
                    )
                }
                BrowserSubmitAction(
                    focused = focused,
                    canSubmit = address.text.isNotBlank() && !actionPending,
                    onGo = onGo,
                )
            }
            AnimatedVisibility(
                visible = !focused,
                enter = fadeIn() + expandHorizontally(),
                exit = fadeOut() + shrinkHorizontally(),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Spacer(Modifier.width(8.dp))
                    BrowserRefreshButton(
                        loading = snapshot.isLoading,
                        enabled = snapshot.available && (snapshot.isLoading || !actionPending),
                        backdrop = backdrop,
                        onClick = onRefreshOrStop,
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            BrowserOverflowMenu(
                backdrop = backdrop,
                items = listOf(
                    EtaMenuItem(
                        value = 0,
                        text = stringResource(
                            if (snapshot.viewportMode == BrowserViewportMode.DESKTOP) {
                                R.string.browser_stage_mobile_mode
                            } else {
                                R.string.browser_stage_desktop_mode
                            },
                        ),
                        enabled = !actionPending,
                    ),
                    EtaMenuItem(
                        value = 1,
                        text = stringResource(R.string.browser_open_external),
                        enabled = !authMode &&
                            (snapshot.url.startsWith("http://") || snapshot.url.startsWith("https://")),
                    ),
                    EtaMenuItem(
                        value = 2,
                        text = stringResource(R.string.browser_close_page),
                        enabled = !authMode && snapshot.available && !actionPending,
                    ),
                    EtaMenuItem(
                        value = 3,
                        text = stringResource(R.string.browser_clear_shared_data),
                        enabled = !authMode && !actionPending,
                    ),
                ),
                onSelect = { index ->
                    when (index) {
                        0 -> onToggleViewportMode()
                        1 -> onOpenExternal()
                        2 -> onClosePage()
                        3 -> onClearData()
                    }
                },
            )
        }
        BrowserLoadingProgress(
            loading = snapshot.isLoading,
            progress = snapshot.progress,
        )
    }
}

/** 顶栏下沿加载进度线：宽度随 WebView progress 平滑推进，非加载时收起不占高。 */
@Composable
private fun BrowserLoadingProgress(loading: Boolean, progress: Int) {
    val fraction by animateFloatAsState(
        targetValue = if (loading) (progress.coerceIn(0, 100) / 100f).coerceAtLeast(0.08f) else 0f,
        animationSpec = tween(240),
        label = "browser_loading_progress",
    )
    Box(modifier = Modifier.fillMaxWidth().height(2.dp)) {
        if (fraction > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction)
                    .fillMaxHeight()
                    .background(EtaTheme.colors.primary),
            )
        }
    }
}

@Composable
private fun BrowserRefreshButton(
    loading: Boolean,
    enabled: Boolean,
    backdrop: CouiBackdrop?,
    onClick: () -> Unit,
) {
    val tint by animateColorAsState(
        targetValue = if (enabled) EtaTheme.colors.onSurface else EtaTheme.colors.disabledOnSecondaryVariant,
        animationSpec = tween(180),
        label = "browser_refresh_tint",
    )
    EtaGlassIconButton(
        onClick = onClick,
        backdrop = backdrop,
        icon = if (loading) EtaIcons.Close1 else EtaIcons.Refresh,
        tint = tint,
        contentDescription = stringResource(
            if (loading) R.string.browser_stop_loading else R.string.browser_refresh,
        ),
        enabled = enabled,
        size = 40.dp,
        iconSize = EtaIconSizes.ListAction,
    )
}

@Composable
private fun BrowserSubmitAction(
    focused: Boolean,
    canSubmit: Boolean,
    onGo: () -> Unit,
) {
    // 槽位固定 32dp，出现只淡入不挤压地址文本；主色圆钮与胶囊同语言。
    Box(modifier = Modifier.size(32.dp), contentAlignment = Alignment.Center) {
        AnimatedVisibility(
            visible = focused,
            enter = fadeIn(tween(180)),
            exit = fadeOut(tween(140)),
        ) {
            val colors = EtaTheme.colors
            val goDescription = stringResource(R.string.browser_search_or_address)
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(if (canSubmit) colors.primary else colors.surfaceContainerHighest)
                    .clickable(enabled = canSubmit, role = Role.Button, onClick = onGo)
                    .semantics {
                        contentDescription = goDescription
                    },
                contentAlignment = Alignment.Center,
            ) {
                EtaIcon(
                    imageVector = EtaIcons.NextForward,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = if (canSubmit) colors.onPrimary else colors.disabledOnSecondaryVariant,
                )
            }
        }
    }
}

@Composable
private fun BrowserOverflowMenu(
    backdrop: CouiBackdrop?,
    items: List<EtaMenuItem<Int>>,
    onSelect: (Int) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    EtaAnchoredMenu(
        expanded = expanded,
        onExpandedChange = { expanded = it },
        items = items,
        onItemClick = { item ->
            expanded = false
            if (item.enabled) onSelect(item.value)
        },
    ) { open ->
        EtaGlassIconButton(
            onClick = open,
            backdrop = backdrop,
            icon = EtaIcons.More,
            tint = EtaTheme.colors.onSurface,
            contentDescription = stringResource(R.string.action_more),
            size = 40.dp,
            iconSize = EtaIconSizes.ListAction,
        )
    }
}
