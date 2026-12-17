@file:androidx.media3.common.util.UnstableApi

package app.ciel.haze.playback.audio

import android.util.Log
import app.ciel.haze.BuildConfig
import app.ciel.haze.playback.EqualizerProcessor
import app.ciel.haze.playback.KaraokeProcessor
import app.ciel.haze.playback.LoudnessProcessor
import app.ciel.haze.playback.SpatialAudioProcessor
import app.ciel.haze.playback.TransitionFilterProcessor

class DspChain(
    val spatial: SpatialAudioProcessor = SpatialAudioProcessor(),
    val equalizer: EqualizerProcessor = EqualizerProcessor(),
    val transition: TransitionFilterProcessor = TransitionFilterProcessor(),
    val loudness: LoudnessProcessor = LoudnessProcessor(),
    val karaoke: KaraokeProcessor = KaraokeProcessor(),
    val eightD: EightDAudioProcessor = EightDAudioProcessor(),
    val reverb: ReverbAudioProcessor = ReverbAudioProcessor(),
) : FloatAudioProcessor {

    private var currentSampleRate: Int = 0
    private var processCounter: Long = 0L

    override fun configure(sampleRate: Int, channelCount: Int) {
        this.currentSampleRate = sampleRate
        karaoke.configure(sampleRate, channelCount)
        eightD.configure(sampleRate, channelCount)
        spatial.configure(sampleRate, channelCount)
        reverb.configure(sampleRate, channelCount)
        equalizer.configure(sampleRate, channelCount)
        transition.configure(sampleRate, channelCount)
        loudness.configure(sampleRate, channelCount)
    }

    fun onStreamBoundary() {
        karaoke.onStreamBoundary()
        eightD.flush()
        reverb.flush()
        loudness.onStreamBoundary()
    }

    override fun process(block: AudioBlock) {
        if (block.frameCount == 0) return

        if (BuildConfig.DEBUG) {
            processCounter++
            if (processCounter == 1L || processCounter % 500L == 0L) {
                try {
                    val count = processCounter
                    val frames = block.frameCount
                    val sr = currentSampleRate
                    val spatialOn = spatial.enabled
                    val eqOn = equalizer.isEnabled
                    val transitionOn = transition.isFiltering
                    Log.d(
                        TAG,
                        "process() #$count frames=$frames sr=$sr " +
                            "spatial=$spatialOn eq=$eqOn transition=$transitionOn",
                    )
                } catch (_: Throwable) {
                }
            }
        }

        karaoke.process(block)
        eightD.process(block)
        spatial.process(block)
        reverb.process(block)
        equalizer.process(block)
        transition.process(block)
        loudness.holdLimiter = dspNeedsLimiter(
            equalizerShaping = equalizer.isShaping,
            spatialEnabled = spatial.isActive,
            eightDActive = eightD.isActive,
            reverbActive = reverb.isActive,
            transitionFiltering = transition.isFiltering,
            echoEngaged = transition.isEchoing,
        )

        loudness.process(block)
    }

    @Suppress("DEPRECATION")
    override fun flush() {
        karaoke.flush()
        eightD.flush()
        spatial.flush()
        reverb.flush()
        equalizer.flush()
        transition.flush()
        loudness.flush()
    }

    override fun reset() {
        processCounter = 0L
        karaoke.reset()
        eightD.reset()
        spatial.reset()
        reverb.reset()
        equalizer.reset()
        transition.reset()
        loudness.reset()
    }

    companion object {
        private const val TAG = "DspChain"
    }
}

internal fun dspNeedsLimiter(
    equalizerShaping: Boolean,
    spatialEnabled: Boolean,
    transitionFiltering: Boolean,
    echoEngaged: Boolean,
    eightDActive: Boolean = false,
    reverbActive: Boolean = false,
): Boolean = equalizerShaping || spatialEnabled || eightDActive || reverbActive || transitionFiltering || echoEngaged
