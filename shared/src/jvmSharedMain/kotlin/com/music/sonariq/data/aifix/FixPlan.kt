package com.music.sonariq.data.aifix

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject

/**
 * One repair step in a [FixPlan]: the [tool] to run (one of
 * [FixTools.ALL]) and its [args], string keys to string values.
 *
 * Args are strings all the way down on purpose: the plan arrives as JSON
 * text written by a model, and a flat string map is the whole of what
 * any tool here needs — a track id, a settings group. Anything richer
 * would be structure the validator then has to police for no gain.
 */
data class FixAction(val tool: String, val args: Map<String, String> = emptyMap())

/**
 * The AI service's answer to a diagnosis request, as a plan: what it
 * thinks is wrong ([diagnosis]), the repair steps it asks the app to run
 * ([actions], possibly empty — a diagnosis with no safe repair is a
 * legitimate answer), and a plain-word account of both for the user
 * ([explanation]).
 *
 * A plan is a request, never an instruction the app obeys blindly: it is
 * parsed by [FixPlanParser], checked by [FixPlanValidator], and shown to
 * the user before anything runs. Nothing in this file executes a tool.
 */
data class FixPlan(val diagnosis: String, val actions: List<FixAction>, val explanation: String)

/**
 * The complete catalogue of repairs the fixer may ask for.
 *
 * This list is the security boundary of the whole feature: the model can
 * only ever name a tool that exists here, with only the arg keys listed
 * in [ARG_KEYS], and [FixPlanValidator] refuses everything else. Adding
 * a tool means adding it here, to [ARG_KEYS], and to the prompt — never
 * letting a plan invent one.
 */
object FixTools {
    /** Fetch a track's lyrics again from its providers. Optional arg: `videoId`. */
    const val REFETCH_LYRICS = "refetch_lyrics"

    /** Drop every cached lyrics entry, so the next lookup starts clean. No args. */
    const val CLEAR_LYRICS_CACHE = "clear_lyrics_cache"

    /** Reconcile the download queue with what is actually on disk. No args. */
    const val REPAIR_DOWNLOADS = "repair_downloads"

    /** Rescan the device's audio into the library. No args. */
    const val REBUILD_LIBRARY = "rebuild_library"

    /** Reset the player to a clean stopped state. No args. */
    const val RESET_PLAYER = "reset_player"

    /** Clear the app's cache directories (never user data). No args. */
    const val CLEAR_APP_CACHE = "clear_app_cache"

    /** Reset one settings group to its defaults. Required arg: `group`. */
    const val RESET_SETTINGS = "reset_settings"

    /** Every tool the fixer may name. */
    val ALL: Set<String> = setOf(
        REFETCH_LYRICS,
        CLEAR_LYRICS_CACHE,
        REPAIR_DOWNLOADS,
        REBUILD_LIBRARY,
        RESET_PLAYER,
        CLEAR_APP_CACHE,
        RESET_SETTINGS,
    )

    /** The settings groups [RESET_SETTINGS] may reset, in display order. */
    val SETTINGS_GROUPS: List<String> =
        listOf("account", "playback", "lyrics", "appearance", "library", "privacy", "updates")

    /**
     * The arg keys each tool accepts. A tool mapped to an empty set takes
     * no args at all; any other key in a plan is a validation failure.
     */
    val ARG_KEYS: Map<String, Set<String>> = mapOf(
        REFETCH_LYRICS to setOf("videoId"),
        CLEAR_LYRICS_CACHE to emptySet(),
        REPAIR_DOWNLOADS to emptySet(),
        REBUILD_LIBRARY to emptySet(),
        RESET_PLAYER to emptySet(),
        CLEAR_APP_CACHE to emptySet(),
        RESET_SETTINGS to setOf("group"),
    )

    /** The most actions one plan may carry; more is refused whole. */
    const val MAX_ACTIONS = 8
}

/** How [FixPlanParser.parse] ended. */
sealed interface PlanParseResult {
    /** The reply held a well-formed plan. */
    data class Ok(val plan: FixPlan) : PlanParseResult

    /** The reply did not. [reason] says what was wrong, for logs and the UI. */
    data class Invalid(val reason: String) : PlanParseResult
}

/**
 * Reads a [FixPlan] out of the AI service's reply text, defensively.
 *
 * The prompt demands strict JSON and nothing else, but a model is a
 * model: replies arrive wrapped in markdown code fences, or with a
 * sentence of prose around the object. Both are tolerated — fences are
 * stripped, and the outermost JSON object is lifted out of whatever
 * surrounds it — because refusing a good plan over its wrapping helps
 * nobody. What is not tolerated is a plan that deviates from the shape:
 * a missing or mistyped field, a non-object action, an arg whose value
 * is not a string. Any of those is [PlanParseResult.Invalid] with the
 * reason, and nothing here ever throws: the reply is untrusted input
 * and is handled like it.
 *
 * Shape only — whether the named tools exist and their args are sane is
 * [FixPlanValidator]'s question, not this one's.
 */
object FixPlanParser {

    private val planJson = Json { ignoreUnknownKeys = true; isLenient = true }

