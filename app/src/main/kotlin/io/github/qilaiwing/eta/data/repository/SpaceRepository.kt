package io.github.qilaiwing.eta.data.repository

import android.content.Context
import androidx.room.withTransaction
import io.github.qilaiwing.eta.data.db.EtaDatabase
import io.github.qilaiwing.eta.data.db.SpaceDao
import io.github.qilaiwing.eta.data.db.SpaceRevisionEntity
import io.github.qilaiwing.eta.data.model.Space
import io.github.qilaiwing.eta.data.model.SpaceHtmlValidator
import io.github.qilaiwing.eta.data.model.SpaceIcon
import io.github.qilaiwing.eta.data.model.SpaceLimits
import io.github.qilaiwing.eta.data.model.SpaceRevisionInfo
import io.github.qilaiwing.eta.data.model.SpaceStateCodec
import io.github.qilaiwing.eta.data.model.SpaceSummary
import io.github.qilaiwing.eta.data.model.normalizeSpaceTitle
import io.github.qilaiwing.eta.data.model.toDomain
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * expected_revision 乐观锁冲突（C5/A2）：携带最新完整空间，
 * 工具层据此返回 REVISION_CONFLICT + 最新 revision/state 供调用方合并重试。
 */
internal class SpaceRevisionConflictException(val latest: Space) :
    IllegalStateException("space_revision_conflict")

/**
 * 空间持久化仓库：Agent 工具、列表/详情 UI、JS 桥状态写入的**统一写入入口**（A8），
 * 校验（标题/HTML 体积/状态 JSON/数量上限）与时间/revision 语义只在这里收口：
 * - 任一内容/状态实际变更在 Room 事务内 revision+1；内容变更刷新
 *   content_updated_at/updated_at，状态变更只刷新 state_updated_at（A7）；
 * - html 变更前在同事务存旧版快照并裁剪到最近 [SpaceLimits.MAX_REVISIONS] 版（C4）；
 * - 状态写入只动 state_json 列（绝不整行实体快照覆盖 html/title），
 *   且在应用级作用域/[NonCancellable] 下执行，页面退出取消不丢最后一笔（A8）；
 * - 跨进程直写 SQLite 不被支持，一切写入必须走本仓库（A1），
 *   这样 Room Flow 才能驱动 [observe] 的 StateFlow 热推送到已打开空间。
 *
 * 校验失败抛 [IllegalArgumentException]，message 为稳定错误码，调用方映射文案；
 * 乐观锁冲突抛 [SpaceRevisionConflictException]。
 */
internal object SpaceRepository {
    /** 示例空间固定 id：重复添加幂等，用户删掉后不会被自动塞回。 */
    const val EXAMPLE_SPACE_ID = "space-example-counter"

    /**
     * 应用级作用域（A8）：桥的 fire-and-forget 状态写入与 StateFlow 共享收集都挂这里，
     * 不随 Compose 页面/rememberCoroutineScope 取消。SupervisorJob 保证单笔失败不连坐。
     */
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** 按 space_id 缓存的 StateFlow（A1 单一数据源）：Room Flow 驱动，同 id 全应用一份。 */
    private val observedSpaces = mutableMapOf<String, StateFlow<Space?>>()

    private fun dao(context: Context): SpaceDao =
        EtaDatabase.get(context.applicationContext).spaceDao()

    private fun database(context: Context): EtaDatabase =
        EtaDatabase.get(context.applicationContext)

    // ---- 读取 ----

    /** 列表 Summary 流（D2 投影，不含 html/state 大字段），按最近打开/改版排序。 */
    fun observeSummaries(context: Context): Flow<List<SpaceSummary>> =
        dao(context).observeSummaries().map { rows -> rows.map { it.toDomain() } }

    /**
     * 兼容旧列表 UI 的 [Space] 列表流：底层走 Summary 投影（不再读大字段），
     * 元素 html/stateJson 为空占位，**不可**用于渲染详情；新代码请用 [observeSummaries]。
     */
    fun observe(context: Context): Flow<List<Space>> =
        observeSummaries(context).map { rows -> rows.map { it.toSpacePlaceholder() } }

