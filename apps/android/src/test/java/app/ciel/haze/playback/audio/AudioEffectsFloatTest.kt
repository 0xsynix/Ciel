package app.ciel.haze.playback.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AudioEffectsFloatTest {
    @Test
    fun disabledEightDLeavesFloatSamplesUntouched() {
        val block = stereoBlock(256)
        val original = block.samples.copyOf(block.sampleCount)
        val processor = EightDAudioProcessor()
        processor.configure(48_000, 2)

        processor.process(block)

        assertSamplesEqual(original, block.samples, block.sampleCount)
    }

    @Test
    fun enabledEightDProducesFiniteStereoMovement() {
        val block = stereoBlock(4_096)
        val original = block.samples.copyOf(block.sampleCount)
        val processor = EightDAudioProcessor().apply {
            settings = EightDSettings(enabled = true, rotationSpeedHz = 0.5f, depth = 1f)
        }
        processor.configure(44_100, 2)

        processor.process(block)

        assertTrue(block.samples.take(block.sampleCount).all { it.isFinite() })
        assertTrue(original.indices.any { original[it] != block.samples[it] })
    }

    @Test
    fun disabledReverbIsTransparent() {
        val block = stereoBlock(512)
        val original = block.samples.copyOf(block.sampleCount)
        val processor = ReverbAudioProcessor()
        processor.configure(48_000, 2)

        processor.process(block)

        assertSamplesEqual(original, block.samples, block.sampleCount)
    }

    @Test
    fun reverbBuildsAnImpulseTailAtConfiguredRate() {
        val block = AudioBlock(channelCount = 2, capacityFrames = 12_000)
        block.reset(12_000)
        block.samples.fill(0f, 0, block.sampleCount)
        block.samples[0] = 1f
        block.samples[1] = 1f
        val processor = ReverbAudioProcessor().apply {
            settings = ReverbSettings(enabled = true, mix = 1f, roomSize = 0.8f, wet = 1f, preDelayMs = 8f)
        }
        processor.configure(48_000, 2)

        processor.process(block)

        assertTrue(block.samples.take(block.sampleCount).all { it.isFinite() })
        val tailPeak = (1_000 until block.frameCount).maxOf { frame ->
            maxOf(kotlin.math.abs(block.samples[frame * 2]), kotlin.math.abs(block.samples[frame * 2 + 1]))
        }
        assertTrue("Expected an audible reverb tail", tailPeak > 0f)
    }

    @Test
    fun reverbReconfiguresForMonoAndAChangedSampleRate() {
        val processor = ReverbAudioProcessor().apply { settings = ReverbSettings(enabled = true) }
        processor.configure(44_100, 2)
        processor.configure(96_000, 1)
        val mono = AudioBlock(channelCount = 1, capacityFrames = 128)
        mono.reset(128)
        mono.samples.fill(0.25f, 0, mono.sampleCount)

        processor.process(mono)

        assertTrue(mono.samples.take(mono.sampleCount).all { it.isFinite() })
    }

    @Test
    fun activeEffectsKeepTheEndOfChainLimiterEngaged() {
        assertTrue(
            dspNeedsLimiter(
                equalizerShaping = false,
                spatialEnabled = false,
                transitionFiltering = false,
                echoEngaged = false,
                eightDActive = true,
            ),
        )
        assertTrue(
            dspNeedsLimiter(
                equalizerShaping = false,
                spatialEnabled = false,
                transitionFiltering = false,
                echoEngaged = false,
                reverbActive = true,
            ),
        )
    }

    private fun stereoBlock(frames: Int): AudioBlock = AudioBlock(channelCount = 2, capacityFrames = frames).apply {
        reset(frames)
        for (frame in 0 until frames) {
            val sample = if (frame % 3 == 0) 0.7f else -0.35f
            samples[frame * 2] = sample
            samples[frame * 2 + 1] = sample * 0.8f
        }
    }

    private fun assertSamplesEqual(expected: FloatArray, actual: FloatArray, count: Int) {
        for (index in 0 until count) assertEquals("sample $index", expected[index], actual[index], 0f)
    }
}
