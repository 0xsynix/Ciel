package app.ciel.haze.data.stats

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Test

class ListeningHistoryEntryTest {

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    @Test
    fun storedBucket_roundTripsPerListenHistory() {
        val bucket = StoredBucket(
            month = "2026-12",
            history = listOf(
                ListeningEntry(
                    id = "session-1",
                    trackId = "track-1",
                    title = "Track One",
                    artist = "Artist One",
                    startedAt = 1_765_000_000_000,
                    listenedMs = 83_000,
                    countedAsPlay = true,
                ),
            ),
        )

        val decoded = json.decodeFromString(StoredBucket.serializer(), json.encodeToString(StoredBucket.serializer(), bucket))

        assertEquals(bucket.history, decoded.history)
    }

    @Test
    fun oldReplayBucket_defaultsToEmptyHistory() {
        val decoded = json.decodeFromString(StoredBucket.serializer(), """{"month":"2025-01"}""")

        assertEquals(emptyList<ListeningEntry>(), decoded.history)
    }
}
