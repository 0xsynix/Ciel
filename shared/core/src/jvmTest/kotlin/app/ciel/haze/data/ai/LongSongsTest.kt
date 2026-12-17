package app.ciel.haze.data.ai

import app.ciel.haze.data.model.Song
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LongSongsTest {
    private fun song(artist: String, length: String?) =
        Song(videoId = "v$artist$length", title = "t", artist = artist, thumbnailUrl = null, durationText = length)

    @AfterTest
    fun reset() {
        LongSongs.hideAll = false
    }

    @Test
    fun durationsParse() {
        assertEquals(300, LongSongs.seconds("5:00"))
        assertEquals(3720, LongSongs.seconds("1:02:00"))
        assertNull(LongSongs.seconds("live"))
    }

    @Test
    fun theToggleHidesLongSongsExceptLegendsEverywhereTheAiFilterRuns() {
        val long = song("Nobody", "6:10")
        val legend = song("Michael Jackson", "5:57")
        val short = song("Nobody", "3:20")
        assertFalse(AiMusic.hides(long))
        LongSongs.hideAll = true
        assertTrue(AiMusic.hides(long))
        assertFalse(AiMusic.hides(legend))
        assertFalse(AiMusic.hides(short))
        assertFalse(AiMusic.hides(song("Nobody", null)))
        assertEquals(listOf(legend, short), AiMusic.visible(listOf(long, legend, short)))
    }
}
