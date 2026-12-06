package com.confused.anikuta.data.mihon.provider

import com.confused.anikuta.core.common.ContentType
import com.confused.anikuta.core.common.Logger
import com.confused.anikuta.core.providerapi.ImageExtensionProvider
import com.confused.anikuta.core.providerapi.Source
import com.confused.anikuta.core.providerapi.SourceChapter
import com.confused.anikuta.core.providerapi.SourceContent
import com.confused.anikuta.core.providerapi.SourceContentDetails
import com.confused.anikuta.core.providerapi.SourcePage
import com.confused.anikuta.data.mihon.manager.MihonExtensionManager
import eu.kanade.tachiyomi.source.CatalogueSource
import eu.kanade.tachiyomi.source.model.FilterList
import eu.kanade.tachiyomi.source.model.Page
import eu.kanade.tachiyomi.source.model.SChapter
import eu.kanade.tachiyomi.source.model.SManga
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map

/**
 * The Mihon implementation of [ImageExtensionProvider] (ROUND 209, Part C) —
 * the app-owned facade over the Mihon manga ecosystem, the twin of
 * `AniyomiExtensionProvider`. Feature code (browse/details/reader) depends on
 * THIS contract; the Mihon ABI types never cross the boundary.
 *
 * Bridges: sources (from the manager's registry), browse/search (via
 * [CatalogueSource]), details (SManga → SourceContentDetails), chapter lists
 * (SChapter → SourceChapter), page lists (Page → SourcePage, imageUrl
 * resolved lazily through the source's imageUrl pair when the extension
 * left it null).
 *
 * CORE_RULES §20: logged with tag "Anikuta:Data:Mihon:Provider".
 */
