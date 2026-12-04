package com.confused.anikuta.core.content.home

import com.confused.anikuta.core.content.home.HomeFeed.ANILIST_TRENDING
import com.confused.anikuta.core.content.home.HomeFeed.MAL_TOP
import com.confused.anikuta.core.content.home.HomeFeed.SIMKL_TRENDING_MOVIES
import com.confused.anikuta.core.content.home.HomeFeed.TMDB_TRENDING_MOVIES
import com.confused.anikuta.core.content.home.HOME_POOL_SIZE
import com.confused.anikuta.core.content.home.HomeSource.ANILIST
import com.confused.anikuta.core.content.home.HomeSource.MAL
import com.confused.anikuta.core.content.home.HomeSource.SIMKL
import com.confused.anikuta.core.content.home.HomeSource.TMDB
import com.confused.anikuta.core.content.home.HomeSource.TVMAZE
import com.confused.anikuta.core.content.home.HomeType.ANIME
import com.confused.anikuta.core.content.home.HomeType.MOVIES
import com.confused.anikuta.core.content.home.HomeType.WESTERN_SERIES
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/**
 * ROUND 186 (CHUNK 3): the home feed engine's LOCK tests - the pure planner
 * + merge rules of the home data system (IMPROVEMENTS-TO-DO-2/11). Runs on
 * CI via db-tests.yml. Every rule the design states has its test here:
 * the one-pool byte-identity, the hero scaling, the rail round-robin, the
 * dedupe, the field sample, the chip vocabulary, the packed ids, the codec.
 */
class HomeFeedEngineTest {

    // ── helpers ──────────────────────────────────────────────────────────────

    private fun card(
        source: HomeSource,
        id: Int,
        score: Int? = null,
        title: String = "${source.id} $id",
        year: Int? = 2024,
        genres: List<String> = emptyList(),
        movie: Boolean? = null,
    ): HomeCard = HomeCard(
        key = "${source.id}:$id",
        source = source,
        type = if (movie == true) MOVIES else ANIME,
        remoteId = id,
        tmdbIsMovie = if (source == TMDB) movie else null,
        title = title,
        score = score,
        year = year,
        genres = genres,
    )

    private fun pool(feed: HomeFeed, cards: List<HomeCard>) = HomePool(feed, cards)

    private val everything = HomeAvailability(
        enabledSources = HomeSource.entries.map { it.id }.toSet(),
        tmdbConfigured = true,
        simklLinked = true,
    )

    // ── The hero ─────────────────────────────────────────────────────────────

    @Test
    fun `one pool - the hero keeps the provider order even when the scores are unsorted`() {
        // The default anime-only home must stay byte-identical: no rating sort.
        val pool = pool(
            ANILIST_TRENDING,
            listOf(card(ANILIST, 1, 70), card(ANILIST, 2, 95), card(ANILIST, 3, 80)),
        )
        assertEquals(listOf(1, 2, 3), HomeFeedMerge.hero(listOf(pool)).map { it.remoteId })
    }

    @Test
    fun `one pool - the hero is cut at five`() {
        val pool = pool(ANILIST_TRENDING, (1..9).map { card(ANILIST, it) })
        assertEquals(5, HomeFeedMerge.hero(listOf(pool)).size)
    }

    @Test
    fun `many pools - the hero scales five per source and orders by the score`() {
        val a = pool(ANILIST_TRENDING, (1..8).map { card(ANILIST, it, score = 60 + it) })
        val b = pool(TMDB_TRENDING_MOVIES, (1..3).map { card(TMDB, it, score = 90 - it, movie = true) })
        val c = pool(MAL_TOP, (1..7).map { card(MAL, it, score = 70) })

        val hero = HomeFeedMerge.hero(listOf(a, b, c))

        // 5 (pool A) + 3 (pool B has only three) + 5 (pool C).
        assertEquals(13, hero.size)
        assertEquals(5, hero.count { it.source == ANILIST })
        assertEquals(3, hero.count { it.source == TMDB })
        assertEquals(5, hero.count { it.source == MAL })
        // Ordered by the score, descending - no source shut out.
        assertEquals(hero.sortedByDescending { it.score ?: -1 }, hero)
        // The best TMDB card (89) leads; the weakest AniList candidate (61) trails the MAL ties.
        assertEquals(TMDB, hero.first().source)
        assertTrue(hero.indexOfFirst { it.source == MAL } < hero.indexOfLast { it.source == ANILIST })
    }

