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
import app.ciel.haze.data.settings.GlassPreset
import app.ciel.haze.data.settings.GlassTuning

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
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                if (reduceBlur) PopupNote("Reduce dynamic blur is on, so glass is drawn solid and these settings wait.")
                PopupPillRow(
                    GlassPreset.entries.map { it.name },
                    GlassPreset.entries.indexOfFirst { it.tuning == t }.takeIf { it >= 0 },
                ) { AppSettings.setGlassTuning(GlassPreset.entries[it].tuning) }
                PopupSection("Material") {
                    PopupSlider("Blur", t.blurDp, 0f..GlassTuning.MAX_BLUR_DP, "${fmt(t.blurDp, 0)} dp", { preview(t.copy(blurDp = it)) }, ::commit)
                    PopupSlider("Tint", t.surfaceOpacity, 0f..1f, pct(t.surfaceOpacity), { preview(t.copy(surfaceOpacity = it)) }, ::commit)
                    PopupSlider("Vibrancy", t.vibrancy, 0f..3f, fmt(t.vibrancy, 1), { preview(t.copy(vibrancy = it)) }, ::commit)
                    PopupSlider("Edge highlight", t.highlightOpacity, 0f..1f, pct(t.highlightOpacity), { preview(t.copy(highlightOpacity = it)) }, ::commit)
                }
                PopupSection(
                    "Lens",
                    expanded = !performance,
                    header = {
                        PopupSwitch("Faster glass", performance, onChange = AppSettings::setGlassPerformance)
                        if (performance) PopupNote("Faster glass skips the lens. Turn it off to shape the lens.")
                    },
                ) {
                    PopupSlider("Lens height", t.lensHeight, 0f..1f, pct(t.lensHeight), { preview(t.copy(lensHeight = it)) }, ::commit)
                    PopupSlider("Lens strength", t.lensAmount, 0f..1f, pct(t.lensAmount), { preview(t.copy(lensAmount = it)) }, ::commit)
                    PopupSwitch("Chromatic aberration", t.chromaticAberration) { AppSettings.setGlassTuning(t.copy(chromaticAberration = it)) }
                    PopupSwitch("Depth", t.depthEffect) { AppSettings.setGlassTuning(t.copy(depthEffect = it)) }
                }
                PopupNote("The lens shows on bars and floating controls, on Android 13 and later. Menus and sheets keep extra tint so text stays readable.")
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done", fontWeight = FontWeight.SemiBold) } },
        dismissButton = { TextButton(onClick = { AppSettings.setGlassTuning(GlassTuning()) }) { Text("Reset") } },
    )
}
