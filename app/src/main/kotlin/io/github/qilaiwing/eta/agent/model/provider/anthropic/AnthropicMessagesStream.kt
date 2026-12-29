package io.github.qilaiwing.eta.agent.model.provider.anthropic

import io.github.qilaiwing.eta.R
import io.github.qilaiwing.eta.agent.model.AgentAssistantBlock
import io.github.qilaiwing.eta.agent.model.AgentMessage
import io.github.qilaiwing.eta.agent.model.ProviderReplayOrigin
import io.github.qilaiwing.eta.agent.model.ProviderReplayState
import io.github.qilaiwing.eta.agent.model.provider.AgentModelFailure
import io.github.qilaiwing.eta.agent.model.provider.AssistantBlockKind
import io.github.qilaiwing.eta.agent.model.provider.AssistantStopReason
import io.github.qilaiwing.eta.agent.model.provider.EndpointKind
import io.github.qilaiwing.eta.agent.model.provider.ProviderEvent
import io.github.qilaiwing.eta.agent.model.provider.readProviderSse
import io.github.qilaiwing.eta.agent.runtime.AgentRunController
import io.github.qilaiwing.eta.agent.runtime.AgentTokenUsage
import io.github.qilaiwing.eta.core.AppStrings
import java.io.InputStream
import org.json.JSONObject

internal object AnthropicMessagesStream {
    fun read(
        stream: InputStream?,
        runController: AgentRunController,
        origin: ProviderReplayOrigin = ProviderReplayOrigin.of(EndpointKind.ANTHROPIC_MESSAGES),
        requireThinkingSignature: Boolean = true,
        onEvent: (ProviderEvent) -> Unit,
    ): AgentMessage.Assistant {
        if (stream == null) {
            error(AppStrings.get(R.string.provider_err_no_response_stream, "Anthropic 未返回响应流"))
        }

        val blocks = linkedMapOf<Int, AnthropicBlock>()
        var sawMessageStop = false
        var finishReason: String? = null
        var stopDetails: JSONObject? = null
        var usage: AgentTokenUsage? = null

        readProviderSse(stream, runController) { event, data ->
            val payload = data.trim()
            if (payload.isEmpty()) return@readProviderSse true
            val result = processEvent(
                event = event,
                payload = payload,
                blocks = blocks,
                onEvent = onEvent,
            )
            if (result.messageStop) sawMessageStop = true
            result.finishReason?.let { finishReason = it }
            result.stopDetails?.let { stopDetails = it }
            result.usage?.let { delta ->
                val merged = usage?.mergedWith(delta) ?: delta
                usage = merged
                onEvent(ProviderEvent.Usage(merged, merged.contextTokens))
            }
            !sawMessageStop
        }
        if (!sawMessageStop) throw AgentModelFailure.incompleteStream(
            AppStrings.get(R.string.provider_err_anthropic_stream_not_ended, "Anthropic SSE 流未正常结束"),
        )
        if (blocks.values.any { it.type in setOf("text", "thinking", "redacted_thinking", "tool_use") && !it.stopped }) {
            throw AgentModelFailure.incompleteStream(
                AppStrings.get(R.string.provider_err_anthropic_block_not_ended, "Anthropic SSE 内容块未正常结束"),
            )
        }
        val toolCallBlocks = blocks.values
            .filter { it.type == "tool_use" && it.name.isNotBlank() }
            .sortedBy { it.index }
        // 网关/中转可能确定性剥掉 signature_delta：此时整轮抛错只会让重试
        // 以相同方式失败 8 次。改为降级保留工具回合，无签名 thinking 仅供
        // 本地展示，请求组装时由 AnthropicMessagesRequest 剥离不回放。
        val hasUnsignedThinking = blocks.values.any { it.type == "thinking" && it.signature.isEmpty() }
        if (requireThinkingSignature && toolCallBlocks.isNotEmpty() && hasUnsignedThinking) {
            // 降级路径：不抛错，签名缺失在回放层处理。
        }

        val resolvedToolIds = toolCallBlocks.mapIndexed { position, block ->
            block.index to block.id.ifBlank { "tool_call_$position" }
        }.toMap()

        val orderedBlocks = blocks.values.sortedBy { it.index }.mapNotNull { block ->
            when (block.type) {
                "text" -> AgentAssistantBlock.Text(text = block.text.toString())
                "thinking" -> AgentAssistantBlock.Thinking(
                    thinking = block.thinking.toString(),
                    signature = block.signature.toString().takeIf { it.isNotEmpty() },
                )
                "redacted_thinking" -> AgentAssistantBlock.Thinking(
                    thinking = "",
                    signature = block.redactedData,
                    redacted = true,
                )
                "tool_use" -> if (block.name.isBlank()) {
                    null
                } else {
                    AgentAssistantBlock.ToolCall(
                        id = resolvedToolIds.getValue(block.index),
                        name = block.name,
                        argumentsJson = block.arguments.toString().ifBlank { "{}" },
                    )
                }
                else -> null
            }
        }

        val hasSignedOrRedactedThinking = orderedBlocks.any { block ->
            block is AgentAssistantBlock.Thinking && (block.redacted || !block.signature.isNullOrEmpty())
        }
        val explanation = stopDetails
            ?.let { details -> details.optString("explanation").takeUnless { details.isNull("explanation") } }
            ?.trim()
            ?.takeIf { it.isNotEmpty() }

        return AgentMessage.Assistant(
            blocks = orderedBlocks,
            stopReason = AssistantStopReason.fromWireValue(finishReason),
            rawStopReason = finishReason.orEmpty(),
            refusalExplanation = explanation,
            replayState = if (toolCallBlocks.isNotEmpty() || hasSignedOrRedactedThinking) {
                ProviderReplayState.AnthropicSignedTurn(
                    origin = origin,
                    hasToolCalls = toolCallBlocks.isNotEmpty(),
                )
            } else {
                null
            },
        )
    }

