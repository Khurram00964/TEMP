package com.confused.anikuta.data.mihon.installer

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.confused.anikuta.core.common.Logger
import com.confused.anikuta.data.extension.installer.PackageInstallerBackend
import com.confused.anikuta.data.mihon.manager.MihonExtensionManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.io.File

/**
 * Foreground service hosting one [PackageInstallerBackend] run for a MIHON
 * extension install (ROUND 209, Part B) — the manga twin of
 * `ExtensionInstallService`, reusing the SAME backend (the install itself is
 * ecosystem-agnostic) with the OWNING manager's result routing.
 *
 * The stopSelf(startId) discipline is copied verbatim (D-654): a queued
 * stop must never destroy a service that already received a newer start.
 *
 * Must be declared in the app manifest with
 * `android:foregroundServiceType="dataSync"`.
 *
 * CORE_RULES §20: logged with tag "Anikuta:Data:Mihon:InstallService".
 */
class MihonInstallService : Service() {

    companion object {
        private const val TAG = "Anikuta:Data:Mihon:InstallService"
        private const val CHANNEL_ID = "anikuta_mihon_installs"
        private const val NOTIFICATION_ID = 0xA2

        private const val EXTRA_APK_PATH = "com.confused.anikuta.mihon.extra.APK_PATH"
        private const val EXTRA_PKG_NAME = "com.confused.anikuta.mihon.extra.PKG_NAME"
        private const val EXTRA_DOWNLOAD_ID = "com.confused.anikuta.mihon.extra.DOWNLOAD_ID"

        fun newIntent(context: Context, apkPath: String, pkgName: String, downloadId: Long): Intent {
            return Intent(context, MihonInstallService::class.java).apply {
                putExtra(EXTRA_APK_PATH, apkPath)
                putExtra(EXTRA_PKG_NAME, pkgName)
                putExtra(EXTRA_DOWNLOAD_ID, downloadId)
            }
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var backend: PackageInstallerBackend

    override fun onCreate() {
        super.onCreate()
        backend = PackageInstallerBackend(this)
        ensureNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val apkPath = intent?.getStringExtra(EXTRA_APK_PATH)
        val pkgName = intent?.getStringExtra(EXTRA_PKG_NAME)

        if (apkPath == null || pkgName == null) {
            Logger.w(TAG) { "Missing extras in Mihon install intent" }
            stopSelf(startId)
            return START_NOT_STICKY
        }

        startForegroundCompat("Installing manga extension…")

        scope.launch {
            val apkFile = File(apkPath)
            try {
                if (!apkFile.exists()) {
                    Logger.e(TAG) { "APK file not found: $apkPath" }
                    stopSelf(startId)
                    return@launch
                }
                val result = backend.install(apkFile, pkgName)
                // Report the terminal result to the OWNING (Mihon) manager —
                // the anime manager's reporter never sees Mihon packages.
                runCatching {
                    org.koin.core.context.GlobalContext.get()
                        .get<MihonExtensionManager>()
                        .onInstallResult(pkgName, result)
                }.onFailure { reportErr ->
                    Logger.w(TAG) { "Could not report Mihon install result for $pkgName: ${reportErr.message}" }
                }
            } catch (e: Exception) {
                Logger.e(TAG, e) { "Mihon install failed for $pkgName" }
            } finally {
                apkFile.delete()
                stopSelf(startId)
            }
        }

        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Manga extension installs",
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = "Shows manga extension installation progress"
            }
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(channel)
        }
    }

    private fun startForegroundCompat(text: String) {
        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("ANI-KUTA")
            .setContentText(text)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setOngoing(true)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }
}
