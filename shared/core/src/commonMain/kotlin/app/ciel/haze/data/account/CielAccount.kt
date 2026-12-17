package app.ciel.haze.data.account

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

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
    val known: List<String> get() = providers.filter { it == "google" || it == "discord" }
}

object CielAccountContract {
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

    fun resume(): Boolean {
        val action = pending ?: return false
        pending = null
        if (now() - action.heldAtMs > ttlMs) return false
        action.run()
        return true
    }
}
