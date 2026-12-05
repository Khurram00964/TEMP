package com.confused.anikuta.data.mihon.installer

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import com.confused.anikuta.core.common.Logger
import com.confused.anikuta.data.extension.installer.ExtensionInstallService
import com.confused.anikuta.data.mihon.model.MihonExtension
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File

/**
 * Downloads a Mihon extension APK and dispatches it to the SHARED
 * [ExtensionInstallService] (ROUND 209, Part B) — the manga twin of
 * `ExtensionInstaller`, with the same ROUND 93 (D-642) split:
 *
 *  • [downloadToTemp] — just the download (parallel-safe; progress streamed).
 *  • [dispatchInstall] — hands ONE downloaded apk to the service (ONE system
 *    prompt per call; the manager awaits the terminal result).
 *  • [onInstallSettled] / [sweepAbandonedTempApks] — the page-exit hygiene.
 *
 * The service itself is ecosystem-agnostic (APK path + package name in),
 * so both ecosystems share the one foreground-install implementation and
 * its stopSelf(startId) race fix. The MANIFEST already declares it.
 *
 * CORE_RULES §20: logged with tag "Anikuta:Data:Mihon:Installer".
 */
class MihonExtensionInstaller(
    private val context: Context,
    private val client: OkHttpClient,
) {

    companion object {
        private const val TAG = "Anikuta:Data:Mihon:Installer"
        private const val DOWNLOAD_BUFFER_BYTES = 8192
        private const val PROGRESS_EMIT_INTERVAL_MS = 200L
        private const val SWEEP_MIN_AGE_MS = 60_000L
    }

    /** ROUND 93 (D-642): the dispatched-APK registry (pkg → temp path). */
    private val dispatchedApks = java.util.concurrent.ConcurrentHashMap<String, String>()

    /**
     * Downloads [extension]'s APK to the shared temp location WITHOUT
     * dispatching. Cancellation deletes the partial (no orphaned half-APKs).
     */
    suspend fun downloadToTemp(
        apkUrl: String,
        extension: MihonExtension.Available,
        onProgress: suspend (Int) -> Unit,
    ): File? {
        val tempFile = File(context.cacheDir, "mihon-ext-${extension.pkgName}.apk")
        try {
            onProgress(0)
            val downloaded = downloadApk(apkUrl, tempFile) { progress ->
                onProgress(progress)
            }
            if (!downloaded) {
                tempFile.delete()
                return null
            }
            Logger.d(TAG) { "Downloaded ${extension.pkgName} to ${tempFile.name} (awaiting dispatch)" }
            return tempFile
        } catch (ce: kotlinx.coroutines.CancellationException) {
            tempFile.delete()
            Logger.w(TAG) { "Download of ${extension.pkgName} cancelled — partial deleted" }
            throw ce
        } catch (t: Throwable) {
            tempFile.delete()
            Logger.e(TAG, t) { "Download of ${extension.pkgName} failed" }
            return null
        }
    }

    /** Hands a DOWNLOADED apk to the shared install service (ONE prompt). */
    fun dispatchInstall(tempFile: File, extension: MihonExtension.Available) {
        dispatchedApks[extension.pkgName] = tempFile.absolutePath
        val serviceIntent = ExtensionInstallService.newIntent(
            context,
            tempFile.absolutePath,
            extension.pkgName,
            downloadId = extension.versionCode,
        )
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
            context.startForegroundService(serviceIntent)
        } else {
            context.startService(serviceIntent)
        }
    }

    /** The manager reports an install settled — its file is no longer shielded. */
    fun onInstallSettled(pkgName: String) {
        dispatchedApks.remove(pkgName)
    }

    /** Deletes leftover temp APKs (downloaded but never installed). */
    fun sweepAbandonedTempApks() {
        val active = dispatchedApks.values.toSet()
        val now = System.currentTimeMillis()
        val abandoned = context.cacheDir.listFiles { file -> file.name.startsWith("mihon-ext-") }
            ?.filter { it.absolutePath !in active && now - it.lastModified() > SWEEP_MIN_AGE_MS }
            .orEmpty()
        if (abandoned.isEmpty()) return
        abandoned.forEach { file ->
            if (file.delete()) {
                Logger.i(TAG) { "Swept abandoned Mihon temp APK ${file.name}" }
            }
        }
    }

    /**
     * Uninstall via the system uninstaller — the same intent ladder as the
     * anime installer (ACTION_DELETE → UNINSTALL_PACKAGE → App info); the
     * system prompt IS the confirmation (D-571).
     */
    fun uninstallApk(pkgName: String) {
        Logger.i(TAG) { "Uninstalling Mihon extension: $pkgName" }
        val uri = Uri.fromParts("package", pkgName, null)

        val primary = Intent(Intent.ACTION_DELETE, uri).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        try {
            context.startActivity(primary)
            return
        } catch (e: ActivityNotFoundException) {
            Logger.w(TAG) { "ACTION_DELETE not resolved for $pkgName — trying the legacy UNINSTALL_PACKAGE action" }
        } catch (e: Exception) {
            Logger.e(TAG, e) { "ACTION_DELETE launch failed for $pkgName — trying the legacy action" }
        }

        val legacy = Intent("android.intent.action.UNINSTALL_PACKAGE", uri).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
            putExtra(Intent.EXTRA_RETURN_RESULT, true)
        }
        try {
            context.startActivity(legacy)
            return
        } catch (e: ActivityNotFoundException) {
            Logger.w(TAG) { "UNINSTALL_PACKAGE not resolved for $pkgName — opening app details" }
        } catch (e: Exception) {
            Logger.e(TAG, e) { "UNINSTALL_PACKAGE launch failed for $pkgName — opening app details" }
        }

        val fallback = Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = uri
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        try {
            context.startActivity(fallback)
            Toast.makeText(
                context,
                "System uninstaller unavailable — opened App info; uninstall from there",
                Toast.LENGTH_LONG,
            ).show()
        } catch (e: Exception) {
            Logger.e(TAG, e) { "Uninstall completely failed for $pkgName (all three intents)" }
            Toast.makeText(context, "Uninstall failed: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    /** Streams [url] → [dest], percent progress (0..100 or -1 unknown). */
    private suspend fun downloadApk(
        url: String,
        dest: File,
        onProgress: suspend (Int) -> Unit,
    ): Boolean {
        return runCatching {
            dest.parentFile?.mkdirs()
            val response = client.newCall(Request.Builder().url(url).build()).execute()
            if (!response.isSuccessful) {
                Logger.e(TAG) { "Download failed: HTTP ${response.code} for $url" }
                return false
            }
            val body = response.body ?: return false
            val totalBytes = body.contentLength()
            var bytesDownloaded = 0L
            var lastEmitAt = 0L
            body.byteStream().use { input ->
                dest.outputStream().use { output ->
                    val buffer = ByteArray(DOWNLOAD_BUFFER_BYTES)
                    while (true) {
                        val read = input.read(buffer)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                        bytesDownloaded += read

                        val now = System.currentTimeMillis()
                        val finished = totalBytes > 0 && bytesDownloaded >= totalBytes
                        if (now - lastEmitAt >= PROGRESS_EMIT_INTERVAL_MS || finished) {
                            lastEmitAt = now
                            if (totalBytes > 0) {
                                onProgress(((bytesDownloaded * 100) / totalBytes).toInt().coerceIn(0, 100))
                            } else {
                                onProgress(-1)
                            }
                        }
                    }
                    output.flush()
                }
            }
            Logger.d(TAG) { "Downloaded $bytesDownloaded bytes to ${dest.name}" }
            true
        }.getOrElse { e ->
            Logger.e(TAG, e) { "Download failed for $url" }
            false
        }
    }
}
