package app.ciel.haze.data.customization

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals

/** docs/fixtures holds the two profiles Phase 8 imports for the extreme-theme screenshots; they must stay valid. */
class FixtureProfilesTest {
    private val fixtures = File(
        generateSequence(File("").absoluteFile) { it.parentFile }.first { File(it, "docs/fixtures").isDirectory },
        "docs/fixtures",
    )

    private fun load(name: String) = Customization.parse(File(fixtures, name).readText())

    @Test
    fun extremeGlassIsValidAndWarnsAboutBlur() {
        val checked = load("profile-extreme-glass.json")
        assertEquals(emptyList(), checked.issues)
        assertEquals(listOf("glass_blur_dp"), Guardrails.warnings(checked.profile).map { it.key })
    }

    @Test
    fun extremeMinimalIsValidAndQuiet() {
        val checked = load("profile-extreme-minimal.json")
        assertEquals(emptyList(), checked.issues)
        assertEquals(emptyList(), Guardrails.warnings(checked.profile))
    }
}
