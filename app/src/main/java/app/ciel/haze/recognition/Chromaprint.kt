package app.ciel.haze.recognition

/**
 * One recording's Chromaprint fingerprint: [encoded] is the compressed base64
 * form AcoustID's lookup takes, [frames] the raw 32-bit frames (about eight a
 * second) that [FingerprintMatch] compares against songs on the phone.
 */
class Fingerprint(val encoded: String, val frames: IntArray)

/** Chromaprint 1.6.2, built into the app (native/third_party/chromaprint). */
object Chromaprint {
    private val loaded = runCatching { System.loadLibrary("ciel_fingerprint") }.isSuccess

    /** Interleaved 16-bit PCM in; null when the library or the audio can't make one. */
    fun fingerprint(pcm: ShortArray, sampleRate: Int, channels: Int): Fingerprint? =
        if (!loaded || pcm.isEmpty()) null else nativeFingerprint(pcm, sampleRate, channels)

    private external fun nativeFingerprint(pcm: ShortArray, sampleRate: Int, channels: Int): Fingerprint?
}

/**
 * How alike two raw fingerprints are, the way AcoustID compares them: slide the
 * short one along the long one and count the bits that differ where they overlap.
 */
object FingerprintMatch {
    /** Frames that must overlap before a score means anything: about five seconds. */
    const val MIN_OVERLAP = 40

    /** 1 for identical, around 0.5 for unrelated audio; the best over every offset. */
    fun similarity(clip: IntArray, song: IntArray): Double {
        if (clip.size < MIN_OVERLAP || song.size < MIN_OVERLAP) return 0.0
        var best = 0.0
        for (offset in -(clip.size - MIN_OVERLAP)..(song.size - MIN_OVERLAP)) {
            val start = maxOf(0, -offset)
            val end = minOf(clip.size, song.size - offset)
            var differing = 0L
            for (i in start until end) {
                differing += Integer.bitCount(clip[i] xor song[i + offset])
            }
            val overlap = end - start
            val score = 1.0 - differing.toDouble() / (overlap * 32.0)
            if (score > best) best = score
        }
        return best
    }
}
