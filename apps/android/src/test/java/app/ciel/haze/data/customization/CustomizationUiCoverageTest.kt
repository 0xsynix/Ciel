package app.ciel.haze.data.customization

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

/**
 * Every phone setting a profile carries can also be changed on the phone:
 * the AppSettings function that writes its key is called somewhere in the app.
 */
class CustomizationUiCoverageTest {
    private val main = generateSequence(File("").absoluteFile) { it.parentFile }
        .map { File(it, "apps/android/src/main/java/app/ciel/haze") }.first { it.isDirectory }
    private val settings = File(main, "data/settings/AppSettings.kt").readText()
    // Callers anywhere in the app: shuffle and repeat go through the player, sorts through MainActivity.
    private val callers = main.walk().filter { it.extension == "kt" && it.name != "AppSettings.kt" }.joinToString("\n") { it.readText() }

    /** Public functions of AppSettings whose body writes [constant]. */
    private fun writersOf(constant: String, source: String = settings): List<String> =
        Regex("""\n    fun (\w+)\(""").findAll(source).mapNotNull { m ->
            val body = source.substring(m.range.last, source.indexOf("\n    }", m.range.last).takeIf { it > 0 } ?: source.length)
            // Naming the key is enough: setKaraokeLevel picks its key in a `when`.
            m.groupValues[1].takeIf { Regex("""\b$constant\b""").containsMatchIn(body) }
        }.toList()

    @Test
    fun everyPhoneFieldHasAControl() {
        val constants = Regex("""const val (KEY_\w+)\s*=\s*"([^"]+)"""").findAll(settings).associate { it.groupValues[2] to it.groupValues[1] }
        val missing = CustomizationSchema.fields
            .filter { Platform.Phone in it.platforms && it.section != Section.Sources }
            .filterNot { f -> constants[f.key]?.let(::writersOf).orEmpty().any { Regex("""\b$it\b""").containsMatchIn(callers) } }
            .map { it.key }
        assertEquals("phone settings with no control in the UI", emptyList<String>(), missing)
    }

    @Test
    fun everyTvFieldHasAControl() {
        val root = main.parentFile.parentFile.parentFile.parentFile.parentFile.parentFile.parentFile.parentFile
        val tvMain = File(root, "apps/tv/src/main/java")
        val tvSettings = File(tvMain, "app/ciel/haze/data/settings/TvSettings.kt").readText()
        val tvCode = tvMain.walk().filter { it.extension == "kt" && it.name != "TvSettings.kt" }.joinToString("\n") { it.readText() }
        fun constants(text: String) = Regex("""const val (KEY_\w+)\s*=\s*"([^"]+)"""").findAll(text).associate { it.groupValues[2] to it.groupValues[1] }
        val app = constants(settings)
        val tv = constants(tvSettings)
        val missing = CustomizationSchema.fields.filter { Platform.Tv in it.platforms }.filterNot { f ->
            val writers = app[f.key]?.let { writersOf(it, settings) }.orEmpty() + tv[f.key]?.let { writersOf(it, tvSettings) }.orEmpty()
            writers.any { Regex("""\b$it\b""").containsMatchIn(tvCode) }
        }.map { it.key }
        assertEquals("TV settings with no control on the TV", emptyList<String>(), missing)
    }

    @Test
    fun editorOffersEverySection() {
        val editor = File(main, "ui/components/CustomizationDialogs.kt").readText()
        assertEquals(true, "Section.entries" in editor && "CustomizationStore.reset(" in editor)
    }
}
