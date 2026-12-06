package com.confused.anikuta

import android.app.Application
import android.content.Context
import app.cash.sqldelight.db.SqlDriver
import com.confused.anikuta.core.activitytracker.activityTrackerModule
import com.confused.anikuta.core.ads.di.adsModule  // D-272: smart-link ad system
import com.confused.anikuta.core.anilist.di.anilistModule
import com.confused.anikuta.core.appupdate.di.appUpdateModule
import com.confused.anikuta.core.backup.di.backupModule
import com.confused.anikuta.core.common.LogLevel
import com.confused.anikuta.core.common.Logger
import com.confused.anikuta.core.database.AnikutaDatabase
import com.confused.anikuta.core.database.DatabaseDriverFactory
import com.confused.anikuta.core.network.HttpClientFactory
import com.confused.anikuta.core.preferences.AppPreferences
import com.confused.anikuta.core.preferences.AutoLinkPreferences
import com.confused.anikuta.core.preferences.PlayerPreferences
import com.confused.anikuta.core.preferences.PreferenceStore
import com.confused.anikuta.core.download.downloadModule
import com.confused.anikuta.core.metadata.metadataModule
import com.confused.anikuta.core.player.playerModule
import com.confused.anikuta.core.content.contentModule
import com.confused.anikuta.core.content.ContentSeeder
import com.confused.anikuta.core.datacache.dataCacheModule
import com.confused.anikuta.core.smartmatcher.smartMatcherModule
import com.confused.anikuta.core.share.shareModule
import com.confused.anikuta.core.trackeranilist.trackerAniListModule
import com.confused.anikuta.core.videoresolver.videoResolverModule
import com.confused.anikuta.core.watchprogress.watchProgressModule
import com.confused.anikuta.data.extension.extensionModule
import com.confused.anikuta.data.extension.manager.ExtensionManager
import com.confused.anikuta.data.cloudstream.di.cloudstreamModule
import com.confused.anikuta.feature.cswatch.impl.di.csWatchModule
import com.confused.anikuta.data.cloudstream.content.CloudstreamSourceRegistry
import com.confused.anikuta.feature.animebrowse.di.browseModule
import com.confused.anikuta.feature.animedetails.di.detailsModule
import com.confused.anikuta.feature.animelibrary.di.libraryModule
import com.confused.anikuta.feature.animesearch.di.searchModule
import com.confused.anikuta.feature.animehistory.di.historyModule
import com.confused.anikuta.core.updates.di.updatesModule
import com.confused.anikuta.core.schedule.di.scheduleModule
import com.confused.anikuta.core.ratings.di.ratingsModule
import com.confused.anikuta.core.notifications.di.notificationsModule
import com.confused.anikuta.core.playbackcache.di.playbackCacheModule
import com.confused.anikuta.feature.updates.di.updatesFeatureModule
import com.confused.anikuta.feature.download.di.downloadFeatureModule
import com.confused.anikuta.settings.ThemePreferences
import com.confused.anikuta.settings.NotificationsSettingsViewModel
import com.confused.anikuta.settings.NotificationsLibraryViewModel
import com.confused.anikuta.settings.UpdateCheckLogViewModel
import com.confused.anikuta.settings.UpdateCheckLogStore
import com.confused.anikuta.settings.VideoCachingViewModel
import com.confused.anikuta.profile.ProfileViewModel
import eu.kanade.tachiyomi.animesource.ExtensionAppHolder
import eu.kanade.tachiyomi.network.NetworkHelper
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.koin.core.qualifier.named
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.addSingleton
import uy.kohesive.injekt.api.addSingletonFactory
import uy.kohesive.injekt.api.fullType
import java.util.UUID

/**
 * Task 44: extends CloudStreamApp (was Application) — the CloudStream compat
 * layer's app holder. super.onCreate() publishes this instance as
 * CloudStreamApp.context, which (a) plugins using getKey/setKey resolve and
 * (b) the Cloudflare challenge solver uses as its fallback WebView context.
 * CloudStreamApp adds nothing else to Application behavior.
 */
