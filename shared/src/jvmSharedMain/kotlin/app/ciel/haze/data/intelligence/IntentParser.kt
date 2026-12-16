package app.ciel.haze.data.intelligence

import java.util.Locale

/** Turns what a listener typed into a [PlaylistBrief]. */
fun interface IntentParser {
    fun parse(prompt: String): PlaylistBrief
}

/**
 * Reads a request with a music vocabulary and a few sentence patterns. Works
 * offline and instantly; anything it can't place is left for the listener to
 * set on the brief before searching.
 */
object RuleIntentParser : IntentParser {

    override fun parse(prompt: String): PlaylistBrief {
        val text = " " + prompt.lowercase(Locale.ROOT).replace('’', '\'') + " "
        val avoidClauses = AVOID.findAll(text).map { clause(it.groupValues[2]) }.toList()
        val avoidText = avoidClauses.joinToString(" , ")
        val wantedText = avoidClauses.fold(text) { acc, clause -> acc.replace(clause, " ") }

        val genres = Lexicon.genresIn(wantedText)
        val avoidGenres = Lexicon.genresIn(avoidText)
        val moods = Lexicon.moodsIn(wantedText)
        val seeds = SEED.findAll(prompt).flatMap { names(clause(it.groupValues[2])) }
            .filter { it.first().isUpperCase() }
            .filterNot { n -> Lexicon.genresIn(" ${n.lowercase()} ").isNotEmpty() }
            .toList()
        val avoidArtists = AVOID.findAll(prompt.replace('’', '\'')).flatMap { m ->
            names(clause(m.groupValues[2])).filter { it.first().isUpperCase() && Lexicon.genresIn(" ${it.lowercase()} ").isEmpty() }
        }.toList()

        val notes = mutableListOf<String>()
        val minutes = minutes(text)
        val count = count(text)
        if (count != null && minutes != null) notes += "Both a song count and a length were given; using the length."

        var underground = 0.5f
        var discovery = 0.5f
        if (UNDERGROUND.containsMatchIn(text) || CHART_HITS.containsMatchIn(avoidText)) underground = 0.85f
        if (MAINSTREAM.containsMatchIn(wantedText)) underground = 0.15f
        if (DISCOVER.containsMatchIn(text)) discovery = 0.85f
        if (FAMILIAR.containsMatchIn(text)) discovery = 0.15f

        val maxPerArtist = when {
            NO_REPEAT_ARTISTS.containsMatchIn(text) && "too often" in text -> 2
            NO_REPEAT_ARTISTS.containsMatchIn(text) -> 1
            else -> 3
        }
        val vocals = when {
            INSTRUMENTAL.containsMatchIn(wantedText) || "vocals" in avoidText -> VocalPreference.INSTRUMENTAL
            VOCAL.containsMatchIn(wantedText) -> VocalPreference.VOCAL
            else -> VocalPreference.ANY
        }
        val explicit = if (CLEAN.containsMatchIn(text) || EXPLICIT_WORDS.containsMatchIn(avoidText)) {
            ExplicitPreference.CLEAN
        } else ExplicitPreference.ANY

        if (genres.isEmpty() && moods.isEmpty() && seeds.isEmpty()) {
            notes += "No genre, mood or artist was recognised; add one so the search has something to go on."
        }
        return PlaylistBrief(
            prompt = prompt.trim(),
            title = title(prompt, moods, genres),
            songCount = count ?: PlaylistBrief.DEFAULT_COUNT,
            targetMinutes = minutes,
            moods = moods,
            genres = genres,
            avoid = avoidGenres + Lexicon.moodsIn(avoidText),
            seedArtists = seeds,
            avoidArtists = avoidArtists,
            era = era(text),
            energy = energy(text),
            discovery = discovery,
            underground = underground,
            explicit = explicit,
            vocals = vocals,
            allowVariants = VARIANTS_OK.containsMatchIn(text),
            maxPerArtist = maxPerArtist,
            notes = notes,
        ).validated()
    }

    internal fun count(text: String): Int? {
        COUNT.find(text)?.let { return it.groupValues[1].toInt() }
        WORD_COUNT.find(text)?.let { m -> return NUMBER_WORDS[m.groupValues[1]] }
        return null
    }

    internal fun minutes(text: String): Int? {
        HOURS.find(text)?.let { return (it.groupValues[1].toDouble() * 60).toInt() }
        WORD_HOURS.find(text)?.let { m -> return HOUR_WORDS.getValue(m.groupValues[1]) * 60 }
        if (Regex("""\bhalf an hour\b""").containsMatchIn(text)) return 30
        MINUTES.find(text)?.let { return it.groupValues[1].toInt() }
        return null
    }

    internal fun energy(text: String): EnergyCurve = when {
        WIND_DOWN.containsMatchIn(text) -> EnergyCurve.WIND_DOWN
        PEAK.containsMatchIn(text) -> EnergyCurve.PEAK
        BUILD.containsMatchIn(text) -> EnergyCurve.BUILD
        else -> EnergyCurve.STEADY
    }

    internal fun era(text: String): String? {
        DECADE.find(text)?.let { m ->
            val d = m.groupValues[1]
            return if (d.length == 4) "${d}s" else if (d.startsWith("0") || d.startsWith("1")) "20${d}s" else "19${d}s"
        }
        return null
    }

