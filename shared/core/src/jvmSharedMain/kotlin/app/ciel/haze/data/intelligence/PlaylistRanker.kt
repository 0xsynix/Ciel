package app.ciel.haze.data.intelligence

import app.ciel.haze.data.model.Song
import app.ciel.haze.data.sources.TrackMatcher

/**
 * Picks the draft from the candidate pool: hard rules first (exclusions,
 * clean, variants, artist caps), then a score, then a diversity pass so the
 * list isn't twenty songs by two artists.
 */
object PlaylistRanker {

    fun select(
        brief: PlaylistBrief,
        pool: List<Candidate>,
        taste: TasteSnapshot,
        semantic: Map<String, Float>?,
        energies: Map<String, Float>,
        locked: List<DraftTrack>,
        excluded: Set<String>,
    ): List<DraftTrack> {
        val lockedIds = locked.map { identity(it.song) }.toSet()
        val scored = pool
            .filter { identity(it.song) !in lockedIds && it.song.videoId !in excluded && allowed(brief, taste, it.song) }
            .map { score(brief, it, taste, semantic?.get(identity(it.song)), energies[it.song.videoId]) }
            .sortedByDescending { it.score }

        val picked = locked.map { it.copy(locked = true) }.toMutableList()
        val perArtist = HashMap<String, Int>()
        picked.forEach { perArtist.merge(artistKey(it.song), 1, Int::plus) }
        val remaining = scored.toMutableList()
        val lambda = if (brief.maxPerArtist <= 1) 0.6f else 0.35f
        var minutes = picked.sumOf { seconds(it.song) ?: AVERAGE_SECONDS } / 60.0

        while (remaining.isNotEmpty() && !full(brief, picked.size, minutes)) {
            var bestIndex = -1
            var bestValue = Float.NEGATIVE_INFINITY
            remaining.forEachIndexed { i, t ->
                if ((perArtist[artistKey(t.song)] ?: 0) >= brief.maxPerArtist) return@forEachIndexed
                val value = t.score - lambda * picked.maxOfOrNull { similarity(it, t) }.orZero()
                if (value > bestValue) { bestValue = value; bestIndex = i }
            }
            if (bestIndex < 0) break
            val t = remaining.removeAt(bestIndex)
            picked += t
            perArtist.merge(artistKey(t.song), 1, Int::plus)
            minutes += (seconds(t.song) ?: AVERAGE_SECONDS) / 60.0
        }
        return picked
    }

    private fun full(brief: PlaylistBrief, count: Int, minutes: Double): Boolean =
        brief.targetMinutes?.let { minutes >= it || count >= PlaylistBrief.MAX_COUNT } ?: (count >= brief.songCount)

    /** Hard rules: a high score never rescues a song that breaks one. */
    internal fun allowed(brief: PlaylistBrief, taste: TasteSnapshot, song: Song): Boolean {
        if (song.isPodcast) return false
        val artist = TrackMatcher.normalize(song.artist)
        val title = TrackMatcher.normalize(song.title)
        if (brief.avoidArtists.any { artist.contains(TrackMatcher.normalize(it)) }) return false
        if (artistKey(song) in taste.dislikedArtists || song.videoId in taste.dislikedTracks) return false
        if (brief.explicit == ExplicitPreference.CLEAN && song.isExplicit == true) return false
        if (!brief.allowVariants && VARIANT.containsMatchIn(title)) return false
        if (COMPILATION.containsMatchIn(song.title.lowercase())) return false
        if (brief.vocals == VocalPreference.VOCAL && "instrumental" in title) return false
        val words = "$title ${TrackMatcher.normalize(song.albumName.orEmpty())}"
        if (brief.avoid.any { a -> Regex("""\b${Regex.escape(a.lowercase())}\b""").containsMatchIn(words) }) return false
        val s = seconds(song)
        if (s != null && (s < MIN_SECONDS || s > MAX_SECONDS)) return false
        return true
    }

    private fun score(brief: PlaylistBrief, c: Candidate, taste: TasteSnapshot, semantic: Float?, analysed: Float?): DraftTrack {
        val reasons = mutableListOf<String>()
        val best = c.hits.minBy { it.rank }
        var relevance = c.hits.sumOf { (it.query.weight / (1f + it.rank * 0.15f)).toDouble() }.toFloat().coerceAtMost(2f)
        val distinctQueries = c.hits.map { it.query.text }.distinct().size
        if (distinctQueries > 1) { relevance += 0.15f * (distinctQueries - 1); reasons += "Turned up in $distinctQueries searches" }
        reasons += when (best.query.kind) {
            QueryKind.ARTIST_RADIO -> "Related to ${best.query.text}"
            QueryKind.PLAYLISTS -> "From playlists for “${best.query.text}”"
            QueryKind.SONGS -> "Matches “${best.query.text}”"
        }

        val artistAffinity = taste.artistAffinity[artistKey(c.song)] ?: 0f
        val known = c.song.videoId in taste.knownTracks
        val d = brief.discovery
        val familiarity = (1 - d) * (0.35f * known.toFloat() + 0.25f * artistAffinity) +
            d * (0.3f * (!known).toFloat() + 0.15f * (1 - artistAffinity))
        if (known && d < 0.5f) reasons += "One you play"
        if (!known && d >= 0.5f) reasons += "New to you"
        if (artistAffinity > 0.5f) reasons += "An artist you play often"

        // A song at the top of plain searches is likely a hit; underground asks lean away from those.
        val popularity = c.hits.count { it.query.kind == QueryKind.SONGS && it.rank < 3 }.toFloat() / c.hits.size
        val mainstream = (0.5f - brief.underground) * 0.6f * popularity

        val sem = semantic?.let { 0.6f * it }?.also { if (it > 0.35f) reasons += "Close to what you described" } ?: 0f
        val video = if (c.song.isVideo) -0.25f else 0f
        val energy = analysed
            ?: c.hits.mapNotNull { it.query.energy }.takeIf { it.isNotEmpty() }?.average()?.toFloat()
            ?: Lexicon.energyOf(brief.moods) ?: 0.5f
        return DraftTrack(c.song, relevance + familiarity + mainstream + sem + video, energy, best.provider, reasons.take(3))
    }

