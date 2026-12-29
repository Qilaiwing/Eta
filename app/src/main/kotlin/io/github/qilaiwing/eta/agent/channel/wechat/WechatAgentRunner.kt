package io.github.qilaiwing.eta.agent.channel.wechat

import android.content.Context
import io.github.qilaiwing.eta.R
import io.github.qilaiwing.eta.agent.model.AgentConversationCodec
import io.github.qilaiwing.eta.agent.model.provider.AgentModelClient
import io.github.qilaiwing.eta.agent.runtime.AgentConversationIdentity
import io.github.qilaiwing.eta.agent.runtime.archive.AgentExternalArchivePayload
import io.github.qilaiwing.eta.agent.runtime.archive.AgentRunArchiveStore
import io.github.qilaiwing.eta.agent.runtime.archive.AgentRuntimeResultStore
import io.github.qilaiwing.eta.agent.runtime.ipc.AgentRuntimeClient
import io.github.qilaiwing.eta.agent.runtime.ipc.AgentRuntimeWire
import io.github.qilaiwing.eta.config.Prefs
import io.github.qilaiwing.eta.core.AndroidAgentLogger
import io.github.qilaiwing.eta.core.safeLogType
import io.github.qilaiwing.eta.data.db.EtaDatabase
import io.github.qilaiwing.eta.data.repository.RuntimeConfigRepository
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * 把一条微信入站消息交给 Agent 处理并返回回复文本。
 *
 * 严格复用定时任务的无头运行链路：[AgentRuntimeClient] + [AgentRuntimeWire.WECHAT_HANDOFF_SOURCE]
 * + [AgentExternalArchivePayload]。归档由主聊天在下次打开时导入为独立会话
 * （conversationKey 按发送者区分，标题标识微信来源），完整思考/工具过程可在 Eta 内查看。
 *
 * 历史上下文由本类组装后随请求传入（Runtime 不自动加载外部会话历史）：
 * 已导入会话的 checkpoint/消息 + 尚未导入的归档运行，避免 UI 未打开期间丢上下文。
 */
internal object WechatAgentRunner {

    sealed interface Outcome {
        data class Reply(val text: String) : Outcome
        data class Failure(val message: String) : Outcome
    }

    /** 按发送者隔离的归档会话键；同一发送者多轮对话进入同一独立会话。 */
    fun conversationKey(fromUserId: String): String = "wechat:$fromUserId"

    suspend fun run(
        context: Context,
        message: WechatProtocol.InboundMessage,
        promptText: String,
    ): Outcome {
        val appContext = context.applicationContext
        val baseConfig = RuntimeConfigRepository.runtimeConfigFor(modelId = null)
            ?: return Outcome.Failure(
                appContext.getString(R.string.wechat_reply_no_model),
            )
        val config = applyGlobalToolPolicy(baseConfig)
        val runId = "wechat-${UUID.randomUUID()}"
        val archiveKey = conversationKey(message.fromUserId)
        // 渠道会话标题只显示 WeChat，不带发送者后缀（发送者区分靠 conversationKey 隔离）。
        val title = appContext.getString(R.string.wechat_conversation_title)
        val archivePayload = AgentExternalArchivePayload(
            userText = promptText,
            conversationKey = archiveKey,
            title = title,
            thinkingEnabled = config.thinkingEnabled,
            reasoningEffort = config.effectiveReasoningEffort,
            adapterPayload = JSONObject()
                .put("channel", "wechat")
                .put("fromUserId", message.fromUserId),
        )
        val history = loadHistory(appContext, archiveKey)
        val request = AgentRuntimeWire.RunRequest(
            runId = runId,
            prompt = promptText,
            images = emptyList(),
            config = config,
            history = history,
            handoff = AgentRuntimeWire.EntryHandoff(
                id = runId,
                source = AgentRuntimeWire.WECHAT_HANDOFF_SOURCE,
                payload = archivePayload.toJson(),
                dismissEntrySurfaceOnForegroundOperation = false,
            ),
            modelSessionId = archiveKey,
        )
        // AgentRuntimeClient.run 为阻塞等待（与定时任务相同），必须在 IO 线程调用。
        val outcome = withContext(Dispatchers.IO) {
            AgentRuntimeClient(appContext, AndroidAgentLogger).run(request) { _ -> }
        }
        return when (outcome) {
            is AgentRuntimeClient.RunOutcome.Completed -> {
                // 与定时任务一致：同进程直接确认结果，防 runtime_results 堆积；
                // 归档副本由 AgentRunArchiveStore 独立保存，不受影响。
                withContext(Dispatchers.IO) {
                    runCatching {
                        AgentRuntimeResultStore.remove(appContext, runId)
                    }.onFailure { failure ->
                        if (failure is CancellationException) throw failure
                        AndroidAgentLogger.warn(
                            "WeChat runtime result ack failed: type=${failure.safeLogType()}",
                        )
                    }
                }
                val result = outcome.result
                when {
                    result.ok && result.content.isNotBlank() -> Outcome.Reply(result.content)
                    result.ok -> Outcome.Failure(
                        appContext.getString(R.string.wechat_reply_empty),
                    )
                    else -> Outcome.Failure(
                        result.error?.takeIf { it.isNotBlank() }
                            ?: appContext.getString(R.string.wechat_reply_failed),
                    )
                }
            }
            AgentRuntimeClient.RunOutcome.Detached -> Outcome.Failure(
                appContext.getString(R.string.wechat_reply_failed),
            )
        }
    }

