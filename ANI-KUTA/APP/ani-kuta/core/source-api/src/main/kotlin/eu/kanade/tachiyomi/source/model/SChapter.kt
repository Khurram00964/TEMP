@file:Suppress("PropertyName")

package eu.kanade.tachiyomi.source.model

import java.io.Serializable

/**
 * SChapter — the Mihon/Tachiyomi manga ABI chapter model (ROUND 209, Part A).
 *
 * The manga twin of `SEpisode`: exact upstream FQCN/field layout
 * (eu.kanade.tachiyomi.source.model.SChapter, extensions-lib 1.4/1.6).
 * `chapter_number` is a Float — fractional chapters (12.5) are legal.
 *
 * Apache-2.0 notice: member layout follows Mihon's public API surface
 * (https://github.com/mihonapp/mihon, Apache License 2.0).
 */
interface SChapter : Serializable {

    var url: String

    var name: String

    var date_upload: Long

    var chapter_number: Float

    var scanlator: String?

    fun copyFrom(other: SChapter) {
        name = other.name
        url = other.url
        date_upload = other.date_upload
        chapter_number = other.chapter_number
        scanlator = other.scanlator
    }

    companion object {
        fun create(): SChapter {
            return SChapterImpl()
        }
    }
}

class SChapterImpl : SChapter {

    override lateinit var url: String

    override lateinit var name: String

    override var date_upload: Long = 0

    override var chapter_number: Float = -1f

    override var scanlator: String? = null
}
