package io.github.qilaiwing.eta.data.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

/**
 * 空间表（DB v39 新增，v40 扩列）：一行一个空间，HTML 与状态 JSON 直接存列。
 * 体积上限由 SpaceLimits 在写入前校验（HTML ≤512KB、状态 ≤256KB），
 * 单行读取即可渲染，不走 agent_text_chunks 分块（那是给 MB 级历史载荷的）。
 *
 * v40 时间/revision 语义（A7）：
 * - [revision]：单调递增版本号，任一内容/状态写入在事务内 +1（打开空间不算写入），
 *   供工具 expected_revision 乐观锁与版本快照标识；
 * - [contentUpdatedAt]：仅 title/icon/html 变更时刷新；[updatedAt] 为兼容旧字段，
 *   恒与之同步（旧 UI/旧备份读 updated_at 即内容更新时间）；
 * - [stateUpdatedAt]：仅 state_json 变更（setState/patch/工具改状态）时刷新，
 *   不再顶列表排序；[lastOpenedAt]：打开空间时刷新（0=从未打开）。
 * 列表排序按 max(last_opened_at, content_updated_at) 倒序（最近打开/最近改版在前）。
 *
 * [contentType] 为保留死字段（D5）：恒为 'html'，渲染端硬编码 text/html 不读它，
 * 仅为将来可能的 markdown/svg 渲染器预留，工具层不暴露。
 * [sourceConversationId] 无外键（删会话不级联删空间，保用户资产）；
 * 悬垂引用由备份恢复清理与工具层 source_conversation_exists 标记处理。
 */
@Serializable
@Entity(
    tableName = "spaces",
    indices = [
        Index(value = ["updated_at"], name = "index_spaces_updated_at"),
        Index(value = ["source_conversation_id"], name = "index_spaces_source_conversation_id"),
        Index(
            value = ["last_opened_at", "content_updated_at"],
            name = "index_spaces_last_opened_content",
        ),
    ],
)
internal data class SpaceEntity(
    @PrimaryKey val id: String,
    val title: String,
    @ColumnInfo(name = "icon", defaultValue = "'widget'") val icon: String = "widget",
    @ColumnInfo(name = "content_type", defaultValue = "'html'") val contentType: String = "html",
    val html: String = "",
    @ColumnInfo(name = "state_json", defaultValue = "'{}'") val stateJson: String = "{}",
    @ColumnInfo(name = "source_conversation_id") val sourceConversationId: String? = null,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
    @ColumnInfo(name = "revision", defaultValue = "1") val revision: Long = 1L,
    @ColumnInfo(name = "content_updated_at", defaultValue = "0") val contentUpdatedAt: Long = 0L,
    @ColumnInfo(name = "state_updated_at", defaultValue = "0") val stateUpdatedAt: Long = 0L,
    @ColumnInfo(name = "last_opened_at", defaultValue = "0") val lastOpenedAt: Long = 0L,
)

/**
 * 空间 HTML 版本快照（DB v40 新增，C4）：html 变更前把旧版整行关键字段存一份，
 * [revision] 为该旧版当时所处的 spaces.revision（回滚目标标识）。
 * 每空间只保留最近 [io.github.qilaiwing.eta.data.model.SpaceLimits.MAX_REVISIONS] 版，
 * 写入时在同一事务内裁剪；删空间经外键级联删快照（仓库层亦显式删，双保险）。
 * 状态 state_json 不进快照：回滚只恢复页面代码/标题/图标，不动用户积累的状态。
 */
@Serializable
@Entity(
    tableName = "space_revisions",
    primaryKeys = ["space_id", "revision"],
    foreignKeys = [
        ForeignKey(
            entity = SpaceEntity::class,
            parentColumns = ["id"],
            childColumns = ["space_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["space_id"], name = "index_space_revisions_space_id"),
    ],
)
internal data class SpaceRevisionEntity(
    @ColumnInfo(name = "space_id") val spaceId: String,
    val revision: Long,
    val title: String,
    @ColumnInfo(name = "icon", defaultValue = "'widget'") val icon: String = "widget",
    val html: String = "",
    @ColumnInfo(name = "created_at") val createdAt: Long,
)

/** 列表 Summary 投影行（D2）：不含 html/state_json 大字段，列表/工具 list 共用。 */
internal data class SpaceSummaryRow(
    val id: String,
    val title: String,
    val icon: String,
    @ColumnInfo(name = "source_conversation_id") val sourceConversationId: String?,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
    val revision: Long,
    @ColumnInfo(name = "content_updated_at") val contentUpdatedAt: Long,
    @ColumnInfo(name = "state_updated_at") val stateUpdatedAt: Long,
    @ColumnInfo(name = "last_opened_at") val lastOpenedAt: Long,
)

/** 历史版本元数据投影行：不回传 html 正文，只给体积供工具 history 展示。 */
internal data class SpaceRevisionSummaryRow(
    @ColumnInfo(name = "space_id") val spaceId: String,
    val revision: Long,
    val title: String,
    val icon: String,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "html_bytes") val htmlBytes: Long,
)
