package io.github.qilaiwing.eta.agent.runtime

import android.content.SharedPreferences
import io.github.qilaiwing.eta.agent.inspect.AppInspectConfig
import io.github.qilaiwing.eta.agent.inspect.AppInspectTier
import io.github.qilaiwing.eta.agent.model.provider.AgentModelClient
import io.github.qilaiwing.eta.agent.model.provider.CustomBodyFilter
import io.github.qilaiwing.eta.config.Prefs
import io.github.qilaiwing.eta.data.model.ReasoningEffort
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import org.json.JSONObject

/** Runtime 自己裁决可选能力，不能把入口进程提交的布尔值当作授权。 */
internal object AgentRuntimePolicy {
    data class Permissions(
        val terminalTools: Boolean,
        val browserTools: Boolean,
        val deviceDirectTools: Boolean = false,
        val deviceSensitiveReadTools: Boolean = false,
        val deviceSensitiveActionTools: Boolean = false,
        val autoCompaction: Boolean = Prefs.Keys.BOOLEAN_DEFAULTS.getValue(Prefs.Keys.AGENT_AUTO_COMPACTION_ENABLED),
        val subagentTools: Boolean = Prefs.Keys.BOOLEAN_DEFAULTS.getValue(Prefs.Keys.AGENT_SUBAGENT_ENABLED),
        val virtualDisplay: Boolean = Prefs.Keys.BOOLEAN_DEFAULTS.getValue(Prefs.Keys.AGENT_VIRTUAL_DISPLAY_ENABLED),
        val appInspectTools: Boolean = false,
        val appInspectAdvanced: Boolean = false,
    )

    fun permissions(
        preferences: SharedPreferences?,
        appInspectConfig: AppInspectConfig = AppInspectConfig(),
    ): Permissions {
        val appInspectTools = appInspectConfig.enabled
        val appInspectAdvanced = appInspectTools && appInspectConfig.effectiveTier == AppInspectTier.ADVANCED
        return Permissions(
            terminalTools = preferences.allowed(Prefs.Keys.AGENT_TERMINAL_TOOLS),
            browserTools = preferences.allowed(Prefs.Keys.AGENT_BROWSER_TOOLS),
            deviceDirectTools = preferences.allowed(Prefs.Keys.AGENT_DEVICE_DIRECT_TOOLS),
            deviceSensitiveReadTools =
                preferences.allowed(Prefs.Keys.AGENT_DEVICE_SENSITIVE_READ_TOOLS),
            deviceSensitiveActionTools =
                preferences.allowed(Prefs.Keys.AGENT_DEVICE_SENSITIVE_ACTION_TOOLS),
            autoCompaction = preferences.allowed(Prefs.Keys.AGENT_AUTO_COMPACTION_ENABLED),
            subagentTools = preferences.allowed(Prefs.Keys.AGENT_SUBAGENT_ENABLED),
            virtualDisplay = preferences.allowed(Prefs.Keys.AGENT_VIRTUAL_DISPLAY_ENABLED),
            appInspectTools = appInspectTools,
            appInspectAdvanced = appInspectAdvanced,
        )
    }