    /**
     * 按 space_id 的单一数据源 StateFlow（A1/A2 数据侧，宿主 WebView 消费）：
     * 由 Room DAO Flow 驱动，工具/桥/外部经本仓库写入后自动发射最新 [Space]
     * （含 stateJson 与 revision）；空间被删发射 null。宿主应收集此流，
     * stateJson 变化时经 evaluateJavascript 派发 `etaspace:state` 事件（不重载页面），
     * html 变化（revision/contentUpdatedAt 变）才重载文档；桥 getState 读 value.stateJson。
     * 同 id 返回同一 StateFlow 实例；无订阅者 5 秒后停上游收集、保留最后值。
     */
    fun observe(context: Context, spaceId: String): StateFlow<Space?> =
        synchronized(observedSpaces) {
            observedSpaces.getOrPut(spaceId) {
                dao(context).observeSpace(spaceId)
                    .map { it?.toDomain() }
                    .stateIn(appScope, SharingStarted.WhileSubscribed(5_000), null)
            }
        }

    /** 兼容旧详情页的 Flow 形态；新代码请用 [observe] 的 StateFlow。 */
    fun observeSpace(context: Context, spaceId: String): Flow<Space?> =
        dao(context).observeSpace(spaceId).map { it?.toDomain() }

    /** 工具 list/列表页用：Summary 投影，不查 html/state_json。 */
    suspend fun listSummaries(context: Context): List<SpaceSummary> =
        withContext(Dispatchers.IO) { dao(context).summaries().map { it.toDomain() } }

    /**
     * 兼容旧调用的完整列表（逐行含 html/state，大字段全读）。
     * 新代码请用 [listSummaries]；保留仅为不破坏既有签名。
     */
    suspend fun list(context: Context): List<Space> = withContext(Dispatchers.IO) {
        dao(context).summaries().mapNotNull { summary ->
            dao(context).spaceById(summary.id)?.toDomain()
        }
    }

    suspend fun get(context: Context, spaceId: String): Space? = withContext(Dispatchers.IO) {
        dao(context).spaceById(spaceId)?.toDomain()
    }

    /** 来源会话是否仍存在（D5）：id 为空返回 false，UI 据此隐藏「查看来源对话」。 */
    suspend fun sourceConversationExists(context: Context, conversationId: String?): Boolean {
        val id = conversationId?.takeIf { it.isNotBlank() } ?: return false
        return withContext(Dispatchers.IO) {
            dao(context).existingConversationIds(listOf(id)).isNotEmpty()
        }
    }

    /** 批量判断来源会话存活（工具 list 用，一次查询）：返回仍存在的 id 集合。 */
    suspend fun existingSourceConversationIds(
        context: Context,
        conversationIds: Collection<String?>,
    ): Set<String> {
        val ids = conversationIds.filterNotNull().filter { it.isNotBlank() }.distinct()
        if (ids.isEmpty()) return emptySet()
        return withContext(Dispatchers.IO) {
            dao(context).existingConversationIds(ids).toSet()
        }
    }

    /** 历史版本元数据（新→旧，不含 html 正文）；空间不存在返回 null。 */
    suspend fun history(context: Context, spaceId: String): List<SpaceRevisionInfo>? =
        withContext(Dispatchers.IO) {
            val dao = dao(context)
            if (dao.spaceById(spaceId) == null) {
                null
            } else {
                dao.revisionSummaries(spaceId).map { it.toDomain() }
            }
        }

    // ---- 写入（统一入口） ----

    suspend fun create(
        context: Context,
        title: String,
        icon: SpaceIcon = SpaceIcon.WIDGET,
        html: String,
        stateJson: String? = null,
        sourceConversationId: String? = null,
        now: Long = System.currentTimeMillis(),
        id: String = "space-" + UUID.randomUUID().toString(),
    ): Space = withContext(Dispatchers.IO) {
        val cleanTitle = normalizeSpaceTitle(title)
            ?: throw IllegalArgumentException("space_title_empty")
        SpaceHtmlValidator.validate(html)?.let { throw IllegalArgumentException(it) }
        val cleanState = SpaceStateCodec.normalize(stateJson)
            ?: throw IllegalArgumentException("space_state_invalid")
        database(context).withTransaction {
            val dao = dao(context)
            val existing = dao.spaceById(id)?.toDomain()
            if (existing == null && dao.count() >= SpaceLimits.MAX_SPACES) {
                throw IllegalArgumentException("space_limit_reached")
            }
            // 同 id 重复 create（示例空间幂等路径之外）视为内容更新：存快照、revision 递增，
            // 不重置用户状态/打开时间，除非显式传了新状态。
            if (existing != null && existing.html != html) {
                snapshotCurrent(dao, existing, now)
            }
            val space = Space(
                id = id,
                title = cleanTitle,
                icon = icon,
                html = html,
                stateJson = if (existing != null && stateJson == null) {
                    existing.stateJson
                } else {
                    cleanState
                },
                sourceConversationId = sourceConversationId?.takeIf { it.isNotBlank() }
                    ?: existing?.sourceConversationId,
                createdAt = existing?.createdAt ?: now,
                updatedAt = now,
                revision = (existing?.revision ?: 0L) + 1L,
                contentUpdatedAt = now,
                stateUpdatedAt = when {
                    existing == null -> now
                    stateJson != null && cleanState != existing.stateJson -> now
                    else -> existing.stateUpdatedAt
                },
                lastOpenedAt = existing?.lastOpenedAt ?: 0L,
            )
            dao.upsert(space.toEntity())
            space
        }
    }

