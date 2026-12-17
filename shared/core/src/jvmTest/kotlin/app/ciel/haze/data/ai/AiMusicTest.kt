package app.ciel.haze.data.ai

import app.ciel.haze.data.model.HomeFeed
import app.ciel.haze.data.model.ArtistRef
import app.ciel.haze.data.model.BrowseItem
import app.ciel.haze.data.model.BrowseType
import app.ciel.haze.data.model.HomeShelf
import app.ciel.haze.data.model.SearchResult
import app.ciel.haze.data.model.ShelfItem
import app.ciel.haze.data.model.Song
import kotlinx.serialization.json.Json
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AiMusicTest {

    @AfterTest
    fun reset() {
        AiMusic.hideAll = false
        AiMusic.reported = emptySet()
        AiMusic.labeled = emptySet()
        AiMusic.blockedArtists = emptySet()
    }

    private fun next(header: String, article: String) = Json.parseToJsonElement(
        """{"engagementPanels":[{"engagementPanelSectionListRenderer":{"content":{"structuredDescriptionContentRenderer":{"items":[
        {"howThisWasMadeSectionViewModel":{"sectionTitle":{"content":"How this was made"},
        "bodyText":{"content":"x","commandRuns":[{"onTap":{"innertubeCommand":{"urlEndpoint":{"url":"//support.google.com/youtube/$article?hl=de"}}}}]},
        "bodyHeader":{"content":"$header"}}}]}}}}]}""",
    )

    private fun song(id: String, title: String = "Song", artist: String = "Band") =
        Song(videoId = id, title = title, artist = artist, thumbnailUrl = null)

    @Test
    fun `youtube made with ai label is found in any language`() {
        assertTrue(AiMusic.youtubeSaysAi(next("Mit KI erstellt", "answer/15447836")))
    }

    @Test
    fun `auto dubbed disclosure is not ai music`() {
        assertFalse(AiMusic.youtubeSaysAi(next("Auto-dubbed", "answer/15569972")))
        assertFalse(AiMusic.youtubeSaysAi(Json.parseToJsonElement("""{"contents":{}}""")))
    }

    @Test
    fun `reported songs are hidden even with the toggle off`() {
        AiMusic.reported = setOf("aaaaaaaaaaa")
        assertTrue(AiMusic.hides(song("aaaaaaaaaaa")))
        assertFalse(AiMusic.hides(song("bbbbbbbbbbb", title = "Suno AI cover")))
    }

    @Test
    fun `toggle hides labeled and ai named songs but not ordinary names`() {
        AiMusic.hideAll = true
        AiMusic.labeled = setOf("ccccccccccc")
        assertTrue(AiMusic.hides(song("ccccccccccc")))
        assertTrue(AiMusic.hides(song("ddddddddddd", title = "Yesterday (AI Cover)")))
        assertTrue(AiMusic.hides(song("eeeeeeeeeee", artist = "Suno")))
        assertFalse(AiMusic.hides(song("fffffffffff", title = "Ai Otsuka - Sakuranbo", artist = "Ai Otsuka")))
        assertFalse(AiMusic.hides(song("ggggggggggg", title = "Said I Love You", artist = "Maids")))
    }

    @Test
    fun `home shelves lose hidden items and shelves left empty`() {
        AiMusic.reported = setOf("aaaaaaaaaaa", "bbbbbbbbbbb")
        fun item(id: String) = ShelfItem(title = id, subtitle = "", thumbnailUrl = null, videoId = id, browseId = null)
        val feed = HomeFeed(
            shelves = listOf(
                HomeShelf("Mixed", listOf(item("aaaaaaaaaaa"), item("ccccccccccc"))),
                HomeShelf("Only AI", listOf(item("bbbbbbbbbbb"))),
            ),
            continuation = "next",
        )
        val shown = AiMusic.visible(feed)
        assertEquals(listOf("Mixed"), shown.shelves.map { it.title })
        assertEquals(listOf("ccccccccccc"), shown.shelves.single().items.map { it.videoId })
        assertEquals("next", shown.continuation)
    }

    @Test
    fun `a reported song blocks its artist's whole catalog`() {
        val reported = Song(
            videoId = "aaaaaaaaaaa", title = "One", artist = "Velvet Bot", thumbnailUrl = null,
            artists = listOf(ArtistRef("Velvet Bot", "UCvelvet")),
        )
        AiMusic.blockedArtists = AiMusic.artistKeys(reported)
        assertTrue(AiMusic.hides(song("bbbbbbbbbbb", title = "Two", artist = "Velvet Bot")))
        assertTrue(AiMusic.hides(song("ccccccccccc", artist = "Someone, Velvet Bot")))
        assertFalse(AiMusic.hides(song("ddddddddddd", artist = "Velvet Underground")))
        assertTrue(AiMusic.hides(ShelfItem("Three", "Song • Velvet Bot • 2:01", null, "eeeeeeeeeee", null)))
        val results = listOf(
            SearchResult.Browse(BrowseItem("UCvelvet", "Velvet Bot", "Artist", null, BrowseType.ARTIST)),
            SearchResult.Browse(BrowseItem("MPREb_x", "Album", "Album • Velvet Bot • 2026", null, BrowseType.ALBUM)),
            SearchResult.Track(song("fffffffffff", artist = "Real Band")),
        )
        assertEquals(listOf("fffffffffff"), AiMusic.visibleResults(results).map { (it as SearchResult.Track).song.videoId })
    }
}
