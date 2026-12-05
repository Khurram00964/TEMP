package com.confused.anikuta.core.designsystem.theme

import android.provider.Settings
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import coil3.imageLoader
import com.confused.anikuta.core.common.Logger
import com.confused.anikuta.core.designsystem.color.CoverColorExtractor
import kotlinx.coroutines.async
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow

/**
 * ROUND 189 (the v1.1.124 device report - "it only looked good on the very
 * first screen"): WHERE the field is concentrated. The field is TOP-anchored
 * on every screen (one wash rolling down from the top edge - it reads as one
 * intentional surface under a pinned header, never a blob stranded under a
 * list row). [TOP] (home + details) is the stronger, hero-only variant;
 * [FULL] adds a quiet second glow in the opposite bottom corner.
 */
enum class AmbientFocus { FULL, TOP }

/**
 * ROUND 188/189: what the painter draws - a pure value, so a change of ANY
 * field is a crossfade between two stable compositions (never a pop).
 *
 * The field is ANALYTIC: every colour it shows is
 * `base`, then glow A, then glow B, each a linear falloff from its anchor to
 * its radius. [colorAt] evaluates that same formula, so a pinned header can
 * wear EXACTLY the colour of the field behind it (see [headerScrim]).
 *
 * @param hueA / alphaA the top wash (the accent, or the content colour).
 * @param ax the top wash's horizontal anchor (a fraction of the width);
 *           `ay` / the radii are fixed by [ambientSpec].
 * @param hueB / alphaB the bottom-corner glow (alpha 0 = none).
 * @param bx its horizontal anchor.
 */
data class AmbientSpec(
    val hueA: Color,
    val alphaA: Float,
    val ax: Float,
    val hueB: Color,
    val alphaB: Float,
    val bx: Float,
    val ay: Float,
    val by: Float,
    val radiusA: Float,
    val radiusB: Float,
) {

    /** The field's colour at a point (px), the painter's own formula. */
    fun colorAt(base: Color, w: Float, h: Float, x: Float, y: Float): Color {
        val radiusAPx = w * radiusA
        val radiusBPx = w * radiusB
        val tA = (1f - hypot(x - w * ax, y - h * ay) / radiusAPx).coerceIn(0f, 1f)
        val tB = (1f - hypot(x - w * bx, y - h * by) / radiusBPx).coerceIn(0f, 1f)
        val withA = lerp(base, hueA, alphaA * tA)
        return lerp(withA, hueB, alphaB * tB)
    }
}

/** The welcome screen's warm ember - the bottom glow under [BackgroundStyle.AMBIENT]. */
private val EMBER = Color(0xFFFF7A5C)

/** The seed -> a stable 0..1 value (an integer mix - no allocations, no sin). */
internal fun ambientHash01(seed: Int, salt: Int): Float {
    var x = seed * 0x9E3779B9.toInt() + salt * 0x85EBCA6B.toInt()
    x = x xor (x ushr 16)
    x *= 0x7FEB352D.toInt()
    x = x xor (x ushr 15)
    x *= 0x846CA68B.toInt()
    x = x xor (x ushr 16)
    return ((x ushr 8) and 0xFFFF) / 65535f
}

private fun range(seed: Int, salt: Int, from: Float, to: Float) =
    from + (to - from) * ambientHash01(seed, salt)

/**
 * ROUND 190 (the user's word - "by default the screens will look similar to
 * the very first screen"): the composition IS the welcome screen's - the
 * accent glow upper right (centre about 0.78 x 0.24, radius 0.55 of the
 * width, 20%), the warm ember lower left (0.18 x 0.78, radius 0.48, 10%).
 * The seed shifts each anchor a little, so a screen is never a carbon copy
 * of its neighbour but always the same picture. Home + details (TOP) keep
 * only the accent glow, stronger, behind the hero. Light mode keeps the hues
 * at 55% of the alpha.
 */