    fun constrain(
        config: AgentModelClient.ModelConfig,
        permissions: Permissions,
    ): AgentModelClient.ModelConfig {
        val effectiveEffort = config.effectiveReasoningEffort
        val thinkingEnabled = effectiveEffort.enablesReasoning
        val appInspectTools = config.appInspectTools && permissions.appInspectTools
        val appInspectAdvanced = appInspectTools &&
            config.appInspectAdvanced && permissions.appInspectAdvanced
        val constrained = config.copy(
            terminalTools = config.terminalTools && permissions.terminalTools,
            browserTools = config.browserTools && permissions.browserTools,
            deviceDirectTools = config.deviceDirectTools && permissions.deviceDirectTools,
            deviceSensitiveReadTools =
                config.deviceSensitiveReadTools && permissions.deviceSensitiveReadTools,
            deviceSensitiveActionTools =
                config.deviceSensitiveActionTools && permissions.deviceSensitiveActionTools,
            thinkingEnabled = thinkingEnabled,
            reasoningEffort = effectiveEffort,
            autoCompactionEnabled = config.autoCompactionEnabled && permissions.autoCompaction,
            subagentTools = config.subagentTools && permissions.subagentTools,
            appInspectTools = appInspectTools,
            appInspectAdvanced = appInspectAdvanced,
        )
        // Default 时保留自定义思考字段（用户高级覆盖）；显式档位与 Off 时剥离全部
        // 思考相关 key，避免自定义字段与编码器注入的档位互相冲突。
        if (effectiveEffort == ReasoningEffort.DEFAULT) return constrained
        return constrained.copy(
            extraBodyJson = stripThinkingOverrides(constrained.extraBodyJson),
            customBody = constrained.customBody.mapNotNull { body ->
                when {
                    body.key.isThinkingContainerKey() -> {
                        val stripped = body.value.stripThinkingOverrides(body.key)
                        if (stripped is JsonObject && stripped.isEmpty()) null
                        else body.copy(value = stripped)
                    }
                    body.key.isThinkingKey() -> null
                    else -> body.copy(value = body.value.stripThinkingOverrides())
                }
            },
        )
    }

    private fun SharedPreferences?.allowed(key: String): Boolean {
        if (this == null) return false
        val default = Prefs.Keys.BOOLEAN_DEFAULTS[key] ?: false
        return runCatching { getBoolean(key, default) }.getOrDefault(false)
    }

    private fun stripThinkingOverrides(raw: String): String {
        if (raw.isBlank()) return raw
        return runCatching {
            JSONObject(raw).also { it.stripThinkingOverrides() }.toString()
        }.getOrDefault(raw)
    }

    private fun JSONObject.stripThinkingOverrides(containerKey: String? = null) {
        val keys = keys().asSequence().toList()
        keys.forEach { key ->
            val isThinking = if (containerKey != null) {
                CustomBodyFilter.isThinkingSubKey(containerKey, key)
            } else {
                key.isThinkingKey()
            }
            when (val child = opt(key)) {
                is JSONObject -> when {
                    key.isThinkingContainerKey() -> {
                        child.stripThinkingOverrides(key)
                        if (child.length() == 0) remove(key)
                    }
                    isThinking -> remove(key)
                    else -> child.stripThinkingOverrides()
                }
                is org.json.JSONArray -> {
                    if (isThinking) {
                        remove(key)
                    } else {
                        for (index in 0 until child.length()) {
                            (child.opt(index) as? JSONObject)?.stripThinkingOverrides()
                        }
                    }
                }
                else -> if (isThinking) remove(key)
            }
        }
    }

    private fun JsonElement.stripThinkingOverrides(containerKey: String? = null): JsonElement =
        when (this) {
            is JsonObject -> JsonObject(
                entries.mapNotNull { (key, value) ->
                    val isThinking = if (containerKey != null) {
                        CustomBodyFilter.isThinkingSubKey(containerKey, key)
                    } else {
                        key.isThinkingKey()
                    }
                    when {
                        key.isThinkingContainerKey() -> {
                            val stripped = value.stripThinkingOverrides(key)
                            if (stripped is JsonObject && stripped.isEmpty()) null else key to stripped
                        }
                        isThinking -> null
                        else -> key to value.stripThinkingOverrides()
                    }
                }.toMap()
            )
            is JsonArray -> JsonArray(map { it.stripThinkingOverrides() })
            else -> this
        }

    private fun String.isThinkingKey(): Boolean = CustomBodyFilter.isThinkingKey(this)

    private fun String.isThinkingContainerKey(): Boolean =
        CustomBodyFilter.isThinkingContainerKey(this)
}
