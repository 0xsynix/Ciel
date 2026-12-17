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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import app.ciel.haze.ui.components.AppleActionSheet
import app.ciel.haze.ui.components.AppleButton
import app.ciel.haze.ui.components.AppleIconButton
import app.ciel.haze.ui.components.AppleNavBar
import app.ciel.haze.ui.components.AppleLargeTitle
import app.ciel.haze.ui.components.AppleSheetAction
import app.ciel.haze.ui.components.AppleSlider
import app.ciel.haze.ui.components.PillSegmentedControl
import app.ciel.haze.ui.icons.Glyphs
import kotlin.math.roundToInt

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
    onYearByYear: () -> Unit,
    contentPadding: PaddingValues,
) {
    val focus = androidx.compose.ui.platform.LocalFocusManager.current
    val listState = rememberLazyListState()
    var menuTrack by remember { mutableStateOf<DraftTrack?>(null) }
    val title = stringResource(R.string.studio_title)
    Column {
    AppleNavBar(title, collapsed = listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 100)
    LazyColumn(state = listState, contentPadding = contentPadding, modifier = Modifier.fillMaxWidth()) {
        item {
            AppleLargeTitle(title)
        }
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
                    AppleButton(stringResource(R.string.studio_read_prompt), { focus.clearFocus(); onInterpret() },
                        enabled = state.prompt.isNotBlank() && !state.running, prominent = false)
                    if (state.running) {
                        AppleButton(stringResource(R.string.studio_stop), onCancel)
                    } else {
                        AppleButton(stringResource(if (state.draft.isEmpty()) R.string.studio_generate else R.string.studio_regenerate),
                            { focus.clearFocus(); onGenerate() }, enabled = state.prompt.isNotBlank())
                    }
                }
                AppleButton(stringResource(R.string.yby_title), onYearByYear, prominent = false)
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
                        AppleIconButton(Glyphs.Refresh, stringResource(R.string.studio_fill_gaps), onRefill)
                    }
                    AppleButton(stringResource(R.string.save), { onSave(state.brief?.title.orEmpty()) }, enabled = !state.running)
                }
                state.savedMessage?.let { Text(it, Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.primary) }
            }
        }
        itemsIndexed(state.draft, key = { _, t -> t.song.videoId }) { i, track ->
            Column {
                SongRow(
                    song = track.song,
                    onClick = { onPlay(i) },
                    onLongPress = { menuTrack = track },
                    trailing = {
                        Row {
                            AppleIconButton(if (track.locked) Glyphs.Lock else Glyphs.LockOpen,
                                stringResource(if (track.locked) R.string.studio_unlock else R.string.studio_lock),
                                { onLock(track) }, if (track.locked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                            AppleIconButton(Glyphs.MoreVert, stringResource(R.string.more), { menuTrack = track })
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
            }
        }
    }
    }
    menuTrack?.let { track ->
        AppleActionSheet(
            actions = listOf(
                AppleSheetAction(stringResource(R.string.studio_more_like)) { onMoreLike(track) },
                AppleSheetAction(stringResource(R.string.studio_less_like)) { onLessLike(track) },
                AppleSheetAction(stringResource(R.string.studio_remove), destructive = true) { onRemove(track) },
            ),
            cancelLabel = stringResource(R.string.cancel),
            onDismiss = { menuTrack = null },
        )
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
                    AppleButton(t, onClick = {
                        onBrief(brief.copy(genres = brief.genres - t, moods = brief.moods - t))
                    }, prominent = false)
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
        AppleSlider(
            value = (brief.songCount - 10) / 90f,
            onValueChange = { onBrief(brief.copy(songCount = (10 + it * 90).roundToInt(), targetMinutes = null)) },
        )
        Text(stringResource(R.string.studio_discovery), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
        AppleSlider(value = brief.discovery, onValueChange = { onBrief(brief.copy(discovery = it)) })
        Text(stringResource(R.string.studio_underground), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
        AppleSlider(value = brief.underground, onValueChange = { onBrief(brief.copy(underground = it)) })
        val energyLabels = EnergyCurve.entries.map { c ->
            stringResource(when (c) {
                EnergyCurve.STEADY -> R.string.studio_energy_steady
                EnergyCurve.BUILD -> R.string.studio_energy_build
                EnergyCurve.PEAK -> R.string.studio_energy_peak
                EnergyCurve.WIND_DOWN -> R.string.studio_energy_wind_down
            })
        }
        PillSegmentedControl(energyLabels, brief.energy.ordinal, { onBrief(brief.copy(energy = EnergyCurve.entries[it])) })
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
