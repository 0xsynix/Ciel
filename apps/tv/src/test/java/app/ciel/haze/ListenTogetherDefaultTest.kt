package app.ciel.haze

import org.junit.Assert.assertEquals
import org.junit.Test

class ListenTogetherDefaultTest {
    @Test fun usesCielServer() {
        assertEquals("https://listen.ciel.party", BuildConfig.LISTEN_TOGETHER_SERVER)
    }
}
