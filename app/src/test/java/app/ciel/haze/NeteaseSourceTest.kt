package app.ciel.haze

import app.ciel.haze.data.netease.NeteaseClient
import app.ciel.haze.data.netease.NeteaseResponse
import app.ciel.haze.data.sources.NeteaseSource
import app.ciel.haze.data.sources.SourceConfig
import app.ciel.haze.data.sources.SourceHealth
import app.ciel.haze.data.sources.SourceKind
import app.ciel.haze.data.sources.SourceRegistry
import app.ciel.haze.data.sources.StreamRequest
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NeteaseSourceTest {

    private val config = SourceConfig(id = "ne", kind = SourceKind.NETEASE)

    private fun source(body: String, signedIn: Boolean = true) = NeteaseSource(
        config,
        client = { NeteaseClient({ _, _, _ -> NeteaseResponse(body, emptyList()) }, cookie = { "" }, onCookies = {}) },
        signedIn = { signedIn },
    )

    @Test
    fun levelForMapsEachRequest() {
        assertEquals("lossless", NeteaseSource.levelFor(StreamRequest.Lossless))
        assertEquals("standard", NeteaseSource.levelFor(StreamRequest.Capped(128)))
        assertEquals("exhigh", NeteaseSource.levelFor(StreamRequest.Capped(320)))
        assertEquals("exhigh", NeteaseSource.levelFor(StreamRequest.Best))
    }

    @Test
    fun trialUrlIsAMiss() = runBlocking {
        val s = source("""{"code":200,"data":[{"id":1,"url":"https://m.music.126.net/a.mp3","br":128000,"level":"standard","freeTrialInfo":{"start":0,"end":30}}]}""")
        assertNull(s.stream("1", StreamRequest.Best))
    }

    @Test
    fun nullUrlIsAMiss() = runBlocking {
        assertNull(source("""{"code":200,"data":[{"id":1,"url":null}]}""").stream("1", StreamRequest.Best))
    }

    @Test
    fun losslessAskedButLossyGivenIsAMiss() = runBlocking {
        val s = source("""{"code":200,"data":[{"id":1,"url":"https://m.music.126.net/a.mp3","br":320000,"level":"exhigh"}]}""")
        assertNull(s.stream("1", StreamRequest.Lossless))
    }

    @Test
    fun flacStreamCarriesFormat() = runBlocking {
        val s = source("""{"code":200,"data":[{"id":1,"url":"http://m.music.126.net/a.flac?x=1","br":999000,"level":"lossless"}]}""")
        val stream = s.stream("1", StreamRequest.Lossless)!!
        assertTrue(stream.url.startsWith("https://"))
        assertEquals("flac", stream.format.codec)
        assertEquals(999, stream.format.kbps)
    }

    @Test
    fun signedOutHealthIsRejectedWithoutAsking() = runBlocking {
        assertTrue(source("never read", signedIn = false).health() is SourceHealth.Rejected)
    }

    @Test
    fun expiredSessionHealthIsRejected() = runBlocking {
        assertTrue(source("""{"code":301}""").health() is SourceHealth.Rejected)
        assertTrue(source("""{"code":200,"profile":null}""").health() is SourceHealth.Rejected)
    }

    @Test
    fun regionBlockedAndThrottledHealthAreUnreachable() = runBlocking {
        assertTrue(source("""{"code":-460,"message":"Cheating"}""").health() is SourceHealth.Unreachable)
        assertTrue(source("""{"code":405}""").health() is SourceHealth.Unreachable)
    }

    @Test
    fun signedInHealthNamesTheAccount() = runBlocking {
        val h = source("""{"code":200,"profile":{"userId":7,"nickname":"neo","vipType":0}}""").health()
        assertEquals(SourceHealth.Ok("neo"), h)
    }

    @Test
    fun searchTagsSongsWithThisSourcesId() = runBlocking {
        val songs = source("""{"code":200,"result":{"songs":[{"id":5,"name":"T","ar":[{"name":"A"},{"name":"B"}],"al":{"name":"L","picUrl":"http://p.jpg"},"dt":185000}]}}""")
            .search("T")
        val song = songs.single()
        assertEquals(SourceRegistry.trackKey("ne", "5"), song.videoId)
        assertEquals("A, B", song.artist)
        assertEquals("3:05", song.durationText)
        assertEquals("https://p.jpg", song.thumbnailUrl)
        assertFalse(song.title.isBlank())
    }

    @Test
    fun neteaseIsOptIn() {
        assertFalse(SourceConfig(kind = SourceKind.NETEASE).enabled)
    }
}
