package com.confused.anikuta.data.mihon.repo

import kotlinx.serialization.Serializable

/**
 * A remote Mihon extension repository (ROUND 209, Part B) — the manga twin
 * of `ExtensionRepo`, same persistence contract (JSON in prefs, deliberately
 * NOT SQLDelight; no default repos — the user adds their own).
 *
 * Wire contract (upstream Mihon): the store index lives at
 *   - `<base>/index.pb`        — the modern PROTO index (gzip-wrapped;
 *     `NetworkExtensionStore`: name/badge/signingKey/contact/iconUrl +
 *     extensionList(101)/extensionListUrl(102)). The Keiyoushi repo the
 *     user linked serves exactly this shape.
 *   - `<base>/index.min.json`  — the legacy JSON array (tried first for
 *     backward compatibility with older repos).
 *   - `<base>/index.json`      — legacy pretty index.
 *   - `<base>/repo.json`      — legacy meta {index_v2?, meta{name, website,
 *     signingKeyFingerprint}} (the redirect to the modern index).
 *
 * @param baseUrl The repo base URL (no trailing slash), e.g.
 *   `https://raw.githubusercontent.com/keiyoushi/extensions/repo`.
 * @param name Human-readable name (from the index or repo.json fallback).
 * @param website Optional website URL.
 * @param hidden Visibility filter for the Available section (shared doctrine).
 */
@Serializable
data class MihonRepo(
    val baseUrl: String,
    val name: String = "",
    val website: String = "",
    val hidden: Boolean = false,
) {
    /** The modern protobuf store index. */
    val indexPbUrl: String
        get() = "${baseUrl.trimEnd('/')}/index.pb"

    /** The legacy minified JSON index (tried first — some repos serve only it). */
    val indexMinUrl: String
        get() = "${baseUrl.trimEnd('/')}/index.min.json"

    /** The legacy pretty JSON index. */
    val indexUrl: String
        get() = "${baseUrl.trimEnd('/')}/index.json"

    /** The legacy repo meta (name/website/signing key / index_v2 redirect). */
    val repoJsonUrl: String
        get() = "${baseUrl.trimEnd('/')}/repo.json"
}
