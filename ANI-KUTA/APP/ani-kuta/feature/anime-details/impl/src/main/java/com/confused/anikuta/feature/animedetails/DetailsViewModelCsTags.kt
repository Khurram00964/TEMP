package com.confused.anikuta.feature.animedetails

import eu.kanade.tachiyomi.animesource.model.SEpisode

// ── Task 57 (P1): the CS sub/dub tag cluster ──
// ROUND 208 (D-923 god-file normalization): moved VERBATIM out of
// DetailsViewModel.kt as extension functions on the ViewModel. Same package,
// same bodies, zero behavior change, zero call-site changes (the one caller
// csEpisodeIdentities + the internal tag-to-ordinal mapping). FILE-scoped by
// being package-level here — the reachability matches the old private members
// (module-only via `internal`).

internal fun DetailsViewModel.csSubDubEpisodeTag(ep: SEpisode): String? {
    val name = ep.name?.trim()?.uppercase() ?: ""
    if (name.endsWith("(SUB)")) return "SUB"
    if (name.endsWith("(DUB)")) return "DUB"
    return when (ep.scanlator?.trim()?.uppercase()) {
        "SUB" -> "SUB"
        "DUB" -> "DUB"
        else -> null
    }
}

/**
 * Task 57 (P1): per-flavor ordinals — each tagged flavor renumbered 1..N
 * by (episode_number, list position), keyed by ep.url. DetailsScreen's
 * subDubFlavorOrdinals replicated for the VM's key builders (the ordinal
 * identity must match the screen's row keys byte-for-byte).
 */
internal fun DetailsViewModel.csSubDubFlavorOrdinals(episodes: List<SEpisode>): Map<String, Int> {
    val ordinals = HashMap<String, Int>()
    listOf("SUB", "DUB").forEach { flavor ->
        val rows = episodes.withIndex()
            .filter { csSubDubEpisodeTag(it.value) == flavor }
            .sortedWith(compareBy({ (i, ep) -> ep.episode_number }, { (i, _) -> i }))
        rows.forEachIndexed { ordinal, (_, ep) ->
            ordinals[ep.url] = ordinal + 1
        }
    }
    return ordinals
}
