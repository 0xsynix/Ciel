/*
 * Adapted from Ciel-by-Haze1.zip, app/src/main/kotlin/com/haze/ciel/eq/audio/EightDAudioProcessor.kt.
 * The donor archive identifies the project as GPL-3.0. See the repository LICENSE.
 */
package app.ciel.haze.playback.audio

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** Persistable controls for the slow stereo orbit effect. */
data class EightDSettings(
    val enabled: Boolean = false,
    val rotationSpeedHz: Float = 0.15f,
    val depth: Float = 0.85f,
)

/** Float32 adaptation of the supplied 8D effect, owned by one player/sink. */
class EightDAudioProcessor : FloatAudioProcessor {
    @Volatile var settings = EightDSettings()

    private var sampleRate = 0
    private var channelCount = 0
    private var phase = 0.0
    private var smoothedEnabled = 0f
    private var smoothedDepth = 0f

    val isActive: Boolean
        get() = settings.enabled || smoothedEnabled > 0f

    override fun configure(sampleRate: Int, channelCount: Int) {
        if (this.sampleRate != sampleRate || this.channelCount != channelCount) {
            phase = 0.0
            smoothedEnabled = 0f
            smoothedDepth = settings.depth.coerceIn(0f, 1f)
        }
        this.sampleRate = sampleRate
        this.channelCount = channelCount
    }

    override fun process(block: AudioBlock) {
        if (sampleRate <= 0 || channelCount != 2 || block.channelCount != 2 || block.frameCount == 0) return
        val target = settings
        val targetEnabled = if (target.enabled) 1f else 0f
        if (targetEnabled == 0f && smoothedEnabled == 0f) return

        val targetDepth = target.depth.coerceIn(0f, 1f)
        val phaseStep = TwoPi * target.rotationSpeedHz.coerceIn(0.05f, 0.5f) / sampleRate
        val smoothingStep = 1f / (sampleRate * SmoothingSeconds).coerceAtLeast(1f)
        val samples = block.samples
        val frames = block.frameCount
        var frame = 0
        while (frame < frames) {
            val count = min(TrigBlockFrames, frames - frame)
            val pan = sin(phase) * smoothedDepth
            val theta = (pan + 1.0) * PI / 4.0
            val gainLeft = cos(theta).toFloat()
            val gainRight = sin(theta).toFloat()
            repeat(count) {
                smoothedEnabled = approach(smoothedEnabled, targetEnabled, smoothingStep)
                smoothedDepth = approach(smoothedDepth, targetDepth, smoothingStep)
                val index = frame * 2
                val rawLeft = samples[index]
                val rawRight = samples[index + 1]
                val left = if (rawLeft.isFinite()) rawLeft else 0f
                val right = if (rawRight.isFinite()) rawRight else 0f
                samples[index] = left + (left * gainLeft - left) * smoothedEnabled
                samples[index + 1] = right + (right * gainRight - right) * smoothedEnabled
                frame++
            }
            phase = (phase + phaseStep * count) % TwoPi
        }
    }

    override fun flush() {
        phase = 0.0
        smoothedEnabled = 0f
        smoothedDepth = settings.depth.coerceIn(0f, 1f)
    }

    override fun reset() {
        sampleRate = 0
        channelCount = 0
        flush()
    }

    private fun approach(current: Float, target: Float, step: Float): Float = when {
        current < target -> min(target, current + step)
        current > target -> max(target, current - step)
        else -> current
    }

    private companion object {
        const val TrigBlockFrames = 16
        const val SmoothingSeconds = 0.01f
        const val TwoPi = 2.0 * PI
    }
}
