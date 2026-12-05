@file:Suppress("PropertyName")

package eu.kanade.tachiyomi.source.model

import java.io.Serializable

/**
 * SManga — the Mihon/Tachiyomi manga ABI model (ROUND 209, Part A).
 *
 * The manga twin of `SAnime`: exact upstream FQCN/field layout
 * (eu.kanade.tachiyomi.source.model.SManga, extensions-lib 1.4/1.6). Because
 * extension bytecode links these members by name, the shape here is a binary
 * contract — mirror the anime surface's discipline (see SAnime.kt).
 *
 * Apache-2.0 notice: member layout follows Mihon's public API surface
 * (https://github.com/mihonapp/mihon, Apache License 2.0).
 */
interface SManga : Serializable {

    var url: String

    var title: String

    var artist: String?

    var author: String?

    var description: String?

    var genre: String?

    var status: Int

    var thumbnail_url: String?

    var update_strategy: UpdateStrategy

    var initialized: Boolean

    fun getGenres(): List<String>? {
        if (genre.isNullOrBlank()) return null
        return genre?.split(", ")?.map { it.trim() }?.filterNot { it.isBlank() }?.distinct()
    }

    fun copy(): SManga = create().also {
        it.url = url
        it.title = title
        it.artist = artist
        it.author = author
        it.description = description
        it.genre = genre
        it.status = status
        it.thumbnail_url = thumbnail_url
        it.update_strategy = update_strategy
        it.initialized = initialized
    }

    companion object {
        const val UNKNOWN = 0
        const val ONGOING = 1
        const val COMPLETED = 2
        const val LICENSED = 3
        const val PUBLISHING_FINISHED = 4
        const val CANCELLED = 5
        const val ON_HIATUS = 6

        fun create(): SManga {
            return SMangaImpl()
        }
    }
}

class SMangaImpl : SManga {

    override lateinit var url: String

    override lateinit var title: String

    override var artist: String? = null

    override var author: String? = null

    override var description: String? = null

    override var genre: String? = null

    override var status: Int = 0

    override var thumbnail_url: String? = null

    override var initialized: Boolean = false

    override var update_strategy: UpdateStrategy = UpdateStrategy.ALWAYS_UPDATE
}
