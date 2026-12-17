package app.ciel.haze.ui.onboarding

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.ui.graphics.TileMode
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

@Composable
internal fun Modifier.liveBlue(on: Boolean = true): Modifier {
    val motion = rememberInfiniteTransition(label = "liveBlue")
    val drift by motion.animateFloat(0f, 1f, infiniteRepeatable(tween(7000, easing = LinearEasing)), label = "liveBlueDrift")
    val glow by motion.animateFloat(0f, 1f, infiniteRepeatable(tween(3100, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "liveBlueGlow")
    val strength by animateFloatAsState(if (on) 1f else 0f, tween(220), label = "liveBlueStrength")
    return drawBehind {
        if (strength == 0f || size.minDimension <= 0f) return@drawBehind
        val angle = drift * 2f * PI.toFloat()
        val start = Offset(size.width * (0.5f + 0.6f * cos(angle)), size.height * (0.5f + 0.9f * sin(angle)))
        val end = Offset(size.width - start.x, size.height - start.y)
        drawRect(Brush.linearGradient(LIVE_BLUES, start, end, TileMode.Mirror), alpha = strength)
        drawRect(
            Brush.radialGradient(
                listOf(Color(0x70BFE9FF), Color.Transparent),
                center = Offset(size.width * (0.15f + 0.7f * glow), size.height * 0.25f),
                radius = max(size.width, size.height) * 0.6f,
            ),
            alpha = strength,
        )
    }
}

private val LIVE_BLUES = listOf(Color(0xFF0A3DFF), Color(0xFF0A84FF), Color(0xFF00C2FF), Color(0xFF5B5BFF), Color(0xFF0A3DFF))
