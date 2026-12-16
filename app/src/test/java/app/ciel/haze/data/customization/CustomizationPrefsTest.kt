package app.ciel.haze.data.customization

import android.content.SharedPreferences
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class CustomizationPrefsTest {
    private val prefs = MapPrefs()

    private fun profile(vararg pairs: Pair<String, kotlinx.serialization.json.JsonElement>) =
        CustomizationProfile(CustomizationSchema.VERSION, pairs.toMap())

    @Test
    fun exportsStoredValuesAndDefaults() {
        prefs.edit().putString("theme_mode", "LIGHT").putInt("crossfade_seconds", 5)
            .putString("equalizer_bands", "1.5,-2.0").putString("lyrics_source_order", "LRCLIB,KUGOU").apply()
        val p = CustomizationPrefs.export(prefs, Platform.Phone)
        assertEquals(JsonPrimitive("LIGHT"), p.values["theme_mode"])
        assertEquals(JsonPrimitive(5), p.values["crossfade_seconds"])
        assertEquals(JsonPrimitive(true), p.values["autoplay"])
        assertEquals(JsonArray(listOf(1.5f, -2f, 0f, 0f, 0f, 0f, 0f).map(::JsonPrimitive)), p.values["equalizer_bands"])
        assertEquals(JsonArray(listOf("LRCLIB", "KUGOU").map(::JsonPrimitive)), p.values["lyrics_source_order"])
        assertFalse("tv_ui_scale" in p.values)
    }

    @Test
    fun storedGarbageExportsAsDefault() {
        prefs.edit().putString("theme_mode", "NEON").putFloat("glass_blur_dp", 999f).apply()
        val p = CustomizationPrefs.export(prefs, Platform.Phone)
        assertEquals(JsonPrimitive("DARK"), p.values["theme_mode"])
        assertEquals(JsonPrimitive(40f), p.values["glass_blur_dp"])
    }

    @Test
    fun applyWritesTypedPrefs() {
        val applied = CustomizationPrefs.apply(
            prefs,
            profile(
                "crossfade_seconds" to JsonPrimitive(7), "glass_blur_dp" to JsonPrimitive(12),
                "theme_mode" to JsonPrimitive("LIGHT"), "audio_cache_limit_bytes" to JsonPrimitive(0),
                "lyrics_sources" to JsonArray(listOf(JsonPrimitive("LRCLIB"))),
                "translation_language" to JsonPrimitive(""),
            ),
            Platform.Phone,
        )
        assertEquals(6, applied)
        assertEquals(7, prefs.all["crossfade_seconds"])
        assertEquals(12f, prefs.all["glass_blur_dp"])
        assertEquals("LIGHT", prefs.all["theme_mode"])
        assertEquals(0L, prefs.all["audio_cache_limit_bytes"])
        assertEquals("LRCLIB", prefs.all["lyrics_sources"])
        assertEquals(CustomizationSchema.LYRICS_SOURCES.joinToString(","), prefs.all["lyrics_sources_seen"])
        assertFalse(prefs.contains("translation_language"))
    }

    @Test
    fun secretsNeverApplied() {
        CustomizationPrefs.apply(
            prefs,
            profile("lastfm_session_key" to JsonPrimitive("abc"), "proxy_password" to JsonPrimitive("p"), "onboarding_complete" to JsonPrimitive(true)),
            Platform.Phone,
        )
        assertEquals(emptyMap<String, Any?>(), prefs.all)
    }

    @Test
    fun resetSectionOnlyTouchesSection() {
        prefs.edit().putString("theme_mode", "LIGHT").putInt("crossfade_seconds", 5).putString("lastfm_session_key", "kept").apply()
        CustomizationPrefs.reset(prefs, Platform.Phone, Section.Audio)
        assertNull(prefs.all["crossfade_seconds"])
        assertEquals("LIGHT", prefs.all["theme_mode"])
        CustomizationPrefs.reset(prefs, Platform.Phone)
        assertNull(prefs.all["theme_mode"])
        assertEquals("kept", prefs.all["lastfm_session_key"])
    }

    @Test
    fun platformKeysStayOnTheirPlatform() {
        CustomizationPrefs.apply(prefs, profile("tv_ui_scale" to JsonPrimitive(1.2f), "glass_vibrancy" to JsonPrimitive(2f)), Platform.Phone)
        assertFalse(prefs.contains("tv_ui_scale"))
        CustomizationPrefs.apply(prefs, profile("tv_ui_scale" to JsonPrimitive(1.2f)), Platform.Tv)
        assertEquals(1.2f, prefs.all["tv_ui_scale"])
    }

    @Test
    fun exportThenApplyIsStable() {
        prefs.edit().putString("theme_mode", "SYSTEM").putFloat("spatial_amount", 0.3f).putString("equalizer_bands", "1.0,2.0,3.0,4.0,5.0,6.0,7.0").apply()
        val first = CustomizationPrefs.export(prefs, Platform.Phone)
        val other = MapPrefs()
        CustomizationPrefs.apply(other, first, Platform.Phone)
        assertEquals(first, CustomizationPrefs.export(other, Platform.Phone))
    }
}

/** In-memory SharedPreferences: apply() writes at once. */
class MapPrefs : SharedPreferences {
    private val data = mutableMapOf<String, Any>()
    override fun getAll(): MutableMap<String, *> = HashMap(data)
    override fun getString(key: String?, defValue: String?) = data[key] as? String ?: defValue
    @Suppress("UNCHECKED_CAST")
    override fun getStringSet(key: String?, defValues: MutableSet<String>?) = (data[key] as? Set<String>)?.toMutableSet() ?: defValues
    override fun getInt(key: String?, defValue: Int) = data[key] as? Int ?: defValue
    override fun getLong(key: String?, defValue: Long) = data[key] as? Long ?: defValue
    override fun getFloat(key: String?, defValue: Float) = data[key] as? Float ?: defValue
    override fun getBoolean(key: String?, defValue: Boolean) = data[key] as? Boolean ?: defValue
    override fun contains(key: String?) = data.containsKey(key)
    override fun registerOnSharedPreferenceChangeListener(l: SharedPreferences.OnSharedPreferenceChangeListener?) = Unit
    override fun unregisterOnSharedPreferenceChangeListener(l: SharedPreferences.OnSharedPreferenceChangeListener?) = Unit
    override fun edit(): SharedPreferences.Editor = object : SharedPreferences.Editor {
        val pending = mutableMapOf<String, Any?>()
        var clear = false
        override fun putString(k: String, v: String?) = apply { pending[k] = v }
        override fun putStringSet(k: String, v: MutableSet<String>?) = apply { pending[k] = v?.toSet() }
        override fun putInt(k: String, v: Int) = apply { pending[k] = v }
        override fun putLong(k: String, v: Long) = apply { pending[k] = v }
        override fun putFloat(k: String, v: Float) = apply { pending[k] = v }
        override fun putBoolean(k: String, v: Boolean) = apply { pending[k] = v }
        override fun remove(k: String) = apply { pending[k] = null }
        override fun clear() = apply { clear = true }
        override fun commit(): Boolean {
            if (clear) data.clear()
            pending.forEach { (k, v) -> if (v == null) data.remove(k) else data[k] = v }
            return true
        }
        override fun apply() { commit() }
    }
}
