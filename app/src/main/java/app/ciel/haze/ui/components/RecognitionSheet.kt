package app.ciel.haze.ui.components

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.media.projection.MediaProjectionConfig
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.ciel.haze.R
import app.ciel.haze.data.settings.AppSettings
import app.ciel.haze.recognition.SongIndex
import app.ciel.haze.recognition.SongRecognizer
import app.ciel.haze.ui.icons.Icon
import app.ciel.haze.ui.icons.SfIcons

private enum class RecognitionInput { MICROPHONE, PLAYBACK }
private val listeningTimes = listOf(12, 20, 30)

/** Recognizes a short clip from the microphone or Android playback. */
@Composable
fun RecognitionSheet(
    onDismiss: () -> Unit,
    onPlayOnDevice: (videoId: String) -> Unit,
    onSearch: (query: String) -> Unit,
) {
    val context = LocalContext.current
    var source by rememberSaveable { mutableStateOf(RecognitionInput.MICROPHONE) }
    var duration by rememberSaveable { mutableIntStateOf(1) }
    var consent by remember { mutableStateOf<Intent?>(null) }
    var notice by remember { mutableStateOf<Int?>(null) }
    var awaitingConsent by remember { mutableStateOf(false) }
    var listening by remember { mutableStateOf(false) }
    var attempt by remember { mutableIntStateOf(0) }
    var progress by remember { mutableFloatStateOf(0f) }
    val matches = remember { mutableStateListOf<SongRecognizer.Result>() }
    val supportsPlayback = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
    val askPlayback = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        awaitingConsent = false
        val data = it.data
        if (it.resultCode == Activity.RESULT_OK && data != null) {
            consent = data
            listening = true
            attempt++
        } else {
            notice = R.string.recognition_capture_cancelled
        }
    }
    val startCapture: () -> Unit = {
        if (source == RecognitionInput.MICROPHONE) {
            awaitingConsent = false
            listening = true
            attempt++
        } else {
            try {
                val manager = checkNotNull(context.getSystemService(MediaProjectionManager::class.java))
                val capture = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    manager.createScreenCaptureIntent(MediaProjectionConfig.createConfigForDefaultDisplay())
                } else {
                    manager.createScreenCaptureIntent()
                }
                askPlayback.launch(capture)
            } catch (_: RuntimeException) {
                awaitingConsent = false
                notice = R.string.recognition_no_device_audio
            }
        }
    }
    val askAudio = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            startCapture()
        } else {
            awaitingConsent = false
            notice = R.string.recognition_mic_needed
        }
    }
    val start: () -> Unit = {
        notice = null
        consent = null
        progress = 0f
        awaitingConsent = true
        if (SongRecognizer.hasPermission(context)) startCapture()
        else askAudio.launch(Manifest.permission.RECORD_AUDIO)
    }

    LaunchedEffect(Unit) { SongIndex.refresh(context) }
    LaunchedEffect(listening, attempt) {
        if (!listening) return@LaunchedEffect
        val continuous = duration == listeningTimes.size
        val seconds = listeningTimes.getOrElse(duration) { listeningTimes[1] }
        val onResult: (SongRecognizer.Result) -> Unit = { result ->
            when (result) {
                is SongRecognizer.Result.OnPhone, is SongRecognizer.Result.Online -> {
                    matches.remove(result)
                    matches.add(0, result)
                    if (matches.size > 5) matches.removeAt(matches.lastIndex)
                    notice = null
                }
                is SongRecognizer.Result.NotFound -> notice =
                    if (result.triedOnline) R.string.recognition_not_found else R.string.recognition_not_found_offline
                SongRecognizer.Result.NoPlaybackAudio -> notice = R.string.recognition_no_device_audio
                SongRecognizer.Result.OnlineUnavailable -> notice = R.string.recognition_acoustid_unavailable
                SongRecognizer.Result.NoMicrophone -> notice = R.string.recognition_mic_needed
            }
        }
        val onProgress: (Float) -> Unit = { progress = it }
        when (source) {
            RecognitionInput.MICROPHONE -> SongRecognizer.recognize(context, seconds, continuous, onProgress, onResult)
            RecognitionInput.PLAYBACK -> {
                val grant = consent
                if (grant != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    SongRecognizer.recognizePlayback(context, grant, seconds, continuous, onProgress, onResult)
                } else onResult(SongRecognizer.Result.NoPlaybackAudio)
            }
        }
        listening = false
        consent = null
    }

    GlassSheet(onDismissRequest = onDismiss) { dismiss ->
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                stringResource(R.string.song_recognition),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            val canConfigure = !listening && !awaitingConsent
            if (supportsPlayback) PillSegmentedControl(
                options = listOf(
                    stringResource(R.string.recognition_source_microphone),
                    stringResource(R.string.recognition_source_device),
                ),
                selectedIndex = source.ordinal,
                onSelect = { source = RecognitionInput.entries[it] },
                modifier = Modifier.fillMaxWidth(),
                enabled = canConfigure,
            )
            PillSegmentedControl(
                options = listeningTimes.map { stringResource(R.string.seconds_short, it) } + stringResource(R.string.recognition_continuous),
                selectedIndex = duration,
                onSelect = { duration = it },
                modifier = Modifier.fillMaxWidth(),
                enabled = canConfigure,
            )
            Pulse(listening && progress < 1f)
            val message = when {
                listening && progress >= 1f -> R.string.recognition_matching
                listening && source == RecognitionInput.PLAYBACK -> R.string.recognition_listening_device
                listening -> R.string.recognition_listening
                else -> notice
            }
            message?.let { Message(stringResource(it)) }
            if (listening) {
                if (progress < 1f) LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                else LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            } else if (source == RecognitionInput.PLAYBACK && notice == null) {
                Message(stringResource(R.string.recognition_device_consent))
            }
            Button(
                onClick = {
                    if (listening) {
                        listening = false
                        consent = null
                    } else start()
                },
                enabled = !awaitingConsent,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(when {
                    listening -> R.string.recognition_stop
                    notice != null -> R.string.recognition_try_again
                    else -> R.string.recognition_start
                }))
            }
            for (match in matches) {
                when (match) {
                    is SongRecognizer.Result.OnPhone -> Found(
                        match.title, match.artist, stringResource(R.string.recognition_on_phone),
                        onSearch = { onSearch("${match.title} ${match.artist}".trim()); dismiss() },
                        onPlay = { onPlayOnDevice(match.videoId); dismiss() },
                    )
                    is SongRecognizer.Result.Online -> Found(
                        match.title, match.artist, stringResource(R.string.recognition_online),
                        onSearch = { onSearch("${match.title} ${match.artist}".trim()); dismiss() },
                    )
                    else -> Unit
                }
            }
        }
    }
}