    private fun title(prompt: String, moods: List<String>, genres: List<String>): String {
        NAMED.find(prompt)?.let { return it.groupValues[1].trim() }
        FOR_A.find(prompt)?.let { m ->
            val phrase = m.groupValues[1].trim().trimEnd('.', ',', '!')
            if (phrase.length in 4..40) return phrase.replaceFirstChar { it.titlecase(Locale.ROOT) }
        }
        val words = (moods.take(2) + genres.take(1)).joinToString(" ")
        return words.ifBlank { "New mix" }.replaceFirstChar { it.titlecase(Locale.ROOT) }
    }

    /** A list clause ends where the next instruction ("…, start mellow") begins. */
    internal fun clause(text: String): String = NEXT_INSTRUCTION.split(text, 2).first()

    /** "Burial, Sade and Kaytranada" as three names. */
    private fun names(list: String): List<String> =
        list.split(Regex("""\s*(?:,|&|\band\b|\bor\b|/)\s*"""))
            .map { it.trim().trim('.', '"', '\'') }
            .filter { it.length in 2..40 && it.split(' ').size <= 5 }

    private val NEXT_INSTRUCTION = Regex("""(?i),\s*(?=(?:start|starting|don't|do not|make|include|keep|mostly|end|ending|with|but|then|and then|no|avoid|i want|please|plus|also|gradually|build)\b)""")
    private val COUNT = Regex("""\b(\d{1,3})\s*-?\s*(?:songs?|tracks?|tunes|bangers)\b""")
    private val WORD_COUNT = Regex("""\b(ten|fifteen|twenty|twenty-five|thirty|forty|fifty|sixty|seventy|eighty|ninety|hundred|a hundred)\s*-?\s*(?:songs?|tracks?)\b""")
    private val NUMBER_WORDS = mapOf(
        "ten" to 10, "fifteen" to 15, "twenty" to 20, "twenty-five" to 25, "thirty" to 30, "forty" to 40,
        "fifty" to 50, "sixty" to 60, "seventy" to 70, "eighty" to 80, "ninety" to 90, "hundred" to 100, "a hundred" to 100,
    )
    private val HOURS = Regex("""\b(\d+(?:\.\d+)?)\s*-?\s*(?:hours?|hrs?|h)\b""")
    private val WORD_HOURS = Regex("""\b(an|a|one|two|three|four|five|six)\s+hours?\b""")
    private val HOUR_WORDS = mapOf("an" to 1, "a" to 1, "one" to 1, "two" to 2, "three" to 3, "four" to 4, "five" to 5, "six" to 6)
    private val MINUTES = Regex("""\b(\d{2,3})\s*-?\s*(?:minutes?|mins?)\b""")
    private val DECADE = Regex("""(?:\b|')((?:19|20)?\d0)'?s\b""")
    private val AVOID = Regex("""(?i)\b(avoid|avoiding|no|without|not|skip|except|exclude|excluding|don't (?:include|want|play)|nothing)\s+([^.;!?\n]+)""")
    private val SEED = Regex("""(?i)\b(like|similar to|in the style of|inspired by|such as|reminds? me of|artists like|vibes of)\s+([^.;!?\n]+)""")
    private val NAMED = Regex("""(?i)\b(?:called|titled|named)\s+["“']?([^"”'.\n]{2,60})""")
    private val FOR_A = Regex("""(?i)\bfor (?:a|an|my|the)\s+([^.,;!?\n]+)""")
    private val UNDERGROUND = Regex("""\b(underground|obscure|deep cuts?|lesser[- ]known|hidden gems?|indie|unknown artists)\b""")
    private val CHART_HITS = Regex("""\b(chart|hits?|mainstream|top 40|popular|radio songs?)\b""")
    private val MAINSTREAM = Regex("""\b(hits|chart toppers|mainstream|top 40|popular|biggest songs)\b""")
    private val DISCOVER = Regex("""\b(discover|discoveries|new to me|haven't heard|never heard|fresh finds|surprise me|new artists)\b""")
    private val FAMILIAR = Regex("""\b(favou?rites|songs i know|familiar|classics i love|my top)\b""")
    private val NO_REPEAT_ARTISTS = Regex("""\b(don't|do not|no|without|avoid) repeat(ing)? (the )?artists?|\bno repeats?\b|\bone (song|track) per artist\b|\bdiverse artists\b""")
    private val INSTRUMENTAL = Regex("""\b(instrumental|no vocals|without vocals|no singing|no lyrics)\b""")
    private val VOCAL = Regex("""\b(vocals|singing|singer|voices?|sung)\b""")
    private val CLEAN = Regex("""\b(clean|no explicit|family[- ]friendly|kid[- ]friendly|no swearing)\b""")
    private val EXPLICIT_WORDS = Regex("""\b(explicit|swearing|cursing|profanity)\b""")
    private val VARIANTS_OK = Regex("""\b(remixes|live versions?|acoustic versions?|covers|edits)\s+(are\s+)?(ok|okay|fine|welcome|allowed|good)\b|\binclude (remixes|live versions?|covers)\b""")
    private val BUILD = Regex("""\b(build|building|builds|ramp(s|ing)? up|gradually|getting (more )?(intense|energetic)|start (slow|mellow|chill|calm|soft)|grow)\b""")
    private val PEAK = Regex("""\b(peak|climax|then (calm|cool) down|rise and fall|up and down|arc)\b""")
    private val WIND_DOWN = Regex("""\b(wind(ing)? down|cool(ing)? down|fall asleep|drift off|end (calm|mellow|soft|slow)|ease (off|out)|come down)\b""")
}
