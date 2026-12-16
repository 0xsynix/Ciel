package app.ciel.haze.data.customization

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull

/** A listener's customization: one JSON value per [CustomizationSchema] key. Never holds secrets. */
@Serializable
data class CustomizationProfile(val version: Int, val values: Map<String, JsonElement>)

/** Why a value was changed or left out; an empty [key] is about the whole file. */
data class Issue(val key: String, val reason: String)

/** A profile after checking: what survived, clamped to the schema, and what didn't. */
data class Checked(val profile: CustomizationProfile, val issues: List<Issue>)

object Customization {
    /**
     * Settings the apps store that a profile must never carry: secrets, account
     * and connection details, and internal state (docs/CUSTOMIZATION.md).
     */
    val EXCLUDED: Set<String> = setOf(
        "audio_quality", "equalizer_focused", "onboarding_complete", "last_player_screen", "lyrics_sources_seen", "detail_song_sorts",
        "local_music_folder_uri", "webdav_url", "webdav_username", "smb_host", "smb_share", "smb_base_path", "smb_username",
        "proxy_enabled", "proxy_protocol", "proxy_host", "proxy_port", "proxy_username", "proxy_password", "pinned_playlists",
        "lastfm_username", "lastfm_session_key", "lastfm_api_key", "lastfm_secret", "lastfm_endpoint", "listenbrainz_token",
        "resonance_server", "resonance_username", "resonance_api_key", "spotify_spdc_token", "discord_username", "discord_name",
        "discord_avatar", "discord_info_dismissed", "last_version_code", "tv_profile_pin", "tv_nickname", "tv_setup_version",
        "legacy_mesh_gradient", "tv_font_family", "tv_nav_layout", "playback_speed",
    )

    private val json = Json { encodeDefaults = true; prettyPrint = true }

    fun defaults() = CustomizationProfile(CustomizationSchema.VERSION, CustomizationSchema.fields.associate { it.key to it.default })

    fun encode(p: CustomizationProfile): String = json.encodeToString(CustomizationProfile.serializer(), p)

    /** Reads any JSON a person or another device hands over; never throws. */
    fun parse(text: String): Checked {
        val root = runCatching { Json.parseToJsonElement(text).jsonObject }.getOrNull()
            ?: return Checked(CustomizationProfile(CustomizationSchema.VERSION, emptyMap()), listOf(Issue("", "not a profile")))
        val migrated = migrate(root)
        val values = (migrated["values"] as? JsonObject).orEmpty()
        return check(CustomizationProfile(CustomizationSchema.VERSION, values))
    }

    /**
     * Brings an older file to the current shape. Version 0 is a bare map of
     * settings (no `version`), as an early export or a hand-written file has.
     */
    fun migrate(raw: JsonObject): JsonObject {
        val version = (raw["version"] as? JsonPrimitive)?.intOrNull ?: 0
        val values = (if (version == 0) raw else raw["values"] as? JsonObject).orEmpty().toMutableMap()
        // legacy_mesh_gradient: before player_theme existed, the only alternative look.
        values.remove("legacy_mesh_gradient")?.let { legacy ->
            if ((legacy as? JsonPrimitive)?.booleanOrNull == true && "player_theme" !in values) values["player_theme"] = JsonPrimitive("LEGACY")
        }
        // tv_refresh_rate stored "AUTO" before the three named choices.
        if ((values["tv_refresh_rate"] as? JsonPrimitive)?.content == "AUTO") values["tv_refresh_rate"] = JsonPrimitive("SYSTEM_AUTO")
        return JsonObject(mapOf("version" to JsonPrimitive(CustomizationSchema.VERSION), "values" to JsonObject(values)))
    }

