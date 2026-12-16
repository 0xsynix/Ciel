/*
 * The glass rendering itself is Kyant0/backdrop (Apache-2.0), vendored at
 * [app.ciel.haze.ui.components.backdrop] — see that package for the
 * upstream attribution. This file is the integration glue, adapted from
 * EchoMusicApp/Echo-Music's GlassEffectConfig/Modifier.liquidGlass
 * (GPL-3.0). Its tuning comes from the shared [app.ciel.haze.data.settings.GlassTuning]
 * (presets and sliders, merged with the Convx donor's tuning) through
 * [app.ciel.haze.data.settings.resolveGlass]. Used by the floating nav and tab
 * bars and, while enabled, the app-wide floating top controls. The per-material
 * face (saturation, black and white points) and shadows follow NEORUAA/Glasmio's
 * regular glass materials (Apache-2.0); see [GlasmioFace].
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
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp

/** Whether the liquid glass nav bar is turned on — see [AppSettings.liquidGlass]. */
val LocalLiquidGlassEnabled = staticCompositionLocalOf { false }

/** The backdrop content (app UI) that a liquid glass surface samples from. */
val LocalAppBackdrop = staticCompositionLocalOf<Backdrop> { error("No AppBackdrop provided") }

/**
 * Where a [liquidGlass] surface composed under it also records the glass it
 * draws — the sampled, blurred and tinted backdrop, without its rim or shadow —
 * so a lens above it can refract that surface rather than the page behind it.
 * The tab bar's travelling selection pill is the one reader; see
 * [app.ciel.haze.ui.components.floatingtabbar.GlassSelectionPill].
 */
internal val LocalGlassExport = compositionLocalOf<LayerBackdrop?> { null }

/**
 * The backdrop blur pipeline requires [android.graphics.RenderEffect] on a
 * [android.graphics.RenderNode], available from Android 12 (API 31).
 */
fun isGlassSupported(sdkInt: Int = Build.VERSION.SDK_INT): Boolean = sdkInt >= Build.VERSION_CODES.S

/** Full-scale lens height and amount; [GlassTuning] picks a fraction of it. */
private const val LENS_MAX_DP = 48f

/**
 * Resolution fraction the glass surface records and processes its backdrop at.
 *
 * A third, which is what Echo's `glassResolutionScale` comes to at this blur
 * radius. It was briefly raised to a half while the sharp-text bug was being
 * chased — wrongly, as it turned out: the cause was a transparent backdrop, not
 * the resample (see MainActivity's `paintBackdrop`). A third is nine times fewer
 * pixels than full resolution through the colour matrix, the blur and the lens
 * shader, on as many as six surfaces at once in the middle of a fold, and the
 * blur is what hides the upscale.
 */
private const val GLASS_RESOLUTION_SCALE = 0.33f

/**
 * The resolution under [AppSettings.glassPerformance]. With no lens to bend what
 * is behind it the frost is wider ([resolveGlass] sets its floor), and that wider
 * blur hides a smaller recording: about 6% of the surface's pixels, not 11%.
 */
private const val FROST_RESOLUTION_SCALE = 0.25f

/**
 * The hairline along a bar's edge, and what stands in for the glass rim
 * wherever the glass itself is not drawn.
 *
 * A surface filled with the theme's own `surface` colour has no edge of its own
 * against a dark page — it is the same near-black the page is. The glass gets
 * its edge from [Highlight], and this is that edge for everything that does not.
 */
internal val GLASS_EDGE_WIDTH = 0.5.dp
internal val GLASS_EDGE_COLOR = Color.White.copy(alpha = 0.10f)

/**
 * Icon and label colour for content sitting on a glass surface.
 *
 * Glass shows whatever is behind it rather than the theme's surface colour, so
 * the usual onSurface greys have nothing dependable to sit against. Pure black
 * or white off the theme's luminance is the only tint that holds against
 * arbitrary artwork, and it is what Echo's own glass nav bar uses.
 */
@Composable
fun glassContentColor(): Color =
    if (MaterialTheme.colorScheme.surface.luminance() > 0.5f) Color.Black else Color.White

/**
 * Selected-tab indicator colour for a glass surface: white in both themes.
 *
 * In light theme that is the inverse of [glassContentColor], a bright lift
 * behind a dark glyph. In dark theme it is a faint white lift over the bar's
 * dark glass rather than a black scrim pressed into it — the selected tab is
 * raised out of the bar, as on iOS, not sunk.
 */
@Composable
fun glassIndicatorColor(): Color =
    if (MaterialTheme.colorScheme.surface.luminance() > 0.5f) {
        Color.White.copy(alpha = 0.5f)
    } else {
        Color.White.copy(alpha = DARK_INDICATOR_OPACITY)
    }

/** The selected tab's pill in dark theme, a step whiter than the bar. */
private const val DARK_INDICATOR_OPACITY = 0.14f

/**
 * A lightweight visual match for liquid glass over a stable background.
 *
 * This keeps the same translucent tint, directional highlight and hairline as
 * [liquidGlass], but intentionally performs no backdrop capture, blur, lens
 * refraction or shadow rendering. When Liquid Glass is disabled or unsupported,
 * [fallbackColor] preserves the control's existing filled appearance.
 */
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