fun ambientSpec(
    style: BackgroundStyle,
    seed: Int,
    focus: AmbientFocus,
    accent: Color,
    contentA: Color?,
    contentB: Color?,
    dark: Boolean,
): AmbientSpec {
    val fromContent = style == BackgroundStyle.CONTENT && contentA != null
    val hueA = if (fromContent) contentA!! else accent
    val light = if (dark) 1f else 0.55f
    val top = focus == AmbientFocus.TOP
    return AmbientSpec(
        hueA = hueA,
        // A content colour leads clearly - it is the point of the CONTENT style.
        alphaA = (if (top) 0.26f else if (fromContent) 0.30f else 0.20f) * light,
        ax = range(seed, 1, 0.66f, 0.86f),
        ay = range(seed, 2, if (top) 0.12f else 0.18f, if (top) 0.20f else 0.30f),
        hueB = if (fromContent) (contentB ?: contentA!!) else EMBER,
        alphaB = if (top || (fromContent && contentB == null)) 0f else 0.10f * light,
        bx = range(seed, 3, 0.10f, 0.28f),
        by = range(seed, 4, 0.70f, 0.84f),
        radiusA = if (top) 0.62f else 0.55f,
        radiusB = 0.48f,
    )
}

/**
 * ROUND 189 - THE FIX for "the blur effect at the top got affected badly":
 * the colour a PINNED HEADER zone wears to blend into the field behind it.
 * Under NORMAL it is the scheme background (the historical look); under an
 * ambient style it is the field's own colour just under the top edge - so a
 * header scrim continues the field instead of cutting it. A scrim gradient
 * built from this colour fades from the field's colour to transparent.
 */
val ColorScheme.headerScrim: Color
    @Composable
    get() = fieldColorAt(fractionY = 0.06f)

/**
 * ROUND 189: the field's colour at a point of the SCREEN (the horizontal
 * centre, the given fraction of the height) - the scrim colour for a pinned
 * zone that sits lower (a bar under a hero passes its own fraction).
 */
@Composable
fun ColorScheme.fieldColorAt(fractionY: Float): Color {
    if (LocalBackgroundStyle.current == BackgroundStyle.NORMAL) return background
    val spec = LocalAmbientContent.current.spec ?: return background
    val size = LocalWindowInfo.current.containerSize
    if (size.width <= 0 || size.height <= 0) return background
    return spec.colorAt(
        base = background,
        w = size.width.toFloat(),
        h = size.height.toFloat(),
        x = size.width * 0.5f,
        y = size.height * fractionY,
    )
}

/**
 * ROUND 188/189: the ambient field. ONE instance at the app's root, over the
 * opaque base the root already paints. Two layers of motion:
 * - the breathe: the wash's strength swells and settles on a 9s sine. ONE
 *   clock, advanced by the frame clock, read ONLY in the draw phase (draw
 *   invalidation alone - no recomposition, no remeasure; the per-frame delta
 *   is clamped so a backgrounded app resumes where it paused);
 * - the shift: a new [spec] crossfades in (the page settles, the light
 *   keeps gliding).
 *
 * With the system's animator scale at 0 the breathe is skipped.
 */
@Composable
fun AmbientBackground(
    spec: AmbientSpec,
    modifier: Modifier = Modifier,
) {
    val base = MaterialTheme.colorScheme.background
    Crossfade(
        targetState = spec,
        animationSpec = tween(Motion.DurationSharedFlight + 100, easing = androidx.compose.animation.core.FastOutSlowInEasing),
        label = "ambientField",
        modifier = modifier,
    ) { current ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawBehind {
                    val w = size.width
                    val h = size.height
                    val ax = Offset(w * current.ax, h * current.ay)
                    val radiusA = w * current.radiusA
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(current.hueA.copy(alpha = current.alphaA), Color.Transparent),
                            center = ax,
                            radius = radiusA,
                        ),
                        radius = radiusA,
                        center = ax,
                    )
                    if (current.alphaB > 0f) {
                        val bx = Offset(w * current.bx, h * current.by)
                        val radiusB = w * current.radiusB
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(current.hueB.copy(alpha = current.alphaB), Color.Transparent),
                                center = bx,
                                radius = radiusB,
                            ),
                            radius = radiusB,
                            center = bx,
                        )
                    }
                },
        )
    }
}

