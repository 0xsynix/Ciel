package app.ciel.haze.games

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.ciel.haze.R
import app.ciel.haze.data.model.Song
import app.ciel.haze.data.spotify.LocalPlaylistStore
import app.ciel.haze.ui.components.AppleActionSheet
import app.ciel.haze.ui.components.AppleButton
import app.ciel.haze.ui.components.AppleLargeTitle
import app.ciel.haze.ui.components.AppleSheetAction
import app.ciel.haze.ui.components.AppleSlider
import app.ciel.haze.ui.components.SongRow
import java.util.Calendar
import kotlin.math.roundToInt

private const val FIRST_YEAR = 1950

/** Year by Year, inside Playlist Studio: the list of challenges, or the open one. */
@Composable
fun YearByYearScreen(
    vm: YearByYearViewModel,
    signedIn: Boolean,
    onPlay: (songs: List<Song>, index: Int, title: String) -> Unit,
    onBack: () -> Unit,
    contentPadding: PaddingValues,
) {
    val sessions by vm.sessions.collectAsStateWithLifecycle()
    val state by vm.state.collectAsStateWithLifecycle()
    val open = state.openId?.let { id -> sessions.firstOrNull { it.id == id } }
    if (open == null) {
        ChallengeList(sessions, vm, onBack, contentPadding)
    } else {
        Challenge(open, state, vm, signedIn, onPlay, contentPadding)
    }
}

@Composable
private fun ChallengeList(
    sessions: List<YbySession>,
    vm: YearByYearViewModel,
    onBack: () -> Unit,
    contentPadding: PaddingValues,
) {
    val thisYear = remember { Calendar.getInstance().get(Calendar.YEAR) }
    val span = (thisYear - FIRST_YEAR).toFloat()
    var start by rememberSaveable { mutableIntStateOf(2000) }
    var end by rememberSaveable { mutableIntStateOf(thisYear) }
    var perYear by rememberSaveable { mutableIntStateOf(10) }
    var genre by rememberSaveable { mutableStateOf("") }
    val title = stringResource(R.string.yby_title)
    LazyColumn(contentPadding = contentPadding, modifier = Modifier.fillMaxWidth()) {
        item {
            Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                AppleButton(stringResource(R.string.back), onBack, prominent = false)
            }
            AppleLargeTitle(title)
        }
        item {
            Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(stringResource(R.string.yby_intro), color = MaterialTheme.colorScheme.onSurfaceVariant)
                Label(stringResource(R.string.yby_start_year, start))
                AppleSlider((start - FIRST_YEAR) / span, { start = FIRST_YEAR + (it * span).roundToInt(); if (end < start) end = start })
                Label(stringResource(R.string.yby_end_year, end))
                AppleSlider((end - FIRST_YEAR) / span, { end = FIRST_YEAR + (it * span).roundToInt(); if (start > end) start = end })
                Label(stringResource(R.string.yby_per_year, perYear))
                AppleSlider((perYear - 3) / 17f, { perYear = 3 + (it * 17).roundToInt() })
                BasicTextField(
                    value = genre,
                    onValueChange = { genre = it.take(40) },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    modifier = Modifier.fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(14.dp)).padding(12.dp),
                    decorationBox = { inner ->
                        Box {
                            if (genre.isEmpty()) Text(stringResource(R.string.yby_genre_hint), color = MaterialTheme.colorScheme.onSurfaceVariant)
                            inner()
                        }
                    },
                )
                val years = end - start + 1
                Label(stringResource(R.string.yby_summary, years, perYear))
                AppleButton(stringResource(R.string.yby_start), {
                    val name = listOf(genre.trim(), "$start–$end").filter { it.isNotBlank() }.joinToString(" ")
                    vm.create("$title — $name", start, end, perYear, genre)
                })
            }
        }
        items(sessions, key = { it.id }) { s ->
            Column(
                Modifier.fillMaxWidth().clickable { vm.open(s.id) }.padding(horizontal = 16.dp, vertical = 12.dp),
            ) {
                Text(s.title, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
                Label(stringResource(R.string.yby_progress, s.winners.size, s.total))
            }
        }
    }
}

