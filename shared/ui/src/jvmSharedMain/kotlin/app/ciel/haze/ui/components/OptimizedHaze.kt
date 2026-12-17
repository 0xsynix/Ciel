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

fun menuFrost(fill: Color, alpha: Float = MENU_FROST_ALPHA): HazeBlurStyle = HazeBlurStyle {
    backgroundColor(fill)
    colorEffects(listOf(HazeColorEffect.tint(fill.copy(alpha = alpha))))
    blurRadius(24.dp)
    noiseFactor(0f)
    fallbackColorEffect(HazeColorEffect.tint(fill))
}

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

const val MENU_FROST_ALPHA = 0.80f

val MenuFrostDark = Color(0xFF1C1C1E)