    private fun processEvent(
        event: String,
        payload: String,
        blocks: MutableMap<Int, AnthropicBlock>,
        onEvent: (ProviderEvent) -> Unit,
    ): EventResult {
        if (payload == "[DONE]") return EventResult(messageStop = true)
        val json = JSONObject(payload)
        val type = json.optString("type").ifBlank { event }

        fun appendVisibleDelta(block: AnthropicBlock, text: String) {
            if (text.isEmpty()) return
            val kind = when (block.type) {
                "text" -> {
                    block.text.append(text)
                    AssistantBlockKind.TEXT
                }
                "thinking" -> {
                    block.thinking.append(text)
                    AssistantBlockKind.THINKING
                }
                else -> return
            }
            onEvent(ProviderEvent.BlockDelta(kind, block.index, text))
        }

        return when (type) {
            "error" -> throw AgentModelFailure.stream(
                json.optJSONObject("error") ?: JSONObject(),
                AppStrings.get(R.string.provider_err_anthropic_sse_error, "Anthropic SSE 返回错误"),
            )
            "message_start" -> EventResult(usage = parseUsage(json.optJSONObject("message")?.optJSONObject("usage")))
            "content_block_start" -> {
                val index = json.optInt("index")
                val block = json.optJSONObject("content_block") ?: JSONObject()
                // 部分网关会先发 delta 再发 start，或重复发 start：合并进已有块，
                // 不能覆盖掉已捕获的 signature/thinking 累积。
                val existing = blocks[index]
                val item = existing ?: AnthropicBlock(index = index)
                if (block.optString("type").isNotEmpty()) item.type = block.optString("type")
                if (block.optString("id").isNotEmpty()) item.id = block.optString("id")
                if (block.optString("name").isNotEmpty()) item.name = block.optString("name")
                if (block.optString("data").isNotEmpty()) item.redactedData = block.optString("data")
                val startSignature = block.optString("signature")
                if (startSignature.isNotEmpty() && item.signature.isEmpty()) {
                    item.signature.append(startSignature)
                }
                if (item.arguments.isEmpty()) {
                    block.optJSONObject("input")
                        ?.takeIf { it.length() > 0 }
                        ?.let { item.arguments.append(it.toString()) }
                }
                blocks[index] = item
                when (item.type) {
                    "text" -> {
                        onEvent(ProviderEvent.BlockStart(AssistantBlockKind.TEXT, index))
                        if (item.text.isEmpty()) {
                            appendVisibleDelta(item, (block.opt("text") as? String).orEmpty())
                        }
                    }
                    "thinking" -> {
                        onEvent(ProviderEvent.BlockStart(AssistantBlockKind.THINKING, index))
                        if (item.thinking.isEmpty()) {
                            appendVisibleDelta(item, (block.opt("thinking") as? String).orEmpty())
                        }
                    }
                    "tool_use" -> onEvent(
                        ProviderEvent.BlockStart(
                            kind = AssistantBlockKind.TOOL_CALL,
                            index = index,
                            blockId = item.id.ifBlank { null },
                            name = item.name.ifBlank { null },
                        ),
                    )
                }
                EventResult()
            }
            "content_block_delta" -> {
                val index = json.optInt("index")
                val delta = json.optJSONObject("delta") ?: JSONObject()
                when (delta.optString("type")) {
                    "text_delta" -> {
                        val block = blocks.getOrPut(index) { AnthropicBlock(index = index, type = "text") }
                        appendVisibleDelta(block, (delta.opt("text") as? String).orEmpty())
                    }
                    "thinking_delta" -> {
                        val block = blocks.getOrPut(index) { AnthropicBlock(index = index, type = "thinking") }
                        appendVisibleDelta(block, (delta.opt("thinking") as? String).orEmpty())
                    }
                    "signature_delta" -> {
                        val block = blocks.getOrPut(index) { AnthropicBlock(index = index, type = "thinking") }
                        if (block.type.isEmpty()) block.type = "thinking"
                        block.signature.append(delta.optString("signature"))
                    }
                    "input_json_delta" -> {
                        val partial = delta.optString("partial_json")
                        if (partial.isNotEmpty()) {
                            val block = blocks.getOrPut(index) { AnthropicBlock(index = index, type = "tool_use") }
                            block.arguments.append(partial)
                            onEvent(
                                ProviderEvent.BlockDelta(
                                    kind = AssistantBlockKind.TOOL_CALL,
                                    index = index,
                                    delta = partial,
                                ),
                            )
                        }
                    }
                }
                EventResult()
            }
            "content_block_stop" -> {
                val index = json.optInt("index")
                val block = blocks[index] ?: return EventResult()
                // 部分网关只在 stop 事件的 content_block 里带完整 signature/data。
                json.optJSONObject("content_block")?.let { finalBlock ->
                    val finalSignature = finalBlock.optString("signature")
                    if (finalSignature.isNotEmpty() && block.signature.isEmpty()) {
                        block.signature.append(finalSignature)
                    }
                    if (finalBlock.optString("data").isNotEmpty() && block.redactedData.isEmpty()) {
                        block.redactedData = finalBlock.optString("data")
                    }
                }
                if (block.stopped) return EventResult()
                block.stopped = true
                val kind = when (block.type) {
                    "text" -> AssistantBlockKind.TEXT
                    "thinking" -> AssistantBlockKind.THINKING
                    "tool_use" -> AssistantBlockKind.TOOL_CALL
                    else -> return EventResult()
                }
                onEvent(
                    ProviderEvent.BlockEnd(
                        kind = kind,
                        index = index,
                        blockId = block.id.ifBlank { null },
                        name = block.name.ifBlank { null },
                        content = block.content(),
                    ),
                )
                EventResult()
            }
            "message_delta" -> {
                val delta = json.optJSONObject("delta")
                EventResult(
                    finishReason = delta?.optString("stop_reason")?.takeIf { it.isNotBlank() },
                    stopDetails = delta?.optJSONObject("stop_details"),
                    usage = parseUsage(json.optJSONObject("usage")),
                )
            }
            "message_stop" -> EventResult(messageStop = true)
            else -> EventResult()
        }
    }

