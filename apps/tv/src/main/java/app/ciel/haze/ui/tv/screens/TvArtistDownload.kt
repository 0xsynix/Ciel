package app.ciel.haze.ui.tv.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import app.ciel.haze.data.ArtistRelease
import app.ciel.haze.data.YtMusicRepository
import app.ciel.haze.data.needsCatalogConfirmation
import app.ciel.haze.data.model.Song
import app.ciel.haze.data.settings.AppSettings
import app.ciel.haze.download.DownloadState
import app.ciel.haze.download.DownloadStore
import app.ciel.haze.download.Downloads
import app.ciel.haze.download.SavedArtistCatalog
import app.ciel.haze.download.catalogDownloadPlan
import app.ciel.haze.download.catalogProgress
import app.ciel.haze.ui.tv.components.TvButton
import app.ciel.haze.ui.tv.components.TvDialog
import app.ciel.haze.ui.tv.components.TvDialogButton
import app.ciel.haze.ui.tv.theme.TvGlass
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Remote-friendly access to the phone's existing download queue. */
@Composable
internal fun TvArtistDownload(id: String) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val saved by Downloads.saved.collectAsState()
    val active by Downloads.active.collectAsState()
    val catalogs by Downloads.artistCatalogs.collectAsState()
    val previous = catalogs[id]
    val progress = previous?.let { catalogProgress(it.videoIds, saved.keys, active) }
    var loading by remember(id) { mutableStateOf(false) }
    var job by remember(id) { mutableStateOf<Job?>(null) }
    var confirmation by remember(id) { mutableStateOf<List<ArtistRelease>?>(null) }
    var pending by remember(id) { mutableStateOf<List<Song>?>(null) }
    var message by remember(id) { mutableStateOf<String?>(null) }

    fun enqueue(songs: List<Song>) {
        val plan = catalogDownloadPlan(songs, Downloads.saved.value.keys, Downloads.active.value)
        Downloads.rememberArtistCatalog(id, SavedArtistCatalog(plan.ids, plan.toQueue.map { it.videoId }))
        plan.toQueue.forEach { Downloads.enqueue(context, it) }
        message = if (plan.toQueue.isEmpty()) "Already downloaded or queued." else "Download queued."
    }
    val storage = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val songs = pending
        pending = null
        if (granted && songs != null) enqueue(songs)
        else message = "Storage permission was denied."
    }
    val notifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    fun queue(releases: List<ArtistRelease>) {
        val songs = releases.flatMap { it.songs }
        if (!AppSettings.downloadsAllowedNow && songs.none { Downloads.servableFromCache(it.videoId) }) {
            message = "Downloads are unavailable on this connection."
            return
        }
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            notifications.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        if (AppSettings.exportDownloads.value && DownloadStore.needsLegacyPermission() &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
            pending = songs
            storage.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        } else enqueue(songs)
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        TvButton(
            text = when {
                loading -> "Cancel catalog lookup"
                progress?.waiting == true -> "Cancel artist downloads"
                else -> "Download artist"
            },
            onClick = {
                when {
                    loading -> { job?.cancel(); loading = false }
                    progress?.waiting == true -> {
                        previous?.requestedIds?.forEach { track ->
                            if (Downloads.active.value[track] is DownloadState.Queued ||
                                Downloads.active.value[track] is DownloadState.Running) Downloads.cancel(track)
                        }
                        message = "Downloads canceled."
                    }
                    else -> {
                        message = null
                        loading = true
                        job = scope.launch {
                            try {
                                YtMusicRepository.artistCatalog(id).fold(
                                    onSuccess = { releases ->
                                        if (needsCatalogConfirmation(releases.sumOf { it.songs.size })) confirmation = releases
                                        else queue(releases)
                                    },
                                    onFailure = { error ->
                                        if (error is kotlinx.coroutines.CancellationException) throw error
                                        message = "Could not load the artist catalog."
                                    },
                                )
                            } finally { loading = false; job = null }
                        }
                    }
                }
            },
        )
        val label = if (progress?.waiting == true) "${progress.saved} / ${progress.total} downloaded" else message
        if (label != null) Text(label, color = TvGlass.TextSecondary)
    }
    confirmation?.let { releases ->
        TvDialog(
            title = "Download artist?",
            message = "Download ${releases.sumOf { it.songs.size }} songs? This may use substantial storage and data.",
            onDismissRequest = { confirmation = null },
        ) {
            TvDialogButton(text = "Download", initialFocus = true, onClick = { confirmation = null; queue(releases) })
            TvDialogButton(text = "Cancel", onClick = { confirmation = null })
        }
    }
}
