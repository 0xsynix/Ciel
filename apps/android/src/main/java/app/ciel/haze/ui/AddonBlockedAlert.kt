package app.ciel.haze.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.ciel.haze.R
import app.ciel.haze.data.model.Song
import app.ciel.haze.data.settings.AppSettings
import app.ciel.haze.data.settings.AudioQuality
import app.ciel.haze.data.sources.SourceRegistry
import app.ciel.haze.ui.components.InfoAlert
import dev.chrisbanes.haze.HazeState

/**
 * Says why an addon row in the search results won't play, in an alert rather
 * than a toast, because the answer names the setting to change and a toast is
 * gone before it can be read.
 * The quality the listener chose for this connection is what blocks it.
 */
@Composable
fun AddonBlockedAlert(hazeState: HazeState, song: Song, onDismiss: () -> Unit) {
    val addon = SourceRegistry.parseTrackKey(song.videoId)
        ?.let { (configId, _) -> SourceRegistry.config(configId)?.displayName }
        ?: stringResource(R.string.search_source_addons)
    val metered = AppSettings.meteredConnection.collectAsStateWithLifecycle().value == true
    val chosen = if (metered) AppSettings.audioQualityCellular.collectAsStateWithLifecycle().value else AppSettings.audioQualityWifi.collectAsStateWithLifecycle().value
    val message = stringResource(
        R.string.addon_blocked_quality,
        stringResource(if (metered) R.string.mobile_data else R.string.wifi),
        stringResource(chosen.labelRes),
        addon,
    )
    InfoAlert(
        hazeState = hazeState,
        title = stringResource(R.string.addon_blocked_title),
        description = message,
        onDismiss = onDismiss,
    )
}

private val AudioQuality.labelRes: Int
    get() = when (this) {
        AudioQuality.LOW -> R.string.low
        AudioQuality.MEDIUM -> R.string.medium
        AudioQuality.HIGH -> R.string.high
        AudioQuality.LOSSLESS -> R.string.lossless
    }
