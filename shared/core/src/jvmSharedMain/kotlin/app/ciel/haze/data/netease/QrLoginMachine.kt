package app.ciel.haze.data.netease

class QrLoginMachine(private val maxCodes: Int = 3) {
    private var codes = 1

    enum class Step { ShowCode, ShowScanned, NewCode, Done, GiveUp }

    fun on(state: QrState): Step = when (state) {
        QrState.Waiting -> Step.ShowCode
        QrState.Scanned -> Step.ShowScanned
        QrState.Confirmed -> Step.Done
        QrState.Expired -> if (codes >= maxCodes) Step.GiveUp else Step.NewCode.also { codes++ }
    }
}
