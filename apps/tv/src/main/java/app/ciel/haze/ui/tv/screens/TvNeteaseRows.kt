package app.ciel.haze.ui.tv.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.unit.dp
import androidx.media3.session.MediaController
import app.ciel.haze.data.netease.rememberNeteaseHome
import app.ciel.haze.playback.playSongs
import app.ciel.haze.ui.tv.theme.TvDimensions
import app.ciel.haze.ui.tv.components.TvLockup
import app.ciel.haze.ui.tv.components.TvShelf
import kotlinx.coroutines.launch

/** NetEase daily picks and charts on TV Home; nothing unless "Show NetEase features" and the NetEase source are on. */
@Composable
fun TvNeteaseRows(mediaController: MediaController?) {
    val home = rememberNeteaseHome()
    if (home.configId == null || (home.charts.isEmpty() && home.daily.isEmpty())) return
    val scope = rememberCoroutineScope()
    Column(verticalArrangement = Arrangement.spacedBy(TvDimensions.ShelfSpacing - 11.dp)) {
        if (home.daily.isNotEmpty()) TvShelf(title = "NetEase daily picks", items = home.daily.withIndex().toList(), key = { it.value.videoId }) { (i, song) ->
            TvLockup(title = song.title, subtitle = song.artist, artworkUrl = song.thumbnailUrl, width = 131.dp,
                onClick = { scope.launch { mediaController?.playSongs(home.daily, i) } })
        }
        if (home.charts.isNotEmpty()) TvShelf(title = "NetEase charts", items = home.charts, key = { it.id }) { chart ->
            TvLockup(title = chart.name, subtitle = chart.updateFrequency, artworkUrl = chart.coverUrl, width = 131.dp,
                onClick = { scope.launch { mediaController?.playSongs(home.chartSongs(chart), 0) } })
        }
    }
}
