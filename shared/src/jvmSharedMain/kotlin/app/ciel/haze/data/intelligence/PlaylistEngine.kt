package app.ciel.haze.data.intelligence

import app.ciel.haze.data.model.Song
import app.ciel.haze.data.sources.TrackMatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.max

enum class QueryKind { SONGS, PLAYLISTS, ARTIST_RADIO }

/** One question put to the catalogues, with the energy its words suggest. */
data class DiscoveryQuery(val text: String, val kind: QueryKind, val energy: Float?, val weight: Float)

/**
 * A catalogue Ciel can ask what music exists. Separate from playback: what a
 * provider returns still goes through the normal resolver when it plays.
 */
interface DiscoveryProvider {
    val id: String
    val label: String
    fun handles(kind: QueryKind): Boolean
    suspend fun discover(query: DiscoveryQuery, limit: Int): List<Song>
}

/** What Ciel knows about the listener's taste, all keyed by [TrackMatcher.normalize]d artist. */
data class TasteSnapshot(
    val artistAffinity: Map<String, Float> = emptyMap(),
    val knownTracks: Set<String> = emptySet(),
    val dislikedTracks: Set<String> = emptySet(),
    val dislikedArtists: Set<String> = emptySet(),
) {
    companion object { val EMPTY = TasteSnapshot() }
}

/** Closeness (0..1) of each text to the prompt, or null when no model is installed. */
fun interface SemanticScorer {
    suspend fun scores(prompt: String, texts: List<String>): FloatArray?
}

data class DraftTrack(
    val song: Song,
    val score: Float,
    val energy: Float,
    val provider: String,
    val reasons: List<String>,
    val locked: Boolean = false,
)

enum class ProviderStatus { SEARCHING, DONE, FAILED }

data class StudioProgress(
    val providers: Map<String, ProviderStatus>,
    val candidates: Int,
    val draft: List<DraftTrack>,
    val done: Boolean,
    /** How many songs short of the request the draft is, once [done]. */
    val shortfall: Int,
)

object QueryPlanner {
    /** A handful of complementary searches for [brief], best first. */
    fun plan(brief: PlaylistBrief): List<DiscoveryQuery> {
        val out = mutableListOf<DiscoveryQuery>()
        val moodEnergy = Lexicon.energyOf(brief.moods)
        // Two mood words at most: longer queries drift, and catalogues match them as titles.
        val scene = brief.moods.take(2).joinToString(" ")
        val era = brief.era?.let { " $it" }.orEmpty()
        val genres = brief.genres.ifEmpty { listOf("") }
        genres.take(MAX_GENRES).forEachIndexed { i, g ->
            val w = 1f - i * 0.08f
            // "Underground" stays out of the search text, where it matches artists named Underground; the ranker handles it.
            if (scene.isNotBlank()) out += DiscoveryQuery("$scene $g$era".clean(), QueryKind.PLAYLISTS, moodEnergy, w)
            if (g.isNotBlank()) {
                // Song search matches words against titles, so moods ("rainy") would find songs called "Rain".
                out += DiscoveryQuery("$g$era".clean(), QueryKind.SONGS, moodEnergy, w * 0.9f)
                out += DiscoveryQuery("$g$era".clean(), QueryKind.PLAYLISTS, moodEnergy, w * 0.75f)
            }
        }
        if (brief.energy != EnergyCurve.STEADY) {
            val g = brief.genres.firstOrNull() ?: scene
            out += DiscoveryQuery("mellow $g".clean(), QueryKind.PLAYLISTS, 0.2f, 0.7f)
            out += DiscoveryQuery("upbeat $g".clean(), QueryKind.PLAYLISTS, 0.8f, 0.7f)
        }
        brief.moods.drop(2).take(2).forEach { m ->
            out += DiscoveryQuery("$m ${brief.genres.firstOrNull().orEmpty()}".clean(), QueryKind.PLAYLISTS, Lexicon.energyOf(m), 0.6f)
        }
        brief.seedArtists.take(MAX_SEEDS).forEach { a ->
            out += DiscoveryQuery(a, QueryKind.ARTIST_RADIO, moodEnergy, 0.95f)
        }
        if (out.isEmpty() && brief.prompt.isNotBlank()) {
            out += DiscoveryQuery(brief.prompt.take(80), QueryKind.PLAYLISTS, null, 1f)
            out += DiscoveryQuery(brief.prompt.take(80), QueryKind.SONGS, null, 0.8f)
        }
        return out.filter { it.text.isNotBlank() }.distinctBy { it.kind to it.text.lowercase() }
    }