    @Test
    fun `many pools - the unscored cards sink below every scored card and keep their round-robin order`() {
        val a = pool(ANILIST_TRENDING, listOf(card(ANILIST, 1, score = 40), card(ANILIST, 2, score = null)))
        val b = pool(MAL_TOP, listOf(card(MAL, 1, score = null), card(MAL, 2, score = 55)))

        val hero = HomeFeedMerge.hero(listOf(a, b))

        // Scored first (55, 40); then the unscored in the interleave order
        // (the round-robin is A1, B1, A2, B2 -> B1 precedes A2 among the ties).
        assertEquals(
            listOf("mal:2", "anilist:1", "mal:1", "anilist:2"),
            hero.map { it.key },
        )
    }

    @Test
    fun `many pools - a tie keeps the round-robin order, so refreshes never flicker`() {
        val a = pool(ANILIST_TRENDING, (1..5).map { card(ANILIST, it, score = 80) })
        val b = pool(MAL_TOP, (1..5).map { card(MAL, it, score = 80) })
        val hero = HomeFeedMerge.hero(listOf(a, b))
        assertEquals(
            listOf(ANILIST, MAL, ANILIST, MAL, ANILIST, MAL, ANILIST, MAL, ANILIST, MAL),
            hero.map { it.source },
        )
    }

    // ── The rail + the ranked list ───────────────────────────────────────────

    @Test
    fun `the rail is a rank round-robin without the hero cards`() {
        val a = pool(ANILIST_TRENDING, (1..4).map { card(ANILIST, it) })
        val b = pool(TMDB_TRENDING_MOVIES, (1..2).map { card(TMDB, it, movie = true) })
        val heroKeys = setOf("anilist:1", "anilist:2")

        val rail = HomeFeedMerge.rail(listOf(a, b), heroKeys)

        assertEquals(
            // Pool A's card first each round: A3, B1, A4, B2.
            listOf("anilist:3", "tmdb:1", "anilist:4", "tmdb:2"),
            rail.map { it.key },
        )
    }

    @Test
    fun `one pool - the ranked list is the provider order`() {
        val pool = pool(ANILIST_TRENDING, (1..7).map { card(ANILIST, it, score = 100 - it) })
        assertEquals((1..7).toList(), HomeFeedMerge.ranked(listOf(pool)).map { it.remoteId })
    }

    @Test
    fun `many pools - the ranked list is the hero then the rail, every card exactly once`() {
        val a = pool(ANILIST_TRENDING, (1..6).map { card(ANILIST, it, score = 70) })
        val b = pool(TMDB_TRENDING_MOVIES, (1..6).map { card(TMDB, it, score = 75, movie = true) })

        val ranked = HomeFeedMerge.ranked(listOf(a, b))

        assertEquals(12, ranked.size)
        assertEquals(12, ranked.map { it.key }.toSet().size)
        // The hero (the higher-scored TMDB five first, then the AniList five) leads.
        assertTrue(ranked.take(10).all { it.source == TMDB || it.source == ANILIST })
        assertEquals(5, ranked.takeWhile { it.source == TMDB }.count())
        assertTrue(ranked.drop(5).take(5).all { it.source == ANILIST })
        // The rail is the round-robin of what is left: A6, then B6.
        assertEquals(listOf("anilist:6", "tmdb:6"), ranked.drop(10).map { it.key })
    }

    // ── The dedupe ───────────────────────────────────────────────────────────

