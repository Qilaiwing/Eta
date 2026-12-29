package io.github.qilaiwing.eta.ui.screens.settings

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.itos.coui.shape.CouiShape
import io.github.qilaiwing.eta.BuildConfig
import io.github.qilaiwing.eta.R
import io.github.qilaiwing.eta.data.update.AppLatestRelease
import io.github.qilaiwing.eta.data.update.AppUpdateChecker
import io.github.qilaiwing.eta.ui.components.ScaffoldPage
import io.github.qilaiwing.eta.ui.components.rememberSteppedPhase
import io.github.qilaiwing.eta.ui.coui.EtaConfirmDialog
import io.github.qilaiwing.eta.ui.coui.EtaDivider
import io.github.qilaiwing.eta.ui.coui.EtaIcon
import io.github.qilaiwing.eta.ui.coui.EtaIconCategory
import io.github.qilaiwing.eta.ui.coui.EtaIconSizes
import io.github.qilaiwing.eta.ui.coui.EtaIcons
import io.github.qilaiwing.eta.ui.coui.EtaInfoItem
import io.github.qilaiwing.eta.ui.coui.EtaItemValue
import io.github.qilaiwing.eta.ui.coui.EtaNavItem
import io.github.qilaiwing.eta.ui.coui.EtaSettingsGroup
import io.github.qilaiwing.eta.ui.coui.EtaText
import io.github.qilaiwing.eta.ui.coui.EtaTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 关于页：仿 COUI demo「关于此示例」形态——Hero 卡（纯文字排版 + Canvas 光晕网格，无 logo 图）
 * + 无标题信息组（标题左 / 值右）+ 操作组。Eta 内容填充，检查更新/反馈/源代码指向 Qilaiwing/Eta，上游行外链 Mangi-11/Eta，致谢行外链 ZhengNan-dev/eta-flat（应用透视移植来源）。
 */
