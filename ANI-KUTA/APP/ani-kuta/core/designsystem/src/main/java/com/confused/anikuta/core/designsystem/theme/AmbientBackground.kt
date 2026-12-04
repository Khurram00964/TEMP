package com.confused.anikuta.core.designsystem.theme

import android.provider.Settings
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.ui.platform.LocalContext
import coil3.imageLoader
import com.confused.anikuta.core.common.Logger
import com.confused.anikuta.core.designsystem.color.CoverColorExtractor
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

/**
 * ROUND 188: WHERE the ambient field is concentrated. [TOP] (home + details):
 * both glows live in the top of the screen and the lists below stay calm.
 * [FULL]: the welcome screen's layout - the accent above, the ember below.
 */
enum class AmbientFocus { FULL, TOP }

/**
 * ROUND 188: what the painter draws - a pure value, so a change of ANY field
 * is a crossfade between two stable compositions (never a pop).
 *
 * @param glowA / glowB the two glow colours (alpha included).
 * @param ax / ay the accent glow's anchor (fractions of the size).
 * @param bx / by the second glow's anchor.
 * @param radiusA / radiusB the radii, as fractions of the WIDTH.
 */
data class AmbientSpec(
    val glowA: Color,
    val glowB: Color,
    val ax: Float,
    val ay: Float,
    val bx: Float,
    val by: Float,
    val radiusA: Float,
    val radiusB: Float,
)

/** The welcome screen's warm ember - the second glow under [BackgroundStyle.AMBIENT]. */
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
 * ROUND 188: the seed + the colours -> the composition. Pure, deterministic:
 * the same screen composes the same field every time; another screen sits
 * somewhere else. Alphas follow the welcome backdrop (20% / 10% on dark) -
 * light mode keeps the hues at 60% of that (a tinted paper).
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
    val hueB = when {
        fromContent -> contentB ?: contentA!!
        else -> EMBER
    }
    val light = if (dark) 1f else 0.6f
    val top = focus == AmbientFocus.TOP
    val boost = if (top) 1.25f else 1f
    return AmbientSpec(
        glowA = hueA.copy(alpha = (0.20f * boost * light).coerceAtMost(0.30f)),
        glowB = hueB.copy(alpha = (0.10f * boost * light).coerceAtMost(0.20f)),
        ax = range(seed, 1, 0.15f, 0.85f),
        ay = if (top) range(seed, 2, 0.12f, 0.22f) else range(seed, 2, 0.18f, 0.34f),
        bx = range(seed, 3, 0.15f, 0.85f),
        by = if (top) range(seed, 4, 0.22f, 0.34f) else range(seed, 4, 0.62f, 0.84f),
        radiusA = range(seed, 5, if (top) 0.62f else 0.50f, if (top) 0.78f else 0.65f),
        radiusB = range(seed, 6, if (top) 0.48f else 0.42f, if (top) 0.60f else 0.55f),
    )
}

/**
 * ROUND 188: the ambient field. ONE instance at the app's root, over the
 * opaque base the root already paints. Two layers of motion:
 * - the breathe: the welcome screen's 26s/19s orbits. ONE clock, advanced by
 *   the frame clock, read ONLY in the draw phase (draw invalidation alone -
 *   no recomposition, no remeasure; the per-frame delta is clamped so a
 *   backgrounded app resumes where it paused);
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
    val context = LocalContext.current
    val reducedMotion = remember(context) {
        runCatching {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f,
            ) == 0f
        }.getOrDefault(false)
    }

    // The clock - a draw-phase state read (see the KDoc).
    var timeSec by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(reducedMotion) {
        if (reducedMotion) return@LaunchedEffect
        var lastFrame = -1L
        while (true) {
            androidx.compose.runtime.withFrameNanos { now ->
                if (lastFrame >= 0L) {
                    val dt = (now - lastFrame) / 1_000_000_000f
                    timeSec += dt.coerceAtMost(0.064f)
                }
                lastFrame = now
            }
        }
    }

    val twoPi = 2f * Math.PI.toFloat()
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
                    val t = timeSec
                    val w = size.width
                    val h = size.height
                    val ax = w * (current.ax + 0.06f * kotlin.math.sin(t * twoPi / 26f))
                    val ay = h * (current.ay + 0.05f * kotlin.math.cos(t * twoPi / 26f))
                    val bx = w * (current.bx + 0.05f * kotlin.math.sin(t * twoPi / 19f))
                    val by = h * (current.by + 0.05f * kotlin.math.cos(t * twoPi / 19f))
                    val radiusA = w * current.radiusA
                    val radiusB = w * current.radiusB
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(current.glowA, Color.Transparent),
                            center = Offset(ax, ay),
                            radius = radiusA,
                        ),
                        radius = radiusA,
                        center = Offset(ax, ay),
                    )
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(current.glowB, Color.Transparent),
                            center = Offset(bx, by),
                            radius = radiusB,
                        ),
                        radius = radiusB,
                        center = Offset(bx, by),
                    )
                },
        )
    }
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
private const val EXTRACT_TIMEOUT_MS = 4_000L

/** The extraction memo (url -> ARGB) - scrolling a grid never re-extracts. */
// url -> ARGB (an access-ordered map capped at CACHE_MAX; a failure is the
// sentinel AMBIENT_FAILED - alpha 1 is never a valid accent).
private const val CACHE_MAX = 64
private val AMBIENT_FAILED = 1
private val ambientColorCache = LinkedHashMap<String, Int>(16, 0.75f, true)
private val ambientExtractMutex = Mutex()

private suspend fun ambientExtract(context: android.content.Context, url: String): Color? {
    val cached = ambientExtractMutex.withLock { ambientColorCache[url] }
    if (cached != null) {
        return if (cached == AMBIENT_FAILED) null else Color(cached.toLong() and 0xFFFFFFFFL)
    }
    val argb: Int? = withTimeoutOrNull(EXTRACT_TIMEOUT_MS) {
        CoverColorExtractor(context, context.imageLoader).extract(url)
    }
    ambientExtractMutex.withLock {
        ambientColorCache[url] = argb ?: AMBIENT_FAILED
        if (ambientColorCache.size > CACHE_MAX) {
            val eldest = ambientColorCache.keys.iterator()
            eldest.next()
            eldest.remove()
        }
    }
    return argb?.let { Color(it.toLong() and 0xFFFFFFFFL) }
}

/**
 * ROUND 188: binds a list's covers to the ambient field under
 * [BackgroundStyle.CONTENT]. The first two covers of the first [BIND_SAMPLE]
 * that yield a swatch become the field's colours; an empty or colourless list
 * falls back to the accent (the AMBIENT look). Extraction is cached, so
 * scrolling never re-extracts; a bind re-runs only when those urls change.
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
        val found = mutableListOf<Color>()
        for (url in head) {
            ambientExtract(context, url)?.let { found += it }
            if (found.size == 2) break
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
