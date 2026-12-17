package app.ciel.haze.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.ciel.haze.data.settings.AppSettings
import app.ciel.haze.data.settings.GlassPreset
import app.ciel.haze.data.settings.GlassTuning
import app.ciel.haze.ui.player.ThinSlider
import java.util.Locale

@Composable
fun GlassTuningDialog(onDismiss: () -> Unit) {
    val t by AppSettings.glassTuning.collectAsStateWithLifecycle()
    val reduceBlur by AppSettings.reduceDynamicBlur.collectAsStateWithLifecycle()
    val performance by AppSettings.glassPerformance.collectAsStateWithLifecycle()
    fun commit() = AppSettings.setGlassTuning(AppSettings.glassTuning.value)
    fun preview(next: GlassTuning) = AppSettings.previewGlassTuning(next)

    GlassAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Glass tuning") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().heightIn(max = 520.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                if (reduceBlur) Note("Reduce dynamic blur is on, so glass is drawn solid and these settings wait.")
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    GlassPreset.entries.forEach { preset ->
                        PresetPill(preset.name, selected = t == preset.tuning, Modifier.weight(1f)) {
                            AppSettings.setGlassTuning(preset.tuning)
                        }
                    }
                }
                TuningBar("Blur", t.blurDp, 0f..GlassTuning.MAX_BLUR_DP, "${fmt(t.blurDp, 0)} dp", { preview(t.copy(blurDp = it)) }, ::commit)
                TuningBar("Tint", t.surfaceOpacity, 0f..1f, pct(t.surfaceOpacity), { preview(t.copy(surfaceOpacity = it)) }, ::commit)
                TuningBar("Vibrancy", t.vibrancy, 0f..3f, fmt(t.vibrancy, 1), { preview(t.copy(vibrancy = it)) }, ::commit)
                TuningBar("Edge highlight", t.highlightOpacity, 0f..1f, pct(t.highlightOpacity), { preview(t.copy(highlightOpacity = it)) }, ::commit)
                SwitchRow("Faster glass", performance, onChange = AppSettings::setGlassPerformance)
                if (performance) Note("Faster glass skips the lens. Turn it off to shape the lens.")
                TuningBar("Lens height", t.lensHeight, 0f..1f, pct(t.lensHeight), { preview(t.copy(lensHeight = it)) }, ::commit, enabled = !performance)
                TuningBar("Lens strength", t.lensAmount, 0f..1f, pct(t.lensAmount), { preview(t.copy(lensAmount = it)) }, ::commit, enabled = !performance)
                SwitchRow("Chromatic aberration", t.chromaticAberration, enabled = !performance) { AppSettings.setGlassTuning(t.copy(chromaticAberration = it)) }
                SwitchRow("Depth", t.depthEffect, enabled = !performance) { AppSettings.setGlassTuning(t.copy(depthEffect = it)) }
                Note("The lens shows on bars and floating controls, on Android 13 and later. Menus and sheets keep extra tint so text stays readable.")
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done", fontWeight = FontWeight.SemiBold) } },
        dismissButton = { TextButton(onClick = { AppSettings.setGlassTuning(GlassTuning()) }) { Text("Reset") } },
    )
}

@Composable
private fun PresetPill(label: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val onSurface = MaterialTheme.colorScheme.onSurface
    val fill by animateColorAsState(if (selected) onSurface else onSurface.copy(alpha = 0.08f), tween(180), label = "presetFill")
    Box(
        modifier.height(36.dp).clip(CircleShape).background(fill).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (selected) MaterialTheme.colorScheme.surface else onSurface,
            maxLines = 1,
        )
    }
}

@Composable
private fun Note(text: String) = Text(
    text,
    style = MaterialTheme.typography.bodySmall.copy(textAlign = TextAlign.Start),
    color = MaterialTheme.colorScheme.onSurfaceVariant,
    modifier = Modifier.fillMaxWidth(),
)

@Composable
private fun SwitchRow(label: String, checked: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().alpha(if (enabled) 1f else 0.4f),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(12.dp))
        IosSwitch(checked = checked, onCheckedChange = onChange, enabled = enabled)
    }
}

@Composable
private fun TuningBar(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    display: String,
    onChange: (Float) -> Unit,
    onDone: () -> Unit,
    enabled: Boolean = true,
) {
    val onSurface = MaterialTheme.colorScheme.onSurface
    val span = range.endInclusive - range.start
    Column(Modifier.fillMaxWidth().alpha(if (enabled) 1f else 0.4f)) {
        Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = MaterialTheme.typography.bodyLarge, color = onSurface, modifier = Modifier.weight(1f))
            Text(display, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        ThinSlider(
            value = ((value - range.start) / span).coerceIn(0f, 1f),
            onValueChange = { if (enabled) onChange(range.start + it * span) },
            onValueChangeFinished = { if (enabled) onDone() },
            idleHeight = 6.dp,
            activeHeight = 10.dp,
            activeColor = onSurface.copy(alpha = 0.92f),
            inactiveColor = onSurface.copy(alpha = 0.16f),
            markerColor = onSurface.copy(alpha = 0.4f),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

private fun fmt(v: Float, d: Int) = String.format(Locale.ROOT, "%.${d}f", v)
private fun pct(v: Float) = "${fmt(v * 100f, 0)}%"
