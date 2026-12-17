package app.ciel.haze.data.ai

import app.ciel.haze.data.model.Song

object LongSongs {
    const val MAX_SECONDS = 300

    @Volatile var hideAll: Boolean = false

    private val LEGENDS = setOf(
        "michael jackson", "queen", "prince", "the beatles", "led zeppelin", "pink floyd", "eagles",
        "guns n' roses", "whitney houston", "madonna", "elton john", "david bowie", "fleetwood mac",
        "stevie wonder", "bee gees", "abba", "u2", "bon jovi", "metallica", "nirvana", "bob marley",
        "elvis presley", "the rolling stones", "aerosmith", "ac/dc", "mariah carey", "celine dion",
    )

    private val ARTIST_SPLIT = Regex("""\s*(?:,|&|•|·|\bfeat\.?|\bft\.?|\bx\b)\s*""", RegexOption.IGNORE_CASE)

    fun seconds(durationText: String?): Int? {
        val parts = durationText?.trim()?.split(":")?.map { it.toIntOrNull() ?: return null } ?: return null
        if (parts.isEmpty() || parts.size > 3) return null
        return parts.fold(0) { total, part -> total * 60 + part }
    }

    fun fits(song: Song): Boolean {
        val length = seconds(song.durationText) ?: return true
        if (length <= MAX_SECONDS) return true
        return song.artist.split(ARTIST_SPLIT).any { it.trim().lowercase() in LEGENDS }
    }

    fun hides(song: Song): Boolean = hideAll && !fits(song)
}
