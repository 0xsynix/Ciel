package app.ciel.haze.data.sources

import app.ciel.haze.data.ai.AiMusic
import app.ciel.haze.data.model.Song
import app.ciel.haze.data.stats.ListeningStats
import app.ciel.haze.data.stats.ReplayPeriod
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

object SourceFeeds {
    data class Row(val key: String, val title: String, val songs: List<Song>)

    data class Feeds(
        val home: List<Row> = emptyList(),
        val explore: List<Row> = emptyList(),
        val radio: List<Row> = emptyList(),
    )

    private val _feeds = MutableStateFlow(Feeds())
    val feeds = _feeds.asStateFlow()

    private val lock = Mutex()
    private var builtFor: List<String>? = null

    private const val ROW_SIZE = 15
    private const val SEARCH_TIMEOUT_MS = 12_000L
    private val FALLBACK_ARTISTS = listOf("Top hits", "New music")
    private val FALLBACK_GENRES = listOf("Pop", "Hip hop", "Rock")

    fun sources(): List<MusicSource> = SourceRegistry.active().filter { it.kind != SourceKind.YOUTUBE }

    suspend fun refresh(force: Boolean = false) = lock.withLock {
        val sources = sources()
        val ids = sources.map { it.configId }
        if (!force && ids == builtFor) return@withLock
        builtFor = ids
        if (sources.isEmpty()) {
            _feeds.value = Feeds()
            return@withLock
        }
        val taste = runCatching { ListeningStats.summary(ReplayPeriod.ALL_TIME) }.getOrNull()
        val artists = taste?.artists?.map { it.title }?.filter { it.isNotBlank() }.orEmpty().ifEmpty { FALLBACK_ARTISTS }.take(4)
        val genres = taste?.genres?.map { it.title }?.filter { it.isNotBlank() }.orEmpty().ifEmpty { FALLBACK_GENRES }.take(3)
        coroutineScope {
            val home = sources.flatMap { s -> artists.map { a -> async { row("home:${s.configId}:$a", "$a · ${s.displayName}", s, a) } } }
            val explore = sources.flatMap { s -> genres.map { g -> async { row("explore:${s.configId}:$g", "$g · ${s.displayName}", s, g) } } }
            val radio = sources.flatMap { s -> artists.take(3).map { a -> async { row("radio:${s.configId}:$a", "$a radio · ${s.displayName}", s, a, shuffle = true) } } }
            _feeds.value = Feeds(home.awaitAll().filterNotNull(), explore.awaitAll().filterNotNull(), radio.awaitAll().filterNotNull())
        }
    }

    suspend fun continuation(seed: Song, existing: List<Song>, limit: Int): List<Song> {
        val artist = seed.artist.split(',', '&', '•').first().trim().ifBlank { return emptyList() }
        val known = existing.mapTo(HashSet()) { it.videoId }
        return coroutineScope {
            sources().map { s -> async { search(s, artist) } }.awaitAll().flatten()
        }
            .filter { it.videoId !in known && it.videoId != seed.videoId }
            .distinctBy { it.videoId }
            .shuffled()
            .take(limit)
    }

    private suspend fun row(key: String, title: String, source: MusicSource, query: String, shuffle: Boolean = false): Row? {
        val songs = search(source, query).let { if (shuffle) it.shuffled() else it }.take(ROW_SIZE)
        return if (songs.isEmpty()) null else Row(key, title, songs)
    }

    private suspend fun search(source: MusicSource, query: String): List<Song> =
        withTimeoutOrNull(SEARCH_TIMEOUT_MS) { runCatching { source.search(query, ROW_SIZE * 2) }.getOrNull() }
            .orEmpty()
            .filterNot { it.isVideo || AiMusic.hides(it) }
            .distinctBy { it.videoId }
}