class AnikutaApp : com.lagradost.cloudstream3.CloudStreamApp(),
    androidx.work.Configuration.Provider {

    /** App-lifetime scope for background wiring (Task 45: the CS source bridge). */
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onCreate() {
        // ROUND 180 (the boot watchdog): the boot timeline starts HERE —
        // before super.onCreate (the CloudStreamApp compat layer does work).
        com.confused.anikuta.error.BootWatchdog.mark("app-create:enter")
        super.onCreate()

        // ── Global crash handler (installed FIRST, before anything else) ──
        // Catches uncaught exceptions on any thread → writes crash report →
        // launches ErrorActivity with copyable logs + restart/close buttons.
        Thread.setDefaultUncaughtExceptionHandler(
            com.confused.anikuta.error.AnikutaCrashHandler(this)
        )
        // ROUND 180 (the boot watchdog — the v1.1.115 black-screen report):
        // the crash net above catches EXCEPTIONS only; a boot HANG (the main
        // thread stuck in a DB open or the composition never starting) shows
        // NO error UI — the user's black screen. Armed here, the watchdog
        // converts any hang into the ErrorActivity report with the main
        // thread's stack + the boot timeline (error/BootWatchdog.kt).
        com.confused.anikuta.error.BootWatchdog.arm(this)

        // Task 49 (round 9) → Task 64 (round 24): the console capture
        // (Logger.setAppender(RingLogBuffer) + the com.lagradost.api.Log
        // sink forwarding into the ring) is REMOVED — the in-app console
        // logging tool is gone per the round-24 device instruction ("remove
        // the console logs only"). The Logger itself stays (logcat-only now);
        // min level still bounds the overhead: DEBUG lines only in debug
        // builds, INFO+ in release (decision D-362).
        // ROUND 99 (D-674): the gate is IS_DEBUG_LINE, not BuildConfig.DEBUG
        // — the debug build is NON-DEBUGGABLE now (the perf fix), which
        // flips the derived BuildConfig.DEBUG; the verbose DEBUG-level logs
        // stay a property of the dev/test LINE, not of debuggability.
        Logger.setEnabled(true)
        Logger.setMinLevel(if (BuildConfig.IS_DEBUG_LINE) LogLevel.DEBUG else LogLevel.INFO)
        // ROUND 100 (D-683): the console capture is BACK — properly this
        // time, and ONLY on the debug line. The round-99 device report asked
        // for proper console logging on the debug version; the new capture
        // is a bounded ring buffer INSIDE the Logger (no appender layer, no
        // plugin-log forwarding — the round-24 removal stays honored for
        // everything except our OWN Logger lines). Release builds never
        // enable it, so they keep paying exactly zero.
        if (BuildConfig.IS_DEBUG_LINE) {
            Logger.setConsoleCaptureEnabled(true)
        }

        // Round 143 (D-858): the torrent module's stale-cache wipe — the last
        // session's torrent_tmp leftovers never survive into this one (the
        // embedded server has no clean stop; see core/torrent/TORRENT-DESIGN.md).
        // REMOVAL SEAM: delete this call + the torrentModule line below (core/torrent/TORRENT-REMOVAL.md).
        // ROUND 145 (H-3b): the wipe runs OFF the main thread (a large cache is
        // an ANR at startup) — the loader has the async helper.
        com.confused.anikuta.core.torrent.TorrServerLoader(this).cleanupStaleCacheAsync()

        // ── Extension compat setup (BEFORE Koin, BEFORE any extension loads) ──
        // Extensions use Injekt (a service locator) to resolve NetworkHelper,
        // Application, Context, and Json. Without these registrations, extensions
        // crash with "No registered instance on Factory for type class ...NetworkHelper".
        // D-027: Aniyomi binary-compat contract.
        ExtensionAppHolder.init(this)
        try {
            Injekt.addSingleton(fullType<Application>(), this)
            Injekt.addSingleton(fullType<Context>(), this)
            Injekt.addSingleton(fullType<NetworkHelper>(), NetworkHelper(this))
            Injekt.addSingletonFactory(fullType<Json>()) {
                Json {
                    ignoreUnknownKeys = true
                    explicitNulls = false
                }
            }
            Logger.i("AnikutaApp") { "Injekt: Application + Context + NetworkHelper + Json registered" }
        } catch (e: Exception) {
            Logger.e("AnikutaApp", e) { "Injekt: failed to register singletons" }
        }

        // Koin init (session ID is provided via appModule — new UUID per process restart)
        startKoin {
            androidContext(this@AnikutaApp)
            modules(
                anilistModule,
                browseModule,
                detailsModule,
                libraryModule,
                searchModule,
                historyModule,
                updatesModule,
                updatesFeatureModule,
                scheduleModule,
                ratingsModule,
                notificationsModule,
                activityTrackerModule,
                appUpdateModule,
                backupModule,
                com.confused.anikuta.backup.extensionBackupBridgeModule, // Round 135: the backup↔extension bridge
                adsModule,  // D-272: smart-link ad system
                com.confused.anikuta.core.torrent.di.torrentModule,  // Round 143 (D-858): the torrent engine
                extensionModule,
                com.confused.anikuta.data.mihon.mihonModule,  // ROUND 209 (Part B): the Mihon manga ecosystem
                com.confused.anikuta.feature.mangadetails.di.mangaDetailsModule,  // ROUND 209 (Part D): the manga details VM
                com.confused.anikuta.feature.mangaread.di.mangaReadModule,  // ROUND 209 (Part E): the manga reader VM
                cloudstreamModule,  // Task 41: CloudStream extension system (doc 23)
                csWatchModule,  // Task 52 (round 12): the CS watch screen (playback port)
                playerModule,
                videoResolverModule,
                downloadModule,
                downloadFeatureModule,
                metadataModule,
                trackerAniListModule,
                com.confused.anikuta.core.trackersimkl.trackerSimklModule, // ROUND 163 (STEP-2): the Simkl tracker (movies + TV)
                com.confused.anikuta.core.trackermal.trackerMalModule, // ROUND 168 (the tracker redo): the MAL anime tracker
                com.confused.anikuta.core.tmdb.tmdbModule, // ROUND 168 (Phase E): the TMDB data source
                com.confused.anikuta.core.tvmaze.tvmazeModule, // ROUND 168 (Phase E): the TVmaze data source
                watchProgressModule,
                smartMatcherModule,
                shareModule,  // Round 101 (WS-C): the share system (:core:share)
                contentModule,
                dataCacheModule,
                playbackCacheModule,
                appModule,
                // ROUND 163 (STEP-2): the composition root owns the tracker
                // aggregation (the named("trackers") list moved OUT of the
                // anilist module — the Simkl tracker joins without that module
                // growing a tracker-simkl dependency).
                org.koin.dsl.module {
                    single<List<com.confused.anikuta.core.trackerapi.Tracker>>(
                        org.koin.core.qualifier.named("trackers"),
                    ) {
                        listOf(
                            get<com.confused.anikuta.core.trackeranilist.AniListTracker>(),
                            get<com.confused.anikuta.core.trackermal.MalTracker>(),
                            get<com.confused.anikuta.core.trackersimkl.SimklTracker>(),
                        )
                    }
                },
            )
            // Debug-only Koin modules (debug-bubble, etc.). No-op in release
            // builds — debugKoinModules() returns emptyList() there.
            // (Phase DB-1 — D-163.)
            modules(debugKoinModules())
        }

        // ── ROUND 168 (PM-6 hardening): the FIRST DB open happens HERE, on IO ──
        // The driver creation + the legacy migrateSchemaIfNeeded + any versioned
        // migration used to run on WHATEVER thread resolved the database first —
        // a main-thread ViewModel init during first composition meant the whole
        // migration executed on the UI thread (the black-screen ANR signature of
        // the update-over hang). Koin's singleton is created on this first get(),
        // so every later consumer — on any thread — receives the ALREADY-WARMED
        // driver and pays zero migration cost. The one real query forces the
        // lazy AndroidSqliteDriver to actually open the file (the callbacks run).
        appScope.launch(Dispatchers.IO) {
            runCatching {
                org.koin.core.context.GlobalContext.get()
                    .get<com.confused.anikuta.core.database.AnikutaDatabase>()
                    .appSettingsQueries.getAllSettings().executeAsList()
            }.onSuccess {
                Logger.i("AnikutaApp") { "Database warmed up (the first open off the main thread)" }
            }.onFailure { t ->
                Logger.e("AnikutaApp", t) { "Database warm-up failed: ${t.message}" }
                // ROUND 205 (the user's order: "it should show the something
                // went wrong screen and stop there... I could copy the logs"):
                // a failed FIRST open used to be swallowed here, after which
                // every later consumer re-opened on the UI thread and threw
                // there - the black-screen crash loop. Instead: write the
                // failure into the SAME crash file the handler/watchdog use
                // and hand the user to ErrorActivity - a calm, copyable
                // report with Restart/Close, no loop, no black screen. The
                // process is NOT killed: the user chooses (Restart retries
                // MainActivity; Close exits). A DB that fails here fails
                // every open, so stopping is always correct.
                com.confused.anikuta.error.BootWatchdog.mark("db warm-up FAILED: ${t.javaClass.simpleName}: ${t.message}")
                try {
                    val sw = java.io.StringWriter()
                    t.printStackTrace(java.io.PrintWriter(sw))
                    val time = java.text.SimpleDateFormat(
                        "yyyy-MM-dd HH:mm:ss.SSS", java.util.Locale.US,
                    ).format(java.util.Date())
                    val report = buildString {
                        appendLine("=== ANIKUTA STARTUP FAILURE REPORT ===")
                        appendLine("Time: $time")
                        appendLine("Android API: ${android.os.Build.VERSION.SDK_INT} (${android.os.Build.VERSION.RELEASE})")
                        appendLine("Device: ${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}")
                        appendLine()
                        appendLine("THE DATABASE COULD NOT BE OPENED DURING STARTUP.")
                        appendLine("The app stopped here instead of crashing on a loop -")
                        appendLine("this report is the evidence. Your data is untouched.")
                        appendLine()
                        appendLine("Exception: ${t.javaClass.name}")
                        appendLine("Message: ${t.message}")
                        appendLine()
                        appendLine("Stack trace:")
                        appendLine(sw.toString())
                        appendLine("── BOOT TIMELINE ──")
                        com.confused.anikuta.error.BootWatchdog.timelineLines().forEach { appendLine("  $it") }
                    }
                    java.io.File(filesDir, com.confused.anikuta.error.AnikutaCrashHandler.CRASH_FILE)
                        .writeText(report)
                    startActivity(
                        android.content.Intent(this@AnikutaApp, com.confused.anikuta.error.ErrorActivity::class.java).apply {
                            addFlags(
                                android.content.Intent.FLAG_ACTIVITY_NEW_TASK or
                                    android.content.Intent.FLAG_ACTIVITY_CLEAR_TASK,
                            )
                        },
                    )
                } catch (launchError: Exception) {
                    Logger.e("AnikutaApp", launchError) { "Startup-failure screen could not launch: ${launchError.message}" }
                }
            }
        }

        // Task 64 (round 24): initDebugIntegrations() (the Logger appender →
        // DebugLogBuffer composite wiring) is REMOVED with the console family.
        // The debug-bubble Koin modules above stay (its Screen/Database/Network/
        // App-info tabs are untouched).

        // Task 45: the CloudStream→aniyomi SOURCE BRIDGE — every trusted CloudStream
        // provider is published as an AnimeSource into ExtensionManager, so a
        // CloudStream result opens the STANDARD details screen (same page as
        // aniyomi extensions; the user's round-4 directive — no custom CS page).
        // Trust/untrust/install/uninstall flow through manager.installed → the
        // registry re-emits → the bridged sources appear/disappear live.
        try {
            val csRegistry = org.koin.core.context.GlobalContext.get().get<CloudstreamSourceRegistry>()
            val extensionManager = org.koin.core.context.GlobalContext.get().get<ExtensionManager>()
            appScope.launch {
                csRegistry.sources.collect { bridged ->
                    extensionManager.setExternalSources(bridged)
                }
            }
            Logger.i("AnikutaApp") { "CloudStream source bridge wired into ExtensionManager" }
        } catch (e: Exception) {
            Logger.e("AnikutaApp", e) { "Failed to wire CloudStream source bridge" }
        }

        // ── ROUND 102 (WS-E — the tracking contract): START the watch→tracker
        // bridge. Nothing depends on it (it is a self-starting observer of the
        // watch_progress table), so this explicit get() at boot is what begins
        // its process-lifetime collection — the same eager-start pattern the
        // CloudStream source bridge above uses. Its INITIAL emission doubles
        // as the startup sweep (reconciling every TRACKED content against its
        // confirmed AniList cache — a sync interrupted by app death self-heals).
        // ──
        try {
            org.koin.core.context.GlobalContext.get()
                .get<com.confused.anikuta.core.trackeranilist.TrackingWatchSyncBridge>()
            Logger.i("AnikutaApp") { "Tracking watch-sync bridge started" }
        } catch (e: Exception) {
            Logger.e("AnikutaApp", e) { "Failed to start the tracking watch-sync bridge" }
        }

        // ROUND 209 (Part E): the read_progress twin starts the same way -
        // reading progress relays to the trackers for TRACKED manga.
        try {
            org.koin.core.context.GlobalContext.get()
                .get<com.confused.anikuta.core.trackeranilist.TrackingReadSyncBridge>()
            Logger.i("AnikutaApp") { "Tracking read-sync bridge started" }
        } catch (e: Exception) {
            Logger.e("AnikutaApp", e) { "Failed to start the tracking read-sync bridge" }
        }

        // ROUND 175 (F9.3): the CONNECTIVITY-TRIGGERED relay sweep — the
        // failed relays retry the moment the network returns (the round-174
        // device report: the marks synced only on the NEXT write). Throttled
        // to 30s to survive the network flapping.
        val trackingBridge = runCatching {
            org.koin.core.context.GlobalContext.get()
                .get<com.confused.anikuta.core.trackeranilist.TrackingWatchSyncBridge>()
        }.getOrNull()
        val trackingReadBridge = runCatching {
            org.koin.core.context.GlobalContext.get()
                .get<com.confused.anikuta.core.trackeranilist.TrackingReadSyncBridge>()
        }.getOrNull()
        if (trackingBridge != null || trackingReadBridge != null) {
            val connectivityManager = getSystemService(android.content.Context.CONNECTIVITY_SERVICE)
                as android.net.ConnectivityManager
            var lastSweepAt = 0L
            connectivityManager.registerDefaultNetworkCallback(
                object : android.net.ConnectivityManager.NetworkCallback() {
                    override fun onAvailable(network: android.net.Network) {
                        val now = android.os.SystemClock.elapsedRealtime()
                        if (now - lastSweepAt > 30_000L) {
                            lastSweepAt = now
                            trackingBridge?.reconcileNow("network-available")
                            trackingReadBridge?.reconcileNow("network-available")
                        }
                    }
                },
            )
            Logger.i("AnikutaApp") { "the relay connectivity sweep registered" }
        }

        // ── ROUND 163 (STEP-1): the growth-bound maintenance pass — throttled
        // to once per day on the app-open path (the preference stamp; 0 = the
        // first open runs it). The sweeps are failure-isolated inside
        // DatabaseMaintenance, so this can never take the boot down. ──
        try {
            val koin = org.koin.core.context.GlobalContext.get()
            val appPreferences = koin.get<com.confused.anikuta.core.preferences.AppPreferences>()
            appScope.launch {
                // ROUND 165 (the startup hardening): the DB driver resolves
                // INSIDE the coroutine — an eager get() here opened the
                // database (and ran the v4-to-v6 migration) on the MAIN
                // thread during onCreate, the prime suspect for the
                // update-over-old splash hang on the v1.1.101 device round.
                val database = koin.get<com.confused.anikuta.core.database.AnikutaDatabase>()
                val now = System.currentTimeMillis()
                if (now - appPreferences.lastDatabaseMaintenanceAt >= 24L * 60L * 60L * 1000L) {
                    val result = com.confused.anikuta.core.database.DatabaseMaintenance.run(database, now)
                    appPreferences.lastDatabaseMaintenanceAt = now
                    Logger.i("AnikutaApp") {
                        "Database maintenance pass complete " +
                            "(sessions=${result.watchSessionsSwept}, metadata=${result.episodeMetadataSwept}, " +
                            "browse=${result.browseCacheSwept})"
                    }
                }
            }
        } catch (e: Exception) {
            Logger.e("AnikutaApp", e) { "Failed to run the database maintenance pass" }
        }

        // D-562 (round 74): the launcher-icon self-heal. PackageManager
        // component states CAN reset to the manifest defaults on an app
        // update while SharedPreferences survive — without this, a user who
        // picked a preset would boot on the default icon after an update
        // while the App Icon page still claimed otherwise. One binder read
        // when nothing is persisted (the common case), one re-apply when the
        // saved alias isn't the one enabled. Belt-and-braces: the App Icon
        // page re-reconciles on open too.
        try {
            val appIconPrefs =
                org.koin.core.context.GlobalContext.get()
                    .get<com.confused.anikuta.core.preferences.AppIconPreferences>()
            com.confused.anikuta.settings.AppIconController(this, appIconPrefs)
                .reconcileLauncherIcon()
        } catch (e: Exception) {
            Logger.e("AnikutaApp", e) { "launcher icon reconcile failed" }
        }

        // Seed lookup tables + Default library category (idempotent — INSERT OR IGNORE).
        // Must run AFTER Koin is started so ContentRepository is available.
        // ROUND 180 (THE PM-6 HARDENING — the v1.1.115 boot-hang report): this
        // ran SYNCHRONOUSLY ON THE MAIN THREAD — koin.get<ContentSeeder>()
        // OPENS THE DATABASE inside Application.onCreate, putting the ENTIRE
        // first-open sequence (the repair block; on an update-over, the
        // MIGRATIONS) on the main thread — the exact v1.1.103 splash-hang
        // class (09-A.1). The seeds are idempotent and nothing needs them
        // before the first frame; they ride the startup scope like the
        // maintenance pass.
        appScope.launch {
            try {
                com.confused.anikuta.error.BootWatchdog.mark("seeds:start")
                org.koin.core.context.GlobalContext.get().get<ContentSeeder>().seed()
                Logger.i("AnikutaApp") { "Content defaults seeded" }
                com.confused.anikuta.error.BootWatchdog.mark("seeds:done")
            } catch (e: Exception) {
                Logger.e("AnikutaApp", e) { "Failed to seed content defaults" }
            }
        }

        // D-192: Track APP_OPEN event (internal activity tracker).
        // ROUND 180 (the PM-6 hardening): track() WRITES the activity_event
        // table — a DB write (and possibly the DB OPEN itself) on the main
        // thread; it rides the startup scope with the seeds.
        appScope.launch {
            try {
                org.koin.core.context.GlobalContext.get()
                    .get<com.confused.anikuta.core.activitytracker.ActivityTracker>().track(
                    eventType = com.confused.anikuta.core.activitytracker.ActivityEventType.APP_OPEN,
                    route = "app",
                )
            } catch (e: Exception) {
                Logger.w("AnikutaApp") { "Failed to track APP_OPEN: ${e.message}" }
            }
        }

        // D.4: Set the Coil ImageLoader as the singleton (AFTER Koin starts).
        try {
            coil3.SingletonImageLoader.setSafe {
                org.koin.core.context.GlobalContext.get().get<coil3.ImageLoader>()
            }
            Logger.i("AnikutaApp") { "Coil ImageLoader set as singleton (500MB disk cache)" }
        } catch (e: Exception) {
            Logger.e("AnikutaApp", e) { "Failed to set Coil ImageLoader" }
        }

        // D-193 Phase 4: Schedule the UpdateCheckWorker using the configurable UpdateScheduler.
        // Reads UpdatePreferences (mode + interval) + schedules/cancels accordingly.
        try {
            org.koin.core.context.GlobalContext.get().get<com.confused.anikuta.core.updates.UpdateScheduler>().reschedule()
        } catch (e: Exception) {
            Logger.e("AnikutaApp", e) { "Failed to schedule UpdateCheckWorker" }
        }

        // ROUND 134: the automatic backup worker (6h/12h/24h/weekly per the
        // Backup & restore settings; a no-op when disabled or folder-less).
        try {
            org.koin.core.context.GlobalContext.get().get<com.confused.anikuta.core.backup.BackupScheduler>().reschedule()
        } catch (e: Exception) {
            Logger.e("AnikutaApp", e) { "Failed to schedule BackupWorker" }
        }

        // D-151-fix: Run the download scanner on app startup. This reconciles the
        // on-disk .data.json files with the DB (write-back of latest metadata) +
        // discovers any downloaded episodes that aren't in the DB (e.g. from a
        // fresh install where the DB was wiped but the SAF folder persists).
        // Runs on a background scope — non-blocking, best-effort.
        try {
            val downloadManager = org.koin.core.context.GlobalContext.get()
                .get<com.confused.anikuta.core.download.DownloadManager>()
            kotlinx.coroutines.CoroutineScope(
                kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.IO +
                    // ROUND 145 (F3): the backstop — an unhandled failure in ANY child
                    // of this scope is logged, never crashes the process at startup.
                    kotlinx.coroutines.CoroutineExceptionHandler { _, t ->
                        Logger.w("AnikutaApp", t) { "Startup scope unhandled failure (suppressed): ${t.message}" }
                    },
            ).launch {
                // ROUND 130 (the re-test audit's HIGH finding): nothing used to
                // start the download service at app open — after a force-stop or
                // reboot while offline, WAITING tasks waited forever even after
                // reconnecting (the self-heal sweep lives inside the service).
                // One guarded start at open fixes the whole class.
                runCatching {
                    (downloadManager as? com.confused.anikuta.core.download.DefaultDownloadManager)
                        ?.ensureServiceForPendingWork()
                }.onFailure { t ->
                    Logger.w("AnikutaApp") { "Download service start-for-pending failed: ${t.message}" }
                }
                // D-540: the ecosystem heal runs BEFORE the scan — relabelled
                // rows are what the scan reconciles the .data.json files from.
                runCatching {
                    org.koin.core.context.GlobalContext.get()
                        .get<com.confused.anikuta.core.content.ContentRepository>()
                        .healCloudstreamEcosystem()
                }
                // ROUND 127 (B7, D-795): realign any content_details row whose
                // INTEGER source_id disagrees with its canonical TEXT
                // extension_id — the ext-axis writes keep the pair agreeing by
                // construction after this.
                runCatching {
                    org.koin.core.context.GlobalContext.get()
                        .get<com.confused.anikuta.core.content.ContentRepository>()
                        .reconcileExtensionIds()
                }.onFailure { t ->
                    Logger.w("AnikutaApp") { "Extension-id reconciliation failed: ${t.message}" }
                }
                // Task 80-b: the dedup sent-log's designed 90-day retention
                // NEVER ran (cleanupOldSent had zero production callers), so
                // the notification_sent table grew forever. One sweep per app
                // start, best-effort inside its own runCatching so a Koin/DB
                // failure cannot take down the download scan below. Cutoff:
                // now − 90 days, exactly the retention the store documents.
                runCatching {
                    org.koin.core.context.GlobalContext.get()
                        .get<com.confused.anikuta.core.notifications.NotificationConfigStore>()
                        .cleanupOldSent(System.currentTimeMillis() - 90L * 24 * 60 * 60 * 1000)
                    Logger.i("AnikutaApp") { "Notification sent-log 90-day retention sweep done" }
                }.onFailure { t ->
                    Logger.w("AnikutaApp") { "Notification sent-log cleanup failed: ${t.message}" }
                }
                // ROUND 145 (F3): the scan is the one UNGUARDED launch body in this
                // scope — a failing folder (a revoked SAF tree, a SQLiteException
                // from the restore writes) used to escape into the handler-less
                // coroutine = a process crash AT APP START.
                runCatching {
                    downloadManager.requestFolderRescan()
                    Logger.i("AnikutaApp") { "Download folder scan completed (data.json reconciliation)" }
                }.onFailure { t ->
                    Logger.w("AnikutaApp", t) { "Download folder scan failed (best-effort, app continues): ${t.message}" }
                }
            }
        } catch (e: Exception) {
            Logger.w("AnikutaApp") { "Failed to run download folder scan: ${e.message}" }
        }

        // Video caching (test-feature branch): pre-start the cache proxy server
        // (avoids a bind() on the main thread at first play) + startup maintenance
        // (stale sweep + LRU eviction). Background scope — non-blocking, best-effort.
        try {
            val playbackCacheManager = org.koin.core.context.GlobalContext.get()
                .get<com.confused.anikuta.core.playbackcache.PlaybackCacheManager>()
            kotlinx.coroutines.CoroutineScope(
                kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.IO,
            ).launch {
                playbackCacheManager.start()
            }
        } catch (e: Exception) {
            Logger.w("AnikutaApp") { "Failed to start playback cache: ${e.message}" }
        }

        com.confused.anikuta.error.BootWatchdog.mark("app-create:exit")
    }

    // Phase UP: Configuration.Provider for WorkManager (disables default initializer).
    override val workManagerConfiguration: androidx.work.Configuration
        get() = androidx.work.Configuration.Builder().build()

    companion object {
        // App-level infrastructure DI
        private val appModule = module {
            // Network
            // DB-5: wrapDebugOkHttp adds the DebugNetworkStats interceptor in
            // debug builds; no-op (identity) in release builds.
            single<OkHttpClient> { wrapDebugOkHttp(HttpClientFactory().create()) }
            // D.0.4: Download HTTP client — long timeouts, separate connection pool.
            single<OkHttpClient>(HttpClientFactory.DOWNLOAD) { wrapDebugOkHttp(HttpClientFactory().createDownloadClient()) }
            // ROUND 121: the AniSkip skip-times client (intro/outro service —
            // rides the default client's pool; its own short timeouts inside).
            single { com.confused.anikuta.core.network.AniSkipClient(get()) }

            // D.4: Coil ImageLoader with 500MB disk cache (persistent).
            // ROUND 136: the offline-cover interceptor rides the loader — a
            // restored library paints its covers with the network off.
            single {
                ImageLoaderFactory.create(
                    get(),
                    get(),
                    get<com.confused.anikuta.core.backup.OfflineImageStore>(),
                )
            }

            // D-223: Cover color extractor (Palette API) for adaptive theming.
            single { com.confused.anikuta.core.designsystem.color.CoverColorExtractor(get(), get()) }

            // Database
            // DB-9: wrapDebugSqlDriver wraps the driver with DebugSqlDriverWrapper
            // in debug builds (tracks DB writes for the DB Activity view); no-op
            // (identity) in release builds.
            single<SqlDriver> { wrapDebugSqlDriver(DatabaseDriverFactory(get()).create()) }
            single<AnikutaDatabase> { AnikutaDatabase(get()) }

            // Phase SC-2: bind ScheduleStore as ActualReleaseUpdater (breaks the circular
            // dependency between :core:updates + :core:schedule).
            single<com.confused.anikuta.core.updates.ActualReleaseUpdater> {
                get<com.confused.anikuta.core.schedule.ScheduleStore>()
            }

            // D-193 Phase 9: bind ScheduleEngine as ScheduleRefresher (breaks circular dep).
            single<com.confused.anikuta.core.updates.ScheduleRefresher> {
                com.confused.anikuta.core.updates.ScheduleRefresher {
                    get<com.confused.anikuta.core.schedule.ScheduleEngine>().fetchSchedule()
                }
            }

            // D-193 Phase 9: bind NotificationManager as NotificationSender (breaks circular dep).
            // D-198: episode_number Long→Double migration (SQLDelight maps REAL→Double).
            single<com.confused.anikuta.core.updates.NotificationSender> {
                com.confused.anikuta.core.updates.NotificationSender { mainId, episodeNumber, audioVariant, triggerType ->
                    get<com.confused.anikuta.core.notifications.NotificationManager>().postNotification(
                        mainId, episodeNumber, audioVariant, triggerType,
                    )
                }
            }

            // Task 64 (round 24): the update-check LIVE progress notification +
            // the content-update history store (JSON file — NOT the database,
            // this round's constraint). The engine picks both up through its
            // nullable constructor seams (see UpdatesModule).
            // Task 80-b: the notifier now honors the notifications MASTER
            // toggle (canPost gates on NotificationPreferences), so the bound
            // pref singleton rides the existing binding (same module — the
            // binding itself is unchanged in shape + key).
            single<com.confused.anikuta.core.updates.UpdateProgressNotifier> {
                com.confused.anikuta.notifications.UpdateProgressNotifierImpl(
                    androidContext(),
                    get<com.confused.anikuta.core.preferences.NotificationPreferences>(),
                )
            }
            single { UpdateCheckLogStore(androidContext()) }

            // D-477/D-478: the poster-banner composer (NotificationArtProvider)
            // + the real-sample test notifications (the last two updated contents).
            // D-499: the composer gains the update store — the SUB/DUB chip
            // truth comes from the feed's per-variant rows.
            single {
                com.confused.anikuta.notifications.EpisodeBannerComposer(
                    androidContext(),
                    get(),
                    get(),
                    get(),
                    get(),
                )
            }
            // D-500 CRITICAL WIRING FIX: Koin indexes a definition under its
            // CONCRETE type only — NotificationsModule's
            // getOrNull<NotificationArtProvider>() NEVER resolved the composer,
            // so every SYSTEM notification (real + test) has been falling back
            // to the plain text style since D-477. The device round's exact
            // words — the test "showed the notification itself properly but it
            // apparently did not show the banner alongside it" and "it never
            // shows banner notifications at all" — are this dead seam's
            // signature (the live preview always worked because it injects the
            // CONCRETE EpisodeBannerComposer). The explicit interface binding
            // makes the poster path (and with it the D-499 chip truth + the
            // D-500 in-app banner bitmap) actually reachable at runtime.
            single<com.confused.anikuta.core.notifications.NotificationArtProvider> {
                get<com.confused.anikuta.notifications.EpisodeBannerComposer>()
            }
            single { com.confused.anikuta.notifications.EpisodeDemoPicker(get(), get()) }
            // D-495: the tester's new selection spec — random LIBRARY entries
            // (any entry, not just episode-cached ones) + the pure-demo
            // payloads when the library is empty. The deps follow the new
            // constructor: repository, data cache, notification manager,
            // demo picker (the unused composer dep + the update store are
            // gone — the feed no longer feeds the test path).
            single {
                com.confused.anikuta.notifications.EpisodeNotificationTester(
                    androidContext(),
                    get(),
                    get(),
                    get(),
                    get(),
                )
            }
            single<com.confused.anikuta.core.updates.UpdateCheckLogger> {
                get<com.confused.anikuta.settings.UpdateCheckLogStore>()
            }

            // Session ID (for activity tracking — new per process restart)
            single(named("sessionId")) { UUID.randomUUID().toString() }

            // Preferences
            single { PreferenceStore(get()) }
            single { AppPreferences(get()) }
            single { AutoLinkPreferences(get()) }
            single { PlayerPreferences(get()) }
            // D-230: Episode list customization (filters, sort, grouping, thumbnail fallback).
            single { com.confused.anikuta.core.preferences.EpisodeListPreferences(get()) }
            // Round 101 (WS-E): the PLAYER page's episode-list customization —
            // deliberately SEPARATE from the details page's set above.
            single { com.confused.anikuta.core.preferences.PlayerEpisodeListPreferences(get()) }
            single { ThemePreferences(get()) }
            single { com.confused.anikuta.core.preferences.NotificationPreferences(get()) }
            // D-192: SettingsRepository for backup/restore (mirrors PreferenceStore to app_settings table)
            single { com.confused.anikuta.core.preferences.SettingsRepository(get()) }
            // D-193 Phase 3: UpdatePreferences for the updates settings
            single { com.confused.anikuta.core.preferences.UpdatePreferences(get()) }
            // Task 57 (round 17): Debug page prefs (resolve-list source details + copy button).
            single { com.confused.anikuta.core.preferences.DebugPreferences(get()) }
            // D-432 (round 37 — the app-icon system): the App Icon page prefs
            // (the GitHub catalog cache + the in-app override path).
            single { com.confused.anikuta.core.preferences.AppIconPreferences(get()) }
            // ROUND 151: the home feed's own prefs (the "Airs today" source
            // toggle — library | global).
            single { com.confused.anikuta.core.preferences.HomePreferences(get()) }
            single { com.confused.anikuta.core.preferences.SearchPreferences(get()) } // ROUND 168 (Phase E/G): the search page's appearance

            // ViewModels (app-level)
            viewModelOf(::NotificationsSettingsViewModel)
            viewModelOf(::UpdateCheckLogViewModel)
            viewModelOf(::NotificationsLibraryViewModel)
            viewModelOf(::VideoCachingViewModel) // Video caching settings (test-feature branch)
            viewModelOf(::ProfileViewModel) // Profile page

            // D.2: Download orchestrator + re-resolver (bridges :core:video-resolver + :core:download)
            single { com.confused.anikuta.download.ReResolver(get<com.confused.anikuta.core.videoresolver.VideoResolver>()) }
            // D-149-fix: adapter that bridges HttpDownloader.ReResolver (local fun interface
            // in :core:download) to the app-class ReResolver above. DownloadModule.kt resolves
            // this via getOrNull<HttpDownloader.ReResolver>().
            single<com.confused.anikuta.core.download.HttpDownloader.ReResolver> {
                com.confused.anikuta.download.ReResolverAdapter(get(), get())
            }
            single {
                com.confused.anikuta.download.DownloadOrchestrator(
                    get<com.confused.anikuta.core.videoresolver.VideoResolver>(),
                    get<com.confused.anikuta.core.download.DownloadManager>(),
                    get<com.confused.anikuta.core.download.DownloadPreferences>(),
                )
            }
            // ROUND 106 (WS-D): the player page's download bridge — the
            // extracted handleDownloadEpisode chain, injectable by both
            // player stacks (feature/watch + feature/cs-watch).
            single<com.confused.anikuta.core.download.PlayerDownloadController> {
                com.confused.anikuta.download.AndroidPlayerDownloadController(
                    get<com.confused.anikuta.download.DownloadOrchestrator>(),
                    get<com.confused.anikuta.core.content.ContentRepository>(),
                )
            }
        }
    }
}
