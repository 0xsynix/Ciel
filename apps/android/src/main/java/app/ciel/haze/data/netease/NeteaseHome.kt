package app.ciel.haze.data.netease

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.ciel.haze.auth.NeteaseAccount
import app.ciel.haze.data.model.Song
import app.ciel.haze.data.settings.AppSettings
import app.ciel.haze.data.sources.NeteaseSource
import app.ciel.haze.data.sources.SourceKind
import app.ciel.haze.data.sources.SourceRegistry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext

/** What the NetEase rows on Home (phone and TV) show; null config means draw nothing. */
class NeteaseHomeState(val configId: String?, val charts: List<NeteaseChart>, val daily: List<Song>) {
    /** A chart's songs as a queue, or empty when NetEase won't give them. */
    suspend fun chartSongs(chart: NeteaseChart): List<Song> {
        val id = configId ?: return emptyList()
        return withContext(Dispatchers.IO) {
            runCatching { NeteaseAccount.client().playlistTracks(chart.id).map { NeteaseSource.song(id, it) } }.getOrDefault(emptyList())
        }
    }
}

/** One load per (source, signed-in) pair for the whole process: Home's rows leave composition on scroll, and NetEase throttles repeat calls. */
private object NeteaseHomeCache {
    val state = MutableStateFlow(NeteaseHomeState(null, emptyList(), emptyList()))
    var loadedFor: Pair<String, Boolean>? = null
}

/**
 * Charts and, signed in, daily picks while "Show NetEase features" is on and
 * the NetEase source is enabled. A row that fails to load comes back empty;
 * when both do, the next visit to Home tries again.
 */
@Composable
fun rememberNeteaseHome(): NeteaseHomeState {
    val on by AppSettings.neteaseFeatures.collectAsStateWithLifecycle()
    val configs by SourceRegistry.configs.collectAsStateWithLifecycle()
    val session by NeteaseAccount.session.collectAsStateWithLifecycle()
    val cached by NeteaseHomeCache.state.collectAsStateWithLifecycle()
    val configId = configs.firstOrNull { it.kind == SourceKind.NETEASE && it.enabled }?.id?.takeIf { on }
    LaunchedEffect(configId, session.signedIn) {
        configId ?: return@LaunchedEffect
        val key = configId to session.signedIn
        if (NeteaseHomeCache.loadedFor == key) return@LaunchedEffect
        NeteaseHomeCache.loadedFor = key // the phone and TV rows may both ask; one load
        var loaded = false
        try {
            val client = NeteaseAccount.client()
            val charts = withContext(Dispatchers.IO) { runCatching { client.toplists()
                .mapNotNull { app.ciel.haze.data.netease.NeteaseText.localize(it, java.util.Locale.getDefault().language == "zh") }
                .take(12) }.getOrDefault(emptyList()) }
            val daily = if (!session.signedIn) emptyList() else withContext(Dispatchers.IO) {
                runCatching { client.dailySongs().map { NeteaseSource.song(configId, it) } }.getOrDefault(emptyList())
            }
            NeteaseHomeCache.state.value = NeteaseHomeState(configId, charts, daily)
            loaded = charts.isNotEmpty() || daily.isNotEmpty()
        } finally {
            // Cancelled (scrolled away) or nothing came back: let the next showing load again.
            if (!loaded && NeteaseHomeCache.loadedFor == key) NeteaseHomeCache.loadedFor = null
        }
    }
    return when {
        configId == null -> NeteaseHomeState(null, emptyList(), emptyList())
        cached.configId != configId -> NeteaseHomeState(configId, emptyList(), emptyList())
        else -> NeteaseHomeState(configId, cached.charts, if (session.signedIn) cached.daily else emptyList())
    }
}
