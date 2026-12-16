package app.ciel.haze.data.netease

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NeteaseClientTest {

    private class Fake(var body: String, var setCookies: List<String> = emptyList()) : NeteaseTransport {
        val urls = mutableListOf<String>()
        val cookies = mutableListOf<String>()
        override fun post(url: String, form: Map<String, String>, cookie: String): NeteaseResponse {
            urls += url; cookies += cookie
            return NeteaseResponse(body, setCookies)
        }
    }

    private fun client(fake: Fake, received: MutableList<List<String>> = mutableListOf()) =
        NeteaseClient(fake, cookie = { "MUSIC_U=abc" }, onCookies = { received += it })

    @Test
    fun code301IsSignedOut() {
        assertFailsWith<NeteaseError.SignedOut> { client(Fake("""{"code":301,"msg":"需要登录"}""")).dailySongs() }
    }

    @Test
    fun code405AndFrequentMessageAreThrottled() {
        assertFailsWith<NeteaseError.Throttled> { client(Fake("""{"code":405}""")).search("x") }
        assertFailsWith<NeteaseError.Throttled> { client(Fake("""{"code":400,"message":"操作频繁，请稍候再试"}""")).search("x") }
    }

    @Test
    fun code8821And462NeedVerification() {
        assertFailsWith<NeteaseError.NeedsVerification> { client(Fake("""{"code":8821}""")).search("x") }
        val e = assertFailsWith<NeteaseError.NeedsVerification> {
            client(Fake("""{"code":-462,"data":{"url":"https://st.music.163.com/verify"}}""")).search("x")
        }
        assertEquals("https://st.music.163.com/verify", e.url)
    }

    @Test
    fun regionBlockIsRegionBlocked() {
        assertFailsWith<NeteaseError.RegionBlocked> { client(Fake("""{"code":-460,"message":"Cheating"}""")).search("x") }
    }

    @Test
    fun qrCheckMapsCodes() {
        val fake = Fake("")
        val c = client(fake)
        fake.body = """{"code":800}"""; assertEquals(QrState.Expired, c.qrCheck("k"))
        fake.body = """{"code":801}"""; assertEquals(QrState.Waiting, c.qrCheck("k"))
        fake.body = """{"code":802,"nickname":"a"}"""; assertEquals(QrState.Scanned, c.qrCheck("k"))
        fake.body = """{"code":803}"""; assertEquals(QrState.Confirmed, c.qrCheck("k"))
    }

    @Test
    fun responseCookiesReachOnCookies() {
        val received = mutableListOf<List<String>>()
        val fake = Fake("""{"code":803}""", setCookies = listOf("MUSIC_U=new; Max-Age=1296000; Path=/"))
        client(fake, received).qrCheck("k")
        assertEquals(listOf(listOf("MUSIC_U=new; Max-Age=1296000; Path=/")), received)
    }

    @Test
    fun songUrlWithFreeTrialInfoIsTrial() {
        val url = client(Fake("""{"code":200,"data":[{"id":1,"url":"https://m.music.126.net/a.mp3","br":128000,"level":"standard","freeTrialInfo":{"start":0,"end":30}}]}""")).songUrl(1, "exhigh")
        assertTrue(url!!.trial)
    }

    @Test
    fun songUrlWithoutUrlIsNull() {
        assertNull(client(Fake("""{"code":200,"data":[{"id":1,"url":null,"br":0}]}""")).songUrl(1, "exhigh"))
    }

    @Test
    fun searchParsesCloudsearch() {
        val tracks = client(Fake(
            """{"code":200,"result":{"songs":[{"id":347230,"name":"海阔天空","ar":[{"name":"Beyond"}],"al":{"name":"乐与怒","picUrl":"http://p1.music.126.net/x.jpg"},"dt":326000}]}}""",
        )).search("海阔天空")
        assertEquals(listOf(NeteaseTrack(347230, "海阔天空", listOf("Beyond"), "乐与怒", 326000, "https://p1.music.126.net/x.jpg")), tracks)
    }

    @Test
    fun searchWithNoResultIsEmpty() {
        assertEquals(emptyList(), client(Fake("""{"code":200,"result":{}}""")).search("zzz"))
    }

    @Test
    fun accountWithoutProfileIsSignedOut() {
        assertNull(client(Fake("""{"code":200,"account":null,"profile":null}""")).account())
        val p = client(Fake("""{"code":200,"profile":{"userId":7,"nickname":"n","avatarUrl":"https://a","vipType":11}}""")).account()
        assertEquals(NeteaseProfile(7, "n", "https://a", vip = true), p)
    }

    @Test
    fun lyricPrefersBothFields() {
        val l = client(Fake("""{"code":200,"lrc":{"lyric":"[00:01.00]a"},"yrc":{"lyric":"[1000,500](1000,500,0)a"}}""")).lyric(1)
        assertEquals("[00:01.00]a", l.lrc)
        assertEquals("[1000,500](1000,500,0)a", l.yrc)
    }

    @Test
    fun bodyNeverInExceptionMessage() {
        val e = assertFailsWith<NeteaseError.Unexpected> {
            client(Fake("""{"code":502,"secret":"MUSIC_U=leak"}""")).search("x")
        }
        assertFalse(e.message.orEmpty().contains("MUSIC_U"))
        assertEquals(502, e.code)
    }

    @Test
    fun garbageBodyIsUnexpected() {
        assertFailsWith<NeteaseError.Unexpected> { client(Fake("<html>")).search("x") }
    }

    @Test
    fun eapiCallsGoToInterfaceHost() {
        val fake = Fake("""{"code":200,"data":[]}""")
        client(fake).songUrl(1, "lossless")
        assertTrue(fake.urls.single().startsWith("https://interface.music.163.com/eapi/"))
        assertTrue(fake.cookies.single().contains("MUSIC_U=abc"))
    }
}
