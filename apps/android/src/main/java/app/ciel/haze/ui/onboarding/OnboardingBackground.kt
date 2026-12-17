package app.ciel.haze.ui.onboarding

import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.RenderEffect
import android.graphics.Shader
import android.os.Build
import android.view.TextureView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import app.ciel.haze.R
import app.ciel.haze.ui.replay.replayFlow
import kotlin.math.max

@Composable
internal fun OnboardingBackground() {
    val context = LocalContext.current
    var failed by remember { mutableStateOf(false) }
    val player = remember {
        ExoPlayer.Builder(context).build().apply {
            volume = 0f
            repeatMode = Player.REPEAT_MODE_ONE
            setMediaItem(MediaItem.fromUri("android.resource://${context.packageName}/${R.raw.onboarding_background}"))
            prepare()
        }
    }
    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) { failed = true }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener); player.release() }
    }
    LifecycleResumeEffect(player) {
        player.play()
        onPauseOrDispose { player.pause() }
    }

    Box(Modifier.fillMaxSize().background(Color(0xFF02040A))) {
        if (failed) {
            Box(Modifier.fillMaxSize().replayFlow())
        } else {
            BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                val density = LocalDensity.current
                val scale = max(constraints.maxWidth / VIDEO_W, constraints.maxHeight / VIDEO_H) * ZOOM
                val effect = remember {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        val blurPx = with(density) { BLUR.toPx() }
                        RenderEffect.createChainEffect(
                            RenderEffect.createColorFilterEffect(
                                ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(SATURATION) }),
                            ),
                            RenderEffect.createBlurEffect(blurPx, blurPx, Shader.TileMode.CLAMP),
                        ).asComposeRenderEffect()
                    } else null
                }
                AndroidView(
                    factory = { TextureView(it).also(player::setVideoTextureView) },
                    modifier = Modifier
                        .requiredSize(with(density) { (VIDEO_W * scale).toDp() }, with(density) { (VIDEO_H * scale).toDp() })
                        .graphicsLayer { renderEffect = effect },
                )
            }
        }
        Box(
            Modifier.fillMaxSize().drawBehind {
                drawRect(
                    Brush.radialGradient(
                        0f to Color(0x8F030816),
                        0.78f to Color(0xC202040C),
                        1f to Color(0xC202040C),
                        center = Offset(size.width / 2, size.height * 0.35f),
                        radius = size.maxDimension * 0.75f,
                    ),
                )
            },
        )
    }
}

private const val VIDEO_W = 1920f
private const val VIDEO_H = 1080f
private const val ZOOM = 1.05f
private const val SATURATION = 1.1f
private val BLUR = androidx.compose.ui.unit.Dp(8f)
