package app.ciel.haze

import app.ciel.haze.download.offlinePackageBadge
import org.junit.Assert.assertEquals
import org.junit.Test

class DownloadBadgeTest {

    @Test
    fun `offline manifest packages report the stored container`() {
        assertEquals("HLS", offlinePackageBadge(dash = false))
        assertEquals("HLS", offlinePackageBadge(dash = true))
    }
}