    /**
     * 部分更新：传 null 的字段保持原值；[stateJson] 传 null 表示不改状态
     * （Agent 改版页面时不应清掉用户已积累的状态，除非显式传新状态）。
     * [statePatchJson] 为 JSON Merge Patch（与 [stateJson] 二选一，事务内 read-merge-write）。
     * [expectedRevision] 非 null 时做乐观锁校验，冲突抛 [SpaceRevisionConflictException]。
     * 无实际变更（值与现状相同）时不 bump revision/时间，原样返回。
     * 空间不存在返回 null。
     */
    suspend fun update(
        context: Context,
        spaceId: String,
        title: String? = null,
        icon: SpaceIcon? = null,
        html: String? = null,
        stateJson: String? = null,
        statePatchJson: String? = null,
        expectedRevision: Long? = null,
        sourceConversationId: String? = null,
        now: Long = System.currentTimeMillis(),
    ): Space? = withContext(Dispatchers.IO) {
        require(stateJson == null || statePatchJson == null) { "space_state_patch_conflict" }
        if (html != null) {
            SpaceHtmlValidator.validate(html)?.let { throw IllegalArgumentException(it) }
        }
        if (title != null && normalizeSpaceTitle(title) == null) {
            throw IllegalArgumentException("space_title_empty")
        }
        database(context).withTransaction {
            val dao = dao(context)
            val existing = dao.spaceById(spaceId)?.toDomain()
                ?: return@withTransaction null
            checkRevision(existing, expectedRevision)
            val cleanTitle = title?.let { normalizeSpaceTitle(it)!! } ?: existing.title
            val cleanState = when {
                stateJson != null -> SpaceStateCodec.normalize(stateJson)
                    ?: throw IllegalArgumentException("space_state_invalid")
                statePatchJson != null -> SpaceStateCodec.mergePatch(
                    existing.stateJson,
                    statePatchJson,
                ) ?: throw IllegalArgumentException("space_state_invalid")
                else -> existing.stateJson
            }
            val newHtml = html ?: existing.html
            val contentChanged = cleanTitle != existing.title ||
                (icon != null && icon != existing.icon) ||
                newHtml != existing.html
            val stateChanged = cleanState != existing.stateJson
            val newSource = sourceConversationId?.takeIf { it.isNotBlank() }
                ?: existing.sourceConversationId
            if (!contentChanged && !stateChanged) {
                if (newSource == existing.sourceConversationId) return@withTransaction existing
                // 仅来源会话变化：落库但不 bump revision/时间（不算内容或状态变更）。
                val relinked = existing.copy(sourceConversationId = newSource)
                dao.upsert(relinked.toEntity())
                return@withTransaction relinked
            }
            if (newHtml != existing.html) snapshotCurrent(dao, existing, now)
            val updated = existing.copy(
                title = cleanTitle,
                icon = icon ?: existing.icon,
                html = newHtml,
                stateJson = cleanState,
                sourceConversationId = newSource,
                updatedAt = if (contentChanged) now else existing.updatedAt,
                revision = existing.revision + 1L,
                contentUpdatedAt = if (contentChanged) now else existing.contentUpdatedAt,
                stateUpdatedAt = if (stateChanged) now else existing.stateUpdatedAt,
            )
            dao.upsert(updated.toEntity())
            updated
        }
    }

