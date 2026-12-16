package app.ciel.haze.data.sources

import app.ciel.haze.auth.NeteaseAccount
import app.ciel.haze.data.model.Song
import app.ciel.haze.data.netease.NeteaseClient
import app.ciel.haze.data.netease.NeteaseError
import app.ciel.haze.data.netease.NeteaseTrack

/**
 * NetEase Cloud Music as a catalogue: search and streams for the signed-in
 * account. What the account isn't entitled to comes back as a preview clip,
 * which is a miss here, never played as the song.
 */
class NeteaseSource(
    override val config: SourceConfig,
    private val client: () -> NeteaseClient = NeteaseAccount::client,
    private val signedIn: () -> Boolean = { NeteaseAccount.session.value.signedIn },
) : MusicSource, SourceRegistry.ConfigBacked {

    override val configId: String get() = config.id
    override val kind: SourceKind get() = SourceKind.NETEASE
    override val displayName: String get() = config.label.ifBlank { SourceKind.NETEASE.label }

    override suspend fun health(): SourceHealth {
        if (!signedIn()) return SourceHealth.Rejected("Sign in to NetEase to stream")
        return try {
            val profile = client().account() ?: return SourceHealth.Rejected("NetEase signed you out. Sign in again")
            SourceHealth.Ok(profile.nickname)
        } catch (_: NeteaseError.SignedOut) {
            SourceHealth.Rejected("NetEase signed you out. Sign in again")
        } catch (_: NeteaseError.RegionBlocked) {
            SourceHealth.Unreachable("NetEase is not available from this network")
        } catch (_: NeteaseError.Throttled) {
            SourceHealth.Unreachable("NetEase is rate-limiting requests")
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            SourceHealth.Unreachable(e.message ?: "NetEase did not answer")
        }
    }

    override suspend fun search(
        query: String,
        limit: Int,
        waitForAll: Boolean,
        request: StreamRequest?,
        target: TrackMatcher.Target?,
    ): List<Song> = client().search(query, limit).map { song(config.id, it) }

    override suspend fun stream(trackId: String, request: StreamRequest): SourceStream? {
        val id = trackId.toLongOrNull() ?: return null
        val url = client().songUrl(id, levelFor(request)) ?: return null
        if (url.trial) return null
        // Lossless asked for: a lossy substitute is a miss, so the resolver can look elsewhere.
        if (request == StreamRequest.Lossless && url.level !in LOSSLESS_LEVELS) return null
        val codec = url.url.substringBefore('?').substringAfterLast('.', "").lowercase().takeIf { it.isNotEmpty() }
        return SourceStream(
            url = url.url,
            format = StreamFormat(codec = codec, kbps = (url.bitrate / 1000).takeIf { it > 0 }),
        )
    }

    companion object {
        /** A NetEase track as a queueable [Song] that plays back through the source [configId]. */
        fun song(configId: String, t: NeteaseTrack): Song {
            val seconds = (t.durationMs / 1000).toInt()
            return Song(
                videoId = SourceRegistry.trackKey(configId, t.id.toString()),
                title = t.title,
                artist = t.artists.joinToString(", ").ifBlank { "Unknown Artist" },
                albumName = t.album,
                thumbnailUrl = t.artUrl,
                durationText = if (seconds > 0) "%d:%02d".format(seconds / 60, seconds % 60) else null,
            )
        }

        private val LOSSLESS_LEVELS = setOf("lossless", "hires", "jymaster")

        internal fun levelFor(request: StreamRequest): String = when (request) {
            StreamRequest.Lossless -> "lossless"
            is StreamRequest.Capped -> if (request.maxKbps >= 320) "exhigh" else "standard"
            StreamRequest.Best -> "exhigh"
        }
    }
}
