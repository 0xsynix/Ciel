package app.ciel.haze.recognition

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class RecognitionTest {
    private val song = IntArray(2000) { Random(7).nextInt() }.let { base -> IntArray(base.size) { Random(it).nextInt() } }

    @Test fun clipFromInsideTheSongMatchesFully() {
        val clip = song.copyOfRange(900, 1060)
        assertEquals(1.0, FingerprintMatch.similarity(clip, song), 1e-9)
    }

    @Test fun noisyClipStillScoresWellAboveUnrelatedAudio() {
        val rnd = Random(3)
        // Flip about a fifth of the bits, roughly what a phone mic in a room does.
        val clip = IntArray(160) { i -> var v = song[500 + i]; repeat(6) { v = v xor (1 shl rnd.nextInt(32)) }; v }
        val unrelated = IntArray(160) { rnd.nextInt() }
        val hit = FingerprintMatch.similarity(clip, song)
        val miss = FingerprintMatch.similarity(unrelated, song)
        assertTrue("hit $hit", hit > 0.75)
        assertTrue("miss $miss", miss < 0.62)
    }

    @Test fun tooShortToJudge() {
        assertEquals(0.0, FingerprintMatch.similarity(IntArray(10), song), 0.0)
    }

    @Test fun acoustIdPicksTheBestScoringRecording() {
        val json = """{"status":"ok","results":[
            {"score":0.41,"recordings":[{"title":"Wrong","artists":[{"name":"Someone"}]}]},
            {"score":0.93,"recordings":[{"title":"Right","artists":[{"name":"A"},{"name":"B"}]}]}]}"""
        val m = AcoustId.parse(json)!!
        assertEquals("Right", m.title); assertEquals("A, B", m.artist)
    }

    @Test fun acoustIdErrorIsNoMatch() {
        assertNull(AcoustId.parse("""{"status":"error","error":{"message":"invalid API key"}}"""))
        assertNull(AcoustId.parse("""{"status":"ok","results":[]}"""))
    }
}
