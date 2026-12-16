package app.ciel.haze.playback.audio

import app.ciel.haze.playback.SpatialAudioProcessor
import app.ciel.haze.playback.SpatialMode
import app.ciel.haze.playback.SpatialTuning
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

class SpatialModesTest {

    private val rate = 48000

    private fun processor(mode: SpatialMode, amount: Float = 1f) = SpatialAudioProcessor().apply {
        configure(rate, 2)
        tuning = SpatialTuning(mode = mode, amount = amount)
        enabled = true
    }

    private fun leftOnlySine(hz: Double, frames: Int, startFrame: Int = 0) =
        AudioBlock(channelCount = 2, capacityFrames = frames).also { b ->
            for (f in 0 until frames) b.samples[f * 2] = (0.5 * sin(2 * PI * hz * (f + startFrame) / rate)).toFloat()
            b.reset(frames)
        }

    /** Mean |right| over the second half of a long left-only sine, after the toggle glide has settled. */
    private fun rightLeak(p: SpatialAudioProcessor, hz: Double): Double {
        val frames = rate / 2
        p.process(leftOnlySine(hz, frames))
        val b = leftOnlySine(hz, frames, frames)
        p.process(b)
        return (frames / 2 until frames).sumOf { abs(b.samples[it * 2 + 1].toDouble()) } / (frames / 2)
    }

    @Test
    fun `crossfeed leaks lows to the far ear more than highs`() {
        val low = rightLeak(processor(SpatialMode.Crossfeed), 200.0)
        val high = rightLeak(processor(SpatialMode.Crossfeed), 8000.0)
        assertTrue("low leak $low", low > 0.05)
        assertTrue("high leak $high should be well under low leak $low", high < low * 0.5)
    }

    @Test
    fun `speakers mode reaches the far ear later than the near ear`() {
        val p = processor(SpatialMode.Speakers)
        p.process(AudioBlock(2, rate).also { it.reset(rate) }) // let the toggle glide settle on silence
        val frames = 256
        val b = AudioBlock(2, frames).also { it.samples[0] = 1f; it.reset(frames) }
        p.process(b)
        fun firstOver(ch: Int) = (0 until frames).first { abs(b.samples[it * 2 + ch]) > 1e-3f }
        val near = firstOver(0)
        val far = firstOver(1)
        // Spherical-head ITD at 30 degrees is roughly 0.25 ms = ~12 samples at 48 kHz.
        assertTrue("near=$near far=$far", far - near in 5..30)
    }

    @Test
    fun `disabled processor is bit transparent and inactive once the glide ends`() {
        for (mode in SpatialMode.entries) {
            val p = processor(mode)
            p.process(leftOnlySine(440.0, 4800))
            p.enabled = false
            p.process(AudioBlock(2, rate).also { it.reset(rate) })
            assertFalse("$mode still active", p.isActive)
            val b = leftOnlySine(440.0, 512)
            val before = b.samples.copyOf()
            p.process(b)
            for (i in 0 until 1024) assertEquals("$mode sample $i", before[i], b.samples[i], 0f)
        }
    }

    @Test
    fun `zero amount is transparent while enabled`() {
        val p = processor(SpatialMode.Speakers, amount = 0f)
        val b = leftOnlySine(440.0, 512)
        val before = b.samples.copyOf()
        p.process(b)
        for (i in 0 until 1024) assertEquals(before[i], b.samples[i], 0f)
    }

    @Test
    fun `switching on glides instead of stepping`() {
        val p = SpatialAudioProcessor().apply { configure(rate, 2); tuning = SpatialTuning(mode = SpatialMode.Widen) }
        p.process(leftOnlySine(440.0, 480))
        p.enabled = true
        val b = leftOnlySine(440.0, 64, 480)
        val before = b.samples.copyOf()
        p.process(b)
        // First frame after the toggle may move only by a tiny fraction of the full effect.
        assertTrue(abs(b.samples[0] - before[0]) < 0.01f)
        assertTrue(abs(b.samples[1] - before[1]) < 0.01f)
    }

    @Test
    fun `non finite input does not poison later output`() {
        for (mode in SpatialMode.entries) {
            val p = processor(mode)
            val bad = AudioBlock(2, 4).also {
                it.samples[0] = Float.NaN; it.samples[1] = Float.POSITIVE_INFINITY; it.reset(4)
            }
            p.process(bad)
            val b = leftOnlySine(440.0, 4800)
            p.process(b)
            for (i in 0 until 9600) assertTrue("$mode sample $i = ${b.samples[i]}", b.samples[i].isFinite())
        }
    }

    @Test
    fun `sample rate change reconfigures every mode cleanly`() {
        for (mode in SpatialMode.entries) {
            val p = processor(mode)
            p.process(leftOnlySine(440.0, 1024))
            p.configure(192000, 2)
            val b = AudioBlock(2, 2048).also { blk ->
                for (f in 0 until 2048) blk.samples[f * 2] = (0.5 * sin(2 * PI * 440.0 * f / 192000)).toFloat()
                blk.reset(2048)
            }
            p.process(b)
            for (i in 0 until 4096) assertTrue(b.samples[i].isFinite() && abs(b.samples[i]) < 2f)
        }
    }

    @Test
    fun `mono and multichannel blocks pass through untouched`() {
        for (channels in listOf(1, 6)) {
            val p = SpatialAudioProcessor().apply { configure(rate, channels); enabled = true }
            val b = AudioBlock(channels, 64).also { blk ->
                for (i in 0 until 64 * channels) blk.samples[i] = i * 0.001f
                blk.reset(64)
            }
            val before = b.samples.copyOf()
            p.process(b)
            for (i in 0 until 64 * channels) assertEquals(before[i], b.samples[i], 0f)
        }
    }

    @Test
    fun `retuning mid-stream keeps filter state so slider drags do not drop out`() {
        for (mode in listOf(SpatialMode.Crossfeed, SpatialMode.Speakers)) {
            val p = processor(mode)
            p.process(leftOnlySine(200.0, 4800))
            val last = p.run { leftOnlySine(200.0, 1, 4800).also { process(it) } }.samples[1]
            p.tuning = p.tuning.copy(crossfeedCutoffHz = 710f, speakerAngleDeg = 31f)
            val next = leftOnlySine(200.0, 1, 4801).also { p.process(it) }.samples[1]
            assertTrue("$mode right ear jumped from $last to $next", abs(next - last) < 0.02f)
        }
    }

    @Test
    fun `tuning is clamped to safe ranges`() {
        val t = SpatialTuning(amount = 3f, crossfeedCutoffHz = 1f, crossfeedFeedDb = 99f, speakerAngleDeg = 400f).normalized()
        assertEquals(1f, t.amount, 0f)
        assertEquals(300f, t.crossfeedCutoffHz, 0f)
        assertEquals(15f, t.crossfeedFeedDb, 0f)
        assertEquals(90f, t.speakerAngleDeg, 0f)
    }
}
