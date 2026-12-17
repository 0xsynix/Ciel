package app.ciel.haze.data.customization

import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.floatOrNull
import kotlinx.serialization.json.intOrNull

enum class WarningKind { Performance }

data class Warning(val key: String, val kind: WarningKind, val message: String)

object Guardrails {
    const val HEAVY_BLUR_DP = 24f

    fun warnings(p: CustomizationProfile): List<Warning> {
        fun bool(k: String) = (p.values[k] as? JsonPrimitive)?.booleanOrNull ?: (CustomizationSchema.field(k)!!.default as JsonPrimitive).booleanOrNull!!
        fun float(k: String) = (p.values[k] as? JsonPrimitive)?.floatOrNull ?: (CustomizationSchema.field(k)!!.default as JsonPrimitive).floatOrNull!!
        fun int(k: String) = (p.values[k] as? JsonPrimitive)?.intOrNull ?: (CustomizationSchema.field(k)!!.default as JsonPrimitive).intOrNull!!
        return buildList {
            if (bool("liquid_glass") && !bool("glass_performance") && float("glass_blur_dp") > HEAVY_BLUR_DP) {
                add(Warning("glass_blur_dp", WarningKind.Performance, "Blur this strong can stutter on older phones. Glass performance mode keeps it smooth."))
            }
            if (bool("high_performance_mode") && int("performance_refresh_rate") > 60) {
                add(Warning("performance_refresh_rate", WarningKind.Performance, "A refresh rate above 60 Hz uses more battery."))
            }
        }
    }

    fun effective(setting: Boolean, system: Boolean): Boolean = setting || system
}
