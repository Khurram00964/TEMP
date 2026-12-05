package eu.kanade.tachiyomi.source.model

/**
 * MangasPage — one page of manga browse/search results (ROUND 209, Part A).
 * The manga twin of `AnimesPage`; exact upstream layout
 * (eu.kanade.tachiyomi.source.model.MangasPage).
 *
 * Apache-2.0 notice: follows Mihon's public API surface
 * (https://github.com/mihonapp/mihon, Apache License 2.0).
 */
data class MangasPage(val mangas: List<SManga>, val hasNextPage: Boolean)
