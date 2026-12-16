package app.ciel.haze.data.customization

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CustomizationProfileTest {

    private fun check(vararg pairs: Pair<String, Any>) =
        Customization.check(CustomizationProfile(CustomizationSchema.VERSION, pairs.associate { (k, v) -> k to json(v) }))

    private fun json(v: Any): kotlinx.serialization.json.JsonElement = when (v) {
        is Boolean -> JsonPrimitive(v)
        is Number -> JsonPrimitive(v)
        is String -> JsonPrimitive(v)
        is List<*> -> JsonArray(v.map { json(it!!) })
        else -> error("unsupported")
    }

    private fun Checked.reason(key: String) = issues.firstOrNull { it.key == key }?.reason

    @Test
    fun defaultsAreValid() {
        val defaults = Customization.defaults()
        assertEquals(CustomizationSchema.fields.map { it.key }.toSet(), defaults.values.keys)
        assertEquals(emptyList(), Customization.check(defaults).issues)
    }

    @Test
    fun outOfRangeClamps() {
        val c = check("glass_blur_dp" to 400, "tv_ui_scale" to 0.1, "lyrics_offset_ms" to -99999, "equalizer_bands" to listOf(30, -30, 0, 0, 0, 0, 0))
        assertEquals(JsonPrimitive(40f), c.profile.values["glass_blur_dp"])
        assertEquals(JsonPrimitive(0.8f), c.profile.values["tv_ui_scale"])
        assertEquals(JsonPrimitive(-5000), c.profile.values["lyrics_offset_ms"])
        assertEquals(json(listOf(12f, -12f, 0f, 0f, 0f, 0f, 0f)), c.profile.values["equalizer_bands"])
        assertEquals("clamped", c.reason("glass_blur_dp"))
        assertEquals("clamped", c.reason("lyrics_offset_ms"))
    }

    @Test
    fun wrongTypeDropped() {
        val c = check("crossfade_seconds" to "ten", "theme_mode" to "NEON", "autoplay" to 1)
        assertFalse("crossfade_seconds" in c.profile.values)
        assertFalse("theme_mode" in c.profile.values)
        assertFalse("autoplay" in c.profile.values)
        assertEquals("wrong type", c.reason("crossfade_seconds"))
        assertEquals("unknown option", c.reason("theme_mode"))
    }

    @Test
    fun excludedKeysDropped() {
        val c = check("lastfm_session_key" to "abc", "proxy_password" to "p", "webdav_url" to "https://x", "onboarding_complete" to true)
        assertTrue(c.profile.values.isEmpty())
        listOf("lastfm_session_key", "proxy_password", "webdav_url", "onboarding_complete").forEach {
            assertEquals("not customizable", c.reason(it))
        }
    }

    @Test
    fun newerProfileKeepsKnownKeys() {
        val c = Customization.parse("""{"version":99,"values":{"future_key":1,"autoplay":false}}""")
        assertEquals(CustomizationSchema.VERSION, c.profile.version)
        assertEquals(JsonPrimitive(false), c.profile.values["autoplay"])
        assertEquals("unknown setting", c.reason("future_key"))
    }

    @Test
    fun brokenJsonIsAnIssueNotACrash() {
        val c = Customization.parse("{not json")
        assertTrue(c.profile.values.isEmpty())
        assertEquals("not a profile", c.reason(""))
    }

    @Test
    fun httpsOnlyText() {
        assertFalse("signature_api_url" in check("signature_api_url" to "http://x.example").profile.values)
        assertEquals(JsonPrimitive("https://x.example"), check("signature_api_url" to "https://x.example").profile.values["signature_api_url"])
    }

    @Test
    fun choiceListsKeepOnlyKnownOptions() {
        val c = check("lyrics_source_order" to listOf("LRCLIB", "MADE_UP", "KUGOU", "LRCLIB"))
        assertEquals(json(listOf("LRCLIB", "KUGOU")), c.profile.values["lyrics_source_order"])
        assertEquals("clamped", c.reason("lyrics_source_order"))
    }

    @Test
    fun roundTrip() {
        val max = CustomizationProfile(CustomizationSchema.VERSION, CustomizationSchema.fields.associate { it.key to it.kind.extreme() })
        val checkedMax = Customization.check(max).profile
        for (p in listOf(Customization.defaults(), checkedMax)) {
            val back = Customization.parse(Customization.encode(p))
            assertEquals(emptyList(), back.issues)
            assertEquals(p, back.profile)
        }
    }

    @Test
    fun migratesLegacyKeys() {
        val v0 = buildJsonObject { put("legacy_mesh_gradient", true); put("tv_refresh_rate", "AUTO") }
        val c = Customization.parse(v0.toString())
        assertEquals(JsonPrimitive("LEGACY"), c.profile.values["player_theme"])
        assertEquals(JsonPrimitive("SYSTEM_AUTO"), c.profile.values["tv_refresh_rate"])
        assertFalse("legacy_mesh_gradient" in c.profile.values)
    }

    @Test
    fun sectionsAreAllPopulated() {
        Section.entries.forEach { assertTrue(CustomizationSchema.section(it).isNotEmpty(), "$it is empty") }
    }
}

/** Each kind's largest legal value, for the round trip. */
private fun Kind.extreme(): kotlinx.serialization.json.JsonElement = when (this) {
    Kind.Bool -> JsonPrimitive(true)
    is Kind.IntIn -> JsonPrimitive(max)
    is Kind.FloatIn -> JsonPrimitive(max)
    is Kind.LongMin -> JsonPrimitive(min * 8)
    is Kind.Choice -> JsonPrimitive(options.last())
    is Kind.Text -> JsonPrimitive(if (httpsOnly) "https://" + "x".repeat(maxLength - 8) else "x".repeat(maxLength))
    is Kind.FloatList -> JsonArray(List(size) { JsonPrimitive(max) })
    is Kind.ChoiceList -> JsonArray(options.reversed().map(::JsonPrimitive))
}
