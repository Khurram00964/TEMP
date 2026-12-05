package com.confused.anikuta.data.mihon.loader

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import com.confused.anikuta.core.common.Logger
import com.confused.anikuta.data.mihon.model.MihonExtension
import com.confused.anikuta.data.mihon.model.MihonLoadResult
import com.confused.anikuta.data.mihon.trust.MihonTrustService
import dalvik.system.PathClassLoader
import eu.kanade.tachiyomi.source.Source
import eu.kanade.tachiyomi.source.SourceFactory
import java.security.MessageDigest

/**
 * Loads Mihon/Tachiyomi manga extensions installed on the device (ROUND 209,
 * Part B) — the manga twin of `ExtensionLoader`, same proven anatomy:
 *
 * 1. Query [PackageManager] for packages declaring the `tachiyomi.extension`
 *    feature (the upstream marker — NOT `tachiyomi.animeextension`).
 * 2. SHA-256 the signing certs → [MihonTrustService] (store-signed OR
 *    user-trusted per package; unsigned = refused).
 * 3. **Parent-first** [PathClassLoader] (host stdlib/okhttp/source-api win —
 *    the D-294 invariant, shared with the anime loader).
 * 4. Lib gate: Mihon's contract is EXACT float equality ("1.4"/"1.6") —
 *    anything else loads as an honest [MihonLoadResult.Error] with reason
 *    UnsupportedLibVersion (never a silent vanish).
 * 5. Instantiate each declared class (`.relative` entries resolve against
 *    the package name; `Source` used directly, `SourceFactory` flattened).
 *
 * CORE_RULES §20: logged with tag "Anikuta:Data:Mihon:Loader".
 */
