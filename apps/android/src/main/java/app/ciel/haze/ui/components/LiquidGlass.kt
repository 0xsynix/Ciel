/*
 * The glass rendering itself is Kyant0/backdrop (Apache-2.0), vendored at
 * [app.ciel.haze.ui.components.backdrop] — see that package for the
 * upstream attribution. This file is the integration glue, adapted from
 * EchoMusicApp/Echo-Music's GlassEffectConfig/Modifier.liquidGlass
 * (GPL-3.0). Its tuning comes from the shared [app.ciel.haze.data.settings.GlassTuning]
 * (presets and sliders, merged with the Convx donor's tuning) through
 * [app.ciel.haze.data.settings.resolveGlass]. Used by the floating nav and tab
 * bars and, while enabled, the app-wide floating top controls.
 */
package app.ciel.haze.ui.components

import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.ciel.haze.data.settings.AppSettings
import app.ciel.haze.data.settings.GlassMaterial
import app.ciel.haze.data.settings.GlassSpec
import app.ciel.haze.data.settings.resolveGlass
import app.ciel.haze.ui.components.backdrop.Backdrop
import app.ciel.haze.ui.components.backdrop.backdrops.LayerBackdrop
import app.ciel.haze.ui.components.backdrop.drawBackdrop
import app.ciel.haze.ui.components.backdrop.effects.blur
import app.ciel.haze.ui.components.backdrop.effects.colorControls
import app.ciel.haze.ui.components.backdrop.effects.lens
import app.ciel.haze.ui.components.backdrop.highlight.Highlight
import app.ciel.haze.ui.components.backdrop.highlight.HighlightElement
import app.ciel.haze.ui.components.backdrop.internal.ShapeProvider
import app.ciel.haze.ui.components.backdrop.shadow.Shadow
import androidx.compose.ui.unit.dp

val LocalLiquidGlassEnabled = staticCompositionLocalOf { false }

val LocalAppBackdrop = staticCompositionLocalOf<Backdrop> { error("No AppBackdrop provided") }

internal val LocalGlassExport = compositionLocalOf<LayerBackdrop?> { null }

fun isGlassSupported(sdkInt: Int = Build.VERSION.SDK_INT): Boolean = sdkInt >= Build.VERSION_CODES.S

private const val LENS_MAX_DP = 48f

private const val GLASS_RESOLUTION_SCALE = 0.33f

private const val FROST_RESOLUTION_SCALE = 0.25f

private const val FROST_MIN_BLUR_DP = 16f

internal val GLASS_EDGE_WIDTH = 0.5.dp
internal val GLASS_EDGE_COLOR = Color.White.copy(alpha = 0.10f)

@Composable
fun glassContentColor(): Color =
    if (MaterialTheme.colorScheme.surface.luminance() > 0.5f) Color.Black else Color.White

@Composable
fun glassIndicatorColor(): Color =
    if (MaterialTheme.colorScheme.surface.luminance() > 0.5f) {
        Color.White.copy(alpha = 0.5f)
    } else {
        Color.White.copy(alpha = DARK_INDICATOR_OPACITY)
    }

private const val DARK_INDICATOR_OPACITY = 0.14f

@Composable
fun Modifier.lightweightLiquidGlass(
    shape: CornerBasedShape,
    fallbackColor: Color,
): Modifier {
    val useGlass = LocalLiquidGlassEnabled.current && isGlassSupported()
    val spec = rememberGlassSpec(GlassMaterial.FloatingControl)
    val glassTint = themeGlassTint()
    val shapeProvider = ShapeProvider { shape }

    return clip(shape)
        .background(
            color = if (useGlass && !spec.opaque) glassTint.copy(alpha = spec.surfaceOpacity) else fallbackColor,
            shape = shape,
        )
        .then(
            if (useGlass) {
                HighlightElement(
                    shapeProvider = shapeProvider,
                    highlight = { Highlight.Default },
                )
            } else {
                Modifier
            },
        )
        .border(GLASS_EDGE_WIDTH, GLASS_EDGE_COLOR, shape)
}

@Composable
fun Modifier.liquidGlassRim(shape: CornerBasedShape): Modifier {
    if (!LocalLiquidGlassEnabled.current || !isGlassSupported()) return this
    val shapeProvider = remember(shape) { ShapeProvider { shape } }
    return then(
        HighlightElement(
            shapeProvider = shapeProvider,
            highlight = { Highlight.Default },
        ),
    )
}

@Composable
fun Modifier.liquidGlass(
    shape: CornerBasedShape,
    surfaceTint: Color? = null,
    material: GlassMaterial = GlassMaterial.NavigationBar,
    backdropOverride: Backdrop? = null,
): Modifier {
    if (!isGlassSupported()) return this
    val spec = rememberGlassSpec(material)
    if (spec.opaque) {
        return background(MaterialTheme.colorScheme.surface, shape)
            .border(GLASS_EDGE_WIDTH, GLASS_EDGE_COLOR, shape)
    }
    val glassPerformance by AppSettings.glassPerformance.collectAsStateWithLifecycle()
    val backdrop = backdropOverride ?: LocalAppBackdrop.current
    val exportedBackdrop = LocalGlassExport.current
    val density = LocalDensity.current
    val resolutionScale = if (glassPerformance && spec.blurDp >= FROST_MIN_BLUR_DP) FROST_RESOLUTION_SCALE else GLASS_RESOLUTION_SCALE
    val blurPx = with(density) { spec.blurDp.dp.toPx() } * resolutionScale
    val lensHeightPx = with(density) { (spec.lensHeight * LENS_MAX_DP).dp.toPx() } * resolutionScale
    val lensAmountPx = with(density) { (spec.lensAmount * LENS_MAX_DP).dp.toPx() } * resolutionScale
    val surfaceTintColor = surfaceTint ?: themeGlassTint().copy(alpha = spec.surfaceOpacity)
    val highlight = Highlight.Default.copy(alpha = spec.highlightOpacity)

    return drawBackdrop(
        backdrop = backdrop,
        shape = { shape },
        effects = {
            colorControls(saturation = spec.saturation)
            blur(blurPx)
            if (spec.lensAmount > 0f && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                lens(
                    refractionHeight = lensHeightPx,
                    refractionAmount = lensAmountPx,
                    depthEffect = spec.depthEffect,
                    chromaticAberration = spec.chromaticAberration,
                )
            }
        },
        highlight = { highlight },
        shadow = { Shadow.Default },
        onDrawSurface = {
            drawRect(color = surfaceTintColor, size = size)
        },
        exportedBackdrop = exportedBackdrop,
        backdropScale = resolutionScale,
    )
}

@Composable
fun rememberGlassSpec(material: GlassMaterial): GlassSpec {
    val tuning by AppSettings.glassTuning.collectAsStateWithLifecycle()
    val reduceDynamicBlur by AppSettings.reduceDynamicBlur.collectAsStateWithLifecycle()
    val performance by AppSettings.glassPerformance.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val highContrast = remember(context) {
        runCatching { Settings.Secure.getInt(context.contentResolver, "high_text_contrast_enabled", 0) == 1 }
            .getOrDefault(false)
    }
    return remember(material, tuning, reduceDynamicBlur, highContrast, performance) {
        resolveGlass(material, tuning, reduceTransparency = reduceDynamicBlur || highContrast, performance = performance)
    }
}

@Composable
private fun themeGlassTint(): Color =
    if (MaterialTheme.colorScheme.surface.luminance() > 0.5f) Color(0xFFFAFAFA) else Color(0xFF121212)
