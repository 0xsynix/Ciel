package app.ciel.haze.ui.icons

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SymbolMotionPolicyTest {

    @Test
    fun `transport chevrons and ellipses stay still`() {
        for (name in listOf("play.fill", "pause", "forward.end.fill", "gobackward", "chevron.right", "ellipsis", "ellipsis.circle")) {
            assertTrue(name, isStillSymbol(name))
        }
    }

    @Test
    fun `state symbols may bounce`() {
        for (name in listOf("heart.fill", "star.fill", "shuffle", "repeat", "water.waves", "playpause.circle")) {
            assertFalse(name, isStillSymbol(name))
        }
    }
}
