package app.ciel.haze.download

import app.ciel.haze.data.model.Song
import app.ciel.haze.data.model.BrowseType

internal data class CatalogDownloadPlan(val ids: List<String>, val toQueue: List<Song>)

internal fun showsBrowseShuffle(fromCard: Boolean, type: BrowseType): Boolean = fromCard || type == BrowseType.ARTIST

internal fun catalogDownloadPlan(
    songs: List<Song>,
    saved: Set<String>,
    active: Map<String, DownloadState>,
): CatalogDownloadPlan {
    val distinct = songs.distinctBy { it.videoId }
    return CatalogDownloadPlan(
        distinct.map { it.videoId },
        distinct.filter { song ->
            song.videoId !in saved && active[song.videoId] !is DownloadState.Queued &&
                active[song.videoId] !is DownloadState.Running
        },
    )
}

internal data class CatalogProgress(val saved: Int, val total: Int, val waiting: Boolean) {
    val complete: Boolean get() = total > 0 && saved == total
}

internal fun catalogProgress(ids: List<String>, saved: Set<String>, active: Map<String, DownloadState>) =
    CatalogProgress(
        saved = ids.count { it in saved },
        total = ids.size,
        waiting = ids.any { active[it] is DownloadState.Queued || active[it] is DownloadState.Running },
    )