/**
 * Just the rim of liquid glass — the directional [Highlight] that catches the
 * light along a glass edge — for a control that keeps its own fill.
 *
 * Over a flat, stable page the blur and lens of [liquidGlass] would sample a
 * single colour and change nothing a reader could see; the rim is the part
 * that reads as glass. No backdrop capture, so it costs a stroke. Nothing at
 * all while Liquid Glass is off or unsupported.
 */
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

/**
 * Renders this composable as a liquid glass surface sampling [LocalAppBackdrop]:
 * vibrancy, blur and lens refraction, then a theme-adaptive surface tint (light
 * glass on light theme, dark on dark). Returns the receiver unchanged on devices
 * without RenderEffect support — callers should still gate on [isGlassSupported]
 * to fall back to the regular Haze treatment there.
 *
 * Under "reduce dynamic blur" the surface is filled solid instead, which is what
 * that setting promises everywhere else in the app. It is checked here rather
 * than at each call site so there is one answer to it: [MainActivity] also stops
 * recording the backdrop layer when it is on, and a surface that still tried to
 * sample would be sampling a layer nothing is drawing into.
 *
 * Under [AppSettings.glassPerformance] the lens goes and the blur frosts instead,
 * for phones that can't spare the refraction shader. The vibrancy, tint, rim and
 * shadow are the same either way.
 *
 * [shape] is restricted to [CornerBasedShape] because the backdrop's lens effect
 * throws for any other shape type.
 */
@Composable
fun Modifier.liquidGlass(
    shape: CornerBasedShape,
    /** Drawn over the glass in place of the theme's default tint, when set. */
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
    val resolutionScale = if (glassPerformance) FROST_RESOLUTION_SCALE else GLASS_RESOLUTION_SCALE
    val blurPx = with(density) { spec.blurDp.dp.toPx() } * resolutionScale
    val lensHeightPx = with(density) { (spec.lensHeight * LENS_MAX_DP).dp.toPx() } * resolutionScale
    val lensAmountPx = with(density) { (spec.lensAmount * LENS_MAX_DP).dp.toPx() } * resolutionScale
    val surfaceTintColor = surfaceTint ?: themeGlassTint().copy(alpha = spec.surfaceOpacity)
    val highlight = Highlight.Default.copy(alpha = spec.highlightOpacity)
    val face = GlasmioFace.of(material, dark = MaterialTheme.colorScheme.surface.luminance() <= 0.5f)

    return drawBackdrop(
        backdrop = backdrop,
        shape = { shape },
        effects = {
            // Glasmio's face at the default vibrancy; the user's slider still scales it.
            colorControls(
                brightness = face.brightness,
                contrast = face.contrast,
                saturation = spec.saturation * face.saturation / DEFAULT_SATURATION,
            )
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
        shadow = { face.shadow },
        onDrawSurface = {
            drawRect(color = surfaceTintColor, size = size)
        },
        exportedBackdrop = exportedBackdrop,
        backdropScale = resolutionScale,
    )
}

/**
 * The [GlassSpec] for [material] from the user's [AppSettings.glassTuning]. Opaque
 * under "reduce dynamic blur" or the system's high-contrast text (Android has no
 * reduce-transparency switch; that is its nearest), which is what those settings
 * promise everywhere else in the app.
 */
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

/** What [GlassSpec.saturation] comes to at the default vibrancy of 1. */
private const val DEFAULT_SATURATION = 1.5f

/**
 * NEORUAA/Glasmio's regular glass (Apache-2.0), on Kyant0's linear colour matrix.
 *
 * Glasmio maps backdrop luminance from 0..1 to black..white (light 0.4..1.03,
 * dark 0.125..1.125) after a dark-theme roll-off that caps it at 0.6 for small
 * controls and 0.35 for menus and sheets; here that is a contrast and brightness
 * with the same end points. Shadows: 4 dp for controls, 24 dp for menus and
 * sheets, both 8 dp down, black at 0.3 times the material's opacity.
 */
private class GlasmioFace(val contrast: Float, val brightness: Float, val saturation: Float, val shadow: Shadow) {
    companion object {
        private fun face(black: Float, top: Float, saturation: Float, shadowRadius: Float, shadowAlpha: Float): GlasmioFace {
            val contrast = top - black
            return GlasmioFace(
                contrast = contrast,
                brightness = black - 0.5f + 0.5f * contrast,
                saturation = saturation,
                shadow = Shadow(
                    radius = shadowRadius.dp,
                    offset = DpOffset(0.dp, 8.dp),
                    color = Color.Black.copy(alpha = 0.3f),
                    alpha = shadowAlpha,
                ),
            )
        }
        private val SmallLight = face(0.4f, 1.03f, 1.2f, 4f, 0.04f)
        private val SmallDark = face(0.125f, 0.125f + 0.6f, 1.3f, 4f, 0.04f)
        private val LargeLight = face(0.4f, 1.03f, 1.2f, 24f, 0.6f)
        private val LargeDark = face(0.125f, 0.125f + 0.35f, 1.3f, 24f, 0.6f)

        fun of(material: GlassMaterial, dark: Boolean): GlasmioFace = when (material) {
            GlassMaterial.NavigationBar, GlassMaterial.TabBar, GlassMaterial.FloatingControl ->
                if (dark) SmallDark else SmallLight
            else -> if (dark) LargeDark else LargeLight
        }
    }
}
