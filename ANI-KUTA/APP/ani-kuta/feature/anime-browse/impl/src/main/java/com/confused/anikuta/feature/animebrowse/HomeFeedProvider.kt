package com.confused.anikuta.feature.animebrowse

import com.confused.anikuta.core.anilist.api.AniListApi
import com.confused.anikuta.core.anilist.model.AnimeTitle
import com.confused.anikuta.core.anilist.model.AniListAnime
import com.confused.anikuta.core.anilist.model.CoverImage
import com.confused.anikuta.core.common.Logger
import com.confused.anikuta.core.content.home.HomeCard
import com.confused.anikuta.core.content.home.HomeFeed
import com.confused.anikuta.core.content.home.HOME_POOL_SIZE
import com.confused.anikuta.core.content.home.HomeSource
import com.confused.anikuta.core.content.home.HomeType
import com.confused.anikuta.core.tmdb.TmdbApi
import com.confused.anikuta.core.trackermal.MalAnime
import com.confused.anikuta.core.trackermal.MalTracker
import com.confused.anikuta.core.trackersimkl.SimklMediaItem
import com.confused.anikuta.core.trackersimkl.SimklTracker
import com.confused.anikuta.core.tvmaze.TvmazeApi
import com.confused.anikuta.core.tvmaze.TvmazeApi.TvmazeShow
import kotlin.math.roundToInt

private const val TAG = "Anikuta:Feature:HomeFeed"

/**
 * ROUND 186 (CHUNK 3 - the home data system): THE PROVIDER LAYER - one
 * [HomeFeed] resolved into [HomeCard]s. Every provider's row is mapped to
 * the neutral card with its ORIGIN and its score NORMALIZED to 0..100
 * (AniList as-is; the 0..10 ratings x 10 - the search page's convention).
 *
 * The provider mapping lives in ONE place (HomeFeedPlanner, core/content);
 * this class is the "call the endpoint" half. Every function THROWS on a
 * real failure (the caller isolates + logs per pool) and returns an empty
 * list only when the provider genuinely has nothing.
 */
