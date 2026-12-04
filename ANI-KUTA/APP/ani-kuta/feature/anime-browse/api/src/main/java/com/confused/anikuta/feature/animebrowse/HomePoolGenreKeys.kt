package com.confused.anikuta.feature.animebrowse

import com.confused.anikuta.core.navigation.NavKey
import kotlinx.serialization.Serializable

/**
 * ROUND 186 (CHUNK 3 / 3B-2): the MERGED "All genres" index for the home's
 * pools - the Browse-by-mood "All genres" action pushes it when the home
 * runs the multi-pool feed (the single-pool home keeps [HomeGenresKey]).
 *
 * [feeds] carries the core/content HomeFeed enum NAMES of the pools the home
 * merged (the same list [HomeCatalogKey.feeds] carries).
 */
@Serializable
data class HomePoolsGenresKey(
    val feeds: List<String>,
) : NavKey

/**
 * ROUND 186 (3B-2): one GENRE across the home's pools - the merged index's
 * "From your sources" tiles. [feeds] = the HomeFeed names, [genre] = the
 * label (the home vocabulary's spelling). Only the providers with a
 * by-genre endpoint answer; the grid ranks what they brought.
 */
@Serializable
data class HomePoolGenreKey(
    val feeds: List<String>,
    val genre: String,
) : NavKey
