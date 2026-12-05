package eu.kanade.tachiyomi.source.online

import eu.kanade.tachiyomi.network.GET
import eu.kanade.tachiyomi.network.NetworkHelper
import eu.kanade.tachiyomi.network.asObservableSuccess
import eu.kanade.tachiyomi.source.CatalogueSource
import eu.kanade.tachiyomi.source.model.FilterList
import eu.kanade.tachiyomi.source.model.MangasPage
import eu.kanade.tachiyomi.source.model.Page
import eu.kanade.tachiyomi.source.model.SChapter
import eu.kanade.tachiyomi.source.model.SManga
import okhttp3.Headers
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import uy.kohesive.injekt.injectLazy
import java.security.MessageDigest

/**
 * HttpSource — the base class most manga extensions subclass (ROUND 209,
 * Part A). The manga twin of `AnimeHttpSource`: exact upstream layout
 * (eu.kanade.tachiyomi.source.online.HttpSource, extensions-lib 1.4/1.6).
 *
 * The request/parse pairs mirror upstream: popular/search/latest are
 * abstract; mangaDetails/chapterList/pageList have upstream defaults
 * (`GET(baseUrl + url, headers)`); imageUrl/image requests resolve a page's
 * image lazily (only called when `Page.imageUrl == null`).
 *
 * **Binary-compat note (mirrors AnimeHttpSource):** `network` is resolved
 * lazily via Injekt — extensions compiled against the reference resolve the
 * same shared singleton. Do not give it a direct instance.
 *
 * Apache-2.0 notice: member layout follows Mihon's public API surface
 * (https://github.com/mihonapp/mihon, Apache License 2.0).
 */
@Suppress("unused")
abstract class HttpSource : CatalogueSource {

    /**
     * Network service. Resolved lazily via Injekt — the shared
     * [NetworkHelper] instance is registered at app startup.
     */
    protected val network: NetworkHelper by injectLazy()

    /**
     * Base url of the website without the trailing slash, like: http://mysite.com
     */
    abstract val baseUrl: String

    /**
     * Version id used to generate the source id. If the site completely
     * changes and urls are incompatible, increase this value to be
     * considered a new source.
     */
    open val versionId = 1

    /**
     * ID of the source. By default it uses a generated id using the first
     * 16 characters (64 bits) of the MD5 of the string
     * `"${name.lowercase()}/$lang/$versionId"`. Note: the sign bit is cleared.
     */
    override val id by lazy { generateId(name, lang, versionId) }

    /**
     * Headers used for requests.
     */
    val headers: Headers by lazy { headersBuilder().build() }

    /**
     * Default network client for doing requests.
     */
    open val client: OkHttpClient
        get() = network.client

    /**
     * Generates a unique ID for the source based on the provided [name],
     * [lang] and [versionId] — the exact upstream algorithm (existing
     * extensions' ids must stay stable across hosts).
     */
    protected fun generateId(name: String, lang: String, versionId: Int): Long {
        val key = "${name.lowercase()}/$lang/$versionId"
        val bytes = MessageDigest.getInstance("MD5").digest(key.toByteArray())
        return (0..7).map { bytes[it].toLong() and 0xff shl 8 * (7 - it) }.reduce(Long::or) and Long.MAX_VALUE
    }

    /**
     * Headers builder for requests. Implementations can override this for
     * custom headers.
     */
    protected open fun headersBuilder() = Headers.Builder().apply {
        add("User-Agent", network.defaultUserAgentProvider())
    }

    override fun toString() = "$name (${lang.uppercase()})"

    override fun fetchPopularManga(page: Int): rx.Observable<MangasPage> {
        return client.newCall(popularMangaRequest(page))
            .asObservableSuccess()
            .map { response ->
                popularMangaParse(response)
            }
    }

    /**
     * Returns the request for the popular manga given the page.
     */
    protected abstract fun popularMangaRequest(page: Int): Request

    /**
     * Parses the response from the site and returns a [MangasPage] object.
     */
    protected abstract fun popularMangaParse(response: Response): MangasPage

    @Deprecated(
        "Use the non-RxJava API instead",
        ReplaceWith("getSearchManga"),
    )
    override fun fetchSearchManga(page: Int, query: String, filters: FilterList): rx.Observable<MangasPage> {
        return rx.Observable.defer {
            try {
                client.newCall(searchMangaRequest(page, query, filters)).asObservableSuccess()
            } catch (e: NoClassDefFoundError) {
                // RxJava doesn't handle Errors, which tends to happen during
                // global searches if an old extension using non-existent
                // classes is still around.
                throw RuntimeException(e)
            }
        }
            .map { response ->
                searchMangaParse(response)
            }
    }

