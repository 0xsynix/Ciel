package app.ciel.haze

import app.ciel.haze.data.model.Song
import app.ciel.haze.data.netease.NeteaseScrobbler
import app.ciel.haze.data.sources.SourceRegistry
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class NeteaseScrobblerTest {

    private val neteaseConfigId = "ne"
    private fun song(trackId: String, config: String = neteaseConfigId) =
        Song(videoId = SourceRegistry.trackKey(config, trackId), title = "t", artist = "a", thumbnailUrl = null, durationText = "3:20")

    private fun scrobbler(scope: TestScope, enabled: Boolean = true, sent: MutableList<Pair<Long, Int>>) =
        NeteaseScrobbler(
            scope = scope,
            isNeteaseConfig = { it == neteaseConfigId },
            enabled = { enabled },
            now = { scope.testScheduler.currentTime },
            send = { id, seconds -> sent += id to seconds },
        )

    @Test
    fun firesOncePastHalfTheTrack() {
        val scope = TestScope()
        val sent = mutableListOf<Pair<Long, Int>>()
        val s = scrobbler(scope, sent = sent)
        s.onPlayerStateChanged(true, song("42"), 200_000)
        scope.advanceTimeBy(99_000); scope.runCurrent()
        assertEquals(emptyList<Pair<Long, Int>>(), sent)
        scope.advanceTimeBy(2_000); scope.runCurrent()
        assertEquals(listOf(42L to 200), sent)
        // Pausing and resuming the same track does not send it again.
        s.onPlayerStateChanged(false, song("42"), 200_000)
        s.onPlayerStateChanged(true, song("42"), 200_000)
        scope.advanceTimeBy(300_000); scope.runCurrent()
        assertEquals(1, sent.size)
    }

    @Test
    fun pausedTimeDoesNotCount() {
        val scope = TestScope()
        val sent = mutableListOf<Pair<Long, Int>>()
        val s = scrobbler(scope, sent = sent)
        s.onPlayerStateChanged(true, song("7"), 200_000)
        scope.advanceTimeBy(60_000); scope.runCurrent()
        s.onPlayerStateChanged(false, song("7"), 200_000)
        scope.advanceTimeBy(600_000); scope.runCurrent()
        assertEquals(0, sent.size)
        s.onPlayerStateChanged(true, song("7"), 200_000)
        scope.advanceTimeBy(41_000); scope.runCurrent()
        assertEquals(listOf(7L to 200), sent)
    }

    @Test
    fun neverForNonNeteaseTracks() {
        val scope = TestScope()
        val sent = mutableListOf<Pair<Long, Int>>()
        val s = scrobbler(scope, sent = sent)
        s.onPlayerStateChanged(true, song("1", config = "jio"), 200_000)
        s.onPlayerStateChanged(true, Song(videoId = "dQw4w9WgXcQ", title = "t", artist = "a", thumbnailUrl = null), 200_000)
        scope.advanceTimeBy(600_000); scope.runCurrent()
        assertEquals(0, sent.size)
    }

    @Test
    fun neverWhenToggleOff() {
        val scope = TestScope()
        val sent = mutableListOf<Pair<Long, Int>>()
        scrobbler(scope, enabled = false, sent = sent).onPlayerStateChanged(true, song("1"), 200_000)
        scope.advanceTimeBy(600_000); scope.runCurrent()
        assertEquals(0, sent.size)
    }

    @Test
    fun skippedBeforeThresholdIsNotSent() {
        val scope = TestScope()
        val sent = mutableListOf<Pair<Long, Int>>()
        val s = scrobbler(scope, sent = sent)
        s.onPlayerStateChanged(true, song("1"), 200_000)
        scope.advanceTimeBy(20_000); scope.runCurrent()
        s.onSongStop()
        scope.advanceTimeBy(600_000); scope.runCurrent()
        assertEquals(0, sent.size)
    }
}