    private fun String.clean() = trim().replace(Regex("\\s+"), " ")
    private const val MAX_GENRES = 5
    private const val MAX_SEEDS = 4
}

/** Every place a candidate turned up. */
data class Hit(val query: DiscoveryQuery, val rank: Int, val provider: String)

class Candidate(val song: Song, val hits: MutableList<Hit> = mutableListOf())

/**
 * Asks every provider every query it handles, a few at a time, and redraws
 * the draft after each answer so the listener sees songs arrive.
 */
class PlaylistEngine(
    private val providers: List<DiscoveryProvider>,
    private val taste: TasteSnapshot = TasteSnapshot.EMPTY,
    private val semantic: SemanticScorer? = null,
    private val energies: Map<String, Float> = emptyMap(),
) {
    fun generate(
        brief: PlaylistBrief,
        locked: List<DraftTrack> = emptyList(),
        excluded: Set<String> = emptySet(),
    ): Flow<StudioProgress> = channelFlow {
        val queries = QueryPlanner.plan(brief)
        val pool = LinkedHashMap<String, Candidate>()
        val lock = Mutex()
        val status = providers.associate { it.id to ProviderStatus.SEARCHING }.toMutableMap()
        val gate = Semaphore(PARALLEL)
        val perQuery = (brief.songCount * 2 / queries.size.coerceAtLeast(1)).coerceIn(15, 40)

        suspend fun emit(done: Boolean, semanticScores: Map<String, Float>? = null) {
            val (count, draft) = lock.withLock {
                pool.size to PlaylistRanker.select(brief, pool.values.toList(), taste, semanticScores, energies, locked, excluded)
            }
            val ordered = Sequencer.order(brief, draft)
            send(StudioProgress(status.toMap(), count, ordered, done, if (done) max(0, brief.songCount - ordered.size) else 0))
        }

        val jobs = providers.map { provider ->
            launch {
                var failures = 0
                var asked = 0
                queries.filter { provider.handles(it.kind) }.forEach { q ->
                    asked++
                    val songs = gate.withPermit {
                        withTimeoutOrNull(QUERY_TIMEOUT_MS) { runCatching { provider.discover(q, perQuery) }.getOrNull() }
                    }
                    if (songs == null) failures++ else {
                        lock.withLock { songs.forEachIndexed { rank, s -> add(pool, s, Hit(q, rank, provider.id)) } }
                        emit(done = false)
                    }
                }
                status[provider.id] = if (asked > 0 && failures == asked) ProviderStatus.FAILED else ProviderStatus.DONE
            }
        }
        jobs.forEach { it.join() }
        val scores = semantic?.let { scorer -> scoreQueries(scorer, brief, queries) }
        emit(done = true, semanticScores = scores?.let { perSong(pool, it) })
    }

    private suspend fun scoreQueries(scorer: SemanticScorer, brief: PlaylistBrief, queries: List<DiscoveryQuery>): Map<String, Float>? {
        val texts = queries.map { it.text }
        val raw = runCatching { scorer.scores(brief.prompt, texts) }.getOrNull() ?: return null
        return texts.indices.associate { texts[it] to raw[it] }
    }

    /** A song is as close to the prompt as the best search that found it. */
    private fun perSong(pool: Map<String, Candidate>, byQuery: Map<String, Float>): Map<String, Float> =
        pool.mapValues { (_, c) -> c.hits.maxOf { byQuery[it.query.text] ?: 0f } }

    private fun add(pool: LinkedHashMap<String, Candidate>, song: Song, hit: Hit) {
        if (song.videoId.isBlank() || song.isPodcast) return
        val key = PlaylistRanker.identity(song)
        val existing = pool[key]
        if (existing == null) pool[key] = Candidate(song, mutableListOf(hit))
        else {
            existing.hits += hit
            // Prefer the audio release over a music video of the same recording.
            if (existing.song.isVideo && !song.isVideo) pool[key] = Candidate(song, existing.hits)
        }
    }

    private companion object {
        const val PARALLEL = 4
        const val QUERY_TIMEOUT_MS = 15_000L
    }
}

