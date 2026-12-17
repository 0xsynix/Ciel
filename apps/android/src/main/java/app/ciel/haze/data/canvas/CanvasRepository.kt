package app.ciel.haze.data.canvas

import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.async
import app.ciel.haze.data.DebugLog as Log
import app.ciel.haze.data.model.Song
import app.ciel.haze.data.settings.AppSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

object CanvasRepository {

    private const val TAG = "CanvasRepository"
    private const val CACHE_SIZE = 64

    private class Entry(val artwork: CanvasArtwork?, val withAlbum: Boolean)

    private val cache = object : LinkedHashMap<String, Entry>(CACHE_SIZE, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Entry>) =
            size > CACHE_SIZE
    }

    private val lock = Mutex()

    suspend fun canvasFor(song: Song): CanvasArtwork? {
        if (song.videoId.isBlank() && (song.localUri != null || song.localPath != null)) return null

        val title = song.title.cleaned()
        val artist = song.artist.cleaned()
        if (title.isBlank() || artist.isBlank()) return null

        val album = song.albumName
        val key = cacheKey("song|${song.videoId}")

        return resolve(key, album != null) {
            firstHit(
                *AppSettings.canvasOrder.value.map { provider ->
                    suspend {
                        when (provider) {
                            CanvasProvider.COMMUNITY -> CommunityCanvas.search(title, artist, album)
                            CanvasProvider.APPLE -> AppleMusicCanvas.search(title, artist, album)
                            CanvasProvider.TIDAL -> TidalCanvas.search(title, artist, album)
                            CanvasProvider.SPOTIFY ->
                                if (AppSettings.disableSpotifyCanvas.value) null else SpotifyCanvas.search(title, artist, album)
                        }
                    }
                }.toTypedArray(),
            ) { it.matches(title, artist, album) }
        }
    }

    suspend fun shareClipsFor(song: Song): Map<CanvasSource, CanvasArtwork> = coroutineScope {
        val playing = cached(song)
        val title = song.title.cleaned()
        val artist = song.artist.cleaned()
        if (title.isBlank() || artist.isBlank()) {
            return@coroutineScope playing?.let { mapOf(it.source to it) }.orEmpty()
        }
        val album = song.albumName ?: playing?.album
        fun CanvasArtwork?.ok() = this?.takeIf { it.matches(title, artist, album) }
        val apple = async(Dispatchers.IO) {
            if (playing?.source == CanvasSource.APPLE) playing
            else runCatching { AppleMusicCanvas.search(title, artist, album) }.getOrNull().ok()
        }
        val spotify = async(Dispatchers.IO) {
            when {
                AppSettings.disableSpotifyCanvas.value -> null
                playing?.source == CanvasSource.SPOTIFY -> playing
                else -> runCatching { SpotifyCanvas.search(title, artist, album) }.getOrNull().ok()
            }
        }
        buildMap {
            if (playing?.source == CanvasSource.OTHER) put(CanvasSource.OTHER, playing)
            apple.await()?.let { put(CanvasSource.APPLE, it) }
            spotify.await()?.let { put(CanvasSource.SPOTIFY, it) }
        }
    }

    fun cached(song: Song): CanvasArtwork? {
        val key = cacheKey("song|${song.videoId}")
        return synchronized(cache) { cache[key]?.artwork }
            ?.takeUnless { AppSettings.disableSpotifyCanvas.value && it.source == CanvasSource.SPOTIFY }
    }

    suspend fun canvasForAlbum(album: String, artist: String): CanvasArtwork? {
        val name = album.cleaned()
        val credit = artist.cleaned()
        if (name.isBlank() || credit.isBlank()) return null

        return resolve(cacheKey("album|$name|$credit"), withAlbum = true) {
            firstHit(
                *AppSettings.canvasOrder.value.map { provider ->
                    suspend {
                        when (provider) {
                            CanvasProvider.COMMUNITY -> CommunityCanvas.searchAlbum(name, credit)
                            CanvasProvider.APPLE -> AppleMusicCanvas.searchAlbum(name, credit)
                            CanvasProvider.TIDAL -> TidalCanvas.searchAlbum(name, credit)
                            CanvasProvider.SPOTIFY ->
                                if (AppSettings.disableSpotifyCanvas.value) null else SpotifyCanvas.searchAlbum(name, credit)
                        }
                    }
                }.toTypedArray(),
            ) { it.matches(name, credit, name) }
        }
    }

    private fun cacheKey(base: String): String =
        "$base|order=${AppSettings.canvasOrder.value.joinToString(",")}|spotifyDisabled=${AppSettings.disableSpotifyCanvas.value}"

    private suspend fun resolve(
        key: String,
        withAlbum: Boolean,
        lookUp: suspend () -> CanvasArtwork?,
    ): CanvasArtwork? = lock.withLock {
        synchronized(cache) {
            cache[key]?.let {
                if (it.reusable(withAlbum) &&
                    !(AppSettings.disableSpotifyCanvas.value && it.artwork?.source == CanvasSource.SPOTIFY)
                ) return@withLock it.artwork
            }
        }
        val found = withContext(Dispatchers.IO) { lookUp() }
        if (AppSettings.disableSpotifyCanvas.value && found?.source == CanvasSource.SPOTIFY) return@withLock null
        synchronized(cache) { cache[key] = Entry(found, withAlbum) }
        found
    }

    private fun Entry.reusable(withAlbum: Boolean): Boolean =
        artwork != null || this.withAlbum || !withAlbum

    private suspend fun firstHit(
        vararg sources: suspend () -> CanvasArtwork?,
        accept: (CanvasArtwork) -> Boolean,
    ): CanvasArtwork? {
        for (source in sources) {
            val found = runCatching { source() }
                .onFailure { Log.d(TAG, "source failed: ${it.message}") }
                .getOrNull()
                ?: continue
            if (!accept(found)) {
                Log.d(TAG, "rejected '${found.title}' by '${found.artist}'")
                continue
            }
            return found
        }
        return null
    }

    private fun String.cleaned(): String = replace(NOISE, " ")
        .substringBefore(" | ")
        .replace(Regex("\\s+"), " ")
        .trim()
        .ifBlank { this }

    private val NOISE = Regex(
        """\((?:from|official|lyrical|video|audio)[^)]*\)|\[[^]]*]|""" +
            """\b(?:official (?:video|audio|music video)|lyrical|full song|4k video)\b""",
        RegexOption.IGNORE_CASE,
    )
}
