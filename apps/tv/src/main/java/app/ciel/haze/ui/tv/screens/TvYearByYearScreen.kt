package app.ciel.haze.ui.tv.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.media3.session.MediaController
import app.ciel.haze.games.YearByYearViewModel
import app.ciel.haze.playback.playSongs
import app.ciel.haze.ui.tv.components.TvButton
import app.ciel.haze.ui.tv.components.TvChromePinned
import app.ciel.haze.ui.tv.components.TvListRow
import app.ciel.haze.ui.tv.components.TvSongRow
import app.ciel.haze.ui.tv.theme.TvDimensions
import app.ciel.haze.ui.tv.theme.TvGlass
import kotlinx.coroutines.launch
import java.util.Calendar

/** A remote-friendly challenge using the same playlist and candidate store as the phone. */
@Composable
fun TvYearByYearScreen(vm: YearByYearViewModel, controller: MediaController?, signedIn: Boolean) {
    TvChromePinned()
    val sessions by vm.sessions.collectAsState()
    val state by vm.state.collectAsState()
    val session = sessions.firstOrNull { it.id == state.openId }
    val scope = rememberCoroutineScope()
    val currentYear = remember { Calendar.getInstance().get(Calendar.YEAR) }
    var start by rememberSaveable { mutableIntStateOf(2000) }
    var end by rememberSaveable { mutableIntStateOf(currentYear) }
    var count by rememberSaveable { mutableIntStateOf(10) }
    var genre by rememberSaveable { mutableStateOf("") }
    var selected by remember(session?.id, state.year) { mutableStateOf<String?>(null) }
    var confirmDelete by remember(session?.id) { mutableStateOf(false) }
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(top = TvDimensions.ContentTop),
        contentPadding = PaddingValues(horizontal = TvDimensions.SafeMarginHorizontal, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item { Text("Year by Year", color = TvGlass.TextPrimary) }
        if (session == null) {
            item { Text("Choose one song per year to build a playlist.", color = TvGlass.TextSecondary) }
            item { Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TvButton("Start −", { start = (start - 1).coerceAtLeast(1950) })
                TvButton("Start $start +", { start = (start + 1).coerceAtMost(end) })
                TvButton("End −", { end = (end - 1).coerceAtLeast(start) })
                TvButton("End $end +", { end = (end + 1).coerceAtMost(currentYear) })
            } }
            item { Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TvButton("Choices −", { count = (count - 1).coerceAtLeast(3) })
                TvButton("$count +", { count = (count + 1).coerceAtMost(20) })
            } }
            item { OutlinedTextField(value = genre, onValueChange = { genre = it.take(40) }, label = { Text("Genre (optional)") }, singleLine = true) }
            item { TvButton("Start challenge", { vm.create("Year by Year — ${genre.trim()} $start–$end", start, end, count, genre) }, isPrimary = true) }
            items(sessions, key = { it.id }) { s ->
                TvListRow(s.title, { vm.open(s.id) }, value = "${s.winners.size}/${s.total}")
            }
        } else {
            item { TvButton("Challenges", { vm.close() }) }
            item { Text("${session.title} · ${session.winners.size}/${session.total}", color = TvGlass.TextSecondary) }
            val year = state.year
            if (year != null) {
                item { Text("Pick a song for $year", color = TvGlass.TextPrimary) }
                if (state.loading) item { Text("Loading candidates…", color = TvGlass.TextSecondary) }
                if (state.loadFailed) item { TvButton("Retry search", { vm.showYear(year) }) }
                val candidates = session.candidates[year].orEmpty().map { it.toSong() }
                items(candidates, key = { it.videoId }) { song ->
                    TvSongRow(song, onClick = { selected = song.videoId })
                    if (selected == song.videoId) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TvButton("Preview", { scope.launch { controller?.playSongs(candidates, candidates.indexOf(song)) } })
                        TvButton("Pick for $year", { vm.choose(song) }, enabled = session.winners[year]?.videoId != song.videoId, isPrimary = true)
                    }
                }
            }
            if (session.complete) {
                item { TvButton("Play playlist", { val songs = session.winnerSongs(); if (songs.isNotEmpty()) scope.launch { controller?.playSongs(songs, 0) } }) }
                if (session.remotePlaylistId != null) item { Text("Synced to YouTube Music", color = TvGlass.TextSecondary) }
                else if (signedIn) item { TvButton("Save private YouTube Music playlist", vm::syncToYouTubeMusic, enabled = !state.syncing) }
                else item { Text("Sign in to YouTube Music to save online.", color = TvGlass.TextSecondary) }
                if (state.syncFailed) item { Text("Could not save the playlist. Try again.", color = TvGlass.Destructive) }
            }
            items(session.years.toList(), key = { "year$it" }) { y ->
                TvListRow("$y · ${session.winners[y]?.title ?: "Not selected"}", { vm.showYear(y) }, enabled = y in session.winners || y == session.nextYear)
            }
            item { TvButton(if (confirmDelete) "Confirm delete challenge" else "Delete challenge", {
                if (confirmDelete) vm.delete(session.id) else confirmDelete = true
            }, destructive = true) }
        }
    }
}
