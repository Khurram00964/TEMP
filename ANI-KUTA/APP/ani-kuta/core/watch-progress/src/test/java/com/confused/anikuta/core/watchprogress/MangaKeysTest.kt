package com.confused.anikuta.core.watchprogress

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * ROUND 209 (Part A): the MangaKeys lock tests — the chapter-key format is a
 * storage contract (stored keys must keep resolving), so the segment rules
 * are pinned here exactly like EpisodeKeys' consumers rely on.
 */
class MangaKeysTest {

    @Test
    fun `integral chapters pad to five digits`() {
        assertEquals("main-1|00012", MangaKeys.build("main-1", 12f))
        assertEquals("main-1|00001", MangaKeys.build("main-1", 1f))
        assertEquals("main-1|00123", MangaKeys.build("main-1", 123f))
    }

    @Test
    fun `fractional chapters carry the fraction without trailing zeros`() {
        assertEquals("main-1|00012.5", MangaKeys.build("main-1", 12.5f))
        assertEquals("main-1|00012.25", MangaKeys.build("main-1", 12.25f))
        assertEquals("main-1|00000.5", MangaKeys.build("main-1", 0.5f))
    }

    @Test
    fun `build and parse round-trip`() {
        val cases = listOf(0f, 0.5f, 1f, 12f, 12.5f, 12.25f, 123.75f, 1000f)
        for (n in cases) {
            val key = MangaKeys.build("main-1", n)
            assertEquals(0.001f, MangaKeys.parseChapterNumber(key))
            assertEquals("main-1", MangaKeys.parseMainId(key))
            assertEquals(1, MangaKeys.parseVolumeNumber(key))
        }
    }

    @Test
    fun `volumed keys parse all three segments`() {
        val key = MangaKeys.buildVolumed("main-1", 3, 7.5f)
        assertEquals("main-1|3|00007.5", key)
        assertEquals(7.5f, MangaKeys.parseChapterNumber(key), 0.0f)
        assertEquals(3, MangaKeys.parseVolumeNumber(key))
        assertEquals("main-1", MangaKeys.parseMainId(key))
    }

    @Test
    fun `segment formatting clamps nonsense to zero`() {
        assertEquals("00000", MangaKeys.formatChapterSegment(-3f))
        assertEquals("00000", MangaKeys.formatChapterSegment(Float.NaN))
        assertEquals("00000", MangaKeys.formatChapterSegment(0f))
    }

    @Test
    fun `blank mainId falls back to the unknown prefix`() {
        assertEquals("unknown|00012", MangaKeys.build("", 12f))
        assertEquals("unknown|2|00012", MangaKeys.buildVolumed("", 2, 12f))
    }
}