@Composable
private fun Pulse(listening: Boolean) {
    val reducedMotion by AppSettings.reduceAnimation.collectAsStateWithLifecycle()
    val pulse = if (listening && !reducedMotion) {
        val animated by rememberInfiniteTransition(label = "listen").animateFloat(
            0.92f, 1.05f, infiniteRepeatable(tween(700), RepeatMode.Reverse), label = "pulse",
        )
        animated
    } else 1f
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.size(84.dp).scale(pulse).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.18f), CircleShape),
    ) {
        Icon(SfIcons.GraphicEq, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(38.dp))
    }
}

@Composable
private fun Message(text: String) = Text(
    text,
    style = MaterialTheme.typography.bodyMedium,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
    textAlign = TextAlign.Center,
    modifier = Modifier.fillMaxWidth(),
)

@Composable
private fun Found(title: String, artist: String, where: String, onSearch: () -> Unit, onPlay: (() -> Unit)? = null) {
    Column(
        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f), RoundedCornerShape(18.dp))
            .padding(start = 16.dp, end = 8.dp, top = 12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
        if (artist.isNotBlank()) Text(artist, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(where, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(Modifier.align(Alignment.End)) {
            TextButton(onClick = onSearch) { Text(stringResource(R.string.recognition_search)) }
            onPlay?.let { TextButton(onClick = it) { Text(stringResource(R.string.recognition_play)) } }
        }
    }
}

@Composable
private fun Actions(content: @Composable () -> Unit) {
    Spacer(Modifier.height(16.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End), modifier = Modifier.fillMaxWidth().padding(top = 4.dp)) { content() }
}