    @Test
    fun `the dedupe drops the same identity and the same title plus year - the earlier pool wins`() {
        val trending = pool(ANILIST_TRENDING, listOf(card(ANILIST, 10, title = "Solo Leveling")))
        // The SAME AniList id reached through the donghua pool (another title string).
        val donghua = pool(
            HomeFeed.ANILIST_DONGHUA,
            listOf(card(ANILIST, 10, title = "Solo Leveling (CN)")),
        )
        // A TMDB twin: no shared identity, but the same title + year.
        val movies = pool(
            TMDB_TRENDING_MOVIES,
            listOf(
                card(TMDB, 10, title = "Solo  Leveling!", movie = true),
                card(TMDB, 11, title = "Fresh", movie = true),
            ),
        )

        val deduped = HomeFeedMerge.dedupe(listOf(trending, donghua, movies))

        assertEquals(listOf("anilist:10"), deduped[0].cards.map { it.key })
        assertTrue(deduped[1].cards.isEmpty())
        // "tmdb:10" shares no identity with the first row, but its title + year matches.
        assertEquals(listOf("tmdb:11"), deduped[2].cards.map { it.key })
    }

    @Test
    fun `titles with different years are not duplicates`() {
        val a = pool(ANILIST_TRENDING, listOf(card(ANILIST, 1, title = "Dune", year = 2021)))
        val b = pool(TMDB_TRENDING_MOVIES, listOf(card(TMDB, 1, title = "Dune", year = 1984, movie = true)))
        assertEquals(2, HomeFeedMerge.dedupe(listOf(a, b)).sumOf { it.cards.size })
    }

    // ── The suggested field ──────────────────────────────────────────────────

    @Test
    fun `the field sample is seeded-deterministic and draws from every pool`() {
        val a = pool(ANILIST_TRENDING, (1..20).map { card(ANILIST, it) })
        val b = pool(TMDB_TRENDING_MOVIES, (1..20).map { card(TMDB, it, movie = true) })

        val first = HomeFeedMerge.fieldSample(listOf(a, b), count = 35, random = Random(7))
        val second = HomeFeedMerge.fieldSample(listOf(a, b), count = 35, random = Random(7))

        assertEquals(first.map { it.key }, second.map { it.key })
        assertEquals(35, first.size)
        assertTrue(first.any { it.source == ANILIST } && first.any { it.source == TMDB })
    }

    // ── The mood chips ───────────────────────────────────────────────────────

    private val base = listOf("Action", "Romance", "Comedy", "Fantasy", "Sports", "Mystery", "Slice of Life")

    @Test
    fun `an anime-only home keeps exactly its seven chips`() {
        val pool = pool(
            ANILIST_TRENDING,
            (1..20).map { card(ANILIST, it, genres = listOf("Drama", "Adventure", "Action")) },
        )
        assertEquals(base, HomeFeedMerge.genreChips(listOf(pool), base))
    }

    @Test
    fun `a mixed home keeps the base then adds the other providers' labels, the aliases merged`() {
        val anime = pool(ANILIST_TRENDING, (1..9).map { card(ANILIST, it, genres = listOf("Drama")) })
        val movies = pool(
            TMDB_TRENDING_MOVIES,
            (1..6).map {
                card(TMDB, it, genres = listOf("Drama", "Thriller", "TV Movie"), movie = true)
            } + (7..9).map { card(TMDB, it, genres = listOf("Science Fiction"), movie = true) },
        )

        val chips = HomeFeedMerge.genreChips(listOf(anime, movies), base)

        // "TV Movie" is a format (dropped); "Thriller" -> "Suspense"; "Science Fiction" -> "Sci-Fi";
        // the AniList pool's own "Drama" never ADDS a chip (the base is the anime vocabulary).
        // The extras follow the frequency (6, 6, 3); a tie breaks on the label.
        assertEquals(base + listOf("Drama", "Suspense", "Sci-Fi"), chips)
    }

    @Test
    fun `a home without any AniList pool drops the anime moods - the data's genres lead`() {
        val movies = pool(
            TMDB_TRENDING_MOVIES,
            (1..4).map { card(TMDB, it, genres = listOf("Comedy"), movie = true) } +
                (5..6).map { card(TMDB, it, genres = listOf("Horror"), movie = true) },
        )
        assertEquals(listOf("Comedy", "Horror"), HomeFeedMerge.genreChips(listOf(movies), base))
    }