class HomeFeedProvider(
    private val anilistApi: AniListApi,
    private val tmdbApi: TmdbApi,
    private val tvmazeApi: TvmazeApi,
    private val malTracker: MalTracker,
    private val simklTracker: SimklTracker,
) {

    /**
     * Resolves [feed]; [today] is the local yyyy-MM-dd (the lineup pool's
     * date). [page] serves the catalog's load-more on the [HomeFeed.paged]
     * feeds (the one-page feeds ignore it).
     */
    suspend fun fetch(feed: HomeFeed, today: String, page: Int = 1): List<HomeCard> = when (feed) {
        HomeFeed.ANILIST_TRENDING ->
            anilistApi.fetchBrowseSection("TRENDING_DESC", page = page, perPage = HOME_POOL_SIZE)
                .map { it.toHomeCard(HomeType.ANIME) }

        HomeFeed.ANILIST_DONGHUA ->
            anilistApi.fetchTrendingDonghua(page = page, perPage = HOME_POOL_SIZE)
                .map { it.toHomeCard(HomeType.DONGHUA) }

        HomeFeed.MAL_TOP ->
            malTracker.topAnimeForUi(limit = HOME_POOL_SIZE, offset = (page - 1) * HOME_POOL_SIZE)
                .map { it.toHomeCard() }

        HomeFeed.TMDB_TRENDING_ALL ->
            tmdbApi.trending(page).map { it.toHomeCard(typeFor(it)) }

        HomeFeed.TMDB_TRENDING_MOVIES ->
            tmdbApi.trendingMovies(page)
                // The fallback chain (the round-164 rule): a thin FIRST page
                // falls back to the all-time popular shelf (a later empty page
                // is simply the end of the list).
                .let { if (page == 1) it.ifEmpty { tmdbApi.popularMovies() } else it }
                .filter { it.mediaType == "movie" }
                .map { it.toHomeCard(HomeType.MOVIES) }

        HomeFeed.TMDB_WESTERN_TV -> westernTv(page)

        HomeFeed.TMDB_DONGHUA_TV ->
            tmdbApi.discoverTv(
                originCountries = "CN", withGenre = TmdbApi.GENRE_ANIMATION, page = page,
            )
                .map { it.toHomeCard(HomeType.DONGHUA) }

        HomeFeed.TMDB_CN_DRAMA ->
            tmdbApi.discoverTv(
                originCountries = "CN", withoutGenre = TmdbApi.GENRE_ANIMATION, page = page,
            )
                .map { it.toHomeCard(HomeType.CHINESE_DRAMA) }

        HomeFeed.TMDB_KR_DRAMA ->
            tmdbApi.discoverTv(
                originCountries = "KR", withoutGenre = TmdbApi.GENRE_ANIMATION, page = page,
            )
                .map { it.toHomeCard(HomeType.KOREAN_DRAMA) }

        HomeFeed.TVMAZE_SCHEDULE ->
            // Today's lineup, the best-rated shows first (the unscored sink).
            tvmazeApi.scheduleForCountry(today)
                .map { it.toHomeCard() }
                // The rated shows lead; the day's unrated tail stays off the pool.
                .sortedByDescending { it.score ?: -1 }
                .take(HOME_POOL_SIZE)

        HomeFeed.SIMKL_TRENDING_ALL ->
            simkl("movies", HomeType.MOVIES) + simkl("tv", HomeType.WESTERN_SERIES)

        HomeFeed.SIMKL_TRENDING_MOVIES -> simkl("movies", HomeType.MOVIES)

        HomeFeed.SIMKL_TRENDING_TV -> simkl("tv", HomeType.WESTERN_SERIES)
    }

    /**
     * The Western-series pool: the TV trending list filtered to the Western
     * origins. A THIN first page (under [WESTERN_MIN_TRENDING]) - and every
     * later page, whose filtered share is small by nature - is filled from
     * the by-origin discover list (the same page number). Western animation
     * is INCLUDED (donghua is its own type - Avatar is not evicted).
     */
    private suspend fun westernTv(page: Int): List<HomeCard> {
        val trending = tmdbApi.trendingTv(page)
            .filter { item -> item.originCountries.any { it in WESTERN_ORIGINS } }
            .map { it.toHomeCard(HomeType.WESTERN_SERIES) }
        if (trending.size >= WESTERN_MIN_TRENDING) return trending
        val discovered = tmdbApi.discoverTv(
            originCountries = WESTERN_ORIGINS.joinToString("|"),
            page = page,
        ).map { it.toHomeCard(HomeType.WESTERN_SERIES) }
        if (discovered.isEmpty()) return trending
        if (trending.isEmpty()) return discovered
        // Both exist: the trending leads, the discover fills the tail (deduped by identity).
        val seen = trending.mapTo(HashSet()) { it.identity }
        return trending + discovered.filter { seen.add(it.identity) }
    }

    private suspend fun simkl(kind: String, type: HomeType): List<HomeCard> =
        simklTracker.trendingItems(kind).mapNotNull { it.toHomeCardOrNull(type) }

    /**
     * ROUND 186 (3B-2): a GENRE's titles from ONE pool - the merged index's
     * "From your sources" tiles. Only the providers with a by-genre endpoint
     * answer (AniList, TMDB); every other source returns empty WITHOUT a
     * call, and the grid shows what the others brought. A label a provider
     * does not know simply yields nothing there. The origin-scoped pools keep
     * their origin (the Korean-drama pool by "Comedy" stays Korean).
     */
    suspend fun byGenre(feed: HomeFeed, genre: String, page: Int): List<HomeCard> {
        return when (feed.source) {
            HomeSource.ANILIST -> {
                val rows = when (feed) {
                    HomeFeed.ANILIST_TRENDING -> anilistApi.fetchByGenre(genre, page, HOME_POOL_SIZE).media
                    HomeFeed.ANILIST_DONGHUA -> anilistApi.fetchDonghuaByGenre(genre, page, HOME_POOL_SIZE).media
                    else -> emptyList()
                }
                rows.map { it.toHomeCard(feed.type ?: HomeType.ANIME) }
            }
            HomeSource.TMDB -> {
                val movieId = tmdbGenreId(genre, tv = false)
                val tvId = tmdbGenreId(genre, tv = true)
                if (movieId == null && tvId == null) return emptyList()
                val items = when (feed) {
                    HomeFeed.TMDB_TRENDING_ALL ->
                        (if (movieId != null) tmdbApi.discoverByGenre("movie", movieId, page) else emptyList()) +
                            (if (tvId != null) tmdbApi.discoverByGenre("tv", tvId, page) else emptyList())
                    HomeFeed.TMDB_TRENDING_MOVIES ->
                        if (movieId != null) tmdbApi.discoverByGenre("movie", movieId, page) else emptyList()
                    HomeFeed.TMDB_WESTERN_TV -> tmdbApi.discoverTv(
                        originCountries = WESTERN_ORIGINS.joinToString("|"), withGenre = tvId, page = page,
                    )
                    HomeFeed.TMDB_DONGHUA_TV -> tmdbApi.discoverTv(
                        originCountries = "CN",
                        withGenre = TmdbApi.GENRE_ANIMATION,
                        andGenre = tvId,
                        page = page,
                    )
                    HomeFeed.TMDB_CN_DRAMA -> tmdbApi.discoverTv(
                        originCountries = "CN",
                        withoutGenre = TmdbApi.GENRE_ANIMATION,
                        withGenre = tvId,
                        page = page,
                    )
                    HomeFeed.TMDB_KR_DRAMA -> tmdbApi.discoverTv(
                        originCountries = "KR",
                        withoutGenre = TmdbApi.GENRE_ANIMATION,
                        withGenre = tvId,
                        page = page,
                    )
                    else -> emptyList()
                }
                items.map { it.toHomeCard(feed.type ?: typeFor(it)) }
            }
            else -> emptyList()
        }
    }
}

