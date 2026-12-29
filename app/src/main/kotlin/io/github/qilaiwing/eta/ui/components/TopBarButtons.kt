package io.github.qilaiwing.eta.ui.components

import android.os.Build
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.itos.coui.button.Button
import com.itos.coui.button.CouiButtonStyle
import com.itos.coui.effect.CouiFloatingRenderer
import com.itos.coui.icon.Icon
import com.itos.coui.icons.CouiIcons
import com.itos.coui.theme.CouiTheme
import com.itos.coui.topappbar.CouiTopAppBarButtonDefaults
import com.itos.coui.topappbar.TopAppBarButton
import io.github.qilaiwing.eta.R
import io.github.qilaiwing.eta.ui.app.LocalShowTopBarBackButton
import io.github.qilaiwing.eta.ui.coui.EtaIcon
import io.github.qilaiwing.eta.ui.coui.EtaIconSizes
import io.github.qilaiwing.eta.ui.coui.EtaText
import io.github.qilaiwing.eta.ui.coui.EtaTheme
import io.github.qilaiwing.eta.ui.coui.isRobolectricRuntime

/**
 * 当前顶栏是否已提供 COUI 工具栏 backdrop 源（TopAppBarSurface / COUI TopAppBar 内部表面）。
 * COUI `TopAppBarButton` 在无源时抛 IllegalStateException，且其源 CompositionLocal 为
 * internal 无法直接探测，故由顶栏容器显式声明：渐进模糊开启的 TopBarBackdrop、
 * AdaptiveTopAppBar 本体、直接使用 COUI TopAppBar 的页面 provide true；
 * 关渐进模糊的纯色顶栏 provide false，按钮降级为 COUI Button（保留轮廓 shader）。
 */
internal val LocalEtaTopBarBackdropAvailable = staticCompositionLocalOf { false }

/** 在顶栏容器内声明工具栏 backdrop 源可用性，见 [LocalEtaTopBarBackdropAvailable]。 */
@Composable
internal fun ProvideEtaTopBarBackdrop(available: Boolean, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalEtaTopBarBackdropAvailable provides available, content = content)
}

/**
 * COUI 顶栏按钮统一入口：顶栏源可用、API 34+ 真机且浮动渲染器可创建时使用 COUI
 * [TopAppBarButton]（原生浮动材质、按压与轮廓光；[text] 为 40dp 胶囊文字钮变体）；
 * 其余情况（关渐进模糊、无顶栏源、Robolectric、渲染器限制）降级为 COUI [Button]：
 * 图标钮 Transparent 40dp，文字钮 Secondary 胶囊，均保留轮廓 shader 与语义，不抛异常。
 */
@Composable
internal fun EtaTopBarButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    text: Boolean = false,
    content: @Composable () -> Unit,
) {
    val guardedOnClick: () -> Unit = { if (enabled) onClick() }
    val backdropAvailable = LocalEtaTopBarBackdropAvailable.current
    val renderer = remember(backdropAvailable) {
        // COUI TopAppBarButton 默认构造浮动渲染器，其 Skia Mesh 在 Robolectric/Native 图形下不可用；
        // 仅在确有顶栏源且 API 34+ 时探测，避免无谓构造与低版本崩溃。
        if (backdropAvailable && Build.VERSION.SDK_INT >= 34 && !isRobolectricRuntime()) {
            runCatching { CouiFloatingRenderer.standalone() }.getOrNull()
        } else {
            null
        }
    }
    if (renderer != null) {
        // 采用 COUI demo 默认样式：材质与投影均用 CouiTopAppBarButtonDefaults
        // 默认值，不再清零投影。关轮廓光时 demo 靠默认投影预设（elevation 100、
        // 更深 alpha）与材质混色分离边界，按钮不与背景粘连。
        val baseStyle = CouiTopAppBarButtonDefaults.style()
        TopAppBarButton(
            modifier = modifier,
            onClick = guardedOnClick,
            enabled = enabled,
            text = text,
            renderer = renderer,
            style = baseStyle,
        ) {
            content()
        }
    } else if (text) {
        Button(
            modifier = modifier.widthIn(min = 60.dp).height(40.dp),
            onClick = guardedOnClick,
            enabled = enabled,
            dark = CouiTheme.isDark,
            style = CouiButtonStyle.Secondary,
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
        ) {
            content()
        }
    } else {
        Button(
            modifier = modifier.size(40.dp),
            onClick = guardedOnClick,
            enabled = enabled,
            dark = CouiTheme.isDark,
            style = CouiButtonStyle.Transparent,
            contentPadding = PaddingValues(0.dp),
        ) {
            content()
        }
    }
}