@Composable
internal fun AboutScreen(
    context: Context,
    onBack: () -> Unit,
) {
    val coroutineScope = rememberCoroutineScope()
    val appVersionName = BuildConfig.VERSION_NAME
    val appVersionSummary = "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})"
    val openUrl: (String) -> Unit = { url ->
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    }
    var checkingUpdate by remember { mutableStateOf(false) }
    var availableUpdate by remember { mutableStateOf<AppLatestRelease?>(null) }
    var retainedUpdate by remember { mutableStateOf<AppLatestRelease?>(null) }
    if (availableUpdate != null) retainedUpdate = availableUpdate
    val checkForUpdate: () -> Unit = {
        if (!checkingUpdate) {
            checkingUpdate = true
            coroutineScope.launch {
                val release = runCatching {
                    withContext(Dispatchers.IO) { AppUpdateChecker.fetchLatest() }
                }.getOrNull()
                checkingUpdate = false
                when {
                    release == null -> Toast.makeText(
                        context.applicationContext,
                        context.getString(R.string.ui_update_check_failed),
                        Toast.LENGTH_SHORT,
                    ).show()
                    AppUpdateChecker.isNewer(release.version, appVersionName) -> availableUpdate = release
                    else -> Toast.makeText(
                        context.applicationContext,
                        context.getString(R.string.ui_update_already_latest),
                        Toast.LENGTH_SHORT,
                    ).show()
                }
            }
        }
    }

    ScaffoldPage(
        title = stringResource(R.string.ui_about_bed172),
        onBack = onBack,
        overlay = {
            val activeUpdate = availableUpdate ?: retainedUpdate
            EtaConfirmDialog(
                visible = availableUpdate != null,
                title = stringResource(R.string.ui_update_available_title),
                message = activeUpdate?.let { update ->
                    stringResource(R.string.ui_update_available_message, update.version, appVersionName)
                },
                confirmText = stringResource(R.string.ui_update_go_download),
                confirmEnabled = activeUpdate != null,
                onConfirm = {
                    val target = activeUpdate
                    availableUpdate = null
                    if (target != null) openUrl(target.url)
                },
                onDismissRequest = { availableUpdate = null },
                cancelText = stringResource(R.string.action_cancel),
            )
        },
    ) {
        item(key = "about_hero") {
            AboutHero(versionName = appVersionName)
        }
        item(key = "about_info") {
            EtaSettingsGroup {
                EtaInfoItem(
                    title = stringResource(R.string.ui_about_version_title),
                    trailing = {
                        EtaItemValue(
                            text = appVersionSummary,
                            modifier = Modifier.widthIn(max = 162.dp),
                        )
                    },
                )
                EtaDivider()
                EtaInfoItem(
                    title = stringResource(R.string.ui_about_package_title),
                    trailing = {
                        EtaItemValue(
                            text = context.packageName,
                            modifier = Modifier.widthIn(max = 200.dp),
                        )
                    },
                )
                EtaDivider()
                EtaNavItem(
                    title = stringResource(R.string.ui_about_upstream_title),
                    showChevron = false,
                    trailing = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            EtaItemValue(
                                text = stringResource(R.string.ui_about_upstream_value),
                                modifier = Modifier.widthIn(max = 162.dp),
                            )
                            Spacer(Modifier.width(4.dp))
                            EtaIcon(
                                imageVector = EtaIcons.OpenInNew,
                                contentDescription = stringResource(R.string.ui_about_upstream_title),
                                tint = EtaTheme.colors.onSurfaceVariantSummary,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    },
                    onClick = { openUrl("https://github.com/Mangi-11/Eta") },
                )
                EtaDivider()
                EtaNavItem(
                    title = stringResource(R.string.ui_about_eta_flat_title),
                    summary = stringResource(R.string.ui_about_eta_flat_summary),
                    showChevron = false,
                    trailing = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            EtaItemValue(
                                text = stringResource(R.string.ui_about_eta_flat_value),
                                modifier = Modifier.widthIn(max = 162.dp),
                            )
                            Spacer(Modifier.width(4.dp))
                            EtaIcon(
                                imageVector = EtaIcons.OpenInNew,
                                contentDescription = stringResource(R.string.ui_about_eta_flat_title),
                                tint = EtaTheme.colors.onSurfaceVariantSummary,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    },
                    onClick = { openUrl("https://github.com/ZhengNan-dev/eta-flat") },
                )
                EtaDivider()
                EtaInfoItem(
                    title = stringResource(R.string.ui_about_license_title),
                    trailing = {
                        EtaItemValue(
                            text = "GPL-3.0",
                            modifier = Modifier.widthIn(max = 162.dp),
                        )
                    },
                )
            }
        }
        item(key = "about_actions") {
            EtaSettingsGroup {
                EtaNavItem(
                    icon = EtaIcons.Download,
                    iconCategory = EtaIconCategory.About,
                    title = stringResource(R.string.ui_about_update_title),
                    summary = if (checkingUpdate) {
                        stringResource(R.string.ui_about_update_checking)
                    } else {
                        null
                    },
                    enabled = !checkingUpdate,
                    onClick = checkForUpdate,
                )
                EtaDivider(startIndent = EtaIconSizes.LeadingDividerIndent)
                EtaNavItem(
                    icon = EtaIcons.Feedback,
                    iconCategory = EtaIconCategory.About,
                    title = stringResource(R.string.ui_about_feedback_title),
                    onClick = { openUrl("https://github.com/Qilaiwing/Eta/issues") },
                )
                EtaDivider(startIndent = EtaIconSizes.LeadingDividerIndent)
                EtaNavItem(
                    icon = EtaIcons.Favorites,
                    iconCategory = EtaIconCategory.About,
                    title = stringResource(R.string.ui_about_github_star_title),
                    summary = stringResource(R.string.ui_about_github_star_hint),
                    onClick = { openUrl("https://github.com/Qilaiwing/Eta") },
                )
            }
        }
    }
}

/** Hero 卡：纯文字排版（大字 Eta + η 水印）+ Canvas 渐变光晕/点阵网格/光环，无 logo 图。
 * 光晕以 14 秒周期低频漂移，页面离开组合即停，深浅色两套配色。 */
