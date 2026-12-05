package eu.kanade.tachiyomi.source

import android.content.Context
import android.content.SharedPreferences
import eu.kanade.tachiyomi.animesource.ExtensionAppHolder

/**
 * ConfigurableSource — a [Source] with its own preference screen (ROUND
 * 209, Part A). The manga twin of `ConfigurableAnimeSource`: exact upstream
 * layout (eu.kanade.tachiyomi.source.ConfigurableSource, extensions-lib 1.5).
 *
 * NOTE: upstream resolves the Application via Injekt; ANI-KUTA replaced
 * Injekt for the app context with [ExtensionAppHolder] (ADR-023) — the same
 * holder serves both ecosystems, and the preference key scheme
 * (`"source_$id"`) is identical so extensions behave the same.
 *
 * Apache-2.0 notice: follows Mihon's public API surface
 * (https://github.com/mihonapp/mihon, Apache License 2.0).
 */
interface ConfigurableSource : Source {

    /**
     * Gets instance of [SharedPreferences] scoped to the specific source.
     */
    fun getSourcePreferences(): SharedPreferences =
        ExtensionAppHolder.app.getSharedPreferences(preferenceKey(), Context.MODE_PRIVATE)

    fun setupPreferenceScreen(screen: androidx.preference.PreferenceScreen)
}

fun ConfigurableSource.preferenceKey(): String = "source_$id"
