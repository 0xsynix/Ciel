package app.ciel.haze.data.customization

import app.ciel.haze.data.settings.AppSettings
import app.ciel.haze.data.sources.SourceKind
import app.ciel.haze.data.sources.SourceRegistry
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull

/** What an import did: how many settings were written, what was skipped, and advice. */
data class ImportResult(val applied: Int, val issues: List<Issue>, val warnings: List<Warning>)

/**
 * This device's customization: export, import and reset over the live settings.
 * After every write the settings are re-read, so the app changes at once.
 */
object CustomizationStore {
    /** Which keys this app applies; the TV app sets [Platform.Tv] at startup. */
    var platform = Platform.Phone

    /** Settings outside AppSettings that also re-read after a write (the TV app adds TvSettings). */
    var reloadExtra: () -> Unit = {}

    fun export(): CustomizationProfile {
        val p = CustomizationPrefs.export(AppSettings.customizationPrefs(), platform)
        return p.copy(values = p.values + sourceSwitches())
    }

    fun import(json: String): ImportResult = apply(Customization.parse(json))

    /** What [apply] would do with [checked], without writing anything. */
    fun preview(checked: Checked): ImportResult {
        val here = checked.profile.values.filterKeys { key -> CustomizationSchema.field(key)?.let { platform in it.platforms } == true }
        val after = CustomizationProfile(CustomizationSchema.VERSION, export().values + here)
        return ImportResult(here.size, checked.issues, Guardrails.warnings(after))
    }

    fun apply(checked: Checked): ImportResult {
        val values = checked.profile.values
        var applied = CustomizationPrefs.apply(AppSettings.customizationPrefs(), checked.profile, platform)
        if (sourcesHere()) {
            CustomizationSchema.SOURCE_KINDS.forEach { kind ->
                val on = (values["source_enabled.$kind"] as? JsonPrimitive)?.booleanOrNull ?: return@forEach
                setSource(kind, on)
                applied++
            }
        }
        reload()
        return ImportResult(applied, checked.issues, Guardrails.warnings(export()))
    }

    fun reset(section: Section? = null) {
        CustomizationPrefs.reset(AppSettings.customizationPrefs(), platform, section)
        if (sourcesHere() && (section == null || section == Section.Sources)) {
            CustomizationSchema.SOURCE_KINDS.forEach { setSource(it, false) }
        }
        reload()
    }

    private fun sourcesHere() = CustomizationSchema.section(Section.Sources).any { platform in it.platforms }

    private fun sourceSwitches() = if (!sourcesHere()) emptyMap() else CustomizationSchema.SOURCE_KINDS.associate { kind ->
        "source_enabled.$kind" to JsonPrimitive(SourceRegistry.configs.value.any { it.kind.name == kind && it.enabled })
    }

    private fun setSource(kind: String, on: Boolean) {
        SourceRegistry.configs.value.filter { it.kind == SourceKind.valueOf(kind) }.forEach { SourceRegistry.setEnabled(it.id, on) }
    }

    private fun reload() {
        AppSettings.reload()
        reloadExtra()
    }
}
