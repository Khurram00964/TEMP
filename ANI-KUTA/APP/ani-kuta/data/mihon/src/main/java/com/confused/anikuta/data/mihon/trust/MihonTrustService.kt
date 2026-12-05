package com.confused.anikuta.data.mihon.trust

import com.confused.anikuta.core.common.Logger
import com.confused.anikuta.core.preferences.PreferenceStore

/**
 * Trust for Mihon extensions (ROUND 209, Part B) — upstream's two-tier model:
 *
 * 1. **Store trust (automatic):** the extension's signing-cert SHA-256 matches
 *    a registered store's `signingKey` (from the fetched repo index). Mihon
 *    registers the store with its key; an APK signed by that key is trusted
 *    without a prompt. This is what makes Keiyoushi installs one tap.
 * 2. **User trust (per package):** the user tapped Trust on this exact package
 *    (persisted per-package like the anime ecosystem's TrustService).
 *
 * Either tier loads the extension. Revoke drops the user tier; store trust
 * can be withdrawn by removing/editing the repo (and re-verified on every
 * index refresh — [registerStoreSigningKey] replaces per repo URL).
 *
 * CORE_RULES §20: logged with tag "Anikuta:Data:Mihon:Trust".
 */
class MihonTrustService(
    private val store: PreferenceStore,
) {

    companion object {
        private const val TAG = "Anikuta:Data:Mihon:Trust"
        private const val KEY_TRUSTED_PACKAGES = "trusted_mihon_packages"
        private const val KEY_STORE_KEYS = "mihon_store_signing_keys"
        private const val SEPARATOR = ","
        private const val ENTRY_SEPARATOR = ";"
        private const val KV_SEPARATOR = "="
    }

    private val trustedPackages: MutableSet<String> by lazy {
        store.getString(KEY_TRUSTED_PACKAGES, "")
            .split(SEPARATOR)
            .filter { it.isNotEmpty() }
            .toMutableSet()
    }

    // repoUrl -> signingKey (lowercase hex). Persisted as "url=key;url=key".
    private val storeKeys: MutableMap<String, String> by lazy {
        parseStoreKeys(store.getString(KEY_STORE_KEYS, ""))
    }

    /**
     * Trust check: user-trusted package, or any registered store's signing
     * key among the package's fingerprints (signing rotation stays trusted
     * if EITHER the current or a historical cert matches a store key).
     */
    fun isTrusted(pkgName: String?, fingerprints: List<String>?): Boolean {
        val byUser = pkgName != null && pkgName in trustedPackages
        val byStore = !fingerprints.isNullOrEmpty() &&
            fingerprints.any { fp -> fp.lowercase() in storeKeys.values }
        val trusted = byUser || byStore
        Logger.d(TAG) { "isTrusted($pkgName) = $trusted (user=$byUser store=$byStore)" }
        return trusted
    }

    /** Trust a package by the user's explicit tap. */
    fun trust(pkgName: String) {
        Logger.i(TAG) { "Trusting Mihon package: $pkgName" }
        trustedPackages.add(pkgName)
        persistPackages()
    }

    /** Revoke the user tier for a package (store trust still applies). */
    fun revoke(pkgName: String) {
        Logger.i(TAG) { "Revoking Mihon user-trust for: $pkgName" }
        trustedPackages.remove(pkgName)
        persistPackages()
    }

    fun refresh() {
        trustedPackages.clear()
        trustedPackages += store.getString(KEY_TRUSTED_PACKAGES, "")
            .split(SEPARATOR)
            .filter { it.isNotEmpty() }
        storeKeys.clear()
        storeKeys.putAll(parseStoreKeys(store.getString(KEY_STORE_KEYS, "")))
        Logger.i(TAG) {
            "Trust refreshed: ${trustedPackages.size} user package(s), ${storeKeys.size} store key(s)"
        }
    }

    fun getAllTrusted(): Set<String> = trustedPackages.toSet()

    /**
     * Register (or replace) a repo's signing key from its fetched index.
     * An empty key removes the entry (the repo no longer vouches for anyone).
     */
    fun registerStoreSigningKey(repoUrl: String, signingKey: String) {
        val normalized = signingKey.trim().lowercase()
        if (normalized.isEmpty()) {
            if (storeKeys.remove(repoUrl) != null) {
                Logger.i(TAG) { "Store key cleared for $repoUrl" }
                persistStoreKeys()
            }
            return
        }
        if (storeKeys[repoUrl] == normalized) return
        storeKeys[repoUrl] = normalized
        persistStoreKeys()
        Logger.i(TAG) { "Store signing key registered for $repoUrl (${normalized.take(12)}…)" }
    }

    fun storeSigningKey(repoUrl: String): String? = storeKeys[repoUrl]

    private fun parseStoreKeys(raw: String): MutableMap<String, String> {
        val out = linkedMapOf<String, String>()
        if (raw.isBlank()) return out
        raw.split(ENTRY_SEPARATOR).forEach { entry ->
            val idx = entry.indexOf(KV_SEPARATOR)
            if (idx > 0) {
                out[entry.substring(0, idx)] = entry.substring(idx + 1).lowercase()
            }
        }
        return out
    }

    private fun persistPackages() {
        store.putString(KEY_TRUSTED_PACKAGES, trustedPackages.joinToString(SEPARATOR))
    }

    private fun persistStoreKeys() {
        store.putString(
            KEY_STORE_KEYS,
            storeKeys.entries.joinToString(ENTRY_SEPARATOR) { "${it.key}$KV_SEPARATOR${it.value}" },
        )
    }
}
