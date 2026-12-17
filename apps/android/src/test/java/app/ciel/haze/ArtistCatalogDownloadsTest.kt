package app.ciel.haze

import app.ciel.haze.data.model.BrowseType
import app.ciel.haze.data.model.Song
import app.ciel.haze.download.DownloadState
import app.ciel.haze.download.catalogDownloadPlan
import app.ciel.haze.download.catalogProgress
import app.ciel.haze.download.showsBrowseShuffle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ArtistCatalogDownloadsTest {
    private fun song(id: String) = Song(id, id, "Artist", null)

    @Test fun queuesOnlyDistinctTracksThatAreNotSavedOrActive() {
        val active = mapOf("queued" to DownloadState.Queued, "running" to DownloadState.Running(0.5f), "failed" to DownloadState.Failed("error"))
        val plan = catalogDownloadPlan(listOf("saved", "queued", "running", "failed", "new", "new").map(::song), setOf("saved"), active)
        assertEquals(listOf("saved", "queued", "running", "failed", "new"), plan.ids)
        assertEquals(listOf("failed", "new"), plan.toQueue.map { it.videoId })
        val progress = catalogProgress(plan.ids, setOf("saved"), active)
        assertEquals(1, progress.saved)
        assertTrue(progress.waiting)
        assertFalse(progress.complete)
        assertTrue(catalogProgress(plan.ids, plan.ids.toSet(), emptyMap()).complete)
    }

    @Test fun artistMenuOffersShuffleOnItsOwnPage() {
        assertTrue(showsBrowseShuffle(false, BrowseType.ARTIST))
        assertTrue(showsBrowseShuffle(true, BrowseType.ALBUM))
        assertFalse(showsBrowseShuffle(false, BrowseType.ALBUM))
    }
}