    /**
     * 工具开关跟随全局设置（与定时任务 [io.github.qilaiwing.eta.agent.scheduler.ScheduledTaskRunner]
     * 同一原则：RuntimeConfigRepository 不填充本地工具开关，必须显式以全局开关为基线）。
     * 应用透视仅限主会话，微信渠道一律不暴露。
     */
    private fun applyGlobalToolPolicy(
        base: AgentModelClient.ModelConfig,
    ): AgentModelClient.ModelConfig = base.copy(
        browserTools = Prefs.isEnabled(Prefs.Keys.AGENT_BROWSER_TOOLS),
        terminalTools = Prefs.isEnabled(Prefs.Keys.AGENT_TERMINAL_TOOLS),
        deviceDirectTools = Prefs.isEnabled(Prefs.Keys.AGENT_DEVICE_DIRECT_TOOLS),
        deviceSensitiveReadTools = Prefs.isEnabled(Prefs.Keys.AGENT_DEVICE_SENSITIVE_READ_TOOLS),
        deviceSensitiveActionTools = Prefs.isEnabled(Prefs.Keys.AGENT_DEVICE_SENSITIVE_ACTION_TOOLS),
        subagentTools = Prefs.isEnabled(Prefs.Keys.AGENT_SUBAGENT_ENABLED),
        appInspectTools = false,
        appInspectAdvanced = false,
    )

    private suspend fun loadHistory(
        context: Context,
        archiveKey: String,
    ): List<AgentModelClient.ConversationMessage> = withContext(Dispatchers.IO) {
        val conversationId = AgentConversationIdentity.archiveConversationId(
            AgentRuntimeWire.WECHAT_HANDOFF_SOURCE,
            archiveKey,
        )
        val stored = runCatching {
            val dao = EtaDatabase.get(context).conversationDao()
            val checkpoint = dao.contextCheckpoint(conversationId)
            AgentConversationCodec.decodeTranscript(checkpoint?.journalJson)
                .ifEmpty { AgentConversationCodec.decodeTranscript(checkpoint?.historyJson) }
                .ifEmpty {
                    dao.messagesPage(conversationId, limit = MAX_HISTORY_MESSAGES, offset = 0)
                        .mapNotNull { row ->
                            if (row.type != "user" && row.type != "assistant") return@mapNotNull null
                            if (row.content.isBlank()) return@mapNotNull null
                            AgentModelClient.ConversationMessage(
                                role = row.type,
                                content = row.content,
                                messageId = row.id,
                            )
                        }
                }
        }.onFailure { failure ->
            if (failure is CancellationException) throw failure
            AndroidAgentLogger.warn(
                "WeChat history load failed: type=${failure.safeLogType()}",
            )
        }.getOrDefault(emptyList())

        // 尚未被主聊天导入的归档运行（UI 未打开期间的往来）补在已存历史之后；
        // 导入后归档即被删除，不会与已存历史重复。
        val pending = runCatching {
            AgentRunArchiveStore.list(context)
                .filter { run ->
                    run.handoff.source == AgentRuntimeWire.WECHAT_HANDOFF_SOURCE &&
                        AgentExternalArchivePayload.from(run.handoff.payload)
                            ?.conversationKey == archiveKey
                }
                .sortedBy { it.createdAt }
                .flatMap { run ->
                    val payload = AgentExternalArchivePayload.from(run.handoff.payload)
                    buildList {
                        payload?.userText?.takeIf { it.isNotBlank() }?.let { userText ->
                            add(
                                AgentModelClient.ConversationMessage(
                                    role = "user",
                                    content = userText,
                                ),
                            )
                        }
                        run.result.content.takeIf { run.result.ok && it.isNotBlank() }?.let {
                            add(
                                AgentModelClient.ConversationMessage(
                                    role = "assistant",
                                    content = it,
                                ),
                            )
                        }
                    }
                }
        }.getOrDefault(emptyList())

        (stored + pending).takeLast(MAX_HISTORY_MESSAGES)
    }

    private const val MAX_HISTORY_MESSAGES = 60
}
