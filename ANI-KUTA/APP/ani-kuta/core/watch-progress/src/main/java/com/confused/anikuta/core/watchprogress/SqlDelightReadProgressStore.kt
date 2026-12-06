package com.confused.anikuta.core.watchprogress

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import app.cash.sqldelight.coroutines.mapToOneOrNull
import com.confused.anikuta.core.common.Logger
import com.confused.anikuta.core.database.AnikutaDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * SQLDelight-backed [ReadProgressStore] (ROUND 209, Part E) — the manga twin
 * of `SqlDelightWatchProgressStore`, with the SAME writer discipline (M-13):
 * a [saveMutex] serializes the read-modify-write, and the upsert runs
 * inside a transaction. `read_count` increments only on the
 * not-completed → completed transition (the first completion), so a
 * re-save of a finished chapter never double-counts.
 *
 * CORE_RULES §20: logged with tag "Anikuta:Core:ReadProgress".
 */
class SqlDelightReadProgressStore(
    private val database: AnikutaDatabase,
) : ReadProgressStore {

    companion object {
        private const val TAG = "Anikuta:Core:ReadProgress"
    }

    private val saveMutex = Mutex()

    override suspend fun get(chapterKey: String): ReadProgress? = withContext(Dispatchers.IO) {
        database.mangaQueries.getReadProgress(chapterKey).executeAsOneOrNull()?.toReadProgress()
    }

    override suspend fun save(chapterKey: String, mainId: String?, progress: ReadProgress) {
        saveMutex.withLock {
            withContext(Dispatchers.IO) {
                val now = System.currentTimeMillis()
                database.transaction {
                    val existing = database.mangaQueries.getReadProgress(chapterKey).executeAsOneOrNull()
                    val wasCompleted = (existing?.completed ?: 0L) == 1L
                    val justCompleted = progress.completed && !wasCompleted
                    val readCount = (existing?.read_count ?: 0L) + if (justCompleted) 1L else 0L
                    val firstReadAt = existing?.first_read_at ?: now
                    database.mangaQueries.upsertReadProgress(
                        chapter_key = chapterKey,
                        main_id = mainId ?: existing?.main_id,
                        chapter_number = progress.chapterNumber,
                        last_page = progress.lastPage.toLong(),
                        page_count = progress.pageCount.toLong(),
                        completed = if (progress.completed) 1L else 0L,
                        completed_at = if (progress.completed) {
                            existing?.completed_at ?: now
                        } else {
                            null
                        },
                        last_read_at = now,
                        read_count = readCount,
                        first_read_at = firstReadAt,
                    )
                    if (justCompleted) {
                        Logger.i(TAG) {
                            "Chapter completed: $chapterKey (readCount=$readCount)"
                        }
                    }
                }
            }
        }
    }

    override fun observeAllHighestReadNumbers(): Flow<Map<String, Double>> {
        return database.mangaQueries.getAllHighestReadNumbers()
            .asFlow()
            .mapToList(Dispatchers.IO)
            .map { rows ->
                rows.mapNotNull { row ->
                    val mid = row.main_id ?: return@mapNotNull null
                    mid to (row.highest ?: 0.0)
                }.toMap()
            }
    }

    private fun com.confused.anikuta.core.database.Read_progress.toReadProgress(): ReadProgress =
        ReadProgress(
            chapterKey = chapter_key,
            mainId = main_id,
            chapterNumber = chapter_number,
            lastPage = last_page.toInt(),
            pageCount = page_count.toInt(),
            completed = completed == 1L,
            lastReadAtMs = last_read_at,
        )
}
