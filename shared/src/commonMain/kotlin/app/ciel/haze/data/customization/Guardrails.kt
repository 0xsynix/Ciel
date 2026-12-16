package app.ciel.haze.data.customization

import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.floatOrNull
import kotlinx.serialization.json.intOrNull

enum class WarningKind { Performance }

/** Advice about a value the listener chose; the value itself is kept. */
data class Warning(val key: String, val kind: WarningKind, val message: String)

/**
 * Limits on top of the schema's ranges. Device caps are not here: the TV never
 * applies the phone's glass keys, and resolveGlass caps blur per device when
 * drawing.
 */
object Guardrails {
    /** Blur above this with full glass (lens on) costs frames on older phones. */
    const val HEAVY_BLUR_DP = 24f

    // shortcut: no contrast floor for glass_surface_opacity yet; a 4.5:1 floor over a white
    // cover (~0.57) is above the 0.4 default, so the rule needs the owner's call first.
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

    /** Reduce motion and reduce transparency: the system setting can turn them on, never off. */
    fun effective(setting: Boolean, system: Boolean): Boolean = setting || system
}
