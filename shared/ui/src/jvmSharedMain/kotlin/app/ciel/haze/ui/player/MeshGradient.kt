package app.ciel.haze.ui.player

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import coil3.compose.LocalPlatformContext
import app.ciel.haze.ui.graphics.FADE_CURVE_STOPS
import app.ciel.haze.ui.graphics.forPixelAccess
import app.ciel.haze.ui.graphics.paletteSwatches
import app.ciel.haze.ui.graphics.smootherStep
import app.ciel.haze.ui.graphics.toImageBitmap
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.ciel.haze.ui.graphics.ColorUtils
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.SingletonImageLoader
import coil3.PlatformContext
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

private val FallbackColors = listOf(
    Color(0xFF3A1C71),
    Color(0xFFD76D77),
    Color(0xFF2B5876),
    Color(0xFFFFAF7B),
)

@Immutable
data class MeshPalette(val colors: List<Color>)

fun coldHue(hue: Float): Float = 225f + (((hue % 360f) + 360f) % 360f) / 360f * 70f

fun Color.cold(): Color {
    val (h, s, l) = hslOf(this)
    return Color.hsl(coldHue(h), s, l, alpha)
}

fun MeshPalette.cold(): MeshPalette = MeshPalette(colors.map { it.cold() })

fun hslOf(c: Color): Triple<Float, Float, Float> {
    val mx = maxOf(c.red, c.green, c.blue)
    val mn = minOf(c.red, c.green, c.blue)
    val l = (mx + mn) / 2f
    if (mx == mn) return Triple(0f, 0f, l)
    val d = mx - mn
    val s = if (l > 0.5f) d / (2f - mx - mn) else d / (mx + mn)
    val h = when (mx) {
        c.red -> ((c.green - c.blue) / d + if (c.green < c.blue) 6f else 0f)
        c.green -> (c.blue - c.red) / d + 2f
        else -> (c.red - c.green) / d + 4f
    } * 60f
    return Triple(h, s, l)
}

@Composable
fun MeshGradientBackground(
    palette: MeshPalette,
    modifier: Modifier = Modifier,
    trackKey: Any? = null,
    driftMillis: Int = 8_000,
    continuous: Boolean = false,
    blurRadius: Dp = 64.dp,
    animated: Boolean = true,
    colorFadeMillis: Int = 1400,
    paused: Boolean = false,
) {
    MeshGradientBackground(palette, modifier, trackKey, driftMillis, continuous, blurRadius, animated,
        colorFadeMillis, paused, mix = null, snapKey = null, settled = false, currentIsOutgoing = false)
}