    /**
     * 精确替换 html 片段（C4 patch_html）：[oldText] 必须在当前 html 中唯一出现，
     * 否则抛 space_patch_not_found / space_patch_not_unique，绝不猜测替换位置。
     * 成功走与 [update] 相同的快照/revision/内容时间语义；空间不存在返回 null。
     */
    suspend fun patchHtml(
        context: Context,
        spaceId: String,
        oldText: String,
        newText: String,
        expectedRevision: Long? = null,
        now: Long = System.currentTimeMillis(),
    ): Space? = withContext(Dispatchers.IO) {
        if (oldText.isEmpty()) throw IllegalArgumentException("space_patch_not_found")
        database(context).withTransaction {
            val dao = dao(context)
            val existing = dao.spaceById(spaceId)?.toDomain()
                ?: return@withTransaction null
            checkRevision(existing, expectedRevision)
            val first = existing.html.indexOf(oldText)
            if (first < 0) throw IllegalArgumentException("space_patch_not_found")
            if (existing.html.indexOf(oldText, first + 1) >= 0) {
                throw IllegalArgumentException("space_patch_not_unique")
            }
            val newHtml = existing.html.replaceRange(first, first + oldText.length, newText)
            SpaceHtmlValidator.validate(newHtml)?.let { throw IllegalArgumentException(it) }
            if (newHtml == existing.html) return@withTransaction existing
            snapshotCurrent(dao, existing, now)
            val updated = existing.copy(
                html = newHtml,
                updatedAt = now,
                revision = existing.revision + 1L,
                contentUpdatedAt = now,
            )
            dao.upsert(updated.toEntity())
            updated
        }
    }

    /**
     * 回滚到历史快照（C4）：恢复该版 html/title/icon，状态 state_json 不动；
     * 回滚前先把当前版存为快照（可再滚回来），revision 照常 +1。
     * 空间不存在返回 null；目标版本不存在抛 space_revision_not_found。
     */
    suspend fun rollback(
        context: Context,
        spaceId: String,
        targetRevision: Long,
        expectedRevision: Long? = null,
        now: Long = System.currentTimeMillis(),
    ): Space? = withContext(Dispatchers.IO) {
        database(context).withTransaction {
            val dao = dao(context)
            val existing = dao.spaceById(spaceId)?.toDomain()
                ?: return@withTransaction null
            checkRevision(existing, expectedRevision)
            val snapshot = dao.revisionById(spaceId, targetRevision)
                ?: throw IllegalArgumentException("space_revision_not_found")
            val targetIcon = SpaceIcon.fromWire(snapshot.icon)
            if (snapshot.html == existing.html && snapshot.title == existing.title &&
                targetIcon == existing.icon
            ) {
                return@withTransaction existing
            }
            snapshotCurrent(dao, existing, now)
            val updated = existing.copy(
                title = snapshot.title,
                icon = targetIcon,
                html = snapshot.html,
                updatedAt = now,
                revision = existing.revision + 1L,
                contentUpdatedAt = now,
            )
            dao.upsert(updated.toEntity())
            updated
        }
    }

    /**
     * JS 桥 setState 的落库路径（A8）：只动 state_json/state_updated_at/revision 列，
     * [NonCancellable] 短事务保证调用方（页面）取消也不丢最后一笔；
     * 非法 JSON 直接拒绝并返回 false。返回是否真正写入（空间不存在为 false）。
     */
    suspend fun updateState(
        context: Context,
        spaceId: String,
        stateJson: String,
        expectedRevision: Long? = null,
        now: Long = System.currentTimeMillis(),
    ): Boolean {
        val cleanState = SpaceStateCodec.normalize(stateJson) ?: return false
        return withContext(NonCancellable + Dispatchers.IO) {
            val dao = dao(context)
            val rows = if (expectedRevision == null) {
                dao.updateState(spaceId, cleanState, now)
            } else {
                dao.updateStateIfRevision(spaceId, cleanState, now, expectedRevision)
            }
            if (rows > 0) {
                true
            } else if (expectedRevision != null) {
                // 区分不存在与 revision 冲突：冲突抛结构化异常供调用方合并重试。
                val latest = dao.spaceById(spaceId)?.toDomain() ?: return@withContext false
                throw SpaceRevisionConflictException(latest)
            } else {
                false
            }
        }
    }

    /**
     * 局部状态合并（A2 patchState 数据侧）：事务内 read-merge-write（JSON Merge Patch），
     * 只动状态列；返回合并后的完整空间（空间不存在 null，patch 非法抛 space_state_invalid，
     * [expectedRevision] 冲突抛 [SpaceRevisionConflictException]）。
     * 宿主桥 patchState 应走这里，不要在 JS/宿主层先读后全量覆盖。
     */
    suspend fun patchState(
        context: Context,
        spaceId: String,
        statePatchJson: String,
        expectedRevision: Long? = null,
        now: Long = System.currentTimeMillis(),
    ): Space? = withContext(NonCancellable + Dispatchers.IO) {
        database(context).withTransaction {
            val dao = dao(context)
            val existing = dao.spaceById(spaceId)?.toDomain()
                ?: return@withTransaction null
            checkRevision(existing, expectedRevision)
            val merged = SpaceStateCodec.mergePatch(existing.stateJson, statePatchJson)
                ?: throw IllegalArgumentException("space_state_invalid")
            if (merged == existing.stateJson) return@withTransaction existing
            val rows = dao.updateStateIfRevision(spaceId, merged, now, existing.revision)
            check(rows == 1) { "space_state_write_failed" }
            existing.copy(
                stateJson = merged,
                revision = existing.revision + 1L,
                stateUpdatedAt = now,
            )
        }
    }

