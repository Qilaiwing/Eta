package io.github.qilaiwing.eta.agent.spaces

import org.json.JSONObject

/**
 * RFC 7396 JSON Merge Patch：patch 中 null 删键、对象递归合并、
 * 数组/标量整体替换。宿主桥 patchState 与 validate mock 桥共用，
 * 保证两处合并语义一致。原地修改并返回 [target]。
 */
internal fun mergeSpaceStatePatch(target: JSONObject, patch: JSONObject): JSONObject {
    val keys = patch.keys()
    while (keys.hasNext()) {
        val key = keys.next()
        val value = patch.opt(key)
        when {
            value == null || value == JSONObject.NULL -> target.remove(key)
            value is JSONObject -> {
                val existing = target.optJSONObject(key) ?: JSONObject()
                target.put(key, mergeSpaceStatePatch(existing, value))
            }
            else -> target.put(key, value)
        }
    }
    return target
}
