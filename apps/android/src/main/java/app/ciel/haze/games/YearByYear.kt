package app.ciel.haze.games

import android.content.Context
import android.content.SharedPreferences
import app.ciel.haze.data.model.Song
import app.ciel.haze.data.spotify.LocalPlaylistStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.util.UUID

@Serializable
data class YbySong(
    val videoId: String,
    val title: String,
    val artist: String,
    val thumbnailUrl: String? = null,
    val durationText: String? = null,
    val artistId: String? = null,
    val albumId: String? = null,
    val albumName: String? = null,
    val isVideo: Boolean = false,
) {
    fun toSong() = Song(
        videoId = videoId, title = title, artist = artist, thumbnailUrl = thumbnailUrl, durationText = durationText,
        artistId = artistId, albumId = albumId, albumName = albumName, isVideo = isVideo,
    )

    companion object {
        fun of(s: Song) = YbySong(s.videoId, s.title, s.artist, s.thumbnailUrl, s.durationText, s.artistId, s.albumId, s.albumName, s.isVideo)
    }
}

@Serializable
data class YbyPick(val year: Int, val videoId: String, val at: Long)

@Serializable
data class YbySession(
    val id: String,
    val title: String,
    val startYear: Int,
    val endYear: Int,
    val perYear: Int,
    val genre: String = "",
    val playlistId: String? = null,
    val winners: Map<Int, YbySong> = emptyMap(),
    val candidates: Map<Int, List<YbySong>> = emptyMap(),
    val history: List<YbyPick> = emptyList(),
    val remotePlaylistId: String? = null,
) {
    val years: IntRange get() = startYear..endYear
    val total: Int get() = endYear - startYear + 1
    val nextYear: Int? get() = years.firstOrNull { it !in winners }
    val complete: Boolean get() = nextYear == null

    fun winnerSongs(): List<Song> = winners.toSortedMap().values.map { it.toSong() }
}

object YearByYear {

    const val MAX_SECONDS = 300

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

    fun pick(s: YbySession, year: Int, song: Song, now: Long): YbySession {
        require(year in s.years) { "$year is outside ${s.years}" }
        if (s.winners[year]?.videoId == song.videoId) return s
        return s.copy(
            winners = s.winners + (year to YbySong.of(song)),
            history = s.history + YbyPick(year, song.videoId, now),
        )
    }

    fun playlistSongs(s: YbySession, current: List<Song>): List<Song> {
        val everPicked = s.history.mapTo(HashSet()) { it.videoId } + s.winners.values.map { it.videoId }
        return s.winnerSongs() + current.filter { it.videoId !in everPicked }.distinctBy { it.videoId }
    }
}

object YearByYearStore {
    private const val PREF_NAME = "ciel_year_by_year"
    private const val KEY = "sessions_json"
    private val json = Json { ignoreUnknownKeys = true }

    private var prefs: SharedPreferences? = null
    private val _sessions = MutableStateFlow<List<YbySession>>(emptyList())
    val sessions = _sessions.asStateFlow()

    fun init(context: Context) {
        prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        _sessions.value = decode(prefs?.getString(KEY, null))
    }

    internal fun decode(raw: String?): List<YbySession> =
        raw?.let { runCatching { json.decodeFromString<List<YbySession>>(it) }.getOrNull() }.orEmpty()

    internal fun encode(list: List<YbySession>): String = json.encodeToString(list)

    fun get(id: String): YbySession? = _sessions.value.firstOrNull { it.id == id }

    fun create(title: String, startYear: Int, endYear: Int, perYear: Int, genre: String): YbySession {
        val playlist = LocalPlaylistStore.savePlaylist(title, emptyList())
        val session = YbySession(
            id = "yby_" + UUID.randomUUID(),
            title = title,
            startYear = minOf(startYear, endYear),
            endYear = maxOf(startYear, endYear),
            perYear = perYear.coerceAtLeast(2),
            genre = genre.trim(),
            playlistId = playlist.id,
        )
        write(listOf(session) + _sessions.value)
        return session
    }

    fun setCandidates(id: String, year: Int, songs: List<Song>) =
        update(id) { it.copy(candidates = it.candidates + (year to songs.map(YbySong::of))) }

    fun choose(id: String, year: Int, song: Song) {
        update(id) { YearByYear.pick(it, year, song, System.currentTimeMillis()) } ?: return
        repair(id)
    }

    fun repair(id: String) {
        val s = get(id) ?: return
        val existing = s.playlistId?.let(LocalPlaylistStore::getPlaylist)
        if (existing == null) {
            val made = LocalPlaylistStore.savePlaylist(s.title, s.winnerSongs())
            update(id) { it.copy(playlistId = made.id) }
        } else {
            val wanted = YearByYear.playlistSongs(s, existing.songs)
            if (wanted != existing.songs) LocalPlaylistStore.replaceSongs(existing.id, wanted)
        }
    }

    fun markSynced(id: String, remotePlaylistId: String) = update(id) { it.copy(remotePlaylistId = remotePlaylistId) }

    fun delete(id: String) {
        val s = get(id) ?: return
        if (!s.complete) s.playlistId?.let(LocalPlaylistStore::deletePlaylist)
        write(_sessions.value.filterNot { it.id == id })
    }

    private fun update(id: String, change: (YbySession) -> YbySession): YbySession? {
        val before = get(id) ?: return null
        val after = change(before)
        if (after != before) write(_sessions.value.map { if (it.id == id) after else it })
        return after
    }

    private fun write(list: List<YbySession>) {
        _sessions.value = list
        prefs?.edit()?.putString(KEY, encode(list))?.commit()
    }
}