class MihonExtensionProvider(
    private val manager: MihonExtensionManager,
) : ImageExtensionProvider {

    companion object {
        private const val TAG = "Anikuta:Data:Mihon:Provider"
    }

    override val ecosystemId: String = "mihon"
    override val displayName: String = "Mihon manga extensions"
    override val supportedContentTypes: Set<ContentType> = setOf(ContentType.IMAGE)

    // ── Guests registry for open chapters/pages (process-singleton scope) ──
    // The facade's chapter/page data classes carry no live ABI objects, so
    // the provider caches the last fetched chapter/page ABI instances keyed
    // by their facade identity - fetchPageList(chapter) resolves the live
    // SChapter from here. Bounded by replace-on-fetch (details pages fetch
    // chapters once per open; the cache never grows beyond the open title).
    @Volatile
    private var cachedChapters: Map<String, Pair<Source, SChapter>> = emptyMap()

    @Volatile
    private var cachedPages: Map<String, Page> = emptyMap()

    override fun observeInstalledSources(): Flow<List<Source>> =
        manager.sources.map { registry ->
            // ROUND 212: carry the parent extension's icon (the source
            // picker's cover images — the v1.1.137 report: rows were bare
            // text). Joined from the manager's installed list by source id.
            val iconBySourceId = manager.installedExtensions.value
                .filter { it.isEnabled }
                .flatMap { ext -> ext.sources.map { it.id to ext.icon } }
                .filter { it.second != null }
                .toMap()
            registry.values.map { source ->
                Source(
                    ecosystemId = ecosystemId,
                    sourceId = source.id.toString(),
                    name = source.name,
                    lang = source.lang,
                    isNsfw = false,
                ).apply { icon = iconBySourceId[source.id] }
            }.sortedBy { it.name.lowercase() }
        }

    override fun fetchContentList(source: Source, page: Int, query: String?): Flow<List<SourceContent>> = flow {
        val catalogue = manager.getSource(source.sourceId.toLongOrNull() ?: return@flow)
            as? CatalogueSource ?: return@flow
        val result = if (query.isNullOrBlank()) {
            // ROUND 212: popular first; a source whose popular feed is
            // unsupported/empty falls back to its latest feed (the
            // v1.1.137 shelves showed "couldn't load" for every source —
            // many Mihon sources throw on getPopularManga).
            val popular = runCatching { catalogue.getPopularManga(page) }
                .onFailure { e ->
                    Logger.w(TAG, e) { "Popular feed failed for ${source.name} — trying latest (${e.message})" }
                }
                .getOrNull()
            if (popular != null && popular.mangas.isNotEmpty()) {
                popular
            } else {
                runCatching { catalogue.getLatestUpdates(page) }
                    .onFailure { e ->
                        Logger.w(TAG, e) { "Latest feed also failed for ${source.name} (${e.message})" }
                    }
                    .getOrElse { popular ?: eu.kanade.tachiyomi.source.model.MangasPage(emptyList(), false) }
            }
        } else {
            catalogue.getSearchManga(page, query, FilterList())
        }
        emit(result.mangas.map { manga ->
            SourceContent(
                sourceKey = source.key,
                externalId = manga.url,
                title = manga.title,
                thumbnailUrl = manga.thumbnail_url,
                url = manga.url,
            )
        })
    }

    override fun fetchContentDetails(content: SourceContent): Flow<SourceContentDetails> = flow {
        val source = manager.getSource(content.sourceKey.substringAfterLast(":").toLongOrNull() ?: return@flow)
            ?: return@flow
        val manga = SManga.create().apply {
            url = content.url ?: content.externalId
            title = content.title
            thumbnail_url = content.thumbnailUrl
        }
        val details = source.getMangaDetails(manga)
        emit(
            SourceContentDetails(
                sourceKey = content.sourceKey,
                externalId = content.externalId,
                title = details.title,
                description = details.description,
                genres = details.getGenres(),
                status = statusLabel(details.status),
                thumbnailUrl = details.thumbnail_url,
                author = details.author,
                artist = details.artist,
            )
        )
    }

    override fun fetchChapterList(content: SourceContent): Flow<List<SourceChapter>> = flow {
        val source = manager.getSource(content.sourceKey.substringAfterLast(":").toLongOrNull() ?: return@flow)
            ?: return@flow
        val manga = SManga.create().apply {
            url = content.url ?: content.externalId
            title = content.title
            thumbnail_url = content.thumbnailUrl
        }
        val chapters = source.getChapterList(manga)
        val sourceRef = Source(ecosystemId, source.id.toString(), source.name, source.lang)
        val pairs = chapters.map { chapter ->
            val facade = chapter.toFacade(sourceRef, content)
            facade.first to (sourceRef to chapter)
        }
        cachedChapters = pairs.associate { it.first.contentKey to it.second }
        emit(pairs.map { it.first })
    }

    override fun fetchPageList(chapter: SourceChapter): Flow<List<SourcePage>> = flow {
        val (sourceRef, live) = cachedChapters[chapterKeyOf(chapter)] ?: return@flow
        val liveSource = manager.getSource(sourceRef.sourceId.toLongOrNull() ?: return@flow) ?: return@flow
        val pages = liveSource.getPageList(live)
        val resolved = pages.mapIndexed { index, page ->
            // Lazy resolution (upstream's contract): only pages the extension
            // left without an imageUrl pay the extra resolve request.
            val imageUrl = page.imageUrl ?: fetchImageUrl(liveSource, page)
            SourcePage(
                index = index,
                url = page.url,
                imageUrl = imageUrl,
            )
        }
        cachedPages = resolved.associateBy { "${chapterKeyOf(chapter)}#$it.index" }
            .mapValues { (_, sp) -> Page(sp.index, sp.url, sp.imageUrl) }
        emit(resolved)
        // Warm the next chapter's first pages is the reader's job (Part E).
        Logger.d(TAG) { "fetchPageList ${chapter.name}: ${resolved.size} pages" }
    }

    // ── Mapping helpers ─────────────────────────────────────────────────────

    private fun SChapter.toFacade(
        source: Source,
        content: SourceContent,
    ): Pair<SourceChapter, SChapter> {
        val facade = SourceChapter(
            contentKey = content.contentKey,
            externalId = url,
            number = chapter_number.toDouble(),
            name = name,
            url = url,
            dateUpload = date_upload.takeIf { it > 0L },
        )
        return facade to this
    }

    private fun chapterKeyOf(chapter: SourceChapter): String =
        "${chapter.contentKey}|${chapter.url ?: chapter.externalId}"

    private fun statusLabel(status: Int): String = when (status) {
        SManga.ONGOING -> "ongoing"
        SManga.COMPLETED -> "completed"
        SManga.LICENSED -> "licensed"
        SManga.PUBLISHING_FINISHED -> "finished"
        SManga.CANCELLED -> "cancelled"
        SManga.ON_HIATUS -> "hiatus"
        else -> "unknown"
    }

    private suspend fun fetchImageUrl(
        source: eu.kanade.tachiyomi.source.Source,
        page: Page,
    ): String {
        val http = source as? eu.kanade.tachiyomi.source.online.HttpSource ?: return page.url
        return runCatching {
            val request = http.imageUrlRequest(page)
            http.client.newCall(request).execute().use { response ->
                http.imageUrlParse(response)
            }
        }.getOrElse { e ->
            Logger.w(TAG, e) { "imageUrl resolution failed for ${page.url.take(60)} — the page URL is used as-is" }
            page.url
        }
    }
}