class MihonExtensionLoader(
    private val context: Context,
    private val trustService: MihonTrustService,
) {

    companion object {
        private const val TAG = "Anikuta:Data:Mihon:Loader"

        /** The `<uses-feature>` name that marks a package as a Mihon extension. */
        private const val EXTENSION_FEATURE = "tachiyomi.extension"

        /** Meta-data key listing source class FQCNs (semicolon-separated). */
        private const val METADATA_SOURCE_CLASS = "tachiyomi.extension.class"

        /** Meta-data key for the modern lib version string ("1.4"/"1.6"). */
        private const val METADATA_LIB_VERSION = "tachiyomix.extensionLib"

        /** Meta-data key for the content warning (1 = mixed, 2 = nsfw). */
        private const val METADATA_CONTENT_WARNING = "tachiyomix.contentWarning"

        /** Legacy meta-data key for the NSFW flag (1 = NSFW). */
        private const val METADATA_NSFW_LEGACY = "tachiyomi.extension.nsfw"
    }

    /** Load every installed Mihon extension. Caller partitions the results. */
    fun loadAll(): List<MihonLoadResult> {
        Logger.i(TAG) { "Loading all Mihon extensions..." }
        val flags = packageQueryFlags()
        val installedPkgs = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.packageManager.getInstalledPackages(PackageManager.PackageInfoFlags.of(flags.toLong()))
        } else {
            @Suppress("DEPRECATION")
            context.packageManager.getInstalledPackages(flags)
        }
        val extPkgs = installedPkgs.filter { isPackageAMihonExtension(it) }
        Logger.i(TAG) { "Found ${extPkgs.size} Mihon extension packages" }
        return extPkgs.map { pkg -> loadExtension(pkg.packageName) }
    }

    /** Load a single extension by package name. */
    fun loadExtension(packageName: String): MihonLoadResult {
        Logger.d(TAG) { "Loading Mihon extension: $packageName" }
        val packageInfo = try {
            val flags = packageQueryFlags()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(flags.toLong()))
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(packageName, flags)
            }
        } catch (e: PackageManager.NameNotFoundException) {
            Logger.w(TAG) { "Mihon extension package not found: $packageName" }
            return MihonLoadResult.Error(packageName, "Package not found")
        }
        if (!isPackageAMihonExtension(packageInfo)) {
            return MihonLoadResult.UnrecognizedExtension
        }
        return loadExtensionInternal(packageInfo)
    }

    private fun loadExtensionInternal(packageInfo: PackageInfo): MihonLoadResult {
        val pkgName = packageInfo.packageName
        val appInfo = packageInfo.applicationInfo!!
        val packageManager = context.packageManager
        val rawName = packageManager.getApplicationLabel(appInfo).toString()
        val extName = rawName.substringAfter("Tachiyomi: ").substringAfter("Mihon: ")
        val versionName = packageInfo.versionName ?: run {
            Logger.w(TAG) { "Missing versionName for $pkgName" }
            return MihonLoadResult.Error(pkgName, "Missing versionName")
        }
        val versionCode = getLongVersionCode(packageInfo)

        // Lib version: the modern tachiyomix meta wins; fall back to parsing
        // versionName ("1.6.18" -> "1.6") — exactly upstream's rule.
        val libVersion = appInfo.metaData?.getString(METADATA_LIB_VERSION)
            ?: MihonExtension.parseLibVersion(versionName)

        // Signature fingerprints (security — a Mihon extension must be signed).
        val signatureFingerprints = getSignatures(packageInfo)
        if (signatureFingerprints.isNullOrEmpty()) {
            Logger.w(TAG) { "Package $pkgName isn't signed (Unsigned)" }
            return MihonLoadResult.Error(pkgName, "Package not signed", extName)
        }

        // Content warning from manifest metadata (read BEFORE the trust gate,
        // like the anime loader's nsfw flag — untrusted rows carry it too).
        val contentWarning = appInfo.metaData?.getInt(METADATA_CONTENT_WARNING, -1)?.takeIf { it >= 0 }
            ?: if (appInfo.metaData?.getInt(METADATA_NSFW_LEGACY, 0) == 1) {
                MihonExtension.WARNING_NSFW
            } else {
                MihonExtension.WARNING_SAFE
            }

        // Trust gate — per-package user trust OR a registered store's signing
        // key (the upstream model). Untrusted packages are NEVER classloaded.
        if (!trustService.isTrusted(pkgName, signatureFingerprints)) {
            Logger.w(TAG) { "Mihon extension $pkgName is untrusted (fingerprints: $signatureFingerprints)" }
            val icon = runCatching { appInfo.loadIcon(packageManager) }.getOrNull()
            return MihonLoadResult.Untrusted(
                MihonExtension.Untrusted(
                    name = extName,
                    pkgName = pkgName,
                    versionName = versionName,
                    versionCode = versionCode,
                    libVersion = libVersion,
                    signatureHash = signatureFingerprints.first(),
                    icon = icon,
                    lang = parseLangFromPackageName(pkgName),
                    contentWarning = contentWarning,
                )
            )
        }

        // The lib gate: exact equality with 1.4/1.6 (upstream refuses
        // anything else). Honest Errored row, never a silent drop.
        if (libVersion !in MihonExtension.SUPPORTED_LIB_VERSIONS) {
            val reason = "UnsupportedLibVersion: lib $libVersion (supported: 1.4, 1.6)"
            Logger.w(TAG) { "$reason for $extName ($pkgName)" }
            return MihonLoadResult.Error(pkgName, reason, extName)
        }

        val sourceClassName = appInfo.metaData?.getString(METADATA_SOURCE_CLASS)
            ?: run {
                Logger.w(TAG) { "No source class metadata for $pkgName (Malformed)" }
                return MihonLoadResult.Error(pkgName, "Malformed: no source class metadata", extName)
            }

        // Parent-first classloader — host stdlib/source-api always win.
        val classLoader = try {
            PathClassLoader(appInfo.sourceDir, appInfo.nativeLibraryDir, context.classLoader)
        } catch (e: Exception) {
            Logger.e(TAG, e) { "Failed to create classloader for $pkgName" }
            return MihonLoadResult.Error(pkgName, "Classloader error: ${e.message}", extName)
        }

        val sources = mutableListOf<Source>()
        val failures = mutableListOf<String>()
        sourceClassName.split(";").map { it.trim() }.filter { it.isNotEmpty() }.forEach { fqcn ->
            val resolved = if (fqcn.startsWith(".")) pkgName + fqcn else fqcn
            when (val result = instantiateSource(resolved, classLoader, extName)) {
                is SourceInstantiation.Success -> sources.addAll(result.sources)
                is SourceInstantiation.Failure -> failures.add(result.reason)
            }
        }

        if (sources.isEmpty()) {
            val reason = if (failures.isNotEmpty()) failures.joinToString("; ") else "No source classes declared"
            Logger.w(TAG) { "No sources instantiated from $pkgName: $reason" }
            return MihonLoadResult.Error(pkgName, reason, extName)
        }

        val icon = runCatching { appInfo.loadIcon(packageManager) }.getOrNull()
        val lang = sources.map { it.lang }
            .filter { it.isNotBlank() }
            .groupingBy { it }
            .eachCount()
            .maxByOrNull { it.value }?.key
            ?: sources.firstOrNull()?.lang?.takeIf { it.isNotBlank() }
        val extension = MihonExtension.Installed(
            name = extName,
            pkgName = pkgName,
            versionName = versionName,
            versionCode = versionCode,
            libVersion = libVersion,
            lang = lang,
            contentWarning = contentWarning,
            sources = sources,
            icon = icon,
            signatureHash = signatureFingerprints.first(),
        )
        Logger.i(TAG) { "Loaded: ${extension.name} v${extension.versionName} (${sources.size} sources)" }
        return MihonLoadResult.Success(extension)
    }

    private fun isPackageAMihonExtension(pkgInfo: PackageInfo): Boolean {
        return pkgInfo.reqFeatures.orEmpty().any { it.name == EXTENSION_FEATURE }
    }

    /**
     * Best-effort language parse for an untrusted extension's row (its classes
     * are never loaded, so `Source.lang` is unreachable by design) — the
     * manga twin of the anime loader's convention:
     * `eu.kanade.tachiyomi.extension.<lang>.<id>` (with `all` for multi-lang).
     */
    private fun parseLangFromPackageName(pkgName: String): String? {
        val parts = pkgName.split('.')
        val marker = parts.indexOfLast {
            it == "extension" || it == "mangaextension" || it == "extensions"
        }
        if (marker in 0 until parts.size - 2) {
            parts[marker + 1].takeIf(::isPlausibleLanguageTag)?.let { return it }
        }
        return null
    }

    private fun isPlausibleLanguageTag(candidate: String): Boolean =
        candidate.isNotEmpty() && candidate.length <= 8 && candidate.all { it.isLetter() }

    private sealed interface SourceInstantiation {
        data class Success(val sources: List<Source>) : SourceInstantiation
        data class Failure(val reason: String) : SourceInstantiation
    }

    private fun instantiateSource(fqcn: String, classLoader: ClassLoader, extName: String): SourceInstantiation {
        return try {
            val clazz = Class.forName(fqcn, false, classLoader)
            when {
                SourceFactory::class.java.isAssignableFrom(clazz) -> {
                    val factory = clazz.getDeclaredConstructor().newInstance() as SourceFactory
                    SourceInstantiation.Success(factory.createSources())
                }
                Source::class.java.isAssignableFrom(clazz) -> {
                    SourceInstantiation.Success(listOf(clazz.getDeclaredConstructor().newInstance() as Source))
                }
                else -> {
                    Logger.w(TAG) { "Class $fqcn in $extName is neither Source nor SourceFactory" }
                    SourceInstantiation.Failure("$fqcn is not a Source")
                }
            }
        } catch (e: Throwable) {
            // Catch Throwable (not Exception) — binary-incompat throws
            // NoClassDefFoundError (an Error), which must not kill the load.
            Logger.e(TAG, e) { "Failed to instantiate $fqcn in $extName: ${e.message}" }
            SourceInstantiation.Failure(
                "$fqcn: ${e.javaClass.simpleName}${if (!e.message.isNullOrBlank()) ": ${e.message}" else ""}"
            )
        }
    }

    /** SHA-256 hex digests of the signing certs (history + current signers). */
    private fun getSignatures(pkgInfo: PackageInfo): List<String>? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val signingInfo = pkgInfo.signingInfo ?: return null
            val certs = if (signingInfo.hasMultipleSigners()) {
                signingInfo.apkContentsSigners
            } else {
                signingInfo.signingCertificateHistory
            }
            certs?.map { sha256(it.toByteArray()) }
        } else {
            @Suppress("DEPRECATION")
            pkgInfo.signatures?.map { sha256(it.toByteArray()) }
        }
    }

    private fun sha256(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString("") { "%02x".format(it) }
    }

    private fun packageQueryFlags(): Int =
        PackageManager.GET_CONFIGURATIONS or
            PackageManager.GET_META_DATA or
            PackageManager.GET_SIGNATURES or
            (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) PackageManager.GET_SIGNING_CERTIFICATES else 0)

    private fun getLongVersionCode(pkgInfo: PackageInfo): Long =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) pkgInfo.longVersionCode
        else @Suppress("DEPRECATION") pkgInfo.versionCode.toLong()
}
