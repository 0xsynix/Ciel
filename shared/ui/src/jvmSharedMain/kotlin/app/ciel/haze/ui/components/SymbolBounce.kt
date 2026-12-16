package app.ciel.haze.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.ciel.haze.ui.player.PlayerSettings

/** The app's Reduce animation setting or the system's "remove animations", whichever is on. */
@Composable
fun rememberReducedMotion(): Boolean {
    val app by PlayerSettings.reduceAnimation.collectAsStateWithLifecycle()
    val system = rememberCoroutineScope().coroutineContext[MotionDurationScale]?.scaleFactor == 0f
    return app || system
}

/**
 * Whole-glyph bounce for icons that are plain vectors rather than SF Symbol
 * objects (the per-layer bounce needs `SymbolIcon`). Plays once when [key]
 * changes after first composition and [play] is true; never on first show or
 * recomposition, and never under reduced motion.
 */
@Composable
fun Modifier.symbolBounce(key: Any?, play: Boolean = true): Modifier {
    val reduced = rememberReducedMotion()
    val scale = remember { Animatable(1f) }
    var last by remember { mutableStateOf(key) }
    LaunchedEffect(key) {
        if (key == last) return@LaunchedEffect
        last = key
        if (!play || reduced) return@LaunchedEffect
        scale.animateTo(BOUNCE_PEAK, tween(BOUNCE_UP_MS))
        scale.animateTo(1f, spring(dampingRatio = 0.4f, stiffness = Spring.StiffnessMedium))
    }
    return graphicsLayer { scaleX = scale.value; scaleY = scale.value }
}

private const val BOUNCE_PEAK = 1.22f
private const val BOUNCE_UP_MS = 90
