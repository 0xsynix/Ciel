/*
 * The Crossfeed and Speakers modes are adapted from Ciel-by-Haze1.zip,
 * app/src/main/kotlin/com/haze/ciel/eq/audio/SpatialAudioProcessor.kt.
 * The donor archive identifies the project as GPL-3.0. See the repository LICENSE.
 */
package app.ciel.haze.playback

import app.ciel.haze.playback.audio.AudioBlock
import app.ciel.haze.playback.audio.FloatAudioProcessor
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

enum class SpatialMode {
    /** Mid/side widening plus a short dulled cross-feed. Ciel's original effect. */
    Widen,

    /** Headphone crossfeed: lows bleed to the far ear, as they would from speakers. */
    Crossfeed,

    /** Two virtual speakers through a spherical-head model (not a measured HRTF). */
    Speakers,
}

data class SpatialTuning(
    val mode: SpatialMode = SpatialMode.Widen,
    /** Wet/dry blend, 0 = untouched, 1 = full effect. */
    val amount: Float = 1f,
    val crossfeedCutoffHz: Float = 700f,
    val crossfeedFeedDb: Float = 4.5f,
    val speakerAngleDeg: Float = 30f,
) {
    fun normalized() = copy(
        amount = amount.coerceIn(0f, 1f),
        crossfeedCutoffHz = crossfeedCutoffHz.coerceIn(300f, 2000f),
        crossfeedFeedDb = crossfeedFeedDb.coerceIn(1f, 15f),
        speakerAngleDeg = speakerAngleDeg.coerceIn(5f, 90f),
    )
}

/**
 * Stereo spatial stage of [app.ciel.haze.playback.audio.DspChain], Float32 and in place.
 *
 * Runs inside the app's own pipeline because the platform
 * [android.media.audiofx.Virtualizer] produced no audible difference on the
 * reference device, likely swallowed by the OEM's own effect chain.
 *
 * Mono and multichannel blocks pass through untouched: the chain is in place,
 * so there is no way to fold 5.1 down to two ears here.
 *
 * Toggling or changing the amount glides over [GlideSeconds] so it never clicks;
 * once the glide has reached zero the stage returns before reading a sample,
 * which keeps the idle chain bit-exact.
 */
class SpatialAudioProcessor : FloatAudioProcessor {

    /** The effective switch: the user's toggle, forced off for Dolby Atmos by the service. */
    @Volatile
    var enabled: Boolean = false

    @Volatile
    var tuning: SpatialTuning = SpatialTuning()
        set(value) { field = value.normalized() }

    /** True while the effect is on or still gliding out; the chain keeps its limiter engaged meanwhile. */
    val isActive: Boolean get() = enabled || mix > 0f

    private var sampleRate = 0
    private var channelCount = 0
    private var mix = 0f

    // Widen
    private var delayLeft = FloatArray(0)
    private var delayRight = FloatArray(0)
    private var delayIndex = 0
    private var lowpassLeft = 0f
    private var lowpassRight = 0f

    // Crossfeed and Speakers, rebuilt off the sample loop only when their parameters change.
    private var crossfeed: Crossfeed? = null
    private var head: HeadRenderer? = null

    override fun configure(sampleRate: Int, channelCount: Int) {
        this.sampleRate = sampleRate
        this.channelCount = channelCount
        crossfeed = null
        head = null
        val delaySamples = if (channelCount == 2 && sampleRate > 0) {
            (sampleRate * WidenDelayMs / 1000f).roundToInt().coerceAtLeast(1)
        } else 0
        if (delayLeft.size != delaySamples) {
            delayLeft = FloatArray(delaySamples)
            delayRight = FloatArray(delaySamples)
        }
        clearState()
    }

    override fun process(block: AudioBlock) {
        if (block.frameCount == 0 || block.channelCount != 2 || channelCount != 2 || sampleRate <= 0) return
        val t = tuning
        val target = if (enabled) t.amount else 0f
        if (target == 0f && mix == 0f) return

        val step = 1f / (sampleRate * GlideSeconds)
        val s = block.samples
        val cf = if (t.mode == SpatialMode.Crossfeed) crossfeedFor(t) else null
        val hr = if (t.mode == SpatialMode.Speakers) headFor(t) else null
        var i = 0
        val end = block.frameCount * 2
        while (i < end) {
            val l = s[i].takeIf { it.isFinite() } ?: 0f
            val r = s[i + 1].takeIf { it.isFinite() } ?: 0f
            mix = if (target > mix) min(target, mix + step) else max(target, mix - step)
            val wetL: Float
            val wetR: Float
            when {
                cf != null -> { cf.process(l, r); wetL = cf.left; wetR = cf.right }
                hr != null -> { hr.render(l, r); wetL = hr.left * SpeakerGain; wetR = hr.right * SpeakerGain }
                else -> { widen(l, r); wetL = outL; wetR = outR }
            }
            s[i] = l + (wetL - l) * mix
            s[i + 1] = r + (wetR - r) * mix
            i += 2
        }
    }

