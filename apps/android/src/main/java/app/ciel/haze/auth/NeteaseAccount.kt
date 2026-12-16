package app.ciel.haze.auth

import android.content.Context
import android.content.SharedPreferences
import app.ciel.haze.data.netease.NeteaseClient
import app.ciel.haze.data.netease.NeteaseError
import app.ciel.haze.data.netease.NeteaseProfile
import app.ciel.haze.data.netease.NeteaseSession
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

/**
 * The NetEase Cloud Music session: cookies from the QR sign-in, kept only in
 * the encrypted store (no plaintext fallback) and rotated from every response.
 */
object NeteaseAccount {
    private const val PREFS = "ciel_netease"
    private const val KEY_SESSION = "session"

    private val _session = MutableStateFlow(NeteaseSession())
    val session: StateFlow<NeteaseSession> = _session.asStateFlow()

    private val _profile = MutableStateFlow<NeteaseProfile?>(null)
    val profile: StateFlow<NeteaseProfile?> = _profile.asStateFlow()

    @Volatile private var store: SharedPreferences? = null

    /** Whether the device can hold a session at all; the sign-in UI says so when it can't. */
    val canStore: Boolean get() = store != null

    fun load(context: Context) {
        store = EncryptedPrefs.openSecure(context.applicationContext, PREFS)
        _session.value = NeteaseSession.decode(store?.getString(KEY_SESSION, null))
    }

    /** A client bound to the stored session; response cookies rotate and persist it. */
    fun client(): NeteaseClient = NeteaseClient(
        cookie = { _session.value.header() },
        onCookies = { save(_session.value.rotate(it)) },
    )

    private fun save(session: NeteaseSession) {
        _session.value = session
        store?.edit()?.apply {
            if (session.cookies.isEmpty()) remove(KEY_SESSION) else putString(KEY_SESSION, session.encode())
        }?.apply()
        if (!session.signedIn) _profile.value = null
    }

    /** Re-reads who is signed in; a session NetEase no longer honours is dropped here. */
    suspend fun refreshProfile() {
        if (!_session.value.signedIn) return
        try {
            val profile = withContext(Dispatchers.IO) { client().account() }
            if (profile == null) save(NeteaseSession()) else _profile.value = profile
        } catch (_: NeteaseError.SignedOut) {
            save(NeteaseSession())
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            // Offline, throttled or region-blocked: keep the session until NetEase says otherwise.
        }
    }

    suspend fun signOut() {
        val wasSignedIn = _session.value.signedIn
        if (wasSignedIn) runCatching { withContext(Dispatchers.IO) { client().logout() } }
        save(NeteaseSession())
    }
}

/** What a NetEase failure means to the person who hit it. */
@androidx.annotation.StringRes
fun neteaseErrorText(e: Throwable): Int = when (e) {
    is app.ciel.haze.data.netease.NeteaseError.NeedsVerification -> app.ciel.haze.R.string.netease_error_verify
    is app.ciel.haze.data.netease.NeteaseError.Throttled -> app.ciel.haze.R.string.netease_error_throttled
    is app.ciel.haze.data.netease.NeteaseError.RegionBlocked -> app.ciel.haze.R.string.netease_error_region
    is app.ciel.haze.data.netease.NeteaseError.SignedOut -> app.ciel.haze.R.string.netease_error_signed_out
    else -> app.ciel.haze.R.string.netease_error_network
}
