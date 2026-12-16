package app.ciel.haze.data.intelligence

import kotlinx.serialization.Serializable

/** How a playlist's energy should move from first song to last. */
@Serializable
enum class EnergyCurve { STEADY, BUILD, PEAK, WIND_DOWN }

@Serializable
enum class ExplicitPreference { ANY, CLEAN }

@Serializable
enum class VocalPreference { ANY, VOCAL, INSTRUMENTAL }

/**
 * What the listener asked for, in a shape Ciel can act on and the listener can
 * edit before anything is searched. Versioned because drafts are saved.
 *
 * [discovery] runs from 0 (songs you know) to 1 (all new to you);
 * [underground] from 0 (the hits) to 1 (deep cuts).
 */
@Serializable
data class PlaylistBrief(
    val version: Int = VERSION,
    val prompt: String,
    val title: String,
    val songCount: Int = DEFAULT_COUNT,
    val targetMinutes: Int? = null,
    val moods: List<String> = emptyList(),
    val genres: List<String> = emptyList(),
    val avoid: List<String> = emptyList(),
    val seedArtists: List<String> = emptyList(),
    val avoidArtists: List<String> = emptyList(),
    val era: String? = null,
    val energy: EnergyCurve = EnergyCurve.STEADY,
    val discovery: Float = 0.5f,
    val underground: Float = 0.5f,
    val explicit: ExplicitPreference = ExplicitPreference.ANY,
    val vocals: VocalPreference = VocalPreference.ANY,
    val allowVariants: Boolean = false,
    val maxPerArtist: Int = 3,
    /** Things the parser was unsure of or found contradictory, worded for the listener. */
    val notes: List<String> = emptyList(),
) {
    /** The same brief with every value pulled into range and contradictions noted. */
    fun validated(): PlaylistBrief {
        val notes = notes.toMutableList()
        val clash = genres.filter { g -> avoid.any { it.equals(g, ignoreCase = true) } }
        if (clash.isNotEmpty()) notes += "Asked both for and against ${clash.joinToString()}; leaving them out."
        val artistClash = seedArtists.filter { a -> avoidArtists.any { it.equals(a, ignoreCase = true) } }
        if (artistClash.isNotEmpty()) notes += "${artistClash.joinToString()} was both a reference and excluded; excluding."
        val count = targetMinutes?.let { (it / AVERAGE_SONG_MINUTES).toInt() } ?: songCount
        return copy(
            version = VERSION,
            title = title.trim().ifBlank { "New mix" }.take(MAX_TITLE),
            songCount = count.coerceIn(MIN_COUNT, MAX_COUNT),
            targetMinutes = targetMinutes?.coerceIn(MIN_MINUTES, MAX_MINUTES),
            moods = moods.cleaned(),
            genres = genres.cleaned().filterNot { g -> clash.any { it.equals(g, ignoreCase = true) } },
            avoid = avoid.cleaned(),
            seedArtists = seedArtists.cleaned().filterNot { a -> artistClash.any { it.equals(a, ignoreCase = true) } },
            avoidArtists = avoidArtists.cleaned(),
            discovery = discovery.coerceIn(0f, 1f),
            underground = underground.coerceIn(0f, 1f),
            maxPerArtist = maxPerArtist.coerceIn(1, MAX_PER_ARTIST),
            notes = notes.distinct(),
        )
    }

    companion object {
        const val VERSION = 1
        const val DEFAULT_COUNT = 30
        const val MIN_COUNT = 5
        const val MAX_COUNT = 200
        const val MIN_MINUTES = 15
        const val MAX_MINUTES = 12 * 60
        const val MAX_PER_ARTIST = 10
        const val MAX_TITLE = 80
        const val AVERAGE_SONG_MINUTES = 3.6
    }
}

private fun List<String>.cleaned() = map { it.trim() }.filter { it.isNotEmpty() }.distinctBy { it.lowercase() }