    private var outL = 0f
    private var outR = 0f

    private fun widen(left: Float, right: Float) {
        if (delayLeft.isEmpty()) { outL = left; outR = right; return }
        val mid = (left + right) * 0.5f
        val side = (left - right) * 0.5f * WidthGain
        lowpassLeft += LowpassCoeff * (delayRight[delayIndex] - lowpassLeft)
        lowpassRight += LowpassCoeff * (delayLeft[delayIndex] - lowpassRight)
        delayLeft[delayIndex] = left
        delayRight[delayIndex] = right
        delayIndex = (delayIndex + 1) % delayLeft.size
        outL = (mid + side + lowpassLeft * CrossfeedGain) * WidenOutputGain
        outR = (mid - side + lowpassRight * CrossfeedGain) * WidenOutputGain
    }

    private fun crossfeedFor(t: SpatialTuning): Crossfeed =
        crossfeed?.takeIf { it.cutoff == t.crossfeedCutoffHz && it.feed == t.crossfeedFeedDb }
            ?: Crossfeed(sampleRate, t.crossfeedCutoffHz, t.crossfeedFeedDb, crossfeed).also { crossfeed = it }

    private fun headFor(t: SpatialTuning): HeadRenderer =
        head?.takeIf { it.angle == t.speakerAngleDeg }
            ?: HeadRenderer(sampleRate, t.speakerAngleDeg, head).also { head = it }

    private fun clearState() {
        delayLeft.fill(0f)
        delayRight.fill(0f)
        delayIndex = 0
        lowpassLeft = 0f
        lowpassRight = 0f
        crossfeed?.clear()
        head?.clear()
        mix = if (enabled) tuning.amount else 0f
    }

    override fun flush() = clearState()

    override fun reset() {
        configure(0, 0)
    }

    /** Bauer-style crossfeed. Takes over [previous] state so a slider drag does not click. */
    private class Crossfeed(sampleRate: Int, val cutoff: Float, val feed: Float, previous: Crossfeed?) {
        private val a0Lo: Float
        private val b1Lo: Float
        private val a0Hi: Float
        private val a1Hi: Float
        private val b1Hi: Float
        private val gain: Float
        private var loL: Float = previous?.loL ?: 0f
        private var loR: Float = previous?.loR ?: 0f
        private var hiL: Float = previous?.hiL ?: 0f
        private var hiR: Float = previous?.hiR ?: 0f
        private var lastL: Float = previous?.lastL ?: 0f
        private var lastR: Float = previous?.lastR ?: 0f
        var left = 0f
            private set
        var right = 0f
            private set

        init {
            val fc = cutoff.toDouble()
            val gbLo = feed * -5.0 / 6.0 - 3.0
            val gbHi = feed / 6.0 - 3.0
            val gLo = 10.0.pow(gbLo / 20.0)
            val gHi = 1.0 - 10.0.pow(gbHi / 20.0)
            val fcHi = fc * 2.0.pow((gbLo - 20.0 * log10(gHi)) / 12.0)
            val xLo = exp(-2.0 * PI * fc / sampleRate)
            b1Lo = xLo.toFloat()
            a0Lo = (gLo * (1.0 - xLo)).toFloat()
            val xHi = exp(-2.0 * PI * fcHi / sampleRate)
            b1Hi = xHi.toFloat()
            a0Hi = (1.0 - gHi * (1.0 - xHi)).toFloat()
            a1Hi = (-xHi).toFloat()
            gain = (1.0 / (1.0 - gHi + gLo)).toFloat()
        }

        fun process(l: Float, r: Float) {
            loL = a0Lo * l + b1Lo * loL
            loR = a0Lo * r + b1Lo * loR
            hiL = a0Hi * l + a1Hi * lastL + b1Hi * hiL
            hiR = a0Hi * r + a1Hi * lastR + b1Hi * hiR
            lastL = l
            lastR = r
            left = (hiL + loR) * gain
            right = (hiR + loL) * gain
        }

