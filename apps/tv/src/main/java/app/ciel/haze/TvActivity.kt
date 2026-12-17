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

class TvActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()
    private val yearByYear: app.ciel.haze.games.YearByYearViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        intent?.let(::consumeLinks)
        app.ciel.haze.data.link.LinkHub.init(applicationContext, "tv")
        app.ciel.haze.data.link.LinkRelay.connect()

        TvRefreshRateController.attach(this)

        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS)

        val playIntro = savedInstanceState == null &&
            (intent?.hasCategory(Intent.CATEGORY_LEANBACK_LAUNCHER) == true || intent?.hasCategory(Intent.CATEGORY_LAUNCHER) == true)
        setContent {
            var showIntro by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(playIntro) }
            CielTvTheme {
                CielTheme(darkTheme = true) {
                    val mediaController = rememberMediaController()
                    val playerState = rememberPlayerState(mediaController)
                    androidx.compose.runtime.DisposableEffect(mediaController) {
                        app.ciel.haze.data.link.LinkRemote.controller = mediaController
                        onDispose { if (app.ciel.haze.data.link.LinkRemote.controller === mediaController) app.ciel.haze.data.link.LinkRemote.controller = null }
                    }

                    androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.fillMaxSize()) {
                        TvApp(
                            viewModel = viewModel,
                            yearByYear = yearByYear,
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
