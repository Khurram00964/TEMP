package com.confused.anikuta.feature.mangadetails

import com.confused.anikuta.core.navigation.NavKey
import kotlinx.serialization.Serializable

/**
 * NavKey for the manga details page (ROUND 209, Part D).
 *
 * [sourceId] is the Mihon source's Long id; [mangaUrl] its url slug.
 * [mainId] is present when the title already has a library identity
 * (continue-reading / library taps) — the details VM adopts it directly
 * instead of re-resolving.
 */
@Serializable
data class MangaDetailsKey(
    val sourceId: Long,
    val mangaUrl: String,
    val title: String? = null,
    val thumbnailUrl: String? = null,
    val mainId: String? = null,
    val targetChapter: Float? = null,
    val transitionKey: String? = null,
) : NavKey
