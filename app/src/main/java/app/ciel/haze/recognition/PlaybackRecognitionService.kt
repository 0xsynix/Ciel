package app.ciel.haze.recognition

import android.app.Activity
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.annotation.RequiresApi
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import app.ciel.haze.R
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.UUID

/** Holds Android's user-approved audio projection only for the recording. */
@RequiresApi(Build.VERSION_CODES.Q)
class PlaybackRecognitionService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var capturing = false

    override fun onBind(intent: Intent?) = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val request = pending
        val consent = intent?.let { IntentCompat.getParcelableExtra(it, EXTRA_CONSENT, Intent::class.java) }
        if (request == null || consent == null || intent?.getStringExtra(EXTRA_ID) != request.id) {
            if (!capturing) stopSelf(startId)
            return START_NOT_STICKY
        }
        if (capturing) return START_NOT_STICKY
        capturing = true
        scope.launch {
            var projection: MediaProjection? = null
            val callback = object : MediaProjection.Callback() {
                override fun onStop() {
                    request.frames.close()
                    request.nextRound.close()
                }
            }
            try {
                val channel = NotificationChannel(CHANNEL, getString(R.string.song_recognition), NotificationManager.IMPORTANCE_LOW)
                getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
                val notification = NotificationCompat.Builder(this@PlaybackRecognitionService, CHANNEL)
                    .setSmallIcon(R.drawable.ic_notification_logo)
                    .setContentTitle(getString(R.string.song_recognition))
                    .setContentText(getString(R.string.recognition_listening_device))
                    .setOngoing(true)
                    .build()
                ServiceCompat.startForeground(this@PlaybackRecognitionService, NOTIFICATION, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
                projection = getSystemService(MediaProjectionManager::class.java)
                    .getMediaProjection(Activity.RESULT_OK, consent)
                val activeProjection = projection ?: return@launch
                activeProjection.registerCallback(callback, Handler(Looper.getMainLooper()))
                do {
                    request.progress(0f)
                    val pcm = SongRecognizer.recordPlayback(activeProjection, request.seconds, request.progress) ?: break
                    request.frames.send(pcm)
                } while (request.continuous && request.nextRound.receiveCatching().isSuccess)
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                // The receiver reports when Android could not supply a recording.
            } finally {
                projection?.unregisterCallback(callback)
                projection?.stop()
                request.frames.close()
                request.nextRound.close()
                capturing = false
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL = "recognition_playback"
        private const val NOTIFICATION = 3108
        private const val EXTRA_CONSENT = "consent"
        private const val EXTRA_ID = "request_id"
        private val captureLock = Mutex()
        private var pending: Capture? = null

        private class Capture(val seconds: Int, val continuous: Boolean, val progress: (Float) -> Unit) {
            val id = UUID.randomUUID().toString()
            val frames = Channel<ShortArray>()
            val nextRound = Channel<Unit>(capacity = 1)
        }

        suspend fun capture(
            context: Context,
            consent: Intent,
            seconds: Int,
            continuous: Boolean,
            progress: (Float) -> Unit,
            onClip: suspend (ShortArray?) -> Unit,
        ) =
            withContext(Dispatchers.Main.immediate) {
                captureLock.withLock {
                    val app = context.applicationContext
                    val request = Capture(seconds, continuous, progress)
                    val service = Intent(app, PlaybackRecognitionService::class.java)
                        .putExtra(EXTRA_CONSENT, consent)
                        .putExtra(EXTRA_ID, request.id)
                    pending = request
                    try {
                        try {
                            ContextCompat.startForegroundService(app, service)
                        } catch (_: RuntimeException) {
                            onClip(null)
                            return@withLock
                        }
                        do {
                            val pcm = withTimeoutOrNull((seconds + 10) * 1_000L) {
                                request.frames.receiveCatching().getOrNull()
                            }
                            onClip(pcm)
                            if (!continuous || pcm == null) break
                        } while (request.nextRound.trySend(Unit).isSuccess)
                    } finally {
                        pending = null
                        request.frames.cancel()
                        request.nextRound.cancel()
                        app.stopService(service)
                    }
                }
            }
    }
}