        fun clear() {
            loL = 0f; loR = 0f; hiL = 0f; hiR = 0f; lastL = 0f; lastR = 0f
        }
    }

    /**
     * Two speakers at +/- [angle] degrees heard through a rigid sphere
     * (Brown-Duda head shadow filter plus interaural delay). An analytic model:
     * no measured HRTF data set is shipped.
     */
    private class HeadRenderer(sampleRate: Int, val angle: Float, previous: HeadRenderer?) {
        // Same sample rate is guaranteed: configure() drops the renderer before a rate change.
        private val lineL: FloatArray = previous?.lineL?.copyOf() ?: FloatArray(DelaySize)
        private val lineR: FloatArray = previous?.lineR?.copyOf() ?: FloatArray(DelaySize)
        private var write: Int = previous?.write ?: 0
        // Index = source * 2 + ear; source 0 = left speaker, ear 0 = left ear.
        private val delay = FloatArray(4)
        private val b0 = FloatArray(4)
        private val b1 = FloatArray(4)
        private val a1 = FloatArray(4)
        private val x1: FloatArray = previous?.x1?.copyOf() ?: FloatArray(4)
        private val y1: FloatArray = previous?.y1?.copyOf() ?: FloatArray(4)
        var left = 0f
            private set
        var right = 0f
            private set

        init {
            val w0 = SpeedOfSound / HeadRadius
            val k = 2.0 * sampleRate
            val raw = DoubleArray(4)
            val azimuths = doubleArrayOf(-angle.toDouble(), angle.toDouble())
            for (src in 0..1) for (ear in 0..1) {
                val i = src * 2 + ear
                val earAz = if (ear == 0) -90.0 else 90.0
                val theta = Math.toRadians(abs(wrap(azimuths[src] - earAz)))
                val alpha = (1 + AlphaMin / 2) + (1 - AlphaMin / 2) * cos(theta / ThetaMin * PI)
                val norm = 2 * w0 + k
                b0[i] = ((2 * w0 + alpha * k) / norm).toFloat()
                b1[i] = ((2 * w0 - alpha * k) / norm).toFloat()
                a1[i] = ((2 * w0 - k) / norm).toFloat()
                raw[i] = if (theta < PI / 2) -HeadRadius / SpeedOfSound * cos(theta)
                else HeadRadius / SpeedOfSound * (theta - PI / 2)
            }
            val earliest = raw.min()
            for (i in 0 until 4) {
                delay[i] = ((raw[i] - earliest) * sampleRate).toFloat().coerceIn(0f, (DelaySize - 2).toFloat())
            }
        }

        fun render(l: Float, r: Float) {
            lineL[write] = l
            lineR[write] = r
            var outL = 0f
            var outR = 0f
            for (i in 0 until 4) {
                val line = if (i < 2) lineL else lineR
                val d = delay[i]
                val whole = d.toInt()
                val frac = d - whole
                var p0 = write - whole
                if (p0 < 0) p0 += DelaySize
                val p1 = if (p0 == 0) DelaySize - 1 else p0 - 1
                val x = line[p0] + (line[p1] - line[p0]) * frac
                val y = b0[i] * x + b1[i] * x1[i] - a1[i] * y1[i]
                x1[i] = x
                y1[i] = y
                if (i % 2 == 0) outL += y else outR += y
            }
            write = if (write + 1 == DelaySize) 0 else write + 1
            left = outL
            right = outR
        }

        fun clear() {
            lineL.fill(0f); lineR.fill(0f); x1.fill(0f); y1.fill(0f)
        }

        private fun wrap(deg: Double): Double {
            var d = deg % 360.0
            if (d > 180) d -= 360
            if (d < -180) d += 360
            return d
        }

        private companion object {
            // Covers the ~0.75 ms widest interaural delay up to 384 kHz.
            const val DelaySize = 512
            const val HeadRadius = 0.0875
            const val SpeedOfSound = 343.0
            const val AlphaMin = 0.1
            const val ThetaMin = 150.0 * PI / 180.0
        }
    }

    private companion object {
        const val GlideSeconds = 0.02f
        const val WidenDelayMs = 15
        const val WidthGain = 2.5f
        const val WidenOutputGain = 0.82f
        const val CrossfeedGain = 0.2f
        const val LowpassCoeff = 0.3f
        const val SpeakerGain = 0.6f
    }
}