    private fun similarity(a: DraftTrack, b: DraftTrack): Float = when {
        artistKey(a.song) == artistKey(b.song) -> 1f
        a.song.albumId != null && a.song.albumId == b.song.albumId -> 0.7f
        else -> 0f
    }

    /** One key per recording: the same song from two providers is one candidate. */
    fun identity(song: Song): String =
        TrackMatcher.foldLatin(TrackMatcher.normalize(song.title)).replace(BRACKETS, "").replace(NON_WORD, "") +
            "|" + artistKey(song)

    fun artistKey(song: Song): String =
        TrackMatcher.foldLatin(TrackMatcher.normalize(song.artists.firstOrNull()?.name ?: song.artist.substringBefore(",")))
            .replace(NON_WORD, "")

    fun seconds(song: Song): Int? = song.durationText?.split(':')?.mapNotNull { it.trim().toIntOrNull() }
        ?.takeIf { it.isNotEmpty() && it.size <= 3 }?.fold(0) { acc, n -> acc * 60 + n }

    private fun Boolean.toFloat() = if (this) 1f else 0f
    private fun Float?.orZero() = this ?: 0f

    // Feature credits and remaster tags stay one recording; live, remixes and the like don't.
    private val BRACKETS = Regex("""\((?:feat|ft|with|prod)[^)]*\)|\[(?:feat|ft)[^]]*]|\(?(?:\d{4} )?remaster(?:ed)?(?: \d{4})?\)?|- (?:\d{4} )?remaster(?:ed)?.*$""")
    private val NON_WORD = Regex("""[^\p{L}\p{N}]""")
    private val VARIANT = Regex("""\b(live|remix|rmx|sped up|slowed|reverb|nightcore|8d|karaoke|cover|acoustic version|bootleg|mashup|club version|club mix|extended mix|dub mix)\b|[-(\[][^-(\[]*\bmix\b[^)\]]*[)\]]?\s*$""")
    // Mixes, full albums and hour-long uploads: a playlist of its own, not a song.
    private val COMPILATION = Regex("""\s\|\s|\b\d+\s*(?:hours?|hrs?)\b|\b(?:full album|compilation|playlist|nonstop|non-stop|megamix|dj set|live set)\b|\bmix\s*(?:\||-|\d)""")
    private const val MIN_SECONDS = 70
    private const val MAX_SECONDS = 15 * 60
    private const val AVERAGE_SECONDS = 216
}

/** Puts the draft in an order that follows the requested energy. */
object Sequencer {
    fun order(brief: PlaylistBrief, tracks: List<DraftTrack>): List<DraftTrack> {
        if (tracks.size < 3) return tracks
        // A nudge by rank so near-equal energies keep the better songs earlier.
        val keyed = tracks.mapIndexed { i, t -> t to t.energy + i * 0.002f }
        val shaped = when (brief.energy) {
            EnergyCurve.STEADY -> tracks
            EnergyCurve.BUILD -> keyed.sortedBy { it.second }.map { it.first }
            EnergyCurve.WIND_DOWN -> keyed.sortedByDescending { it.second }.map { it.first }
            EnergyCurve.PEAK -> {
                val up = keyed.sortedBy { it.second }.map { it.first }
                val rise = up.filterIndexed { i, _ -> i % 3 != 2 }
                val fall = up.filterIndexed { i, _ -> i % 3 == 2 }.reversed()
                rise + fall
            }
        }
        return spreadArtists(shaped)
    }

    /** No artist twice in a row when another song can go between. */
    internal fun spreadArtists(list: List<DraftTrack>): List<DraftTrack> {
        val out = list.toMutableList()
        for (i in 1 until out.size) {
            if (PlaylistRanker.artistKey(out[i].song) != PlaylistRanker.artistKey(out[i - 1].song)) continue
            val j = (i + 1 until out.size).firstOrNull { PlaylistRanker.artistKey(out[it].song) != PlaylistRanker.artistKey(out[i - 1].song) }
                ?: continue
            out.add(i, out.removeAt(j))
        }
        return out
    }
}
