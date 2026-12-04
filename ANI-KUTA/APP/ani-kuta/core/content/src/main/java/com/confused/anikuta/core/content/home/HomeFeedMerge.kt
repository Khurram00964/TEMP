package com.confused.anikuta.core.content.home

import kotlin.random.Random

/**
 * ROUND 186 (CHUNK 3): the HOME FEED MERGE - the pure functions that turn
 * the fetched pools into the sections (the design's sections 3 + 4).
 *
 * THE ONE-POOL RULE: with a single pool every function returns the pool's
 * OWN order - the default anime-only home is byte-identical to before. The
 * cross-source rules only engage when two or more pools contribute.
 */
object HomeFeedMerge {

    /** The hero cards each pool offers (the user's "5 x sources"). */
    const val HERO_PER_POOL = 5

    /** The suggested field's cover count (the honeycomb's size). */
    const val FIELD_SAMPLE = 35

    /** The mood chips' cap (the row scrolls, but the list stays a shortlist). */
    const val GENRE_CHIP_LIMIT = 10

    /**
     * The provider genre labels that MEAN an AniList mood label - merged so
     * "Science Fiction" and "Sci-Fi" never become two chips. Anything not
     * here passes through verbatim (the cross-source genre NORMALIZATION is
     * the user's deferred item - this is only the home's chip vocabulary).
     */
    val GENRE_ALIASES: Map<String, String> = mapOf(
        "science fiction" to "Sci-Fi",
        "thriller" to "Suspense",
    )

    /** Labels that are a FORMAT, not a mood - they never become chips. */
    val GENRE_DROPPED: Set<String> = setOf("tv movie")

    /**
     * Drops the duplicates: the same content from the same provider (the
     * identity - an anime that is also a donghua pool hit) and the
     * best-effort cross-provider match (the normalized title + the year).
     * The EARLIER pool wins (the pools arrive in priority order).
     */
    fun dedupe(pools: List<HomePool>): List<HomePool> {
        val identities = HashSet<String>()
        val titles = HashSet<String>()
        return pools.map { pool ->
            pool.copy(
                cards = pool.cards.filter { card ->
                    val freshIdentity = identities.add(card.identity)
                    val freshTitle = titles.add(card.titleKey)
                    freshIdentity && freshTitle
                },
            )
        }
    }

    /**
     * THE HERO. One pool -> its first [heroCount] cards in the provider's
     * order (the historical behaviour). Two or more pools -> every pool's
     * top [heroPerPool] cards, ALL kept, ordered by the normalized score
     * (the unscored cards sink below every scored card). The hero thus
     * SCALES - five cards per source - and no source is ever shut out by a
     * generous one; the rating only decides the ORDER. Ties keep the
     * round-robin order (stable, no flicker between refreshes).
     */
    fun hero(
        pools: List<HomePool>,
        heroCount: Int = HERO_PER_POOL,
        heroPerPool: Int = HERO_PER_POOL,
    ): List<HomeCard> {
        val deduped = dedupe(pools).filter { it.cards.isNotEmpty() }
        if (deduped.isEmpty()) return emptyList()
        if (deduped.size == 1) return deduped[0].cards.take(heroCount)
        val candidates = interleave(deduped.map { it.cards.take(heroPerPool) })
        return candidates.sortedByDescending { it.score ?: -1 }
    }

    /**
     * THE TRENDING RAIL after the hero: a RANK ROUND-ROBIN across the pools
     * (pool A #1, pool B #1, pool A #2, ...), the hero cards excluded.
     */
    fun rail(
        pools: List<HomePool>,
        heroKeys: Set<String>,
        limit: Int = Int.MAX_VALUE,
    ): List<HomeCard> {
        val deduped = dedupe(pools)
        val rest = deduped.map { pool -> pool.cards.filter { it.key !in heroKeys } }
        return interleave(rest).take(limit)
    }

    /**
     * The full RANKED list the rail renders (the rank badges are its
     * indices): the hero first, then the rail - so "the first five are the
     * hero" holds exactly like the single-source home. With one pool this is
     * simply the provider's order.
     */
    fun ranked(pools: List<HomePool>): List<HomeCard> {
        val deduped = dedupe(pools).filter { it.cards.isNotEmpty() }
        if (deduped.size <= 1) return deduped.flatMap { it.cards }
        val hero = hero(deduped)
        return hero + rail(deduped, hero.mapTo(HashSet()) { it.key })
    }

    /** The suggested field: a random sample across ALL the pools. */
    fun fieldSample(
        pools: List<HomePool>,
        count: Int = FIELD_SAMPLE,
        random: Random = Random.Default,
    ): List<HomeCard> = dedupe(pools).flatMap { it.cards }.shuffled(random).take(count)

    /**
     * THE MOOD CHIPS.
     * - An AniList-backed pool present (the anime / donghua home): the
     *   curated [base] list first - EXACTLY the chips the anime home shows
     *   today - then the genres the OTHER providers bring (their labels,
     *   the most frequent first, the aliases merged). An anime-only
     *   selection therefore keeps its seven chips untouched.
     * - No AniList pool at all (a movies-only home): the anime moods do not
     *   apply, so the chips are purely the data's own genres by frequency
     *   ("Sports" must not lead a movies rail to nothing).
     */
    fun genreChips(
        pools: List<HomePool>,
        base: List<String>,
        limit: Int = GENRE_CHIP_LIMIT,
    ): List<String> {
        val cards = dedupe(pools).flatMap { it.cards }
        val hasAniList = cards.any { it.source == HomeSource.ANILIST }
        // The counts key on the lowercased label; the display form is kept apart.
        val counts = LinkedHashMap<String, Int>()
        val display = HashMap<String, String>()
        for (card in cards) {
            // With an AniList pool present only the OTHER providers add chips.
            if (hasAniList && card.source == HomeSource.ANILIST) continue
            for (raw in card.genres) {
                val label = canonicalChip(raw) ?: continue
                counts[label] = (counts[label] ?: 0) + 1
                display.putIfAbsent(label, chipDisplay(raw))
            }
        }
        val chosen = ArrayList<String>(limit)
        val seen = HashSet<String>()
        if (hasAniList) {
            for (chip in base) {
                if (chosen.size >= limit) break
                if (seen.add(chip.lowercase())) {
                    chosen += chip
                    counts.remove(chip.lowercase())
                }
            }
        }
        val rest = counts.entries
            .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
            .map { display[it.key] ?: it.key }
        for (chip in rest) {
            if (chosen.size >= limit) break
            if (seen.add(chip.lowercase())) chosen += chip
        }
        return chosen
    }

    /** One raw genre -> its chip label, lowercased (null = never a chip). */
    fun canonicalChip(raw: String): String? {
        val label = raw.trim().lowercase()
        if (label.isEmpty() || label in GENRE_DROPPED) return null
        return (GENRE_ALIASES[label] ?: raw.trim()).lowercase()
    }

    /** The chip's DISPLAY form (the alias's spelling, else the provider's own). */
    private fun chipDisplay(raw: String): String =
        GENRE_ALIASES[raw.trim().lowercase()] ?: raw.trim()

    /** The rank round-robin: the first of each list, then the second of each... */
    fun <T> interleave(lists: List<List<T>>): List<T> {
        val result = ArrayList<T>()
        var index = 0
        while (true) {
            var added = false
            for (list in lists) {
                val item = list.getOrNull(index)
                if (item != null) {
                    result += item
                    added = true
                }
            }
            if (!added) break
            index++
        }
        return result
    }
}
