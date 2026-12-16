package app.ciel.haze.data.account

import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CielAccountTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun readsTheServersTokenAnswer() {
        val session = json.decodeFromString<CielSession>(
            """{"token":"t","expires_at":1700000000000,"user":{"id":"u1","name":"Ada","provider":"google"}}""",
        )
        assertEquals(CielSession("t", 1_700_000_000_000, CielUser("u1", "Ada", null, "google")), session)
        assertTrue(session.live(1_699_999_999_999))
        assertFalse(session.live(1_700_000_000_000))
    }

    @Test
    fun startUrlCarriesTheAppRedirectAndPkce() {
        val url = CielAccountContract.startUrl("https://srv.test/", "discord", "st ate", "abc_-")
        assertEquals(
            "https://srv.test/api/auth/discord/start?redirect_uri=ciel%3A%2F%2Fauth%2Fcallback" +
                "&state=st%20ate&code_challenge=abc_-&code_challenge_method=S256",
            url,
        )
    }

    @Test
    fun keepsOnlyKnownProviders() {
        assertEquals(listOf("google"), CielProviders(listOf("google", "myspace")).known)
    }

    @Test
    fun gateRunsAHeldActionOnceAfterSignIn() {
        var clock = 0L
        val gate = SignInGate(now = { clock })
        var runs = 0
        gate.hold("save favorites") { runs++ }
        clock = 60_000
        assertTrue(gate.resume())
        assertFalse(gate.resume())
        assertEquals(1, runs)
    }

    @Test
    fun gateDropsCancelledAndStaleActions() {
        var clock = 0L
        val gate = SignInGate(now = { clock }, ttlMs = 1_000)
        var runs = 0
        gate.hold("follow artists") { runs++ }
        gate.cancel()
        assertNull(gate.pending)
        gate.hold("follow artists") { runs++ }
        clock = 1_001
        assertFalse(gate.resume())
        assertEquals(0, runs)
    }
}
