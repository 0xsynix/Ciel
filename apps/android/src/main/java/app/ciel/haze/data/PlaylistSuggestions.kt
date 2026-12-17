package app.ciel.haze.data

import app.ciel.haze.data.model.Song
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import java.util.Locale
import kotlin.random.Random

object PlaylistSuggestions {

    const val MAX = 10

    private const val SEEDS = 3

    private const val YOUTUBE_ID_LENGTH = 11

    suspend fun pick(
        playlist: List<Song>,
        random: Random = Random.Default,
        radio: suspend (videoId: String) -> List<Song>?,
    ): List<Song> {
        val seeds = seeds(playlist, random)
        if (seeds.isEmpty()) return emptyList()
        val stations = coroutineScope {
            seeds.map { seed -> async { radio(seed.videoId).orEmpty() } }.awaitAll()
        }
        return merge(stations, playlist)
    }

    fun seeds(playlist: List<Song>, random: Random = Random.Default): List<Song> {
        val playable = playlist
            .filter { it.localUri == null && !it.isPodcast && it.videoId.length == YOUTUBE_ID_LENGTH }
            .distinctBy { it.videoId }
        if (playable.isEmpty()) return emptyList()
        val newest = playable.last()
        return listOf(newest) + playable.dropLast(1).shuffled(random).take(SEEDS - 1)
    }

    fun merge(stations: List<List<Song>>, playlist: List<Song>): List<Song> {
        val ids = playlist.mapTo(HashSet()) { it.videoId }
        val names = playlist.mapTo(HashSet()) { nameOf(it) }
        val out = ArrayList<Song>(MAX)
        val longest = stations.maxOfOrNull { it.size } ?: 0
        for (i in 0 until longest) {
            for (station in stations) {
                val song = station.getOrNull(i) ?: continue
                if (song.isVideo || song.isPodcast) continue
                if (!ids.add(song.videoId) || !names.add(nameOf(song))) continue
                out += song
                if (out.size == MAX) return out
            }
        }
        return out
    }

    private fun nameOf(song: Song): String {
        val title = song.title.lowercase(Locale.ROOT).substringBefore(" (").substringBefore(" [").trim()
        val artist = song.artist.lowercase(Locale.ROOT)
            .split(",", " & ", " x ", " feat", " ft.").first().trim()
        return "$title|$artist"
    }
}
