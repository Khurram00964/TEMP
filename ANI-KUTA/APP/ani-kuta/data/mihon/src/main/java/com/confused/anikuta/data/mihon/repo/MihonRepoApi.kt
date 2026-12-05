package com.confused.anikuta.data.mihon.repo

import com.confused.anikuta.core.common.Logger
import com.confused.anikuta.data.mihon.model.MihonExtension
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.ProtoBuf
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.ByteArrayInputStream
import java.util.zip.GZIPInputStream

/**
 * Fetches and parses Mihon extension repo indexes (ROUND 209, Part B).
 *
 * Both wire shapes are supported, sniffed like upstream:
 * - **Modern**: `index.pb` — a gzipped PROTO `NetworkExtensionStore`
 *   (store name/badgeLabel/signingKey/contact/iconUrl + the extension list,
 *   inline at field 101 or fetched from `extensionListUrl` at 102). The
 *   field numbers were verified against the live Keiyoushi index.
 * - **Legacy**: `index.min.json` / `index.json` — a JSON array of
 *   `{name, pkg, apk, lang, code, version, nsfw, sources[{id,lang,name,
 *   baseUrl}]}`; APK/icon URLs synthesized as `<base>/apk/<apk>` and
 *   `<base>/icon/<pkg>.png`, lib version from `version.substringBeforeLast('.')`.
 *
 * Trial order mirrors upstream: legacy index.min.json → legacy index.json →
 * modern index.pb. The store signing key from whichever shape answered is
 * returned alongside the entries so the manager can register it with the
 * trust service (that registration is what makes store installs one-tap).
 *
 * CORE_RULES §20: logged with tag "Anikuta:Data:Mihon:RepoApi".
 */
