package com.confused.anikuta.core.tmdb

import com.confused.anikuta.core.common.Logger
import com.confused.anikuta.core.trackerapi.TrackerKeys
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * ROUND 163 (STEP-3, re-land of the reverted round-160 WS-TMDB client, the
 * import adapted to the re-landed TrackerKeys in :core:tracker-api): the
 * TMDB API client — the MOVIES + SERIES data source (the v3 key from
 * TrackerKeys; the user's own registration — no per-user setup, the
 * AniList-like convenience the user asked for).
 *
 * ⚠ DATA SOURCE ONLY — TMDB carries NO streams. Everything it feeds routes
 * to the details page + the CloudStream extension playback search (the user's
 * round-163 priority rule).
 *
 * The endpoints:
 * - /trending/all/day — the home's movies/series trending feed.
 * - /search/multi — the search page's TMDB source (movies + TV in one call).
 * - /movie/popular, /tv/popular — the home shelves.
 *
 * The image base: TMDB serves posters at image.tmdb.org/t/p/{size}{path}.
 */
class TmdbApi(
    private val client: OkHttpClient = OkHttpClient(),
) {

    companion object {
        private const val TAG = "Anikuta:Core:TMDB"
        private const val BASE = "https://api.themoviedb.org/3"
        private const val IMAGE_BASE = "https://image.tmdb.org/t/p/w342"
        private const val BACKDROP_BASE = "https://image.tmdb.org/t/p/w780"

        /**
         * ROUND 186 (CHUNK 3 - the home data system): the genre ids the LIST
         * payloads carry (trending / discover return `genre_ids`, never the
         * names). The ids are TMDB's fixed constants (the documented genre
         * list), so the home cards resolve their labels with NO extra call.
         */
        val GENRE_NAMES: Map<Int, String> = mapOf(
            28 to "Action", 12 to "Adventure", 16 to "Animation", 35 to "Comedy", 80 to "Crime",
            99 to "Documentary", 18 to "Drama", 10751 to "Family", 14 to "Fantasy", 36 to "History",
            27 to "Horror", 10402 to "Music", 9648 to "Mystery", 10749 to "Romance",
            878 to "Science Fiction", 53 to "Thriller", 10752 to "War", 37 to "Western",
            10759 to "Action & Adventure", 10762 to "Kids", 10763 to "News", 10764 to "Reality",
            10765 to "Sci-Fi & Fantasy", 10766 to "Soap", 10767 to "Talk", 10768 to "War & Politics",
        )

        /** The Animation genre id (the donghua / drama type splits key on it). */
        const val GENRE_ANIMATION = 16

        /**
         * ROUND 187 (the device report - the All genres index): the per-media-type
         * genre lists, in TMDB's own order - the index shows each selected type
         * its OWN vocabulary (a movies-only home never sees "Soap" or "Talk").
         */
        val MOVIE_GENRES: List<String> = listOf(
            "Action", "Adventure", "Animation", "Comedy", "Crime", "Documentary", "Drama",
            "Family", "Fantasy", "History", "Horror", "Music", "Mystery", "Romance",
            "Science Fiction", "TV Movie", "Thriller", "War", "Western",
        )
        val TV_GENRES: List<String> = listOf(
            "Action & Adventure", "Animation", "Comedy", "Crime", "Documentary", "Drama",
            "Family", "Kids", "Mystery", "News", "Reality", "Sci-Fi & Fantasy", "Soap",
            "Talk", "War & Politics", "Western",
        )

        /** ROUND 186: whether the key is present (no log - a plain read for the planners). */
        val isConfigured: Boolean get() = TrackerKeys.TMDB_API_KEY.isNotBlank()

        /** 0 = "unreleased"/unknown year. */
        private fun yearOf(date: String?): Int? =
            date?.takeIf { it.length >= 4 }?.substring(0, 4)?.toIntOrNull()

        /** ROUND 186: a null-safe text read (TMDB emits literal JSON nulls). */
        private fun text(obj: kotlinx.serialization.json.JsonObject, key: String): String? =
            (obj[key] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.content

        /** ROUND 186: a null-safe string-array read (`origin_country`). */
        private fun stringList(obj: kotlinx.serialization.json.JsonObject, key: String): List<String> =
            (obj[key] as? JsonArray)?.mapNotNull { element ->
                (element as? JsonPrimitive)?.takeIf { it !is JsonNull }?.content
            } ?: emptyList()

        /** ROUND 186: a null-safe int-array read (`genre_ids`). */
        private fun intList(obj: kotlinx.serialization.json.JsonObject, key: String): List<Int> =
            (obj[key] as? JsonArray)?.mapNotNull { element ->
                (element as? JsonPrimitive)?.takeIf { it !is JsonNull }?.content?.toIntOrNull()
            } ?: emptyList()
    }

    private val json = Json { ignoreUnknownKeys = true }

    /** One piece of TMDB content — a movie or a series. */
    data class TmdbItem(
        val id: Int,
        val mediaType: String,          // "movie" | "tv"
        val title: String,
        val overview: String?,
        val posterUrl: String?,
        val backdropUrl: String?,
        val year: Int?,
        val rating: Double?,            // 0..10
        // ROUND 186 (CHUNK 3 - the home data system): the list payloads' extra
        // fields (additive defaults - the search rows never read them).
        val genreIds: List<Int> = emptyList(),
        val originalLanguage: String? = null,
        val originCountries: List<String> = emptyList(),
    )

    /** The key guard — every call no-ops (empty) when unconfigured. */
    private fun configured(): Boolean {
        if (TrackerKeys.TMDB_API_KEY.isBlank()) {
            Logger.w(TAG) { "TMDB_API_KEY is blank — the call skipped" }
            return false
        }
        return true
    }

    private fun get(path: String, vararg params: Pair<String, String>): String? =
        runCatching {
            val query = buildString {
                append("?api_key=").append(TrackerKeys.TMDB_API_KEY)
                for ((k, v) in params) append("&").append(k).append("=").append(v)
            }
            val request = Request.Builder().url(BASE + path + query).get().build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    Logger.w(TAG) { "GET $path failed: ${response.code}" }
                    return@use null
                }
                response.body?.string()
            }
        }.getOrNull()

    /**
     * Parses a TMDB results array into [TmdbItem]s (the shared shape).
     *
     * @param defaultMediaType The movie and the tv endpoint families OMIT
     *   `media_type` - the callers name their list (ROUND 186; the historical
     *   default stays "movie").
     */
    private fun parseItems(payload: String?, defaultMediaType: String = "movie"): List<TmdbItem> {
        if (payload.isNullOrBlank()) return emptyList()
        return try {
            val results = json.parseToJsonElement(payload).jsonObject["results"]?.jsonArray
                ?: return emptyList()
            results.mapNotNull { element ->
                val obj = element.jsonObject
                val mediaType = obj["media_type"]?.jsonPrimitive?.content
                    ?: defaultMediaType // the movie and tv lists omit media_type
                val id = obj["id"]?.jsonPrimitive?.content?.toIntOrNull() ?: return@mapNotNull null
                val title = when (mediaType) {
                    "tv" -> obj["name"]?.jsonPrimitive?.content
                        ?: obj["original_name"]?.jsonPrimitive?.content
                    else -> obj["title"]?.jsonPrimitive?.content
                        ?: obj["original_title"]?.jsonPrimitive?.content
                } ?: return@mapNotNull null
                // ROUND 186: the art paths read null-safe - a JSON null must
                // never become ".../w342null" (a broken image URL).
                val posterPath = text(obj, "poster_path")
                val backdropPath = text(obj, "backdrop_path")
                TmdbItem(
                    id = id,
                    mediaType = mediaType,
                    title = title,
                    overview = obj["overview"]?.jsonPrimitive?.content,
                    posterUrl = posterPath?.takeIf { it.isNotBlank() }
                        ?.let { IMAGE_BASE + it },
                    backdropUrl = backdropPath?.takeIf { it.isNotBlank() }
                        ?.let { BACKDROP_BASE + it },
                    year = yearOf(
                        obj["release_date"]?.jsonPrimitive?.content
                            ?: obj["first_air_date"]?.jsonPrimitive?.content,
                    ),
                    rating = obj["vote_average"]?.jsonPrimitive?.content?.toDoubleOrNull(),
                    genreIds = intList(obj, "genre_ids"),
                    originalLanguage = text(obj, "original_language"),
                    originCountries = stringList(obj, "origin_country"),
                )
            }
        } catch (e: Exception) {
            Logger.w(TAG) { "parse failed: ${e.message}" }
            emptyList()
        }
    }

    /**
     * The day's trending (movies + TV mixed) — the home's movies/series
     * feed + the search page's TMDB default. ROUND 172: the page param
     * joins (the load-more at page 2+).
     */
    suspend fun trending(page: Int = 1): List<TmdbItem> = withContext(Dispatchers.IO) {
        if (!configured()) return@withContext emptyList()
        parseItems(get("/trending/all/day", "language" to "en-US", "page" to page.toString()))
    }

    /** The multi search (movies + TV) — the search page's TMDB source. */
    suspend fun search(query: String, page: Int = 1): List<TmdbItem> = withContext(Dispatchers.IO) {
        if (!configured() || query.isBlank()) return@withContext emptyList()
        parseItems(
            get(
                "/search/multi",
                "language" to "en-US",
                "query" to query,
                "include_adult" to "false",
                "page" to page.toString(),
            ),
        )
    }

    /**
     * ROUND 171: the FULL detail (the enrichment pass) — /movie/{id} or
     * /tv/{id} with the genres resolved to the names + the episode count
     * (tv: number_of_seasons/episodes via the last_season). The data axis
     * merges this for the sparse rows (the device report: the descriptions
     * blank for some of them).
     */
    data class TmdbDetail(
        val item: TmdbItem,
        val genres: List<String>,
        val episodes: Int?,
        val status: String?,
        // ROUND 185 (CHUNK 4 — the enrichment phase 2): the same JSON, no
        // extra call — the phase-2 display fields.
        val runtimeMinutes: Int?,
        val networks: List<String>,
        val companies: List<String>,
    )

    suspend fun detail(mediaType: String, id: Int): TmdbDetail? = withContext(Dispatchers.IO) {
        if (!configured()) return@withContext null
        val payload = get("/$mediaType/$id", "language" to "en-US") ?: return@withContext null
        try {
            val obj = json.parseToJsonElement(payload).jsonObject
            val title = when (mediaType) {
                "tv" -> obj["name"]?.jsonPrimitive?.content ?: obj["original_name"]?.jsonPrimitive?.content
                else -> obj["title"]?.jsonPrimitive?.content ?: obj["original_title"]?.jsonPrimitive?.content
            } ?: return@withContext null
            val posterPath = obj["poster_path"]?.jsonPrimitive?.content
            val backdropPath = obj["backdrop_path"]?.jsonPrimitive?.content
            val item = TmdbItem(
                id = id,
                mediaType = mediaType,
                title = title,
                overview = obj["overview"]?.jsonPrimitive?.content,
                posterUrl = posterPath?.takeIf { it.isNotBlank() }?.let { IMAGE_BASE + it },
                backdropUrl = backdropPath?.takeIf { it.isNotBlank() }?.let { BACKDROP_BASE + it },
                year = yearOf(
                    obj["release_date"]?.jsonPrimitive?.content
                        ?: obj["first_air_date"]?.jsonPrimitive?.content,
                ),
                rating = obj["vote_average"]?.jsonPrimitive?.content?.toDoubleOrNull(),
            )
            val genres = obj["genres"]?.jsonArray?.mapNotNull { g ->
                g.jsonObject["name"]?.jsonPrimitive?.content
            } ?: emptyList()
            val episodes = obj["number_of_episodes"]?.jsonPrimitive?.content?.toIntOrNull()
                ?: obj["runtime"]?.jsonPrimitive?.content?.toIntOrNull()
            val status = obj["status"]?.jsonPrimitive?.content
            // ROUND 185 (CHUNK 4): the runtime (the movies' `runtime`, the
            // TV's first `episode_run_time`), the networks, the production
            // companies — the phase-2 info grid's TMDB sources.
            val runtimeMinutes = obj["runtime"]?.jsonPrimitive?.content?.toIntOrNull()
                ?: obj["episode_run_time"]?.jsonArray?.firstOrNull()
                    ?.jsonPrimitive?.content?.toIntOrNull()
            val networks = obj["networks"]?.jsonArray?.mapNotNull { n ->
                n.jsonObject["name"]?.jsonPrimitive?.content
            } ?: emptyList()
            val companies = obj["production_companies"]?.jsonArray?.mapNotNull { c ->
                c.jsonObject["name"]?.jsonPrimitive?.content
            } ?: emptyList()
            TmdbDetail(item, genres, episodes, status, runtimeMinutes, networks, companies)
        } catch (e: Exception) {
            Logger.w(TAG) { "detail parse failed: " + (e.message ?: "") }
            null
        }
    }

    /** Popular TV series (the home shelf). */
    suspend fun popularTv(): List<TmdbItem> = withContext(Dispatchers.IO) {
        if (!configured()) return@withContext emptyList()
        parseItems(get("/tv/popular", "language" to "en-US", "page" to "1"))
    }

    /** Popular movies (the home shelf). */
    suspend fun popularMovies(): List<TmdbItem> = withContext(Dispatchers.IO) {
        if (!configured()) return@withContext emptyList()
        parseItems(get("/movie/popular", "language" to "en-US", "page" to "1"))
    }

    /**
     * ROUND 186 (CHUNK 3 - the home data system): the MOVIE-only trending
     * list - the home's movies pool (the mixed `/trending/all/day` would need
     * a client-side split). The list omits `media_type`, hence the default.
     */
    suspend fun trendingMovies(page: Int = 1): List<TmdbItem> = withContext(Dispatchers.IO) {
        if (!configured()) return@withContext emptyList()
        parseItems(
            get("/trending/movie/day", "language" to "en-US", "page" to page.toString()),
            defaultMediaType = "movie",
        )
    }

    /** ROUND 186: the TV-only trending list - the home's series pools. */
    suspend fun trendingTv(page: Int = 1): List<TmdbItem> = withContext(Dispatchers.IO) {
        if (!configured()) return@withContext emptyList()
        parseItems(
            get("/trending/tv/day", "language" to "en-US", "page" to page.toString()),
            defaultMediaType = "tv",
        )
    }

    /**
     * ROUND 186: the home's BY-ORIGIN TV discover - the Western series, the
     * donghua, the Chinese and the Korean drama pools.
     *
     * @param originCountries TMDB's `|` = OR ("US|GB|CA|AU"), AND-combined
     *   with the genre filters.
     * @param withGenre e.g. [GENRE_ANIMATION] (the donghua pool).
     * @param withoutGenre e.g. [GENRE_ANIMATION] (the drama pools exclude
     *   the animation, which is its own home type).
     * @param andGenre ROUND 186 (3B-2): a SECOND with-genre (TMDB ANDs a
     *   comma list) - the donghua pool by genre = animation AND the genre.
     */
    suspend fun discoverTv(
        originCountries: String? = null,
        withGenre: Int? = null,
        withoutGenre: Int? = null,
        sortBy: String = "popularity.desc",
        page: Int = 1,
        andGenre: Int? = null,
    ): List<TmdbItem> = withContext(Dispatchers.IO) {
        if (!configured()) return@withContext emptyList()
        val params = mutableListOf(
            "language" to "en-US",
            "include_adult" to "false",
            "sort_by" to sortBy,
            "page" to page.toString(),
        )
        if (!originCountries.isNullOrBlank()) params += "with_origin_country" to originCountries
        val genres = listOfNotNull(withGenre, andGenre).joinToString(",")
        if (genres.isNotEmpty()) params += "with_genres" to genres
        if (withoutGenre != null) params += "without_genres" to withoutGenre.toString()
        parseItems(get("/discover/tv", *params.toTypedArray()), defaultMediaType = "tv")
    }

    /**
     * ROUND 165 (STEP-3d depth): the TMDB genre-id → name maps (movie + tv,
     * merged — the ids are disjoint per type but the names collide, so the
     * map keys are the ids as-is and the discover call passes the matching
     * type's id). Fetched once per call site (the VM caches).
     */
    suspend fun genreNames(): Map<Int, String> = withContext(Dispatchers.IO) {
        if (!configured()) return@withContext emptyMap()
        val merged = mutableMapOf<Int, String>()
        for (path in listOf("/genre/movie/list", "/genre/tv/list")) {
            runCatching {
                val payload = get(path, "language" to "en-US") ?: return@runCatching
                val arr = json.parseToJsonElement(payload).jsonObject["genres"]?.jsonArray ?: return@runCatching
                arr.forEach { element ->
                    val obj = element.jsonObject
                    val id = obj["id"]?.jsonPrimitive?.content?.toIntOrNull() ?: return@forEach
                    val name = obj["name"]?.jsonPrimitive?.content ?: return@forEach
                    merged[id] = name
                }
            }
        }
        merged
    }

    /**
     * ROUND 165 (STEP-3d depth): the by-genre discover (the mood chips' overall
     * content — NOT the trending). Sorted by popularity.
     *
     * ROUND 186 (CHUNK 3 / 3B-2): the [page] joins (the home's merged genre
     * grids page), and the list is NAMED for the parser - the discover lists
     * omit `media_type`, so a TV discover used to parse its rows as movies.
     */
    suspend fun discoverByGenre(
        mediaType: String, // "movie" | "tv"
        genreId: Int,
        page: Int = 1,
    ): List<TmdbItem> = withContext(Dispatchers.IO) {
        if (!configured()) return@withContext emptyList()
        parseItems(
            get(
                "/discover/$mediaType",
                "language" to "en-US",
                "with_genres" to genreId.toString(),
                "include_adult" to "false",
                "sort_by" to "popularity.desc",
                "page" to page.toString(),
            ),
            defaultMediaType = mediaType,
        )
    }
}
