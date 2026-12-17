package app.ciel.haze.ui.tv.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.session.MediaController
import app.ciel.haze.R
import app.ciel.haze.data.model.BrowseType
import app.ciel.haze.data.stats.ReplayPeriod
import app.ciel.haze.playback.playSongs
import app.ciel.haze.ui.replay.formatHour
import app.ciel.haze.ui.replay.formatListening
import app.ciel.haze.ui.replay.rememberReplayState
import app.ciel.haze.ui.tv.TvOpenDetail
import app.ciel.haze.ui.tv.components.TvButton
import app.ciel.haze.ui.tv.components.TvListRow
import app.ciel.haze.ui.tv.theme.TvGlass
import kotlinx.coroutines.launch

/** Listening history stays on the device, using the same summaries as the phone. */
@Composable
fun TvReplayScreen(controller: MediaController?, onNavigateToDetail: TvOpenDetail) {
    val (state, selectPeriod) = rememberReplayState(active = true, pageOpen = true)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val summary = state.summary?.takeIf { it.period == state.period }
    val topArtists = stringResource(R.string.top_artists)
    val topAlbums = stringResource(R.string.top_albums)
    val topGenres = stringResource(R.string.top_genres)
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        item { Text(stringResource(R.string.replay), color = TvGlass.TextPrimary, fontSize = 24.sp) }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                ReplayPeriod.entries.forEach { period ->
                    val label = when (period) {
                        ReplayPeriod.THIS_WEEK -> stringResource(R.string.replay_this_week)
                        ReplayPeriod.THIS_MONTH -> stringResource(R.string.this_month)
                        ReplayPeriod.THIS_YEAR -> stringResource(R.string.this_year)
                        ReplayPeriod.ALL_TIME -> stringResource(R.string.all_time)
                    }
                    TvButton(label, { selectPeriod(period) }, isPrimary = period == state.period)
                }
            }
        }
        if (summary == null || state.loading) item { Text("Loading Replay…", color = TvGlass.TextSecondary) }
        else if (summary.isEmpty) item {
            Text(stringResource(R.string.replay_empty_description), color = TvGlass.TextSecondary)
        } else {
            item { Text(formatListening(context, summary.totalMs), color = TvGlass.TextPrimary, fontSize = 20.sp) }
            item { Text("${summary.totalPlays} plays · ${summary.distinctSongs} songs · ${summary.distinctArtists} artists · ${summary.distinctAlbums} albums", color = TvGlass.TextSecondary) }
            summary.peakHour?.let { hour -> item { Text("Listening peak: ${formatHour(context, hour)}", color = TvGlass.TextSecondary) } }
            summary.busiestDay?.let { day -> item { Text("$day · ${formatListening(context, summary.busiestDayMs)}", color = TvGlass.TextSecondary) } }
            item { Text(stringResource(R.string.top_songs), color = TvGlass.TextPrimary, fontSize = 20.sp) }
            val songs = summary.songs.take(20).map { it.song }
            itemsIndexed(summary.songs.take(20)) { index, entry ->
                TvListRow("${index + 1}. ${entry.song.title}", { scope.launch { controller?.playSongs(songs, index) } },
                    value = formatListening(context, entry.ms), subtitle = entry.song.artist, enabled = controller != null)
            }
            fun androidx.compose.foundation.lazy.LazyListScope.chart(title: String, entries: List<app.ciel.haze.data.stats.RankedEntry>, type: BrowseType?) {
                if (entries.isEmpty()) return
                item { Text(title, color = TvGlass.TextPrimary, fontSize = 20.sp) }
                itemsIndexed(entries.take(20)) { index, entry ->
                    TvListRow("${index + 1}. ${entry.title}", {
                        if (type != null && entry.browseId != null)
                            onNavigateToDetail(entry.browseId, entry.title, entry.subtitle.orEmpty(), entry.artworkUrl, type)
                    }, value = formatListening(context, entry.ms), subtitle = entry.subtitle,
                        enabled = type != null && entry.browseId != null)
                }
            }
            chart(topArtists, summary.artists, BrowseType.ARTIST)
            chart(topAlbums, summary.albums, BrowseType.ALBUM)
            chart(topGenres, summary.genres, null)
        }
    }
}