private const val WESTERN_MIN_TRENDING = 5
private val WESTERN_ORIGINS = setOf("US", "GB", "CA", "AU")

/** The TMDB genre label -> its id (the aliases the home vocabulary uses join). */
private val TMDB_GENRE_IDS: Map<String, Int> = buildMap {
    TmdbApi.GENRE_NAMES.forEach { (id, name) -> put(name.lowercase(), id) }
    put("sci-fi", 878)
    put("suspense", 53)
}

/**
 * ROUND 189: the merged genre index speaks ONE vocabulary ("Action", "Sci-Fi",
 * "War", "Adventure") - TMDB files those under combined TV ids. The TV map
 * resolves the same label to its TV id, so a merged grid opens every kind.
 */
private val TMDB_TV_GENRE_IDS: Map<String, Int> = buildMap {
    TmdbApi.GENRE_NAMES.forEach { (id, name) -> put(name.lowercase(), id) }
    put("sci-fi", 10765)
    put("fantasy", 10765)
    put("sci-fi & fantasy", 10765)
    put("action", 10759)
    put("adventure", 10759)
    put("action & adventure", 10759)
    put("war", 10768)
    put("war & politics", 10768)
}

private fun tmdbGenreId(label: String, tv: Boolean): Int? {
    val key = label.trim().lowercase()
    return (if (tv) TMDB_TV_GENRE_IDS else TMDB_GENRE_IDS)[key]
}

// ── The row mappers (provider model -> HomeCard) ────────────────────────────

private fun AniListAnime.toHomeCard(type: HomeType): HomeCard = HomeCard(
    key = "${HomeSource.ANILIST.id}:${type.id}:$id",
    source = HomeSource.ANILIST,
    type = type,
    remoteId = id,
    title = displayName,
    coverUrl = coverUrl,
    bannerUrl = bannerImage,
    year = seasonYear,
    score = averageScore,
    genres = genres.orEmpty(),
)