    fun parse(raw: String): PlanParseResult {
        val candidate = extractJsonObject(raw)
            ?: return PlanParseResult.Invalid("no JSON object found in the reply")
        val root = runCatching { planJson.parseToJsonElement(candidate).jsonObject }
            .getOrNull()
            ?: return PlanParseResult.Invalid("the reply's JSON object does not parse")

        val diagnosis = root.stringField("diagnosis")
            ?: return PlanParseResult.Invalid("missing or non-string \"diagnosis\"")
        val explanation = root.stringField("explanation")
            ?: return PlanParseResult.Invalid("missing or non-string \"explanation\"")

        val actionsElement = root["actions"]
            ?: return PlanParseResult.Invalid("missing \"actions\"")
        val actionsArray = actionsElement as? JsonArray
            ?: return PlanParseResult.Invalid("\"actions\" is not an array")

        val actions = ArrayList<FixAction>(actionsArray.size)
        for ((index, element) in actionsArray.withIndex()) {
            val actionObject = runCatching { element.jsonObject }.getOrNull()
                ?: return PlanParseResult.Invalid("action $index is not an object")
            val tool = actionObject.stringField("tool")
                ?: return PlanParseResult.Invalid("action $index has no string \"tool\"")
            val args = LinkedHashMap<String, String>()
            val argsElement = actionObject["args"]
            if (argsElement != null) {
                val argsObject = (argsElement as? JsonObject)
                    ?: return PlanParseResult.Invalid("action $index \"args\" is not an object")
                for ((key, value) in argsObject) {
                    val primitive = value as? JsonPrimitive
                    if (primitive == null || !primitive.isString) {
                        return PlanParseResult.Invalid(
                            "action $index arg \"$key\" is not a string",
                        )
                    }
                    args[key] = primitive.content
                }
            }
            actions += FixAction(tool = tool, args = args)
        }

        return PlanParseResult.Ok(
            FixPlan(diagnosis = diagnosis, actions = actions, explanation = explanation),
        )
    }

    /** A field's text, only when it is present and genuinely a JSON string. */
    private fun JsonObject.stringField(name: String): String? {
        val primitive = this[name] as? JsonPrimitive ?: return null
        if (!primitive.isString) return null
        return primitive.contentOrNull
    }

    /**
     * The JSON object inside [raw], with markdown fences stripped and
     * any prose around it ignored: the text from the first `{` to the
     * last `}`. Null when there is no brace pair to lift out.
     */
    private fun extractJsonObject(raw: String): String? {
        val unfenced = raw.lineSequence()
            .filterNot { it.trim().startsWith("```") }
            .joinToString("\n")
        val start = unfenced.indexOf('{')
        val end = unfenced.lastIndexOf('}')
        if (start < 0 || end <= start) return null
        return unfenced.substring(start, end + 1)
    }
}

/**
 * What a [FixPlan] is allowed to refer to, supplied by the app from its
 * own live state: the track ids the app actually knows
 * ([knownTrackIds]) and the track playing right now ([currentTrackId],
 * null when nothing is playing).
 *
 * This is what stops a plan from acting on a track the model invented:
 * a refetch may only name an id from this context.
 */
data class PlanValidationContext(val knownTrackIds: Set<String>, val currentTrackId: String?)

/** How [FixPlanValidator.validate] ended. */
sealed interface PlanValidation {
    /** The plan is safe to show the user. */
    data class Ok(val plan: FixPlan) : PlanValidation

    /** The plan is refused. [reasons] lists every problem found, not just the first. */
    data class Rejected(val reasons: List<String>) : PlanValidation
}

/**
 * Checks a parsed [FixPlan] against [FixTools] and a
 * [PlanValidationContext] before the user ever sees it.
 *
 * Every rule is checked and every failure collected, so a refused plan
 * reports the whole of what was wrong with it in one pass rather than
 * one reason per round trip. The rules:
 *
 * - every action's tool is one of [FixTools.ALL];
 * - every arg key is allowed for its tool ([FixTools.ARG_KEYS]);
 * - `reset_settings` carries a `group` from [FixTools.SETTINGS_GROUPS];
 * - a `refetch_lyrics` `videoId`, when present, names a track the app
 *   knows or the track playing now — never an invented id;
 * - the plan carries at most [FixTools.MAX_ACTIONS] actions.
 *
 * Duplicate identical actions (same tool, same args) are collapsed to
 * one rather than rejected: a model repeating itself is untidy, not
 * dangerous, and running a repair twice would be the only real harm.
 * An empty actions list is valid — a diagnosis the app cannot safely
 * repair is still worth telling the user about.
 */
object FixPlanValidator {

    fun validate(plan: FixPlan, context: PlanValidationContext): PlanValidation {
        val reasons = ArrayList<String>()

        if (plan.actions.size > FixTools.MAX_ACTIONS) {
            reasons += "plan has ${plan.actions.size} actions; " +
                "the limit is ${FixTools.MAX_ACTIONS}"
        }

        plan.actions.forEachIndexed { index, action ->
            val label = "action ${index + 1} (${action.tool})"
            if (action.tool !in FixTools.ALL) {
                reasons += "$label: unknown tool"
                // Without a known tool there is no arg contract to check
                // the rest against; the unknown-tool reason is the whole
                // verdict for this action.
                return@forEachIndexed
            }
            val allowedKeys = FixTools.ARG_KEYS[action.tool].orEmpty()
            for (key in action.args.keys) {
                if (key !in allowedKeys) {
                    reasons += "$label: arg \"$key\" is not allowed for this tool"
                }
            }
            when (action.tool) {
                FixTools.RESET_SETTINGS -> {
                    val group = action.args["group"]
                    when {
                        group == null ->
                            reasons += "$label: reset_settings requires a \"group\" arg"
                        group !in FixTools.SETTINGS_GROUPS ->
                            reasons += "$label: unknown settings group \"$group\""
                    }
                }
                FixTools.REFETCH_LYRICS -> {
                    val videoId = action.args["videoId"]
                    if (videoId != null &&
                        videoId !in context.knownTrackIds &&
                        videoId != context.currentTrackId
                    ) {
                        reasons += "$label: videoId does not name a known track"
                    }
                }
            }
        }

        if (reasons.isNotEmpty()) return PlanValidation.Rejected(reasons)
        return PlanValidation.Ok(plan.copy(actions = plan.actions.distinct()))
    }
}
