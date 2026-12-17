package app.ciel.haze.ui.screens

import app.ciel.haze.ui.icons.Glyphs
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.ciel.haze.R
import app.ciel.haze.sharedui.resources.Res
import app.ciel.haze.sharedui.resources.spotify_logo
import app.ciel.haze.data.model.ShelfItem
import app.ciel.haze.data.settings.AppSettings
import app.ciel.haze.download.Downloads
import app.ciel.haze.download.SavedCollection
import app.ciel.haze.ui.components.PAGE_GUTTER
import app.ciel.haze.ui.components.ReplayCardRowSkeleton
import app.ciel.haze.ui.replay.ReplayCardRow
import app.ciel.haze.ui.replay.ReplayHeroCard
import app.ciel.haze.ui.replay.ReplayStoryPage

@Composable
fun libraryLinks(): List<LibraryLink> {
    val webdavConfigured by AppSettings.webdavUrl.collectAsStateWithLifecycle()
    val smbHost by AppSettings.smbHost.collectAsStateWithLifecycle()
    val smbShare by AppSettings.smbShare.collectAsStateWithLifecycle()
    val showCacheFolder by AppSettings.showCacheFolder.collectAsStateWithLifecycle()
    val spotifyConnected by AppSettings.spotifySpdcToken.collectAsStateWithLifecycle()
    fun link(title: String, subtitle: String, browseId: String, icon: ImageVector = deviceFolderIcon(browseId) ?: Glyphs.Cloud) = LibraryLink(
        item = ShelfItem(
            title = title,
            subtitle = subtitle,
            thumbnailUrl = null,
            videoId = null,
            browseId = browseId,
        ),
        icon = icon,
    )
    return listOfNotNull(
        link(
            stringResource(R.string.downloads),
            stringResource(R.string.downloaded_songs),
            "local:downloads",
        ),
        link(
            stringResource(R.string.local_music),
            stringResource(R.string.audio_files_on_device),
            "local:all",
        ),
        link(
            stringResource(R.string.cached_songs),
            stringResource(R.string.cached_songs_subtitle),
            CACHE_FOLDER_BROWSE_ID,
        ).takeIf { showCacheFolder },
        link(
            stringResource(R.string.webdav),
            stringResource(R.string.webdav_subtitle),
            app.ciel.haze.data.webdav.WebDavConfig.BROWSE_ID,
        ).takeIf { webdavConfigured.isNotBlank() },
        link(
            stringResource(R.string.smb),
            stringResource(R.string.smb_subtitle),
            app.ciel.haze.data.smb.SmbConfig.BROWSE_ID,
        ).takeIf { smbHost.isNotBlank() && smbShare.isNotBlank() },
        link(
            stringResource(R.string.spotify),
            stringResource(if (spotifyConnected.isNotBlank()) R.string.spotify_library_subtitle else R.string.spotify_library_subtitle_signed_out),
            SPOTIFY_BROWSE_ID,
        ).copy(logo = Res.drawable.spotify_logo),
    )
}

@Composable
fun libraryDeviceItems(downloadedReleases: List<SavedCollection>): List<ShelfItem> {
    val downloadedPlaylist = stringResource(R.string.downloaded_playlist)
    return downloadedReleases.map { release ->
        ShelfItem(
            title = release.title,
            subtitle = release.subtitle.ifBlank { if (release.playlist) downloadedPlaylist else "" },
            thumbnailUrl = release.thumbnailUrl,
            videoId = null,
            browseId = Downloads.pageIdFor(release.id),
        )
    }
}

fun deviceFolderIcon(browseId: String): ImageVector? = when (browseId) {
    "local:downloads" -> Glyphs.Download
    "local:all" -> Glyphs.Folder
    CACHE_FOLDER_BROWSE_ID -> Glyphs.Storage
    app.ciel.haze.data.webdav.WebDavConfig.BROWSE_ID -> Glyphs.Cloud
    app.ciel.haze.data.smb.SmbConfig.BROWSE_ID -> Glyphs.Lan
    else -> null
}

const val SPOTIFY_BROWSE_ID = "app:spotify"

const val CACHE_FOLDER_BROWSE_ID = "local:cache"

@Composable
fun LibraryReplayEntry(
    cards: List<ReplayHeroCard>,
    loading: Boolean,
    holder: String,
    memberSince: String?,
    onOpenReplay: (ReplayStoryPage) -> Unit,
) {
    if (loading) {
        ReplayCardRowSkeleton()
    } else if (cards.isNotEmpty()) {
        ReplayCardRow(
            cards = cards,
            holder = holder,
            memberSince = memberSince,
            onCardClick = onOpenReplay,
            modifier = Modifier.padding(vertical = 6.dp),
            contentPadding = PaddingValues(horizontal = PAGE_GUTTER),
        )
    }
}
