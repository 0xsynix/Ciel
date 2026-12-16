package app.ciel.haze.data.intelligence

/**
 * The music words the parser knows. Genres are matched longest first, so
 * "alternative r&b" wins over "r&b"; each mood carries how energetic it
 * sounds (0 calm, 1 intense), which the sequencer uses.
 */
object Lexicon {

    private val GENRES = listOf(
        "alternative r&b", "alternative rnb", "alt r&b", "alt rnb", "contemporary r&b", "neo soul", "neo-soul", "r&b", "rnb", "soul", "funk", "disco", "nu disco",
        "uk garage", "2-step", "speed garage", "garage", "grime", "uk drill", "drill", "dubstep", "future garage", "bass music",
        "drum and bass", "drum & bass", "dnb", "jungle", "liquid funk", "breakbeat", "breaks",
        "deep house", "tech house", "progressive house", "afro house", "amapiano", "house", "techno", "minimal techno",
        "trance", "electro", "electronica", "electronic", "edm", "idm", "ambient", "downtempo", "trip hop", "trip-hop",
        "chillwave", "synthwave", "vaporwave", "lo-fi", "lofi", "lo fi", "chillhop", "future bass",
        "electronic soul", "atmospheric electronic soul", "hyperpop", "phonk",
        "hip hop", "hip-hop", "rap", "boom bap", "trap", "cloud rap", "conscious rap", "jazz rap",
        "indie pop", "indie rock", "indie folk", "indie", "dream pop", "shoegaze", "bedroom pop", "art pop", "synth pop", "synthpop",
        "pop", "k-pop", "j-pop", "c-pop", "city pop", "latin pop", "reggaeton", "afrobeats", "afrobeat", "dancehall", "reggae", "dub",
        "rock", "alternative rock", "alternative", "post-punk", "punk", "pop punk", "emo", "grunge", "metal", "metalcore", "post-rock", "math rock",
        "folk", "americana", "country", "bluegrass", "singer-songwriter", "acoustic",
        "jazz", "nu jazz", "jazz fusion", "smooth jazz", "bossa nova", "blues", "gospel",
        "classical", "neoclassical", "piano", "orchestral", "soundtrack", "film score", "video game music",
        "bollywood", "arabic", "turkish", "french pop", "chanson", "latin", "salsa", "cumbia", "flamenco",
    )

    /** Mood words, with how energetic they read. */
    private val MOODS = linkedMapOf(
        "late-night drive" to 0.4f, "late night drive" to 0.4f, "late-night" to 0.3f, "late night" to 0.3f, "night drive" to 0.45f, "drive" to 0.5f, "driving" to 0.55f, "road trip" to 0.6f,
        "rainy" to 0.25f, "rain" to 0.25f, "night" to 0.35f, "midnight" to 0.3f, "sunset" to 0.4f, "sunrise" to 0.35f, "morning" to 0.4f,
        "summer" to 0.65f, "winter" to 0.3f, "autumn" to 0.3f,
        "mellow" to 0.2f, "chill" to 0.25f, "calm" to 0.15f, "relaxing" to 0.15f, "relaxed" to 0.2f, "soft" to 0.2f, "gentle" to 0.15f,
        "sleep" to 0.05f, "sleepy" to 0.1f, "study" to 0.25f, "focus" to 0.3f, "dreamy" to 0.25f, "hazy" to 0.25f,
        "atmospheric" to 0.3f, "ethereal" to 0.2f, "cinematic" to 0.45f, "moody" to 0.35f, "dark" to 0.45f, "melancholic" to 0.25f,
        "melancholy" to 0.25f, "sad" to 0.2f, "heartbreak" to 0.3f, "nostalgic" to 0.35f, "romantic" to 0.3f, "sensual" to 0.35f, "sexy" to 0.4f,
        "warm" to 0.35f, "warm vocals" to 0.35f, "deep bass" to 0.55f, "bass-heavy" to 0.6f, "groovy" to 0.6f, "funky" to 0.65f, "smooth" to 0.35f,
        "uplifting" to 0.65f, "happy" to 0.7f, "feel good" to 0.7f, "feel-good" to 0.7f, "upbeat" to 0.75f, "bright" to 0.65f, "sunny" to 0.65f,
        "energetic" to 0.85f, "hype" to 0.9f, "intense" to 0.9f, "aggressive" to 0.95f, "angry" to 0.9f, "hard" to 0.85f,
        "party" to 0.85f, "dance" to 0.8f, "dancey" to 0.8f, "club" to 0.85f, "workout" to 0.9f, "gym" to 0.9f, "running" to 0.85f,
        "epic" to 0.8f, "anthemic" to 0.8f, "euphoric" to 0.85f,
    )

    private val genreOrder = GENRES.sortedByDescending { it.length }
    private val moodOrder = MOODS.keys.sortedByDescending { it.length }

    /** The genres in [text], longest phrases first and without overlaps. */
    fun genresIn(text: String): List<String> = find(text, genreOrder)

    /** The mood words in [text], without overlaps. */
    fun moodsIn(text: String): List<String> = find(text, moodOrder)

    /** How energetic [mood] reads, or null for a word the lexicon doesn't rate. */
    fun energyOf(mood: String): Float? = MOODS[mood.lowercase()]

    /** The average energy of the rated words among [words], or null for none. */
    fun energyOf(words: List<String>): Float? = words.mapNotNull { energyOf(it) }.takeIf { it.isNotEmpty() }?.average()?.toFloat()

    private fun find(text: String, phrases: List<String>): List<String> {
        var rest = " " + text.lowercase() + " "
        val found = mutableListOf<String>()
        for (phrase in phrases) {
            val pattern = Regex("""(?<![\p{L}\p{N}])${Regex.escape(phrase)}(?![\p{L}\p{N}])""")
            if (pattern.containsMatchIn(rest)) {
                found += phrase
                rest = pattern.replace(rest, " | ")
            }
        }
        // Back in the order the listener said them.
        val lower = text.lowercase()
        return found.sortedBy { lower.indexOf(it).let { i -> if (i < 0) Int.MAX_VALUE else i } }
    }
}
