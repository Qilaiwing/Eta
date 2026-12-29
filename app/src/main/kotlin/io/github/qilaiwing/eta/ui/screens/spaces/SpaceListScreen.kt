package io.github.qilaiwing.eta.ui.screens.spaces

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.qilaiwing.eta.R
import io.github.qilaiwing.eta.data.model.Space
import io.github.qilaiwing.eta.data.repository.SpaceRepository
import io.github.qilaiwing.eta.ui.components.ListEmptyState
import io.github.qilaiwing.eta.ui.components.ScaffoldPage
import io.github.qilaiwing.eta.ui.coui.EtaButton
import io.github.qilaiwing.eta.ui.coui.EtaDivider
import io.github.qilaiwing.eta.ui.coui.EtaIconSizes
import io.github.qilaiwing.eta.ui.coui.EtaIcons
import io.github.qilaiwing.eta.ui.coui.EtaNavItem
import io.github.qilaiwing.eta.ui.coui.EtaSettingsGroup
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.launch

/**
 * 空间列表（侧栏「空间」入口）：COUI 分组行 + 彩色图标，按更新时间倒序。
 * 空态给创建引导与一键添加示例空间，验证状态持久化闭环。
 */
@Composable
internal fun SpaceListScreen(
    onBack: () -> Unit,
    onOpenSpace: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    val spaces by remember(context) { SpaceRepository.observe(context) }
        .collectAsStateWithLifecycle(initialValue = null)
    val dateFormat = remember { DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT) }
    val currentSpaces = spaces

    ScaffoldPage(
        title = stringResource(R.string.space_title),
        onBack = onBack,
        modifier = modifier,
    ) {
        if (currentSpaces?.isEmpty() == true) {
            item(key = "space-empty") {
                ListEmptyState(
                    title = stringResource(R.string.space_list_empty_title),
                    summary = stringResource(R.string.space_list_empty_summary),
                    imageVector = EtaIcons.Widget,
                    action = {
                        EtaButton(
                            text = stringResource(R.string.space_add_example),
                            onClick = {
                                scope.launch {
                                    val example = SpaceRepository.createExample(
                                        context,
                                        resources.getString(R.string.space_example_title),
                                    )
                                    onOpenSpace(example.id)
                                }
                            },
                        )
                    },
                )
            }
        } else if (!currentSpaces.isNullOrEmpty()) {
            item(key = "space-list") {
                EtaSettingsGroup {
                    currentSpaces.forEachIndexed { index, space ->
                        if (index > 0) {
                            EtaDivider(startIndent = EtaIconSizes.LeadingDividerIndent)
                        }
                        SpaceRow(
                            space = space,
                            updatedLabel = stringResource(
                                R.string.space_updated_label,
                                dateFormat.format(Date(space.updatedAt)),
                            ),
                            onClick = { onOpenSpace(space.id) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SpaceRow(
    space: Space,
    updatedLabel: String,
    onClick: () -> Unit,
) {
    EtaNavItem(
        title = space.title,
        summary = updatedLabel,
        icon = space.icon.imageVector,
        iconCategory = space.icon.category,
        onClick = onClick,
    )
}
