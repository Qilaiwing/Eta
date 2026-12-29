package io.github.qilaiwing.eta.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
internal interface SpaceDao {
    /**
     * 列表 Summary 投影（D2）：只查元数据列，绝不把 html/state_json 大字段读出。
     * 排序按最近打开/最近改版（A7）：setState 只动 state_updated_at，不再顶排序。
     */
    @Query(
        "SELECT id, title, icon, source_conversation_id, created_at, updated_at, revision, " +
            "content_updated_at, state_updated_at, last_opened_at FROM spaces " +
            "ORDER BY MAX(last_opened_at, content_updated_at) DESC, id ASC",
    )
    fun observeSummaries(): Flow<List<SpaceSummaryRow>>

    @Query(
        "SELECT id, title, icon, source_conversation_id, created_at, updated_at, revision, " +
            "content_updated_at, state_updated_at, last_opened_at FROM spaces " +
            "ORDER BY MAX(last_opened_at, content_updated_at) DESC, id ASC",
    )
    suspend fun summaries(): List<SpaceSummaryRow>

    @Query("SELECT * FROM spaces WHERE id = :spaceId")
    fun observeSpace(spaceId: String): Flow<SpaceEntity?>

    @Query("SELECT * FROM spaces WHERE id = :spaceId")
    suspend fun spaceById(spaceId: String): SpaceEntity?

    @Query("SELECT COUNT(*) FROM spaces")
    suspend fun count(): Int

    /** 备份导出分页（按 id 稳定序），避免 200 个空间 HTML 一次性进内存。 */
    @Query("SELECT * FROM spaces ORDER BY id ASC LIMIT :limit OFFSET :offset")
    suspend fun spacesPage(limit: Int, offset: Int): List<SpaceEntity>

    @Upsert
    suspend fun upsert(space: SpaceEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(spaces: List<SpaceEntity>)

    /**
     * 只更新状态列（A8）：JS 桥高频写状态时绝不整行覆盖 html/title，
     * 只动 state_json/state_updated_at 并 revision+1，不碰内容时间与列表排序（A7）。
     */
    @Query(
        "UPDATE spaces SET state_json = :stateJson, state_updated_at = :stateUpdatedAt, " +
            "revision = revision + 1 WHERE id = :spaceId",
    )
    suspend fun updateState(spaceId: String, stateJson: String, stateUpdatedAt: Long): Int

    /** 带 expected_revision 乐观锁的状态写入；返回 0 表示不存在或 revision 已变。 */
    @Query(
        "UPDATE spaces SET state_json = :stateJson, state_updated_at = :stateUpdatedAt, " +
            "revision = revision + 1 WHERE id = :spaceId AND revision = :expectedRevision",
    )
    suspend fun updateStateIfRevision(
        spaceId: String,
        stateJson: String,
        stateUpdatedAt: Long,
        expectedRevision: Long,
    ): Int

    /** 重命名属内容变更：刷新 content_updated_at/updated_at 并 revision+1。 */
    @Query(
        "UPDATE spaces SET title = :title, content_updated_at = :now, updated_at = :now, " +
            "revision = revision + 1 WHERE id = :spaceId",
    )
    suspend fun rename(spaceId: String, title: String, now: Long): Int

    /** 打开空间只记 last_opened_at，不 bump revision（避免打开即制造乐观锁冲突）。 */
    @Query("UPDATE spaces SET last_opened_at = :now WHERE id = :spaceId")
    suspend fun markOpened(spaceId: String, now: Long): Int

    @Query("DELETE FROM spaces WHERE id = :spaceId")
    suspend fun deleteById(spaceId: String): Int

    @Query("DELETE FROM spaces")
    suspend fun deleteAll()

    // ---- 版本快照（space_revisions，C4） ----

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRevision(revision: SpaceRevisionEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRevisions(revisions: List<SpaceRevisionEntity>)

    @Query("SELECT * FROM space_revisions WHERE space_id = :spaceId AND revision = :revision")
    suspend fun revisionById(spaceId: String, revision: Long): SpaceRevisionEntity?

    @Query(
        "SELECT space_id, revision, title, icon, created_at, " +
            "LENGTH(CAST(html AS BLOB)) AS html_bytes FROM space_revisions " +
            "WHERE space_id = :spaceId ORDER BY revision DESC",
    )
    suspend fun revisionSummaries(spaceId: String): List<SpaceRevisionSummaryRow>

    /** 只保留最近 [keep] 版快照（按 revision 倒序），与写入同事务调用。 */
    @Query(
        "DELETE FROM space_revisions WHERE space_id = :spaceId AND revision NOT IN " +
            "(SELECT revision FROM space_revisions WHERE space_id = :spaceId " +
            "ORDER BY revision DESC LIMIT :keep)",
    )
    suspend fun pruneRevisions(spaceId: String, keep: Int): Int

    @Query("DELETE FROM space_revisions WHERE space_id = :spaceId")
    suspend fun deleteRevisionsForSpace(spaceId: String): Int

    @Query("DELETE FROM space_revisions")
    suspend fun deleteAllRevisions()

    /** 备份导出分页（按 space_id/revision 稳定序）。 */
    @Query(
        "SELECT * FROM space_revisions ORDER BY space_id ASC, revision ASC " +
            "LIMIT :limit OFFSET :offset",
    )
    suspend fun revisionsPage(limit: Int, offset: Int): List<SpaceRevisionEntity>

    // ---- 来源会话悬垂引用（D5） ----

    /** 返回 [ids] 中仍存在的会话 id，供工具/UI 判断来源会话是否已被删。 */
    @Query("SELECT id FROM conversations WHERE id IN (:ids)")
    suspend fun existingConversationIds(ids: List<String>): List<String>

    /** 备份恢复后清理悬垂 source_conversation_id（会话不存在则置空，空间本身保留）。 */
    @Query(
        "UPDATE spaces SET source_conversation_id = NULL " +
            "WHERE source_conversation_id IS NOT NULL AND source_conversation_id NOT IN " +
            "(SELECT id FROM conversations)",
    )
    suspend fun clearDanglingSourceConversations(): Int
}
