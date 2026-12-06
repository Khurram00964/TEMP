package com.confused.anikuta.core.download

import android.content.Context
import androidx.documentfile.provider.DocumentFile
import com.confused.anikuta.core.common.Logger
import com.confused.anikuta.core.database.AnikutaDatabase
import com.confused.anikuta.core.providerapi.SourcePage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * The chapter downloader (ROUND 209, Part F).
 *
 * Fetches a chapter's pages (each through the source's `imageRequest`
 * contract — the caller resolves the live extension source and the
 * per-page requests), streams them into a temp folder, then publishes:
 * - **CBZ** (default): `<root>/images/<Title>/chapters/<Title> - C00001.cbz`
 *   (zip of `001.<ext>…` + `ComicInfo.xml`), deleted temp folder after.
 * - **Loose pages**: `<root>/images/<Title>/chapters/<Title> - C00001/001.<ext>…`
 *
 * Publishes the canonical identity files alongside: `.data.json` (the
 * content record + the chapter entry — videoUri carries the CBZ/folder
 * URI so the scanner + the reader agree), `.cover.jpg`, `.nomedia`.
 * The `manga_download_queue` row tracks the task (QUEUED → DOWNLOADING →
 * COMPLETED/ERROR) with byte progress.
 *
 * Resume: pages already in the temp folder are kept (per-page `.tmp`
 * files finalize to their final name — a re-run skips finished pages).
 *
 * CORE_RULES §20: logged with tag "Anikuta:Core:Download:Chapter".
 */
