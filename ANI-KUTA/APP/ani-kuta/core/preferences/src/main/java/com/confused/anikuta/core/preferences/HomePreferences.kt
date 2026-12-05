package com.confused.anikuta.core.preferences

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * ROUND 151: user preferences for the HOME screen (the design-handoff
 * rebuild).
 *
 * Stored via [PreferenceStore] (SharedPreferences) — NOT the DB (the home
 * feed's source toggle is a UI preference, not content data).
 *
 * ## Settings
 * - `home_airs_source`: "library" (default) | "global" — where the home's
 *   "Airs today" timeline pulls its rows from. Library = the schedule store's
 *   library semi-join ([com.confused.anikuta.core.schedule.ScheduleStore]);
 *   Global = AniList's global airing data. The Settings hub's "Home feed"
 *   group cycles it.
 *
 * ## The popular-tags cache (ROUND 152)
 * The "All genres" index's popular tags come from ONE AniList round trip
 * (fetchPopularTags). A rate-limit blip or an offline moment must not blank
 * the index, so the FIRST successful fetch persists and every later entry
 * reads the cache before the network (refresh in the background past the 7-day
 * TTL). Stored under `popular_tags_json` (the round-152 key name); the payload
 * is newline-joined tag names — tag names never contain newlines and this
 * module has no kotlinx-serialization serializer on its classpath. Plain
 * read-through getters (not a StateFlow) on purpose: a cache, not a setting —
 * the index screen reads on entry and writes on success.
 *
 * CORE_RULES §20: logged with tag "Anikuta:Core:Preferences:Home".
 * CORE_RULES §23: reactive via StateFlow.
 */
class HomePreferences(
    private val store: PreferenceStore,
) {

    companion object {
        // CORE_RULES §20 tag when logging lands: "Anikuta:Core:Preferences:Home".
        private const val KEY_AIRS_SOURCE = "home_airs_source"
        private const val KEY_AIRS_TODAY_ENABLED = "home_airs_today_enabled"

        // ROUND 152: the popular-tags cache keys + the 7-day TTL.
        private const val KEY_POPULAR_TAGS = "popular_tags_json"
        private const val KEY_POPULAR_TAGS_AT = "popular_tags_fetched_at"

        // ROUND 186: the home data system's keys + the mode ids.
        private const val KEY_FEED_MODE = "home_feed_mode"
        private const val KEY_FEED_TYPES = "home_feed_types"
        private const val KEY_FEED_SOURCES = "home_feed_sources"
        const val FEED_MODE_TYPE = "type"
        const val FEED_MODE_SOURCE = "source"
        private const val DEFAULT_TYPE = "anime"
        private const val DEFAULT_SOURCE = "anilist"

        /** The popular-tags cache TTL — 7 days, then a background refresh. */
        const val POPULAR_TAGS_TTL_MS = 7L * 24 * 60 * 60 * 1000
    }

    // ROUND 190: whether the home shows the "Airs today" section at all.
    private val _airsTodayEnabled = MutableStateFlow(store.getBoolean(KEY_AIRS_TODAY_ENABLED, true))
    val airsTodayEnabled: StateFlow<Boolean> = _airsTodayEnabled.asStateFlow()

    fun setAirsTodayEnabled(value: Boolean) {
        store.putBoolean(KEY_AIRS_TODAY_ENABLED, value)
        _airsTodayEnabled.value = value
    }

    private val _airsSource = MutableStateFlow(getAirsSource())
    val airsSource: StateFlow<HomeAirsSource> = _airsSource.asStateFlow()

    fun getAirsSource(): HomeAirsSource =
        HomeAirsSource.fromValue(store.getString(KEY_AIRS_SOURCE, HomeAirsSource.LIBRARY.value))

    fun setAirsSource(source: HomeAirsSource) {
        store.putString(KEY_AIRS_SOURCE, source.value)
        _airsSource.value = source
    }

    /** Settings-row helper: flips Library → Global → Library, returns the new value. */
    fun cycleAirsSource(): HomeAirsSource {
        val next = if (_airsSource.value == HomeAirsSource.LIBRARY) HomeAirsSource.GLOBAL else HomeAirsSource.LIBRARY
        setAirsSource(next)
        return next
    }

    // ── The popular-tags cache (ROUND 152) ───────────────────────────────────

    /** The cached popular tags, or null when the index has never fetched successfully. */
    fun getPopularTags(): List<String>? {
        val payload = store.getString(KEY_POPULAR_TAGS, "")
        if (payload.isBlank()) return null
        return payload.split('\n')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .ifEmpty { null }
    }

    /** When the tags cache was written (epoch millis; 0 = never). */
    fun getPopularTagsFetchedAt(): Long = store.getLong(KEY_POPULAR_TAGS_AT, 0L)

    /** True when the tags cache is absent or past [POPULAR_TAGS_TTL_MS]. */
    fun isPopularTagsStale(now: Long = System.currentTimeMillis()): Boolean {
        val at = getPopularTagsFetchedAt()
        if (at <= 0L) return true
        return now - at > POPULAR_TAGS_TTL_MS
    }

    /** Persists a successful fetch (the write-through half of the cache). */
    fun setPopularTags(tags: List<String>) {
        store.putString(KEY_POPULAR_TAGS, tags.joinToString("\n"))
        store.putLong(KEY_POPULAR_TAGS_AT, System.currentTimeMillis())
    }

    // ── ROUND 186 (CHUNK 3): the HOME DATA SYSTEM - the mode + the selection ──
    //
    // Settings -> Home page -> Data. The user picks WHAT the home shows (the
    // types) or WHERE it comes from (the sources):
    // - `home_feed_mode`: "type" (the default) | "source".
    // - `home_feed_types` / `home_feed_sources`: one delimited id set per
    //   mode (the round-184 SearchPreferences pattern) - switching the mode
    //   keeps each list's own selection.
    // The ids are the core/content HomeType / HomeSource ids (this module is
    // a leaf and never sees those enums - the callers resolve them).
    //
    // THE DEFAULT = anime via AniList (the historical home) - the upgrade is
    // invisible until the user opts in. AT LEAST ONE stays selected per mode
    // (an empty home is worse than a fallback - the round-164 rule).

    /** The mode id: [FEED_MODE_TYPE] ("type") or [FEED_MODE_SOURCE] ("source"). */
    fun getFeedMode(): String = store.getString(KEY_FEED_MODE, FEED_MODE_TYPE)

    private val _feedMode = MutableStateFlow(getFeedMode())
    val feedModeFlow: StateFlow<String> = _feedMode.asStateFlow()

    fun setFeedMode(mode: String) {
        val safe = if (mode == FEED_MODE_SOURCE) FEED_MODE_SOURCE else FEED_MODE_TYPE
        store.putString(KEY_FEED_MODE, safe)
        _feedMode.value = safe
    }

    /** The selected ids of [modeId] (blank entries dropped; never null). */
    fun getFeedSelection(modeId: String): Set<String> = rawSelection(modeId)

    private val _selectedTypes = MutableStateFlow(rawSelection(FEED_MODE_TYPE))
    private val _selectedSources = MutableStateFlow(rawSelection(FEED_MODE_SOURCE))
    val selectedTypesFlow: StateFlow<Set<String>> = _selectedTypes.asStateFlow()
    val selectedSourcesFlow: StateFlow<Set<String>> = _selectedSources.asStateFlow()

    /**
     * Toggles one id of [modeId]'s selection. Returns the selection AFTER the
     * call (unchanged when the at-least-one guard refused the toggle).
     */
    fun updateFeedSelection(modeId: String, id: String, selected: Boolean): Set<String> {
        val current = rawSelection(modeId)
        val next = if (selected) current + id else {
            // The guard: the LAST selected item refuses OFF.
            if (current.size <= 1 && id in current) return current
            current - id
        }
        writeSelection(modeId, next)
        return next
    }

    private fun rawSelection(modeId: String): Set<String> {
        val key = if (modeId == FEED_MODE_SOURCE) KEY_FEED_SOURCES else KEY_FEED_TYPES
        val fallback = if (modeId == FEED_MODE_SOURCE) DEFAULT_SOURCE else DEFAULT_TYPE
        val raw = store.getString(key, fallback)
        val parsed = raw.split(',').map { it.trim() }.filter { it.isNotEmpty() }.toSet()
        // Never empty - an empty home is worse than a fallback.
        return parsed.ifEmpty { setOf(fallback) }
    }

    private fun writeSelection(modeId: String, ids: Set<String>) {
        val safe = ids.ifEmpty { setOf(if (modeId == FEED_MODE_SOURCE) DEFAULT_SOURCE else DEFAULT_TYPE) }
        val key = if (modeId == FEED_MODE_SOURCE) KEY_FEED_SOURCES else KEY_FEED_TYPES
        store.putString(key, safe.joinToString(","))
        if (modeId == FEED_MODE_SOURCE) _selectedSources.value = safe else _selectedTypes.value = safe
    }
}

/**
 * Where the home "Airs today" timeline sources its rows.
 *
 * GLOBAL is DECLARED here but ROUND 151 serves the schedule store's data for
 * BOTH values — the AniList API client has no global airing-schedule query
 * yet (`fetchAiringSchedule` is per-batch-of-ids), so the VM falls back to
 * the library schedule regardless of the toggle until that query lands.
 */
enum class HomeAirsSource(val value: String, val displayName: String) {
    LIBRARY("library", "Library"),
    GLOBAL("global", "Global"),
    ;

    companion object {
        fun fromValue(value: String): HomeAirsSource =
            entries.firstOrNull { it.value == value } ?: LIBRARY
    }
}
