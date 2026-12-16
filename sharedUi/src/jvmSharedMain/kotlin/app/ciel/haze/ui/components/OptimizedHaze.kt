package app.ciel.haze.ui.components

import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazePerformanceMode
import dev.chrisbanes.haze.HazeSourceSelection
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.blur.HazeBlurStyle
import dev.chrisbanes.haze.blur.HazeColorEffect
import dev.chrisbanes.haze.blur.hazeBlur

/**
 * Use a lower quality setting for broad blurs on scrolling surfaces.
 * [allSources] is for overlays beside the sources, never inside one of them.
 */
fun Modifier.optimizedHazeEffect(
    state: HazeState,
    style: HazeBlurStyle,
    allSources: Boolean = false,
    qualityFraction: Float = 0.33f,
): Modifier = hazeBlur(
    input = if (allSources) {
        HazeInput.Sources(state, selection = HazeSourceSelection.All)
    } else {
        HazeInput.Backdrop(state)
    },
    style = style,
    performanceMode = HazePerformanceMode.Fixed(qualityFraction),
)

/** The menu and player panels share a tinted blur with a solid fallback. */
fun menuFrost(fill: Color, alpha: Float = MENU_FROST_ALPHA): HazeBlurStyle = HazeBlurStyle {
    backgroundColor(fill)
    colorEffects(listOf(HazeColorEffect.tint(fill.copy(alpha = alpha))))
    blurRadius(24.dp)
    noiseFactor(0f)
    fallbackColorEffect(HazeColorEffect.tint(fill))
}

/**
 * The player and its overlays inherit the same z-index from the outer page.
 * Select every source on the player's own state so its video remains visible
 * under the drawers. A lower quality setting keeps the per-frame cost down.
 */
fun Modifier.liveMenuFrost(
    state: HazeState,
    fill: Color,
    alpha: Float = MENU_FROST_ALPHA,
): Modifier = optimizedHazeEffect(
    state = state,
    style = menuFrost(fill, alpha),
    allSources = true,
    qualityFraction = 0.10f,
)

/** How much of the slab covers the frost on the player's drawers and popups. */
const val MENU_FROST_ALPHA = 0.80f

/** The menu panel's charcoal, and the player's — which is dark whatever the theme. */
val MenuFrostDark = Color(0xFF1C1C1E)
