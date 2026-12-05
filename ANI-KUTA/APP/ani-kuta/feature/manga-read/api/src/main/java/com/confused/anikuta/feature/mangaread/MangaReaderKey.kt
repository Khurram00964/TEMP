package com.confused.anikuta.feature.mangaread

import com.confused.anikuta.core.navigation.NavKey
import kotlinx.serialization.Serializable

/**
 * NavKey for the manga reader (ROUND 209, Part E).
 *
 * [chapterUrl] identifies the chapter on its source; [chapterNumber] its
 * (possibly fractional) number — the read_progress denorm twin. [mainId]
 * is the library identity when the title has one (continue-reading taps).
 */
@Serializable
data class MangaReaderKey(
    val sourceId: Long,
    val mangaUrl: String,
    val chapterUrl: String,
    val chapterNumber: Float,
    val mainId: String? = null,
    val startPage: Int = 0,
    val title: String? = null,
    val chapterName: String? = null,
) : NavKey
