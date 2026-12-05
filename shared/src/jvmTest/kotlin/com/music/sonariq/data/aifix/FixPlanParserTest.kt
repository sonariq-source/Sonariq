package com.music.sonariq.data.aifix

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * [FixPlanParser] against the shapes a model actually returns: clean
 * JSON, fenced JSON, JSON with prose around it — and the malformed
 * replies that must come back [PlanParseResult.Invalid], never a throw.
 */
class FixPlanParserTest {

    private val cleanJson = """
        {"diagnosis":"Lyrics cache holds a bad entry",
         "actions":[{"tool":"clear_lyrics_cache"},
                    {"tool":"refetch_lyrics","args":{"videoId":"abc123"}}],
         "explanation":"I will clear the saved lyrics and fetch them again."}
    """.trimIndent()

    @Test
    fun cleanJsonParses() {
        val result = FixPlanParser.parse(cleanJson)
        assertTrue(result is PlanParseResult.Ok)
        val plan = result.plan
        assertEquals("Lyrics cache holds a bad entry", plan.diagnosis)
        assertEquals(2, plan.actions.size)
        assertEquals(FixAction(FixTools.CLEAR_LYRICS_CACHE), plan.actions[0])
        assertEquals(
            FixAction(FixTools.REFETCH_LYRICS, mapOf("videoId" to "abc123")),
            plan.actions[1],
        )
        assertTrue(plan.explanation.isNotBlank())
    }

    @Test
    fun fencedJsonParses() {
        val result = FixPlanParser.parse("```json\n$cleanJson\n```")
        assertTrue(result is PlanParseResult.Ok)
        assertEquals(2, result.plan.actions.size)
    }

    @Test
    fun proseWrappedJsonParses() {
        val raw = "Here is what I found:\n$cleanJson\nLet me know if that helps."
        val result = FixPlanParser.parse(raw)
        assertTrue(result is PlanParseResult.Ok)
        assertEquals("Lyrics cache holds a bad entry", result.plan.diagnosis)
    }

    @Test
    fun actionWithoutArgsDefaultsToEmpty() {
        val raw = """{"diagnosis":"d","actions":[{"tool":"reset_player"}],"explanation":"e"}"""
        val result = FixPlanParser.parse(raw)
        assertTrue(result is PlanParseResult.Ok)
        assertEquals(emptyMap(), result.plan.actions.single().args)
    }

    @Test
    fun malformedJsonIsInvalid() {
        assertTrue(FixPlanParser.parse("not json at all") is PlanParseResult.Invalid)
        assertTrue(FixPlanParser.parse("{diagnosis: broken") is PlanParseResult.Invalid)
        assertTrue(FixPlanParser.parse("") is PlanParseResult.Invalid)
    }

    @Test
    fun missingFieldsAreInvalid() {
        assertTrue(
            FixPlanParser.parse("""{"actions":[],"explanation":"e"}""")
                is PlanParseResult.Invalid,
        )
        assertTrue(
            FixPlanParser.parse("""{"diagnosis":"d","explanation":"e"}""")
                is PlanParseResult.Invalid,
        )
        assertTrue(
            FixPlanParser.parse("""{"diagnosis":"d","actions":[]}""")
                is PlanParseResult.Invalid,
        )
    }

    @Test
    fun wrongTypedFieldsAreInvalid() {
        assertTrue(
            FixPlanParser.parse("""{"diagnosis":42,"actions":[],"explanation":"e"}""")
                is PlanParseResult.Invalid,
        )
        assertTrue(
            FixPlanParser.parse("""{"diagnosis":"d","actions":{},"explanation":"e"}""")
                is PlanParseResult.Invalid,
        )
        assertTrue(
            FixPlanParser.parse("""{"diagnosis":"d","actions":["reset_player"],"explanation":"e"}""")
                is PlanParseResult.Invalid,
        )
        assertTrue(
            FixPlanParser.parse("""{"diagnosis":"d","actions":[{"args":{}}],"explanation":"e"}""")
                is PlanParseResult.Invalid,
        )
    }

    @Test
    fun nonStringArgValuesAreInvalid() {
        val numeric = """{"diagnosis":"d","actions":[{"tool":"refetch_lyrics","args":{"videoId":123}}],"explanation":"e"}"""
        assertTrue(FixPlanParser.parse(numeric) is PlanParseResult.Invalid)
        val nested = """{"diagnosis":"d","actions":[{"tool":"refetch_lyrics","args":{"videoId":{"id":"x"}}}],"explanation":"e"}"""
        assertTrue(FixPlanParser.parse(nested) is PlanParseResult.Invalid)
        val bool = """{"diagnosis":"d","actions":[{"tool":"reset_settings","args":{"group":true}}],"explanation":"e"}"""
        assertTrue(FixPlanParser.parse(bool) is PlanParseResult.Invalid)
    }
}
