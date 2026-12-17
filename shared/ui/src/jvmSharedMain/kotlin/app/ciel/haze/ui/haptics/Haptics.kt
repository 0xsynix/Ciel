package app.ciel.haze.ui.haptics

import androidx.compose.runtime.Composable

enum class Haptic {
    Tick,

    Tap,

    Select,

    ToggleOn,

    ToggleOff,

    SkipNext,

    SkipPrevious,

    Resume,

    Pause,

    Expand,

    Slam,

    TrackChange,

    Spin,
}

object HapticsSettings {
    @Volatile var enabled: Boolean = true

    @Volatile var strength: Float = DEFAULT_STRENGTH

    @Volatile var splash: Boolean = true

    const val MIN_STRENGTH = 0.5f
    const val MAX_STRENGTH = 2f
    const val DEFAULT_STRENGTH = 1.5f
}

expect class Haptics {
    fun play(haptic: Haptic)

    fun playPlayback(haptic: Haptic)
}

@Composable
expect fun rememberHaptics(): Haptics