@Composable
private fun Challenge(
    s: YbySession,
    state: YearByYearUiState,
    vm: YearByYearViewModel,
    signedIn: Boolean,
    onPlay: (songs: List<Song>, index: Int, title: String) -> Unit,
    contentPadding: PaddingValues,
) {
    var confirmDelete by remember { mutableStateOf(false) }
    val candidates = state.year?.let { s.candidates[it] }.orEmpty().map { it.toSong() }
    val playlists by LocalPlaylistStore.playlists.collectAsStateWithLifecycle()
    val playlistSongs = playlists.firstOrNull { it.id == s.playlistId }?.songs.orEmpty()
    LazyColumn(contentPadding = contentPadding, modifier = Modifier.fillMaxWidth()) {
        item {
            Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AppleButton(stringResource(R.string.back), vm::close, prominent = false)
                if (playlistSongs.isNotEmpty()) {
                    AppleButton(stringResource(R.string.yby_play), { onPlay(playlistSongs, 0, s.title) })
                }
            }
            AppleLargeTitle(s.title)
            Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Label(stringResource(R.string.yby_progress, s.winners.size, s.total))
                LinearProgressIndicator(progress = { s.winners.size / s.total.toFloat() }, modifier = Modifier.fillMaxWidth())
                if (s.complete && state.year == null) SyncPanel(s, state, signedIn, vm)
            }
        }
        state.year?.let { year ->
            item {
                Text(
                    stringResource(R.string.yby_pick_for, year),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp),
                )
                if (state.loading) LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = 16.dp))
                if (state.loadFailed) {
                    Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.yby_no_candidates, year), Modifier.weight(1f), color = MaterialTheme.colorScheme.error)
                        AppleButton(stringResource(R.string.retry), { vm.showYear(year) }, prominent = false)
                    }
                }
            }
            itemsIndexed(candidates, key = { _, song -> "c" + song.videoId }) { i, song ->
                val chosen = s.winners[year]?.videoId == song.videoId
                SongRow(
                    song = song,
                    onClick = { onPlay(candidates, i, s.title) },
                    trailing = {
                        AppleButton(stringResource(R.string.yby_pick), { vm.choose(song) }, enabled = !chosen, prominent = !chosen)
                    },
                )
            }
        }
        items(s.years.toList(), key = { "y$it" }) { year ->
            val winner = s.winners[year]
            val reachable = winner != null || year == s.nextYear
            Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    .clickable(enabled = reachable) { vm.showYear(year) }
                    .background(if (year == state.year) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.surface)
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("$year", Modifier.width(56.dp), fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
                Text(
                    winner?.let { "${it.title} · ${it.artist}" } ?: stringResource(R.string.yby_not_selected),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = if (winner != null) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        item {
            Row(Modifier.padding(16.dp)) {
                AppleButton(stringResource(R.string.yby_delete), { confirmDelete = true }, prominent = false, destructive = true)
            }
        }
    }
    if (confirmDelete) {
        AppleActionSheet(
            actions = listOf(
                AppleSheetAction(
                    stringResource(if (s.complete) R.string.yby_delete_finished else R.string.yby_delete_unfinished),
                    destructive = true,
                ) { vm.delete(s.id) },
            ),
            cancelLabel = stringResource(R.string.cancel),
            onDismiss = { confirmDelete = false },
        )
    }
}

@Composable
private fun SyncPanel(s: YbySession, state: YearByYearUiState, signedIn: Boolean, vm: YearByYearViewModel) {
    Label(stringResource(R.string.yby_complete))
    when {
        s.remotePlaylistId != null -> Label(stringResource(R.string.yby_synced))
        !signedIn -> Label(stringResource(R.string.yby_sync_sign_in))
        else -> {
            AppleButton(stringResource(R.string.yby_sync), vm::syncToYouTubeMusic, enabled = !state.syncing)
            if (state.syncing) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (state.syncFailed) Text(stringResource(R.string.yby_sync_failed), color = MaterialTheme.colorScheme.error)
        }
    }
}

@Composable
private fun Label(text: String) =
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
