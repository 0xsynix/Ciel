package app.ciel.haze.auth

import android.content.Context
import android.content.Intent
import android.net.Uri
import app.ciel.haze.R
import android.os.Build
import app.ciel.haze.data.account.CielAccountClient
import app.ciel.haze.data.account.CielAccountContract
import app.ciel.haze.data.account.CielSession
import app.ciel.haze.data.account.SignedOutException
import app.ciel.haze.data.listentogether.ListenTogether
import app.ciel.haze.security.AppLock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

object CielAccounts {
    private const val PREFS = "ciel_account"
    private const val KEY_SESSION = "session"
    private const val KEY_PENDING = "pending"
    private const val KEY_LOCAL_AVATAR = "local_avatar"

    private val _session = MutableStateFlow<CielSession?>(null)
    val session: StateFlow<CielSession?> = _session.asStateFlow()

    private val _localAvatar = MutableStateFlow<String?>(null)
    val localAvatar: StateFlow<String?> = _localAvatar.asStateFlow()
    private val accountChanges = Mutex()
    private var loaded = false

    private val _error = MutableStateFlow<Int?>(null)
    val error: StateFlow<Int?> = _error.asStateFlow()

    internal fun client() = CielAccountClient(ListenTogether.defaultServer)

    private fun prefs(context: Context) = EncryptedPrefs.openSecure(context, PREFS)

    @Synchronized
    fun load(context: Context) {
        if (loaded) return
        loaded = true
        val store = prefs(context) ?: return
        _localAvatar.value = store.getString(KEY_LOCAL_AVATAR, null)
        _session.value = CielAccountClient.decodeSession(store.getString(KEY_SESSION, null))
            ?.takeIf { it.live(System.currentTimeMillis()) }
        if (_session.value?.user?.appLockEnabled == true) AppLock.onLaunch(context)
    }

    @Synchronized
    private fun save(context: Context, session: CielSession?) {
        prefs(context)?.edit()?.apply {
            if (session == null) remove(KEY_SESSION) else putString(KEY_SESSION, CielAccountClient.encodeSession(session))
        }?.apply()
        _session.value = session
    }

    suspend fun providers(): List<String> = withContext(Dispatchers.IO) { client().providers() }