    /**
     * Returns the request for the search manga given the page, query and filters.
     */
    protected abstract fun searchMangaRequest(page: Int, query: String, filters: FilterList): Request

    /**
     * Parses the response from the site and returns a [MangasPage] object.
     */
    protected abstract fun searchMangaParse(response: Response): MangasPage

    @Deprecated(
        "Use the non-RxJava API instead",
        ReplaceWith("getLatestUpdates"),
    )
    override fun fetchLatestUpdates(page: Int): rx.Observable<MangasPage> {
        return client.newCall(latestUpdatesRequest(page))
            .asObservableSuccess()
            .map { response ->
                latestUpdatesParse(response)
            }
    }

    /**
     * Returns the request for the latest manga given the page.
     */
    protected abstract fun latestUpdatesRequest(page: Int): Request

    /**
     * Parses the response from the site and returns a [MangasPage] object.
     */
    protected abstract fun latestUpdatesParse(response: Response): MangasPage

    @Deprecated("Use the non-RxJava API instead", replaceWith = ReplaceWith("getMangaDetails"))
    override fun fetchMangaDetails(manga: SManga): rx.Observable<SManga> {
        return client.newCall(mangaDetailsRequest(manga))
            .asObservableSuccess()
            .map { response ->
                mangaDetailsParse(response).apply { initialized = true }
            }
    }

    /**
     * Returns the request for the details of a manga. Override only if the
     * url, headers or method need to change.
     */
    open fun mangaDetailsRequest(manga: SManga): Request {
        return GET(baseUrl + manga.url, headers)
    }

    /**
     * Parses the response from the site and returns the details of a manga.
     */
    protected abstract fun mangaDetailsParse(response: Response): SManga

    @Deprecated("Use the non-RxJava API instead", replaceWith = ReplaceWith("getChapterList"))
    override fun fetchChapterList(manga: SManga): rx.Observable<List<SChapter>> {
        return client.newCall(chapterListRequest(manga))
            .asObservableSuccess()
            .map { response ->
                chapterListParse(response)
            }
    }

    /**
     * Returns the request for updating the chapter list.
     */
    protected open fun chapterListRequest(manga: SManga): Request {
        return GET(baseUrl + manga.url, headers)
    }

    /**
     * Parses the response from the site and returns a list of chapters.
     */
    protected abstract fun chapterListParse(response: Response): List<SChapter>

    @Deprecated("Use the non-RxJava API instead", replaceWith = ReplaceWith("getPageList"))
    override fun fetchPageList(chapter: SChapter): rx.Observable<List<Page>> {
        return client.newCall(pageListRequest(chapter))
            .asObservableSuccess()
            .map { response ->
                pageListParse(response)
            }
    }

    /**
     * Returns the request for updating the page list.
     */
    protected open fun pageListRequest(chapter: SChapter): Request {
        return GET(chapter.url, headers)
    }

    /**
     * Parses the response from the site and returns a list of pages.
     */
    protected abstract fun pageListParse(response: Response): List<Page>

    /**
     * Returns the request for resolving a page's image URL. Only called
     * when `Page.imageUrl == null`.
     */
    protected open fun imageUrlRequest(page: Page): Request {
        return GET(page.url, headers)
    }

    /**
     * Parses the response from the site and returns the image URL.
     */
    protected open fun imageUrlParse(response: Response): String {
        throw IllegalStateException("Not used")
    }

    /**
     * Returns the request for fetching a page's image.
     */
    open fun imageRequest(page: Page): Request {
        return GET(page.imageUrl!!, headers)
    }

    /**
     * Returns the manga url for the given manga.
     */
    open fun getMangaUrl(manga: SManga): String = manga.url

    /**
     * Returns the chapter url for the given chapter.
     */
    open fun getChapterUrl(chapter: SChapter): String = chapter.url

    /**
     * Prepares a brand-new chapter (first seen by the app) - extensions can
     * override to pre-seed metadata.
     */
    open fun prepareNewChapter(chapter: SChapter, manga: SManga) {}

    override fun getFilterList() = FilterList()
}