class ChapterDownloader(
    private val context: Context,
    private val client: OkHttpClient,
    private val database: AnikutaDatabase,
    private val storage: DownloadStorageProvider,
) {

    companion object {
        private const val TAG = "Anikuta:Core:Download:Chapter"
        private const val MAX_PAGE_RETRIES = 3
        private const val PAGE_CONCURRENCY = 4
        private val IMAGE_EXTENSIONS = mapOf(
            "image/jpeg" to "jpg",
            "image/png" to "png",
            "image/webp" to "webp",
            "image/gif" to "gif",
            "image/avif" to "avif",
        )
    }

    /** One chapter download job (the queue row's payload, resolved). */
    data class ChapterJob(
        val taskId: Long,
        val mainId: String,
        val title: String,
        val chapterKey: String,
        val chapterNumber: Float,
        val chapterName: String,
        val chapterUrl: String,
        val pages: List<SourcePage>,
        val pageRequests: Map<Int, Request>,
        val saveAsCbz: Boolean = true,
        val coverUrl: String? = null,
        val description: String? = null,
        val sourceId: Long = 0L,
        val contentId: String = "",
    )

    /**
     * Runs one chapter download end-to-end. Updates the queue row's status
     * + progress; publishes into the SAF tree. Returns true on completion.
     */
    suspend fun download(job: ChapterJob): Boolean = withContext(Dispatchers.IO) {
        setStatus(job.taskId, "DOWNLOADING", 0, 0, null)
        val scratch = File(context.cacheDir, "chapter-dl-${job.taskId}").apply { mkdirs() }
        try {
            val pageFiles = fetchPages(job, scratch)
            if (pageFiles == null) {
                setStatus(job.taskId, "ERROR", 0, 0, "Page fetch failed — see logcat (tag $TAG)")
                return@withContext false
            }
            publish(job, pageFiles)
            setStatus(job.taskId, "COMPLETED", pageFiles.sumOf { it.length() }, pageFiles.sumOf { it.length() }, null)
            Logger.i(TAG) { "Chapter ${job.chapterNumber} downloaded (${pageFiles.size} pages, cbz=${job.saveAsCbz})" }
            true
        } catch (e: CancellationException) {
            setStatus(job.taskId, "PAUSED", 0, 0, "Cancelled")
            throw e
        } catch (e: Exception) {
            Logger.e(TAG, e) { "Chapter download failed: ${e.message}" }
            setStatus(job.taskId, "ERROR", 0, 0, e.message)
            false
        } finally {
            scratch.deleteRecursively()
        }
    }

    /** Fetches every page into [scratch] (resuming finished pages). */
    private suspend fun fetchPages(job: ChapterJob, scratch: File): List<File>? {
        val permits = Semaphore(PAGE_CONCURRENCY)
        val total = job.pages.size
        var doneBytes = 0L
        var doneCount = 0
        val results = mutableListOf<Pair<Int, File>>()
        val lock = Any()
        val failed = java.util.concurrent.atomic.AtomicBoolean(false)

        coroutineScope {
            job.pages.mapIndexed { index: Int, page: SourcePage ->
                async {
                    permits.withPermit {
                        if (failed.get()) return@withPermit
                        val file = fetchPageWithRetry(job, page, scratch) { bytes ->
                            synchronized(lock) {
                                doneBytes += bytes
                            }
                        }
                        if (file == null) {
                            failed.set(true)
                            return@withPermit
                        }
                        synchronized(lock) {
                            results += index to file
                            doneCount++
                        }
                        val pct = if (total > 0) doneBytes else 0L
                        setStatus(job.taskId, "DOWNLOADING", pct, 0, null)
                    }
                }
            }.forEach { it.await() }
        }
        if (failed.get()) return null
        return results.sortedBy { it.first }.map { it.second }
    }

    private suspend fun fetchPageWithRetry(
        job: ChapterJob,
        page: SourcePage,
        scratch: File,
        onBytes: (Long) -> Unit,
    ): File? {
        val base = "%03d".format(page.index + 1)
        // Resume: a finished page of any known extension is kept.
        IMAGE_EXTENSIONS.values.firstNotNullOfOrNull { ext ->
            File(scratch, "$base.$ext").takeIf { it.exists() && it.length() > 0L }
        }?.let { existing ->
            onBytes(existing.length())
            return existing
        }
        val tmp = File(scratch, "$base.tmp")
        repeat(MAX_PAGE_RETRIES) { attempt ->
            try {
                val request = job.pageRequests[page.index]
                    ?: Request.Builder().url(page.imageUrl ?: page.url).build()
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        Logger.w(TAG) { "Page ${page.index} HTTP ${response.code} (attempt ${attempt + 1})" }
                        return@repeat
                    }
                    val body = response.body ?: return@repeat
                    val ext = IMAGE_EXTENSIONS[body.contentType()?.toString()?.substringBefore(";")?.trim()]
                        ?: extFromUrl(page.imageUrl ?: page.url)
                        ?: "jpg"
                    val dest = File(scratch, "$base.$ext")
                    body.byteStream().use { input ->
                        tmp.outputStream().use { out ->
                            val buffer = ByteArray(16 * 1024)
                            var total = 0L
                            while (true) {
                                val read = input.read(buffer)
                                if (read == -1) break
                                out.write(buffer, 0, read)
                                total += read
                            }
                            out.flush()
                        }
                    }
                    if (!tmp.renameTo(dest)) {
                        tmp.copyTo(dest, overwrite = true)
                        tmp.delete()
                    }
                    onBytes(dest.length())
                    return dest
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Logger.w(TAG, e) { "Page ${page.index} fetch attempt ${attempt + 1} failed: ${e.message}" }
                kotlinx.coroutines.delay(500L * (attempt + 1))
            }
        }
        tmp.delete()
        return null
    }

    private fun extFromUrl(url: String): String? {
        val path = url.substringBefore("?").lowercase()
        return listOf("jpg", "jpeg", "png", "webp", "gif", "avif").firstOrNull { path.endsWith(".$it") }
            ?.let { if (it == "jpeg") "jpg" else it }
    }

    /** Publishes the finished pages into `<root>/images/<Title>/chapters/`. */
    private suspend fun publish(job: ChapterJob, pageFiles: List<File>) {
        val imagesDir = storage.getFormatFolder("images")
            ?: throw DownloadException("Downloads folder not configured")
        val contentDir = storage.getMangaContentFolder(job.mainId, job.title)
            ?: throw DownloadException("Failed to create manga folder for ${job.title}")
        val chaptersDir = contentDir.findFile("chapters")?.takeIf { it.isDirectory }
            ?: contentDir.createDirectory("chapters")
            ?: throw DownloadException("Failed to create chapters folder")

        val chapterLabel = chapterFileLabel(job)
        val publishedUri: String
        val publishedName: String
        if (job.saveAsCbz) {
            val cbzName = "$chapterLabel.cbz"
            val existing = chaptersDir.findFile(cbzName)
            val target = existing ?: chaptersDir.createFile("application/zip", cbzName)
                ?: throw DownloadException("Failed to create CBZ file $cbzName")
            writeCbz(job, pageFiles, target)
            publishedUri = target.uri.toString()
            publishedName = cbzName
        } else {
            val folder = chaptersDir.findFile(chapterLabel)?.takeIf { it.isDirectory }
                ?: chaptersDir.createDirectory(chapterLabel)
                ?: throw DownloadException("Failed to create chapter folder $chapterLabel")
            pageFiles.forEach { page ->
                val dest = folder.findFile(page.name)
                    ?: folder.createFile(mimeFor(page.name), page.name)
                    ?: throw DownloadException("Failed to create page file ${page.name}")
                copyFile(page, dest.uri)
            }
            publishedUri = folder.uri.toString()
            publishedName = chapterLabel
        }

        // Identity files (the scanner + reinstall contract).
        val contentInfo = DownloadContentInfo(
            mainId = job.mainId,
            contentId = job.contentId.ifBlank { job.mainId },
            title = job.title,
            coverUrl = job.coverUrl,
            contentFormat = "images",
            contentType = "manga",
            description = job.description,
            sourceId = job.sourceId.takeIf { it != 0L },
            animeUrl = job.chapterUrl.substringBefore("/chapter"),
            displaySource = "extension",
        )
        val index = contentDir.listFiles().associateBy { it.name!! }
        storage.writeDataJson(contentInfo, contentDir, index)
        if (index[".cover.jpg"] == null && job.coverUrl != null) {
            runCatching { storage.writeCoverImage(job.coverUrl, contentDir, job.mainId) }
        }
        if (index[".nomedia"] == null) {
            runCatching { contentDir.createFile("application/octet-stream", ".nomedia") }
        }

        // The episode entry (videoUri carries the CBZ/folder URI; the scanner
        // + reader both resolve chapter payloads from it).
        storage.upsertEpisodeInDataJson(
            contentDir,
            DownloadedEpisodeInfo(
                episodeKey = job.chapterKey,
                episodeNumber = job.chapterNumber.toDouble(),
                episodeUrl = job.chapterUrl,
                episodeName = job.chapterName,
                videoUri = publishedUri,
                fileSize = pageFiles.sumOf { it.length() },
                downloadedAt = System.currentTimeMillis(),
            ),
        )
        Logger.i(TAG) { "Published $publishedName → $publishedUri" }
    }

    private fun writeCbz(job: ChapterJob, pageFiles: List<File>, target: DocumentFile) {
        context.contentResolver.openOutputStream(target.uri, "wt")?.use { rawOut ->
            ZipOutputStream(rawOut).use { zip ->
                pageFiles.forEachIndexed { i, page ->
                    val entry = ZipEntry("%03d.%s".format(i + 1, page.extension))
                    zip.putNextEntry(entry)
                    page.inputStream().use { it.copyTo(zip) }
                    zip.closeEntry()
                }
                val comicInfo = buildComicInfo(job)
                zip.putNextEntry(ZipEntry("ComicInfo.xml"))
                zip.write(comicInfo.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
        } ?: throw DownloadException("Failed to open CBZ output for ${target.uri}")
    }

    private fun buildComicInfo(job: ChapterJob): String {
        fun esc(s: String): String = s
            .replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
            .replace("\"", "&quot;")
        val number = job.chapterNumber
        val numberText = if (number % 1f == 0f) number.toInt().toString() else number.toString()
        return buildString {
            appendLine("<?xml version=\"1.0\" encoding=\"utf-8\"?>")
            appendLine("<ComicInfo>")
            appendLine("  <Title>${esc(job.title)} - Chapter $numberText</Title>")
            if (job.chapterName.isNotBlank()) appendLine("  <Series>${esc(job.title)}</Series>")
            appendLine("  <Number>$numberText</Number>")
            appendLine("  <Manga>Yes</Manga>")
            appendLine("  <LanguageISO>unknown</LanguageISO>")
            appendLine("</ComicInfo>")
        }
    }

    private fun chapterFileLabel(job: ChapterJob): String {
        val safeTitle = DownloadStorageProvider.sanitizeFileName(job.title.ifBlank { "Unknown" })
        val number = job.chapterNumber
        val segment = if (number % 1f == 0f) {
            "%05d".format(number.toInt())
        } else {
            val whole = number.toInt()
            val frac = (number - whole).toString().removePrefix("0.").trimEnd('0')
            if (frac.isBlank() || frac == "0") "%05d".format(whole) else "%05d.%s".format(whole, frac)
        }
        return "$safeTitle - C$segment"
    }

    private fun mimeFor(name: String): String = when (name.substringAfterLast(".").lowercase()) {
        "png" -> "image/png"
        "webp" -> "image/webp"
        "gif" -> "image/gif"
        "avif" -> "image/avif"
        else -> "image/jpeg"
    }

    private fun copyFile(source: File, target: android.net.Uri) {
        context.contentResolver.openOutputStream(target, "wt")?.use { out ->
            source.inputStream().use { it.copyTo(out) }
            out.flush()
        } ?: throw DownloadException("Failed to open output stream for $target")
    }

    private fun setStatus(taskId: Long, status: String, progress: Long, total: Long, error: String?) {
        runCatching {
            database.mangaQueries.updateChapterDownloadStatus(
                status = status,
                progress_bytes = progress,
                total_bytes = total,
                error_message = error,
                updated_at = System.currentTimeMillis(),
                id = taskId,
            )
        }.onFailure { e -> Logger.w(TAG, e) { "Queue status write failed (non-fatal): ${e.message}" } }
    }
}