@Composable
internal fun EtaTopBarIconButton(
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    tint: Color = Color.Unspecified,
) {
    val resolvedTint = if (tint != Color.Unspecified) tint else CouiTheme.contentColor
    EtaTopBarButton(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
    ) {
        EtaIcon(
            imageVector = icon,
            contentDescription = contentDescription,
            modifier = Modifier.size(EtaIconSizes.Standard),
            tint = if (enabled) resolvedTint else resolvedTint.copy(alpha = 0.38f),
        )
    }
}

/**
 * 顶栏文字钮（40dp 胶囊）：[primary] 时文字用主题 primary（如社区目录「导入」），
 * 降级路径为 COUI Secondary 胶囊，轮廓与按压反馈保持一致。
 */
@Composable
internal fun EtaTopBarTextButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    primary: Boolean = false,
) {
    val colors = EtaTheme.colors
    val contentColor = when {
        !enabled -> colors.disabledOnSurface
        primary -> colors.primary
        else -> colors.onSurface
    }
    EtaTopBarButton(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        text = true,
    ) {
        EtaText(
            text = text,
            style = EtaTheme.textStyles.button,
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * 顶栏胶囊钮（40dp 胶囊，与左右 [EtaTopBarIconButton] 圆钮同高）：复合内容（品牌标 + 文字 + chevron 等）
 * 的顶栏入口使用，材质、轮廓光、底色与按压反馈与圆钮同源（见 [EtaTopBarButton] 的 text 变体），
 * 不要另走 COUI Button 次级配色或自建 backdrop 源，浅色下会与两侧按钮底色不一致。
 * [contentDescription] 与点击合并为同一语义节点（如模型名与思考档位只进描述、不显形）。
 */
@Composable
internal fun EtaTopBarCapsuleButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    contentDescription: String? = null,
    content: @Composable () -> Unit,
) {
    val descriptionModifier = if (contentDescription != null) {
        Modifier.semantics(mergeDescendants = true) {
            this.contentDescription = contentDescription
        }
    } else {
        Modifier
    }
    EtaTopBarButton(
        onClick = onClick,
        modifier = modifier.then(descriptionModifier),
        enabled = enabled,
        text = true,
    ) {
        content()
    }
}

/**
 * 二级页面统一 COUI 返回按钮，保持图标、语义、RTL 方向与点击区域一致；双栏详情根页可按需隐藏。
 */
@Composable
fun TopBarBackButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (!LocalShowTopBarBackButton.current) return
    val backDescription = stringResource(R.string.action_back)
    EtaTopBarButton(onClick = onClick, modifier = modifier) {
        Icon(
            imageVector = CouiIcons.Filled.Back,
            contentDescription = backDescription,
            modifier = Modifier.size(24.dp),
        )
    }
}

/**
 * COUI 顶栏动作按钮：统一 24.dp 图标尺寸，并在禁用态阻断点击与补齐无障碍语义。
 */
@Composable
internal fun TopBarActionButton(
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    tint: Color = Color.Unspecified,
) {
    EtaTopBarIconButton(
        icon = icon,
        contentDescription = contentDescription,
        onClick = onClick,
        modifier = modifier.semantics(mergeDescendants = true) { role = Role.Button },
        enabled = enabled,
        tint = tint,
    )
}
