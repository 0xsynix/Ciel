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
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.ciel.haze.data.settings.AppSettings
import app.ciel.haze.data.settings.GlassPreset
import app.ciel.haze.data.settings.GlassTuning
import java.util.Locale

/** Presets and sliders for [AppSettings.glassTuning]; changes show live on the bars behind the dialog. */
@Composable
fun GlassTuningDialog(onDismiss: () -> Unit) {
    val t by AppSettings.glassTuning.collectAsStateWithLifecycle()
    val reduceBlur by AppSettings.reduceDynamicBlur.collectAsStateWithLifecycle()
    val performance by AppSettings.glassPerformance.collectAsStateWithLifecycle()
    fun commit() = AppSettings.setGlassTuning(AppSettings.glassTuning.value)

    GlassAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Glass tuning") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().heightIn(max = 560.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (reduceBlur) {
                    Note("Reduce dynamic blur is on, so glass is drawn solid and these settings wait.")
                } else if (performance) {
                    Note("Glass performance is on: the lens is off and blur is at least 16 dp.")
                }
                Text("Presets", style = MaterialTheme.typography.titleSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    GlassPreset.entries.forEach { preset ->
                        FilterChip(
                            selected = t == preset.tuning,
                            onClick = { AppSettings.setGlassTuning(preset.tuning) },
                            label = { Text(preset.name) },
                        )
                    }
                }
                TuningSlider("Blur", t.blurDp, 0f..GlassTuning.MAX_BLUR_DP, "${fmt(t.blurDp, 0)} dp", { AppSettings.previewGlassTuning(t.copy(blurDp = it)) }, ::commit)
                TuningSlider("Tint opacity", t.surfaceOpacity, 0f..1f, pct(t.surfaceOpacity), { AppSettings.previewGlassTuning(t.copy(surfaceOpacity = it)) }, ::commit)
                TuningSlider("Vibrancy", t.vibrancy, 0f..3f, fmt(t.vibrancy, 1), { AppSettings.previewGlassTuning(t.copy(vibrancy = it)) }, ::commit)
                TuningSlider("Lens height", t.lensHeight, 0f..1f, pct(t.lensHeight), { AppSettings.previewGlassTuning(t.copy(lensHeight = it)) }, ::commit)
                TuningSlider("Lens strength", t.lensAmount, 0f..1f, pct(t.lensAmount), { AppSettings.previewGlassTuning(t.copy(lensAmount = it)) }, ::commit)
                TuningSlider("Edge highlight", t.highlightOpacity, 0f..1f, pct(t.highlightOpacity), { AppSettings.previewGlassTuning(t.copy(highlightOpacity = it)) }, ::commit)
                Toggle("Chromatic aberration", t.chromaticAberration) { AppSettings.setGlassTuning(t.copy(chromaticAberration = it)) }
                Toggle("Depth", t.depthEffect) { AppSettings.setGlassTuning(t.copy(depthEffect = it)) }
                Note("The lens appears on bars and floating controls only, on Android 13 and later. Menus and sheets keep extra tint so text stays readable.")
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } },
        dismissButton = { TextButton(onClick = { AppSettings.setGlassTuning(GlassTuning()) }) { Text("Reset") } },
    )
}

@Composable
private fun Note(text: String) = Text(
    text,
    style = MaterialTheme.typography.bodySmall,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
    modifier = Modifier.padding(bottom = 4.dp),
)

@Composable
private fun Toggle(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun TuningSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    display: String,
    onChange: (Float) -> Unit,
    onDone: () -> Unit,
) {
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.bodyMedium)
            Text(display, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Slider(value = value, onValueChange = onChange, onValueChangeFinished = onDone, valueRange = range)
    }
}

private fun fmt(v: Float, d: Int) = String.format(Locale.ROOT, "%.${d}f", v)
private fun pct(v: Float) = "${fmt(v * 100f, 0)}%"
