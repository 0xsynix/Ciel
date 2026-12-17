package app.ciel.haze.ui.tv.onboarding

import org.junit.Assert.assertEquals
import org.junit.Test

class TvSetupNavigationTest {
    @Test
    fun signedOutFlowVisitsEveryStep() {
        SetupStep.entries.zipWithNext().forEach { (current, next) ->
            assertEquals(next, nextSetupStep(current, signedIn = false))
            assertEquals(current, previousSetupStep(next, signedIn = false))
        }
    }

    @Test
    fun signedInFlowSkipsConnectInBothDirections() {
        assertEquals(SetupStep.Downloads, nextSetupStep(SetupStep.Name, signedIn = true))
        assertEquals(SetupStep.Name, previousSetupStep(SetupStep.Downloads, signedIn = true))
    }

    @Test
    fun navigationStopsAtEndpoints() {
        assertEquals(SetupStep.Name, previousSetupStep(SetupStep.Name, signedIn = false))
        assertEquals(SetupStep.Done, nextSetupStep(SetupStep.Done, signedIn = false))
    }
}