    /** Keeps what fits the schema, clamped into range; reports everything it changed or dropped. */
    fun check(p: CustomizationProfile): Checked {
        val issues = mutableListOf<Issue>()
        val kept = LinkedHashMap<String, JsonElement>()
        for ((key, value) in p.values) {
            val field = CustomizationSchema.field(key)
            if (field == null) {
                issues += Issue(key, if (key in EXCLUDED) "not customizable" else "unknown setting")
                continue
            }
            when (val r = fit(field.kind, value)) {
                is Fit.Ok -> kept[key] = r.value
                is Fit.Clamped -> { kept[key] = r.value; issues += Issue(key, "clamped") }
                is Fit.Rejected -> issues += Issue(key, r.reason)
            }
        }
        return Checked(CustomizationProfile(CustomizationSchema.VERSION, kept), issues)
    }

    private sealed interface Fit {
        data class Ok(val value: JsonElement) : Fit
        data class Clamped(val value: JsonElement) : Fit
        data class Rejected(val reason: String) : Fit
    }

    private fun fit(kind: Kind, value: JsonElement): Fit {
        val prim = value as? JsonPrimitive
        val number = prim?.takeUnless { it.isString || it is JsonNull }
        return when (kind) {
            Kind.Bool -> prim?.takeUnless { it.isString }?.booleanOrNull?.let { Fit.Ok(JsonPrimitive(it)) } ?: Fit.Rejected("wrong type")
            is Kind.IntIn -> number?.longOrNull?.let { v ->
                val c = v.coerceIn(kind.min.toLong(), kind.max.toLong()).toInt()
                if (c.toLong() == v) Fit.Ok(JsonPrimitive(c)) else Fit.Clamped(JsonPrimitive(c))
            } ?: Fit.Rejected("wrong type")
            is Kind.FloatIn -> number?.doubleOrNull?.takeIf { it.isFinite() }?.let { v ->
                val c = v.toFloat().coerceIn(kind.min, kind.max)
                if (c == v.toFloat()) Fit.Ok(JsonPrimitive(c)) else Fit.Clamped(JsonPrimitive(c))
            } ?: Fit.Rejected("wrong type")
            is Kind.LongMin -> number?.longOrNull?.let { v ->
                val c = if (v == 0L && kind.zeroAllowed) 0L else v.coerceAtLeast(kind.min)
                if (c == v) Fit.Ok(JsonPrimitive(c)) else Fit.Clamped(JsonPrimitive(c))
            } ?: Fit.Rejected("wrong type")
            is Kind.Choice -> when {
                prim?.isString != true -> Fit.Rejected("wrong type")
                prim.content in kind.options -> Fit.Ok(prim)
                else -> Fit.Rejected("unknown option")
            }
            is Kind.Text -> when {
                prim?.isString != true -> Fit.Rejected("wrong type")
                kind.httpsOnly && prim.content.isNotEmpty() && !prim.content.startsWith("https://") -> Fit.Rejected("not an https address")
                prim.content.length > kind.maxLength -> Fit.Clamped(JsonPrimitive(prim.content.take(kind.maxLength)))
                else -> Fit.Ok(prim)
            }
            is Kind.FloatList -> {
                val items = (value as? JsonArray)?.map { (it as? JsonPrimitive)?.takeUnless { p -> p.isString }?.doubleOrNull?.toFloat() }
                if (items == null || items.any { it == null || !it.isFinite() }) Fit.Rejected("wrong type")
                else {
                    // A list from a build with another band count keeps the bands it has, like AppSettings does.
                    val fitted = List(kind.size) { (items.getOrNull(it) ?: 0f)!!.coerceIn(kind.min, kind.max) }
                    val out = JsonArray(fitted.map(::JsonPrimitive))
                    if (items.size == kind.size && fitted == items) Fit.Ok(out) else Fit.Clamped(out)
                }
            }
            is Kind.ChoiceList -> {
                val items = (value as? JsonArray)?.map { (it as? JsonPrimitive)?.takeIf { p -> p.isString }?.content }
                if (items == null || items.any { it == null }) Fit.Rejected("wrong type")
                else {
                    val fitted = items.filterNotNull().filter { it in kind.options }.distinct()
                    val out = JsonArray(fitted.map(::JsonPrimitive))
                    if (fitted == items) Fit.Ok(out) else Fit.Clamped(out)
                }
            }
        }
    }
}
