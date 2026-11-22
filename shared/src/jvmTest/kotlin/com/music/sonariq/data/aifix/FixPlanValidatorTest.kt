package com.music.sonariq.data.aifix

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * [FixPlanValidator]: the catalogue and context rules a parsed plan must
 * pass before the user sees it, including that every problem is reported
 * in one pass rather than one per round trip.
 */
class FixPlanValidatorTest {

    private val context = PlanValidationContext(
        knownTrackIds = setOf("known-1", "known-2"),
        currentTrackId = "current-1",
    )

    private fun plan(vararg actions: FixAction) =
        FixPlan(diagnosis = "d", actions = actions.toList(), explanation = "e")

    @Test
    fun validPlanPasses() {
        val result = FixPlanValidator.validate(
            plan(
                FixAction(FixTools.CLEAR_LYRICS_CACHE),
                FixAction(FixTools.REFETCH_LYRICS, mapOf("videoId" to "known-1")),
                FixAction(FixTools.RESET_SETTINGS, mapOf("group" to "lyrics")),
            ),
            context,
        )
        assertTrue(result is PlanValidation.Ok)
    }

    @Test
    fun emptyActionsAreValid() {
        val result = FixPlanValidator.validate(plan(), context)
        assertTrue(result is PlanValidation.Ok)
        assertEquals(emptyList(), result.plan.actions)
    }

    @Test
    fun unknownToolRejected() {
        val result = FixPlanValidator.validate(plan(FixAction("delete_everything")), context)
        assertTrue(result is PlanValidation.Rejected)
        assertEquals(1, result.reasons.size)
    }

    @Test
    fun resetSettingsBadGroupRejected() {
        val result = FixPlanValidator.validate(
            plan(FixAction(FixTools.RESET_SETTINGS, mapOf("group" to "everything"))),
            context,
        )
        assertTrue(result is PlanValidation.Rejected)
    }

    @Test
    fun resetSettingsMissingGroupRejected() {
        val result = FixPlanValidator.validate(
            plan(FixAction(FixTools.RESET_SETTINGS)),
            context,
        )
        assertTrue(result is PlanValidation.Rejected)
    }

    @Test
    fun refetchUnknownVideoIdRejected() {
        val result = FixPlanValidator.validate(
            plan(FixAction(FixTools.REFETCH_LYRICS, mapOf("videoId" to "invented-9"))),
            context,
        )
        assertTrue(result is PlanValidation.Rejected)
    }

    @Test
    fun refetchCurrentTrackIdAccepted() {
        val result = FixPlanValidator.validate(
            plan(FixAction(FixTools.REFETCH_LYRICS, mapOf("videoId" to "current-1"))),
            context,
        )
        assertTrue(result is PlanValidation.Ok)
    }

    @Test
    fun refetchKnownIdAccepted() {
        val result = FixPlanValidator.validate(
            plan(FixAction(FixTools.REFETCH_LYRICS, mapOf("videoId" to "known-2"))),
            context,
        )
        assertTrue(result is PlanValidation.Ok)
    }

    @Test
    fun refetchWithoutVideoIdAccepted() {
        val result = FixPlanValidator.validate(
            plan(FixAction(FixTools.REFETCH_LYRICS)),
            context,
        )
        assertTrue(result is PlanValidation.Ok)
    }

    @Test
    fun unknownArgKeyRejected() {
        val result = FixPlanValidator.validate(
            plan(FixAction(FixTools.CLEAR_APP_CACHE, mapOf("deep" to "true"))),
            context,
        )
        assertTrue(result is PlanValidation.Rejected)
        val misplaced = FixPlanValidator.validate(
            plan(FixAction(FixTools.RESET_PLAYER, mapOf("videoId" to "known-1"))),
            context,
        )
        assertTrue(misplaced is PlanValidation.Rejected)
    }

    @Test
    fun nineActionsRejected() {
        // Nine distinct, individually valid actions: the count rule alone
        // is what must bite.
        val nine = FixTools.SETTINGS_GROUPS.map {
            FixAction(FixTools.RESET_SETTINGS, mapOf("group" to it))
        } + listOf(
            FixAction(FixTools.REFETCH_LYRICS, mapOf("videoId" to "known-1")),
            FixAction(FixTools.REFETCH_LYRICS, mapOf("videoId" to "known-2")),
        )
        assertEquals(9, nine.size)
        val result = FixPlanValidator.validate(
            FixPlan(diagnosis = "d", actions = nine, explanation = "e"),
            context,
        )
        assertTrue(result is PlanValidation.Rejected)
        assertEquals(1, result.reasons.size)
    }

    @Test
    fun duplicateActionsAreCollapsed() {
        val result = FixPlanValidator.validate(
            plan(
                FixAction(FixTools.RESET_PLAYER),
                FixAction(FixTools.RESET_PLAYER),
                FixAction(FixTools.CLEAR_APP_CACHE),
            ),
            context,
        )
        assertTrue(result is PlanValidation.Ok)
        assertEquals(2, result.plan.actions.size)
    }

    @Test
    fun multipleReasonsCollected() {
        val result = FixPlanValidator.validate(
            plan(
                FixAction("nope_tool"),
                FixAction(FixTools.RESET_SETTINGS, mapOf("group" to "bogus")),
                FixAction(FixTools.REFETCH_LYRICS, mapOf("videoId" to "invented-9")),
            ),
            context,
        )
        assertTrue(result is PlanValidation.Rejected)
        assertEquals(3, result.reasons.size)
    }
}
