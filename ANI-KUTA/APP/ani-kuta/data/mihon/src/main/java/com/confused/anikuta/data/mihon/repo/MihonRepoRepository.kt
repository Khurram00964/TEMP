package com.confused.anikuta.data.mihon.repo

import android.content.Context
import com.confused.anikuta.core.common.Logger
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.Json

/**
 * CRUD for [MihonRepo] rows, backed by SharedPreferences (ROUND 209, Part B)
 * — the manga twin of `ExtensionRepoRepository`, same contract: deliberately
 * NOT SQLDelight, a live [StateFlow] for the UI, a [refresh] for the backup
 * restore bridge (which writes the prefs store behind this object's back).
 *
 * CORE_RULES §20: logged with tag "Anikuta:Data:Mihon:RepoRepo".
 */
class MihonRepoRepository(context: Context) {

    companion object {
        private const val TAG = "Anikuta:Data:Mihon:RepoRepo"
        private const val PREFS_NAME = "anikuta_mihon_repos"
        private const val KEY_REPOS = "repos_json"
    }

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true; prettyPrint = false }

    private val _repos = MutableStateFlow<List<MihonRepo>>(loadAll())
    val repos: StateFlow<List<MihonRepo>> = _repos.asStateFlow()

    fun getAll(): List<MihonRepo> = _repos.value

    fun getRepo(baseUrl: String): MihonRepo? =
        _repos.value.firstOrNull { it.baseUrl == baseUrl }

    fun insert(repo: MihonRepo): Boolean {
        if (_repos.value.any { it.baseUrl == repo.baseUrl }) {
            Logger.w(TAG) { "Mihon repo already exists: ${repo.baseUrl}" }
            return false
        }
        val updated = _repos.value + repo
        persist(updated)
        Logger.i(TAG) { "Inserted Mihon repo: ${repo.name} (${repo.baseUrl})" }
        return true
    }

    fun delete(baseUrl: String): Boolean {
        val updated = _repos.value.filterNot { it.baseUrl == baseUrl }
        if (updated.size == _repos.value.size) return false
        persist(updated)
        Logger.i(TAG) { "Deleted Mihon repo: $baseUrl" }
        return true
    }

    /** Re-reads the store after an out-of-band write (the backup restore). */
    fun refresh() {
        val reloaded = loadAll()
        _repos.value = reloaded
        Logger.i(TAG) { "Mihon repo store refreshed from prefs: ${reloaded.size} repo(s)" }
    }

    fun setHidden(baseUrl: String, hidden: Boolean): Boolean {
        val target = _repos.value.firstOrNull { it.baseUrl == baseUrl } ?: return false
        persist(_repos.value.map { if (it.baseUrl == baseUrl) it.copy(hidden = hidden) else it })
        Logger.i(TAG) { "Mihon repo ${target.name} (${baseUrl}) hidden=$hidden" }
        return true
    }

    private fun persist(repos: List<MihonRepo>) {
        val jsonStr = json.encodeToString(
            kotlinx.serialization.builtins.ListSerializer(MihonRepo.serializer()),
            repos,
        )
        prefs.edit().putString(KEY_REPOS, jsonStr).apply()
        _repos.value = repos
    }

    private fun loadAll(): List<MihonRepo> {
        val jsonStr = prefs.getString(KEY_REPOS, null) ?: return emptyList()
        return runCatching {
            json.decodeFromString(
                kotlinx.serialization.builtins.ListSerializer(MihonRepo.serializer()),
                jsonStr,
            )
        }.getOrElse { e ->
            Logger.e(TAG, e) { "Failed to load Mihon repos from prefs" }
            emptyList()
        }
    }
}
