package app.ciel.haze.data.settings

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class GlassTuningTest {

    @Test
    fun reducedTransparencyIsOpaqueEverywhere() {
        for (material in GlassMaterial.entries) {
            val spec = resolveGlass(material, GlassTuning(), reduceTransparency = true)
            assertTrue(spec.opaque, "$material")
            assertEquals(0f, spec.blurDp)
            assertEquals(1f, spec.surfaceOpacity)
            assertEquals(0f, spec.lensAmount)
        }
    }

    @Test
    fun barsFloatingControlsAndSheetsRefractOnPhones() {
        val refracting = GlassMaterial.entries.filter {
            resolveGlass(it, GlassTuning(), reduceTransparency = false).lensAmount > 0f
        }
        assertEquals(
            listOf(GlassMaterial.NavigationBar, GlassMaterial.TabBar, GlassMaterial.FloatingControl, GlassMaterial.Sheet),
            refracting,
        )
        assertEquals(0f, resolveGlass(GlassMaterial.Sheet, GlassTuning(), false, performance = true).lensAmount)
        val tv = resolveGlass(GlassMaterial.NavigationBar, GlassTuning(blurDp = 40f), false, device = GlassDevice.Tv)
        assertEquals(0f, tv.lensAmount)
        assertFalse(tv.chromaticAberration)
        assertTrue(tv.blurDp <= 12f)
    }

    @Test
    fun performanceModeFrostsInsteadOfRefracting() {
        val spec = resolveGlass(GlassMaterial.TabBar, GlassTuning(blurDp = 4f), false, performance = true)
        assertEquals(0f, spec.lensHeight)
        assertTrue(spec.blurDp >= 16f)
    }

    @Test
    fun textCarryingSurfacesKeepAnOpacityFloor() {
        val clear = GlassPreset.Clear.tuning
        assertTrue(resolveGlass(GlassMaterial.Menu, clear, false).surfaceOpacity >= 0.7f)
        assertTrue(resolveGlass(GlassMaterial.Modal, clear, false).surfaceOpacity >= 0.8f)
        assertEquals(clear.surfaceOpacity, resolveGlass(GlassMaterial.TabBar, clear, false).surfaceOpacity)
    }

    @Test
    fun tuningIsClamped() {
        val t = GlassTuning(blurDp = 500f, lensHeight = -1f, vibrancy = 9f, surfaceOpacity = 2f).normalized()
        assertEquals(GlassTuning.MAX_BLUR_DP, t.blurDp)
        assertEquals(0f, t.lensHeight)
        assertEquals(3f, t.vibrancy)
        assertEquals(1f, t.surfaceOpacity)
    }

    @Test
    fun cielPresetIsTheDefault() {
        assertEquals(GlassTuning(), GlassPreset.Ciel.tuning)
    }

    @Test
    fun contentInkMeetsWcagAaOverAnyArtwork() {
        // Sweep greys and saturated artwork colours under a light and a dark tint.
        val behinds = (0..255 step 15).map { it * 0x010101 } +
            listOf(0xFF0000, 0x00FF00, 0x0000FF, 0xFFFF00, 0x00FFFF, 0xFF00FF, 0xFF8800)
        for (behind in behinds) for (tint in listOf(0xFAFAFA, 0x121212)) {
            val a = 0.4f
            fun ch(rgb: Int, s: Int) = ((rgb shr s) and 0xFF) / 255f
            fun mix(s: Int) = ch(behind, s) * (1 - a) + ch(tint, s) * a
            val l = relativeLuminance(mix(16), mix(8), mix(0))
            val ink = if (glassWantsWhiteContent(behind, tint, a)) 1f else 0f
            // Black or white over any colour reaches at least 4.58:1, above AA for large text and icons.
            assertTrue(contrastRatio(ink, l) >= 4.5f, "behind=${behind.toString(16)} tint=${tint.toString(16)}")
        }
    }
}
