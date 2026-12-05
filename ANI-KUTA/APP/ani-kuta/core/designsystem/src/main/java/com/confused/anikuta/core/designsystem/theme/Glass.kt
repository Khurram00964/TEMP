package com.confused.anikuta.core.designsystem.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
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
 * A glass surface: the backdrop, blurred and tinted.
 *
 * @param fallback the opaque fill used under NORMAL (so the historical look is
 *                 exact) and as the tint's base under an ambient style.
 * @param blurRadius how much of the backdrop is blurred (the first screen's
 *                   blocks sit at a modest radius - a frosted pane, not fog).
 * @param border draws the first screen's 1dp hairline (glassBorder) on an
 *               ambient style; a no-op under NORMAL (falls back to the
 *               fallback fill exactly as before).
 * @param tintAlpha the tint's opacity. ROUND 194 (the device report: "the
 *                  background is transparent for the bottom navigation bar and
 *                  the more screen elements"): it is **1f - fully opaque**.
 *                  Round 193 shipped 0.60 and 40% of whatever scrolled behind
 *                  the surface showed through - a glass panel that lets you
 *                  read the content under it is not glass, it is a hole. The
 *                  blur stays wired behind the tint, so lowering this (say
 *                  0.92) turns the panel into a faint-frost pane - the knob is
 *                  here, deliberately, for that decision alone.
 */
@Composable
fun Modifier.glass(
    shape: Shape = RoundedCornerShape(14.dp),
    fallback: Color,
    blurRadius: Dp = 24.dp,
    border: Boolean = true,
    tintAlpha: Float = 1f,
): Modifier {
    val ambient = LocalBackgroundStyle.current != BackgroundStyle.NORMAL
    if (!ambient) {
        return this.background(fallback, shape)
    }
    // The floor: an OPAQUE fill painted by us, so a glass panel can never
    // depend on the blur library's internal draw order to hide its backdrop
    // (round 193's device report: the bar and the More rows read transparent).
    // A caller that WANTS a frosted pane passes tintAlpha < 1f: only then does
    // the blur take over the fill (and the opaque floor is skipped, since it
    // would defeat it).
    var m = if (tintAlpha >= 1f) {
        this.background(fallback, shape)
    } else {
        this.hazeEffect(
            state = LocalGlassSource.current.state,
            style = HazeStyle(
                backgroundColor = fallback.copy(alpha = tintAlpha),
                tints = listOf(HazeTint(MaterialTheme.colorScheme.glassBorder.copy(alpha = 0.35f))),
                blurRadius = blurRadius,
                noiseFactor = 0f,
            ),
        )
    }
    if (border) {
        m = m.border(1.dp, MaterialTheme.colorScheme.glassBorder, shape)
    }
    return m
}
