package eu.kanade.tachiyomi.source

/**
 * A factory for creating sources at runtime (ROUND 209, Part A). The manga
 * twin of `AnimeSourceFactory`; exact upstream layout
 * (eu.kanade.tachiyomi.source.SourceFactory).
 *
 * Apache-2.0 notice: follows Mihon's public API surface
 * (https://github.com/mihonapp/mihon, Apache License 2.0).
 */
interface SourceFactory {
    /**
     * Create a new copy of the sources
     * @return The created sources
     */
    fun createSources(): List<Source>
}
