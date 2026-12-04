package com.confused.anikuta.core.content.home

import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/**
 * ROUND 186 (CHUNK 3 - the home data system): the neutral HOME FEED model.
 *
 * The design: IMPROVEMENTS-TO-DO-2/11-THE-HOME-DATA-SYSTEM-DESIGN.md.
 *
 * The home used to be AniList-only - every section typed [AniListAnime].
 * This file is the source-neutral layer under it: a [HomeCard] is ONE piece
 * of content from ANY provider, carrying its ORIGIN explicitly (the old
 * parity trick used synthetic negative ids and lost the origin - the PM-3
 * "the see-all opened the search page" class of bug).
 *
 * This module is pure Kotlin (no Android, no Compose) on purpose: the
 * planner + the merge are UNIT-TESTED on CI (HomeFeedEngineTest).
 */

// ── The vocabulary ──────────────────────────────────────────────────────────

/** The five data providers (ids match the round-184 search toggles). */
enum class HomeSource(val id: String, val label: String) {
    ANILIST("anilist", "AniList"),
    TMDB("tmdb", "TMDB"),
    TVMAZE("tvmaze", "TVMaze"),
    MAL("mal", "MAL"),
    SIMKL("simkl", "Simkl"),
    ;

    companion object {
        fun fromId(id: String): HomeSource? = entries.firstOrNull { it.id == id }
    }
}

/** What the user asks the home for in BY_TYPE mode (the user's six types). */
enum class HomeType(val id: String) {
    ANIME("anime"),
    MOVIES("movies"),
    WESTERN_SERIES("western_series"),
    DONGHUA("donghua"),
    CHINESE_DRAMA("chinese_drama"),
    KOREAN_DRAMA("korean_drama"),
    ;

    companion object {
        fun fromId(id: String): HomeType? = entries.firstOrNull { it.id == id }
    }
}

/** Settings -> Home page -> Data: pick WHAT (types) or WHERE FROM (sources). */
enum class HomeFeedMode(val id: String) {
    BY_TYPE("type"),
    BY_SOURCE("source"),
    ;

    companion object {
        fun fromId(id: String): HomeFeedMode? = entries.firstOrNull { it.id == id }
    }
}

/**
 * ONE provider endpoint behind the home - the bridge between the plan
 * ("which pools does the selection need?") and the provider layer
 * ("call this endpoint, map the rows to [HomeCard]s").
 *
 * [type] is null for the MIXED feeds (a source's whole trending list spans
 * types - each card carries its own type there).
 */
enum class HomeFeed(val source: HomeSource, val type: HomeType?) {
    ANILIST_TRENDING(HomeSource.ANILIST, HomeType.ANIME),
    ANILIST_DONGHUA(HomeSource.ANILIST, HomeType.DONGHUA),
    MAL_TOP(HomeSource.MAL, HomeType.ANIME),
    TMDB_TRENDING_ALL(HomeSource.TMDB, null),
    TMDB_TRENDING_MOVIES(HomeSource.TMDB, HomeType.MOVIES),
    TMDB_WESTERN_TV(HomeSource.TMDB, HomeType.WESTERN_SERIES),
    TMDB_DONGHUA_TV(HomeSource.TMDB, HomeType.DONGHUA),
    TMDB_CN_DRAMA(HomeSource.TMDB, HomeType.CHINESE_DRAMA),
    TMDB_KR_DRAMA(HomeSource.TMDB, HomeType.KOREAN_DRAMA),
    TVMAZE_SCHEDULE(HomeSource.TVMAZE, HomeType.WESTERN_SERIES),
    SIMKL_TRENDING_ALL(HomeSource.SIMKL, null),
    SIMKL_TRENDING_MOVIES(HomeSource.SIMKL, HomeType.MOVIES),
    SIMKL_TRENDING_TV(HomeSource.SIMKL, HomeType.WESTERN_SERIES),
    ;

    /** The browse-cache key - the 6h section cache rides the same store. */
    val poolKey: String get() = "home_pool_" + name.lowercase()

    /** A date-scoped pool (the TV lineup) caches per day, never across days. */
    val dateScoped: Boolean get() = this == TVMAZE_SCHEDULE

    /** The cache key for [date] (an yyyyMMdd string; only [dateScoped] uses it). */
    fun cacheKey(date: String? = null): String =
        if (dateScoped && !date.isNullOrBlank()) "${poolKey}_$date" else poolKey

