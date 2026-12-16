package app.ciel.haze.data.account

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/*
 * The Ciel account contract for the Kotlin apps (the TypeScript twin is
 * Ciel-Desktop shared/src/account.ts; the server is server/accounts). Field names
 * follow the server's OAuth-style snake_case.
 */

@Serializable
data class CielUser(
    val id: String,
    val name: String,
    val avatar: String? = null,
    val provider: String,
    @SerialName("custom_avatar") val customAvatar: Boolean = false,
    @SerialName("app_lock_enabled") val appLockEnabled: Boolean? = null,
)

@Serializable
data class CielSession(
    val token: String,
    @SerialName("expires_at") val expiresAt: Long,
    val user: CielUser,
) {
    fun live(nowMs: Long): Boolean = expiresAt > nowMs
}

@Serializable
data class CielProviders(val providers: List<String> = emptyList()) {
    /** Only the providers this app knows how to label. */
    val known: List<String> get() = providers.filter { it == "google" || it == "discord" }
}

object CielAccountContract {
    /** Where the phone's browser returns; registered in the app manifest. */
    const val APP_REDIRECT = "ciel://auth/callback"

    fun startUrl(server: String, provider: String, state: String, challenge: String): String =
        server.trimEnd('/') + "/api/auth/" + provider + "/start" +
            "?redirect_uri=" + encode(APP_REDIRECT) +
            "&state=" + encode(state) +
            "&code_challenge=" + encode(challenge) +
            "&code_challenge_method=S256"

    private fun encode(s: String): String = buildString {
        for (b in s.encodeToByteArray()) {
            val c = b.toInt().toChar()
            if (c.isLetterOrDigit() && c.code < 128 || c in "-._~") append(c)
            else append('%').append(((b.toInt() and 0xff) or 0x100).toString(16).substring(1).uppercase())
        }
    }
}

/**
 * The sign-in gate (spec §7), as on the web (Ciel-Desktop app/src/state/signInGate.ts):
 * an account-only action a guest tries is held while they sign in, then run
 * once. A hold older than [ttlMs] is dropped instead, so a sign-in much later
 * never fires a tap the user has forgotten.
 */
class SignInGate(private val now: () -> Long, private val ttlMs: Long = 10 * 60_000L) {
    class Action(val reason: String, val heldAtMs: Long, val run: () -> Unit)

    var pending: Action? = null
        private set

    fun hold(reason: String, run: () -> Unit) {
        pending = Action(reason, now(), run)
    }

    fun cancel() {
        pending = null
    }

    /** Runs the held action once; returns whether it ran. */
    fun resume(): Boolean {
        val action = pending ?: return false
        pending = null
        if (now() - action.heldAtMs > ttlMs) return false
        action.run()
        return true
    }
}
