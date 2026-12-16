package app.ciel.haze.data.settings

import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * The one Liquid Glass material system: user tuning ([GlassTuning]), named
 * starting points ([GlassPreset]), per-surface variants ([GlassMaterial]) and
 * the single place they meet the device and accessibility state ([resolveGlass]).
 * Renderers (Compose backdrop, CSS) only draw what [GlassSpec] says. Whether
 * glass is on at all stays each platform's own switch (Android: AppSettings.liquidGlass).
 */
data class GlassTuning(
    val blurDp: Float = 4f,
    /** 0..1 of the renderer's maximum lens height and amount. */
    val lensHeight: Float = 0.5f,
    val lensAmount: Float = 0.5f,
    /** Backdrop saturation boost: 1 + 0.5 * vibrancy. */
    val vibrancy: Float = 1f,
    val surfaceOpacity: Float = 0.4f,
    val highlightOpacity: Float = 1f,
    val chromaticAberration: Boolean = true,
    val depthEffect: Boolean = true,
) {
    fun normalized() = copy(
        blurDp = blurDp.coerceIn(0f, MAX_BLUR_DP),
        lensHeight = lensHeight.coerceIn(0f, 1f),
        lensAmount = lensAmount.coerceIn(0f, 1f),
        vibrancy = vibrancy.coerceIn(0f, 3f),
        surfaceOpacity = surfaceOpacity.coerceIn(0f, 1f),
        highlightOpacity = highlightOpacity.coerceIn(0f, 1f),
    )

    companion object {
        const val MAX_BLUR_DP = 40f
    }
}

enum class GlassPreset(val tuning: GlassTuning) {
    /** Ciel's own Apple-matched look, the canonical constants. */
    Ciel(GlassTuning()),

    /** The donor (Convx) tuning: livelier colour, thinner blur, stronger lens, flat edges. */
    Vivid(GlassTuning(blurDp = 3f, lensHeight = 0.6f, lensAmount = 0.69f, vibrancy = 2f, surfaceOpacity = 0.5f, highlightOpacity = 0.33f, chromaticAberration = false, depthEffect = false)),

    /** Heavy frost and no lens: calm, and the cheapest to render. */
    Frosted(GlassTuning(blurDp = 20f, lensHeight = 0f, lensAmount = 0f, vibrancy = 0.6f, surfaceOpacity = 0.55f, chromaticAberration = false, depthEffect = false)),

    /** Barely tinted, strong refraction. */
    Clear(GlassTuning(blurDp = 4f, lensHeight = 0.7f, lensAmount = 0.7f, surfaceOpacity = 0.18f)),
}

/**
 * Where a glass surface sits decides how much it may give up for legibility:
 * surfaces that carry body text keep a higher floor of opacity. Bars and
 * floating surfaces can also bend the image at their edges.
 */
enum class GlassMaterial(val minOpacity: Float, val lens: Boolean, val blurScale: Float) {
    NavigationBar(0f, lens = true, blurScale = 1f),
    TabBar(0f, lens = true, blurScale = 1f),
    FloatingControl(0f, lens = true, blurScale = 1f),
    Player(0.2f, lens = false, blurScale = 1.5f),
    Card(0.35f, lens = false, blurScale = 1f),
    Menu(0.7f, lens = false, blurScale = 2f),
    Sheet(0.62f, lens = true, blurScale = 1.5f),
    Modal(0.8f, lens = false, blurScale = 2f),
}

/** What a renderer should draw for one surface. [opaque] means no backdrop sampling at all. */
data class GlassSpec(
    val opaque: Boolean,
    val blurDp: Float,
    val lensHeight: Float,
    val lensAmount: Float,
    val saturation: Float,
    val surfaceOpacity: Float,
    val highlightOpacity: Float,
    val chromaticAberration: Boolean,
    val depthEffect: Boolean,
)

/** The device class sets the ceiling: TV keeps blur cheap and never refracts. */
enum class GlassDevice { Phone, Tv }

fun resolveGlass(
    material: GlassMaterial,
    tuning: GlassTuning,
    /** App "reduce dynamic blur", system high-contrast text, or no backdrop support: system wins. */
    reduceTransparency: Boolean,
    /** App glass performance mode: frost instead of lens. */
    performance: Boolean = false,
    device: GlassDevice = GlassDevice.Phone,
): GlassSpec {
    val t = tuning.normalized()
    val opaque = reduceTransparency
    val lensAllowed = !opaque && material.lens && !performance && device == GlassDevice.Phone
    val blurCap = if (device == GlassDevice.Tv) TV_MAX_BLUR_DP else GlassTuning.MAX_BLUR_DP
    // Without a lens the frost alone has to break up the text behind it.
    val frostFloor = if (performance && material.lens) PERFORMANCE_MIN_BLUR_DP else 0f
    return GlassSpec(
        opaque = opaque,
        blurDp = if (opaque) 0f else min(blurCap, max(frostFloor, t.blurDp * material.blurScale)),
        lensHeight = if (lensAllowed) t.lensHeight else 0f,
        lensAmount = if (lensAllowed) t.lensAmount else 0f,
        saturation = if (opaque) 1f else 1f + 0.5f * t.vibrancy,
        surfaceOpacity = if (opaque) 1f else max(material.minOpacity, t.surfaceOpacity),
        highlightOpacity = if (opaque) 0f else t.highlightOpacity,
        chromaticAberration = lensAllowed && t.chromaticAberration,
        depthEffect = lensAllowed && t.depthEffect,
    )
}

private const val TV_MAX_BLUR_DP = 12f
private const val PERFORMANCE_MIN_BLUR_DP = 16f

/** WCAG 2 relative luminance of an sRGB colour given as 0..1 channels. */
fun relativeLuminance(r: Float, g: Float, b: Float): Float {
    fun lin(c: Float) = if (c <= 0.04045f) c / 12.92f else ((c + 0.055f) / 1.055f).toDouble().pow(2.4).toFloat()
    return 0.2126f * lin(r) + 0.7152f * lin(g) + 0.0722f * lin(b)
}

fun contrastRatio(l1: Float, l2: Float): Float = (max(l1, l2) + 0.05f) / (min(l1, l2) + 0.05f)

/**
 * Black or white content for glass: composites the tint over what is behind
 * it (the artwork or page colour, 0xRRGGBB) and takes whichever ink reads
 * better. Returns true for white.
 */
fun glassWantsWhiteContent(behindRgb: Int, tintRgb: Int, tintOpacity: Float): Boolean {
    val a = tintOpacity.coerceIn(0f, 1f)
    fun ch(rgb: Int, shift: Int) = ((rgb shr shift) and 0xFF) / 255f
    fun mix(shift: Int) = ch(behindRgb, shift) * (1 - a) + ch(tintRgb, shift) * a
    val l = relativeLuminance(mix(16), mix(8), mix(0))
    return contrastRatio(1f, l) >= contrastRatio(0f, l)
}