    /**
     * Whether the provider PAGES (the catalog's load-more). The lineup and
     * the Simkl trending lists are one page deep - a "load more" there
     * would re-serve the same rows.
     */
    val paged: Boolean
        get() = source == HomeSource.ANILIST || source == HomeSource.TMDB || this == MAL_TOP
}

/** One home pool's row count per page (the hero + the rail + the field draw from it). */
const val HOME_POOL_SIZE = 20

// ── The card + the pool ─────────────────────────────────────────────────────

/**
 * One piece of home content from any provider.
 *
 * [score] is NORMALIZED to 0..100 (AniList averageScore as-is; TMDB / MAL /
 * TVmaze rating x 10; Simkl has none -> null). The hero's cross-source
 * ordering is the ONE place that needs the single scale.
 */
@Serializable
data class HomeCard(
    /** "<source>:<type>:<remoteId>" - stable, collision-free (a TMDB movie and show share ids). */
    val key: String,
    val source: HomeSource,
    val type: HomeType,
    val remoteId: Int,
    /** TMDB only: the fine kind (the movie and the TV id sequences overlap). */
    val tmdbIsMovie: Boolean? = null,
    val title: String,
    val coverUrl: String? = null,
    val bannerUrl: String? = null,
    val year: Int? = null,
    val score: Int? = null,
    val genres: List<String> = emptyList(),
    val overview: String? = null,
) {
    /** The SAME piece of content from the SAME provider (across types too). */
    val identity: String get() = "${source.id}:$remoteId:${tmdbIsMovie ?: false}"

    /**
     * The packed negative id the details page decodes (DetailsViewModel
     * loadMetadataContent: kindIndex = (-packed) % 8, remoteId = (-packed) / 8;
     * kinds 2 tvmaze, 3 mal, 4 simkl, 5 tmdb_movie, 6 tmdb_tv). AniList cards
     * keep their POSITIVE id - the home's default path is byte-identical.
     */
    val packedAnimeId: Int
        get() = if (source == HomeSource.ANILIST) {
            remoteId
        } else {
            -(remoteId * 8 + kindIndex)
        }

    /** The packed-id kind index (0 = the plain AniList id). */
    val kindIndex: Int
        get() = when (source) {
            HomeSource.ANILIST -> 0
            HomeSource.TVMAZE -> 2
            HomeSource.MAL -> 3
            HomeSource.SIMKL -> 4
            HomeSource.TMDB -> if (tmdbIsMovie == true) 5 else 6
        }

    /** The dedupe key: the normalized title + the year (the best-effort cross-provider match). */
    val titleKey: String
        get() = title.lowercase().mapNotNull { c -> if (c.isLetterOrDigit()) c else null }
            .joinToString("") + ":" + (year ?: 0)
}

/** One fetched pool - the provider's own ranking order is kept in [cards]. */
data class HomePool(
    val feed: HomeFeed,
    val cards: List<HomeCard>,
)

// ── The plan ────────────────────────────────────────────────────────────────

/** What the environment allows right now (the caller reads the real switches). */
data class HomeAvailability(
    /** The round-184 search toggles (the enabled source ids). */
    val enabledSources: Set<String>,
    /** False when the TMDB key is blank (the TMDB calls would no-op). */
    val tmdbConfigured: Boolean,
    /** False until the user links Simkl (its trending call 401s otherwise). */
    val simklLinked: Boolean,
)

/** A selection item that CANNOT contribute - with the honest reason. */
data class HomeSelectionIssue(
    val source: HomeSource,
    val message: String,
)

/** The pools to fetch + the selection items that were dropped (and why). */
data class HomeFeedPlan(
    val feeds: List<HomeFeed>,
    val issues: List<HomeSelectionIssue>,
) {
    val isEmpty: Boolean get() = feeds.isEmpty()
}

/**
 * The selection -> the pool list. PURE - the per-type provider mapping lives
 * HERE and nowhere else (the design's section 2.1 table, in code).
 */
object HomeFeedPlanner {

