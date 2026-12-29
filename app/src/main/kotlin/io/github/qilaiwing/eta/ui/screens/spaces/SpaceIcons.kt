package io.github.qilaiwing.eta.ui.screens.spaces

import androidx.compose.ui.graphics.vector.ImageVector
import io.github.qilaiwing.eta.data.model.SpaceIcon
import io.github.qilaiwing.eta.ui.coui.EtaIconCategory
import io.github.qilaiwing.eta.ui.coui.EtaIcons

/** 空间图标枚举 → 既有 EtaIcons 字形 + 类别色（列表行与聊天卡共用）。 */
internal val SpaceIcon.imageVector: ImageVector
    get() = when (this) {
        SpaceIcon.WIDGET -> EtaIcons.Widget
        SpaceIcon.GRID -> EtaIcons.GridView
        SpaceIcon.TASKS -> EtaIcons.Tasks
        SpaceIcon.CHART -> EtaIcons.DigitalStatistics
        SpaceIcon.NOTES -> EtaIcons.Notes
        SpaceIcon.BOOKMARK -> EtaIcons.Bookmark
        SpaceIcon.ROCKET -> EtaIcons.Rocket
        SpaceIcon.PALETTE -> EtaIcons.Palette
        SpaceIcon.MUSIC -> EtaIcons.Music1
        SpaceIcon.LAYERS -> EtaIcons.Layers
    }

internal val SpaceIcon.category: EtaIconCategory
    get() = when (this) {
        SpaceIcon.WIDGET -> EtaIconCategory.Extension
        SpaceIcon.GRID -> EtaIconCategory.Model
        SpaceIcon.TASKS -> EtaIconCategory.Permission
        SpaceIcon.CHART -> EtaIconCategory.Model
        SpaceIcon.NOTES -> EtaIconCategory.Memory
        SpaceIcon.BOOKMARK -> EtaIconCategory.Warning
        SpaceIcon.ROCKET -> EtaIconCategory.Tool
        SpaceIcon.PALETTE -> EtaIconCategory.Extension
        SpaceIcon.MUSIC -> EtaIconCategory.Extension
        SpaceIcon.LAYERS -> EtaIconCategory.General
    }
