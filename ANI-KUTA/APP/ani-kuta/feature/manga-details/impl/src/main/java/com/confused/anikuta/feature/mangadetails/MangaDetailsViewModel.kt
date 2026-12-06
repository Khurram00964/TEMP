package com.confused.anikuta.feature.mangadetails

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.confused.anikuta.core.common.Logger
import com.confused.anikuta.core.database.AnikutaDatabase
import com.confused.anikuta.core.download.ChapterDownloader
import com.confused.anikuta.core.download.DownloadManager
import com.confused.anikuta.core.providerapi.ImageExtensionProvider
import com.confused.anikuta.core.providerapi.Source
import com.confused.anikuta.core.providerapi.SourceChapter
import com.confused.anikuta.core.providerapi.SourceContent
import com.confused.anikuta.core.providerapi.SourceContentDetails
import com.confused.anikuta.core.watchprogress.MangaKeys
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The manga details ViewModel (ROUND 209, Part D).
 *
 * Loads through the [ImageExtensionProvider] facade (never Mihon types):
 * details → chapter list (cached into `data_cache_chapter`, the
 * data_cache_episode twin) → read state joined from `read_progress`.
 *
 * CORE_RULES §20: logged with tag "Anikuta:Feature:MangaDetails".
 */
class MangaDetailsViewModel(
    private val provider: ImageExtensionProvider,
    private val database: AnikutaDatabase,
    private val downloadManager: DownloadManager,
) : ViewModel() {

    companion object {
        private const val TAG = "Anikuta:Feature:MangaDetails"
    }

    sealed interface UiState {
        data object Loading : UiState
        data class Loaded(
            val details: SourceContentDetails,
            val chapters: List<ChapterUi>,
            val sourceName: String?,
        ) : UiState

        data class Failed(val message: String) : UiState
    }

    /** One chapter row: the facade chapter + its read state. */
    data class ChapterUi(
        val chapter: SourceChapter,
        val isRead: Boolean,
        val lastPage: Int,
        val pageCount: Int,
    )

    private val _state = MutableStateFlow<UiState>(UiState.Loading)
    val state: StateFlow<UiState> = _state.asStateFlow()

    private var loadedKey: MangaDetailsKey? = null
    private var loadedMainId: String? = null
    private var loadedSource: Source? = null

    /** chapterUrl -> "downloading" | "downloaded" (the row control's state). */
    private val _chapterDownloads = MutableStateFlow<Map<String, String>>(emptyMap())
    val chapterDownloads: StateFlow<Map<String, String>> = _chapterDownloads.asStateFlow()

    fun load(key: MangaDetailsKey) {
        if (loadedKey == key && _state.value is UiState.Loaded) return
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
                val content = SourceContent(
                    sourceKey = source.key,
                    externalId = key.mangaUrl,
                    title = key.title ?: "",
                    thumbnailUrl = key.thumbnailUrl,
                    url = key.mangaUrl,
                )
                val details = provider.fetchContentDetails(content).first()
                val chapters = provider.fetchChapterList(content).first()
                val mainId = key.mainId ?: resolveMainId(source, key.mangaUrl)
                loadedMainId = mainId
                cacheChapters(mainId, chapters)
                refreshChapterDownloads(mainId, chapters)
                loadedSource = source
                val uiChapters = withContext(Dispatchers.IO) {
                    chapters.map { chapter ->
                        val read = if (mainId != null) {
                            database.mangaQueries.getReadProgress(
                                MangaKeys.build(mainId, chapter.number.toFloat())
                            ).executeAsOneOrNull()
                        } else {
                            null
                        }
                        ChapterUi(
                            chapter = chapter,
                            isRead = (read?.completed ?: 0L) == 1L,
                            lastPage = (read?.last_page ?: 0L).toInt(),
                            pageCount = (read?.page_count ?: 0L).toInt(),
                        )
                    }
                }
                _state.value = UiState.Loaded(
                    details = details,
                    chapters = uiChapters.reversed(),
                    sourceName = source.name,
                )
                Logger.i(TAG) { "Loaded manga '${details.title}' (${uiChapters.size} chapters)" }
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                Logger.e(TAG, e) { "Manga details load failed: ${e.message}" }
                _state.value = UiState.Failed("Couldn't load this manga. ${e.message ?: ""}")
            }
        }
    }

    /**
     * The library identity for a manga opened from a source (the anime
     * contents' stance): the first read/write mints it via the content
     * resolver when the reader/downloads land (Parts E/F). Until then the
     * read state keys on the source identity so progress still lands
     * honestly per source.
     */
    private fun resolveMainId(source: Source, mangaUrl: String): String =
        "mihon:${source.sourceId}:$mangaUrl"

    /** Refreshes the per-chapter download map (downloaded chapters only). */
    private fun refreshChapterDownloads(mainId: String, chapters: List<SourceChapter>) {
        val map = chapters.associate { chapter ->
            val key = MangaKeys.build(mainId, chapter.number.toFloat())
            val url = chapter.url ?: chapter.externalId
            url to if (downloadManager.isChapterDownloaded(mainId, key)) "downloaded" else "idle"
        }
        _chapterDownloads.value = map
    }

    /**
     * ROUND 209 (Part F): enqueues ONE chapter download. The pages are
     * resolved HERE (through the facade) so the job carries the page list +
     * plain per-page requests (the facade's fetchPageList already resolved
     * each page's imageUrl — the source's imageUrl pair ran when it was
     * null). The engine (ChapterDownloader) streams them into the CBZ/
     * folder under `images/<Title>/chapters/`.
     */
    fun downloadChapter(chapter: SourceChapter) {
        val mainId = loadedMainId ?: return
        val source = loadedSource ?: return
        val details = (_state.value as? UiState.Loaded)?.details ?: return
        val chapterKey = MangaKeys.build(mainId, chapter.number.toFloat())
        if (downloadManager.isChapterDownloaded(mainId, chapterKey)) return
        val url = chapter.url ?: chapter.externalId
        _chapterDownloads.value = _chapterDownloads.value + (url to "downloading")
        viewModelScope.launch {
            try {
                val pages = provider.fetchPageList(chapter).first()
                if (pages.isEmpty()) {
                    _chapterDownloads.value = _chapterDownloads.value + (url to "error")
                    return@launch
                }
                val job = ChapterDownloader.ChapterJob(
                    taskId = 0L,
                    mainId = mainId,
                    title = details.title,
                    chapterKey = chapterKey,
                    chapterNumber = chapter.number.toFloat(),
                    chapterName = chapter.name,
                    chapterUrl = url,
                    pages = pages,
                    pageRequests = pages.associate { page ->
                        page.index to okhttp3.Request.Builder()
                            .url(page.imageUrl ?: page.url)
                            .build()
                    },
                    saveAsCbz = true,
                    coverUrl = details.thumbnailUrl,
                    description = details.description,
                    sourceId = source.sourceId.toLongOrNull() ?: 0L,
                    contentId = mainId,
                )
                downloadManager.enqueueChapterDownload(job)
                _chapterDownloads.value = _chapterDownloads.value + (url to "downloaded")
                Logger.i(TAG) { "Chapter download finished: ${chapter.name}" }
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                Logger.e(TAG, e) { "Chapter download failed: ${e.message}" }
                _chapterDownloads.value = _chapterDownloads.value + (url to "error")
            }
        }
    }

    private suspend fun cacheChapters(mainId: String, chapters: List<SourceChapter>) {
        withContext(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            runCatching {
                database.mangaQueries.clearChapterCache(mainId)
                chapters.forEach { chapter ->
                    database.mangaQueries.upsertChapterCache(
                        main_id = mainId,
                        chapter_url = chapter.url ?: chapter.externalId,
                        chapter_number = chapter.number,
                        name = chapter.name,
                        scanlator = null,
                        date_upload = chapter.dateUpload ?: 0L,
                        fetched_at = now,
                    )
                }
            }.onFailure { e ->
                Logger.w(TAG, e) { "Chapter cache write failed (non-fatal): ${e.message}" }
            }
        }
    }
}
