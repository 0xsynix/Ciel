package app.ciel.haze.data.ai

import app.ciel.haze.data.model.HomeFeed
import app.ciel.haze.data.model.HomeShelf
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

    fun nameSaysAi(vararg texts: String?): Boolean = texts.any { it != null && NAME_SIGNS.containsMatchIn(it) }

    fun hides(videoId: String?, vararg texts: String?): Boolean {
        if (videoId != null && videoId in reported) return true
        if (!hideAll) return false
        return (videoId != null && videoId in labeled) || nameSaysAi(*texts)
    }

    fun hides(song: Song): Boolean = hides(song.videoId, song.title, song.artist, song.albumName)

    fun hides(item: ShelfItem): Boolean = hides(item.videoId, item.title, item.subtitle)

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
