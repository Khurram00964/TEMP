package com.confused.anikuta.core.designsystem.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * THE PANEL FILL - what the user asked for, after the glass experiments
 * (rounds 191-196) were retired: "just go with the normal one... a normal
 * color, but slightly tinted towards the accent one".
 *
 * A panel is ONE solid colour: the theme's card surface, pulled a few percent
 * toward the accent, with the first screen's 1dp hairline. No blur, no field
 * painting, no transparency - so the corners are the shape's corners (the
 * round-196 field paint drew a rectangle under a rounded clip: the "sharp
 * corners"), the rows cannot show content, and nothing depends on a library.
 *
 * Under NORMAL it is the exact historical fill (no accent tint), so a user
 * who never turns the background on sees no change.
 *
 * @param fallback the card surface for this panel (e.g. glassRow / glassPanel).
 * @param accentMix how far the fill leans toward the accent (6% reads as a
 *                  tint, not a colour).
 */
@Composable
fun Modifier.glass(
    shape: Shape = RoundedCornerShape(14.dp),
    fallback: Color,
    @Suppress("UNUSED_PARAMETER") blurRadius: Dp = 0.dp,
    border: Boolean = true,
    @Suppress("UNUSED_PARAMETER") tintAlpha: Float = 1f,
    accentMix: Float = 0.06f,
): Modifier {
    val ambient = LocalBackgroundStyle.current != BackgroundStyle.NORMAL
    val fill = if (ambient) {
        lerp(fallback, MaterialTheme.colorScheme.primary, accentMix)
    } else {
        fallback
    }
    var m = this.background(fill, shape)
    if (border && ambient) {
        m = m.border(1.dp, MaterialTheme.colorScheme.glassBorder, shape)
    }
    return m
}
