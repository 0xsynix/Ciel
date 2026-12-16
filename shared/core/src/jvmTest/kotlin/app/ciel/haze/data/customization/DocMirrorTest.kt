package app.ciel.haze.data.customization

import kotlinx.serialization.json.JsonPrimitive
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * docs/CUSTOMIZATION.md's profile tables carry each field's platforms, type,
 * default and range. This renders those cells and the section counts from the
 * schema, keeping the hand-written UI column; on a mismatch the corrected doc
 * is in shared/core/build/CUSTOMIZATION.md.
 */
class DocMirrorTest {
    private val repo = generateSequence(File("").absoluteFile) { it.parentFile }.first { File(it, "docs").isDirectory && File(it, "shared").isDirectory }
    private val doc = File(repo, "docs/CUSTOMIZATION.md")

    private val headings = mapOf(
        "Appearance" to Section.Appearance, "Layout" to Section.Layout, "Icons/motion" to Section.IconsMotion,
        "Audio" to Section.Audio, "Lyrics" to Section.Lyrics, "Signatures" to Section.Signatures, "Advanced" to Section.Advanced,
    )

    private fun num(f: Float) = f.toString().removeSuffix(".0")

    private fun type(k: Kind) = when (k) {
        Kind.Bool -> "bool"
        is Kind.IntIn -> "int"
        is Kind.FloatIn -> "float"
        is Kind.LongMin -> "bytes"
        is Kind.Choice -> "choice"
        is Kind.Text -> "text"
        is Kind.FloatList -> "float list"
        is Kind.ChoiceList -> if (k.set) "choice set" else "ordered choices"
    }

    private fun range(k: Kind) = when (k) {
        Kind.Bool -> ""
        is Kind.IntIn -> "${k.min}–${k.max}"
        is Kind.FloatIn -> "${num(k.min)}–${num(k.max)}"
        is Kind.LongMin -> "≥ ${k.min}" + if (k.zeroAllowed) ", 0 = unlimited" else ""
        is Kind.Choice -> k.options.joinToString()
        is Kind.Text -> "up to ${k.maxLength} characters" + if (k.httpsOnly) ", https only" else ""
        is Kind.FloatList -> "${k.size} values, ${num(k.min)}–${num(k.max)}"
        is Kind.ChoiceList -> k.options.joinToString()
    }

    private fun default(f: Field): String {
        val d = f.default
        return if (d is JsonPrimitive && d.isString && d.content.isNotEmpty()) d.content else d.toString()
    }

    private val platformNames = mapOf(Platform.Phone to "phone", Platform.Tv to "TV", Platform.Web to "web")

    private fun render(text: String): String = text.lines().joinToString("\n") { line ->
        val heading = Regex("^## (.+) \\((\\d+)\\)$").find(line)
        val section = heading?.let { headings[it.groupValues[1]] }
        val key = Regex("^\\| `([^`]+)` \\|").find(line)?.groupValues?.get(1)
        val field = key?.let { CustomizationSchema.field(it) }
        when {
            section != null -> "## ${heading.groupValues[1]} (${CustomizationSchema.section(section).size})"
            field != null -> {
                val ui = line.trimEnd().removeSuffix("|").substringAfterLast("|").trim()
                val platforms = field.platforms.sortedBy { it.ordinal }.joinToString { platformNames.getValue(it) }
                "| `${field.key}` | $platforms | ${type(field.kind)} | `${default(field)}` | ${range(field.kind)} | $ui |"
            }
            else -> line
        }
    }

    @Test
    fun tablesMatchTheSchema() {
        val actual = doc.readText().replace("\r\n", "\n")
        val expected = render(actual)
        if (actual != expected) File(repo, "shared/core/build/CUSTOMIZATION.md").apply { parentFile.mkdirs() }.writeText(expected)
        assertEquals(expected, actual, "docs/CUSTOMIZATION.md is out of date; copy shared/core/build/CUSTOMIZATION.md over it")
    }
}