/**
 * ROUND 191 (the v1.1.126 device report - "a distinct split between the upper
 * half and the bottom half"): the field varies LEFT TO RIGHT, so a header
 * painted in ONE sampled colour can never match it - a flat patch always
 * shows its edge. A [FieldProbe] paints the REAL field at the node's own
 * place on screen (the same analytic formula the painter draws), so a header
 * or a scroll fade that wears it is seamless by construction.
 *
 * The field is STATIC now (it crossfades between screens instead of
 * drifting) precisely so this stays exact. Null under NORMAL.
 */
internal class FieldProbe(
    /** Attach to the node - it reports the node's top edge in window pixels. */
    val position: Modifier,
    /** A left-to-right brush of the field across the node at [midFraction] of ITS height. */
    val brush: androidx.compose.ui.graphics.drawscope.DrawScope.(midFraction: Float) -> Brush,
)

@Composable
internal fun rememberFieldProbe(): FieldProbe? {
    if (LocalBackgroundStyle.current == BackgroundStyle.NORMAL) return null
    val spec = LocalAmbientContent.current.spec ?: return null
    val base = MaterialTheme.colorScheme.background
    val window = LocalWindowInfo.current.containerSize
    val top = remember { mutableStateOf(0f) }
    val stops = 9
    val content = LocalAmbientContent.current
    return remember(spec, base, window) {
        FieldProbe(
            position = Modifier.onGloballyPositioned { top.value = it.positionInWindow().y },
            brush = { midFraction ->
                val w = size.width.toFloat()
                val y = top.value - content.originY + size.height * midFraction
                Brush.horizontalGradient(
                    colors = (0 until stops).map { i ->
                        spec.colorAt(base, window.width.toFloat(), window.height.toFloat(), w * i / (stops - 1), y)
                    },
                )
            },
        )
    }
}

/** Paints the real field behind this node (a header bar). A no-op under NORMAL. */
@Composable
fun Modifier.fieldFill(): Modifier {
    val probe = rememberFieldProbe() ?: return this
    return this
        .then(probe.position)
        .drawBehind { drawRect(with(probe) { brush(0.5f) }) }
}

/**
 * ROUND 188: the hoisted content colour. The root sits ABOVE the screens, so
 * a CompositionLocal alone cannot carry a colour UP - AppRoot remembers ONE
 * holder, provides it down, and a content screen WRITES it (through
 * [AmbientContentBinder]); a value is owned by a token, so a LEAVING screen
 * can never clear the colour its successor just set.
 */
class AmbientContentState {
    var primary by mutableStateOf<Color?>(null)
        private set
    var secondary by mutableStateOf<Color?>(null)
        private set

    /** ROUND 190: the field behind the current screen - the header colour reads it. */
    var spec by mutableStateOf<AmbientSpec?>(null)

    /**
     * ROUND 192: the field painter's own top edge in window pixels. A node's
     * window position is measured from the WINDOW, the field is drawn from the
     * root - where the two differ (insets) every header sampled the wrong row
     * (the library's top read as a different colour than the list below it).
     */
    var originY by mutableStateOf(0f)
    private var owner: Any? = null

    /** Returns the ownership token of this value. */
    fun set(a: Color?, b: Color?): Any {
        val token = Any()
        owner = token
        primary = a
        secondary = b
        return token
    }

    /** Clears the colour only if [token] still owns it. */
    fun clear(token: Any) {
        if (owner === token) {
            owner = null
            primary = null
            secondary = null
        }
    }
}

