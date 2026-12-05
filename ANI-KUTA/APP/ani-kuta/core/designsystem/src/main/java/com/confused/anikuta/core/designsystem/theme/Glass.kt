package com.confused.anikuta.core.designsystem.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState

/**
 * ROUND 193 (the user's order: "Yes, you can add the blur library"): THE REAL
 * FROSTED GLASS. Rounds 191-192 painted an opaque, ground-tinted panel - it
 * hid what was behind it, but it never BLURRED it, so a bar over colourful
 * content read as a flat slab. Now: the app's content is a haze SOURCE and a
 * glass surface is a haze EFFECT over it - the backdrop is genuinely blurred,
 * tinted, and given the first screen's 1dp hairline.
 *
 * The library was verified before it was taken: `dev.chrisbanes.haze:haze:
 * 1.6.10` exists on Maven Central and its API was read out of the published
 * artifact (HazeKt: rememberHazeState / hazeSource; HazeChildKt: hazeEffect;
 * HazeStyle(backgroundColor, tints, blurRadius, noiseFactor, fallbackTint)).
 *
 * Under NORMAL a glass surface is its historical opaque fill (nothing changes
 * for a user who never turns the background on).
 */
/**
 * ROUND 193: the app's glass source. The haze TYPES stay inside this module
 * (the design system's dependencies are `implementation`), so the app only
 * ever carries this opaque wrapper - it cannot leak a library type into the
 * app's classpath.
 */
class GlassSource internal constructor(internal val state: HazeState)

val LocalGlassSource = staticCompositionLocalOf { GlassSource(HazeState()) }

/** Creates the ONE state the app provides (MainActivity). */
@Composable
fun rememberGlassSource(): GlassSource {
    // rememberHazeState IS the remember - wrapping it in another would nest
    // composable calls inside a non-composable lambda.
    val state = rememberHazeState()
    return androidx.compose.runtime.remember(state) { GlassSource(state) }
}

/** Attach to the app's content root - everything a glass surface may show through. */
@Composable
fun Modifier.glassSource(): Modifier = hazeSource(LocalGlassSource.current.state)

/**
 * A glass surface - FROSTED OVER OUR OWN BACKGROUND.
 *
 * The history matters here, because the device reports pin the target:
 * 0.60 tint read as "transparent" (content straight through), 1.00 as "not
 * translucent at all", and a 0.92 tint over the blur library went FULLY
 * transparent on device - the library's effect never painted in this
 * composition, so the tint had no floor at all.
 *
 * So the fill is built from the ONE mechanism proven on the device: THE
 * BACKGROUND FIELD ITSELF (the same analytic painter the app root draws, at
 * this node's own place - `rememberFieldProbe`). A glass panel is:
 *
 *   1. the exact field at the node's position  -> what is behind the panel is
 *      the BACKGROUND, never the scrolled content (the field is opaque paint
 *      over it);
 *   2. the panel's tint at [tintAlpha] over it -> the field's glow shows
 *      through by (1 - tintAlpha), so the panel reads TRANSLUCENT against the
 *      background exactly like the welcome screen's blocks do;
 *   3. the first screen's 1dp hairline.
 *
 * No layer depends on the blur library, so a panel can never be a hole and
 * can never be dead flat. (The haze dependency remains available for the day
 * a real backdrop blur is wanted; it is not on this path - see round 196.)
 *
 * @param fallback the panel's colour: under NORMAL it IS the fill (the exact
 *                 historical look); under an ambient style it is the tint.
 * @param tintAlpha the tint over the field (0.88 = a visible glow through it).
 * @param border draws the hairline.
 */
@Composable
fun Modifier.glass(
    shape: Shape = RoundedCornerShape(14.dp),
    fallback: Color,
    blurRadius: Dp = 24.dp,
    border: Boolean = true,
    tintAlpha: Float = 0.88f,
): Modifier {
    if (LocalBackgroundStyle.current == BackgroundStyle.NORMAL) {
        return this.background(fallback, shape)
    }
    val probe = rememberFieldProbe()
    val tint = fallback.copy(alpha = tintAlpha)
    val base = if (probe != null) {
        this
            .then(probe.position)
            .drawBehind {
                // The field first (opaque - it hides the content behind the
                // panel), then the tint over it: the glow shows through.
                drawRect(with(probe) { brush(0.5f) })
                drawRect(tint)
            }
    } else {
        // No field available (outside the app root): never a hole.
        this.background(fallback, shape)
    }
    return if (border) base.border(1.dp, MaterialTheme.colorScheme.glassBorder, shape) else base
}