    @Test
    fun `the chips stop at the limit`() {
        val movies = pool(
            TMDB_TRENDING_MOVIES,
            (1..20).map { card(TMDB, it, genres = listOf("Genre $it"), movie = true) },
        )
        assertEquals(HomeFeedMerge.GENRE_CHIP_LIMIT, HomeFeedMerge.genreChips(listOf(movies), base).size)
    }

    // ── The planner ──────────────────────────────────────────────────────────

    @Test
    fun `by type - anime maps to AniList trending plus the MAL ranking`() {
        val plan = HomeFeedPlanner.plan(HomeFeedMode.BY_TYPE, setOf("anime"), everything)
        assertEquals(listOf(ANILIST_TRENDING, MAL_TOP), plan.feeds)
        assertTrue(plan.issues.isEmpty())
    }

    @Test
    fun `by type - every type maps to its feeds and the shared feeds appear once`() {
        val plan = HomeFeedPlanner.plan(
            HomeFeedMode.BY_TYPE,
            setOf("anime", "movies", "western_series", "donghua", "chinese_drama", "korean_drama"),
            everything,
        )
        assertEquals(plan.feeds.size, plan.feeds.toSet().size)
        assertEquals(
            HomeType.entries.flatMap { HomeFeedPlanner.TYPE_FEEDS.getValue(it) }.distinct(),
            plan.feeds,
        )
    }

    @Test
    fun `a blocked source is dropped with ONE honest line per source`() {
        val plan = HomeFeedPlanner.plan(
            HomeFeedMode.BY_TYPE,
            setOf("movies", "korean_drama"),
            everything.copy(tmdbConfigured = false, simklLinked = false),
        )
        assertTrue(plan.feeds.isEmpty())
        assertEquals(setOf(TMDB, SIMKL), plan.issues.map { it.source }.toSet())
        assertEquals(HomeFeedPlanner.MESSAGE_TMDB_KEY, plan.issues.first { it.source == TMDB }.message)
        assertEquals(HomeFeedPlanner.MESSAGE_SIMKL_LINK, plan.issues.first { it.source == SIMKL }.message)
    }

    @Test
    fun `a source switched off in the search settings cannot feed the home`() {
        val off = everything.copy(enabledSources = everything.enabledSources - "tmdb")
        val plan = HomeFeedPlanner.plan(HomeFeedMode.BY_TYPE, setOf("anime", "movies"), off)
        // AniList + MAL stand; the movies keep their linked Simkl pool; only TMDB drops.
        assertEquals(listOf(ANILIST_TRENDING, MAL_TOP, SIMKL_TRENDING_MOVIES), plan.feeds)
        assertEquals(listOf(TMDB), plan.issues.map { it.source })
        assertEquals(HomeFeedPlanner.MESSAGE_SOURCE_OFF, plan.issues.single().message)
    }

    @Test
    fun `by source - each source contributes its best general feed, in the fixed enum priority`() {
        // The selection arrives in a scrambled order - the plan must not follow it.
        val plan = HomeFeedPlanner.plan(
            HomeFeedMode.BY_SOURCE,
            setOf("simkl", "tvmaze", "mal", "tmdb", "anilist"),
            everything,
        )
        assertEquals(
            listOf(
                HomeFeed.ANILIST_TRENDING,
                HomeFeed.TMDB_TRENDING_ALL,
                HomeFeed.TVMAZE_SCHEDULE,
                HomeFeed.MAL_TOP,
                HomeFeed.SIMKL_TRENDING_ALL,
            ),
            plan.feeds,
        )
        assertTrue(plan.issues.isEmpty())
    }

    @Test
    fun `by type - the type priority is fixed too, however the selection set was built`() {
        val plan = HomeFeedPlanner.plan(
            HomeFeedMode.BY_TYPE,
            linkedSetOf("korean_drama", "anime"),
            everything,
        )
        assertEquals(listOf(ANILIST_TRENDING, MAL_TOP, HomeFeed.TMDB_KR_DRAMA), plan.feeds)
    }

