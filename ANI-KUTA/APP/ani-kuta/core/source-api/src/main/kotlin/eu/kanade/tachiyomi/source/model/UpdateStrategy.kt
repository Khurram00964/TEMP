package eu.kanade.tachiyomi.source.model

/**
 * The update strategy for a single SManga — the manga twin of
 * `AnimeUpdateStrategy` (ROUND 209, Part A). Exact upstream layout
 * (eu.kanade.tachiyomi.source.model.UpdateStrategy, extensions-lib 1.4).
 * The strategy only takes effect on the library update.
 *
 * Apache-2.0 notice: follows Mihon's public API surface
 * (https://github.com/mihonapp/mihon, Apache License 2.0).
 */
@Suppress("UNUSED")
enum class UpdateStrategy {
    /**
     * Series marked as always update will be included in the library
     * update if they aren't excluded by additional restrictions.
     */
    ALWAYS_UPDATE,

    /**
     * Series marked as only fetch once will be automatically skipped
     * during library updates. Useful for cases where the series is
     * previously known to be finished and have only a single chapter,
     * for example.
     */
    ONLY_FETCH_ONCE,
}
