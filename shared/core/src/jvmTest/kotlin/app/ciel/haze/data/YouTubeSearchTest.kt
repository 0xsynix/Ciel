package app.ciel.haze.data

import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class YouTubeSearchTest {
    @Test fun parsesVideosAndSkipsInvalidOrDuplicateRows() {
        val page = Json.parseToJsonElement("""{"contents":[
            {"videoRenderer":{"videoId":"abcdefghijk","title":{"runs":[{"text":"Moon "},{"text":"landing"}]},
                "ownerText":{"simpleText":"NASA"},"lengthText":{"simpleText":"12:34"}}},
            {"videoRenderer":{"videoId":"abcdefghijk","title":{"simpleText":"Duplicate"}}},
            {"videoRenderer":{"videoId":"bad","title":{"simpleText":"Invalid"}}}
        ]}""")
        val songs = YouTubeSearch.parse(page)
        assertEquals(1, songs.size)
        assertEquals("Moon landing", songs.single().title)
        assertEquals("NASA", songs.single().artist)
        assertEquals("12:34", songs.single().durationText)
        assertTrue(songs.single().isVideo)
    }
}
