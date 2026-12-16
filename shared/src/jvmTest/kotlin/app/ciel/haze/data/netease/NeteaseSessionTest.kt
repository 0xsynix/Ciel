package app.ciel.haze.data.netease

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class NeteaseSessionTest {

    @Test
    fun rotateKeepsUntouchedCookiesAndReplacesUpdated() {
        val s = NeteaseSession(mapOf("MUSIC_U" to "old", "__csrf" to "c"))
            .rotate(listOf("MUSIC_U=new; Max-Age=1296000; Expires=Wed, 30 Dec 2026 10:00:00 GMT; Path=/; HTTPOnly"))
        assertEquals(mapOf("MUSIC_U" to "new", "__csrf" to "c"), s.cookies)
    }

    @Test
    fun rotateDropsCookieWithMaxAgeZero() {
        val s = NeteaseSession(mapOf("MUSIC_U" to "old", "__csrf" to "c"))
            .rotate(listOf("MUSIC_U=; Max-Age=0; Path=/"))
        assertEquals(mapOf("__csrf" to "c"), s.cookies)
        assertFalse(s.signedIn)
    }

    @Test
    fun onlyAllowListedCookiesKept() {
        val s = NeteaseSession().rotate(listOf("MUSIC_U=u; Path=/", "JSESSIONID-WYYY=x; Path=/", "NMTID=n; Path=/"))
        assertEquals(setOf("MUSIC_U", "NMTID"), s.cookies.keys)
        assertTrue(s.signedIn)
    }

    @Test
    fun headerAlwaysCarriesTheClientFields() {
        val header = NeteaseSession(mapOf("MUSIC_U" to "u")).header()
        assertTrue("MUSIC_U=u" in header)
        assertTrue("os=pc" in header)
    }

    @Test
    fun encodeDecodeRoundTrips() {
        val s = NeteaseSession(mapOf("MUSIC_U" to "u=1;x", "__csrf" to "c"))
        assertEquals(s, NeteaseSession.decode(s.encode()))
    }

    @Test
    fun decodeOfGarbageIsSignedOut() {
        assertFalse(NeteaseSession.decode("not json").signedIn)
        assertFalse(NeteaseSession.decode(null).signedIn)
    }
}

class NeteaseCsrfTest {
    @Test
    fun csrfComesFromTheSessionCookie() {
        val header = NeteaseSession(mapOf("MUSIC_U" to "u", "__csrf" to "abc123")).header()
        kotlin.test.assertEquals("abc123", NeteaseClient.csrfOf(header))
        kotlin.test.assertEquals("", NeteaseClient.csrfOf(NeteaseSession().header()))
    }
}
