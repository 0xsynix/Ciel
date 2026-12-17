package app.ciel.haze.data

import app.ciel.haze.data.model.Song

data class ArtistRelease(val id: String, val title: String, val thumbnailUrl: String?, val songs: List<Song>)

/** Follow every continuation, refusing cycles instead of returning a partial catalog. */
internal suspend fun <T> collectCatalogPages(
    first: List<T>,
    continuation: String?,
    next: suspend (String) -> Pair<List<T>, String?>,
): List<T> {
    val rows = first.toMutableList()
    val seen = HashSet<String>()
    var token = continuation
    while (token != null) {
        check(seen.add(token)) { "Repeated catalog continuation" }
        val page = next(token)
        check(page.first.isNotEmpty()) { "Empty catalog continuation" }
        rows += page.first
        token = page.second
    }
    return rows
}

internal fun distinctCatalog(releases: List<ArtistRelease>): List<ArtistRelease> {
    val seen = HashSet<String>()
    return releases.distinctBy { it.id }.map { release ->
        release.copy(songs = release.songs.filter { seen.add(it.videoId) })
    }.filter { it.songs.isNotEmpty() }
}

fun needsCatalogConfirmation(trackCount: Int): Boolean = trackCount > 200
