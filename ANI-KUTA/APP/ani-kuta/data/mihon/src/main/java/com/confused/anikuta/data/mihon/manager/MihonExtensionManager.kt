package com.confused.anikuta.data.mihon.manager

import android.content.Context
import com.confused.anikuta.core.common.Logger
import com.confused.anikuta.core.preferences.AppPreferences
import com.confused.anikuta.core.providerapi.InstallStep
import com.confused.anikuta.data.extension.installer.ExtensionInstallReceiver
import com.confused.anikuta.data.mihon.installer.MihonExtensionInstaller
import com.confused.anikuta.data.mihon.loader.MihonExtensionLoader
import com.confused.anikuta.data.mihon.model.MihonExtension
import com.confused.anikuta.data.mihon.model.MihonLoadResult
import com.confused.anikuta.data.mihon.repo.MihonRepoApi
import com.confused.anikuta.data.mihon.repo.MihonRepoRepository
import com.confused.anikuta.data.mihon.trust.MihonTrustService
import eu.kanade.tachiyomi.source.Source
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock

/**
 * Manages installed Mihon extensions and their sources (ROUND 209, Part B) —
 * the manga twin of `ExtensionManager`, same proven anatomy:
 * - Loads installed extensions on app start (binder-retry guarded).
 * - Reactive state (CORE_RULES §23): installed/untrusted/errored/available.
 * - Trust via [MihonTrustService] (store-signed OR user per-package).
 * - Installs: parallel downloads, system prompts strictly serialized
 *   (the D-642/D-649 doctrine — the prompt-await mutex pattern).
 * - Update checks throttled to once per 30 minutes (D-301).
 *
 * CORE_RULES §20: logged with tag "Anikuta:Data:Mihon:Manager".
 */
