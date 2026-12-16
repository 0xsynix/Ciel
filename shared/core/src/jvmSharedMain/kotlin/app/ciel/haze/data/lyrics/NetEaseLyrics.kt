package app.ciel.haze.data.lyrics

import app.ciel.haze.data.netease.NeteaseClient
import app.ciel.haze.data.netease.NeteaseLyric
import app.ciel.haze.data.netease.NeteaseTrack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs

/**
 * NetEase Cloud Music lyrics: word-timed YRC where NetEase has it, LRC
 * otherwise. Searching needs no account, so this never touches a session.
 */
object NetEaseLyrics {
    private const val DURATION_TOLERANCE_MS = 3_000L

    suspend fun lyrics(title: String, artist: String, durationMs: Long): List<LyricLine>? = withContext(Dispatchers.IO) {
        val client = NeteaseClient(cookie = { "os=pc" }, onCookies = {})
        val track = pick(client.search("$title $artist", limit = 8), durationMs) ?: return@withContext null
        lines(client.lyric(track.id))
    }

    /** The closest cut by length, and none at all past [DURATION_TOLERANCE_MS]: a cover is worse than nothing. */
    internal fun pick(results: List<NeteaseTrack>, durationMs: Long): NeteaseTrack? =
        results.filter { abs(it.durationMs - durationMs) <= DURATION_TOLERANCE_MS }
            .minByOrNull { abs(it.durationMs - durationMs) }

    internal fun lines(lyric: NeteaseLyric): List<LyricLine>? {
        lyric.yrc?.let { KaraokeLrc.parse(it) }?.takeIf { it.isNotEmpty() }?.let { return it }
        return lyric.lrc?.let { LrcLib.parseLrc(it) }?.takeIf { it.isNotEmpty() }
    }
}
