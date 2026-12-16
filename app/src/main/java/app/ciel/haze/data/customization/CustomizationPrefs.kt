package app.ciel.haze.data.customization

import android.content.SharedPreferences
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.float
import kotlinx.serialization.json.int
import kotlinx.serialization.json.long

/**
 * Moves a customization profile in and out of the settings file, in the types
 * and encodings AppSettings and TvSettings already use: enums as names, lists
 * comma-joined. Source switches live in SourceRegistry, so they are not here.
 * Only keys in the schema are ever read or written, so secrets cannot pass.
 */
object CustomizationPrefs {
    private fun fields(platform: Platform, section: Section? = null) = CustomizationSchema.fields.filter {
        platform in it.platforms && it.section != Section.Sources && (section == null || it.section == section)
    }

    fun export(prefs: SharedPreferences, platform: Platform): CustomizationProfile {
        val stored = prefs.all
        val fields = fields(platform)
        val raw = fields.mapNotNull { f -> stored[f.key]?.let { decode(f.kind, it) }?.let { f.key to it } }.toMap()
        // A stored value the schema rejects exports as its default, as the app reads it.
        val checked = Customization.check(CustomizationProfile(CustomizationSchema.VERSION, raw)).profile.values
        return CustomizationProfile(CustomizationSchema.VERSION, fields.associate { it.key to (checked[it.key] ?: it.default) })
    }

    /** Writes every value of [p] that fits the schema and this [platform]; returns how many. */
    fun apply(prefs: SharedPreferences, p: CustomizationProfile, platform: Platform): Int {
        val allowed = fields(platform).associateBy { it.key }
        val values = Customization.check(p).profile.values.filterKeys { it in allowed }
        prefs.edit().apply {
            values.forEach { (key, value) -> write(this, allowed.getValue(key), value) }
        }.apply()
        return values.size
    }

    /** Removes the stored values, so the apps read their defaults; all sections when [section] is null. */
    fun reset(prefs: SharedPreferences, platform: Platform, section: Section? = null) {
        prefs.edit().apply { fields(platform, section).forEach { remove(it.key) } }.apply()
    }

    private fun decode(kind: Kind, stored: Any): JsonElement? = when (kind) {
        Kind.Bool -> (stored as? Boolean)?.let(::JsonPrimitive)
        is Kind.IntIn -> (stored as? Int)?.let(::JsonPrimitive)
        is Kind.FloatIn -> (stored as? Float)?.let(::JsonPrimitive)
        is Kind.LongMin -> (stored as? Long)?.let(::JsonPrimitive)
        is Kind.Choice, is Kind.Text -> (stored as? String)?.let(::JsonPrimitive)
        is Kind.FloatList -> (stored as? String)?.let { s ->
            // Padded like AppSettings.readEqualizerBands, so a shorter list still restores.
            val read = s.split(",").mapNotNull { it.trim().toFloatOrNull() }
            JsonArray(List(kind.size) { JsonPrimitive(read.getOrElse(it) { 0f }) })
        }
        is Kind.ChoiceList -> (stored as? String)?.let { s -> JsonArray(s.split(",").filter { it.isNotBlank() }.map(::JsonPrimitive)) }
    }

    private fun write(e: SharedPreferences.Editor, f: Field, v: JsonElement) {
        when (f.kind) {
            Kind.Bool -> e.putBoolean(f.key, (v as JsonPrimitive).boolean)
            is Kind.IntIn -> e.putInt(f.key, (v as JsonPrimitive).int)
            is Kind.FloatIn -> e.putFloat(f.key, (v as JsonPrimitive).float)
            is Kind.LongMin -> e.putLong(f.key, (v as JsonPrimitive).long)
            is Kind.Choice -> e.putString(f.key, (v as JsonPrimitive).content)
            // Empty text is the apps' "not set" (home_layout reads null as its default).
            is Kind.Text -> (v as JsonPrimitive).content.let { if (it.isEmpty()) e.remove(f.key) else e.putString(f.key, it) }
            is Kind.FloatList -> e.putString(f.key, (v as JsonArray).joinToString(",") { (it as JsonPrimitive).float.toString() })
            is Kind.ChoiceList -> {
                e.putString(f.key, (v as JsonArray).joinToString(",") { (it as JsonPrimitive).content })
                // As AppSettings.setLyricsSources does: a source left out is one turned off, not one never shown.
                if (f.key == "lyrics_sources") e.putString("lyrics_sources_seen", CustomizationSchema.LYRICS_SOURCES.joinToString(","))
            }
        }
    }
}
