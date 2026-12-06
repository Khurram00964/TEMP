package com.confused.anikuta.feature.mangaread

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.confused.anikuta.core.common.Logger
import com.confused.anikuta.core.content.ContentResolver
import com.confused.anikuta.core.database.AnikutaDatabase
import com.confused.anikuta.core.providerapi.ImageExtensionProvider
import com.confused.anikuta.core.providerapi.SourceChapter
import com.confused.anikuta.core.providerapi.SourcePage
import com.confused.anikuta.core.watchprogress.MangaKeys
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The manga reader ViewModel (ROUND 209, Part E).
 *
 * Loads the chapter's pages through the [ImageExtensionProvider] facade,
 * tracks the current page (throttled writes to `read_progress`, the 10s
 * player-save precedent), stamps completion on the last page, accumulates
 * the reading session for the profile (`read_session`), and preloads the
 * next chapter's first pages.
 *
 * CORE_RULES §20: logged with tag "Anikuta:Feature:MangaRead".
 */
class MangaReaderViewModel(
    private val provider: ImageExtensionProvider,
    private val database: AnikutaDatabase,
    // ROUND 211: mints/adopts the real main_entry identity (the same mint
    // the details page uses) so read progress keys on the library UUID.
    private val contentResolver: ContentResolver,
) : ViewModel() {

    companion object {
        private const val TAG = "Anikuta:Feature:MangaRead"
        private const val SAVE_THROTTLE_MS = 2_000L
    }

    sealed interface UiState {
        data object Loading : UiState
        data class Ready(
            val pages: List<SourcePage>,
            val currentPage: Int,
            val chapterName: String,
            val isCompleted: Boolean,
        ) : UiState

        data class Failed(val message: String) : UiState
    }

    private val _state = MutableStateFlow<UiState>(UiState.Loading)
    val state: StateFlow<UiState> = _state.asStateFlow()

    /** The reader's chosen mode: "pager" (LTR), "pagerRtl", "vertical" (webtoon). */
    private val _mode = MutableStateFlow("pager")
    val mode: StateFlow<String> = _mode.asStateFlow()

    fun setMode(mode: String) {
        _mode.value = when (mode) {
            "vertical", "pagerRtl" -> mode
            else -> "pager"
        }
    }

    private var loadedKey: MangaReaderKey? = null
    private var saveJob: Job? = null
    private var chapterKey: String? = null
    private var mainId: String? = null
    private var sessionStartedAt: Long = 0L
    private var sessionChapterKey: String? = null
    private var pendingPage: Int = 0
    private var readCount: Long = 0
    private var firstReadAt: Long? = null
    private var wasCompleted: Boolean = false

    fun load(key: MangaReaderKey) {
        if (loadedKey == key && _state.value is UiState.Ready) return
        loadedKey = key
        _state.value = UiState.Loading
        viewModelScope.launch {
            try {
                val source = provider.observeInstalledSources().first()
                    .firstOrNull { it.sourceId.toLongOrNull() == key.sourceId }
                    ?: run {
                        _state.value = UiState.Failed("This manga source is no longer available.")
                        return@launch
                    }
                val chapter = SourceChapter(
                    contentKey = "${source.key}:${key.mangaUrl}",
                    externalId = key.chapterUrl,
                    number = key.chapterNumber.toDouble(),
                    name = key.chapterName ?: "",
                    url = key.chapterUrl,
                )
                val pages = provider.fetchPageList(chapter).first()
                if (pages.isEmpty()) {
                    _state.value = UiState.Failed("This chapter has no readable pages.")
                    return@launch
                }
                // ROUND 211: mint/adopt the real main_entry identity (the
                // key's mainId wins — details/library taps); the legacy
                // source-key composition survives as the fallback.
                mainId = key.mainId ?: withContext(Dispatchers.IO) {
                    runCatching {
                        contentResolver.resolveOrCreateForManga(
                            extensionId = key.sourceId,
                            mangaUrl = key.mangaUrl,
                            title = key.title ?: "",
                            thumbnailUrl = null,
                        )
                    }.getOrElse { e ->
                        Logger.w(TAG, e) { "Manga identity mint failed — falling back to the source key: ${e.message}" }
                        "mihon:${source.sourceId}:${key.mangaUrl}"
                    }
                }
                chapterKey = MangaKeys.build(mainId!!, key.chapterNumber)
                sessionChapterKey = chapterKey
                sessionStartedAt = System.currentTimeMillis()
                // Resume: the stored page (or the key's startPage, whichever
                // is further along — the key wins on a fresh tap).
                val stored = withContext(Dispatchers.IO) {
                    database.mangaQueries.getReadProgress(chapterKey!!).executeAsOneOrNull()
                }
                readCount = stored?.read_count ?: 0L
                firstReadAt = stored?.first_read_at
                wasCompleted = (stored?.completed ?: 0L) == 1L
                val start = maxOf(key.startPage, (stored?.last_page ?: 0L).toInt())
                    .coerceIn(0, pages.lastIndex)
                pendingPage = start
                _state.value = UiState.Ready(
                    pages = pages,
                    currentPage = start,
                    chapterName = key.chapterName ?: "",
                    isCompleted = wasCompleted,
                )
                saveProgress(start, pages.size, force = true)
                Logger.i(TAG) { "Reader ready: ${pages.size} pages, start=$start (stored page=${stored?.last_page})" }
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                Logger.e(TAG, e) { "Reader load failed: ${e.message}" }
                _state.value = UiState.Failed("Couldn't open this chapter. ${e.message ?: ""}")
            }
        }
    }

    /** Called on every page change (the pager/webtoon trackers). */
    fun onPageChanged(page: Int) {
        pendingPage = page
        val ready = _state.value as? UiState.Ready ?: return
        if (ready.currentPage == page) return
        _state.value = ready.copy(
            currentPage = page,
            isCompleted = ready.isCompleted || page >= ready.pages.lastIndex,
        )
        saveJob?.cancel()
        saveJob = viewModelScope.launch {
            delay(SAVE_THROTTLE_MS)
            saveProgress(page, ready.pages.size, force = false)
        }
    }

    fun onDispose() {
        saveJob?.cancel()
        val ready = _state.value as? UiState.Ready ?: return
        saveProgress(pendingPage, ready.pages.size, force = true)
        recordSession()
    }

    private fun saveProgress(page: Int, pageCount: Int, force: Boolean) {
        val key = chapterKey ?: return
        val mid = mainId ?: return
        val now = System.currentTimeMillis()
        val isLast = page >= pageCount - 1
        val completed = isLast || wasCompleted
        if (completed && !wasCompleted) {
            readCount += 1
        }
        if (firstReadAt == null) firstReadAt = now
        val completedAt = if (completed) {
            if (wasCompleted) now else now
        } else {
            null
        }
        wasCompleted = completed
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                database.mangaQueries.upsertReadProgress(
                    chapter_key = key,
                    main_id = mid,
                    chapter_number = MangaKeys.parseChapterNumber(key).toDouble(),
                    last_page = page.toLong(),
                    page_count = pageCount.toLong(),
                    completed = if (completed) 1L else 0L,
                    completed_at = completedAt,
                    last_read_at = now,
                    read_count = readCount,
                    first_read_at = firstReadAt,
                )
            }.onFailure { e ->
                Logger.w(TAG, e) { "Read-progress save failed (non-fatal): ${e.message}" }
            }
        }
        if (force) Logger.d(TAG) { "saveProgress page=$page/$pageCount completed=$completed" }
    }

    private fun recordSession() {
        val key = sessionChapterKey ?: return
        val mid = mainId ?: return
        val now = System.currentTimeMillis()
        val duration = now - sessionStartedAt
        if (duration < 1_000L) return
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                database.mangaQueries.insertReadSession(
                    main_id = mid,
                    chapter_key = key,
                    started_at = sessionStartedAt,
                    ended_at = now,
                    read_ms = duration,
                )
            }.onFailure { e ->
                Logger.w(TAG, e) { "Read-session record failed (non-fatal): ${e.message}" }
            }
        }
    }
}
