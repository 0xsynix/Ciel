package app.ciel.haze.data.customization

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import app.ciel.haze.auth.CielAccounts
import app.ciel.haze.data.settings.AppSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Keeps this device's customization in step with the Ciel account: a sync
 * when an account signs in (and at start), and a push 10 s after the last
 * local change. The rules are [ProfileSyncRule]'s. Drive backup needs nothing
 * here: it already carries the whole settings file.
 */
object ProfileSync {
    private const val TAG = "ProfileSync"
    private const val PREFS = "ciel_profile_sync"
    private const val KEY_USER = "user"
    private const val KEY_SYNCED_AT = "synced_at"
    private const val KEY_EDITED_AT = "edited_at"
    private const val KEY_PUSHED_EDIT = "pushed_edit"
    private const val PUSH_DELAY_MS = 10_000L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mutex = Mutex()
    private lateinit var state: SharedPreferences
    /** Set while a pulled profile is written, so the write is not taken for a local edit. */
    private var applying = false
    private var pushJob: Job? = null

    // Held here: SharedPreferences keeps its listeners only weakly.
    private val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (applying || key == null || CustomizationSchema.field(key) == null) return@OnSharedPreferenceChangeListener
        state.edit().putLong(KEY_EDITED_AT, System.currentTimeMillis()).apply()
        if (CielAccounts.session.value == null) return@OnSharedPreferenceChangeListener
        pushJob?.cancel()
        pushJob = scope.launch {
            delay(PUSH_DELAY_MS)
            sync()
        }
    }

    fun start(context: Context) {
        state = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        AppSettings.customizationPrefs().registerOnSharedPreferenceChangeListener(listener)
        scope.launch {
            CielAccounts.session.map { it?.user?.id }.distinctUntilChanged().filterNotNull().collect { sync() }
        }
    }

    suspend fun sync() = mutex.withLock {
        val session = CielAccounts.session.value ?: return@withLock
        if (state.getString(KEY_USER, null) != session.user.id) {
            // First sync with this account: what the account already holds wins over this device.
            state.edit().putString(KEY_USER, session.user.id).putLong(KEY_SYNCED_AT, 0)
                .putLong(KEY_PUSHED_EDIT, state.getLong(KEY_EDITED_AT, 0)).apply()
        }
        runCatching {
            val client = CielAccounts.client()
            val remote = withContext(Dispatchers.IO) { client.getProfile(session) }
            val edit = state.getLong(KEY_EDITED_AT, 0)
            val dirty = edit > state.getLong(KEY_PUSHED_EDIT, 0)
            when (ProfileSyncRule.decide(dirty, state.getLong(KEY_SYNCED_AT, 0), remote?.second)) {
                SyncAction.Pull -> {
                    applying = true
                    try {
                        CustomizationStore.apply(Customization.parse(remote!!.first))
                    } finally {
                        applying = false
                    }
                    state.edit().putLong(KEY_SYNCED_AT, remote.second).apply()
                }
                SyncAction.Push -> {
                    val stored = remote?.let { Customization.parse(it.first).profile }
                    val body = Customization.encode(ProfileSyncRule.forPush(stored, CustomizationStore.export()))
                    val at = withContext(Dispatchers.IO) { client.putProfile(session, body) }
                    state.edit().putLong(KEY_SYNCED_AT, at).putLong(KEY_PUSHED_EDIT, edit).apply()
                }
                SyncAction.Nothing -> Unit
            }
        }.onFailure { Log.w(TAG, "Profile sync failed; the next change or start tries again", it) }
    }
}
