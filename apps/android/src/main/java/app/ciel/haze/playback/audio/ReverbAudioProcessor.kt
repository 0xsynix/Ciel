/*
 * Adapted from Ciel-by-Haze1.zip, app/src/main/kotlin/com/haze/ciel/eq/audio/ReverbAudioProcessor.kt.
 * The donor archive identifies the project as GPL-3.0. See the repository LICENSE.
 */
package app.ciel.haze.playback.audio

import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.roundToInt

/** Persistable controls for the room/reverb effect. */
data class ReverbSettings(
    val enabled: Boolean = false,
    val mix: Float = 0.5f,
    val roomSize: Float = 0.55f,
    val damping: Float = 0.45f,
    val wet: Float = 0.6f,
    val dry: Float = 1f,
    val width: Float = 1f,
    val preDelayMs: Float = 12f,
    val lowCutHz: Float = 180f,
)

/** Freeverb-style Float32 processor. Delay memory is allocated only on configure. */
class ReverbAudioProcessor : FloatAudioProcessor {
    @Volatile var settings = ReverbSettings()

    private var sampleRate = 0
    private var channelCount = 0
    private var combsL = emptyArray<Comb>()
    private var combsR = emptyArray<Comb>()
    private var allpassL = emptyArray<Allpass>()
    private var allpassR = emptyArray<Allpass>()
    private var preDelay = FloatArray(1)
    private var preDelayIndex = 0
    private var lowCutState = 0f
    private var lowCutInput = 0f
    private var amount = 0f
    private var wet1 = 0f
    private var wet2 = 0f
    private var dryGain = 1f
    private var mix = 0f
    private var roomEmpty = true

    val isActive: Boolean
        get() = settings.enabled || amount > 0f

    override fun configure(sampleRate: Int, channelCount: Int) {
        this.sampleRate = sampleRate
        this.channelCount = channelCount
        if (sampleRate <= 0 || channelCount !in 1..2) {
            combsL = emptyArray()
            combsR = emptyArray()
            allpassL = emptyArray()
            allpassR = emptyArray()
            preDelay = FloatArray(1)
            roomEmpty = true
            return
        }
        val scale = sampleRate / 44_100f
        combsL = Array(CombTuning.size) { Comb((CombTuning[it] * scale).roundToInt()) }
        combsR = Array(CombTuning.size) { Comb(((CombTuning[it] + StereoSpread) * scale).roundToInt()) }
        allpassL = Array(AllpassTuning.size) { Allpass((AllpassTuning[it] * scale).roundToInt()) }
        allpassR = Array(AllpassTuning.size) { Allpass(((AllpassTuning[it] + StereoSpread) * scale).roundToInt()) }
        preDelay = FloatArray((sampleRate * MaxPreDelayMs / 1000f).roundToInt() + 2)
        preDelayIndex = 0
        clearRoom()
        val p = settings
        amount = if (p.enabled) 1f else 0f
        updateGains(p)
    }

