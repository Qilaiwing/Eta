package io.github.qilaiwing.eta.data.model

import io.github.qilaiwing.eta.data.db.SpaceEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SpaceModelTest {
    @Test
    fun stateCodecAcceptsOnlyJsonObjects() {
        assertEquals("{}", SpaceStateCodec.normalize(null))
        assertEquals("{}", SpaceStateCodec.normalize("  "))
        assertEquals("""{"count":2}""", SpaceStateCodec.normalize(""" { "count" : 2 } """))
        assertNull(SpaceStateCodec.normalize("[1,2]"))
        assertNull(SpaceStateCodec.normalize("42"))
        assertNull(SpaceStateCodec.normalize("\"text\""))
        assertNull(SpaceStateCodec.normalize("{not json"))
    }

    @Test
    fun stateCodecRejectsOversizedState() {
        val huge = """{"blob":"""" + "a".repeat(SpaceLimits.MAX_STATE_BYTES) + "\"}"
        assertNull(SpaceStateCodec.normalize(huge))
    }

    @Test
    fun htmlValidatorChecksBlankAndSize() {
        assertEquals("space_html_empty", SpaceHtmlValidator.validate(null))
        assertEquals("space_html_empty", SpaceHtmlValidator.validate("   "))
        assertNull(SpaceHtmlValidator.validate("<html><body>hi</body></html>"))
        assertEquals(
            "space_html_too_large",
            SpaceHtmlValidator.validate("a".repeat(SpaceLimits.MAX_HTML_BYTES + 1)),
        )
    }

    @Test
    fun titleNormalizationStripsControlsAndTruncates() {
        assertNull(normalizeSpaceTitle(null))
        assertNull(normalizeSpaceTitle("  \n "))
        assertEquals("My space", normalizeSpaceTitle("  My\nspace  ".replace("\n", "")))
        assertEquals(
            SpaceLimits.MAX_TITLE_LENGTH,
            normalizeSpaceTitle("x".repeat(200))?.length,
        )
    }

    @Test
    fun entityRoundTripPreservesFieldsAndNormalizesState() {
        val space = Space(
            id = "space-1",
            title = "Counter",
            icon = SpaceIcon.CHART,
            html = "<html></html>",
            stateJson = """{"count":3}""",
            sourceConversationId = "conv-1",
            createdAt = 10L,
            updatedAt = 20L,
            revision = 7L,
            contentUpdatedAt = 20L,
            stateUpdatedAt = 25L,
            lastOpenedAt = 30L,
        )
        assertEquals(space, space.toEntity().toDomain())

        val dirty = SpaceEntity(
            id = "space-2",
            title = "Old",
            icon = "unknown-icon",
            contentType = "unknown-type",
            html = "<p>x</p>",
            stateJson = "not json",
            sourceConversationId = " ",
            createdAt = 1L,
            updatedAt = 2L,
        ).toDomain()
        assertEquals(SpaceIcon.WIDGET, dirty.icon)
        assertEquals(SpaceContentType.HTML, dirty.contentType)
        assertEquals("{}", dirty.stateJson)
        assertNull(dirty.sourceConversationId)
        // 旧行 content_updated_at=0 时以 updated_at 兜底。
        assertEquals(2L, dirty.contentUpdatedAt)
        assertEquals(1L, dirty.revision)
    }

    @Test
    fun mergePatchMergesRecursivelyDeletesNullAndReplacesArrays() {
        val merged = SpaceStateCodec.mergePatch(
            """{"count":1,"user":{"name":"a","tags":["x"]},"gone":true}""",
            """{"user":{"tags":["y","z"],"extra":1},"gone":null,"count":2}""",
        )
        assertEquals(
            """{"count":2,"user":{"name":"a","tags":["y","z"],"extra":1}}""",
            merged,
        )
        // patch 对象覆盖标量时按空对象递归；非法入参拒绝。
        assertEquals(
            """{"a":{"b":1}}""",
            SpaceStateCodec.mergePatch("""{"a":5}""", """{"a":{"b":1}}"""),
        )
        assertNull(SpaceStateCodec.mergePatch("""{"a":1}""", "[1]"))
        assertNull(SpaceStateCodec.mergePatch("not json", """{"a":1}"""))
        // 合并结果超限拒绝，不截断。
        val hugePatch = "{\"blob\":\"" + "a".repeat(SpaceLimits.MAX_STATE_BYTES) + "\"}"
        assertNull(SpaceStateCodec.mergePatch("{}", hugePatch))
    }
}
