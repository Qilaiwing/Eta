package io.github.qilaiwing.eta.ui.components.chat

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.qilaiwing.eta.ui.coui.EtaColors
import io.github.qilaiwing.eta.ui.coui.EtaTheme
import io.github.qilaiwing.eta.ui.markdown.ANSWER_LINE_HEIGHT_SP
import io.github.qilaiwing.eta.ui.markdown.EditorialLineHeightStyle

internal const val AssistantContentTestTag = "assistant-content"
internal const val UserBubbleTestTag = "user-bubble"

// 用户气泡最大宽与上游一致：手机 316dp / 宽屏 520dp / 浮层 248dp。
// 助手回复无气泡、全宽正文，不使用这些上限。
internal val ChatBubblePhoneMaxWidth = 316.dp
internal val ChatBubbleWideMaxWidth = 520.dp
internal val ChatBubbleOverlayMaxWidth = 248.dp

internal data class ChatBubbleCornerTokens(
    val topStart: Dp,
    val topEnd: Dp,
    val bottomEnd: Dp,
    val bottomStart: Dp,
) {
    fun toShape(): RoundedCornerShape = RoundedCornerShape(
        topStart = topStart,
        topEnd = topEnd,
        bottomEnd = bottomEnd,
        bottomStart = bottomStart,
    )
}

/** 用户气泡靠右，右下角 4dp 收角，其余 22dp（浮层 14dp）。 */
internal val UserBubbleCorners = ChatBubbleCornerTokens(
    topStart = 22.dp,
    topEnd = 22.dp,
    bottomEnd = 4.dp,
    bottomStart = 22.dp,
)
internal val OverlayUserBubbleCorners = ChatBubbleCornerTokens(
    topStart = 14.dp,
    topEnd = 14.dp,
    bottomEnd = 4.dp,
    bottomStart = 14.dp,
)

internal val UserBubbleShape = UserBubbleCorners.toShape()
internal val OverlayUserBubbleShape = OverlayUserBubbleCorners.toShape()

// 用户气泡内边距：主界面 16x10.5，浮层 14x9。
internal val ChatBubblePaddingHorizontal = 16.dp
internal val ChatBubblePaddingVertical = 10.5.dp
internal val OverlayChatBubblePaddingHorizontal = 14.dp
internal val OverlayChatBubblePaddingVertical = 9.dp

internal fun userBubbleShape(assistantOverlay: Boolean): RoundedCornerShape =
    if (assistantOverlay) OverlayUserBubbleShape else UserBubbleShape

internal fun chatBubbleHorizontalPadding(assistantOverlay: Boolean): Dp =
    if (assistantOverlay) OverlayChatBubblePaddingHorizontal else ChatBubblePaddingHorizontal

internal fun chatBubbleVerticalPadding(assistantOverlay: Boolean): Dp =
    if (assistantOverlay) OverlayChatBubblePaddingVertical else ChatBubblePaddingVertical

internal fun chatBubbleTokenMaxWidth(
    assistantOverlay: Boolean,
    wideScreen: Boolean,
): Dp = when {
    assistantOverlay -> ChatBubbleOverlayMaxWidth
    wideScreen -> ChatBubbleWideMaxWidth
    else -> ChatBubblePhoneMaxWidth
}

internal data class ChatBubblePalette(
    val container: Color,
    val content: Color,
)

/** 浮层用户气泡固定灰底（与上游一致，不随主题容器色漂移）。 */
internal fun overlayUserBubbleColor(isDark: Boolean): Color =
    if (isDark) Color(0xFF37393D) else Color(0xFFE5E7EA)

/**
 * 用户气泡配色与上游一致：主界面 surfaceContainer 底 + onSurfaceContainer 文字；
 * 浮层固定灰底 + onSurface 文字。
 */
internal fun userBubblePalette(
    colors: EtaColors,
    assistantOverlay: Boolean = false,
    isDark: Boolean = false,
): ChatBubblePalette = if (assistantOverlay) {
    ChatBubblePalette(
        container = overlayUserBubbleColor(isDark),
        content = colors.onSurface,
    )
} else {
    ChatBubblePalette(
        container = colors.surfaceContainer,
        content = colors.onSurfaceContainer,
    )
}

/** 助手无气泡正文的纯文本样式（非 Markdown 路径）。 */
@Composable
internal fun answerBodyStyle(): TextStyle = EtaTheme.textStyles.body1.copy(
    lineHeight = ANSWER_LINE_HEIGHT_SP.sp,
    lineHeightStyle = EditorialLineHeightStyle,
)
