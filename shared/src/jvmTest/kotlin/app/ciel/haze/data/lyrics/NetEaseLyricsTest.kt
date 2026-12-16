package app.ciel.haze.data.lyrics

import app.ciel.haze.data.netease.NeteaseLyric
import app.ciel.haze.data.netease.NeteaseTrack
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NetEaseLyricsTest {

    private fun track(id: Long, ms: Long) = NeteaseTrack(id, "t", listOf("a"), null, ms, null)

    @Test
    fun pickPrefersDurationWithinThreeSeconds() {
        val picked = NetEaseLyrics.pick(listOf(track(1, 200_000), track(2, 181_500), track(3, 180_200)), 180_000)
        assertEquals(3L, picked?.id)
    }

    @Test
    fun pickRefusesWhenNothingIsCloseEnough() {
        assertNull(NetEaseLyrics.pick(listOf(track(1, 200_000)), 180_000))
    }

    @Test
    fun yrcPreferredOverLrc() {
        val lines = NetEaseLyrics.lines(NeteaseLyric(
            lrc = "[00:01.00]plain line",
            yrc = "{\"t\":0,\"c\":[{\"tx\":\"作词: x\"}]}\n[1000,900](1000,400,0)Hel(1400,500,0)lo",
        ))!!
        assertEquals("Hello", lines.single().text)
        assertTrue(lines.single().words.size >= 1)
    }

    @Test
    fun lrcUsedWhenNoYrc() {
        val lines = NetEaseLyrics.lines(NeteaseLyric(lrc = "[00:01.00]plain line\n[00:03.50]second", yrc = null))!!
        assertEquals(listOf("plain line", "second"), lines.map { it.text })
    }

    @Test
    fun emptyLyricIsNull() {
        assertNull(NetEaseLyrics.lines(NeteaseLyric(null, null)))
    }
}
