package app.ciel.haze.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.ciel.haze.R
import app.ciel.haze.data.intelligence.DraftTrack
import app.ciel.haze.data.intelligence.EnergyCurve
import app.ciel.haze.data.intelligence.PlaylistBrief
import app.ciel.haze.data.intelligence.ProviderStatus
import app.ciel.haze.data.intelligence.StudioProgress
import app.ciel.haze.ui.components.SongRow
import app.ciel.haze.ui.icons.Glyphs
import app.ciel.haze.ui.icons.Icon
import app.ciel.haze.ui.icons.SfIcons

data class StudioUiState(
    val prompt: String = "",
    val brief: PlaylistBrief? = null,
    val draft: List<DraftTrack> = emptyList(),
    val progress: StudioProgress? = null,
    val running: Boolean = false,
    val savedMessage: String? = null,
)

/** AI Playlist Studio: describe a playlist, check how Ciel read it, then edit the draft and save it. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StudioScreen(
    state: StudioUiState,
    onPrompt: (String) -> Unit,
    onInterpret: () -> Unit,
    onBrief: (PlaylistBrief) -> Unit,
    onGenerate: () -> Unit,
    onCancel: () -> Unit,
    onRefill: () -> Unit,
    onPlay: (Int) -> Unit,
    onLock: (DraftTrack) -> Unit,
    onRemove: (DraftTrack) -> Unit,
    onMoreLike: (DraftTrack) -> Unit,
    onLessLike: (DraftTrack) -> Unit,
    onSave: (title: String) -> Unit,
    contentPadding: PaddingValues,
) {
    val focus = androidx.compose.ui.platform.LocalFocusManager.current
    LazyColumn(contentPadding = contentPadding, modifier = Modifier.fillMaxWidth()) {
        item {
            Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.studio_intro), color = MaterialTheme.colorScheme.onSurfaceVariant)
                BasicTextField(
                    value = state.prompt,
                    onValueChange = onPrompt,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 96.dp)
                        .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(14.dp)).padding(12.dp),
                    decorationBox = { inner ->
                        Box {
                            if (state.prompt.isEmpty()) {
                                Text(stringResource(R.string.studio_prompt_hint), color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            inner()
                        }
                    },
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { focus.clearFocus(); onInterpret() }, enabled = state.prompt.isNotBlank() && !state.running) {
                        Text(stringResource(R.string.studio_read_prompt))
                    }
                    if (state.running) {
                        Button(onClick = onCancel) { Text(stringResource(R.string.studio_stop)) }
                    } else {
                        Button(onClick = { focus.clearFocus(); onGenerate() }, enabled = state.prompt.isNotBlank()) {
                            Icon(SfIcons.AutoAwesome, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(if (state.draft.isEmpty()) R.string.studio_generate else R.string.studio_regenerate))
                        }
                    }
                }
                state.brief?.let { BriefEditor(it, onBrief) }
                state.progress?.let { Progress(it, state.running) }
            }
        }
        if (state.draft.isNotEmpty()) {
            item {
                Row(
                    Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        stringResource(R.string.studio_draft_count, state.draft.size),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f),
                    )
                    val short = (state.brief?.songCount ?: 0) > state.draft.size
                    if (short && !state.running) {
                        IconButton(onClick = onRefill) { Icon(Glyphs.Refresh, stringResource(R.string.studio_fill_gaps)) }
                    }
                    Button(onClick = { onSave(state.brief?.title.orEmpty()) }, enabled = !state.running) {
                        Text(stringResource(R.string.save))
                    }
                }
                state.savedMessage?.let { Text(it, Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.primary) }
            }
        }
        itemsIndexed(state.draft, key = { _, t -> t.song.videoId }) { i, track ->
            var menu by remember { mutableStateOf(false) }
            Column {
                SongRow(
                    song = track.song,
                    onClick = { onPlay(i) },
                    onLongPress = { menu = true },
                    trailing = {
                        IconButton(onClick = { onLock(track) }) {
                            Icon(
                                if (track.locked) Glyphs.Lock else Glyphs.LockOpen,
                                stringResource(if (track.locked) R.string.studio_unlock else R.string.studio_lock),
                                tint = if (track.locked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    },
                )
                if (track.reasons.isNotEmpty()) {
                    Text(
                        track.reasons.joinToString(" · "),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 80.dp, end = 16.dp, bottom = 6.dp),
                    )
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text(stringResource(R.string.studio_remove)) }, onClick = { menu = false; onRemove(track) })
                    DropdownMenuItem(text = { Text(stringResource(R.string.studio_more_like)) }, onClick = { menu = false; onMoreLike(track) })
                    DropdownMenuItem(text = { Text(stringResource(R.string.studio_less_like)) }, onClick = { menu = false; onLessLike(track) })
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BriefEditor(brief: PlaylistBrief, onBrief: (PlaylistBrief) -> Unit) {
    Column(
        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(14.dp)).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(brief.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
        val tags = brief.genres + brief.moods
        if (tags.isNotEmpty()) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                tags.forEach { t ->
                    FilterChip(selected = true, onClick = {
                        onBrief(brief.copy(genres = brief.genres - t, moods = brief.moods - t))
                    }, label = { Text(t) })
                }
            }
        }
        if (brief.avoid.isNotEmpty() || brief.avoidArtists.isNotEmpty()) {
            Text(stringResource(R.string.studio_avoiding, (brief.avoid + brief.avoidArtists).joinToString()), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
        }
        if (brief.seedArtists.isNotEmpty()) {
            Text(stringResource(R.string.studio_like, brief.seedArtists.joinToString()), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
        }
        Text(stringResource(R.string.studio_song_count, brief.songCount), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
        Slider(
            value = brief.songCount.toFloat(),
            onValueChange = { onBrief(brief.copy(songCount = it.toInt(), targetMinutes = null)) },
            valueRange = 10f..100f,
        )
        Text(stringResource(R.string.studio_discovery), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
        Slider(value = brief.discovery, onValueChange = { onBrief(brief.copy(discovery = it)) })
        Text(stringResource(R.string.studio_underground), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
        Slider(value = brief.underground, onValueChange = { onBrief(brief.copy(underground = it)) })
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            EnergyCurve.entries.forEach { c ->
                FilterChip(selected = brief.energy == c, onClick = { onBrief(brief.copy(energy = c)) }, label = {
                    Text(stringResource(when (c) {
                        EnergyCurve.STEADY -> R.string.studio_energy_steady
                        EnergyCurve.BUILD -> R.string.studio_energy_build
                        EnergyCurve.PEAK -> R.string.studio_energy_peak
                        EnergyCurve.WIND_DOWN -> R.string.studio_energy_wind_down
                    }))
                })
            }
        }
        brief.notes.forEach { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}

@Composable
private fun Progress(p: StudioProgress, running: Boolean) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (running) LinearProgressIndicator(Modifier.fillMaxWidth())
        Text(
            stringResource(R.string.studio_progress, p.candidates, p.providers.count { it.value != ProviderStatus.SEARCHING }, p.providers.size),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (p.providers.values.any { it == ProviderStatus.FAILED }) {
            Text(stringResource(R.string.studio_some_failed), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        }
        if (p.done && p.shortfall > 0) {
            Text(stringResource(R.string.studio_shortfall, p.shortfall), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
        }
    }
}
