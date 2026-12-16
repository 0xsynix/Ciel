package app.ciel.haze.recognition

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioAttributes
import android.media.AudioPlaybackCaptureConfiguration
import android.media.AudioRecord
import android.media.MediaRecorder
import android.media.projection.MediaProjection
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withContext
import kotlin.coroutines.coroutineContext

/**
 * Listens through the microphone or playback capture and names the song from
 * the songs on this phone. Everything stays on the device.
 */
object SongRecognizer {
    private const val RATE = 44_100
    /** Above unrelated audio (~0.5) with room for a phone mic's noise. */
    private const val LOCAL_THRESHOLD = 0.62

    sealed interface Result {
        data class OnPhone(val videoId: String, val title: String, val artist: String) : Result
        /** Not one of the songs on this phone. */
        data object NotFound : Result
        data object NoMicrophone : Result
        data object NoPlaybackAudio : Result
    }

    fun hasPermission(context: Context) =
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    /** [progress] gets 0..1 while listening. */
    suspend fun recognize(
        context: Context,
        seconds: Int,
        continuous: Boolean,
        progress: (Float) -> Unit,
        onResult: (Result) -> Unit,
    ) {
        if (!hasPermission(context)) {
            onResult(Result.NoMicrophone)
            return
        }
        do {
            progress(0f)
            val pcm = record(seconds, progress, null)
            onResult(if (pcm != null) identify(context, pcm) else Result.NoMicrophone)
        } while (pcm != null && continuous)
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    suspend fun recognizePlayback(
        context: Context,
        consent: Intent,
        seconds: Int,
        continuous: Boolean,
        progress: (Float) -> Unit,
        onResult: (Result) -> Unit,
    ) {
        PlaybackRecognitionService.capture(context, consent, seconds, continuous, progress) { pcm ->
            val audible = pcm != null && withContext(Dispatchers.Default) { pcm.any { kotlin.math.abs(it.toInt()) > 64 } }
            onResult(if (audible && pcm != null) identify(context, pcm) else Result.NoPlaybackAudio)
        }
    }

    private suspend fun identify(context: Context, pcm: ShortArray): Result {
        val fingerprint = withContext(Dispatchers.Default) { Chromaprint.fingerprint(pcm, RATE, 1) }
            ?: return Result.NotFound
        val (entry, score) = SongIndex.match(context, fingerprint.frames) ?: return Result.NotFound
        return if (score >= LOCAL_THRESHOLD) Result.OnPhone(entry.videoId, entry.title, entry.artist) else Result.NotFound
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    internal suspend fun recordPlayback(projection: MediaProjection, seconds: Int, progress: (Float) -> Unit) =
        record(seconds, progress, projection)

    @SuppressLint("MissingPermission") // checked by recognize()
    private suspend fun record(seconds: Int, progress: (Float) -> Unit, projection: MediaProjection?): ShortArray? = withContext(Dispatchers.IO) {
        val minBuffer = AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        if (minBuffer <= 0) return@withContext null
        val recorder = runCatching {
            val format = AudioFormat.Builder().setSampleRate(RATE).setChannelMask(AudioFormat.CHANNEL_IN_MONO)
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT).build()
            val builder = AudioRecord.Builder().setAudioFormat(format).setBufferSizeInBytes(minBuffer * 4)
            if (projection != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val capture = AudioPlaybackCaptureConfiguration.Builder(projection)
                    .addMatchingUsage(AudioAttributes.USAGE_MEDIA)
                    .addMatchingUsage(AudioAttributes.USAGE_GAME)
                    .addMatchingUsage(AudioAttributes.USAGE_UNKNOWN)
                    .build()
                builder.setAudioPlaybackCaptureConfig(capture)
            } else {
                builder.setAudioSource(MediaRecorder.AudioSource.MIC)
            }
            builder.build()
        }.getOrNull() ?: return@withContext null
        val out = ShortArray(RATE * seconds)
        try {
            if (recorder.state != AudioRecord.STATE_INITIALIZED) return@withContext null
            recorder.startRecording()
            var filled = 0
            while (filled < out.size) {
                coroutineContext.ensureActive()
                val n = recorder.read(out, filled, minOf(minBuffer, out.size - filled))
                if (n <= 0) return@withContext null
                filled += n
                progress(filled.toFloat() / out.size)
            }
            out
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            null
        } finally {
            runCatching { recorder.stop() }
            recorder.release()
        }
    }
}
