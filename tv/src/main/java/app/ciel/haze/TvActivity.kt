@file:androidx.media3.common.util.UnstableApi

package app.ciel.haze

import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.vectorResource
import androidx.activity.viewModels
import androidx.core.view.WindowCompat
import app.ciel.haze.data.listentogether.JamInviteLink
import app.ciel.haze.playback.MusicLink
import app.ciel.haze.playback.PlayerDeepLink
import app.ciel.haze.playback.rememberMediaController
import app.ciel.haze.playback.rememberPlayerState
import app.ciel.haze.ui.MainViewModel
import app.ciel.haze.ui.theme.CielTheme
import app.ciel.haze.ui.tv.TvApp
import app.ciel.haze.ui.tv.display.TvRefreshRateController
import app.ciel.haze.ui.tv.theme.CielTvTheme

/**
 * Dedicated TV Activity for Android TV, Google TV, and Fire TV devices.
 * Launched via `android.intent.category.LEANBACK_LAUNCHER`.
 */
class TvActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        app.ciel.haze.data.link.LinkHub.init(applicationContext, "tv")
        app.ciel.haze.data.link.LinkRelay.connect()

        // Attach TV Refresh Rate and Display Controller
        TvRefreshRateController.attach(this)

        // Make window full edge-to-edge for 1080p/4K television screens
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS)

        val playIntro = savedInstanceState == null &&
            (intent?.hasCategory(Intent.CATEGORY_LEANBACK_LAUNCHER) == true || intent?.hasCategory(Intent.CATEGORY_LAUNCHER) == true)
        setContent {
            var showIntro by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(playIntro) }
            CielTvTheme {
                // The phone's Material theme too, so the components shared with
                // it (lyrics, mood sleeves) are set in SF Pro on its type scale.
                CielTheme(darkTheme = true) {
                    val mediaController = rememberMediaController()
                    val playerState = rememberPlayerState(mediaController)
                    // What a paired phone's remote control drives.
                    androidx.compose.runtime.DisposableEffect(mediaController) {
                        app.ciel.haze.data.link.LinkRemote.controller = mediaController
                        onDispose { if (app.ciel.haze.data.link.LinkRemote.controller === mediaController) app.ciel.haze.data.link.LinkRemote.controller = null }
                    }

                    androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.fillMaxSize()) {
                        TvApp(
                            viewModel = viewModel,
                            mediaController = mediaController,
                            playerState = playerState,
                        )
                        if (showIntro) {
                            app.ciel.haze.ui.intro.CielIntro(
                                logo = androidx.compose.ui.graphics.vector.ImageVector.vectorResource(R.drawable.ic_logo),
                                onFinished = { showIntro = false },
                            )
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        consumeLinks(intent)
    }

    private fun consumeLinks(intent: Intent) {
        PlayerDeepLink.consume(intent)
        JamInviteLink.consume(intent)
        MusicLink.consume(intent)
    }

    override fun onDestroy() {
        // Closing the app (back out of Home, or the task being swiped away)
        // pauses the music rather than leaving it playing behind the launcher.
        if (isFinishing) {
            runCatching {
                val future = androidx.media3.session.MediaController.Builder(
                    applicationContext,
                    androidx.media3.session.SessionToken(
                        applicationContext,
                        android.content.ComponentName(
                            applicationContext,
                            app.ciel.haze.playback.PlaybackService::class.java,
                        ),
                    ),
                ).buildAsync()
                future.addListener({
                    runCatching { future.get().run { pause(); release() } }
                }, androidx.core.content.ContextCompat.getMainExecutor(applicationContext))
            }
        }
        super.onDestroy()
        TvRefreshRateController.detach()
    }
}
