package app.ciel.haze.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.ciel.haze.data.settings.AppSettings
import app.ciel.haze.playback.SpatialMode
import app.ciel.haze.playback.SpatialTuning
import app.ciel.haze.playback.audio.EightDSettings
import app.ciel.haze.playback.audio.ReverbSettings
import java.util.Locale

@Composable
fun AudioLabDialog(onDismiss: () -> Unit) {
    val eightD by AppSettings.eightDAudio.collectAsStateWithLifecycle()
    val reverb by AppSettings.reverbAudio.collectAsStateWithLifecycle()
    val spatialOn by AppSettings.spatialAudio.collectAsStateWithLifecycle()
    val spatial by AppSettings.spatialTuning.collectAsStateWithLifecycle()

    GlassAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Audio Lab") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 560.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                SectionHeader("Spatial", onReset = { AppSettings.setSpatialTuning(SpatialTuning()) })
                ToggleLine(
                    label = "Wide stage",
                    checked = spatialOn,
                    onCheckedChange = { AppSettings.setSpatialAudio(it) },
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SpatialMode.entries.forEach { mode ->
                        FilterChip(
                            selected = spatial.mode == mode,
                            onClick = { AppSettings.setSpatialTuning(spatial.copy(mode = mode)) },
                            label = { Text(mode.name) },
                        )
                    }
                }
                Text(
                    when (spatial.mode) {
                        SpatialMode.Widen -> "Wider stereo image with a short cross-feed."
                        SpatialMode.Crossfeed -> "For headphones: lows bleed to the other ear, like listening to speakers."
                        SpatialMode.Speakers -> "Two virtual speakers through a simple head model. Not a measured HRTF."
                    } + " Stereo only; mono and surround tracks play unprocessed.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                AudioSlider("Amount", spatial.amount, 0f..1f, "${format(spatial.amount * 100f, 0)}%", {
                    AppSettings.previewSpatialTuning(spatial.copy(amount = it))
                }) { AppSettings.setSpatialTuning(AppSettings.spatialTuning.value) }
                if (spatial.mode == SpatialMode.Crossfeed) {
                    AudioSlider("Cutoff", spatial.crossfeedCutoffHz, 300f..2000f, "${format(spatial.crossfeedCutoffHz, 0)} Hz", {
                        AppSettings.previewSpatialTuning(spatial.copy(crossfeedCutoffHz = it))
                    }) { AppSettings.setSpatialTuning(AppSettings.spatialTuning.value) }
                    AudioSlider("Feed", spatial.crossfeedFeedDb, 1f..15f, "${format(spatial.crossfeedFeedDb, 1)} dB", {
                        AppSettings.previewSpatialTuning(spatial.copy(crossfeedFeedDb = it))
                    }) { AppSettings.setSpatialTuning(AppSettings.spatialTuning.value) }
                }
                if (spatial.mode == SpatialMode.Speakers) {
                    AudioSlider("Speaker angle", spatial.speakerAngleDeg, 5f..90f, "${format(spatial.speakerAngleDeg, 0)}°", {
                        AppSettings.previewSpatialTuning(spatial.copy(speakerAngleDeg = it))
                    }) { AppSettings.setSpatialTuning(AppSettings.spatialTuning.value) }
                }

                SectionHeader("8D stereo orbit", onReset = { AppSettings.setEightDAudio(EightDSettings(enabled = eightD.enabled)) })
                ToggleLine(
                    label = "8D movement",
                    checked = eightD.enabled,
                    onCheckedChange = { AppSettings.setEightDAudio(eightD.copy(enabled = it)) },
                )
                AudioSlider(
                    label = "Spin speed",
                    value = eightD.rotationSpeedHz,
                    valueRange = 0.05f..0.5f,
                    display = "${format(eightD.rotationSpeedHz, 2)} Hz",
                    onValueChange = { AppSettings.previewEightDAudio(eightD.copy(rotationSpeedHz = it)) },
                    onValueChangeFinished = { AppSettings.setEightDAudio(AppSettings.eightDAudio.value) },
                )
                AudioSlider(
                    label = "How far it moves",
                    value = eightD.depth,
                    valueRange = 0f..1f,
                    display = "${format(eightD.depth * 100f, 0)}%",
                    onValueChange = { AppSettings.previewEightDAudio(eightD.copy(depth = it)) },
                    onValueChangeFinished = { AppSettings.setEightDAudio(AppSettings.eightDAudio.value) },
                )

                SectionHeader("Room reverb", onReset = { AppSettings.setReverbAudio(ReverbSettings(enabled = reverb.enabled)) })
                ToggleLine(
                    label = "Room echo",
                    checked = reverb.enabled,
                    onCheckedChange = { AppSettings.setReverbAudio(reverb.copy(enabled = it)) },
                )
                AudioSlider("Mix", reverb.mix, 0f..1f, "${format(reverb.mix * 100f, 0)}%", {
                    AppSettings.previewReverbAudio(reverb.copy(mix = it))
                }) { AppSettings.setReverbAudio(AppSettings.reverbAudio.value) }
                AudioSlider("Room size", reverb.roomSize, 0f..1f, "${format(reverb.roomSize * 100f, 0)}%", {
                    AppSettings.previewReverbAudio(reverb.copy(roomSize = it))
                }) { AppSettings.setReverbAudio(AppSettings.reverbAudio.value) }
                AudioSlider("Damping", reverb.damping, 0f..1f, "${format(reverb.damping * 100f, 0)}%", {
                    AppSettings.previewReverbAudio(reverb.copy(damping = it))
                }) { AppSettings.setReverbAudio(AppSettings.reverbAudio.value) }
                AudioSlider("Wet level", reverb.wet, 0f..1f, "${format(reverb.wet * 100f, 0)}%", {
                    AppSettings.previewReverbAudio(reverb.copy(wet = it))
                }) { AppSettings.setReverbAudio(AppSettings.reverbAudio.value) }
                AudioSlider("Dry level", reverb.dry, 0f..1f, "${format(reverb.dry * 100f, 0)}%", {
                    AppSettings.previewReverbAudio(reverb.copy(dry = it))
                }) { AppSettings.setReverbAudio(AppSettings.reverbAudio.value) }
                AudioSlider("Stereo width", reverb.width, 0f..1f, "${format(reverb.width * 100f, 0)}%", {
                    AppSettings.previewReverbAudio(reverb.copy(width = it))
                }) { AppSettings.setReverbAudio(AppSettings.reverbAudio.value) }
                AudioSlider("Pre-delay", reverb.preDelayMs, 0f..150f, "${format(reverb.preDelayMs, 0)} ms", {
                    AppSettings.previewReverbAudio(reverb.copy(preDelayMs = it))
                }) { AppSettings.setReverbAudio(AppSettings.reverbAudio.value) }
                AudioSlider("Low cut", reverb.lowCutHz, 10f..2000f, "${format(reverb.lowCutHz, 0)} Hz", {
                    AppSettings.previewReverbAudio(reverb.copy(lowCutHz = it))
                }) { AppSettings.setReverbAudio(AppSettings.reverbAudio.value) }

                Text("Presets", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = {
                        AppSettings.setReverbAudio(reverb.copy(roomSize = 0.2f, damping = 0.7f, mix = 0.28f, preDelayMs = 4f))
                    }) { Text("Small") }
                    TextButton(onClick = {
                        AppSettings.setReverbAudio(reverb.copy(roomSize = 0.72f, damping = 0.35f, mix = 0.48f, preDelayMs = 18f))
                    }) { Text("Hall") }
                    TextButton(onClick = {
                        AppSettings.setReverbAudio(reverb.copy(roomSize = 0.48f, damping = 0.22f, mix = 0.42f, preDelayMs = 9f))
                    }) { Text("Plate") }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } },
        dismissButton = {
            TextButton(onClick = {
                AppSettings.setEightDAudio(EightDSettings(enabled = eightD.enabled))
                AppSettings.setReverbAudio(ReverbSettings(enabled = reverb.enabled))
                AppSettings.setSpatialTuning(SpatialTuning())
            }) { Text("Reset all") }
        },
    )
}

@Composable
private fun ToggleLine(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        androidx.compose.material3.Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun AudioSlider(
    label: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    display: String,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.bodyMedium)
            Text(display, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            onValueChangeFinished = onValueChangeFinished,
            valueRange = valueRange,
        )
    }
}

private fun format(value: Float, decimals: Int): String = String.format(Locale.ROOT, "%.${decimals}f", value)

@Composable
private fun SectionHeader(title: String, onReset: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, style = MaterialTheme.typography.titleSmall)
        TextButton(onClick = onReset) { Text("Reset") }
    }
}
