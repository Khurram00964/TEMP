package com.confused.anikuta.core.watchprogress

import kotlinx.coroutines.flow.Flow

/**
 * The reading-progress store (ROUND 209, Part E) — the manga twin of
 * [WatchProgressStore]. The reader writes through here (throttled);
 * the tracking bridge observes [observeAllHighestReadNumbers] exactly
 * like the watch bridge observes its twin.
 */
interface ReadProgressStore {

    /** One chapter's read state (null = never opened). */
    suspend fun get(chapterKey: String): ReadProgress?

    /** Persist a chapter's read state (the caller computes completion). */
    suspend fun save(chapterKey: String, mainId: String?, progress: ReadProgress)

    /** The highest read chapter number per manga (mainId → number) — the
     *  tracking bridge's input, debounced by the bridge. */
    fun observeAllHighestReadNumbers(): Flow<Map<String, Double>>
}

/** One chapter's reading state (the read_progress row). */
data class ReadProgress(
    val chapterKey: String,
    val mainId: String?,
    val chapterNumber: Double,
    val lastPage: Int,
    val pageCount: Int,
    val completed: Boolean,
    val lastReadAtMs: Long,
)
