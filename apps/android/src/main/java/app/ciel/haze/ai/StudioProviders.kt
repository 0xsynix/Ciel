package app.ciel.haze.ai

import app.ciel.haze.data.YtMusicRepository
import app.ciel.haze.data.intelligence.DiscoveryProvider
import app.ciel.haze.data.intelligence.DiscoveryQuery
import app.ciel.haze.data.intelligence.PlaylistRanker
import app.ciel.haze.data.intelligence.QueryKind
import app.ciel.haze.data.intelligence.TasteSnapshot
import app.ciel.haze.data.model.BrowseType
import app.ciel.haze.data.model.SearchFilter
import app.ciel.haze.data.model.SearchResult
import app.ciel.haze.data.model.Song
import app.ciel.haze.data.sources.MusicSource
import app.ciel.haze.data.sources.SourceKind
import app.ciel.haze.data.sources.SourceRegistry
import app.ciel.haze.data.stats.ListeningStats
import app.ciel.haze.data.stats.ReplayPeriod
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

/** YouTube Music's song search. */
object YtSongProvider : DiscoveryProvider {
    override val id = "ytm-songs"
    override val label = "YouTube Music songs"
    override fun handles(kind: QueryKind) = kind == QueryKind.SONGS
    override suspend fun discover(query: DiscoveryQuery, limit: Int): List<Song> =
        YtMusicRepository.search(query.text, SearchFilter.SONGS).getOrThrow().songs().take(limit)
}

/**
 * Community and editorial playlists for the query, opened and read: people
 * have already gathered songs around most vibes, which plain song search
 * can't see.
 */
object YtPlaylistProvider : DiscoveryProvider {
    override val id = "ytm-playlists"
    override val label = "YouTube Music playlists"
    override fun handles(kind: QueryKind) = kind == QueryKind.PLAYLISTS
    override suspend fun discover(query: DiscoveryQuery, limit: Int): List<Song> = coroutineScope {
        val lists = YtMusicRepository.search(query.text, SearchFilter.PLAYLISTS).getOrThrow()
            .filterIsInstance<SearchResult.Browse>()
            .filter { it.item.type == BrowseType.PLAYLIST }
            .take(PLAYLISTS_PER_QUERY)
        val each = (limit / lists.size.coerceAtLeast(1)).coerceAtLeast(8)
        val pages = lists.map { b ->
            async { YtMusicRepository.browseSongs(b.item.browseId).getOrNull()?.songs.orEmpty().shuffled().take(each) }
        }.awaitAll()
        // Interleaved so no single playlist sets the tone.
        val out = mutableListOf<Song>()
        for (i in 0 until pages.maxOfOrNull { it.size }.orZero()) pages.forEach { p -> p.getOrNull(i)?.let(out::add) }
        out.take(limit)
    }

    private fun Int?.orZero() = this ?: 0
    private const val PLAYLISTS_PER_QUERY = 2
}

/** A reference artist's song, then YouTube Music's radio from it. */
object YtArtistRadioProvider : DiscoveryProvider {
    override val id = "ytm-radio"
    override val label = "YouTube Music radio"
    override fun handles(kind: QueryKind) = kind == QueryKind.ARTIST_RADIO
    override suspend fun discover(query: DiscoveryQuery, limit: Int): List<Song> {
        val wanted = query.text.lowercase()
        val seed = YtMusicRepository.search(query.text, SearchFilter.SONGS).getOrThrow().songs()
            .firstOrNull { it.artist.lowercase().contains(wanted) } ?: return emptyList()
        return YtMusicRepository.radio(seed.videoId).getOrThrow().take(limit)
    }
}

/** One of the listener's own sources (an addon, a server), searched like the search box would. */
class MusicSourceProvider(private val source: MusicSource) : DiscoveryProvider {
    override val id = "source-${source.configId}"
    override val label = source.displayName
    override fun handles(kind: QueryKind) = kind == QueryKind.SONGS
    override suspend fun discover(query: DiscoveryQuery, limit: Int): List<Song> = source.search(query.text, limit)

    companion object {
        /** The searchable sources besides YouTube itself, which the providers above cover. */
        fun active(): List<DiscoveryProvider> =
            SourceRegistry.active().filter { it.kind != SourceKind.YOUTUBE }.map(::MusicSourceProvider)
    }
}

private fun List<SearchResult>.songs(): List<Song> = mapNotNull {
    when (it) {
        is SearchResult.TopTrack -> it.song
        is SearchResult.Track -> it.song
        is SearchResult.Browse -> null
    }
}

/** What this phone's listening says about taste: artists by share of plays, and songs already heard. */
suspend fun localTaste(): TasteSnapshot {
    val summary = runCatching { ListeningStats.summary(ReplayPeriod.ALL_TIME) }.getOrNull() ?: return TasteSnapshot.EMPTY
    val top = summary.songs.maxOfOrNull { it.plays }?.toFloat()?.coerceAtLeast(1f) ?: 1f
    val affinity = HashMap<String, Float>()
    summary.songs.forEach { r ->
        val key = PlaylistRanker.artistKey(r.song)
        affinity[key] = maxOf(affinity[key] ?: 0f, (r.plays / top).coerceIn(0f, 1f))
    }
    TasteFeedback.likedArtists().forEach { (k, v) -> affinity[k] = maxOf(affinity[k] ?: 0f, v) }
    return TasteSnapshot(
        artistAffinity = affinity,
        knownTracks = summary.songs.map { it.song.videoId }.toSet(),
        dislikedTracks = TasteFeedback.dislikedTracks(),
        dislikedArtists = TasteFeedback.dislikedArtists(),
    )
}
