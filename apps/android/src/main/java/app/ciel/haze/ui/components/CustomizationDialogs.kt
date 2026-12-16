package app.ciel.haze.ui.components

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.ciel.haze.R
import app.ciel.haze.data.customization.Checked
import app.ciel.haze.data.customization.Customization
import app.ciel.haze.data.customization.CustomizationSchema
import app.ciel.haze.data.customization.CustomizationStore
import app.ciel.haze.data.customization.Issue
import app.ciel.haze.data.customization.Section
import app.ciel.haze.data.customization.Warning
import app.ciel.haze.ui.icons.SfIcons
import app.ciel.haze.ui.screens.SettingsRow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

/** A profile is a few kilobytes; anything far bigger is not one, and is not read into memory. */
private const val MAX_PROFILE_BYTES = 1 shl 20

/** Which settings a reset clears: one section, or all of them when [section] is null. */
private data class ResetTarget(val section: Section?)

/**
 * The settings row for customization profiles: export to a file, import one
 * (previewed before anything is written), and reset a section or everything.
 */
@Composable
internal fun CustomizationSettingsRow(title: String) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    var status by remember { mutableStateOf<String?>(null) }
    var showActions by remember { mutableStateOf(false) }
    var pickingReset by remember { mutableStateOf(false) }
    var resetTarget by remember { mutableStateOf<ResetTarget?>(null) }
    var pending by remember { mutableStateOf<Checked?>(null) }

    val exportPicker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            status = runCatching {
                val text = Customization.encode(CustomizationStore.export())
                withContext(Dispatchers.IO) {
                    requireNotNull(context.contentResolver.openOutputStream(uri, "wt")).use { it.write(text.toByteArray()) }
                }
            }.fold(
                { resources.getString(R.string.customization_exported) },
                { resources.getString(R.string.customization_export_failed, it.message.orEmpty()) },
            )
        }
    }
    val importPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching { withContext(Dispatchers.IO) { readProfileText(context, uri) } }.fold(
                { pending = Customization.parse(it) },
                { status = resources.getString(R.string.customization_import_failed, it.message.orEmpty()) },
            )
        }
    }

    SettingsRow(
        icon = SfIcons.Sliders,
        title = title,
        subtitle = status ?: stringResource(R.string.customization_profile_subtitle),
        onClick = { showActions = true },
    )

    if (showActions) {
        GlassAlertDialog(
            onDismissRequest = { showActions = false },
            title = { Text(title) },
            text = {
                Column(Modifier.fillMaxWidth()) {
                    TextButton(onClick = { showActions = false; exportPicker.launch("ciel-profile.json") }) {
                        Text(stringResource(R.string.customization_export))
                    }
                    TextButton(onClick = { showActions = false; importPicker.launch(arrayOf("application/json", "text/plain", "*/*")) }) {
                        Text(stringResource(R.string.customization_import))
                    }
                    TextButton(onClick = { showActions = false; pickingReset = true }) {
                        Text(stringResource(R.string.customization_reset))
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showActions = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }

    if (pickingReset) {
        val sections = Section.entries.filter { s -> CustomizationSchema.section(s).any { CustomizationStore.platform in it.platforms } }
        GlassAlertDialog(
            onDismissRequest = { pickingReset = false },
            title = { Text(stringResource(R.string.customization_reset)) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    (sections.map(::ResetTarget) + ResetTarget(null)).forEach { target ->
                        TextButton(onClick = { pickingReset = false; resetTarget = target }) { Text(target.label()) }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { pickingReset = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }

    resetTarget?.let { target ->
        val label = target.label()
        GlassAlertDialog(
            onDismissRequest = { resetTarget = null },
            title = { Text(stringResource(R.string.customization_reset)) },
            text = { Text(stringResource(R.string.customization_reset_confirm, label)) },
            confirmButton = {
                TextButton(onClick = {
                    CustomizationStore.reset(target.section)
                    status = resources.getString(R.string.customization_reset_done, label)
                    resetTarget = null
                }) { Text(stringResource(R.string.customization_reset_action)) }
            },
            dismissButton = { TextButton(onClick = { resetTarget = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }

    pending?.let { checked ->
        val preview = remember(checked) { CustomizationStore.preview(checked) }
        GlassAlertDialog(
            onDismissRequest = { pending = null },
            title = { Text(stringResource(R.string.customization_import_title)) },
            text = {
                Column(
                    Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(stringResource(R.string.customization_import_count, preview.applied))
                    if (preview.issues.isNotEmpty()) {
                        Text(stringResource(R.string.customization_import_skipped), style = MaterialTheme.typography.titleSmall)
                        preview.issues.forEach { Text(it.describe(), style = MaterialTheme.typography.bodySmall) }
                    }
                    if (preview.warnings.isNotEmpty()) {
                        Text(stringResource(R.string.customization_import_advice), style = MaterialTheme.typography.titleSmall)
                        preview.warnings.forEach { Text(it.describe(), style = MaterialTheme.typography.bodySmall) }
                    }
                }
            },
            confirmButton = {
                TextButton(enabled = preview.applied > 0, onClick = {
                    val result = CustomizationStore.apply(checked)
                    status = resources.getString(R.string.customization_imported, result.applied)
                    pending = null
                }) { Text(stringResource(R.string.customization_apply)) }
            },
            dismissButton = { TextButton(onClick = { pending = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

private fun readProfileText(context: Context, uri: Uri): String {
    val out = ByteArrayOutputStream()
    requireNotNull(context.contentResolver.openInputStream(uri)).use { input ->
        val chunk = ByteArray(8192)
        while (true) {
            val n = input.read(chunk)
            if (n < 0) break
            out.write(chunk, 0, n)
            require(out.size() <= MAX_PROFILE_BYTES) { context.getString(R.string.customization_not_a_profile) }
        }
    }
    return out.toString(Charsets.UTF_8.name())
}

@Composable
private fun ResetTarget.label(): String = stringResource(
    when (section) {
        null -> R.string.customization_everything
        Section.Appearance -> R.string.appearance
        Section.Layout -> R.string.customization_section_layout
        Section.IconsMotion -> R.string.customization_section_motion
        Section.Audio -> R.string.customization_section_audio
        Section.Lyrics -> R.string.customization_section_lyrics
        Section.Signatures -> R.string.customization_section_signatures
        Section.Sources -> R.string.sources
        Section.Advanced -> R.string.customization_section_advanced
    },
)

@Composable
private fun Issue.describe(): String {
    val reason = stringResource(
        when (reason) {
            "clamped" -> R.string.customization_issue_clamped
            "wrong type" -> R.string.customization_issue_wrong_type
            "unknown option" -> R.string.customization_issue_unknown_option
            "not customizable" -> R.string.customization_issue_not_customizable
            "not an https address" -> R.string.customization_issue_not_https
            "not a profile" -> R.string.customization_not_a_profile
            else -> R.string.customization_issue_unknown_setting
        },
    )
    return if (key.isEmpty()) reason else "$key: $reason"
}

@Composable
private fun Warning.describe(): String = when (key) {
    "glass_blur_dp" -> stringResource(R.string.customization_warning_heavy_blur)
    "performance_refresh_rate" -> stringResource(R.string.customization_warning_refresh)
    else -> message
}
