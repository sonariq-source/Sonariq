package com.music.sonariq.data.season

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray

/**
 * The party codes a listener has imported from friends, kept between visits.
 *
 * The codes themselves are what is stored — a JSON array of the pasted
 * strings — and the summaries are decoded on the way out, so what the page
 * shows always comes through [WrappedParty]'s strict reader. A stored code
 * that no longer decodes (a format from a newer build, a preference file
 * damaged underneath the app) is dropped silently on load rather than
 * breaking the whole party over one bad entry.
 *
 * Small and local, like the season's other stores: an imported summary is a
 * keepsake of a comparison, not account data.
 */
object WrappedPartyStore {

    private const val PREF_NAME = "sonariq_wrapped_party"
    private const val KEY_CODES = "codes_json"

    private lateinit var prefs: SharedPreferences

    /** The codes behind [imports], in the same order, kept for persisting. */
    private var codes: List<String> = emptyList()

    private val _imports = MutableStateFlow<List<WrappedParty.Summary>>(emptyList())
    val imports: StateFlow<List<WrappedParty.Summary>> = _imports.asStateFlow()

    fun init(context: Context) {
        prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        load()
    }

    private fun load() {
        if (!this::prefs.isInitialized) return
        val raw = prefs.getString(KEY_CODES, null) ?: return
        runCatching {
            val array = JSONArray(raw)
            val keptCodes = mutableListOf<String>()
            val summaries = mutableListOf<WrappedParty.Summary>()
            for (i in 0 until array.length()) {
                val code = array.optString(i, "")
                val summary = WrappedParty.decode(code) ?: continue
                keptCodes += code
                summaries += summary
            }
            codes = keptCodes
            _imports.value = summaries
        }
    }

    /**
     * Import [code], returning false when it does not decode or when an
     * identical summary is already in the party — importing a friend's code
     * twice should change nothing, not seat them twice.
     */
    fun add(code: String): Boolean {
        val summary = WrappedParty.decode(code) ?: return false
        if (summary in _imports.value) return false
        codes = codes + code.trim()
        _imports.value = _imports.value + summary
        persist()
        return true
    }

    /** Take [summary] back out of the party. */
    fun remove(summary: WrappedParty.Summary) {
        val index = _imports.value.indexOf(summary)
        if (index < 0) return
        codes = codes.filterIndexed { i, _ -> i != index }
        _imports.value = _imports.value.filterIndexed { i, _ -> i != index }
        persist()
    }

    /** Empty the party. */
    fun clear() {
        codes = emptyList()
        _imports.value = emptyList()
        persist()
    }

    private fun persist() {
        if (!this::prefs.isInitialized) return
        val array = JSONArray()
        codes.forEach { array.put(it) }
        prefs.edit().putString(KEY_CODES, array.toString()).apply()
    }
}
