package app.ciel.haze.recognition

class Fingerprint(val encoded: String, val frames: IntArray)

object Chromaprint {
    private val loaded = runCatching { System.loadLibrary("ciel_fingerprint") }.isSuccess

    fun fingerprint(pcm: ShortArray, sampleRate: Int, channels: Int): Fingerprint? =
        if (!loaded || pcm.isEmpty()) null else nativeFingerprint(pcm, sampleRate, channels)

    private external fun nativeFingerprint(pcm: ShortArray, sampleRate: Int, channels: Int): Fingerprint?
}

object FingerprintMatch {
    const val MIN_OVERLAP = 40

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
