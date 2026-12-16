package app.ciel.haze.data.netease

import kotlin.test.Test
import kotlin.test.assertEquals

class QrLoginMachineTest {

    @Test
    fun waitingKeepsShowingTheCode() {
        assertEquals(QrLoginMachine.Step.ShowCode, QrLoginMachine().on(QrState.Waiting))
    }

    @Test
    fun scannedAsksToConfirmOnThePhone() {
        assertEquals(QrLoginMachine.Step.ShowScanned, QrLoginMachine().on(QrState.Scanned))
    }

    @Test
    fun confirmedIsDone() {
        assertEquals(QrLoginMachine.Step.Done, QrLoginMachine().on(QrState.Confirmed))
    }

    @Test
    fun expiredAsksForNewCode() {
        assertEquals(QrLoginMachine.Step.NewCode, QrLoginMachine().on(QrState.Expired))
    }

    @Test
    fun thirdExpiryGivesUp() {
        val m = QrLoginMachine()
        assertEquals(QrLoginMachine.Step.NewCode, m.on(QrState.Expired))
        assertEquals(QrLoginMachine.Step.NewCode, m.on(QrState.Expired))
        assertEquals(QrLoginMachine.Step.GiveUp, m.on(QrState.Expired))
    }
}
