package app.ciel.haze.data.customization

import app.ciel.haze.data.settings.contrastRatio
import app.ciel.haze.data.settings.relativeLuminance
import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class GuardrailsTest {
    private fun profile(vararg pairs: Pair<String, Any>) = Customization.defaults().let { d ->
        d.copy(values = d.values + pairs.associate { (k, v) -> k to if (v is Boolean) JsonPrimitive(v) else JsonPrimitive(v as Number) })
    }

    @Test
    fun defaultsRaiseNoWarnings() {
        assertEquals(emptyList(), Guardrails.warnings(Customization.defaults()))
    }

    @Test
    fun heavyGlassWarnsPerformance() {
        val w = Guardrails.warnings(profile("liquid_glass" to true, "glass_blur_dp" to 32f, "glass_performance" to false))
        assertEquals(listOf("glass_blur_dp"), w.map { it.key })
        assertEquals(WarningKind.Performance, w.single().kind)
        assertTrue(Guardrails.warnings(profile("liquid_glass" to true, "glass_blur_dp" to 32f, "glass_performance" to true)).isEmpty())
        assertTrue(Guardrails.warnings(profile("liquid_glass" to false, "glass_blur_dp" to 32f)).isEmpty())
    }

    @Test
    fun highRefreshWarnsBattery() {
        assertEquals(listOf("performance_refresh_rate"), Guardrails.warnings(profile("high_performance_mode" to true, "performance_refresh_rate" to 120)).map { it.key })
        assertTrue(Guardrails.warnings(profile("high_performance_mode" to true, "performance_refresh_rate" to 60)).isEmpty())
        assertTrue(Guardrails.warnings(profile("high_performance_mode" to false, "performance_refresh_rate" to 120)).isEmpty())
    }

    @Test
    fun systemWins() {
        assertTrue(Guardrails.effective(setting = false, system = true))
        assertTrue(Guardrails.effective(setting = true, system = false))
        assertFalse(Guardrails.effective(setting = false, system = false))
    }

    // Recorded for the open contrast decision: a 4.5:1 floor for white text on
    // the dark glass tint over a white cover sits above the 0.4 default.
    @Test
    fun contrastFloorExceedsDefault() {
        fun whiteOnTint(a: Float): Float {
            val c = 1f * (1 - a) + (0x12 / 255f) * a
            return contrastRatio(1f, relativeLuminance(c, c, c))
        }
        assertTrue(whiteOnTint(0.4f) < 4.5f)
        assertTrue(whiteOnTint(0.6f) >= 4.5f)
    }
}
