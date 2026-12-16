package app.ciel.haze.data.customization

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** docs/CUSTOMIZATION.md and the schema must list the same settings. */
class InventoryCoverageTest {
    private val doc = generateSequence(File("").absoluteFile) { it.parentFile }
        .map { File(it, "docs/CUSTOMIZATION.md") }.first { it.exists() }.readText()

    private fun keysUnder(heading: (String) -> Boolean): Set<String> {
        val keys = mutableSetOf<String>()
        var inside = false
        for (line in doc.lines()) {
            if (line.startsWith("## ")) inside = heading(line.removePrefix("## "))
            // A table row's key is its first cell; an excluded list is every backticked word.
            else if (inside && line.startsWith("| `")) keys += line.substringAfter("| `").substringBefore('`')
            else if (inside && line.startsWith("`")) Regex("`([a-z0-9_]+)`").findAll(line).forEach { keys += it.groupValues[1] }
        }
        return keys
    }

    @Test
    fun schemaMatchesInventory() {
        val profileSections = setOf("Appearance", "Layout", "Icons/motion", "Audio", "Lyrics", "Signatures", "Advanced")
        val inventory = keysUnder { h -> profileSections.any { h.startsWith("$it (") } }
        val schema = CustomizationSchema.fields.map { it.key }.filterNot { it.startsWith("source_") }.toSet()
        assertEquals(emptySet(), inventory - schema, "in the inventory, missing from the schema")
        assertEquals(emptySet(), schema - inventory, "in the schema, missing from the inventory")
    }

    @Test
    fun excludedKeysStayOut() {
        val excluded = keysUnder { it.startsWith("Excluded") }
        assertTrue(excluded.size > 30)
        assertEquals(emptySet(), excluded intersect CustomizationSchema.fields.map { it.key }.toSet())
    }

    @Test
    fun lyricsOptionsAreTheOfferedSources() {
        assertEquals(app.ciel.haze.data.lyrics.LyricsSource.offered.map { it.name }, CustomizationSchema.LYRICS_SOURCES)
    }
}
