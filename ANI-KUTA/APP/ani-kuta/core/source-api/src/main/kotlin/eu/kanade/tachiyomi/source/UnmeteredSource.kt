package eu.kanade.tachiyomi.source

/**
 * A source that explicitly doesn't require traffic considerations (ROUND
 * 209, Part A). The manga twin of the anime `UnmeteredSource` marker;
 * exact upstream layout (eu.kanade.tachiyomi.source.UnmeteredSource).
 * Typically applies to self-hosted sources.
 *
 * Apache-2.0 notice: follows Mihon's public API surface
 * (https://github.com/mihonapp/mihon, Apache License 2.0).
 */
interface UnmeteredSource
