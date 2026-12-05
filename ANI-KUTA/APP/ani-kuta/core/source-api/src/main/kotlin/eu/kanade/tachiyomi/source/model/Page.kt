package eu.kanade.tachiyomi.source.model

import java.io.Serializable

/**
 * Page — one image page of a chapter (ROUND 209, Part A).
 *
 * The reader's unit. `open class` per upstream (extensions subclass it for
 * parallax/extra data). `index` is the 0-based position in the chapter —
 * upstream treats source indexes as untrusted and re-indexes on load, so the
 * app must not trust it blindly. `imageUrl` may be null until resolved via
 * the source's imageUrlRequest/imageUrlParse pair.
 *
 * Apache-2.0 notice: member layout follows Mihon's public API surface
 * (https://github.com/mihonapp/mihon, Apache License 2.0).
 */
open class Page(
    open val index: Int,
    open val url: String = "",
    open var imageUrl: String? = null,
) : Serializable
