package app.ciel.haze.ui.icons

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class IconBounceTest {
    @Test fun restsAtFullSizeOutsideTheEffect() {
        assertEquals(1f, layerScale(0, 3, 0f))
        assertEquals(1f, layerScale(2, 3, 1f))
    }

    @Test fun layersStartInTurn() {
        // Early on, the first layer has swollen while the last has not started.
        val early = 0.15f
        assertTrue(layerScale(0, 3, early) > 1f)
        assertEquals(1f, layerScale(2, 3, early))
    }

    @Test fun lastLayerSettlesByTheEnd() {
        assertTrue(kotlin.math.abs(layerScale(2, 3, 0.999f) - 1f) < 0.05f)
    }
}
