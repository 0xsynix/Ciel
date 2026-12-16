package app.ciel.haze.ui.tv.dialogs

import android.view.KeyEvent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.dp
import app.ciel.haze.data.settings.AppSettings
import app.ciel.haze.playback.SpatialMode
import app.ciel.haze.playback.SpatialTuning
import app.ciel.haze.playback.audio.EightDSettings
import app.ciel.haze.playback.audio.ReverbSettings
import app.ciel.haze.ui.tv.components.TvDialog
import app.ciel.haze.ui.tv.components.TvListRow
import app.ciel.haze.ui.tv.components.TvSegmented
import app.ciel.haze.ui.tv.components.tvInitialFocus
import app.ciel.haze.ui.tv.theme.TvGlass
import app.ciel.haze.ui.tv.theme.TvType
import java.util.Locale

/** Remote controls for the same DSP settings used by the phone and playback service. */
@Composable
fun TvAudioLabDialog(onDismiss: () -> Unit, onEqualizer: () -> Unit) {
    val spatialOn by AppSettings.spatialAudio.collectAsState()
    val spatial by AppSettings.spatialTuning.collectAsState()
    val eightD by AppSettings.eightDAudio.collectAsState()
    val reverb by AppSettings.reverbAudio.collectAsState()
    var page by remember { mutableIntStateOf(0) }

    TvDialog(title = "Audio Lab", width = 540.dp, onDismissRequest = onDismiss) {
        TvSegmented(
            options = listOf("Spatial", "8D", "Reverb", "EQ"),
            selectedIndex = page,
            onSelect = { if (it == 3) onEqualizer() else page = it },
        )
        Text(
            "Use left and right to adjust a value.",
            style = TvType.Caption,
            color = TvGlass.TextSecondary,
        )
        Column(
            Modifier.heightIn(max = 310.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            when (page) {
                0 -> {
                    TvListRow("Spatial audio", onClick = { AppSettings.setSpatialAudio(!spatialOn) },
                        modifier = Modifier.tvInitialFocus(), value = if (spatialOn) "On" else "Off")
                    TvListRow("Mode", onClick = {
                        val modes = SpatialMode.entries
                        AppSettings.setSpatialTuning(spatial.copy(mode = modes[(spatial.mode.ordinal + 1) % modes.size]))
                    }, value = spatial.mode.name)
                    AdjustValue("Amount", spatial.amount, 0f..1f, 0.05f, "%") {
                        AppSettings.setSpatialTuning(spatial.copy(amount = it))
                    }
                    if (spatial.mode == SpatialMode.Crossfeed) {
                        AdjustValue("Cutoff", spatial.crossfeedCutoffHz, 300f..2000f, 100f, "Hz", onChange = {
                            AppSettings.setSpatialTuning(spatial.copy(crossfeedCutoffHz = it))
                        })
                        AdjustValue("Feed", spatial.crossfeedFeedDb, 1f..15f, 0.5f, "dB", 1, {
                            AppSettings.setSpatialTuning(spatial.copy(crossfeedFeedDb = it))
                        })
                    }
                    if (spatial.mode == SpatialMode.Speakers) {
                        AdjustValue("Speaker angle", spatial.speakerAngleDeg, 5f..90f, 5f, "°") {
                            AppSettings.setSpatialTuning(spatial.copy(speakerAngleDeg = it))
                        }
                    }
                    TvListRow("Reset spatial tuning", onClick = { AppSettings.setSpatialTuning(SpatialTuning()) })
                }
                1 -> {
                    TvListRow("8D movement", onClick = { AppSettings.setEightDAudio(eightD.copy(enabled = !eightD.enabled)) },
                        modifier = Modifier.tvInitialFocus(), value = if (eightD.enabled) "On" else "Off")
                    AdjustValue("Spin speed", eightD.rotationSpeedHz, 0.05f..0.5f, 0.05f, "Hz", 2) {
                        AppSettings.setEightDAudio(eightD.copy(rotationSpeedHz = it))
                    }
                    AdjustValue("Depth", eightD.depth, 0f..1f, 0.05f, "%") {
                        AppSettings.setEightDAudio(eightD.copy(depth = it))
                    }
                    TvListRow("Reset 8D tuning", onClick = {
                        AppSettings.setEightDAudio(EightDSettings(enabled = eightD.enabled))
                    })
                }
                2 -> {
                    TvListRow("Room echo", onClick = { AppSettings.setReverbAudio(reverb.copy(enabled = !reverb.enabled)) },
                        modifier = Modifier.tvInitialFocus(), value = if (reverb.enabled) "On" else "Off")
                    AdjustValue("Mix", reverb.mix, 0f..1f, 0.05f, "%") {
                        AppSettings.setReverbAudio(reverb.copy(mix = it))
                    }
                    AdjustValue("Room size", reverb.roomSize, 0f..1f, 0.05f, "%") {
                        AppSettings.setReverbAudio(reverb.copy(roomSize = it))
                    }
                    AdjustValue("Damping", reverb.damping, 0f..1f, 0.05f, "%") {
                        AppSettings.setReverbAudio(reverb.copy(damping = it))
                    }
                    AdjustValue("Wet level", reverb.wet, 0f..1f, 0.05f, "%") {
                        AppSettings.setReverbAudio(reverb.copy(wet = it))
                    }
                    AdjustValue("Dry level", reverb.dry, 0f..1f, 0.05f, "%") {
                        AppSettings.setReverbAudio(reverb.copy(dry = it))
                    }
                    AdjustValue("Stereo width", reverb.width, 0f..1f, 0.05f, "%") {
                        AppSettings.setReverbAudio(reverb.copy(width = it))
                    }
                    AdjustValue("Pre-delay", reverb.preDelayMs, 0f..150f, 5f, "ms") {
                        AppSettings.setReverbAudio(reverb.copy(preDelayMs = it))
                    }
                    AdjustValue("Low cut", reverb.lowCutHz, 10f..2000f, 50f, "Hz") {
                        AppSettings.setReverbAudio(reverb.copy(lowCutHz = it))
                    }
                    TvListRow("Small room", onClick = {
                        AppSettings.setReverbAudio(reverb.copy(roomSize = 0.2f, damping = 0.7f, mix = 0.28f, preDelayMs = 4f))
                    })
                    TvListRow("Hall", onClick = {
                        AppSettings.setReverbAudio(reverb.copy(roomSize = 0.72f, damping = 0.35f, mix = 0.48f, preDelayMs = 18f))
                    })
                    TvListRow("Plate", onClick = {
                        AppSettings.setReverbAudio(reverb.copy(roomSize = 0.48f, damping = 0.22f, mix = 0.42f, preDelayMs = 9f))
                    })
                    TvListRow("Reset reverb tuning", onClick = {
                        AppSettings.setReverbAudio(ReverbSettings(enabled = reverb.enabled))
                    })
                }
            }
        }
    }
}

@Composable
private fun AdjustValue(
    title: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    step: Float,
    unit: String,
    decimals: Int = 0,
    onChange: (Float) -> Unit,
) {
    fun adjust(direction: Int) {
        onChange((value + direction * step).coerceIn(range))
    }
    val shown = if (unit == "%") value * 100f else value
    TvListRow(
        title = title,
        value = String.format(Locale.ROOT, "%.${decimals}f %s", shown, unit),
        modifier = Modifier.onPreviewKeyEvent { event ->
            if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
            when (event.nativeKeyEvent.keyCode) {
                KeyEvent.KEYCODE_DPAD_LEFT -> { adjust(-1); true }
                KeyEvent.KEYCODE_DPAD_RIGHT -> { adjust(1); true }
                else -> false
            }
        },
        onClick = { if (value >= range.endInclusive) onChange(range.start) else adjust(1) },
    )
}