@Composable
private fun AboutHero(versionName: String) {
    val dark = EtaTheme.isDark
    val gradient = if (dark) {
        listOf(Color(0xFF0B1026), Color(0xFF123B5C), Color(0xFF0E4A4A))
    } else {
        listOf(Color(0xFF2B5CFF), Color(0xFF00A3FF), Color(0xFF00BFA6))
    }
    val glowA = if (dark) Color(0xFF4D7CFF) else Color(0xFF7DD3FC)
    val glowB = if (dark) Color(0xFF2DD4BF) else Color(0xFFA7F3D0)
    // 光晕漂移走共享步进时钟（约 30fps）而非无限过渡逐刷新率唤醒：
    // 28 秒周期三角波等价于原 14 秒 Linear + Reverse；系统关动画时相位为 null，静态停在起点。
    val driftPhase = rememberSteppedPhase(periodMs = 28_000)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .height(260.dp)
            .clip(CouiShape(28.dp, 3f))
            .background(Brush.linearGradient(gradient)),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val phase = driftPhase.value ?: 0f
            val drift = if (phase < 0.5f) phase * 2f else 2f - phase * 2f
            // 光晕：两团径向渐变随 drift 缓慢漂移。
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(glowA.copy(alpha = 0.55f), Color.Transparent),
                    center = Offset(size.width * (0.78f + 0.08f * drift), size.height * 0.18f),
                    radius = size.width * 0.55f,
                ),
                radius = size.width * 0.55f,
                center = Offset(size.width * (0.78f + 0.08f * drift), size.height * 0.18f),
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(glowB.copy(alpha = 0.40f), Color.Transparent),
                    center = Offset(size.width * (0.12f + 0.06f * drift), size.height * 0.92f),
                    radius = size.width * 0.48f,
                ),
                radius = size.width * 0.48f,
                center = Offset(size.width * (0.12f + 0.06f * drift), size.height * 0.92f),
            )
            // 点阵网格：右上区域，静态绘制。
            val dotGap = 26.dp.toPx()
            var row = 0
            while (row < 6) {
                var col = 0
                while (col < 7) {
                    drawCircle(
                        color = Color.White.copy(alpha = 0.16f),
                        radius = 2.dp.toPx(),
                        center = Offset(
                            size.width - 28.dp.toPx() - col * dotGap,
                            28.dp.toPx() + row * dotGap,
                        ),
                    )
                    col++
                }
                row++
            }
            // 光环：右下同心圆描边。
            listOf(56.dp, 84.dp, 112.dp).forEachIndexed { index, radius ->
                drawCircle(
                    color = Color.White.copy(alpha = 0.20f - index * 0.05f),
                    radius = radius.toPx(),
                    center = Offset(size.width * 0.92f, size.height * 1.02f),
                    style = Stroke(width = 1.5.dp.toPx()),
                )
            }
        }
        // η 水印：希腊字母 eta 的文字排版，半透明压在右下。
        BasicText(
            text = "η",
            style = TextStyle(
                color = Color.White.copy(alpha = 0.10f),
                fontSize = 220.sp,
                fontWeight = FontWeight.ExtraBold,
            ),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .offset(x = 18.dp, y = 56.dp),
        )
        Column(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(start = 28.dp, end = 28.dp),
        ) {
            EtaText(
                text = "ETA · ANDROID AGENT",
                style = EtaTheme.textStyles.body2,
                fontWeight = FontWeight.Bold,
                letterSpacing = 3.sp,
                color = Color.White.copy(alpha = 0.75f),
            )
            BasicText(
                text = "Eta",
                style = TextStyle(
                    brush = Brush.linearGradient(
                        listOf(Color.White, Color(0xFFBDEBFF), Color(0xFF8FF5E2)),
                    ),
                    fontSize = 76.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 2.sp,
                ),
                modifier = Modifier.padding(top = 2.dp),
            )
            EtaText(
                text = stringResource(R.string.ui_about_hero_tagline),
                style = EtaTheme.textStyles.body1.copy(fontSize = 16.sp),
                fontWeight = FontWeight.Medium,
                color = Color.White.copy(alpha = 0.88f),
                modifier = Modifier.padding(top = 4.dp),
            )
            Box(
                modifier = Modifier
                    .padding(top = 18.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Color.White.copy(alpha = 0.16f))
                    .border(1.dp, Color.White.copy(alpha = 0.28f), RoundedCornerShape(50))
                    .padding(horizontal = 14.dp, vertical = 6.dp),
            ) {
                EtaText(
                    text = "v$versionName",
                    style = EtaTheme.textStyles.body2,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp,
                    color = Color.White,
                )
            }
        }
    }
}
