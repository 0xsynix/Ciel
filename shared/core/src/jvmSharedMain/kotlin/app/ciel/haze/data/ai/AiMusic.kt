package app.ciel.haze.data.ai

import app.ciel.haze.data.model.HomeFeed
import app.ciel.haze.data.model.HomeShelf
import app.ciel.haze.data.model.SearchResult
import app.ciel.haze.data.model.ShelfItem
import app.ciel.haze.data.model.Song
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

object AiMusic {
    private const val MADE_WITH_AI_ARTICLE = "answer/15447836"
    private const val DISCLOSURE_KEY = "howThisWasMadeSectionViewModel"
    private val NAME_SIGNS = Regex(
        """(?i)\b(ai[- ]?(generated|cover|covers|song|songs|music|version|remix|vocals?)|made with ai|suno(\s?ai)?|udio)\b""",
    )

    private val YOUTUBE_ID = Regex("[A-Za-z0-9_-]{11}")

    fun isYouTubeId(id: String): Boolean = YOUTUBE_ID.matches(id)

    @Volatile var hideAll: Boolean = false
    @Volatile var reported: Set<String> = emptySet()
    @Volatile var labeled: Set<String> = emptySet()
    @Volatile var blockedArtists: Set<String> = emptySet()

    private val NAME_SPLIT = Regex("""\s*(?:•|·|,|&|\bfeat\.?|\bft\.?)\s*""", RegexOption.IGNORE_CASE)

    fun artistKeys(song: Song): Set<String> = buildSet {
        song.artistId?.takeIf { it.isNotBlank() }?.let(::add)
        song.artists.forEach { ref ->
            ref.browseId?.takeIf { it.isNotBlank() }?.let(::add)
            nameKey(ref.name)?.let(::add)
        }
        if (song.artists.isEmpty()) song.artist.split(NAME_SPLIT).mapNotNullTo(this, ::nameKey)
    }

    private fun nameKey(name: String): String? = name.trim().lowercase().takeIf { it.isNotEmpty() }?.let { "name:$it" }

    private fun blockedName(text: String?): Boolean =
        text != null && blockedArtists.isNotEmpty() && text.split(NAME_SPLIT).any { nameKey(it) in blockedArtists }

    fun nameSaysAi(vararg texts: String?): Boolean = texts.any { it != null && NAME_SIGNS.containsMatchIn(it) }

    fun hides(videoId: String?, vararg texts: String?): Boolean {
        if (videoId != null && videoId in reported) return true
        if (!hideAll) return false
        return (videoId != null && videoId in labeled) || nameSaysAi(*texts)
    }

    fun hides(song: Song): Boolean =
        LongSongs.hides(song) || artistKeys(song).any { it in blockedArtists } || hides(song.videoId, song.title, song.artist, song.albumName)

    fun hides(item: ShelfItem): Boolean =
        item.browseId in blockedArtists || blockedName(item.subtitle) ||
            (item.browseId?.startsWith("UC") == true && blockedName(item.title)) ||
            hides(item.videoId, item.title, item.subtitle)

    fun hides(result: SearchResult): Boolean = when (result) {
        is SearchResult.TopTrack -> hides(result.song)
        is SearchResult.Track -> hides(result.song)
        is SearchResult.Browse -> result.item.browseId in blockedArtists ||
            blockedName(result.item.subtitle) ||
            (result.item.type == app.ciel.haze.data.model.BrowseType.ARTIST && blockedName(result.item.title)) ||
            (hideAll && nameSaysAi(result.item.title, result.item.subtitle))
    }

    fun visibleResults(results: List<SearchResult>): List<SearchResult> = results.filterNot(::hides)

    fun visible(songs: List<Song>): List<Song> = songs.filterNot(::hides)

    fun visibleShelves(shelves: List<HomeShelf>): List<HomeShelf> = shelves.mapNotNull { shelf ->
        val items = shelf.items.filterNot(::hides)
        if (items.isEmpty() && shelf.items.isNotEmpty()) null else shelf.copy(items = items)
    }

    fun visible(feed: HomeFeed): HomeFeed = feed.copy(shelves = visibleShelves(feed.shelves))

    fun youtubeSaysAi(next: JsonElement): Boolean = when (next) {
        is JsonObject -> next.entries.any { (key, value) ->
            if (key == DISCLOSURE_KEY) MADE_WITH_AI_ARTICLE in value.toString() else youtubeSaysAi(value)
        }
        is JsonArray -> next.any(::youtubeSaysAi)
        else -> false
    }
}
