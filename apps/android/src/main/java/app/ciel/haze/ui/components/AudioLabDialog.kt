package app.ciel.haze.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.ciel.haze.data.settings.AppSettings
import app.ciel.haze.playback.SpatialMode
import app.ciel.haze.playback.SpatialTuning
import app.ciel.haze.playback.audio.EightDSettings
import app.ciel.haze.playback.audio.ReverbSettings

private data class RoomPreset(val name: String, val apply: (ReverbSettings) -> ReverbSettings)

private val ROOM_PRESETS = listOf(
    RoomPreset("Small") { it.copy(roomSize = 0.2f, damping = 0.7f, mix = 0.28f, preDelayMs = 4f) },
    RoomPreset("Hall") { it.copy(roomSize = 0.72f, damping = 0.35f, mix = 0.48f, preDelayMs = 18f) },
    RoomPreset("Plate") { it.copy(roomSize = 0.48f, damping = 0.22f, mix = 0.42f, preDelayMs = 9f) },
)

@Composable
fun AudioLabDialog(onDismiss: () -> Unit) {
    val eightD by AppSettings.eightDAudio.collectAsStateWithLifecycle()
    val reverb by AppSettings.reverbAudio.collectAsStateWithLifecycle()
    val spatialOn by AppSettings.spatialAudio.collectAsStateWithLifecycle()
    val spatial by AppSettings.spatialTuning.collectAsStateWithLifecycle()
    fun commitSpatial() = AppSettings.setSpatialTuning(AppSettings.spatialTuning.value)
    fun commitEightD() = AppSettings.setEightDAudio(AppSettings.eightDAudio.value)
    fun commitReverb() = AppSettings.setReverbAudio(AppSettings.reverbAudio.value)

    GlassAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Audio Lab") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().heightIn(max = 560.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                PopupSection(
                    "Spatial",
                    onReset = { AppSettings.setSpatialTuning(SpatialTuning()) },
                    expanded = spatialOn,
                    header = { PopupSwitch("Wide stage", spatialOn) { AppSettings.setSpatialAudio(it) } },
                ) {
                    PopupPillRow(SpatialMode.entries.map { it.name }, spatial.mode.ordinal) {
                        AppSettings.setSpatialTuning(spatial.copy(mode = SpatialMode.entries[it]))
                    }
                    PopupNote(
                        when (spatial.mode) {
                            SpatialMode.Widen -> "Wider stereo image with a short cross-feed."
                            SpatialMode.Crossfeed -> "For headphones: lows bleed to the other ear, like listening to speakers."
                            SpatialMode.Speakers -> "Two virtual speakers through a simple head model. Not a measured HRTF."
                        } + " Stereo only; mono and surround tracks play unprocessed.",
                    )
                    PopupSlider("Amount", spatial.amount, 0f..1f, pct(spatial.amount), { AppSettings.previewSpatialTuning(spatial.copy(amount = it)) }, ::commitSpatial)
                    if (spatial.mode == SpatialMode.Crossfeed) {
                        PopupSlider("Cutoff", spatial.crossfeedCutoffHz, 300f..2000f, "${fmt(spatial.crossfeedCutoffHz, 0)} Hz", {
                            AppSettings.previewSpatialTuning(spatial.copy(crossfeedCutoffHz = it))
                        }, ::commitSpatial)
                        PopupSlider("Feed", spatial.crossfeedFeedDb, 1f..15f, "${fmt(spatial.crossfeedFeedDb, 1)} dB", {
                            AppSettings.previewSpatialTuning(spatial.copy(crossfeedFeedDb = it))
                        }, ::commitSpatial)
                    }
                    if (spatial.mode == SpatialMode.Speakers) {
                        PopupSlider("Speaker angle", spatial.speakerAngleDeg, 5f..90f, "${fmt(spatial.speakerAngleDeg, 0)}°", {
                            AppSettings.previewSpatialTuning(spatial.copy(speakerAngleDeg = it))
                        }, ::commitSpatial)
                    }
                }

                PopupSection(
                    "8D orbit",
                    onReset = { AppSettings.setEightDAudio(EightDSettings(enabled = eightD.enabled)) },
                    expanded = eightD.enabled,
                    header = { PopupSwitch("8D movement", eightD.enabled) { AppSettings.setEightDAudio(eightD.copy(enabled = it)) } },
                ) {
                    PopupSlider("Spin speed", eightD.rotationSpeedHz, 0.05f..0.5f, "${fmt(eightD.rotationSpeedHz, 2)} Hz", {
                        AppSettings.previewEightDAudio(eightD.copy(rotationSpeedHz = it))
                    }, ::commitEightD)
                    PopupSlider("How far it moves", eightD.depth, 0f..1f, pct(eightD.depth), {
                        AppSettings.previewEightDAudio(eightD.copy(depth = it))
                    }, ::commitEightD)
                }

                PopupSection(
                    "Room reverb",
                    onReset = { AppSettings.setReverbAudio(ReverbSettings(enabled = reverb.enabled)) },
                    expanded = reverb.enabled,
                    header = { PopupSwitch("Room echo", reverb.enabled) { AppSettings.setReverbAudio(reverb.copy(enabled = it)) } },
                ) {
                    PopupPillRow(ROOM_PRESETS.map { it.name }, ROOM_PRESETS.indexOfFirst { it.apply(reverb) == reverb }.takeIf { it >= 0 }) {
                        AppSettings.setReverbAudio(ROOM_PRESETS[it].apply(reverb))
                    }
                    PopupSlider("Mix", reverb.mix, 0f..1f, pct(reverb.mix), { AppSettings.previewReverbAudio(reverb.copy(mix = it)) }, ::commitReverb)
                    PopupSlider("Room size", reverb.roomSize, 0f..1f, pct(reverb.roomSize), { AppSettings.previewReverbAudio(reverb.copy(roomSize = it)) }, ::commitReverb)
                    PopupSlider("Damping", reverb.damping, 0f..1f, pct(reverb.damping), { AppSettings.previewReverbAudio(reverb.copy(damping = it)) }, ::commitReverb)
                    PopupSlider("Wet level", reverb.wet, 0f..1f, pct(reverb.wet), { AppSettings.previewReverbAudio(reverb.copy(wet = it)) }, ::commitReverb)
                    PopupSlider("Dry level", reverb.dry, 0f..1f, pct(reverb.dry), { AppSettings.previewReverbAudio(reverb.copy(dry = it)) }, ::commitReverb)
                    PopupSlider("Stereo width", reverb.width, 0f..1f, pct(reverb.width), { AppSettings.previewReverbAudio(reverb.copy(width = it)) }, ::commitReverb)
                    PopupSlider("Pre-delay", reverb.preDelayMs, 0f..150f, "${fmt(reverb.preDelayMs, 0)} ms", {
                        AppSettings.previewReverbAudio(reverb.copy(preDelayMs = it))
                    }, ::commitReverb)
                    PopupSlider("Low cut", reverb.lowCutHz, 10f..2000f, "${fmt(reverb.lowCutHz, 0)} Hz", {
                        AppSettings.previewReverbAudio(reverb.copy(lowCutHz = it))
                    }, ::commitReverb)
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done", fontWeight = FontWeight.SemiBold) } },
        dismissButton = {
            TextButton(onClick = {
                AppSettings.setEightDAudio(EightDSettings(enabled = eightD.enabled))
                AppSettings.setReverbAudio(ReverbSettings(enabled = reverb.enabled))
                AppSettings.setSpatialTuning(SpatialTuning())
            }) { Text("Reset all") }
        },
    )
}
