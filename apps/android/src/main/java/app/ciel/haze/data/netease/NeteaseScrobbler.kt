package app.ciel.haze.data.netease

import app.ciel.haze.data.model.Song
import app.ciel.haze.data.sources.SourceRegistry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class NeteaseScrobbler(
    private val scope: CoroutineScope,
    private val isNeteaseConfig: (String) -> Boolean,
    private val enabled: () -> Boolean,
    private val now: () -> Long = System::currentTimeMillis,
    private val send: suspend (trackId: Long, seconds: Int) -> Unit,
) {
    private var key: String? = null
    private var trackId: Long = 0
    private var durationSec = 0
    private var remainingMs = 0L
    private var startedAt = -1L
    private var sent = false
    private var job: Job? = null

    fun onPlayerStateChanged(isPlaying: Boolean, song: Song?, durationMs: Long?) {
        if (song == null) return
        if (song.videoId != key) begin(song, durationMs)
        if (isPlaying) resume() else pause()
    }

    fun onSongStop() {
        job?.cancel()
        key = null
        startedAt = -1L
    }

    private fun begin(song: Song, durationMs: Long?) {
        job?.cancel()
        key = song.videoId
        startedAt = -1L
        sent = true
        val (config, id) = SourceRegistry.parseTrackKey(song.videoId) ?: return
        if (!isNeteaseConfig(config) || !enabled()) return
        trackId = id.toLongOrNull() ?: return
        durationSec = durationMs?.let { (it / 1000).toInt() } ?: song.durationText?.let(::parseSeconds) ?: 0
        if (durationSec <= MIN_TRACK_SEC) return
        remainingMs = minOf(durationSec * 500L, MAX_WAIT_MS)
        sent = false
    }

    private fun resume() {
        if (sent) return
        job?.cancel()
        startedAt = now()
        job = scope.launch {
            delay(remainingMs)
            sent = true
            runCatching { send(trackId, durationSec) }
        }
    }

    private fun pause() {
        job?.cancel()
        if (!sent && startedAt >= 0) remainingMs = (remainingMs - (now() - startedAt)).coerceAtLeast(0)
        startedAt = -1L
    }

    private fun parseSeconds(text: String): Int? =
        text.split(':').takeIf { it.size == 2 }?.let { (m, s) -> (m.toIntOrNull() ?: return null) * 60 + (s.toIntOrNull() ?: return null) }

    private companion object {
        const val MIN_TRACK_SEC = 30
        const val MAX_WAIT_MS = 240_000L
    }
}
