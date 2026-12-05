package com.confused.anikuta.data.mihon.model

import android.graphics.drawable.Drawable
import eu.kanade.tachiyomi.source.Source

/**
 * The Mihon extension states (ROUND 209, Part B) — the manga twin of
 * `AnimeExtension`, same four-variant honesty contract:
 * - [Installed]: trusted, [Source]s loaded, available for use.
 * - [Available]: listed in a repo but not yet installed (metadata only).
 * - [Untrusted]: installed but the user hasn't trusted it yet.
 * - [Errored]: trusted but FAILED to load (a visible row with the reason —
 *   never a silent vanish, the D-296 lesson).
 *
 * Two Mihon-specific truths ride along: the lib version is a FLOAT string
 * ("1.4"/"1.6" — upstream gates on exact equality), and the content-warning
 * level (SAFE/MIXED/NSFW from `tachiyomix.contentWarning` / the store index)
 * replaces the binary nsfw flag.
 */
sealed class MihonExtension {
    abstract val name: String
    abstract val pkgName: String
    abstract val versionName: String
    abstract val versionCode: Long
    abstract val libVersion: String
    abstract val lang: String?
    abstract val contentWarning: Int

    /** A trusted, installed extension with live [Source] instances. */
    data class Installed(
        override val name: String,
        override val pkgName: String,
        override val versionName: String,
        override val versionCode: Long,
        override val libVersion: String,
        override val lang: String?,
        override val contentWarning: Int,
        val sources: List<Source>,
        val icon: Drawable? = null,
        val signatureHash: String = "",
        val hasUpdate: Boolean = false,
        val repoUrl: String? = null,
        val isEnabled: Boolean = true,
    ) : MihonExtension()

    /** An extension listed in a repo but not yet installed (metadata only). */
    data class Available(
        override val name: String,
        override val pkgName: String,
        override val versionName: String,
        override val versionCode: Long,
        override val libVersion: String,
        override val lang: String?,
        override val contentWarning: Int,
        val sources: List<SourceMetadata>,
        val apkUrl: String,
        val iconUrl: String,
        val repoUrl: String,
    ) : MihonExtension() {
        /** Lightweight source metadata (no live [Source] until installed). */
        data class SourceMetadata(
            val id: Long,
            val lang: String,
            val name: String,
            val baseUrl: String,
        )
    }

    /** An installed extension the user hasn't trusted yet. */
    data class Untrusted(
        override val name: String,
        override val pkgName: String,
        override val versionName: String,
        override val versionCode: Long,
        override val libVersion: String,
        val signatureHash: String,
        val icon: Drawable? = null,
        override val lang: String? = null,
        override val contentWarning: Int = 0,
    ) : MihonExtension()

    /** A trusted extension that failed to load — visible, with the reason. */
    data class Errored(
        override val name: String,
        override val pkgName: String,
        override val versionName: String,
        override val versionCode: Long,
        override val libVersion: String,
        override val lang: String? = null,
        override val contentWarning: Int = 0,
        val message: String,
        val icon: Drawable? = null,
    ) : MihonExtension()

    companion object {
        /** Content-warning levels (tachiyomix.contentWarning): 0 safe, 1 mixed, 2 nsfw. */
        const val WARNING_SAFE = 0
        const val WARNING_MIXED = 1
        const val WARNING_NSFW = 2

        /** Mihon's supported lib versions — exact float equality (1.4 / 1.6). */
        val SUPPORTED_LIB_VERSIONS = listOf("1.4", "1.6")

        /** Parse the lib version from a versionName like "1.6.18" → "1.6". */
        fun parseLibVersion(versionName: String): String =
            versionName.substringBeforeLast('.')
    }
}