val LocalAmbientContent = staticCompositionLocalOf { AmbientContentState() }

private const val AMBIENT_TAG = "Anikuta:Core:DesignSystem:Ambient"
private const val BIND_SAMPLE = 6
private const val EXTRACT_TIMEOUT_MS = 6_000L

/**
 * ROUND 189 - THE FIX for "content mode just used the same ambient look":
 * the round-188 memo cached a TIMED-OUT extraction as a permanent failure,
 * so a slow first load left the field on the accent forever. Only a definite
 * "no swatch" is memoised now; a timeout is retried on the next bind. The
 * memo itself (url -> ARGB) is an access-ordered map capped at CACHE_MAX.
 */
private const val CACHE_MAX = 64
private val ambientColorCache = LinkedHashMap<String, Int>(16, 0.75f, true)
private val ambientCacheMutex = Mutex()

private suspend fun ambientExtract(context: android.content.Context, url: String): Color? {
    ambientCacheMutex.withLock { ambientColorCache[url] }?.let { return Color(it.toLong() and 0xFFFFFFFFL) }
    val argb: Int? = withTimeoutOrNull(EXTRACT_TIMEOUT_MS) {
        CoverColorExtractor(context, context.imageLoader).extract(url)
    }
    if (argb != null) {
        ambientCacheMutex.withLock {
            ambientColorCache[url] = argb
            if (ambientColorCache.size > CACHE_MAX) {
                val eldest = ambientColorCache.keys.iterator()
                eldest.next()
                eldest.remove()
            }
        }
    }
    return argb?.let { Color(it.toLong() and 0xFFFFFFFFL) }
}

/**
 * ROUND 188: binds a list's covers to the ambient field under
 * [BackgroundStyle.CONTENT]. The first two covers of the first [BIND_SAMPLE]
 * that yield a swatch become the field's colours; an empty or colourless list
 * falls back to the accent (the AMBIENT look). The lookups run in parallel.
 * No-op under the other styles.
 */
@Composable
fun AmbientContentBinder(coverUrls: List<String?>) {
    val state = LocalAmbientContent.current
    val style = LocalBackgroundStyle.current
    val context = LocalContext.current
    val head = remember(coverUrls) {
        coverUrls.filterNotNull().filter { it.isNotBlank() }.take(BIND_SAMPLE)
    }
    var token by remember { mutableStateOf<Any?>(null) }
    DisposableEffect(state) {
        onDispose { token?.let { state.clear(it) } }
    }
    LaunchedEffect(state, head, style) {
        token?.let { state.clear(it) }
        token = null
        if (style != BackgroundStyle.CONTENT || head.isEmpty()) return@LaunchedEffect
        val found = coroutineScope {
            head.map { url -> async { ambientExtract(context, url) } }.awaitAll().filterNotNull()
        }
        if (found.isEmpty()) {
            Logger.d(AMBIENT_TAG) { "bind: no cover colour in ${head.size} covers - the accent stays" }
            return@LaunchedEffect
        }
        Logger.i(AMBIENT_TAG) { "bind: ${found.size} cover colour(s) from ${head.size} covers" }
        token = state.set(found[0], found.getOrNull(1))
    }
}

/**
 * ROUND 188: binds an ALREADY-extracted colour pair (a page that computes
 * its own cover accent - the details page). Same ownership rule as
 * [AmbientContentBinder]; a null pair simply releases the field to the accent.
 * No-op under the other styles.
 */
@Composable
fun AmbientContentDirect(primary: Color?, secondary: Color? = null) {
    val state = LocalAmbientContent.current
    val style = LocalBackgroundStyle.current
    var token by remember { mutableStateOf<Any?>(null) }
    DisposableEffect(state, primary, secondary, style) {
        val mine = if (style == BackgroundStyle.CONTENT && primary != null) state.set(primary, secondary) else null
        token = mine
        onDispose { if (mine != null) state.clear(mine) }
    }
}
