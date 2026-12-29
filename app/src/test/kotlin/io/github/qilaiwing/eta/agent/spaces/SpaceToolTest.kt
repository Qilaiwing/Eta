package io.github.qilaiwing.eta.agent.spaces

import android.app.Application
import io.github.qilaiwing.eta.data.model.SpaceIcon
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class SpaceToolTest {
    @Test
    fun parsesCreateArguments() {
        val result = SpaceToolArgumentParser.parse(
            JSONObject()
                .put("action", "create")
                .put("title", "Counter")
                .put("icon", "chart")
                .put("html", "<html><body>x</body></html>")
                .put("state", JSONObject().put("count", 1))
                .toString(),
        )
        val ok = result as SpaceToolParseResult.Ok
        assertEquals("create", ok.arguments.action)
        assertEquals("Counter", ok.arguments.title)
        assertEquals(SpaceIcon.CHART, ok.arguments.icon)
        assertEquals("""{"count":1}""", ok.arguments.stateJson)
    }

    @Test
    fun rejectsInvalidActionMissingIdStateAndIcon() {
        fun code(json: String): String =
            (SpaceToolArgumentParser.parse(json) as SpaceToolParseResult.Error).code
        assertEquals("INVALID_ARGUMENTS", code("not json"))
        assertEquals("INVALID_ACTION", code("""{"action":"explode"}"""))
        assertEquals("MISSING_SPACE_ID", code("""{"action":"update","title":"x"}"""))
        assertEquals("MISSING_SPACE_ID", code("""{"action":"get"}"""))
        assertEquals(
            "SPACE_STATE_INVALID",
            code("""{"action":"create","title":"t","html":"<p>x</p>","state":[1]}"""),
        )
        assertEquals(
            "INVALID_ICON",
            code("""{"action":"create","title":"t","html":"<p>x</p>","icon":"nope"}"""),
        )
    }

    @Test
    fun updateWithoutStateKeepsStateUntouched() {
        val result = SpaceToolArgumentParser.parse(
            """{"action":"update","space_id":"space-1","html":"<p>new</p>"}""",
        ) as SpaceToolParseResult.Ok
        assertEquals(null, result.arguments.stateJson)
        assertEquals(null, result.arguments.title)
    }

    @Test
    fun parsesDeletePatchHistoryRollbackAndGetOptions() {
        val delete = SpaceToolArgumentParser.parse(
            """{"action":"delete","space_id":"space-1","confirm":true}""",
        ) as SpaceToolParseResult.Ok
        assertEquals(true, delete.arguments.confirm)

        val patch = SpaceToolArgumentParser.parse(
            """{"action":"patch_html","space_id":"space-1","old_text":"<p>a</p>","new_text":"","expected_revision":3}""",
        ) as SpaceToolParseResult.Ok
        assertEquals("<p>a</p>", patch.arguments.oldText)
        assertEquals("", patch.arguments.newText)
        assertEquals(3L, patch.arguments.expectedRevision)

        val rollback = SpaceToolArgumentParser.parse(
            """{"action":"rollback","space_id":"space-1","target_revision":2}""",
        ) as SpaceToolParseResult.Ok
        assertEquals(2L, rollback.arguments.targetRevision)

        val get = SpaceToolArgumentParser.parse(
            """{"action":"get","space_id":"space-1","include_html":false,"state_keys":["count","name"]}""",
        ) as SpaceToolParseResult.Ok
        assertEquals(false, get.arguments.includeHtml)
        assertEquals(listOf("count", "name"), get.arguments.stateKeys)
        // include_html 缺省 true，兼容旧行为。
        val legacyGet = SpaceToolArgumentParser.parse(
            """{"action":"get","space_id":"space-1"}""",
        ) as SpaceToolParseResult.Ok
        assertEquals(true, legacyGet.arguments.includeHtml)

        // validate 可只传 html（检候选代码），不强制 space_id。
        val validate = SpaceToolArgumentParser.parse(
            """{"action":"validate","html":"<p>x</p>"}""",
        ) as SpaceToolParseResult.Ok
        assertEquals(null, validate.arguments.spaceId)

        val update = SpaceToolArgumentParser.parse(
            """{"action":"update","space_id":"space-1","state_patch":{"count":2,"gone":null},"expected_revision":5}""",
        ) as SpaceToolParseResult.Ok
        assertEquals("""{"count":2,"gone":null}""", update.arguments.statePatchJson)
        assertEquals(null, update.arguments.stateJson)
    }

    @Test
    fun rejectsConflictingStateAndBadNewArgumentTypes() {
        fun code(json: String): String =
            (SpaceToolArgumentParser.parse(json) as SpaceToolParseResult.Error).code
        assertEquals(
            "SPACE_STATE_PATCH_CONFLICT",
            code("""{"action":"update","space_id":"s","state":{},"state_patch":{}}"""),
        )
        assertEquals(
            "SPACE_STATE_INVALID",
            code("""{"action":"update","space_id":"s","state_patch":[1]}"""),
        )
        assertEquals("MISSING_SPACE_ID", code("""{"action":"delete","confirm":true}"""))
        assertEquals("MISSING_SPACE_ID", code("""{"action":"history"}"""))
        assertEquals(
            "INVALID_ARGUMENTS",
            code("""{"action":"get","space_id":"s","include_html":"false"}"""),
        )
        assertEquals(
            "INVALID_ARGUMENTS",
            code("""{"action":"update","space_id":"s","expected_revision":1.5}"""),
        )
        assertEquals(
            "INVALID_ARGUMENTS",
            code("""{"action":"get","space_id":"s","state_keys":[1]}"""),
        )
    }

    @Test
    fun catalogDescriptionStatesExactPersistenceSemantics() {
        val tools = org.json.JSONArray()
        SpaceToolCatalog.appendTo(tools)
        val description = tools.getJSONObject(0)
            .getJSONObject("function").getString("description")
        // A3：不得再宣称自动持久化，必须给 setState 模板与初始化恢复。
        assertFalse(description.contains("页面状态自动持久化"))
        assertTrue(description.contains("EtaSpace.setState"))
        assertTrue(description.contains("EtaSpace.getState()"))
        assertTrue(description.contains("不会自动保存"))
        val actions = tools.getJSONObject(0).getJSONObject("function")
            .getJSONObject("parameters").getJSONObject("properties")
            .getJSONObject("action").getJSONArray("enum").toString()
        assertTrue(actions.contains("delete"))
        assertTrue(actions.contains("patch_html"))
        assertTrue(actions.contains("rollback"))
    }

    @Test
    fun htmlDocumentInjectsCspThemeAndBridge() {
        val colors = SpaceHtmlDocument.ThemeColors(
            background = "#000000",
            surface = "#111111",
            text = "#ffffff",
            muted = "#aaaaaa",
            accent = "#3b82f6",
            border = "#333333",
        )
        val doc = SpaceHtmlDocument.build(
            "<html><head><title>t</title></head><body><script>1</script></body></html>",
            isDark = true,
            colors = colors,
        )
        assertTrue(doc.contains("Content-Security-Policy"))
        assertTrue(doc.contains("default-src 'none'"))
        assertTrue(doc.contains("--eta-bg: #000000"))
        assertTrue(doc.contains("data-eta-theme', 'dark'"))
        assertTrue(doc.contains("window.EtaSpace"))
        // 注入块必须在页面自身脚本之前。
        assertTrue(doc.indexOf("window.EtaSpace") < doc.indexOf("<script>1</script>"))

        val fragment = SpaceHtmlDocument.build("<p>hi</p>", isDark = false, colors = colors)
        assertTrue(fragment.startsWith("<!DOCTYPE html>"))
        assertTrue(fragment.contains("<p>hi</p>"))
        assertTrue(fragment.contains("'light'"))
    }
}