@Composable
internal fun MeshGradientBackground(
    palette: MeshPalette, modifier: Modifier, trackKey: Any?, driftMillis: Int = 8_000,
    continuous: Boolean = false, blurRadius: Dp = 64.dp, animated: Boolean = true,
    colorFadeMillis: Int = 1400, paused: Boolean = false, mix: AutoMixAmbientMix?,
    snapKey: Any?, settled: Boolean, currentIsOutgoing: Boolean,
    directStill: Boolean = false,
) {
    val reduceAnimation by PlayerSettings.reduceAnimation.collectAsStateWithLifecycle()

    val lastDrawn = remember { LastLegacyAmbientColors() }
    val held = remember(mix) {
        if (mix == null) null else lastDrawn.colors ?: run {
            val slots = (cachedArtworkPalette(mix.outgoingUrl)
                ?: if (currentIsOutgoing) palette else MeshPalette(FallbackColors)).tunedSlots()
            LegacyAmbientColors(slots, slots.first().dimmed())
        }
    }
    val tuned = held?.slots ?: palette.tunedSlots()

    val colorSpec: AnimationSpec<Color> = if (directStill || reduceAnimation || !animated) snap() else tween(colorFadeMillis)
    val (animatedColors, baseColor) = key(snapKey) {
        val slots = tuned.mapIndexed { index, color ->
            animateColorAsState(color, colorSpec, label = "meshColor$index")
        }
        slots to animateColorAsState(held?.base ?: tuned.first().dimmed(), colorSpec, label = "meshBase")
    }
    val target = remember(mix) {
        mix?.prepared?.palette?.tunedSlots()?.let { LegacyAmbientColors(it, it.first().dimmed()) }
    }

    val phase = remember { Animatable(0f) }
    LaunchedEffect(trackKey, reduceAnimation, continuous, animated, paused, mix, settled) {
        when {
            !animated || reduceAnimation -> phase.snapTo(0f)
            paused || mix != null || settled -> Unit
            continuous -> while (isActive) {
                phase.animateTo(
                    targetValue = phase.value + (2 * PI).toFloat(),
                    animationSpec = tween(driftMillis * 4, easing = LinearEasing),
                )
            }
            else -> phase.animateTo(
                targetValue = phase.value + DRIFT_RADIANS,
                animationSpec = tween(driftMillis, easing = FastOutSlowInEasing),
            )
        }
    }

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .clipToBounds()
            .graphicsLayer {
                scaleX = 1.3f
                scaleY = 1.3f
            }
            .then(if (held == null || mix == null) Modifier.background(
                if (directStill) tuned.first().dimmed() else baseColor.value,
            ) else Modifier.drawBehind {
                drawRect(ambientColor(held.base, target?.base, mix.ease()))
            })
            .blur(blurRadius),
    ) {
        val anchors = listOf(
            Offset(0.20f, 0.25f),
            Offset(0.80f, 0.20f),
            Offset(0.75f, 0.80f),
            Offset(0.25f, 0.75f),
        )
        val speeds = listOf(1f, -0.7f, 0.85f, -1.15f)
        val drift = phase.value

        val e = mix?.ease() ?: 0f
        val slots = held?.slots ?: if (directStill) tuned else animatedColors.map { it.value }
        if (held == null && trackKey != null) {
            lastDrawn.colors = LegacyAmbientColors(slots, if (directStill) tuned.first().dimmed() else baseColor.value)
        }
        slots.forEachIndexed { index, slot ->
            val color = ambientColor(slot, target?.slots?.get(index), e)
            val anchor = anchors[index]
            val center = Offset(
                x = (anchor.x + 0.16f * cos(drift * speeds[index] + index * 1.7f)) * size.width,
                y = (anchor.y + 0.16f * sin(drift * speeds[index] * 0.9f + index * 2.3f)) * size.height,
            )
            val radius = size.maxDimension * 0.62f
            drawCircle(
                brush = Brush.radialGradient(
                    colorStops = Array(FADE_CURVE_STOPS + 1) { i ->
                        val t = i / FADE_CURVE_STOPS.toFloat()
                        t to color.copy(alpha = BLOB_ALPHA * (1f - smootherStep(t)))
                    },
                    center = center,
                    radius = radius,
                ),
                radius = radius,
                center = center,
            )
        }

        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(
                    Color.Black.copy(alpha = 0.10f),
                    Color.Black.copy(alpha = 0.38f),
                ),
            ),
        )
    }
}

private class LastLegacyAmbientColors(var colors: LegacyAmbientColors? = null)
private class LegacyAmbientColors(val slots: List<Color>, val base: Color)

private fun MeshPalette.tunedSlots(): List<Color> =
    (colors.ifEmpty { FallbackColors } + FallbackColors).take(4).map { it.tuned() }

private fun ambientColor(from: Color, to: Color?, e: Float): Color = when {
    to == null || e <= 0f -> from
    e >= 1f -> to
    else -> lerp(from, to, e)
}

private const val BLOB_ALPHA = 0.85f

const val MESH_CYCLE_MILLIS = 3_600

val WelcomeMeshPalettes: List<MeshPalette> = listOf(
    MeshPalette(listOf(Color(0xFF7B2FF7), Color(0xFF2F6BFF), Color(0xFF9D4EDD), Color(0xFF1B1464))),
    MeshPalette(listOf(Color(0xFF8E44EC), Color(0xFF4834D4), Color(0xFFB388FF), Color(0xFF240B5C))),
    MeshPalette(listOf(Color(0xFF3A7BFF), Color(0xFF6A5CFF), Color(0xFF00B4FF), Color(0xFF0D1B6E))),
    MeshPalette(listOf(Color(0xFF5E35B1), Color(0xFF3D5AFE), Color(0xFF7C4DFF), Color(0xFF1A237E))),
    MeshPalette(listOf(Color(0xFFA06CFF), Color(0xFF536DFE), Color(0xFFC77DFF), Color(0xFF311B92))),
)

@Composable
fun cyclingMeshPalette(
    palettes: List<MeshPalette>,
    stepMillis: Int = MESH_CYCLE_MILLIS,
    running: Boolean = true,
): MeshPalette {
    val reduceAnimation by PlayerSettings.reduceAnimation.collectAsStateWithLifecycle()
    var step by remember { mutableIntStateOf(0) }
    LaunchedEffect(reduceAnimation, stepMillis, running) {
        if (reduceAnimation || !running) return@LaunchedEffect
        while (isActive) {
            delay(stepMillis.toLong())
            step++
        }
    }
    return palettes[step % palettes.size]
}

@Composable
fun rememberArtworkColors(imageUrl: String?, canvasFrame: ImageBitmap? = null): MeshPalette =
    rememberArtworkColors(imageUrl, canvasFrame, seed = null)

