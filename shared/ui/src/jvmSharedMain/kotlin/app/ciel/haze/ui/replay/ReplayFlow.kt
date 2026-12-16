package app.ciel.haze.ui.replay

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/**
 * Apple Music Replay's look: pink, magenta, violet and blue flowing into each
 * other, live, for as long as it is on screen. Soft radial light over a
 * diagonal wash, so there is no blur to redraw; a few gradients a frame is
 * cheap enough for a badge, a card or a whole page. The system's
 * "remove animations" holds it still.
 */
@Composable
fun Modifier.replayFlow(): Modifier {
    val t by rememberInfiniteTransition(label = "replayFlow").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(FLOW_MILLIS, easing = LinearEasing), RepeatMode.Restart),
        label = "replayFlowPhase",
    )
    return drawBehind {
        val a = (t * 2f * PI).toFloat()
        val w = size.width
        val h = size.height
        val r = max(w, h)
        // The wash turns slowly, so the light never pools in one corner.
        drawRect(
            Brush.linearGradient(
                listOf(ReplayPink, ReplayMagenta, ReplayViolet, ReplayBlue),
                start = Offset(w * (0.5f + 0.5f * cos(a)), h * (0.5f + 0.5f * sin(a))),
                end = Offset(w * (0.5f - 0.5f * cos(a)), h * (0.5f - 0.5f * sin(a))),
            ),
        )
        // Three lights on their own orbits; the different speeds keep them from lining up.
        for ((i, color) in Lights.withIndex()) {
            val phase = a * (i + 1) + i * 2.1f
            val center = Offset(
                w * (0.5f + 0.38f * cos(phase)),
                h * (0.5f + 0.38f * sin(phase * 0.8f + i)),
            )
            drawRect(Brush.radialGradient(listOf(color, color.copy(alpha = 0f)), center, r * 0.62f))
        }
    }
}

private const val FLOW_MILLIS = 14_000

val ReplayPink = Color(0xFFFF2E63)
val ReplayMagenta = Color(0xFFD62AAE)
val ReplayViolet = Color(0xFF7B3FF2)
val ReplayBlue = Color(0xFF2D6BFF)
private val Lights = listOf(
    ReplayPink.copy(alpha = 0.85f),
    ReplayBlue.copy(alpha = 0.75f),
    Color(0xFFFF7A59).copy(alpha = 0.55f),
)