    override fun process(block: AudioBlock) {
        if (sampleRate <= 0 || channelCount !in 1..2 || block.channelCount != channelCount || block.frameCount == 0) return
        val p = settings
        val target = if (p.enabled) 1f else 0f
        if (target == 0f && amount == 0f) {
            if (!roomEmpty) clearRoom()
            return
        }
        roomEmpty = false

        val frames = block.frameCount
        val samples = block.samples
        val feedback = p.roomSize.coerceIn(0f, 1f) * ScaleRoom + OffsetRoom
        val damp = p.damping.coerceIn(0f, 1f) * ScaleDamp
        for (i in combsL.indices) combsL[i].set(feedback, damp)
        for (i in combsR.indices) combsR[i].set(feedback, damp)
        val delayFrames = (p.preDelayMs.coerceIn(0f, MaxPreDelayMs) / 1000f * sampleRate)
            .roundToInt().coerceIn(0, preDelay.size - 1)
        val lowCut = exp(-2.0 * PI * p.lowCutHz.coerceIn(10f, 2000f) / sampleRate).toFloat()
        val width = p.width.coerceIn(0f, 1f)
        val wetLevel = p.wet.coerceIn(0f, 1f) * ScaleWet
        val targetWet1 = wetLevel * (width / 2f + 0.5f)
        val targetWet2 = wetLevel * ((1f - width) / 2f)
        val targetDry = p.dry.coerceIn(0f, 1f)
        val targetMix = p.mix.coerceIn(0f, 1f)
        val gainStep = 1f / frames
        val toggleStep = 1f / (sampleRate * ToggleSeconds)
        val dWet1 = (targetWet1 - wet1) * gainStep
        val dWet2 = (targetWet2 - wet2) * gainStep
        val dDry = (targetDry - dryGain) * gainStep
        val dMix = (targetMix - mix) * gainStep

        var index = 0
        repeat(frames) {
            val rawL = samples[index]
            val inL = if (rawL.isFinite()) rawL else 0f
            val rawR = if (channelCount == 2) samples[index + 1] else inL
            val inR = if (rawR.isFinite()) rawR else 0f
            amount = if (target > amount) minOf(target, amount + toggleStep) else maxOf(target, amount - toggleStep)
            wet1 += dWet1
            wet2 += dWet2
            dryGain += dDry
            mix += dMix

            preDelay[preDelayIndex] = (inL + inR) * FixedGain
            var read = preDelayIndex - delayFrames
            if (read < 0) read += preDelay.size
            preDelayIndex = if (preDelayIndex + 1 == preDelay.size) 0 else preDelayIndex + 1
            val delayed = preDelay[read]
            lowCutState = lowCut * (lowCutState + delayed - lowCutInput)
            lowCutInput = delayed
            val input = lowCutState + AntiDenormal

            var accL = 0f
            var accR = 0f
            for (i in combsL.indices) accL += combsL[i].process(input)
            for (i in allpassL.indices) accL = allpassL[i].process(accL)
            if (channelCount == 2) {
                for (i in combsR.indices) accR += combsR[i].process(input)
                for (i in allpassR.indices) accR = allpassR[i].process(accR)
            }

            val blend = amount * mix
            if (channelCount == 2) {
                val roomL = accL * wet1 + accR * wet2 + inL * dryGain
                val roomR = accR * wet1 + accL * wet2 + inR * dryGain
                val outL = inL + (roomL - inL) * blend
                val outR = inR + (roomR - inR) * blend
                samples[index] = if (outL.isFinite()) outL else 0f
                samples[index + 1] = if (outR.isFinite()) outR else 0f
                index += 2
            } else {
                val room = accL * (wet1 + wet2) + inL * dryGain
                val output = inL + (room - inL) * blend
                samples[index] = if (output.isFinite()) output else 0f
                index++
            }
        }
        wet1 = targetWet1
        wet2 = targetWet2
        dryGain = targetDry
        mix = targetMix
    }

    override fun flush() {
        clearRoom()
        val p = settings
        amount = if (p.enabled) 1f else 0f
        updateGains(p)
    }

    override fun reset() {
        sampleRate = 0
        channelCount = 0
        combsL = emptyArray()
        combsR = emptyArray()
        allpassL = emptyArray()
        allpassR = emptyArray()
        preDelay = FloatArray(1)
        amount = 0f
        clearRoom()
    }

    private fun updateGains(p: ReverbSettings) {
        val width = p.width.coerceIn(0f, 1f)
        val wetLevel = p.wet.coerceIn(0f, 1f) * ScaleWet
        wet1 = wetLevel * (width / 2f + 0.5f)
        wet2 = wetLevel * ((1f - width) / 2f)
        dryGain = p.dry.coerceIn(0f, 1f)
        mix = p.mix.coerceIn(0f, 1f)
    }

    private fun clearRoom() {
        for (i in combsL.indices) combsL[i].clear()
        for (i in combsR.indices) combsR[i].clear()
        for (i in allpassL.indices) allpassL[i].clear()
        for (i in allpassR.indices) allpassR[i].clear()
        preDelay.fill(0f)
        preDelayIndex = 0
        lowCutState = 0f
        lowCutInput = 0f
        roomEmpty = true
    }

    private class Comb(size: Int) {
        private val line = FloatArray(size.coerceAtLeast(1))
        private var index = 0
        private var store = 0f
        private var feedback = 0.84f
        private var damp1 = 0.2f
        private var damp2 = 0.8f
        fun set(feedback: Float, damp: Float) { this.feedback = feedback; damp1 = damp; damp2 = 1f - damp }
        fun process(input: Float): Float {
            val output = line[index]
            store = output * damp2 + store * damp1
            line[index] = input + store * feedback
            index = if (index + 1 == line.size) 0 else index + 1
            return output
        }
        fun clear() { line.fill(0f); index = 0; store = 0f }
    }

    private class Allpass(size: Int) {
        private val line = FloatArray(size.coerceAtLeast(1))
        private var index = 0
        fun process(input: Float): Float {
            val buffered = line[index]
            line[index] = input + buffered * 0.5f
            index = if (index + 1 == line.size) 0 else index + 1
            return buffered - input
        }
        fun clear() { line.fill(0f); index = 0 }
    }

    private companion object {
        val CombTuning = intArrayOf(1116, 1188, 1277, 1356, 1422, 1491, 1557, 1617)
        val AllpassTuning = intArrayOf(556, 441, 341, 225)
        const val StereoSpread = 23
        const val FixedGain = 0.015f
        const val ScaleWet = 3f
        const val ScaleDamp = 0.4f
        const val ScaleRoom = 0.28f
        const val OffsetRoom = 0.7f
        const val MaxPreDelayMs = 150f
        const val ToggleSeconds = 0.15f
        const val AntiDenormal = 1e-18f
    }
}
