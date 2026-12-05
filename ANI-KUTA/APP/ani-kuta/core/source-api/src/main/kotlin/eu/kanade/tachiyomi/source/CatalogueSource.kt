package eu.kanade.tachiyomi.source

/**
 * CatalogueSource — a [Source] that lists its content in catalogue pages
 * (ROUND 209, Part A). The manga twin of `AnimeCatalogueSource`: exact
 * upstream layout (eu.kanade.tachiyomi.source.CatalogueSource).
 *
 * Apache-2.0 notice: member layout follows Mihon's public API surface
 * (https://github.com/mihonapp/mihon, Apache License 2.0).
 */
interface CatalogueSource : Source {

    /**
     * An ISO 639-1 compliant language code (two letters in lower case).
     */
    override val lang: String
}
