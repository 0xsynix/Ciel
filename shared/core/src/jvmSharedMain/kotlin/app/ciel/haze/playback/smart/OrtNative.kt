package app.ciel.haze.playback.smart

object OrtNative {
    @Volatile var ready: () -> Boolean = { true }

    fun require() = check(ready()) { "The AI engine has not been downloaded yet" }
}
