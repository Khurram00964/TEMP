package com.confused.anikuta.core.designsystem.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/**
 * ROUND 188 (the user's order - the v1.1.122 device report): the background
 * system's vocabulary. The design: IMPROVEMENTS-TO-DO-2/12.
 *
 * - [NORMAL]: the solid scheme background everywhere - the historical look,
 *   and the DEFAULT (an upgrade changes nothing until the user picks).
 * - [AMBIENT]: the welcome screen's accent-led glows on every screen, each
 *   screen's composition shifted by its seed, a crossfade between screens.
 * - [CONTENT]: the same painter, the glow COLOURS from what is on screen
 *   (covers) - until a content colour exists it looks exactly like AMBIENT.
 */
enum class BackgroundStyle { NORMAL, AMBIENT, CONTENT }

/** The active style; provided around the whole app (MainActivity). */
val LocalBackgroundStyle = staticCompositionLocalOf { BackgroundStyle.NORMAL }

/**
 * The ONE rule for a screen that sits on the app's background: the scheme's
 * background under [BackgroundStyle.NORMAL], TRANSPARENT under an ambient
 * style (the root painter shows through). A paint site that still reads
 * `colorScheme.background` directly stays opaque - the safe default.
 *
 * Only PAINT sites use this. A luminance / is-dark check must keep reading
 * the real `background` colour.
 */
val ColorScheme.screenBackground: Color
    @Composable
    @ReadOnlyComposable
    get() = if (LocalBackgroundStyle.current == BackgroundStyle.NORMAL) background else Color.Transparent