/** The mixed TMDB trending list names its own type per row (BY_SOURCE). */
private fun typeFor(item: TmdbApi.TmdbItem): HomeType {
    if (item.mediaType == "movie") return HomeType.MOVIES
    val animation = TmdbApi.GENRE_ANIMATION in item.genreIds
    return when (item.originalLanguage?.lowercase()) {
        "ko" -> HomeType.KOREAN_DRAMA
        "zh", "cn" -> if (animation) HomeType.DONGHUA else HomeType.CHINESE_DRAMA
        "ja" -> if (animation) HomeType.ANIME else HomeType.WESTERN_SERIES
        else -> HomeType.WESTERN_SERIES
    }
}

private fun TmdbApi.TmdbItem.toHomeCard(type: HomeType): HomeCard = HomeCard(
    key = "${HomeSource.TMDB.id}:${type.id}:$id",
    source = HomeSource.TMDB,
    type = type,
    remoteId = id,
    tmdbIsMovie = mediaType == "movie",
    title = title,
    coverUrl = posterUrl,
    bannerUrl = backdropUrl,
    year = year,
    score = rating?.let { (it * 10).roundToInt() },
    genres = genreIds.mapNotNull { TmdbApi.GENRE_NAMES[it] },
    overview = overview,
)

private fun MalAnime.toHomeCard(): HomeCard = HomeCard(
    key = "${HomeSource.MAL.id}:${HomeType.ANIME.id}:$id",
    source = HomeSource.MAL,
    type = HomeType.ANIME,
    remoteId = id,
    title = title ?: "Unknown",
    coverUrl = main_picture?.large ?: main_picture?.medium,
    year = start_season?.year,
    score = mean?.let { (it * 10).roundToInt() },
)

private fun TvmazeShow.toHomeCard(): HomeCard = HomeCard(
    key = "${HomeSource.TVMAZE.id}:${HomeType.WESTERN_SERIES.id}:$id",
    source = HomeSource.TVMAZE,
    type = HomeType.WESTERN_SERIES,
    remoteId = id,
    title = title,
    coverUrl = posterUrl,
    year = year,
    score = rating?.let { (it * 10).roundToInt() },
    genres = genres,
    overview = overview,
)

/** The search page's LIVE-VERIFIED Simkl mapping (ids.simkl_id / the poster path). */
private fun SimklMediaItem.toHomeCardOrNull(type: HomeType): HomeCard? {
    val id = (ids?.simkl_id ?: ids?.simkl ?: simkl_id)?.toInt() ?: return null
    val name = title?.takeIf { it.isNotBlank() } ?: return null
    return HomeCard(
        key = "${HomeSource.SIMKL.id}:${type.id}:$id",
        source = HomeSource.SIMKL,
        type = type,
        remoteId = id,
        title = name,
        coverUrl = poster?.let { "https://simkl.in/posters/${it}_m.jpg" } ?: poster_url,
        year = year ?: release_date?.takeIf { it.length >= 4 }?.substring(0, 4)?.toIntOrNull(),
        score = ratings?.simkl?.rating?.let { (it * 10).roundToInt() },
        overview = overview,
    )
}

// ── The render adapter (HomeCard -> the home composables' model) ────────────

/**
 * The card as the home composables' model. The id is the details page's
 * packed id (the search page's path for every non-AniList source) - so the
 * hero, the rail, the field and the chips stay UNTOUCHED and a tap lands on
 * the right details page. An AniList card keeps its positive id (the home's
 * default path is byte-identical).
 */
fun HomeCard.toAniListAnime(): AniListAnime = AniListAnime(
    id = packedAnimeId,
    title = AnimeTitle(romaji = title, english = title),
    coverImage = CoverImage(large = coverUrl, extraLarge = coverUrl),
    averageScore = score,
    description = overview,
    bannerImage = bannerUrl,
    genres = genres,
    seasonYear = year,
)

/** A pool fetch's one-line trace (the caller logs it per pool). */
internal fun logPoolResult(feed: HomeFeed, count: Int) {
    if (count == 0) {
        Logger.w(TAG) { "${feed.name}: 0 rows - the provider returned nothing" }
    } else {
        Logger.i(TAG) { "${feed.name}: $count rows" }
    }
}
