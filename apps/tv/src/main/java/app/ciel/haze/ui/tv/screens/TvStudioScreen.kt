package app.ciel.haze.ui.tv.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.session.MediaController
import app.ciel.haze.R
import app.ciel.haze.ai.StudioViewModel
import app.ciel.haze.data.intelligence.EnergyCurve
import app.ciel.haze.data.model.PlaylistPrivacy
import app.ciel.haze.playback.playSongs
import app.ciel.haze.ui.MainViewModel
import app.ciel.haze.ui.tv.components.TvButton
import app.ciel.haze.ui.tv.components.TvDialog
import app.ciel.haze.ui.tv.components.TvDialogButton
import app.ciel.haze.ui.tv.components.TvListRow
import app.ciel.haze.ui.tv.components.TvSongRow
import app.ciel.haze.ui.tv.components.TvChromePinned
import app.ciel.haze.ui.tv.theme.TvGlass
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** The phone's Studio engine, with text entry and editing exposed through remote focus. */
@Composable
fun TvStudioScreen(studio: StudioViewModel, viewModel: MainViewModel, controller: MediaController?) {
    TvChromePinned()
    val state by studio.state.collectAsState()
    val scope = rememberCoroutineScope()
    var editing by remember { mutableStateOf<String?>(null) }
    var selected by remember { mutableStateOf<String?>(null) }
    val brief = state.brief
    LazyColumn(contentPadding = PaddingValues(horizontal = 38.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item { Text(stringResource(R.string.studio_title), color = TvGlass.TextPrimary, fontSize = 24.sp) }
        item { Text(stringResource(R.string.studio_intro), color = TvGlass.TextSecondary) }
        item {
            TvListRow("Playlist description", { editing = "prompt" },
                value = state.prompt.ifBlank { "Enter description" })
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TvButton(stringResource(R.string.studio_read_prompt), studio::interpret,
                    enabled = state.prompt.isNotBlank() && !state.running)
                if (state.running) TvButton(stringResource(R.string.studio_stop), studio::cancel)
                else TvButton(stringResource(if (state.draft.isEmpty()) R.string.studio_generate else R.string.studio_regenerate),
                    studio::generate, isPrimary = true, enabled = state.prompt.isNotBlank())
            }
        }
        if (brief != null) {
            item { TvListRow("Playlist name", { editing = "title" }, value = brief.title) }
            item { TvListRow("Song count", {}, value = brief.songCount.toString(), enabled = false) }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TvButton("Fewer songs", { studio.updateBrief(brief.copy(songCount = (brief.songCount - 5).coerceAtLeast(5), targetMinutes = null)) })
                    TvButton("More songs", { studio.updateBrief(brief.copy(songCount = (brief.songCount + 5).coerceAtMost(200), targetMinutes = null)) })
                }
            }
            item {
                TvListRow("Discovery", { studio.updateBrief(brief.copy(discovery = ((brief.discovery * 4).roundToInt() + 1).rem(5) / 4f)) },
                    value = "${(brief.discovery * 100).roundToInt()}% · select to change")
            }
            item {
                TvListRow("Underground", { studio.updateBrief(brief.copy(underground = ((brief.underground * 4).roundToInt() + 1).rem(5) / 4f)) },
                    value = "${(brief.underground * 100).roundToInt()}% · select to change")
            }
            item {
                TvListRow("Energy", { studio.updateBrief(brief.copy(energy = EnergyCurve.entries[(brief.energy.ordinal + 1) % EnergyCurve.entries.size])) },
                    value = stringResource(when (brief.energy) {
                        EnergyCurve.STEADY -> R.string.studio_energy_steady
                        EnergyCurve.BUILD -> R.string.studio_energy_build
                        EnergyCurve.PEAK -> R.string.studio_energy_peak
                        EnergyCurve.WIND_DOWN -> R.string.studio_energy_wind_down
                    }))
            }
            if (brief.genres.isNotEmpty() || brief.moods.isNotEmpty()) item {
                Text((brief.genres + brief.moods).joinToString(" · "), color = TvGlass.TextSecondary)
            }
            if (brief.avoid.isNotEmpty() || brief.avoidArtists.isNotEmpty()) item {
                Text(stringResource(R.string.studio_avoiding, (brief.avoid + brief.avoidArtists).joinToString()), color = TvGlass.TextSecondary)
            }
            if (brief.seedArtists.isNotEmpty()) item {
                Text(stringResource(R.string.studio_like, brief.seedArtists.joinToString()), color = TvGlass.TextSecondary)
            }
        }
        state.progress?.let { progress -> item {
            Text(stringResource(R.string.studio_progress, progress.candidates,
                progress.providers.count { it.value != app.ciel.haze.data.intelligence.ProviderStatus.SEARCHING }, progress.providers.size),
                color = TvGlass.TextSecondary)
        } }
        if (state.draft.isNotEmpty()) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (brief != null && state.draft.size < brief.songCount) {
                        TvButton(stringResource(R.string.studio_fill_gaps), studio::refill, enabled = !state.running)
                    }
                    TvButton(stringResource(R.string.save), {
                        val songs = state.draft.map { it.song }
                        viewModel.createPlaylistWithVideoIds(brief?.title.orEmpty(), PlaylistPrivacy.PRIVATE,
                            songs.map { it.videoId }, songs) { _, saved, local ->
                            val message = if (local) "Saved on this device: $saved" else "Saved: $saved"
                            studio.saved(message)
                        }
                    }, isPrimary = true, enabled = !state.running)
                }
            }
            state.savedMessage?.let { item { Text(it, color = TvGlass.TextSecondary) } }
            itemsIndexed(state.draft, key = { _, track -> track.song.videoId }) { index, track ->
                TvSongRow(track.song, onClick = { selected = if (selected == track.song.videoId) null else track.song.videoId })
                if (selected == track.song.videoId) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TvButton("Play", { scope.launch { controller?.playSongs(state.draft.map { it.song }, index) } }, enabled = controller != null)
                        TvButton(stringResource(if (track.locked) R.string.studio_unlock else R.string.studio_lock), { studio.toggleLock(track) })
                        TvButton("Move up", { studio.move(index, index - 1) }, enabled = index > 0)
                        TvButton("Move down", { studio.move(index, index + 1) }, enabled = index < state.draft.lastIndex)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TvButton(stringResource(R.string.studio_more_like), { studio.moreLikeThis(track) }, enabled = !state.running)
                        TvButton(stringResource(R.string.studio_less_like), { studio.lessLikeThis(track) }, enabled = !state.running)
                        TvButton(stringResource(R.string.studio_remove), { studio.remove(track); selected = null }, destructive = true)
                    }
                }
                if (track.reasons.isNotEmpty()) Text(track.reasons.joinToString(" · "), color = TvGlass.TextSecondary)
            }
        }
    }
    editing?.let { field ->
        val initial = if (field == "prompt") state.prompt else brief?.title.orEmpty()
        TvStudioTextDialog(if (field == "prompt") "Playlist description" else "Playlist name", initial, { editing = null }) { text ->
            if (field == "prompt") {
                studio.setPrompt(text)
                studio.interpret()
            } else brief?.let { studio.updateBrief(it.copy(title = text)) }
            editing = null
        }
    }
}

@Composable
internal fun TvStudioTextDialog(title: String, initial: String, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var text by remember { mutableStateOf(initial) }
    TvDialog(onDismissRequest = onDismiss, title = title, message = "Select the field to type with the TV keyboard.") {
        BasicTextField(value = text, onValueChange = { text = it.take(1000) },
            modifier = Modifier.fillMaxWidth().background(TvGlass.Fill, RoundedCornerShape(10.dp)).padding(12.dp),
            textStyle = TextStyle(color = TvGlass.TextPrimary, fontSize = 18.sp),
            cursorBrush = SolidColor(Color.White))
        TvDialogButton(stringResource(R.string.save), { onSave(text.trim()) }, enabled = text.isNotBlank(), initialFocus = true)
        TvDialogButton(stringResource(R.string.cancel), onDismiss)
    }
}