    @Test
    fun `an empty or unknown selection falls back to the anime default`() {
        assertEquals(listOf(ANILIST_TRENDING), HomeFeedPlanner.plan(HomeFeedMode.BY_SOURCE, emptySet(), everything).feeds)
        assertEquals(
            listOf(ANILIST_TRENDING, MAL_TOP),
            HomeFeedPlanner.plan(HomeFeedMode.BY_TYPE, setOf("nonsense"), everything).feeds,
        )
    }

    // ── The packed ids ───────────────────────────────────────────────────────

    @Test
    fun `the packed id decodes to the same card through the details page's formula`() {
        val samples = listOf(
            card(ANILIST, 21),
            card(TMDB, 1399, movie = true),
            card(TMDB, 1399, movie = false),
            card(TVMAZE, 82),
            card(MAL, 5114),
            card(SIMKL, 554),
        )
        val packedIds = samples.map { it.packedAnimeId }
        // TMDB movie 1399 and TMDB tv 1399 must never collide.
        assertEquals(packedIds.size, packedIds.toSet().size)

        for (sample in samples) {
            val packed = sample.packedAnimeId
            if (sample.source == ANILIST) {
                // The plain positive AniList id - the home's default path.
                assertEquals(sample.remoteId, packed)
                assertTrue(packed > 0)
            } else {
                assertTrue(packed < 0)
                assertEquals(sample.kindIndex, (-packed) % 8)
                assertEquals(sample.remoteId, (-packed) / 8)
            }
        }
        assertEquals(5, card(TMDB, 1, movie = true).kindIndex)
        assertEquals(6, card(TMDB, 1, movie = false).kindIndex)
    }

    @Test
    fun `the western-series mapping names the TV lineup feed`() {
        assertEquals(WESTERN_SERIES, HomeFeed.TVMAZE_SCHEDULE.type)
        assertTrue(HomeFeed.TVMAZE_SCHEDULE.dateScoped)
        assertEquals("home_pool_tvmaze_schedule_20261204", HomeFeed.TVMAZE_SCHEDULE.cacheKey("20261204"))
        assertEquals("home_pool_tvmaze_schedule", HomeFeed.TVMAZE_SCHEDULE.cacheKey(null))
        assertEquals("home_pool_anilist_trending", HomeFeed.ANILIST_TRENDING.cacheKey("20261204"))
    }

    @Test
    fun `only the providers that page declare it - the lineup and the Simkl lists are one page deep`() {
        assertEquals(
            setOf(
                ANILIST_TRENDING, HomeFeed.ANILIST_DONGHUA, MAL_TOP,
                HomeFeed.TMDB_TRENDING_ALL, TMDB_TRENDING_MOVIES, HomeFeed.TMDB_WESTERN_TV,
                HomeFeed.TMDB_DONGHUA_TV, HomeFeed.TMDB_CN_DRAMA, HomeFeed.TMDB_KR_DRAMA,
            ),
            HomeFeed.entries.filter { it.paged }.toSet(),
        )
        assertEquals(20, HOME_POOL_SIZE)
    }

    // ── The cache codec ──────────────────────────────────────────────────────

    @Test
    fun `the codec round-trips a pool`() {
        val cards = listOf(
            card(ANILIST, 1, score = 80, genres = listOf("Action", "Drama")),
            card(TMDB, 2, score = 75, movie = true).copy(coverUrl = "https://x/y.jpg", overview = "o"),
        )
        assertEquals(cards, HomeCardCodec.decode(HomeCardCodec.encode(cards)))
    }

    @Test
    fun `a corrupt or blank cache blob decodes to an empty list, never a crash`() {
        assertTrue(HomeCardCodec.decode(null).isEmpty())
        assertTrue(HomeCardCodec.decode("").isEmpty())
        assertTrue(HomeCardCodec.decode("not json at all").isEmpty())
        assertTrue(HomeCardCodec.decode("[{\"key\":\"a\"}").isEmpty())
    }

    @Test
    fun `the interleave is a rank round-robin over uneven lists`() {
        assertEquals(
            listOf("a1", "b1", "c1", "a2", "c2", "c3"),
            HomeFeedMerge.interleave(
                listOf(listOf("a1", "a2"), listOf("b1"), listOf("c1", "c2", "c3"), emptyList()),
            ),
        )
    }
}