    /**
     * 桥 fire-and-forget 状态写入（A8）：同步校验后投递到应用级作用域执行，
     * 页面销毁/协程取消不影响落库。返回 false 仅表示 JSON 非法未受理；
     * true 表示已受理（落库在应用级作用域完成，失败不回滚页面内存，宿主应以
     * [observe] 的 StateFlow 为准对账）。需要确认落库的调用方请用 suspend 版 [updateState]。
     */
    fun enqueueStateWrite(context: Context, spaceId: String, stateJson: String): Boolean {
        val cleanState = SpaceStateCodec.normalize(stateJson) ?: return false
        val appContext = context.applicationContext
        appScope.launch {
            runCatching { updateState(appContext, spaceId, cleanState) }
        }
        return true
    }

    /** 同 [enqueueStateWrite] 的 Merge Patch 版（桥 patchState 用）。 */
    fun enqueueStatePatch(context: Context, spaceId: String, statePatchJson: String): Boolean {
        // 先验 patch 本身是合法 JSON 对象；合并结果体积在事务内再验。
        SpaceStateCodec.normalize(statePatchJson) ?: return false
        val appContext = context.applicationContext
        appScope.launch {
            runCatching { patchState(appContext, spaceId, statePatchJson) }
        }
        return true
    }

    /** 重命名（内容变更：revision+1、刷新内容时间）；同名不写库直接返回 true。 */
    suspend fun rename(
        context: Context,
        spaceId: String,
        title: String,
        now: Long = System.currentTimeMillis(),
    ): Boolean = withContext(Dispatchers.IO) {
        val cleanTitle = normalizeSpaceTitle(title) ?: return@withContext false
        database(context).withTransaction {
            val dao = dao(context)
            val existing = dao.spaceById(spaceId) ?: return@withTransaction false
            if (existing.title == cleanTitle) return@withTransaction true
            dao.rename(spaceId, cleanTitle, now) > 0
        }
    }

    /** 打开空间时由宿主调用：只记 last_opened_at 供列表排序，不 bump revision。 */
    suspend fun markOpened(
        context: Context,
        spaceId: String,
        now: Long = System.currentTimeMillis(),
    ): Boolean = withContext(Dispatchers.IO) {
        dao(context).markOpened(spaceId, now) > 0
    }

    /** 删除空间及其全部版本快照（同事务；外键级联为第二道保险）。 */
    suspend fun delete(context: Context, spaceId: String): Boolean =
        withContext(Dispatchers.IO) {
            val deleted = database(context).withTransaction {
                val dao = dao(context)
                dao.deleteRevisionsForSpace(spaceId)
                dao.deleteById(spaceId) > 0
            }
            if (deleted) {
                synchronized(observedSpaces) { observedSpaces.remove(spaceId) }
            }
            deleted
        }

    /** 添加内置示例空间（计数器，验证状态持久化闭环）；已存在则直接返回现有那份。 */
    suspend fun createExample(context: Context, title: String): Space {
        get(context, EXAMPLE_SPACE_ID)?.let { return it }
        return create(
            context = context,
            title = title,
            icon = SpaceIcon.TASKS,
            html = SpaceExample.html,
            stateJson = SpaceExample.initialStateJson,
            id = EXAMPLE_SPACE_ID,
        )
    }

    private fun checkRevision(existing: Space, expectedRevision: Long?) {
        if (expectedRevision != null && expectedRevision != existing.revision) {
            throw SpaceRevisionConflictException(existing)
        }
    }

    /** 把当前版存为快照（以其 revision 为标识）并裁剪到最近 [SpaceLimits.MAX_REVISIONS] 版。 */
    private suspend fun snapshotCurrent(dao: SpaceDao, existing: Space, now: Long) {
        dao.insertRevision(
            SpaceRevisionEntity(
                spaceId = existing.id,
                revision = existing.revision,
                title = existing.title,
                icon = existing.icon.wireValue,
                html = existing.html,
                createdAt = now,
            ),
        )
        dao.pruneRevisions(existing.id, SpaceLimits.MAX_REVISIONS)
    }
}