@Composable
internal fun rememberArtworkColors(
    imageUrl: String?, canvasFrame: ImageBitmap?, seed: MeshPalette?, clipKey: Any? = imageUrl,
): MeshPalette {
    val context = LocalPlatformContext.current
    var palette by remember(imageUrl, clipKey) { mutableStateOf(seed ?: MeshPalette(FallbackColors)) }

    LaunchedEffect(imageUrl, clipKey) {
        if (imageUrl == null || seed != null) return@LaunchedEffect
        val next = cachedArtworkPalette(imageUrl) ?: run {
            val bitmap = loadArtworkPaletteBitmap(context, imageUrl) ?: return@LaunchedEffect
            withContext(Dispatchers.Default) { MeshPalette(paletteOf(bitmap)) }
        }
        artworkPaletteCache[imageUrl] = next
        palette = next
    }

    LaunchedEffect(imageUrl, clipKey, canvasFrame) {
        val frame = canvasFrame ?: return@LaunchedEffect
        if (isLikelyBlackFrame(frame)) return@LaunchedEffect
        val colors = withContext(Dispatchers.Default) { paletteOf(frame) }
        palette = MeshPalette(colors)
    }
    return palette
}

private val artworkPaletteCache = object : LinkedHashMap<String, MeshPalette>(0, 0.75f, true) {
    override fun removeEldestEntry(eldest: Map.Entry<String, MeshPalette>) = size > 8
}

internal fun cachedArtworkPalette(imageUrl: String?): MeshPalette? = imageUrl?.let(artworkPaletteCache::get)

internal suspend fun prefetchArtworkPalette(context: PlatformContext, imageUrl: String): MeshPalette? {
    cachedArtworkPalette(imageUrl)?.let { return it }
    val bitmap = loadArtworkPaletteBitmap(context, imageUrl) ?: return null
    val palette = withContext(Dispatchers.Default) { MeshPalette(paletteOf(bitmap)) }
    artworkPaletteCache[imageUrl] = palette
    return palette
}

private suspend fun loadArtworkPaletteBitmap(context: PlatformContext, imageUrl: String): ImageBitmap? {
    val request = ImageRequest.Builder(context)
        .data(imageUrl)
        .size(128)
        .forPixelAccess()
        .build()
    val result = SingletonImageLoader.get(context).execute(request)
    return (result as? SuccessResult)?.image?.toImageBitmap()
}

private const val DRIFT_RADIANS = (PI * 0.45f).toFloat()

fun artworkMeshColors(bitmap: ImageBitmap): List<Color> = paletteOf(bitmap)


private fun paletteOf(bitmap: ImageBitmap): List<Color> {
    fun swatchesOf(clearFilters: Boolean): List<Color> =
        paletteSwatches(bitmap, 24, clearFilters)
            .sortedByDescending { it.population }
            .map { Color(it.rgb) }

    val found = swatchesOf(clearFilters = false).ifEmpty {
        swatchesOf(clearFilters = true)
    }

    val distinct = found.distinctEnough()
    return when {
        distinct.isEmpty() -> FallbackColors
        distinct.size >= 4 -> distinct.take(4)
        else -> distinct.expandedToFour()
    }
}

private fun List<Color>.distinctEnough(): List<Color> {
    val kept = mutableListOf<Color>()
    forEach { color -> if (kept.none { it.isCloseTo(color) }) kept += color }
    return kept
}

private fun Color.isCloseTo(other: Color): Boolean {
    val a = hsl()
    val b = other.hsl()
    val hueGap = abs(a[0] - b[0]).let { min(it, 360f - it) }
    return hueGap < 15f && abs(a[2] - b[2]) < 0.12f
}

private fun List<Color>.expandedToFour(): List<Color> {
    val out = toMutableList()
    var step = 1
    while (out.size < 4) {
        out += this[(out.size - size) % size].shifted(24f * step, 0.12f * step)
        step++
    }
    return out
}

private fun Color.shifted(hue: Float, lightness: Float): Color {
    val hsl = hsl()
    hsl[0] = (hsl[0] + hue) % 360f
    hsl[2] = (hsl[2] + lightness).coerceIn(0.2f, 0.7f)
    return Color(ColorUtils.HSLToColor(hsl))
}

private fun Color.hsl(): FloatArray =
    FloatArray(3).also { ColorUtils.colorToHSL(toArgb(), it) }

private fun Color.tuned(): Color {
    val hsl = FloatArray(3)
    ColorUtils.colorToHSL(toArgb(), hsl)
    hsl[1] = (hsl[1] * 1.35f).coerceAtMost(1f)
    hsl[2] = hsl[2].coerceIn(0.28f, 0.58f)
    return Color(ColorUtils.HSLToColor(hsl))
}

private fun Color.dimmed(): Color {
    val hsl = FloatArray(3)
    ColorUtils.colorToHSL(toArgb(), hsl)
    hsl[2] = 0.12f
    return Color(ColorUtils.HSLToColor(hsl))
}
