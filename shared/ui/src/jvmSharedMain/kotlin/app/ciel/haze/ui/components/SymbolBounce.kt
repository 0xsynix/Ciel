package app.ciel.haze.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.MotionDurationScale
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.ciel.haze.ui.player.PlayerSettings

/** The app's Reduce animation setting or the system's "remove animations", whichever is on. */
@Composable
fun rememberReducedMotion(): Boolean {
    val app by PlayerSettings.reduceAnimation.collectAsStateWithLifecycle()
    val system = rememberCoroutineScope().coroutineContext[MotionDurationScale]?.scaleFactor == 0f
    return app || system
}