class MihonExtensionManager(
    private val context: Context,
    private val trustService: MihonTrustService,
    private val repoRepository: MihonRepoRepository,
    private val repoApi: MihonRepoApi,
    val installer: MihonExtensionInstaller,
    private val appPreferences: AppPreferences,
) {

    companion object {
        private const val TAG = "Anikuta:Data:Mihon:Manager"
        private const val UPDATE_CHECK_THROTTLE_MS = 30L * 60 * 1000
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val loader = MihonExtensionLoader(context, trustService)

    // ── Reactive state (CORE_RULES §23) ─────────────────────────────────────

    private val _installedExtensions = MutableStateFlow<List<MihonExtension.Installed>>(emptyList())
    val installedExtensions: StateFlow<List<MihonExtension.Installed>> = _installedExtensions.asStateFlow()

    private val _untrustedExtensions = MutableStateFlow<List<MihonExtension.Untrusted>>(emptyList())
    val untrustedExtensions: StateFlow<List<MihonExtension.Untrusted>> = _untrustedExtensions.asStateFlow()

    /** Trusted-but-failed-to-load extensions — VISIBLE, never silently dropped. */
    private val _erroredExtensions = MutableStateFlow<List<MihonExtension.Errored>>(emptyList())
    val erroredExtensions: StateFlow<List<MihonExtension.Errored>> = _erroredExtensions.asStateFlow()

    private val _availableExtensions = MutableStateFlow<List<MihonExtension.Available>>(emptyList())
    val availableExtensions: StateFlow<List<MihonExtension.Available>> = _availableExtensions.asStateFlow()

    private val _sources = MutableStateFlow<Map<Long, Source>>(emptyMap())
    val sources: StateFlow<Map<Long, Source>> = _sources.asStateFlow()

    private val _installStates = MutableStateFlow<Map<String, InstallStep>>(emptyMap())
    val installStates: StateFlow<Map<String, InstallStep>> = _installStates.asStateFlow()

    private val installReceiver = ExtensionInstallReceiver(InstallationListener())

    init {
        installReceiver.register(context)
        loadAll()
    }

    // ── Loading ─────────────────────────────────────────────────────────────

    fun loadAll() {
        scope.launch(Dispatchers.IO) {
            Logger.i(TAG) { "Loading all Mihon extensions (background)..." }
            // Same binder-transient guard as the anime manager (round 148):
            // catch + one timed retry; a double failure keeps prior state.
            val results = runCatching {
                loader.loadAll()
            }.recoverCatching { firstError ->
                Logger.w(TAG, firstError) { "Package scan failed (${firstError.javaClass.simpleName}) — retrying once" }
                kotlinx.coroutines.delay(750)
                loader.loadAll()
            }.getOrElse { error ->
                Logger.e(TAG, error) { "Package scan failed twice — keeping the previous Mihon state" }
                emptyList()
            }

            // Backward-compat seed (mirrors the anime manager): first launch
            // with an empty enabled set seeds it with the trusted packages.
            if (appPreferences.enabledMihonExtensions.isEmpty()) {
                val trustedPkgs = results.filterIsInstance<MihonLoadResult.Success>()
                    .map { it.extension.pkgName }.toSet()
                if (trustedPkgs.isNotEmpty()) {
                    appPreferences.enabledMihonExtensions = trustedPkgs
                    Logger.i(TAG) { "Seeded enabledMihonExtensions with ${trustedPkgs.size} trusted package(s)" }
                }
            }

            val trusted = mutableListOf<MihonExtension.Installed>()
            val untrusted = mutableListOf<MihonExtension.Untrusted>()
            val errored = mutableListOf<MihonExtension.Errored>()
            val sourceMap = mutableMapOf<Long, Source>()

            for (result in results) {
                when (result) {
                    is MihonLoadResult.Success -> {
                        val ext = result.extension
                        val enabled = appPreferences.isMihonExtensionEnabled(ext.pkgName)
                        val marked = if (ext.isEnabled != enabled) ext.copy(isEnabled = enabled) else ext
                        trusted.add(marked)
                        if (enabled) {
                            marked.sources.forEach { source ->
                                sourceMap[source.id] = source
                                Logger.d(TAG) { "Registered Mihon source: ${source.name} (id=${source.id})" }
                            }
                        } else {
                            Logger.d(TAG) { "Mihon extension ${marked.name} is trusted but DISABLED — sources not registered" }
                        }
                    }
                    is MihonLoadResult.Untrusted -> {
                        Logger.w(TAG) { "Mihon extension ${result.extension.name} is untrusted" }
                        untrusted.add(result.extension)
                    }
                    is MihonLoadResult.Error -> {
                        Logger.e(TAG) { "Failed to load ${result.packageName}: ${result.message}" }
                        errored.add(result.toErrored())
                    }
                    is MihonLoadResult.UnrecognizedExtension -> Unit
                }
            }

            _installedExtensions.value = trusted
            _untrustedExtensions.value = untrusted
            _erroredExtensions.value = errored
            _sources.value = sourceMap

            val seenPkgs = trusted.map { it.pkgName } + untrusted.map { it.pkgName }
            if (seenPkgs.isNotEmpty()) {
                _installStates.update { states ->
                    val cleared = states.filterKeys { it !in seenPkgs }
                    if (cleared.size != states.size) cleared else states
                }
            }
            updateInstalledStatuses()
            Logger.i(TAG) {
                "Loaded ${trusted.size} trusted (${sourceMap.size} sources), ${untrusted.size} untrusted, ${errored.size} errored"
            }
        }
    }

    /**
     * Fetch failures of the last [findAvailableExtensions] sweep, keyed by
     * repo base URL — so a repo that cannot be read shows its reason in the
     * Available section instead of an indistinguishable empty list
     * (ROUND 211: "nothing fails silently").
     */
    private val _repoFetchErrors = MutableStateFlow<Map<String, String>>(emptyMap())
    val repoFetchErrors: StateFlow<Map<String, String>> = _repoFetchErrors.asStateFlow()

    /**
     * ROUND 212: entries dropped by the lib 1.4/1.6 gate in the last sweep
     * (the section renders the count — "not showing me all of them" must
     * never diverge silently again).
     */
    private val _unsupportedLibCount = MutableStateFlow(0)
    val unsupportedLibCount: StateFlow<Int> = _unsupportedLibCount.asStateFlow()

    /** Fetch available extensions from all configured repos; register store keys. */
    suspend fun findAvailableExtensions() {
        Logger.i(TAG) { "Finding available Mihon extensions..." }
        val all = mutableListOf<MihonExtension.Available>()
        val errors = mutableMapOf<String, String>()
        var unsupportedTotal = 0
        for (repo in repoRepository.getAll()) {
            val fetched = runCatching { repoApi.fetchExtensions(repo) }
                .getOrElse { e ->
                    Logger.e(TAG, e) { "Failed to fetch from ${repo.baseUrl}" }
                    errors[repo.baseUrl] = "Couldn't reach the repository (${e.javaClass.simpleName})"
                    null
                }
            if (fetched == null) {
                if (repo.baseUrl !in errors) {
                    errors[repo.baseUrl] = "Couldn't read the repository index"
                }
                continue
            }
            // The store signing key is what makes this repo's installs
            // load without a per-package prompt (Part B trust tier 1).
            if (fetched.signingKey.isNotBlank()) {
                trustService.registerStoreSigningKey(repo.baseUrl, fetched.signingKey)
            }
            unsupportedTotal += fetched.unsupportedLibCount
            all += fetched.entries
        }
        val deduped = all.distinctBy { it.pkgName }
        _availableExtensions.value = deduped
        _repoFetchErrors.value = errors
        _unsupportedLibCount.value = unsupportedTotal
        updateInstalledStatuses()
        Logger.i(TAG) { "Found ${deduped.size} available Mihon extensions ($unsupportedTotal skipped: unsupported lib)" }
    }

    private fun updateInstalledStatuses() {
        val available = _availableExtensions.value
        if (available.isEmpty()) return
        val availableByPkg = available.associateBy { it.pkgName }
        var changed = false
        val updated = _installedExtensions.value.map { installed ->
            val av = availableByPkg[installed.pkgName]
            val hasUpdate = av != null && (av.versionCode > installed.versionCode)
            if (installed.hasUpdate == hasUpdate) {
                installed
            } else {
                changed = true
                installed.copy(hasUpdate = hasUpdate)
            }
        }
        if (changed) _installedExtensions.value = updated
    }

    // ── Trust ───────────────────────────────────────────────────────────────

    fun trustExtension(extension: MihonExtension.Untrusted) {
        Logger.i(TAG) { "Trusting Mihon extension: ${extension.name} (pkg: ${extension.pkgName})" }
        trustService.trust(extension.pkgName)
        appPreferences.enableMihonExtension(extension.pkgName)
        _untrustedExtensions.value = _untrustedExtensions.value.filter { it.pkgName != extension.pkgName }
        scope.launch(Dispatchers.Default) {
            applyLoadResult(loader.loadExtension(extension.pkgName))
        }
    }

    private fun applyLoadResult(result: MihonLoadResult) {
        when (result) {
            is MihonLoadResult.Success -> {
                val installed = result.extension.copy(isEnabled = true)
                _installedExtensions.value = _installedExtensions.value
                    .filter { it.pkgName != installed.pkgName } + installed
                _erroredExtensions.value = _erroredExtensions.value.filter { it.pkgName != installed.pkgName }
                val sourceMap = _sources.value.toMutableMap()
                installed.sources.forEach { source -> sourceMap[source.id] = source }
                _sources.value = sourceMap
                updateInstalledStatuses()
            }
            is MihonLoadResult.Error -> {
                Logger.e(TAG) { "Mihon extension ${result.packageName} failed to load: ${result.message}" }
                val errored = result.toErrored()
                _erroredExtensions.value = _erroredExtensions.value
                    .filter { it.pkgName != errored.pkgName } + errored
                _installedExtensions.value = _installedExtensions.value.filter { it.pkgName != errored.pkgName }
            }
            is MihonLoadResult.Untrusted -> {
                _untrustedExtensions.value = _untrustedExtensions.value + result.extension
            }
            is MihonLoadResult.UnrecognizedExtension -> Unit
        }
    }

    fun retryExtension(extension: MihonExtension.Errored) {
        Logger.i(TAG) { "Retrying Mihon extension: ${extension.name} (pkg: ${extension.pkgName})" }
        scope.launch(Dispatchers.Default) {
            applyLoadResult(loader.loadExtension(extension.pkgName))
        }
    }

    private fun MihonLoadResult.Error.toErrored(): MihonExtension.Errored = MihonExtension.Errored(
        name = name,
        pkgName = packageName,
        versionName = "",
        versionCode = 0L,
        libVersion = "",
        message = message,
    )

    fun untrustExtension(extension: MihonExtension) {
        Logger.i(TAG) { "Untrusting Mihon: ${extension.name} (pkg: ${extension.pkgName})" }
        trustService.revoke(extension.pkgName)
        appPreferences.disableMihonExtension(extension.pkgName)
        _installedExtensions.value = _installedExtensions.value.filter { it.pkgName != extension.pkgName }
        _erroredExtensions.value = _erroredExtensions.value.filter { it.pkgName != extension.pkgName }
        val sourceMap = _sources.value.toMutableMap()
        (extension as? MihonExtension.Installed)?.sources?.forEach { source -> sourceMap.remove(source.id) }
        _sources.value = sourceMap
        loadAll()
    }

    // ── Per-package / per-source enable ─────────────────────────────────────

    fun enableExtension(pkgName: String) {
        Logger.i(TAG) { "Enabling Mihon extension: $pkgName" }
        appPreferences.enableMihonExtension(pkgName)
        val ext = _installedExtensions.value.find { it.pkgName == pkgName } ?: return
        if (ext.isEnabled) return
        _installedExtensions.value = _installedExtensions.value.map {
            if (it.pkgName == pkgName) it.copy(isEnabled = true) else it
        }
        val sourceMap = _sources.value.toMutableMap()
        ext.sources.forEach { source -> sourceMap[source.id] = source }
        _sources.value = sourceMap
    }

    fun disableExtension(pkgName: String) {
        Logger.i(TAG) { "Disabling Mihon extension: $pkgName" }
        appPreferences.disableMihonExtension(pkgName)
        val ext = _installedExtensions.value.find { it.pkgName == pkgName } ?: return
        if (!ext.isEnabled) return
        _installedExtensions.value = _installedExtensions.value.map {
            if (it.pkgName == pkgName) it.copy(isEnabled = false) else it
        }
        val sourceMap = _sources.value.toMutableMap()
        ext.sources.forEach { source -> sourceMap.remove(source.id) }
        _sources.value = sourceMap
    }

    fun enableSource(sourceId: Long) {
        val ext = _installedExtensions.value.find { e -> e.sources.any { it.id == sourceId } } ?: return
        val source = ext.sources.find { it.id == sourceId } ?: return
        val sourceMap = _sources.value.toMutableMap()
        sourceMap[sourceId] = source
        _sources.value = sourceMap
    }

    fun disableSource(sourceId: Long) {
        val sourceMap = _sources.value.toMutableMap()
        sourceMap.remove(sourceId)
        _sources.value = sourceMap
    }

    // ── Install (parallel downloads, serialized prompts — D-649 doctrine) ───

    private val pendingInstallResults =
        java.util.concurrent.ConcurrentHashMap<String, kotlinx.coroutines.CompletableDeferred<InstallStep>>()
    private val promptAnswerTimeoutMs = 5L * 60 * 1000
    private val installMutex = kotlinx.coroutines.sync.Mutex()

    fun installExtension(extension: MihonExtension.Available): Flow<InstallStep> {
        val active = _installStates.value[extension.pkgName]
        if (active is InstallStep.Pending || active is InstallStep.Downloading || active is InstallStep.Installing) {
            return kotlinx.coroutines.flow.flowOf()
        }
        return flow {
            val activeNow = _installStates.value[extension.pkgName]
            if (activeNow is InstallStep.Pending || activeNow is InstallStep.Downloading || activeNow is InstallStep.Installing) {
                return@flow
            }
            setInstallState(extension.pkgName, InstallStep.Pending)
            emit(InstallStep.Pending)
            var tempFile: java.io.File? = null
            try {
                tempFile = installer.downloadToTemp(extension.apkUrl, extension) { progress ->
                    val step = if (progress >= 0) InstallStep.Downloading(progress) else InstallStep.Downloading(-1)
                    setInstallState(extension.pkgName, step)
                    emit(step)
                }
                if (tempFile == null) {
                    setInstallState(extension.pkgName, InstallStep.Error)
                    emit(InstallStep.Error)
                    return@flow
                }
                val result = dispatchAndAwaitInstall(extension, tempFile)
                setInstallState(extension.pkgName, result)
                emit(result)
            } catch (e: kotlinx.coroutines.CancellationException) {
                setInstallState(extension.pkgName, InstallStep.Idle)
                if (pendingInstallResults[extension.pkgName] == null) {
                    tempFile?.delete()
                }
                throw e
            }
        }.flowOn(Dispatchers.IO)
    }

    private suspend fun dispatchAndAwaitInstall(
        extension: MihonExtension.Available,
        tempFile: java.io.File,
    ): InstallStep {
        setInstallState(extension.pkgName, InstallStep.Installing)
        return installMutex.withLock {
            val deferred = kotlinx.coroutines.CompletableDeferred<InstallStep>()
            pendingInstallResults[extension.pkgName] = deferred
            try {
                installer.dispatchInstall(tempFile, extension)
                val answer = kotlinx.coroutines.withTimeoutOrNull(promptAnswerTimeoutMs) {
                    deferred.await()
                }
                if (answer == null) {
                    Logger.w(TAG) {
                        "Install prompt for ${extension.pkgName} was never answered " +
                            "(${promptAnswerTimeoutMs / 1000}s) — moving on"
                    }
                    return@withLock InstallStep.Error
                }
                return@withLock answer
            } finally {
                pendingInstallResults.remove(extension.pkgName)
            }
        }
    }

    sealed interface BatchInstallEvent {
        data class ItemDone(val pkgName: String, val name: String, val step: InstallStep) : BatchInstallEvent
        data class Finished(val installed: Int, val failed: List<String>, val aborted: Boolean) : BatchInstallEvent
    }

    fun installExtensionsBatch(extensions: List<MihonExtension.Available>): Flow<BatchInstallEvent> = flow {
        if (extensions.isEmpty()) return@flow
        val targets = extensions.filter { ext ->
            val active = _installStates.value[ext.pkgName]
            active !is InstallStep.Pending && active !is InstallStep.Downloading && active !is InstallStep.Installing
        }
        if (targets.isEmpty()) {
            emit(BatchInstallEvent.Finished(0, emptyList(), aborted = false))
            return@flow
        }
        targets.forEach { setInstallState(it.pkgName, InstallStep.Pending) }

        data class Downloaded(val ext: MihonExtension.Available, val file: java.io.File?)
        val downloads = coroutineScope {
            targets.map { ext ->
                async(Dispatchers.IO) {
                    val file = installer.downloadToTemp(ext.apkUrl, ext) { progress ->
                        val step = if (progress >= 0) InstallStep.Downloading(progress) else InstallStep.Downloading(-1)
                        setInstallState(ext.pkgName, step)
                    }
                    if (file == null) setInstallState(ext.pkgName, InstallStep.Error)
                    Downloaded(ext, file)
                }
            }.map { it.await() }
        }
        val failed = mutableListOf<String>()
        downloads.filter { it.file == null }.forEach { failed += it.ext.name }
        val toInstall = downloads.filter { it.file != null }

        var installed = 0
        var aborted = false
        val dispatchedPkgs = mutableSetOf<String>()
        try {
            for (item in toInstall) {
                val result = dispatchAndAwaitInstall(item.ext, item.file!!)
                dispatchedPkgs += item.ext.pkgName
                emit(BatchInstallEvent.ItemDone(item.ext.pkgName, item.ext.name, result))
                when (result) {
                    is InstallStep.Installed -> installed++
                    is InstallStep.Error -> failed += item.ext.name
                    is InstallStep.Idle -> {
                        aborted = true
                        Logger.i(TAG) {
                            "Batch install aborted by the user at ${item.ext.pkgName} " +
                                "(${toInstall.size - dispatchedPkgs.size} left untouched)"
                        }
                        break
                    }
                    else -> Unit
                }
            }
        } finally {
            toInstall.forEach { item ->
                if (item.ext.pkgName !in dispatchedPkgs) {
                    item.file?.delete()
                    setInstallState(item.ext.pkgName, InstallStep.Idle)
                }
            }
        }
        emit(BatchInstallEvent.Finished(installed, failed.toList(), aborted))
    }.flowOn(Dispatchers.IO)

    fun cancelInstallWork() {
        val active = _installStates.value.filterValues { step ->
            step is InstallStep.Pending || step is InstallStep.Downloading || step is InstallStep.Installing
        }
        if (active.isNotEmpty()) {
            Logger.i(TAG) { "cancelInstallWork: resetting ${active.size} in-flight Mihon install state(s)" }
            _installStates.update { it - active.keys }
        }
        installer.sweepAbandonedTempApks()
    }

    private fun setInstallState(pkgName: String, step: InstallStep) {
        _installStates.update { it + (pkgName to step) }
    }

    /**
     * Terminal install results — routed from the SHARED install service by
     * package name. The Mihon manager completes its own pending prompts;
     * the anime manager does the same for its packages (names never collide
     * across ecosystems in practice, and each removes only its own entry).
     */
    fun onInstallResult(pkgName: String, step: InstallStep) {
        if (step is InstallStep.Installed || step is InstallStep.Error || step is InstallStep.Idle) {
            setInstallState(pkgName, step)
            installer.onInstallSettled(pkgName)
            pendingInstallResults.remove(pkgName)?.complete(step)
            if (step is InstallStep.Installed) {
                Logger.i(TAG) { "Mihon install succeeded for $pkgName — triggering refresh (loadAll)" }
                loadAll()
            }
        }
    }

    fun uninstallExtension(extension: MihonExtension) {
        installer.uninstallApk(extension.pkgName)
    }

    // ── Update checking ─────────────────────────────────────────────────────

    enum class UpdateCheckState { Idle, Checking }

    private val _updateCheckState = MutableStateFlow(UpdateCheckState.Idle)
    val updateCheckState: StateFlow<UpdateCheckState> = _updateCheckState.asStateFlow()

    @Volatile
    private var lastUpdateCheckAtMs: Long = 0L
    private val updateCheckInFlight = java.util.concurrent.atomic.AtomicBoolean(false)

    fun checkForUpdates(force: Boolean = false) {
        val now = System.currentTimeMillis()
        if (!force && now - lastUpdateCheckAtMs < UPDATE_CHECK_THROTTLE_MS) {
            Logger.d(TAG) { "Mihon update check throttled (${now - lastUpdateCheckAtMs}ms ago)" }
            return
        }
        if (!updateCheckInFlight.compareAndSet(false, true)) {
            Logger.d(TAG) { "Mihon update check already in flight" }
            return
        }
        scope.launch(Dispatchers.IO) {
            _updateCheckState.value = UpdateCheckState.Checking
            try {
                runCatching { findAvailableExtensions() }
                    .onFailure { Logger.e(TAG, it) { "Mihon update check crashed" } }
                lastUpdateCheckAtMs = System.currentTimeMillis()
            } finally {
                updateCheckInFlight.set(false)
                _updateCheckState.value = UpdateCheckState.Idle
            }
        }
    }

    fun getSource(id: Long): Source? = _sources.value[id]

    fun getAllSources(): List<Source> = _sources.value.values.toList()

    fun reload() {
        Logger.i(TAG) { "Reloading Mihon extensions..." }
        loadAll()
    }

    private inner class InstallationListener : ExtensionInstallReceiver.Listener {
        override fun onPackageChanged(pkgName: String) {
            Logger.i(TAG) { "Package changed: $pkgName — re-scanning Mihon" }
            loadAll()
        }
    }
}
