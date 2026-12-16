package app.ciel.haze.ai

import android.content.Context
import app.ciel.haze.data.intelligence.PlaylistRanker
import app.ciel.haze.data.model.Song
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

/**
 * Explicit taste signals, kept apart from Replay so recommendations can learn
 * without changing anyone's listening totals. Lives in one small file on the
 * phone; the listener can clear it from Settings.
 */
object TasteFeedback {

    @Serializable
    enum class Kind { LIKE, DISLIKE, MORE_LIKE_THIS, LESS_LIKE_THIS, REMOVED_FROM_DRAFT, SAVED_DRAFT }

    @Serializable
    data class Event(val kind: Kind, val videoId: String, val artist: String, val at: Long)

    @Serializable
    private data class Store(val version: Int = 1, val events: List<Event> = emptyList())

    private val json = Json { ignoreUnknownKeys = true }
    private var file: File? = null
    @Volatile private var events: List<Event> = emptyList()

    fun init(context: Context) {
        val f = File(context.filesDir, "ai/feedback.json")
        file = f
        events = runCatching { json.decodeFromString<Store>(f.readText()).events }.getOrDefault(emptyList())
    }

    fun record(kind: Kind, song: Song) = record(kind, song.videoId, PlaylistRanker.artistKey(song))

    /** For a rating made where only the id is at hand; the artist is then unknown. */
    @Synchronized
    fun record(kind: Kind, videoId: String, artist: String = "") {
        events = (events + Event(kind, videoId, artist, System.currentTimeMillis()))
            .takeLast(MAX_EVENTS)
        save()
    }

    @Synchronized
    fun clear() { events = emptyList(); save() }

    fun count(): Int = events.size

    /** Songs disliked and not liked again since. */
    fun dislikedTracks(): Set<String> = latestByTrack().filterValues { it == Kind.DISLIKE || it == Kind.LESS_LIKE_THIS }.keys

    /** Artists with more pushes away than towards: one removal isn't a verdict, repeated ones are. */
    fun dislikedArtists(): Set<String> {
        val score = HashMap<String, Int>()
        events.filter { it.artist.isNotEmpty() }.forEach { e ->
            val d = when (e.kind) {
                Kind.DISLIKE, Kind.LESS_LIKE_THIS -> -2
                Kind.REMOVED_FROM_DRAFT -> -1
                Kind.LIKE, Kind.MORE_LIKE_THIS, Kind.SAVED_DRAFT -> 2
            }
            score.merge(e.artist, d, Int::plus)
        }
        return score.filterValues { it <= -3 }.keys
    }

    /** Artists pushed towards, 0..1, to add to listening affinity. */
    fun likedArtists(): Map<String, Float> = events
        .filter { it.artist.isNotEmpty() && (it.kind == Kind.LIKE || it.kind == Kind.MORE_LIKE_THIS) }
        .groupingBy { it.artist }.eachCount()
        .mapValues { (it.value / 3f).coerceAtMost(1f) }

    private fun latestByTrack(): Map<String, Kind> = events.associate { it.videoId to it.kind }

    private fun save() {
        val f = file ?: return
        runCatching {
            f.parentFile?.mkdirs()
            val tmp = File(f.parentFile, f.name + ".tmp")
            tmp.writeText(json.encodeToString(Store.serializer(), Store(events = events)))
            if (!tmp.renameTo(f)) { f.delete(); tmp.renameTo(f) }
        }
    }

    private const val MAX_EVENTS = 2_000
}
