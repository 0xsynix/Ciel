package app.ciel.haze

import app.ciel.haze.data.model.Song
import app.ciel.haze.data.spotify.LocalPlaylistStore
import app.ciel.haze.games.YearByYear
import app.ciel.haze.games.YearByYearStore
import app.ciel.haze.games.YbySession
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class YearByYearTest {

    private val made = mutableListOf<YbySession>()

    @After
    fun tearDown() = made.forEach { s ->
        YearByYearStore.delete(s.id)
        s.playlistId?.let(LocalPlaylistStore::deletePlaylist)
        YearByYearStore.get(s.id)?.playlistId?.let(LocalPlaylistStore::deletePlaylist)
    }

    private fun song(id: String) = Song(videoId = id, title = id, artist = "A", thumbnailUrl = null)

    @Test
    fun songsOverFiveMinutesAreOutUnlessTheArtistIsALegend() {
        fun s(artist: String, length: String?) = Song(videoId = "v", title = "t", artist = artist, thumbnailUrl = null, durationText = length)
        assertTrue(YearByYear.fits(s("Nobody", "4:59")))
        assertTrue(YearByYear.fits(s("Nobody", "5:00")))
        assertFalse(YearByYear.fits(s("Nobody", "5:01")))
        assertFalse(YearByYear.fits(s("Nobody", "1:02:00")))
        assertTrue(YearByYear.fits(s("Michael Jackson", "5:57")))
        assertTrue(YearByYear.fits(s("Someone feat. Queen", "6:00")))
        assertTrue(YearByYear.fits(s("Nobody", null)))
        assertEquals(300, YearByYear.seconds("5:00"))
        assertNull(YearByYear.seconds("live"))
    }

    private fun start(from: Int = 2000, to: Int = 2002) =
        YearByYearStore.create("Year by Year — $from–$to", from, to, 10, "").also { made += it }

    private fun playlistIds(s: YbySession) =
        LocalPlaylistStore.getPlaylist(YearByYearStore.get(s.id)!!.playlistId!!)!!.songs.map { it.videoId }

    @Test
    fun `a new challenge gets its own empty playlist`() {
        val s = start()
        val playlist = LocalPlaylistStore.getPlaylist(s.playlistId!!)
        assertNotNull(playlist)
        assertEquals("Year by Year — 2000–2002", playlist!!.title)
        assertTrue(playlist.songs.isEmpty())
        assertEquals(2000, s.nextYear)
        assertEquals(3, s.total)
    }

    @Test
    fun `each pick lands in the playlist in year order`() {
        val s = start()
        YearByYearStore.choose(s.id, 2000, song("a"))
        assertEquals(listOf("a"), playlistIds(s))
        YearByYearStore.choose(s.id, 2001, song("b"))
        YearByYearStore.choose(s.id, 2002, song("c"))
        assertEquals(listOf("a", "b", "c"), playlistIds(s))
        assertTrue(YearByYearStore.get(s.id)!!.complete)
    }

    @Test
    fun `order follows the year, not the order of picks`() {
        val s = start()
        YearByYearStore.choose(s.id, 2002, song("c"))
        YearByYearStore.choose(s.id, 2000, song("a"))
        assertEquals(listOf("a", "c"), playlistIds(s))
        assertEquals(2001, YearByYearStore.get(s.id)!!.nextYear)
    }

    @Test
    fun `replacing a winner swaps its entry and keeps the history`() {
        val s = start()
        YearByYearStore.choose(s.id, 2000, song("a"))
        YearByYearStore.choose(s.id, 2001, song("b"))
        YearByYearStore.choose(s.id, 2000, song("z"))
        assertEquals(listOf("z", "b"), playlistIds(s))
        assertEquals(listOf("a", "b", "z"), YearByYearStore.get(s.id)!!.history.map { it.videoId })
    }

    @Test
    fun `repeating a pick or a resume never adds a song twice`() {
        val s = start()
        YearByYearStore.choose(s.id, 2000, song("a"))
        YearByYearStore.choose(s.id, 2000, song("a"))
        repeat(3) { YearByYearStore.repair(s.id) }
        assertEquals(listOf("a"), playlistIds(s))
        assertEquals(1, YearByYearStore.get(s.id)!!.history.size)
    }

    @Test
    fun `songs added by hand stay after the winners, and a removed winner comes back`() {
        val s = start()
        YearByYearStore.choose(s.id, 2000, song("a"))
        LocalPlaylistStore.addSong(LocalPlaylistStore.getPlaylist(s.playlistId!!)!!.browseId, song("extra"))
        LocalPlaylistStore.removeSong(LocalPlaylistStore.getPlaylist(s.playlistId)!!.browseId, song("a"))
        YearByYearStore.choose(s.id, 2001, song("b"))
        assertEquals(listOf("a", "b", "extra"), playlistIds(s))
    }

    @Test
    fun `a deleted playlist is made again rather than losing the pick`() {
        val s = start()
        YearByYearStore.choose(s.id, 2000, song("a"))
        LocalPlaylistStore.deletePlaylist(s.playlistId!!)
        YearByYearStore.choose(s.id, 2001, song("b"))
        assertEquals(listOf("a", "b"), playlistIds(s))
    }

    @Test
    fun `two challenges keep separate playlists`() {
        val first = start(1990, 1991)
        Thread.sleep(2)
        val second = start(1990, 1991)
        YearByYearStore.choose(first.id, 1990, song("a"))
        YearByYearStore.choose(second.id, 1990, song("b"))
        assertNotEquals(first.playlistId, second.playlistId)
        assertEquals(listOf("a"), playlistIds(first))
        assertEquals(listOf("b"), playlistIds(second))
    }

    @Test
    fun `deleting an unfinished challenge removes its playlist, a finished one keeps it`() {
        val unfinished = start(2000, 2001)
        YearByYearStore.choose(unfinished.id, 2000, song("a"))
        YearByYearStore.delete(unfinished.id)
        assertNull(LocalPlaylistStore.getPlaylist(unfinished.playlistId!!))

        Thread.sleep(2)
        val finished = start(2000, 2000)
        YearByYearStore.choose(finished.id, 2000, song("b"))
        YearByYearStore.delete(finished.id)
        assertNull(YearByYearStore.get(finished.id))
        assertNotNull(LocalPlaylistStore.getPlaylist(finished.playlistId!!))
    }

    @Test
    fun `a saved challenge reads back exactly after a restart`() {
        val s = start()
        YearByYearStore.setCandidates(s.id, 2000, listOf(song("a"), song("b")))
        YearByYearStore.choose(s.id, 2000, song("b"))
        YearByYearStore.markSynced(s.id, "PLremote")
        val saved = YearByYearStore.get(s.id)!!
        val restored = YearByYearStore.decode(YearByYearStore.encode(listOf(saved)))
        assertEquals(listOf(saved), restored)
        assertEquals(2001, restored.single().nextYear)
    }

    @Test
    fun `unreadable saved data starts empty instead of crashing`() {
        assertTrue(YearByYearStore.decode("{not json").isEmpty())
        assertTrue(YearByYearStore.decode(null).isEmpty())
    }

    @Test(expected = IllegalArgumentException::class)
    fun `a year outside the challenge is refused`() {
        YearByYear.pick(start(), 1999, song("a"), 0)
    }

    @Test
    fun `reversed years are put in order`() {
        val s = YearByYearStore.create("t", 2005, 2001, 10, "").also { made += it }
        assertEquals(2001, s.startYear)
        assertEquals(2005, s.endYear)
        assertFalse(s.complete)
    }
}
