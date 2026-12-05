package com.confused.anikuta.core.designsystem.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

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

/**
 * ROUND 190 (the v1.1.125 device report): THE FIRST SCREEN'S GROUND. The
 * welcome screen paints its own deep warm-dark base (near #110B0D) with the
 * accent glow above and the ember below - every other screen sat on the
 * theme's lighter dark (#161220-ish), so the field read as a different, flat
 * Material surface. While an ambient style is on, the dark scheme's
 * BACKGROUND becomes this ground (AnikutaTheme), so every screen, header and
 * scrim shares one base. Normal keeps the theme's own background.
 */
val AmbientGround = Color(0xFF120B0D)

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

/**
 * ROUND 191 - THE FIRST SCREEN'S BLOCK RECIPE, as theme tokens. Its three
 * blocks are white at 6% with a 1dp white-at-10% hairline; under NORMAL a
 * panel is the opaque scheme surface (the historical look), on a light
 * background the wash is black at 5%.
 */
val ColorScheme.glassPanel: Color
    @Composable
    get() = when {
        LocalBackgroundStyle.current == BackgroundStyle.NORMAL -> surface
        background.luminance() < 0.5f -> Color.White.copy(alpha = 0.06f)
        else -> Color.Black.copy(alpha = 0.05f)
    }

/** The hairline that goes with [glassPanel]. */
val ColorScheme.glassBorder: Color
    @Composable
    get() = when {
        LocalBackgroundStyle.current == BackgroundStyle.NORMAL -> outlineVariant
        background.luminance() < 0.5f -> Color.White.copy(alpha = 0.10f)
        else -> Color.Black.copy(alpha = 0.10f)
    }
