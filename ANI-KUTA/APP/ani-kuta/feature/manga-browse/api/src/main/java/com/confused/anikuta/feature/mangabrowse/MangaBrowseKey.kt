package com.confused.anikuta.feature.mangabrowse

import com.confused.anikuta.core.navigation.NavKey
import kotlinx.serialization.Serializable

/** NavKey for the Manga home (the image-mode root tab, ROUND 209 Part C). */
@Serializable
object MangaBrowseKey : NavKey

/**
 * NavKey for the Manga LIBRARY (ROUND 212) — the dedicated Manga
 * destination renders the shared LibraryScreen forced to its manga slice
 * (the manga library is the same screen: same search, categories, counts;
 * zero rows until titles are bookmarked — never the browse shelves).
 */
@Serializable
object MangaLibraryKey : NavKey