@OptIn(ExperimentalSerializationApi::class)
class MihonRepoApi(
    private val client: OkHttpClient,
    private val json: Json = Json { ignoreUnknownKeys = true },
) {

    companion object {
        private const val TAG = "Anikuta:Data:Mihon:RepoApi"
    }

    /** One fetched index: the entries + the repo's store signing key ("" if none). */
    data class FetchedIndex(
        val entries: List<MihonExtension.Available>,
        val signingKey: String,
        val storeName: String,
    )

    /**
     * Fetch the full index for [repo]. Returns null on any failure (logged);
     * an empty-but-valid index returns an empty list (verification distinguishes).
     */
    suspend fun fetchExtensions(repo: MihonRepo): FetchedIndex? = withContext(Dispatchers.IO) {
        runCatching {
            // Legacy first (upstream's trial order), modern pb as the fallback.
            fetchBytes(repo.indexMinUrl)?.let { bytes ->
                parseLegacy(bytes, repo.baseUrl)?.let { return@runCatching it }
            }
            fetchBytes(repo.indexUrl)?.let { bytes ->
                parseLegacy(bytes, repo.baseUrl)?.let { return@runCatching it }
            }
            fetchBytes(repo.indexPbUrl)?.let { bytes ->
                parseModern(bytes, repo.baseUrl)?.let { return@runCatching it }
            }
            Logger.w(TAG) { "fetchExtensions: no index at ${repo.baseUrl} (min/json/pb all missing or unparseable)" }
            null
        }.getOrElse { e ->
            Logger.e(TAG, e) { "fetchExtensions failed for ${repo.baseUrl}" }
            null
        }
    }

    /**
     * Verify a candidate repo URL before adding it. Tries legacy then modern;
     * returns the parsed count + store identity, or an honest error.
     */
    suspend fun verifyRepo(baseUrl: String): MihonRepoVerification = withContext(Dispatchers.IO) {
        var cleanUrl = baseUrl.trim()
        cleanUrl = cleanUrl.removeSuffix("/index.pb")
        cleanUrl = cleanUrl.removeSuffix("/index.min.json")
        cleanUrl = cleanUrl.removeSuffix("/index.json")
        cleanUrl = cleanUrl.trimEnd('/')

        if (!cleanUrl.startsWith("http")) {
            return@withContext MihonRepoVerification.Error("URL must start with http:// or https://")
        }

        val repo = MihonRepo(cleanUrl)
        val fetched = fetchExtensions(repo)
            ?: return@withContext MihonRepoVerification.Error(
                "Could not fetch a Mihon index (index.min.json / index.json / index.pb) from $cleanUrl"
            )
        if (fetched.entries.isEmpty()) {
            return@withContext MihonRepoVerification.Error("Repository index is empty")
        }
        val name = fetched.storeName.ifBlank { cleanUrl.substringAfterLast("/").ifEmpty { cleanUrl } }
        MihonRepoVerification.Ok(
            repo = repo.copy(name = name),
            entryCount = fetched.entries.size,
            signingKey = fetched.signingKey,
        )
    }

    // ── Legacy JSON ────────────────────────────────────────────────────────

    private fun parseLegacy(bytes: ByteArray, baseUrl: String): FetchedIndex? {
        val body = runCatching { bytes.decodeToString() }.getOrNull() ?: return null
        val entries = runCatching {
            json.decodeFromString<List<LegacyEntry>>(body)
        }.getOrElse { e ->
            Logger.d(TAG) { "legacy parse declined for $baseUrl: ${e.message}" }
            return null
        }
        val available = entries.mapNotNull { entry ->
            // Only 1.4/1.6 are loadable (upstream's exact-equality gate) —
            // anything else is listed nowhere rather than installed-then-dead.
            val lib = MihonExtension.parseLibVersion(entry.version)
            if (lib !in MihonExtension.SUPPORTED_LIB_VERSIONS) return@mapNotNull null
            MihonExtension.Available(
                name = entry.name,
                pkgName = entry.pkg,
                versionName = entry.version,
                versionCode = entry.code,
                libVersion = lib,
                lang = entry.lang,
                contentWarning = if (entry.nsfw == 1) MihonExtension.WARNING_NSFW else MihonExtension.WARNING_SAFE,
                sources = entry.sources.orEmpty().map { s ->
                    MihonExtension.Available.SourceMetadata(
                        id = s.id,
                        lang = s.lang,
                        name = s.name,
                        baseUrl = s.baseUrl,
                    )
                },
                apkUrl = baseUrl.trimEnd('/') + "/apk/" + entry.apk,
                iconUrl = baseUrl.trimEnd('/') + "/icon/" + entry.pkg + ".png",
                repoUrl = baseUrl,
            )
        }
        return FetchedIndex(available, signingKey = "", storeName = "")
    }

    // ── Modern protobuf ────────────────────────────────────────────────────

    // NOTE: @OptIn is on the CLASS (below), not this function - the field
    // accessors it reads (extensionListBytes etc.) are the members the
    // compiler flagged; the class-level opt-in covers the whole body.
    private fun parseModern(bytes: ByteArray, baseUrl: String): FetchedIndex? {
        val raw = ungzipIfNeeded(bytes)
        val store = runCatching {
            ProtoBuf.decodeFromByteArray(NetworkExtensionStore.serializer(), raw)
        }.getOrElse { e ->
            Logger.d(TAG) { "modern pb parse declined for $baseUrl: ${e.message}" }
            return null
        }
        val listBytes = store.extensionListBytes
            ?: store.extensionListUrl?.let { url -> fetchBytesBlocking(url) }
            ?: return FetchedIndex(
                entries = emptyList(),
                signingKey = store.signingKey.orEmpty(),
                storeName = store.name.orEmpty(),
            )
        val extensionList = runCatching {
            ProtoBuf.decodeFromByteArray(NetworkExtensionList.serializer(), ungzipIfNeeded(listBytes))
        }.getOrElse { e ->
            Logger.d(TAG) { "modern pb extension-list parse declined for $baseUrl: ${e.message}" }
            return null
        }
        val available = extensionList.extensions.mapNotNull { ext ->
            val lib = ext.extensionLib?.trim().orEmpty()
            if (lib !in MihonExtension.SUPPORTED_LIB_VERSIONS) return@mapNotNull null
            MihonExtension.Available(
                name = ext.name.orEmpty(),
                pkgName = ext.packageName.orEmpty(),
                versionName = ext.versionName.orEmpty(),
                versionCode = ext.versionCode ?: 0L,
                libVersion = lib,
                lang = ext.sources?.firstOrNull()?.language,
                contentWarning = when (ext.contentWarning) {
                    2 -> MihonExtension.WARNING_SAFE
                    3 -> MihonExtension.WARNING_MIXED
                    4 -> MihonExtension.WARNING_NSFW
                    else -> MihonExtension.WARNING_SAFE
                },
                sources = ext.sources.orEmpty().map { s ->
                    MihonExtension.Available.SourceMetadata(
                        id = s.id ?: 0L,
                        lang = s.language.orEmpty(),
                        name = s.name.orEmpty(),
                        baseUrl = s.homeUrl.orEmpty(),
                    )
                },
                apkUrl = ext.resources?.apkUrl.orEmpty(),
                iconUrl = ext.resources?.iconUrl.orEmpty(),
                repoUrl = baseUrl,
            )
        }
        return FetchedIndex(
            entries = available,
            signingKey = store.signingKey.orEmpty(),
            storeName = store.name.orEmpty(),
        )
    }

    private fun ungzipIfNeeded(bytes: ByteArray): ByteArray {
        if (bytes.size < 2 || bytes[0] != 0x1f.toByte() || bytes[1] != 0x8b.toByte()) return bytes
        return runCatching {
            GZIPInputStream(ByteArrayInputStream(bytes)).use { it.readBytes() }
        }.getOrDefault(bytes)
    }

    private fun fetchBytes(url: String): ByteArray? = runCatching {
        val request = Request.Builder().url(url).build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) null else response.body?.bytes()
        }
    }.getOrNull()

    private fun fetchBytesBlocking(url: String): ByteArray? = fetchBytes(url)

    // ── Wire DTOs ──────────────────────────────────────────────────────────

    @Serializable
    private data class LegacyEntry(
        val name: String,
        val pkg: String,
        val apk: String,
        val lang: String,
        val code: Long,
        val version: String,
        val nsfw: Int = 0,
        val sources: List<LegacySource>? = null,
    )

    @Serializable
    private data class LegacySource(
        val id: Long,
        val lang: String,
        val name: String,
        val baseUrl: String,
    )

    /**
     * The modern store index (verified against the live Keiyoushi index.pb):
     * name(1), badgeLabel(2), signingKey(3), contact(4), iconUrl(5),
     * extensionList(101, a nested message), extensionListUrl(102).
     */
    @Serializable
    private data class NetworkExtensionStore(
        @kotlinx.serialization.protobuf.ProtoNumber(1) val name: String? = null,
        @kotlinx.serialization.protobuf.ProtoNumber(2) val badgeLabel: String? = null,
        @kotlinx.serialization.protobuf.ProtoNumber(3) val signingKey: String? = null,
        @kotlinx.serialization.protobuf.ProtoNumber(4) val contact: NetworkContact? = null,
        @kotlinx.serialization.protobuf.ProtoNumber(5) val iconUrl: String? = null,
        @kotlinx.serialization.protobuf.ProtoNumber(101) val extensionListBytes: ByteArray? = null,
        @kotlinx.serialization.protobuf.ProtoNumber(102) val extensionListUrl: String? = null,
    )

    @Serializable
    private data class NetworkContact(
        @kotlinx.serialization.protobuf.ProtoNumber(1) val website: String? = null,
        @kotlinx.serialization.protobuf.ProtoNumber(2) val discord: String? = null,
    )

    /** The extension list message: repeated Extension at field 1. */
    @Serializable
    private data class NetworkExtensionList(
        @kotlinx.serialization.protobuf.ProtoNumber(1) val extensions: List<NetworkExtension> = emptyList(),
    )

    @Serializable
    private data class NetworkExtension(
        @kotlinx.serialization.protobuf.ProtoNumber(1) val name: String? = null,
        @kotlinx.serialization.protobuf.ProtoNumber(2) val packageName: String? = null,
        @kotlinx.serialization.protobuf.ProtoNumber(3) val resources: NetworkResources? = null,
        @kotlinx.serialization.protobuf.ProtoNumber(4) val extensionLib: String? = null,
        @kotlinx.serialization.protobuf.ProtoNumber(5) val versionCode: Long? = null,
        @kotlinx.serialization.protobuf.ProtoNumber(6) val versionName: String? = null,
        @kotlinx.serialization.protobuf.ProtoNumber(7) val contentWarning: Int? = null,
        @kotlinx.serialization.protobuf.ProtoNumber(8) val sources: List<NetworkSource>? = null,
    )

    @Serializable
    private data class NetworkResources(
        @kotlinx.serialization.protobuf.ProtoNumber(1) val apkUrl: String? = null,
        @kotlinx.serialization.protobuf.ProtoNumber(2) val iconUrl: String? = null,
    )

    @Serializable
    private data class NetworkSource(
        @kotlinx.serialization.protobuf.ProtoNumber(1) val id: Long? = null,
        @kotlinx.serialization.protobuf.ProtoNumber(2) val name: String? = null,
        @kotlinx.serialization.protobuf.ProtoNumber(3) val language: String? = null,
        @kotlinx.serialization.protobuf.ProtoNumber(4) val homeUrl: String? = null,
    )
}

/** The verification verdict for a candidate repo URL (the add-repo dialog). */
sealed interface MihonRepoVerification {
    data class Ok(
        val repo: MihonRepo,
        val entryCount: Int,
        val signingKey: String,
    ) : MihonRepoVerification

    data class Error(val message: String) : MihonRepoVerification
}
