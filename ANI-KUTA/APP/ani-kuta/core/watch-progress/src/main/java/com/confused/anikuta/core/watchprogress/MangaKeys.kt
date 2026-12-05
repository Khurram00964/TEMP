package com.confused.anikuta.core.watchprogress

/**
 * The chapter-key twin of [EpisodeKeys] (ROUND 209, Part A).
 *
 * Read progress is keyed `"{mainId}|{paddedChapter}"` — the SAME 2-part shape
 * as episode keys, but living in the parallel `read_progress` table, so the
 * two keyspaces never collide (a manga never becomes an episode row).
 *
 * Chapter numbers are FRACTIONAL (12.5 is legal — SChapter.chapter_number is
 * a Float). The padded segment therefore carries the fraction:
 * - integral chapters pad to 5 digits: `00012`
 * - fractional chapters append the fraction, trimmed:
 *   12.5 -> `00012.5`, 12.25 -> `00012.25`
 *
 * The canonical Double->segment conversion lives HERE (one home, like
 * EpisodeKeys) so writers and parsers can never drift apart. Parsing is
 * lossless for the values chapter numbers take in practice (quarter-step
 * fractions: .0/.25/.5/.75 render exactly in Float).
 */
object MangaKeys {

    /**
     * Builds the standardized `chapter_key` for a manga's chapter.
     *
     * @param mainId the manga's stable `main_id`.
     * @param chapterNumber the chapter's number (may be fractional).
     */
    fun build(mainId: String, chapterNumber: Float): String {
        val segment = formatChapterSegment(chapterNumber)
        if (mainId.isBlank()) {
            // Best-effort fallback (NOT the standard format — not backup-stable),
            // mirroring EpisodeKeys.build's blank-mainId contract.
            return "unknown|$segment"
        }
        return "$mainId|$segment"
    }

    /**
     * Builds the volume-aware `chapter_key` — `"{mainId}|{volume}|{padded}"`.
     * Written ONLY when a caller tracks volumes explicitly; the default
     * 2-part [build] covers the overwhelming case (chapter numbers are
     * globally unique within a manga on every mainstream source).
     */
    fun buildVolumed(mainId: String, volumeNumber: Int, chapterNumber: Float): String {
        val segment = formatChapterSegment(chapterNumber)
        val volume = volumeNumber.coerceAtLeast(1)
        if (mainId.isBlank()) {
            return "unknown|$volume|$segment"
        }
        return "$mainId|$volume|$segment"
    }

    /**
     * The chapter number this key carries — the LAST segment in both shapes.
     * Returns 0f for an unparseable key (never throws on stored data).
     */
    fun parseChapterNumber(chapterKey: String): Float {
        val parts = chapterKey.split('|')
        return parts.last().toFloatOrNull() ?: 0f
    }

    /**
     * The volume this key carries — the middle segment of the 3-part shape;
     * the 2-part shape reads as volume 1.
     */
    fun parseVolumeNumber(chapterKey: String): Int {
        val parts = chapterKey.split('|')
        return if (parts.size >= 3) parts[parts.size - 2].toIntOrNull() ?: 1 else 1
    }

    /**
     * The mainId of a stored key — everything before the volume segment
     * (3-part) or before the number (2-part). mainIds are UUIDs and never
     * carry a '|' themselves.
     */
    fun parseMainId(chapterKey: String): String {
        val parts = chapterKey.split('|')
        return when {
            parts.size >= 3 -> parts.dropLast(2).joinToString("|")
            parts.size == 2 -> parts.first()
            else -> chapterKey
        }
    }

    /**
     * The canonical chapter-number segment: integer part zero-padded to 5,
     * fractional part appended without trailing zeros. Negative/NaN inputs
     * clamp to 0 (an unnumbered chapter reads as chapter 0 honestly).
     */
    fun formatChapterSegment(chapterNumber: Float): String {
        val value = chapterNumber.takeIf { it.isFinite() && it > 0f } ?: 0f
        val whole = value.toInt()
        val fraction = value - whole
        val wholeSegment = String.format("%05d", whole)
        if (fraction <= 0.0001f) return wholeSegment
        // 4 decimal places, then trim trailing zeros: 12.5 -> "00012.5".
        val fracSegment = String.format("%.4f", fraction).removePrefix("0").trimEnd('0').trimEnd('.')
        return if (fracSegment.isBlank() || fracSegment == "0") wholeSegment else "$wholeSegment$fracSegment"
    }
}