    fun signIn(context: Context, provider: String) {
        val store = prefs(context)
        if (store == null) {
            _error.value = R.string.ciel_account_no_secure_storage
            return
        }
        val (verifier, challenge) = CielAccountClient.pkcePair()
        val state = CielAccountClient.randomString(24)
        store.edit().putString(KEY_PENDING, "$state $verifier").apply()
        _error.value = null
        val url = CielAccountContract.startUrl(ListenTogether.defaultServer, provider, state, challenge)
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: android.content.ActivityNotFoundException) {
            store.edit().remove(KEY_PENDING).apply()
            _error.value = R.string.ciel_account_sign_in_failed
        }
    }

    fun isCallback(uri: Uri?): Boolean = uri?.scheme == "ciel" && uri.host == "auth" && uri.path == "/callback"

    suspend fun complete(context: Context, uri: Uri) {
        val store = prefs(context) ?: return
        val (state, verifier) = store.getString(KEY_PENDING, null)?.split(' ', limit = 2)
            ?.takeIf { it.size == 2 }?.let { it[0] to it[1] } ?: (null to null)
        val code = uri.getQueryParameter("code")
        if (state == null || uri.getQueryParameter("state") != state || verifier == null) return
        store.edit().remove(KEY_PENDING).apply()
        if (code == null) {
            _error.value = if (uri.getQueryParameter("error") == "access_denied") R.string.ciel_account_sign_in_cancelled else R.string.ciel_account_sign_in_failed
            return
        }
        runCatching {
            withContext(Dispatchers.IO) { client().exchange(code, verifier, "${Build.MANUFACTURER} ${Build.MODEL}") }
        }.onSuccess {
            if (lockedOut(context, it)) return
            accountChanges.withLock {
                save(context, it)
                if (it.user.appLockEnabled == true) AppLock.onLaunch(context)
                val name = app.ciel.haze.data.listentogether.ListenTogether.nickname().trim()
                    .takeIf { chosen -> chosen.isNotEmpty() && chosen != it.user.name }
                val photo = _localAvatar.value?.takeIf { _ -> !it.user.customAvatar }
                if (name != null || photo != null) updateIdentity(context, it, avatar = photo, name = name)
            }
        }.onFailure {
            if (it is kotlinx.coroutines.CancellationException) throw it
            android.util.Log.w("CielAccounts", "Sign-in failed", it)
            _error.value = R.string.ciel_account_sign_in_failed
        }
    }

    suspend fun signInWithDevice(context: Context, onCode: (CielAccountClient.DeviceStart) -> Unit): Boolean {
        if (prefs(context) == null) {
            _error.value = R.string.ciel_account_no_secure_storage
            return false
        }
        _error.value = null
        return runCatching {
            val start = withContext(Dispatchers.IO) { client().startDevice() }
            onCode(start)
            val deadline = System.currentTimeMillis() + start.expiresInSec * 1000L
            while (System.currentTimeMillis() < deadline) {
                kotlinx.coroutines.delay(start.interval * 1000L)
                val session = withContext(Dispatchers.IO) {
                    client().pollDevice(start.deviceCode, "${Build.MANUFACTURER} ${Build.MODEL}")
                }
                if (session != null) {
                    if (lockedOut(context, session)) return false
                    save(context, session)
                    return true
                }
            }
            _error.value = R.string.ciel_account_code_expired
            false
        }.getOrElse {
            if (it is kotlinx.coroutines.CancellationException) throw it
            android.util.Log.w("CielAccounts", "Sign-in failed", it)
            _error.value = R.string.ciel_account_sign_in_failed
            false
        }
    }

    private suspend fun lockedOut(context: Context, session: CielSession): Boolean {
        if (session.user.appLockEnabled != true || AppLock.available(context)) return false
        runCatching { withContext(Dispatchers.IO) { client().logout(session, false) } }
        _error.value = R.string.ciel_account_locked_needs_screen_lock
        return true
    }

    suspend fun signOut(context: Context, everywhere: Boolean = false) {
        val current = accountChanges.withLock {
            _session.value.also { save(context, null) }
        }
        if (current != null) withContext(Dispatchers.IO) { client().logout(current, everywhere) }
    }

    suspend fun refresh(context: Context) = accountChanges.withLock {
        val current = _session.value ?: return@withLock
        try {
            val user = withContext(Dispatchers.IO) { client().me(current) }
            if (user != current.user) {
                save(context, current.copy(user = user))
                if (user.appLockEnabled == true && current.user.appLockEnabled != true) AppLock.onLaunch(context)
            }
        } catch (_: SignedOutException) {
            save(context, null)
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
        }
    }

    suspend fun setAvatar(context: Context, avatar: String): Result<Unit> = accountChanges.withLock {
        val current = _session.value
        if (current == null) {
            val store = withContext(Dispatchers.IO) { prefs(context) }
                ?: return@withLock Result.failure(IllegalStateException("Secure storage unavailable"))
            val value = avatar.ifEmpty { null }
            store.edit().putString(KEY_LOCAL_AVATAR, value).apply()
            _localAvatar.value = value
            Result.success(Unit)
        } else {
            updateIdentity(context, current, avatar = avatar)
        }
    }

    suspend fun setName(context: Context, name: String): Result<Unit> = accountChanges.withLock {
        val current = _session.value ?: return@withLock Result.success(Unit)
        if (current.user.name == name) Result.success(Unit) else updateIdentity(context, current, name = name)
    }

    suspend fun setAccountAppLock(context: Context, enabled: Boolean): Result<Unit> = accountChanges.withLock {
        val current = _session.value ?: return@withLock Result.failure(SignedOutException())
        updateIdentity(context, current, appLockEnabled = enabled)
    }

    private suspend fun updateIdentity(
        context: Context,
        session: CielSession,
        avatar: String? = null,
        appLockEnabled: Boolean? = null,
        name: String? = null,
    ): Result<Unit> = runCatching {
        val user = withContext(Dispatchers.IO) { client().updateIdentity(session, avatar, appLockEnabled, name) }
        save(context, session.copy(user = user))
    }.onFailure {
        if (it is CancellationException) throw it
        if (it is SignedOutException) save(context, null)
    }

    suspend fun deleteAccount(context: Context): Result<Unit> {
        val current = _session.value ?: return Result.success(Unit)
        return runCatching { withContext(Dispatchers.IO) { client().deleteAccount(current) } }
            .recoverCatching { if (it is SignedOutException) Unit else throw it }
            .onSuccess { save(context, null) }
    }
}