    /** The per-type mapping: the PRIMARY feed first, the secondary feeds after. */
    val TYPE_FEEDS: Map<HomeType, List<HomeFeed>> = mapOf(
        HomeType.ANIME to listOf(HomeFeed.ANILIST_TRENDING, HomeFeed.MAL_TOP),
        HomeType.MOVIES to listOf(HomeFeed.TMDB_TRENDING_MOVIES, HomeFeed.SIMKL_TRENDING_MOVIES),
        HomeType.WESTERN_SERIES to listOf(
            HomeFeed.TMDB_WESTERN_TV,
            HomeFeed.TVMAZE_SCHEDULE,
            HomeFeed.SIMKL_TRENDING_TV,
        ),
        HomeType.DONGHUA to listOf(HomeFeed.ANILIST_DONGHUA, HomeFeed.TMDB_DONGHUA_TV),
        HomeType.CHINESE_DRAMA to listOf(HomeFeed.TMDB_CN_DRAMA),
        HomeType.KOREAN_DRAMA to listOf(HomeFeed.TMDB_KR_DRAMA),
    )

    /** The per-source mapping: each source's best general feed. */
    val SOURCE_FEEDS: Map<HomeSource, HomeFeed> = mapOf(
        HomeSource.ANILIST to HomeFeed.ANILIST_TRENDING,
        HomeSource.TMDB to HomeFeed.TMDB_TRENDING_ALL,
        HomeSource.TVMAZE to HomeFeed.TVMAZE_SCHEDULE,
        HomeSource.MAL to HomeFeed.MAL_TOP,
        HomeSource.SIMKL to HomeFeed.SIMKL_TRENDING_ALL,
    )

    const val MESSAGE_SOURCE_OFF = "is off in Search settings"
    const val MESSAGE_TMDB_KEY = "needs its API key"
    // The trackers live under MORE -> Trackers (the user's round-183 correction).
    const val MESSAGE_SIMKL_LINK = "is not linked - link it under More - Trackers"

    /**
     * An EMPTY selection falls back to the historical default (anime via
     * AniList) - an empty home is worse than a fallback (the round-164 rule).
     */
    fun plan(
        mode: HomeFeedMode,
        selection: Set<String>,
        availability: HomeAvailability,
    ): HomeFeedPlan {
        // The iteration follows the ENUM order, never the set's - the pool
        // priority is fixed however the selection set was built.
        val feeds: List<HomeFeed> = when (mode) {
            HomeFeedMode.BY_TYPE -> {
                val types = HomeType.entries.filter { it.id in selection }
                    .ifEmpty { listOf(HomeType.ANIME) }
                types.flatMap { type -> TYPE_FEEDS[type].orEmpty() }
            }
            HomeFeedMode.BY_SOURCE -> {
                val sources = HomeSource.entries.filter { it.id in selection }
                    .ifEmpty { listOf(HomeSource.ANILIST) }
                sources.mapNotNull { source -> SOURCE_FEEDS[source] }
            }
        }
        val admitted = mutableListOf<HomeFeed>()
        val issues = mutableListOf<HomeSelectionIssue>()
        val complained = mutableSetOf<HomeSource>()
        for (feed in feeds.distinct()) {
            val reason = blockReason(feed.source, availability)
            if (reason == null) {
                admitted += feed
            } else if (complained.add(feed.source)) {
                // ONE line per blocked source (not one per pool).
                issues += HomeSelectionIssue(feed.source, reason)
            }
        }
        return HomeFeedPlan(admitted, issues)
    }

    /** Why [source] cannot contribute right now, or null when it can. */
    fun blockReason(source: HomeSource, availability: HomeAvailability): String? = when {
        source.id !in availability.enabledSources -> MESSAGE_SOURCE_OFF
        source == HomeSource.TMDB && !availability.tmdbConfigured -> MESSAGE_TMDB_KEY
        source == HomeSource.SIMKL && !availability.simklLinked -> MESSAGE_SIMKL_LINK
        else -> null
    }
}

// ── The cache codec ─────────────────────────────────────────────────────────

/**
 * The [HomeCard] list <-> JSON codec for the browse cache (kotlinx
 * serialization; additive fields with defaults keep older blobs decodable).
 * A corrupt blob decodes to an EMPTY list - the caller re-fetches, it never
 * crashes the home.
 */
object HomeCardCodec {
    private val json = Json { ignoreUnknownKeys = true }
    private val serializer = ListSerializer(HomeCard.serializer())

    fun encode(cards: List<HomeCard>): String = json.encodeToString(serializer, cards)

    fun decode(raw: String?): List<HomeCard> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching { json.decodeFromString(serializer, raw) }.getOrDefault(emptyList())
    }
}