    private data class AnthropicBlock(
        val index: Int,
        var type: String = "",
        var id: String = "",
        var name: String = "",
        var redactedData: String = "",
        var stopped: Boolean = false,
        val signature: StringBuilder = StringBuilder(),
        val text: StringBuilder = StringBuilder(),
        val thinking: StringBuilder = StringBuilder(),
        val arguments: StringBuilder = StringBuilder(),
    ) {
        fun content(): String =
            when (type) {
                "text" -> text.toString()
                "thinking" -> thinking.toString()
                else -> arguments.toString()
            }
    }

    private data class EventResult(
        val messageStop: Boolean = false,
        val finishReason: String? = null,
        val stopDetails: JSONObject? = null,
        val usage: AgentTokenUsage? = null,
    )

    /**
     * Anthropic 不返回 total_tokens；本次请求实际占用的上下文是未缓存输入与缓存读写之和，
     * 自动压缩与输入框用量都以它为准。
     */
    private fun parseUsage(usage: JSONObject?): AgentTokenUsage? {
        usage ?: return null
        val input = usage.firstInt("input_tokens")
        val cacheRead = usage.firstInt("cache_read_input_tokens")
        val cacheWrite = usage.firstInt("cache_creation_input_tokens")
        val thinkingTokens = usage.firstInt("thinking_output_tokens")
            ?: usage.optJSONObject("output_tokens_details")?.firstInt("thinking_tokens")
        return AgentTokenUsage(
            contextTokens = input?.let { it + (cacheRead ?: 0) + (cacheWrite ?: 0) },
            inputTokens = input,
            outputTokens = usage.firstInt("output_tokens"),
            reasoningTokens = thinkingTokens,
            cachedTokens = cacheRead,
            cacheWriteTokens = cacheWrite,
        ).takeUnless { it.isEmpty }
    }

    /**
     * message_start 给出输入用量，message_delta 给出累计输出，部分兼容端点只在 delta 中补发部分字段；
     * 后到的非空字段覆盖先到的，避免输出用量把输入与上下文占用清空。
     */
    private fun AgentTokenUsage.mergedWith(later: AgentTokenUsage) = AgentTokenUsage(
        contextTokens = later.contextTokens ?: contextTokens,
        inputTokens = later.inputTokens ?: inputTokens,
        outputTokens = later.outputTokens ?: outputTokens,
        reasoningTokens = later.reasoningTokens ?: reasoningTokens,
        cachedTokens = later.cachedTokens ?: cachedTokens,
        cacheWriteTokens = later.cacheWriteTokens ?: cacheWriteTokens,
    )

    private fun JSONObject.firstInt(vararg keys: String): Int? {
        for (key in keys) {
            if (!has(key) || isNull(key)) continue
            when (val raw = opt(key)) {
                is Number -> return raw.toInt()
                is String -> raw.toIntOrNull()?.let { return it }
            }
        }
        return null
    }
}
