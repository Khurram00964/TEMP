package com.confused.anikuta.data.mihon.model

/**
 * Result of loading a Mihon extension (ROUND 209, Part B) — the manga twin
 * of `LoadResult`, with Mihon's failure taxonomy folded into the honest
 * [Error] string (upstream's `NotLoaded.Reason` set: Malformed /
 * UnsupportedLibVersion / Unsigned / Untrusted / Filtered / Failed).
 */
sealed interface MihonLoadResult {
    /** Successfully loaded — trusted and its sources are available. */
    data class Success(val extension: MihonExtension.Installed) : MihonLoadResult

    /** Installed but not trusted yet by the user. */
    data class Untrusted(val extension: MihonExtension.Untrusted) : MihonLoadResult

    /** Failed to load — [message] carries the real reason (exception class +
     *  message per source class, or the upstream reason name). */
    data class Error(
        val packageName: String,
        val message: String,
        val name: String = packageName,
    ) : MihonLoadResult

    /** The package doesn't look like a Mihon extension at all. */
    data object UnrecognizedExtension : MihonLoadResult
}
