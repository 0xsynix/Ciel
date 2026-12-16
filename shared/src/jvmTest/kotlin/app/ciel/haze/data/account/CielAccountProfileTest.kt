package app.ciel.haze.data.account

import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class CielAccountProfileTest {
    private val server = MockWebServer().apply { start() }
    private val client = CielAccountClient(server.url("/").toString().trimEnd('/'))
    private val session = CielSession("tok", Long.MAX_VALUE, CielUser("u1", "Name", provider = "google"))

    @AfterTest fun stop() = server.shutdown()

    @Test
    fun getProfileReadsBodyAndUpdatedAt() {
        server.enqueue(MockResponse().setBody("""{"version":1,"values":{}}""").setHeader("X-Ciel-Updated-At", "1234"))
        assertEquals("""{"version":1,"values":{}}""" to 1234L, client.getProfile(session))
        val req = server.takeRequest()
        assertEquals("GET", req.method)
        assertEquals("/api/me/profile", req.path)
        assertEquals("Bearer tok", req.getHeader("Authorization"))
    }

    @Test
    fun noStoredProfileIsNull() {
        server.enqueue(MockResponse().setResponseCode(204))
        assertNull(client.getProfile(session))
    }

    @Test
    fun putProfileSendsJsonAndReturnsUpdatedAt() {
        server.enqueue(MockResponse().setBody("""{"updated_at":5678}"""))
        assertEquals(5678L, client.putProfile(session, """{"version":1}"""))
        val req = server.takeRequest()
        assertEquals("PUT", req.method)
        assertEquals("""{"version":1}""", req.body.readUtf8())
        assertEquals("application/json; charset=utf-8", req.getHeader("Content-Type"))
    }

    @Test
    fun signedOutThrows() {
        server.enqueue(MockResponse().setResponseCode(401))
        assertFailsWith<SignedOutException> { client.getProfile(session) }
    }
}
