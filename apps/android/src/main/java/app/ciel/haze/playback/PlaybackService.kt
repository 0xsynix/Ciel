@file:androidx.media3.common.util.UnstableApi

package app.ciel.haze.playback

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.MediaMetadataRetriever
import android.media.audiofx.AudioEffect
import android.net.Uri
import android.widget.Toast
import android.os.Bundle
import android.os.Handler
import android.os.SystemClock
import app.ciel.haze.data.TelemetryProvenance
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import android.util.Log
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.DeviceInfo
import androidx.media3.common.FlagSet
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.core.net.toUri
import androidx.core.app.NotificationManagerCompat
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.SonicAudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.decoder.ffmpeg.FfmpegAudioRenderer
import androidx.media3.decoder.ffmpeg.FfmpegLibrary
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DecoderReuseEvaluation
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.Renderer
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.ShuffleOrder
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.audio.AudioRendererEventListener
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.audio.SilenceSkippingAudioProcessor
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.exoplayer.mediacodec.MediaCodecUtil
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener
import androidx.media3.exoplayer.upstream.BandwidthMeter
import androidx.media3.exoplayer.upstream.DefaultBandwidthMeter
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import androidx.media3.session.CommandButton
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaConstants
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaLibraryService.MediaLibrarySession
import androidx.media3.session.MediaLibraryService.LibraryParams
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionError
import androidx.media3.session.SessionResult
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.guava.await
import kotlinx.coroutines.guava.future
import app.ciel.haze.playback.audio.DspChain
import app.ciel.haze.playback.audio.EightDAudioProcessor
import app.ciel.haze.playback.audio.ReverbAudioProcessor
import app.ciel.haze.playback.cast.CastController
import app.ciel.haze.playback.cast.CastPlayback
import app.ciel.haze.playback.cast.CastSink
import app.ciel.haze.playback.cast.RemoteSpeaker
import app.ciel.haze.playback.cast.Speakers
import app.ciel.haze.playback.cast.CastStream
import app.ciel.haze.playback.audio.PrecisionAudioSink
import app.ciel.haze.playback.dsd.DsdExtractorsFactory
import app.ciel.haze.playback.audio.DirectAudioProbe
import app.ciel.haze.playback.audio.OutputNegotiator
import app.ciel.haze.playback.audio.PcmEncoding
import app.ciel.haze.playback.audio.SourceDescriptor
import app.ciel.haze.playback.audio.bitperfect.AndroidIdleReleaseScheduler
import app.ciel.haze.playback.audio.bitperfect.BitPerfectAudioSink
import app.ciel.haze.playback.audio.bitperfect.BitPerfectOutput
import app.ciel.haze.playback.audio.bitperfect.BitPerfectRoutingSink
import app.ciel.haze.playback.audio.bitperfect.DacVolume
import app.ciel.haze.playback.audio.bitperfect.usb.UsbDirectDevices
import app.ciel.haze.playback.audio.bluetooth.BluetoothAudioTracker
import app.ciel.haze.playback.audio.bluetooth.BluetoothTelemetry
import app.ciel.haze.MainActivity
import app.ciel.haze.data.listentogether.ListenTogether
import app.ciel.haze.data.listentogether.partyQueueIndexOf
import app.ciel.haze.data.listentogether.partyUpcomingAfter
import app.ciel.haze.R
import app.ciel.haze.data.LocalMediaRepository
import app.ciel.haze.data.OfflinePlaylists
import app.ciel.haze.data.offlineKey
import app.ciel.haze.data.canvas.CanvasRepository
import app.ciel.haze.data.innertube.InnertubeParser
import app.ciel.haze.data.YtMusicRepository
import app.ciel.haze.data.lyrics.EmbeddedLyrics
import app.ciel.haze.data.lyrics.LyricLine
import app.ciel.haze.data.lyrics.LyricsRepository
import app.ciel.haze.data.lyrics.LyricsSource
import app.ciel.haze.data.model.NOTIFICATION_ART_PX
import app.ciel.haze.data.model.PlaybackSourceType
import app.ciel.haze.data.model.QueueEntryIdentity
import app.ciel.haze.data.model.SearchFilter
import app.ciel.haze.data.model.SearchResult
import app.ciel.haze.data.model.BrowseItem
import app.ciel.haze.data.model.BrowseType
import app.ciel.haze.data.model.ShelfItem
import app.ciel.haze.data.model.artworkAt
import app.ciel.haze.data.model.QueueTier
import app.ciel.haze.data.sources.SourceRegistry
import app.ciel.haze.download.Downloads
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArraySet
import java.util.concurrent.atomic.AtomicLong
import app.ciel.haze.data.Http
import app.ciel.haze.auth.SignedIn
import app.ciel.haze.data.LikeState
import app.ciel.haze.data.NerdStats
import app.ciel.haze.data.TrackLog
import app.ciel.haze.data.discord.DiscordRPC
import app.ciel.haze.data.discord.discordAudioQualityLine
import app.ciel.haze.data.innertube.PlaybackTracker
import app.ciel.haze.data.stats.ListeningRecorder
import app.ciel.haze.data.innertube.PlayerClient
import app.ciel.haze.data.innertube.StreamResolver
import app.ciel.haze.data.model.LikeStatus
import app.ciel.haze.data.model.Song
import app.ciel.haze.data.model.isUnresolvedSpotify
import app.ciel.haze.data.remote.RemoteArtworkStore
import app.ciel.haze.data.scrobbling.LastFM
import app.ciel.haze.data.scrobbling.ListenBrainzManager
import app.ciel.haze.data.scrobbling.ResonanceManager
import app.ciel.haze.data.scrobbling.ScrobbleRetry
import app.ciel.haze.data.scrobbling.ScrobbleManager
import app.ciel.haze.data.settings.AppSettings
import app.ciel.haze.data.settings.AudioQuality
import app.ciel.haze.data.settings.BitPerfectMode
import app.ciel.haze.data.settings.permits
import app.ciel.haze.data.settings.EqualizerMode
import app.ciel.haze.data.settings.OutputPcmMode
import app.ciel.haze.data.sources.SourceKind
import app.ciel.haze.data.sources.SourceResolver
import app.ciel.haze.data.sources.SourceStream
import app.ciel.haze.data.sources.StreamFormat
import app.ciel.haze.data.sources.TrackMatcher
import app.ciel.haze.playback.smart.AutomixAnalysisSource
import app.ciel.haze.playback.smart.VersionAudioAligner
import app.ciel.haze.ui.player.KaraokeStatus
import app.ciel.haze.ui.haptics.Haptic
import app.ciel.haze.ui.haptics.hapticsFor
import app.ciel.haze.ui.player.discardBlockedAutoMixAmbient
import app.ciel.haze.ui.player.prefetchAutoMixArtwork
import app.ciel.haze.widget.MediaWidget
import app.ciel.haze.widget.MediaWidgetSnapshot
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.combine
import app.ciel.haze.playback.karaoke.KaraokeMasks
import app.ciel.haze.playback.karaoke.TrackMasks
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.roundToInt
import kotlin.random.Random
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import java.util.Locale
import java.util.UUID


const val ACTION_TOGGLE_AUTOPLAY = "app.ciel.haze.action.TOGGLE_AUTOPLAY"

private val BOUNDED_CONTINUATION_RETRIES_MS = longArrayOf(2_000L, 5_000L, 15_000L)

const val ACTION_START_BOUNDED_CONTEXT = "app.ciel.haze.action.START_BOUNDED_CONTEXT"
const val ACTION_CLEAR_BOUNDED_CONTEXT = "app.ciel.haze.action.CLEAR_BOUNDED_CONTEXT"
const val EXTRA_BOUNDED_CONTEXT_SONGS = "ciel.boundedContext.songs"

const val ACTION_SWAP_VERSION = "app.ciel.haze.action.SWAP_VERSION"
const val EXTRA_SWAP_MEDIA_ITEM = "ciel.swap.media_item"

const val ACTION_TOGGLE_FAVORITE = "app.ciel.haze.action.TOGGLE_FAVORITE"

const val ACTION_TOGGLE_SHUFFLE = "app.ciel.haze.action.TOGGLE_SHUFFLE"

const val ACTION_START_STATION = "app.ciel.haze.action.START_STATION"
const val ACTION_PARTY_START = "app.ciel.haze.action.PARTY_START"
const val ACTION_PARTY_LEAVE = "app.ciel.haze.action.PARTY_LEAVE"
const val ACTION_REVERT_TO_ORIGINAL = "app.ciel.haze.action.REVERT_TO_ORIGINAL"
const val ACTION_SWAP_TO_VERSION = "app.ciel.haze.action.SWAP_TO_VERSION"

const val ACTION_BEGIN_RADIO_QUEUE = "app.ciel.haze.action.BEGIN_RADIO_QUEUE"
const val ACTION_COMMIT_RADIO_QUEUE = "app.ciel.haze.action.COMMIT_RADIO_QUEUE"

const val ACTION_UPGRADE_QUALITY = "app.ciel.haze.action.UPGRADE_QUALITY"

internal class ManualUpgradeThrottle(private val cooldownMs: Long) {
    private var lastAcceptedAtMs: Long? = null

    @Synchronized
    fun tryAcquire(nowMs: Long): Long {
        val previous = lastAcceptedAtMs
        if (previous != null) {
            val remaining = cooldownMs - (nowMs - previous)
            if (remaining > 0) return remaining
        }
        lastAcceptedAtMs = nowMs
        return 0L
    }
}


const val ACTION_QUEUE_DRAG = "app.ciel.haze.action.QUEUE_DRAG"
const val EXTRA_QUEUE_DRAG_ACTIVE = "ciel.queueDrag.active"

const val ACTION_QUEUE_MOVE_TO_USER = "app.ciel.haze.action.QUEUE_MOVE_TO_USER"
const val EXTRA_QUEUE_MOVE_INDEX = "ciel.queueMove.index"
const val EXTRA_QUEUE_MOVE_ENTRY = "ciel.queueMove.entry"
const val EXTRA_QUEUE_MOVE_MEDIA = "ciel.queueMove.media"

const val ACTION_QUEUE_REPLAY_HISTORY = "app.ciel.haze.action.QUEUE_REPLAY_HISTORY"

private const val INITIAL_STATION_TRACKS = 24

private const val ALIGNMENT_HEAD_TIMEOUT_MS = 20_000L

private const val ALIGNMENT_MEASURE_TIMEOUT_MS = 30_000L

private fun Song.canStartStation(): Boolean =
    videoId.isNotBlank() &&
        !videoId.startsWith("content://") &&
        !videoId.startsWith("file://")

@UnstableApi
class PlaybackService : MediaLibraryService() {

    private var mediaSession: MediaLibrarySession? = null
    private var sessionFacade: StableSessionPlayer? = null
    private val searchRanked = ConcurrentHashMap<String, List<SearchResult>>()
    private val searchEmptyAt = ConcurrentHashMap<String, Long>()
    private val songCache = ConcurrentHashMap<String, Song>()

    private var cachedRecents: Pair<Long, List<Song>>? = null
    private var cachedRecentsCookie: String? = null
    private val recentsMutex = Mutex()
    private val RECENTS_CACHE_TTL_MS = 30_000L

    private suspend fun cachedRecentsSongs(): List<Song>? = recentsMutex.withLock {
        val cookie = app.ciel.haze.data.innertube.Innertube.identity
        cachedRecents?.let { (at, songs) ->
            if (SystemClock.elapsedRealtime() - at < RECENTS_CACHE_TTL_MS && songs.isNotEmpty() &&
                cachedRecentsCookie == cookie
            ) return songs
        }
        val songs = try {
            withTimeoutOrNull(4000L) {
                YtMusicRepository.history().getOrNull()
            }
        } catch (_: Exception) {
            null
        }
        if (cookie != app.ciel.haze.data.innertube.Innertube.identity) return null
        if (!songs.isNullOrEmpty()) {
            cachedRecents = SystemClock.elapsedRealtime() to songs
            cachedRecentsCookie = cookie
            songs.forEach { songCache[it.videoId] = it }
        }
        songs
    }

    private var cachedQuickPicks: Pair<Long, List<Song>>? = null
    private var cachedQuickPicksCookie: String? = null
    private val quickPicksMutex = Mutex()
    private val QUICK_PICKS_CACHE_TTL_MS = 60_000L
    @Volatile private var quickPicksFailedAt = Long.MIN_VALUE / 2

    private suspend fun cachedQuickPicksSongs(): List<Song>? = quickPicksMutex.withLock {
        val cookie = app.ciel.haze.data.innertube.Innertube.identity
        cachedQuickPicks?.let { (at, songs) ->
            if (SystemClock.elapsedRealtime() - at < QUICK_PICKS_CACHE_TTL_MS && songs.isNotEmpty() &&
                cachedQuickPicksCookie == cookie
            ) return songs
        }
        if (SystemClock.elapsedRealtime() - quickPicksFailedAt < FAILURE_MEMO_MS) return null
        val recentsIds = snapshotRecents().mapTo(HashSet()) { it.videoId }
        val songs = try {
            withTimeoutOrNull(4000L) {
                val home = cachedHomeFeed()?.shelves
                YtMusicRepository.quickPicks(excludeSongIds = recentsIds, shelves = home).getOrNull()
            }
        } catch (_: Exception) {
            null
        }?.takeUnless {
            it.isEmpty()
        }
        if (songs == null) quickPicksFailedAt = SystemClock.elapsedRealtime()
        if (cookie != app.ciel.haze.data.innertube.Innertube.identity) return null
        if (!songs.isNullOrEmpty()) {
            cachedQuickPicks = SystemClock.elapsedRealtime() to songs
            cachedQuickPicksCookie = cookie
            songs.forEach { songCache[it.videoId] = it }
        }
        songs
    }

    private var cachedLiked: Pair<Long, List<Song>>? = null
    private var cachedLikedCookie: String? = null
    private var cachedLikedPage: YtMusicRepository.SongPage? = null

    private class ExpiredBrowseContextException :
        IllegalArgumentException("Browse context expired; reopen the folder")

    private class NothingToPlayException : IllegalStateException("Nothing to play")

    private class PartyLockedException : IllegalStateException("Party controls are locked")

    private class PlayedInPlaceException : IllegalStateException("Already queued; playing in place")

    private data class AutoBrowseContext(
        val page: YtMusicRepository.SongPage,
        val cookie: String?,
        val source: QueueSource,
    )

    private val autoBrowseContexts = LinkedHashMap<String, AutoBrowseContext>()

    private fun autoBrowseItems(
        songs: List<Song>,
        source: QueueSource,
        continuation: String? = null,
        cookie: String? = app.ciel.haze.data.innertube.Innertube.identity,
        withShuffle: Boolean = false,
    ): List<MediaItem> {
        if (songs.isEmpty()) return emptyList()
        val context = AutoBrowseContext(YtMusicRepository.SongPage(songs, continuation), cookie, source)
        val token = synchronized(autoBrowseContexts) {
            val existing = autoBrowseContexts.entries.firstOrNull { it.value == context }
            if (existing != null) {
                autoBrowseContexts.remove(existing.key)
                autoBrowseContexts[existing.key] = context
                existing.key
            } else {
                UUID.randomUUID().toString().also { key ->
                    if (autoBrowseContexts.size >= 32) autoBrowseContexts.remove(autoBrowseContexts.keys.first())
                    autoBrowseContexts[key] = context
                }
            }
        }
        val rows = songs.mapIndexed { index, song ->
            song.toMediaItem().buildUpon()
                .setMediaId(autoBrowseRowId(token, index, song.videoId, source.id))
                .build()
        }
        return if (withShuffle && songs.count { !it.isUnresolvedSpotify } >= 2) listOf(shuffleRow(autoShuffleId(token, source.id))) + rows else rows
    }

    @Volatile private var cachedExplore: Pair<String?, List<app.ciel.haze.data.model.MoodGenreSection>>? = null

    private suspend fun cachedExploreSections(): List<app.ciel.haze.data.model.MoodGenreSection>? {
        val identity = app.ciel.haze.data.innertube.Innertube.identity
        cachedExplore?.takeIf { it.first == identity }?.let { return it.second }
        val sections = withTimeoutOrNull(4000L) { YtMusicRepository.moodAndGenres().getOrNull() } ?: return null
        if (identity == app.ciel.haze.data.innertube.Innertube.identity && sections.isNotEmpty()) cachedExplore = identity to sections
        return sections
    }

    private fun shuffleRow(mediaId: String): MediaItem = MediaItem.Builder()
        .setMediaId(mediaId)
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(getString(R.string.shuffle))
                .setArtworkUri(Uri.parse("android.resource://$packageName/${R.drawable.ic_auto_shuffle_tile}"))
                .setIsPlayable(true)
                .setIsBrowsable(false)
                .setExtras(
                    Bundle().apply {
                        putInt(MediaConstants.EXTRAS_KEY_CONTENT_STYLE_SINGLE_ITEM, CONTENT_STYLE_LIST_ITEM_HINT_VALUE)
                    },
                )
                .build(),
        )
        .build()
    private val likedMutex = Mutex()
    private val LIKED_CACHE_TTL_MS = 60_000L

    private suspend fun cachedLikedSongs(): List<Song>? = likedMutex.withLock {
        val cookie = app.ciel.haze.data.innertube.Innertube.identity
        if (cookie == null) {
            cachedLiked = null
            cachedLikedPage = null
            cachedLikedCookie = null
            return null
        }
        if (cachedLikedCookie != null && cachedLikedCookie != cookie) {
            cachedLikedPage = null
            cachedLiked = null
        }
        cachedLiked?.let { (at, songs) ->
            if (SystemClock.elapsedRealtime() - at < LIKED_CACHE_TTL_MS && songs.isNotEmpty()) return songs
        }
        val page = try {
            withTimeoutOrNull(4000L) {
                val liked = YtMusicRepository.browseSongs(YtMusicRepository.LIKED_MUSIC)
                liked.getOrNull()?.takeIf { it.songs.isNotEmpty() }
                    ?: YtMusicRepository.browseSongs("LM").getOrNull()?.takeIf { it.songs.isNotEmpty() }
                    ?: run {
                        val libPlaylists = YtMusicRepository.libraryPlaylists().getOrNull()
                        val likedCard = libPlaylists?.firstOrNull {
                            it.browseId == "VLLM" || it.title.contains("liked", ignoreCase = true)
                        }
                        val likedBrowseId = likedCard?.browseId
                        if (likedBrowseId != null) {
                            YtMusicRepository.browseSongs(likedBrowseId).getOrNull()?.takeIf { it.songs.isNotEmpty() }
                        } else null
                    }
                    ?: YtMusicRepository.browseSongs("FEmusic_liked_videos").getOrNull()?.takeIf { it.songs.isNotEmpty() }
                    ?: if (liked.isFailure) null else YtMusicRepository.SongPage(emptyList(), null)
            }
        } catch (_: Exception) {
            null
        }
        if (cookie != app.ciel.haze.data.innertube.Innertube.identity) return null
        val songs = page?.songs ?: return null
        if (songs.isNotEmpty()) {
            cachedLikedPage = page
            cachedLiked = SystemClock.elapsedRealtime() to songs
            cachedLikedCookie = cookie
            songs.forEach { songCache[it.videoId] = it }
            LikeState.seedLiked(songs.mapTo(HashSet()) { it.videoId })
        }
        songs
    }

    private var cachedHome: Pair<Long, app.ciel.haze.data.model.HomeFeed>? = null
    private var cachedHomeCookie: String? = null
    private val homeMutex = Mutex()
    private val HOME_CACHE_TTL_MS = 60_000L
    private val HOME_NETWORK_TIMEOUT_MS = 2_500L

    private suspend fun cachedHomeFeed(): app.ciel.haze.data.model.HomeFeed? = homeMutex.withLock {
        val cookie = app.ciel.haze.data.innertube.Innertube.identity
        cachedHome?.let { (at, feed) ->
            if (SystemClock.elapsedRealtime() - at < HOME_CACHE_TTL_MS && cachedHomeCookie == cookie) return feed
        }
        val feed = try {
            withTimeoutOrNull(HOME_NETWORK_TIMEOUT_MS) {
                YtMusicRepository.home().getOrNull()
            }
        } catch (_: Exception) {
            null
        } ?: return null
        if (cookie != app.ciel.haze.data.innertube.Innertube.identity) return null
        cachedHome = SystemClock.elapsedRealtime() to feed
        cachedHomeCookie = cookie
        feed
    }

    private var cachedPlaylistCards: Pair<Long, List<ShelfItem>>? = null
    private var cachedPlaylistCookie: String? = null
    private val playlistsMutex = Mutex()
    private val PLAYLISTS_CACHE_TTL_MS = 60_000L

    private suspend fun fetchPlaylistCards(): List<ShelfItem>? = try {
        withTimeoutOrNull(3_000L) {
            YtMusicRepository.libraryPlaylists().getOrNull()
                ?: YtMusicRepository.userPlaylists().getOrNull()?.map {
                    ShelfItem(
                        title = it.title,
                        subtitle = it.subtitle,
                        thumbnailUrl = it.thumbnailUrl,
                        videoId = null,
                        browseId = "VL${it.playlistId}",
                    )
                }
        }
    } catch (_: Exception) {
        null
    }

    private suspend fun cachedPlaylistCards(): List<ShelfItem>? = playlistsMutex.withLock {
        val cookie = app.ciel.haze.data.innertube.Innertube.identity
        if (cookie == null) {
            cachedPlaylistCards = null
            cachedPlaylistCookie = null
            return null
        }
        if (cachedPlaylistCookie != null && cachedPlaylistCookie != cookie) {
            cachedPlaylistCards = null
        }
        cachedPlaylistCards?.let { (at, cards) ->
            if (SystemClock.elapsedRealtime() - at < PLAYLISTS_CACHE_TTL_MS && cards.isNotEmpty()) return cards
        }
        val cards = fetchPlaylistCards()
        if (cookie != app.ciel.haze.data.innertube.Innertube.identity) return null
        if (!cards.isNullOrEmpty()) {
            cachedPlaylistCards = SystemClock.elapsedRealtime() to cards
            cachedPlaylistCookie = cookie
        }
        cards
    }

    private fun snapshotRecents(): List<Song> =
        ofAccount(cachedRecents?.second, cachedRecentsCookie, app.ciel.haze.data.innertube.Innertube.identity).orEmpty()
    private fun snapshotQuickPicks(): List<Song> =
        ofAccount(cachedQuickPicks?.second, cachedQuickPicksCookie, app.ciel.haze.data.innertube.Innertube.identity).orEmpty()
    private fun snapshotLiked(): List<Song> =
        app.ciel.haze.data.innertube.Innertube.identity?.let { ofAccount(cachedLiked?.second, cachedLikedCookie, it) }.orEmpty()
    private fun snapshotPlaylistCards(): List<ShelfItem> =
        app.ciel.haze.data.innertube.Innertube.identity?.let { ofAccount(cachedPlaylistCards?.second, cachedPlaylistCookie, it) }.orEmpty()
    private fun snapshotHome(): app.ciel.haze.data.model.HomeFeed? =
        ofAccount(cachedHome?.second, cachedHomeCookie, app.ciel.haze.data.innertube.Innertube.identity)

    private fun isFresh(at: Long, ttlMs: Long): Boolean =
        SystemClock.elapsedRealtime() - at < ttlMs

    private fun isRecentsFresh(): Boolean =
        cachedRecents?.let { (at, songs) -> songs.isNotEmpty() && isFresh(at, RECENTS_CACHE_TTL_MS) } ?: false

    private fun isQuickPicksFresh(): Boolean =
        cachedQuickPicks?.let { (at, songs) -> songs.isNotEmpty() && isFresh(at, QUICK_PICKS_CACHE_TTL_MS) } ?: false

    private fun isLikedFresh(): Boolean =
        snapshotLiked().isNotEmpty() && cachedLiked?.let { (at, _) -> isFresh(at, LIKED_CACHE_TTL_MS) } == true

    private fun isPlaylistsFresh(): Boolean =
        snapshotPlaylistCards().isNotEmpty() && cachedPlaylistCards?.let { (at, _) -> isFresh(at, PLAYLISTS_CACHE_TTL_MS) } == true

    private fun refreshFolderInBackground(
        session: MediaLibrarySession,
        browser: MediaSession.ControllerInfo,
        parentId: String,
        params: LibraryParams?,
        fetch: suspend () -> Int,
    ) {
        scope.launch(Dispatchers.IO) {
            try {
                val freshCount = fetch()
                if (freshCount > 0) {
                    withContext(Dispatchers.Main) { session.notifyChildrenChanged(browser, parentId, freshCount, params) }
                }
            } catch (_: Exception) {
            }
        }
    }

    private val audioManager by lazy { getSystemService(AudioManager::class.java) }
    private val bluetoothTracker by lazy { BluetoothAudioTracker(this) }
    private var currentAudioInputFormat: Format? = null
    private val outputDeviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<AudioDeviceInfo>) {
            queueUndoRouteRevision++
            invalidateQueueUndo()
            AudioRouting.forget()
            resumeAfterBluetoothAudioConnects(addedDevices)
            requestOutputReconfiguration()
        }
        override fun onAudioDevicesRemoved(removedDevices: Array<AudioDeviceInfo>) {
            queueUndoRouteRevision++
            invalidateQueueUndo()
            if (removedDevices.any { it.id == AudioRouting.selectedId.value }) {
                AudioRouting.forget()
            }
            removedDevices.forEach { connectedBluetoothSinks.remove(it.id) }
            requestOutputReconfiguration()
        }
    }

    private var player: ExoPlayer? = null

    private var manuallyPaused: Boolean = false

    private fun isBluetoothAudioOutput(info: AudioDeviceInfo): Boolean =
        info.isSink && AudioRouting.kindOf(info.type) == AudioRouting.Kind.BLUETOOTH

    private val connectedBluetoothSinks = HashSet<Int>()

    private fun resumeAfterBluetoothAudioConnects(added: Array<out AudioDeviceInfo>) {
        val fresh = added.filter { isBluetoothAudioOutput(it) && connectedBluetoothSinks.add(it.id) }
        if (fresh.isEmpty()) return
        if (!AppSettings.autoPlayOnBluetoothConnection.value || manuallyPaused) return
        val p = mediaSession?.player ?: return
        if (p.currentMediaItem == null) return
        if (!p.isPlaying && p.playbackState != Player.STATE_ENDED) p.play()
    }

    private var spare: ExoPlayer? = null

    private var crossfade: CrossfadeController? = null

    private var configuredFloatOutput = false
    private var outputReconfigureJob: Job? = null

    private val spatialAudioProcessorA = SpatialAudioProcessor()
    private val spatialAudioProcessorB = SpatialAudioProcessor()
    private val eightDProcessorA = EightDAudioProcessor().apply { settings = AppSettings.eightDAudio.value }
    private val eightDProcessorB = EightDAudioProcessor().apply { settings = AppSettings.eightDAudio.value }
    private val reverbProcessorA = ReverbAudioProcessor().apply { settings = AppSettings.reverbAudio.value }
    private val reverbProcessorB = ReverbAudioProcessor().apply { settings = AppSettings.reverbAudio.value }
    private val equalizerProcessorA = EqualizerProcessor()
    private val equalizerProcessorB = EqualizerProcessor()
    private val transitionFilterA = TransitionFilterProcessor()
    private val transitionFilterB = TransitionFilterProcessor()

    private val loudnessA = LoudnessProcessor().apply { gainFor = ::loudnessGainFor }
    private val loudnessB = LoudnessProcessor().apply { gainFor = ::loudnessGainFor }
    private val karaokeA = KaraokeProcessor()
    private val karaokeB = KaraokeProcessor()
    private val karaokeMasks by lazy { KaraokeMasks(this) }
    private var karaokeTrack: TrackMasks? = null
    private var karaokeSilentTicks = 0
    private var loudnessRetryJob: Job? = null

    private var advertisedAudioEffectSessionId: Int = C.AUDIO_SESSION_ID_UNSET

    private var activeTrackIsDolbyAtmos = false

    private var activeFilter: TransitionFilterProcessor = transitionFilterA
    private var spareFilter: TransitionFilterProcessor = transitionFilterB

    private fun activeLoudness(): LoudnessProcessor =
        if (activeFilter === transitionFilterA) loudnessA else loudnessB

    private fun spareLoudness(): LoudnessProcessor =
        if (activeFilter === transitionFilterA) loudnessB else loudnessA

    private fun activeKaraoke(): KaraokeProcessor =
        if (activeFilter === transitionFilterA) karaokeA else karaokeB

    private fun syncKaraoke() {
        val exoPlayer = player ?: return
        val on = AppSettings.karaokeEnabled.value
        val active = activeKaraoke()
        val spare = if (active === karaokeA) karaokeB else karaokeA
        spare.enabled = false
        spare.setSources(null, null)
        active.enabled = on
        if (!on) {
            active.setSources(null, null)
            karaokeTrack = null
            karaokeSongId = null
            karaokeMasks.stop()
            return
        }
        val item = exoPlayer.currentMediaItem
        if (karaokeSongId == null) karaokeSongId = item?.mediaId
        active.levels = AppSettings.karaokeMix.value.stemLevels()
        val (current, upcoming) = karaokeMasks.follow(item?.karaokeItem(exoPlayer.duration), null)
        karaokeTrack = current
        active.setSources(current, upcoming)
    }

    private var karaokeSongId: String? = null

    private fun app.ciel.haze.ui.player.KaraokeMix.stemLevels(): FloatArray =
        FloatArray(app.ciel.haze.playback.karaoke.StemSeparator.STEMS).also {
            it[app.ciel.haze.playback.karaoke.StemSeparator.DRUMS] = drums
            it[app.ciel.haze.playback.karaoke.StemSeparator.BASS] = bass
            it[app.ciel.haze.playback.karaoke.StemSeparator.OTHER] = other
            it[app.ciel.haze.playback.karaoke.StemSeparator.VOCALS] = vocals
        }

    private fun MediaItem.karaokeItem(durationMs: Long): KaraokeMasks.Item? {
        val uri = localConfiguration?.uri ?: return null
        val seconds = durationMs.takeIf { it != C.TIME_UNSET && it > 0 }?.div(1000.0) ?: 0.0
        return KaraokeMasks.Item(mediaId, uri, seconds)
    }

    private fun publishKaraoke() {
        val exoPlayer = player ?: return
        val track = karaokeTrack
        track?.playheadAt(exoPlayer.currentPosition / 1000.0)
        karaokeSilentTicks = if (exoPlayer.isPlaying && !activeKaraoke().running) karaokeSilentTicks + 1 else 0
        AppSettings.karaokeStatus.value = when {
            track?.failed == true -> KaraokeStatus.Failed
            karaokeSilentTicks > 2 -> KaraokeStatus.NotOnThisOutput
            track?.ready == true && !karaokeMasks.awaitingModel -> KaraokeStatus.Singing
            else -> KaraokeStatus.Preparing
        }
    }

    private val trackAnalyzer = app.ciel.haze.playback.smart.TrackAnalyzer(this, AudioCache)

    private val playbackHaptics by lazy { hapticsFor(this) }

    private var mediaSourceFactory: DefaultMediaSourceFactory? = null

    private var lastPositionSeconds = 0L

    private var trackSelectedAt: Long? = null

    private var audibleMediaId: String? = null

    private var consecutiveErrorSkips = 0

    private var scrobbleManager: ScrobbleManager? = null
    private val neteaseScrobbler by lazy {
        app.ciel.haze.data.netease.NeteaseScrobbler(
            scope = scope,
            isNeteaseConfig = { id ->
                app.ciel.haze.data.sources.SourceRegistry.configs.value
                    .any { it.id == id && it.kind == app.ciel.haze.data.sources.SourceKind.NETEASE }
            },
            enabled = { AppSettings.neteaseFeatures.value && app.ciel.haze.auth.NeteaseAccount.session.value.signedIn },
            send = { id, seconds ->
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    app.ciel.haze.auth.NeteaseAccount.client().scrobble(id, sourceId = "", seconds = seconds)
                }
            },
        )
    }
    private var listenBrainzSong: Song? = null

    private var listenBrainzStartMs: Long = 0L

    private var listenBrainzDurationMs: Long? = null

    private var resonanceThresholdJob: Job? = null
    private var resonanceCountedStartMs: Long = 0L

    private fun resonanceAlreadyCounted(startMs: Long): Boolean =
        startMs > 0L && resonanceCountedStartMs == startMs

    private var discordRpc: DiscordRPC? = null

    private var discordUpdateJob: Job? = null

    private var discordPresenceUp = false

    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())

    private val boundedContextRegistry = ContextRegistry { snapshot ->
        scope.launch {
            val window = boundedContextWindow ?: return@launch
            if (snapshot.contextToken != boundedContextToken) return@launch
            window.extendTo(snapshot.songs.size)
            boundedContextRequest?.let { BoundedContextRequests.publish(it, snapshot) }
            player?.let(::saveBoundedContextSnapshot)
            scheduleBoundedContextTopUp()
        }
    }

    private var boundedContextWindow: QueueWindow? = null
    private var boundedContextToken: String? = null
    private var boundedContextSource: QueueSource? = null
    private var boundedContextRequest: BoundedContextRequests.Request? = null
    private var boundedCanonicalJob: Job? = null
    private var boundedContinuationJob: Job? = null
    private var boundedTopUpJob: Job? = null
    private var boundedEditState = BoundedQueueEditState()

    private val localBitrateCache = ConcurrentHashMap<String, Int>()

    private val measuredBitrateCache = ConcurrentHashMap<String, Int>()
    private val measuringBitrate: MutableSet<String> = ConcurrentHashMap.newKeySet()

    private var streamResolver: ResolvingDataSource.Resolver? = null

    private val castPlayback = CastPlayback(
        scope = scope,
        localPlayer = { player },
        resolve = ::resolveForCast,
        say = { message -> Toast.makeText(applicationContext, message, Toast.LENGTH_SHORT).show() },
    )

    private val speakers by lazy { Speakers(listOf(castPlayback)) }

    private var partySync: PartySync? = null

    private val boundedContextCommand = SessionCommand(ACTION_START_BOUNDED_CONTEXT, Bundle.EMPTY)
    private val clearBoundedContextCommand = SessionCommand(ACTION_CLEAR_BOUNDED_CONTEXT, Bundle.EMPTY)
    private val favoriteCommand = SessionCommand(ACTION_TOGGLE_FAVORITE, Bundle.EMPTY)
    private val autoplayCommand = SessionCommand(ACTION_TOGGLE_AUTOPLAY, Bundle.EMPTY)
    private val shuffleCommand = SessionCommand(ACTION_TOGGLE_SHUFFLE, Bundle.EMPTY)
    private val startStationCommand = SessionCommand(ACTION_START_STATION, Bundle.EMPTY)
    private val partyStartCommand = SessionCommand(ACTION_PARTY_START, Bundle.EMPTY)
    private val partyLeaveCommand = SessionCommand(ACTION_PARTY_LEAVE, Bundle.EMPTY)
    private val revertToOriginalCommand = SessionCommand(ACTION_REVERT_TO_ORIGINAL, Bundle.EMPTY)
    private val swapToVersionCommand = SessionCommand(ACTION_SWAP_TO_VERSION, Bundle.EMPTY)
    private val beginRadioQueueCommand = SessionCommand(ACTION_BEGIN_RADIO_QUEUE, Bundle.EMPTY)
    private val commitRadioQueueCommand = SessionCommand(ACTION_COMMIT_RADIO_QUEUE, Bundle.EMPTY)
    private val upgradeQualityCommand = SessionCommand(ACTION_UPGRADE_QUALITY, Bundle.EMPTY)
    private val swapVersionCommand = SessionCommand(ACTION_SWAP_VERSION, Bundle.EMPTY)
    private val queueDragCommand = SessionCommand(ACTION_QUEUE_DRAG, Bundle.EMPTY)
    private val queueMoveToUserCommand = SessionCommand(ACTION_QUEUE_MOVE_TO_USER, Bundle.EMPTY)
    private val queueReplayHistoryCommand = SessionCommand(ACTION_QUEUE_REPLAY_HISTORY, Bundle.EMPTY)
    private val queueMoveMutex = Mutex()
    private val queueRemoveUndoCommand = SessionCommand(ACTION_QUEUE_REMOVE_WITH_UNDO, Bundle.EMPTY)
    private val queueRemoveEntriesUndoCommand = SessionCommand(ACTION_QUEUE_REMOVE_ENTRIES_WITH_UNDO, Bundle.EMPTY)
    private val queueClearUndoCommand = SessionCommand(ACTION_QUEUE_CLEAR_WITH_UNDO, Bundle.EMPTY)
    private val queueUndoCommand = SessionCommand(ACTION_QUEUE_UNDO, Bundle.EMPTY)

    private data class QueueUndoFingerprint(
        val player: ExoPlayer,
        val items: List<MediaItem>,
        val currentIndex: Int,
        val repeatMode: Int,
        val playWhenReady: Boolean,
        val contextToken: String?,
        val contextRegistryToken: String?,
        val contextVersion: Long?,
        val window: QueueWindowSnapshot?,
        val edits: BoundedQueueEditState,
        val source: QueueSource?,
        val sourceConfigs: List<*>,
        val routeRevision: Long,
        val castActive: Boolean,
        val outputId: Int?,
        val selectedOutputId: Int?,
        val partyCode: String?,
        val partyQueueSeq: Long,
        val partyPlaybackSeq: Long,
        val partyPlaybackQueueSeq: Long,
        val controlsLocked: Boolean,
    )

    private data class QueueUndoEdit(
        val token: String,
        val before: QueueUndoFingerprint,
        val positionMs: Long,
        val removedCurrent: Boolean,
        val after: QueueUndoFingerprint,
        val expiresAt: Long,
    )

    private data class QueueUndoRestoreBatch(val player: ExoPlayer, val items: List<MediaItem>, val index: Int) {
        var applying = true
        val settled = CompletableDeferred<Unit>()
        fun matches(active: ExoPlayer): Boolean = player === active &&
            active.currentMediaItemIndex == index && active.mediaItemCount == items.size &&
            items.indices.all { active.getMediaItemAt(it) === items[it] }
    }

    private var queueUndoEdit: QueueUndoEdit? = null
    private var queueUndoExpiryJob: Job? = null
    private var queueUndoRestoreBatch: QueueUndoRestoreBatch? = null
    private var queueUndoRouteRevision = 0L
    private var queueUndoInvalidationRevision = 0L
    private var queueUndoMutationSettled: CompletableDeferred<Unit>? = null

    private var favoriteActionJob: Job? = null
    private var stationActionJob: Job? = null
    private var autoplayLoadJob: Job? = null
    private val manualUpgradeThrottle = ManualUpgradeThrottle(MANUAL_UPGRADE_COOLDOWN_MS)
    private var preferredPrefetchRequest: List<String>? = null
    private var autoplaySeed: String? = null

    private var persistedQueueStart = 0

    private var repeatAllStash: List<MediaItem> = emptyList()

    private var repeatAllStashSeed: String? = null

    private var lastRepeatMode = Player.REPEAT_MODE_OFF

    private val sessionSongHistory = mutableListOf<Song>()

    private var serviceLyricsJob: Job? = null
    private var serviceLyrics: List<LyricLine>? = null
    private var serviceLyricsFor: String? = null
    private var lastPublishedSubtitle: String? = null
    private var lyricsTickerJob: Job? = null

    private val playbackListener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            val activePlayer = this@PlaybackService.player ?: return
            if (player === activePlayer) updateAudioEffectSession(activePlayer)
            if (player === activePlayer) {
                queueUndoMutationSettled?.complete(Unit)
                queueUndoRestoreBatch?.takeIf { it.matches(activePlayer) }?.settled?.complete(Unit)
            }
            checkQueueUndoValidity()
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            val exoPlayer = player ?: return
            if (isPlaying) {
                trackSelectedAt?.let {
                    TrackLog.d(
                        "Ciel",
                        "TIMING first audio: ${SystemClock.elapsedRealtime() - it}ms since track selected",
                        about = exoPlayer.currentMediaItem?.mediaId,
                    )
                    trackSelectedAt = null
                }
                audibleMediaId = exoPlayer.currentMediaItem?.mediaId
                consecutiveErrorSkips = 0
            }
            if (isPlaying) registerCurrentPlay()
            if (isPlaying) prefetchAround(exoPlayer) else cancelPrefetch()
            if (isPlaying) lookForBetterCopy(exoPlayer)
            savePlaybackState(exoPlayer)
            publishWidgetState()

            val song = exoPlayer.currentMediaItem?.toSong()
            val durationMs = exoPlayer.duration.takeIf { it > 0 }
            scrobbleManager?.onPlayerStateChanged(isPlaying, song, durationMs)
            neteaseScrobbler.onPlayerStateChanged(isPlaying, song, durationMs)

            if (!isPlaying) ListeningRecorder.onStopped()
            if (!isPlaying) resonanceThresholdJob?.cancel()

            if (isPlaying && song != null) {
                if (listenBrainzSong?.videoId != song.videoId || listenBrainzStartMs == 0L) {
                    listenBrainzSong = song
                    listenBrainzStartMs = System.currentTimeMillis()
                    listenBrainzDurationMs = durationMs
                } else if (listenBrainzDurationMs == null) {
                    listenBrainzDurationMs = durationMs
                }
                submitListenBrainzPlayingNow(song, exoPlayer.currentPosition, durationMs)
                submitResonancePlayingNow(song, exoPlayer.currentPosition, durationMs)
            }

            if (isPlaying) {
                pushDiscordPresence(exoPlayer)
                startLyricsTicker()
            } else {
                clearDiscordPresence()
                stopLyricsTicker()
            }
        }

        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            if (reason != Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM) {
                playbackHaptics.playPlayback(if (playWhenReady) Haptic.Resume else Haptic.Pause)
            }
            if (!playWhenReady && reason != Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM) {
                crossfade?.cancelAutoMixVisual()
            }
            if (playWhenReady) player?.let(speakers::onLocalStartedPlaying)
            publishWidgetState(playing = playWhenReady)
            partySync?.onPlayWhenReadyChanged(playWhenReady, reason)
        }

        override fun onPositionDiscontinuity(
            oldPosition: Player.PositionInfo,
            newPosition: Player.PositionInfo,
            reason: Int,
        ) {
            val exoPlayer = player ?: return
            if (reason == Player.DISCONTINUITY_REASON_SEEK) {
                invalidateQueueUndo()
                lastSeekAt = SystemClock.elapsedRealtime()
                if (exoPlayer.isPlaying) pushDiscordPresence(exoPlayer)
                updateLyricSubtitle()
            }
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            invalidateQueueUndo()
            val exoPlayer = player ?: return
            mediaItem?.let(::skipIfYouTubeLabelsAi)
            updateLyricSubtitle()
            if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED &&
                mediaItem?.mediaId != null &&
                mediaItem.mediaId == swappingMediaId
            ) {
                swappingMediaId = null
                return
            }

            if (!isQueueUndoRestoring(exoPlayer) &&
                mediaItem != null &&
                reason == Player.MEDIA_ITEM_TRANSITION_REASON_SEEK
            ) {
                playbackHaptics.playPlayback(Haptic.TrackChange)
            }

            if (!isQueueUndoRestoring(exoPlayer)) speakers.onLocalTransition(mediaItem, reason)

            onTrackBecameCurrent(
                mediaItem,
                previousEnded = reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO ||
                    reason == Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT,
                reason = reason,
            )
            if (!isQueueUndoRestoring(exoPlayer)) QueueCoordinator.consumePlayedUserQueue(exoPlayer)

            if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO) {
                partySync?.onLocalIntent()
            }
            autoplayLoadJob?.cancel()
            autoplayLoadJob = null
            autoplaySeed = null
            loadAutoplayForCurrentTrack()
            loadLyricsForCurrentTrack()
            if (exoPlayer.isPlaying) startLyricsTicker()
            refreshCustomLayouts()
        }

        override fun onPlayerError(error: PlaybackException) {
            crossfade?.cancelAutoMixVisual()
            val exoPlayer = player ?: return
            recoverFrom(error, exoPlayer)
        }

        override fun onPlaybackStateChanged(state: Int) {
            if (state == Player.STATE_IDLE) crossfade?.cancelAutoMixVisual()
            val exoPlayer = player ?: return
            if (state == Player.STATE_ENDED) {
                SleepTimer.cancel()
                PlaybackTracker.onPlaybackFinished(lastPositionSeconds)
                lastPositionSeconds = 0
                val lastSong = listenBrainzSong
                if (lastSong != null && listenBrainzStartMs > 0L) {
                    val lastStart = listenBrainzStartMs
                    val lastDuration = listenBrainzDurationMs
                        ?: exoPlayer.duration.takeIf { it > 0 }
                    submitListenBrainzFinished(lastSong, lastStart, lastDuration)
                    if (!resonanceAlreadyCounted(lastStart)) {
                        submitResonanceFinished(lastSong, lastStart, lastDuration)
                    }
                    resonanceThresholdJob?.cancel()
                }
                listenBrainzSong = null
                listenBrainzStartMs = 0L
                listenBrainzDurationMs = null
                refreshAutoplayIfQueueEmpty()
            }
        }

        override fun onRepeatModeChanged(repeatMode: Int) {
            invalidateQueueUndo()
            val previous = lastRepeatMode
            lastRepeatMode = repeatMode
            speakers.onLocalRepeatChanged(repeatMode)
            player?.let { activeLoudness().nextMediaId = nextMediaIdOf(it) }
            when {
                repeatMode == Player.REPEAT_MODE_ALL -> {
                    stashAutoplayTracks()
                    if (boundedContextWindow != null) scheduleBoundedContextTopUp()
                }
                previous == Player.REPEAT_MODE_ALL -> restoreAutoplayTracks()
            }
            loadAutoplayForCurrentTrack()
        }

        override fun onTimelineChanged(timeline: Timeline, reason: Int) {
            val exoPlayer = player ?: return
            checkQueueUndoValidity()
            syncKaraoke()
            convertVideosAround(exoPlayer)
            if (exoPlayer.isPlaying) prefetchAround(exoPlayer)
            activeLoudness().nextMediaId = nextMediaIdOf(exoPlayer)
            if (reason == Player.TIMELINE_CHANGE_REASON_PLAYLIST_CHANGED) {
                crossfade?.checkAutoMixVisualTimeline(exoPlayer)
                speakers.onLocalQueueChanged()
                saveQueueSnapshot(exoPlayer)
                refreshCustomLayouts()
                refreshAutoplayIfQueueEmpty()
            }
        }
    }

    private val formatListener = object : AnalyticsListener {
        override fun onAudioInputFormatChanged(
            eventTime: AnalyticsListener.EventTime,
            format: Format,
            decoderReuseEvaluation: DecoderReuseEvaluation?,
        ) {
            audioFormatFor = eventTime.mediaId()
            val measured = format.measure()
            val khz = measured.sampleRateHz
                ?.let { "%.1fkHz".format(Locale.ROOT, it / 1000.0) } ?: "?kHz"
            val kbps = format.bitrate.takeIf { it > 0 }
                ?.let { "${it / 1000}kbps" } ?: "bitrate n/a"
            val depth = measured.bitDepth?.let { "${it}-bit" } ?: "?-bit"
            val channels = measured.channels?.let { "${it}ch" } ?: "?ch"
            TrackLog.i(
                "DECODE",
                "$audioFormatFor <- ${format.sampleMimeType} $khz $kbps $depth $channels",
                about = audioFormatFor,
            )
            activeTrackIsDolbyAtmos = NerdStats.isDolbyAtmosMime(format.sampleMimeType)
            applySpatialAudioEnabled()
            publishNerdStats()
            currentAudioInputFormat = format
            applyOutputRoute()
        }

        override fun onAudioPositionAdvancing(
            eventTime: AnalyticsListener.EventTime,
            playoutStartSystemTimeMs: Long,
        ) {
            val cutAt = swapCutAt ?: return
            swapCutAt = null
            TrackLog.d(
                "Ciel",
                "swap seam: ${SystemClock.elapsedRealtime() - cutAt}ms of silence",
                about = eventTime.mediaId(),
            )
        }

        override fun onPlaybackStateChanged(eventTime: AnalyticsListener.EventTime, state: Int) {
            val cutAt = swapCutAt ?: return
            if (state == Player.STATE_READY) {
                TrackLog.d(
                    "Ciel",
                    "swap leg: ready ${SystemClock.elapsedRealtime() - cutAt}ms after the cut",
                    about = eventTime.mediaId(),
                )
            }
        }

        override fun onAudioDecoderInitialized(
            eventTime: AnalyticsListener.EventTime,
            decoderName: String,
            initializedTimestampMs: Long,
            initializationDurationMs: Long,
        ) {
            AudioOutputStatus.publishDecoder(decoderName)
            TrackLog.i(
                "AUDIO_OUT",
                "decoder=$decoderName initialized in ${initializationDurationMs}ms",
                about = eventTime.mediaId(),
            )
            val cutAt = swapCutAt ?: return
            TrackLog.d(
                "Ciel",
                "swap leg: $decoderName stood up in ${initializationDurationMs}ms, " +
                    "${SystemClock.elapsedRealtime() - cutAt}ms after the cut",
                about = eventTime.mediaId(),
            )
        }

        override fun onAudioTrackInitialized(
            eventTime: AnalyticsListener.EventTime,
            audioTrackConfig: AudioSink.AudioTrackConfig,
        ) {
            AudioOutputStatus.publishAudioTrack(
                encoding = audioTrackConfig.encoding,
                sampleRateHz = audioTrackConfig.sampleRate,
                bufferSize = audioTrackConfig.bufferSize,
            )
            TrackLog.i(
                "AUDIO_OUT",
                "AudioTrack ${audioTrackConfig.sampleRate}Hz encoding=${audioTrackConfig.encoding}",
                about = eventTime.mediaId(),
            )
        }

    }

    private fun AnalyticsListener.EventTime.mediaId(): String? = timeline
        .takeIf { windowIndex < it.windowCount }
        ?.getWindow(windowIndex, Timeline.Window())
        ?.mediaItem
        ?.mediaId

    override fun onCreate() {
        super.onCreate()

        ListeningRecorder.onListened = { song ->
            if (AppSettings.downloadWhileListening.value && AppSettings.downloadsAllowedNow && !isLocalPlayback(song.videoId, null)) {
                app.ciel.haze.download.Downloads.enqueue(this, song)
            }
        }
        scope.launch {
            AppSettings.listenDownloadSeconds.collect { ListeningRecorder.listenedThresholdMs = it * 1000L }
        }

        if (app.ciel.haze.data.innertube.Innertube.cookie == null) {
            app.ciel.haze.data.innertube.Innertube.cookie = app.ciel.haze.auth.AuthStore(this).cookie
        }

        NerdStats.forgetLastSession()
        localBitrateCache.clear()
        measuredBitrateCache.clear()
        QualityUpgrade.forgetLastSession()

        setMediaNotificationProvider(
            DefaultMediaNotificationProvider.Builder(this)
                .setChannelId(CHANNEL_ID)
                .setChannelName(R.string.playback_channel_name)
                .build()
                .apply { setSmallIcon(R.drawable.ic_notification_logo) },
        )

        scope.launch {
            QueueShuffle.enabled
                .collectLatest { enabled ->
                    refreshCustomLayouts()
                    publishWidgetState()
                    activeSessionPlayer?.onShuffleChanged(enabled)
                }
        }
        scope.launch {
            combine(AppSettings.karaokeEnabled, AppSettings.karaokeMix) { _, _ -> }.collectLatest {
                syncKaraoke()
                while (AppSettings.karaokeEnabled.value) {
                    publishKaraoke()
                    delay(KARAOKE_TICK_MS)
                }
                AppSettings.karaokeStatus.value = KaraokeStatus.Off
            }
        }
        scope.launch {
            app.ciel.haze.playback.karaoke.KaraokeDevice.unsupported.collect { unsupported ->
                if (unsupported) AppSettings.karaokeEnabled.value = false
            }
        }
        scope.launch {
            SignedIn.state(this@PlaybackService)
                .drop(1)
                .collectLatest {
                    refreshCustomLayouts()
                    publishWidgetState()
                }
        }
        scope.launch {
            LikeState.overrides
                .map { it[player?.currentMediaItem?.mediaId] }
                .distinctUntilChanged()
                .collectLatest {
                    refreshCustomLayouts()
                    publishWidgetState()
                }
        }
        scope.launch {
            OfflinePlaylists.liked
                .map { liked -> player?.currentMediaItem?.toSong()?.offlineKey?.let { it in liked } }
                .distinctUntilChanged()
                .collectLatest {
                    refreshCustomLayouts()
                    publishWidgetState()
                }
        }

        bluetoothTracker.start()
        scope.launch {
            bluetoothTracker.telemetry
                .map { it.copy(lastUpdatedMs = 0L, selectableCodecs = emptyList()) }
                .distinctUntilChanged()
                .collect { requestOutputReconfiguration() }
        }
        scope.launch {
            var previous = AppSettings.effectiveAudioQuality
            combine(
                AppSettings.audioQualityWifi,
                AppSettings.audioQualityCellular,
                AppSettings.meteredConnection,
            ) { _, _, _ -> AppSettings.effectiveAudioQuality }
                .distinctUntilChanged()
                .collect { ceiling ->
                    val lost = SourceKind.entries.filter { previous.permits(it) && !ceiling.permits(it) }
                    previous = ceiling
                    if (lost.isNotEmpty()) onCeilingLowered(ceiling, lost)
                }
        }

        val streamResolver = ResolvingDataSource.Resolver { dataSpec ->
            val about = TrackLog.about(mediaIdIn(dataSpec.uri))
            if (dataSpec.uri.authority == "source") {
                mediaIdIn(dataSpec.uri)?.let { id -> runBlocking(about) { DirectSourceGate.awaitOpen(id) } }
                val directYouTube =
                    dataSpec.uri.getQueryParameter(DIRECT_YOUTUBE_PARAMETER) == "1"
                val stream = runBlocking(about) {
                    withTimeout(RESOLVE_TIMEOUT_MS) {
                        if (directYouTube) {
                            SourceResolver.youtubeFallback(SourceResolver.targetIn(dataSpec.uri))
                        } else {
                            SourceResolver.resolve(dataSpec.uri)
                        }
                    }
                } ?: throw java.io.IOException(
                    if (directYouTube) {
                        "No YouTube audio fallback matched ${dataSpec.uri.getQueryParameter("n")}"
                    } else {
                        "No enabled source could serve ${dataSpec.uri.getQueryParameter("n")}"
                    },
                )
                val configId = dataSpec.uri.getQueryParameter("s")
                val sourceName = if (directYouTube) {
                    "YouTube"
                } else {
                    stream.sourceConfigId?.let { SourceRegistry.config(it)?.displayName }
                        ?: configId?.let { SourceRegistry.config(it)?.displayName }
                        ?: "Source"
                }
                val trackParam = dataSpec.uri.getQueryParameter("t")
                val fullMediaId = mediaIdIn(dataSpec.uri)
                NerdStats.onSourceStream(fullMediaId ?: trackParam, stream.format, sourceName)
                if (fullMediaId != null) {
                    NerdStats.recordSource(fullMediaId, sourceName)
                }
                NerdStats.recordSource(trackParam, sourceName)
                return@Resolver dataSpec.buildUpon()
                    .setUri(Uri.parse(stream.url))
                    .setHttpRequestHeaders(
                        if (directYouTube) StreamResolver.mediaHeadersFor(stream.url)
                        else stream.headers,
                    )
                    .build()
            }
            val videoId = dataSpec.uri.getQueryParameter("v")
                ?: return@Resolver dataSpec
            val analysisRead = AutomixAnalysisSource.requestsYouTubeOpus(
                dataSpec.uri.getQueryParameter(AutomixAnalysisSource.OPUS_QUERY_PARAMETER),
            )
            if (!analysisRead) runBlocking(about) { DirectSourceGate.awaitOpen(videoId) }
            if (dataSpec.uri.getQueryParameter(DIRECT_YOUTUBE_PARAMETER) == "1") {
                QualityUpgrade.forget(videoId)
                StreamChoice.forget(videoId)
                NerdStats.clearDeclared(videoId)
                NerdStats.recordSource(videoId, "YouTube")
                val streamUrl = try {
                    runBlocking(about) {
                        withTimeout(RESOLVE_TIMEOUT_MS) { StreamResolver.resolve(videoId) }
                    }
                } catch (e: TimeoutCancellationException) {
                    throw java.io.IOException("Direct YouTube resolution timed out for $videoId", e)
                }
                val headers = StreamResolver.mediaHeadersFor(streamUrl)
                TrackLog.d("Ciel", "serving original YouTube version for $videoId", about = videoId)
                return@Resolver dataSpec.buildUpon()
                    .setUri(Uri.parse(streamUrl))
                    .setHttpRequestHeaders(headers)
                    .build()
            }
            if (analysisRead) {
                NerdStats.recordSource(videoId, "YouTube")
                val streamUrl = try {
                    runBlocking(about) {
                        withTimeout(RESOLVE_TIMEOUT_MS) { StreamResolver.resolve(videoId) }
                    }
                } catch (e: TimeoutCancellationException) {
                    throw java.io.IOException("Automix Opus resolution timed out for $videoId", e)
                }
                val headers = StreamResolver.mediaHeadersFor(streamUrl)
                return@Resolver dataSpec.buildUpon()
                    .setUri(Uri.parse(streamUrl))
                    .setHttpRequestHeaders(headers)
                    .build()
            }
            QualityUpgrade.forcedStream(dataSpec.uri)?.let { upgraded ->
                val proving = QualityUpgrade.isAuditioning(videoId)
                val sourceName = upgraded.sourceConfigId?.let { SourceRegistry.config(it)?.displayName }
                    ?: "Upgrade"
                if (!proving) {
                    NerdStats.onSourceStream(videoId, upgraded.format, sourceName)
                    NerdStats.recordSource(videoId, sourceName)
                }
                TrackLog.d(
                    "Ciel",
                    "${if (proving) "auditioning" else "serving"} upgraded $videoId " +
                        "from ${Uri.parse(upgraded.url).host} " +
                        "at ${dataSpec.position} (${upgraded.format.summary})",
                    about = videoId,
                )
                return@Resolver dataSpec.buildUpon()
                    .setUri(Uri.parse(upgraded.url))
                    .setHttpRequestHeaders(upgraded.headers)
                    .build()
            }
            StreamChoice.of(videoId)?.takeIf { SourceResolver.youTubeOn() || StreamChoice.isSubstitute(videoId) }?.let { serving ->
                val sourceName = serving.sourceConfigId?.let { SourceRegistry.config(it)?.displayName }
                    ?: if (StreamChoice.isSubstitute(videoId)) "Module" else "YouTube"
                if (serving.format != StreamFormat()) {
                    NerdStats.onSourceStream(videoId, serving.format, sourceName)
                }
                NerdStats.recordSource(videoId, sourceName)
                if (!DirectSourceGate.isActive() &&
                    StreamChoice.isSubstitute(videoId) &&
                    serving.format.isLossless != true &&
                    QualityUpgrade.couldStillUpgrade(videoId, dataSpec.uri)
                ) {
                    val pending = QualityUpgrade.settledForLess(
                        mediaId = videoId,
                        target = SourceResolver.targetIn(dataSpec.uri),
                        playing = serving.format,
                        servedBy = serving.sourceConfigId,
                    )
                    if (!pending) NerdStats.onLosslessRaceEnd(videoId)
                }
                return@Resolver dataSpec.buildUpon()
                    .setUri(Uri.parse(serving.url))
                    .setHttpRequestHeaders(serving.headers)
                    .build()
            }
            if (!SourceResolver.youTubeOn()) {
                val sub = runBlocking(about) {
                    withTimeoutOrNull(SUBSTITUTE_TIMEOUT_MS) {
                        SourceResolver.substituteForYouTube(SourceResolver.targetIn(dataSpec.uri))
                    }
                } ?: throw java.io.IOException("YouTube Music is off and no other source has $videoId")
                NerdStats.recordSource(videoId, sub.sourceConfigId?.let { SourceRegistry.config(it)?.displayName } ?: "Module")
                StreamChoice.remember(videoId, sub, substituted = true)
                return@Resolver dataSpec.buildUpon()
                    .setUri(Uri.parse(sub.url))
                    .setHttpRequestHeaders(sub.headers)
                    .build()
            }
            if (!SourceResolver.canSubstituteForYouTube()) {
                val streamUrl = try {
                    runBlocking(about) {
                        withTimeout(RESOLVE_TIMEOUT_MS) { StreamResolver.resolve(videoId) }
                    }
                } catch (e: TimeoutCancellationException) {
                    throw java.io.IOException("Stream resolution timed out for $videoId", e)
                }
                val headers = StreamResolver.mediaHeadersFor(streamUrl)
                NerdStats.recordSource(videoId, "YouTube")
                StreamChoice.remember(videoId, SourceStream(streamUrl, headers = headers), substituted = false)
                return@Resolver dataSpec.buildUpon()
                    .setUri(Uri.parse(streamUrl))
                    .setHttpRequestHeaders(headers)
                    .build()
            }
            if (AudioCache.heldByYouTube(dataSpec.key ?: AudioCache.cacheKeyOf(dataSpec.uri))) {
                val streamUrl = try {
                    runBlocking(about) {
                        withTimeout(RESOLVE_TIMEOUT_MS) { StreamResolver.resolve(videoId) }
                    }
                } catch (e: TimeoutCancellationException) {
                    throw java.io.IOException("Stream resolution timed out for $videoId", e)
                }
                val headers = StreamResolver.mediaHeadersFor(streamUrl)
                NerdStats.recordSource(videoId, "YouTube")
                StreamChoice.remember(videoId, SourceStream(streamUrl, headers = headers), substituted = false)
                if (QualityUpgrade.couldStillUpgrade(videoId, dataSpec.uri)) {
                    val pending = QualityUpgrade.settledForLess(
                        mediaId = videoId,
                        target = SourceResolver.targetIn(dataSpec.uri),
                        playing = NerdStats.pickedBitrateKbps(videoId)?.let { StreamFormat(kbps = it) },
                    )
                    if (!pending) NerdStats.onLosslessRaceEnd(videoId)
                }
                return@Resolver dataSpec.buildUpon()
                    .setUri(Uri.parse(streamUrl))
                    .setHttpRequestHeaders(headers)
                    .build()
            }
            val won = runBlocking(about) {
                resolveWithModulePriority(
                    videoId = videoId,
                    target = SourceResolver.targetIn(dataSpec.uri),
                )
            }
            when (won) {
                is Resolved.Module -> {
                    val sourceName = won.stream.sourceConfigId?.let { SourceRegistry.config(it)?.displayName }
                        ?: "Module"
                    NerdStats.onSourceStream(videoId, won.stream.format, sourceName)
                    NerdStats.recordSource(videoId, sourceName)
                    StreamChoice.remember(videoId, won.stream, substituted = true)
                    dataSpec.buildUpon()
                        .setUri(Uri.parse(won.stream.url))
                        .setHttpRequestHeaders(won.stream.headers)
                        .build()
                }
                is Resolved.YouTube -> {
                    NerdStats.recordSource(videoId, "YouTube")
                    val headers = StreamResolver.mediaHeadersFor(won.url)
                    StreamChoice.remember(videoId, SourceStream(won.url, headers = headers), substituted = false)
                    dataSpec.buildUpon()
                        .setUri(Uri.parse(won.url))
                        .setHttpRequestHeaders(headers)
                        .build()
                }
            }
        }

        this.streamResolver = streamResolver

        fun resolvingFactory(reopenManifests: Boolean) = ResolvingDataSource.Factory(
            ChunkedDataSource.Factory(OkHttpDataSource.Factory(Http.client), STREAM_CHUNK_BYTES),
        ) { dataSpec ->
            streamResolver.resolveDataSpec(dataSpec).also { resolved ->
                val resolvedUrl = resolved.uri.toString()
                mediaIdIn(dataSpec.uri)?.let { mediaId ->
                    StreamContainer.served(mediaId, resolvedUrl)
                    if (reopenManifests && DirectSourceGate.isActive() &&
                        dataSpec.uri.scheme == "ciel" && dataSpec.uri.host == "watch" &&
                        QualityUpgrade.cacheTag(dataSpec.uri) == null &&
                        !StreamContainer.hasManifestReopenMarker(dataSpec.uri.toString()) &&
                        StreamContainer.isManifest(resolvedUrl)
                    ) {
                        throw ManifestSourceRequired()
                    }
                }
                AudioCache.recordServed(dataSpec, resolvedUrl)
            }
        }
        val defaultDataSourceFactory = SmbDataSource.RoutingFactory(
            DefaultDataSource.Factory(this, resolvingFactory(reopenManifests = false)),
        )
        AudioCache.setUpstream(defaultDataSourceFactory)
        val playbackDataSourceFactory = SmbDataSource.RoutingFactory(
            DefaultDataSource.Factory(this, resolvingFactory(reopenManifests = true)),
        )
        mediaSourceFactory = DefaultMediaSourceFactory(
            MusicOnlyPlayback.holdingFactory(AudioCache.playbackFactory(playbackDataSourceFactory)),
            DsdExtractorsFactory(),
        )
            .setLoadErrorHandlingPolicy(PermanentAwareLoadErrorPolicy())

        configuredFloatOutput = shouldEnableFloatOutput()
        val exoPlayer = buildPlayer(
            spatialAudioProcessorA,
            eightDProcessorA,
            reverbProcessorA,
            equalizerProcessorA,
            transitionFilterA,
            loudnessA,
            karaokeA,
            ownsSession = true,
        )
        val sparePlayer = buildPlayer(
            spatialAudioProcessorB,
            eightDProcessorB,
            reverbProcessorB,
            equalizerProcessorB,
            transitionFilterB,
            loudnessB,
            karaokeB,
            ownsSession = false,
        )
        player = exoPlayer
        spare = sparePlayer
        sparePlayer.audioSessionId = exoPlayer.audioSessionId
        audioManager?.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
            ?.filter(::isBluetoothAudioOutput)
            ?.mapTo(connectedBluetoothSinks) { it.id }
        audioManager?.registerAudioDeviceCallback(outputDeviceCallback, null)
        applyOutputRoute()

        AppSettings.audioSessionId.value = exoPlayer.audioSessionId
        applySettings(exoPlayer)
        applySettings(sparePlayer)
        observeSettings()
        observeScrobbling()
        observeDiscord()
        watchSleepTimer()
        val restored = if (PartyPersonalQueueStash.hasStash()) {
            val stashed = PartyPersonalQueueStash.load()
            PartyPersonalQueueStash.clear()
            if (stashed != null && stashed.songs.isNotEmpty()) {
                persistedQueueStart = 0
                exoPlayer.setMediaItems(stashed.songs.map { it.toMediaItem() }, stashed.index, stashed.positionMs)
                true
            } else {
                restoreLastQueue(exoPlayer)
            }
        } else {
            restoreBoundedQueueOrLast(exoPlayer)
        }
        if (restored) {
            publishWidgetState()
        } else {
            MediaWidgetSnapshot.save(this, MediaWidgetSnapshot.EMPTY)
            MediaWidget.refresh(this)
        }
        lastRepeatMode = exoPlayer.repeatMode
        exoPlayer.addListener(playbackListener)
        partySync = PartySync(scope) { player }.also { it.start() }
        scope.launch {
            ListenTogether.state
                .map { state -> Triple(state.code, state.playback.autoplayEnabled, autoplaySupplierId(state)) }
                .distinctUntilChanged()
                .collectLatest { (code, enabled, supplierId) ->
                    if (code != null && enabled && supplierId == ListenTogether.state.value.you?.memberId) {
                        autoplayLoadJob?.cancel()
                        autoplayLoadJob = null
                        autoplaySeed = null
                        loadAutoplayForCurrentTrack()
                    }
                }
        }
        androidx.core.content.ContextCompat.registerReceiver(
            this,
            carConnectionReceiver,
            android.content.IntentFilter(CAR_CONNECTION_UPDATED),
            androidx.core.content.ContextCompat.RECEIVER_EXPORTED,
        )
        refreshCarConnection()
        scope.launch {
            ListenTogether.state
                .map { s ->
                    listOf(s.code, s.maxMembers, s.connection == ListenTogether.Connection.LIVE) +
                        s.members.map { listOf(it.memberId, it.displayName, it.connected, it.isHost, it.avatarUrl) }
                }
                .distinctUntilChanged()
                .collect {
                    mediaSession?.notifyChildrenChanged(MEDIA_MORE_ID, Int.MAX_VALUE, null)
                    mediaSession?.notifyChildrenChanged(MEDIA_PARTY_ID, Int.MAX_VALUE, null)
                    mediaSession?.notifyChildrenChanged(MEDIA_PARTY_LISTENERS_ID, Int.MAX_VALUE, null)
                }
        }
        scope.launch {
            var wasInParty = ListenTogether.state.value.inParty
            ListenTogether.state
                .map { it.inParty }
                .distinctUntilChanged()
                .collect { inParty ->
                    if (wasInParty && !inParty) rebuildBoundedContextAfterParty()
                    partyLeaveArmedUntil = 0L
                    refreshCustomLayouts()
                    mediaSession?.notifyChildrenChanged(MEDIA_MORE_ID, Int.MAX_VALUE, null)
                    wasInParty = inParty
                }
        }
        loadAutoplayForCurrentTrack()

        exoPlayer.addAnalyticsListener(formatListener)

        reportProgress()
        watchDirectWindow()

        val controller = createCrossfadeController()
        crossfade = controller
        QueueShuffle.isCrossfadeTransitioning = { crossfade?.isTransitioning() == true }
        controller.start()

        val initialSessionPlayer = newSessionPlayer(exoPlayer, controller)
        val facade = StableSessionPlayer(initialSessionPlayer, artwork = ::squareStills, shownParameters = ::carSpeed, reportOwnJumps = { !inCar })
        sessionFacade = facade
        StableSessionPlayer.running = facade
        mediaSession = MediaLibrarySession.Builder(
            this,
            facade,
            MediaLibraryCallback(),
        )
            .setId(SESSION_ID)
            .setSessionActivity(sessionActivity())
            .setSessionExtras(transportSlotReservations())
            .setPeriodicPositionUpdateEnabled(false)
            .build()
        refreshCustomLayouts()

        CastController.ensureStarted(this)
        CastController.attach(castPlayback)
    }

    private fun transportSlotReservations() = Bundle().apply {
        putBoolean(MediaConstants.EXTRAS_KEY_SLOT_RESERVATION_SEEK_TO_PREV, true)
        putBoolean(MediaConstants.EXTRAS_KEY_SLOT_RESERVATION_SEEK_TO_NEXT, true)
    }

    private val activeSessionPlayer: SessionPlayer?
        get() = sessionFacade?.current as? SessionPlayer

    private fun newSessionPlayer(player: Player, crossfade: CrossfadeController) = SessionPlayer(
        player,
        crossfade,
        onUserIntent = { invalidateQueueUndo(); partySync?.onLocalIntent() },
        onQueueUndoRouteChanged = { queueUndoRouteRevision++; invalidateQueueUndo() },
        onManualPlaybackState = { playing -> manuallyPaused = !playing },
        deferPlayToParty = { partySync?.shouldDeferPlay() == true },
        lockedTransport = { playing -> partySync?.onLockedTransport(playing) == true },
        cast = speakers,
        onShuffleRequest = ::toggleShuffleFromSession,
        onLockedRefusal = ::reportPartyLocked,
    ) { lastPublishedSubtitle }

    private fun switchSessionPlayer(player: Player, crossfade: CrossfadeController) {
        val next = newSessionPlayer(player, crossfade)
        updateLyricSubtitle()
        val facade = sessionFacade
        if (facade != null) {
            facade.switchTo(next)
        } else {
            val replacement = StableSessionPlayer(next, artwork = ::squareStills, shownParameters = ::carSpeed, reportOwnJumps = { !inCar })
            sessionFacade = replacement
            StableSessionPlayer.running = replacement
            mediaSession?.player = replacement
        }
    }

    private suspend fun resolveForCast(item: MediaItem): CastStream? = withContext(Dispatchers.IO) {
        val uri = item.localConfiguration?.uri ?: return@withContext null
        val resolver = streamResolver ?: return@withContext null
        val resolved = DirectSourceGate.ungated { resolver.resolveDataSpec(DataSpec(uri)) }.uri
        if (resolved.scheme == "http" || resolved.scheme == "https") {
            CastStream(resolved.toString(), CastPlayback.mimeTypeOf(resolved))
        } else {
            val fallback = if (uri.scheme == "content" || uri.scheme == "file") {
                item.mediaId.takeIf { it.isNotBlank() }?.let { vid ->
                    if (Downloads.saved.value.containsKey(vid)) "ciel://watch?v=$vid" else null
                }
            } else null
            if (fallback != null) {
                runCatching {
                    DirectSourceGate.ungated { resolver.resolveDataSpec(DataSpec(fallback.toUri())) }.uri
                        .takeIf { it.scheme == "http" || it.scheme == "https" }
                }.getOrNull()?.let { url ->
                    CastStream(url.toString(), CastPlayback.mimeTypeOf(url))
                }
            } else null
        }
    }

    private var autoMixArtworkJob: Job? = null
    private var autoMixArtworkGeneration: Long? = null

    private fun allowsAutoMixArtwork(generation: Long, mini: Boolean = false): Boolean =
        AppSettings.autoMixArtwork.value.allows(AppSettings.smartFadeEnabled.value, generation, mini)

    private fun allowsAnyAutoMixArtwork(generation: Long): Boolean =
        allowsAutoMixArtwork(generation) || allowsAutoMixArtwork(generation, mini = true)

    private fun prefetchAutoMixIncoming(item: MediaItem) {
        autoMixArtworkJob?.cancel()
        val uiVisible = androidx.lifecycle.ProcessLifecycleOwner.get().lifecycle.currentState
            .isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)
        val coverGeneration = AutoMixVisualFeed.state.value?.takeIf {
            uiVisible && it.phase == AutoMixVisualPhase.ARMED && allowsAnyAutoMixArtwork(it.generation)
        }?.generation
        autoMixArtworkGeneration = coverGeneration
        if (coverGeneration == null) return
        autoMixArtworkJob = scope.launch {
            val song = item.toSong()
            launch {
                if (allowsAutoMixArtwork(coverGeneration) &&
                    AppSettings.animatedCanvas.value &&
                    (AppSettings.meteredConnection.value != true || AppSettings.canvasOverCellular.value)
                ) {
                    CanvasRepository.canvasFor(song)
                }
            }

            try {
                val artUrl = song.thumbnailUrl ?: if (
                    song.videoId.startsWith("webdav:") || song.videoId.startsWith("smb:")
                ) {
                    withContext(Dispatchers.IO) { RemoteArtworkStore.resolveArt(this@PlaybackService, song) }
                } else {
                    null
                }
                if (artUrl != null) {
                    prefetchAutoMixArtwork(
                        this@PlaybackService, artUrl, coverGeneration,
                        prepareCover = { allowsAutoMixArtwork(it) },
                        prepareMiniCover = { allowsAutoMixArtwork(it, mini = true) },
                    ) { generation ->
                        AutoMixVisualFeed.pending(generation)?.phase == AutoMixVisualPhase.ARMED
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("Ciel", "AutoMix artwork prefetch failed", e)
            }
        }
    }

    private fun createCrossfadeController() = CrossfadeController(
            scope,
            active = { requireNotNull(player) },
            standby = { requireNotNull(spare) },
            onHandoff = ::adoptPlayer,
            analysisFor = { item -> trackAnalyzer.analysisFor(item.mediaId) },
            requestAnalysis = { item, durationMs ->
                item.localConfiguration?.uri?.let { uri ->
                    trackAnalyzer.request(item.mediaId, uri, durationMs / 1000.0)
                }
            },
            filters = object : TransitionFilters {
                override fun incoming(lowPassHz: Float, highPassHz: Float) =
                    activeFilter.setCutoffs(lowPassHz, highPassHz)

                override fun outgoing(lowPassHz: Float, highPassHz: Float) =
                    spareFilter.setCutoffs(lowPassHz, highPassHz)

                override fun incomingLeadMs(): Long = activeFilter.leadUs / 1000

                override fun outgoingLeadMs(): Long = spareFilter.leadUs / 1000

                override fun incomingEcho(delaySeconds: Float, send: Float, dry: Float) =
                    activeFilter.setEcho(delaySeconds, send, dry)

                override fun outgoingEcho(delaySeconds: Float, send: Float, dry: Float) =
                    spareFilter.setEcho(delaySeconds, send, dry)

                override fun parkEchoes() {
                    transitionFilterA.parkEcho()
                    transitionFilterB.parkEcho()
                }
            },
            analysisRunningFor = { item -> trackAnalyzer.isAnalysing(item.mediaId) },
            onArmIncoming = { item, nextId -> spareLoudness().track(item.mediaId, nextId) },
            onArmAutoMixIncoming = ::prefetchAutoMixIncoming,
            onBlendHeadroom = { trim ->
                loudnessA.setBlendTrim(trim)
                loudnessB.setBlendTrim(trim)
            },
            onSettled = {
                if (boundedEditState.hasPendingEdits) {
                    scope.launch {
                        applyDeferredBoundedQueueEdit()
                    }
                }
            },
            versionSwapActive = { versionSwapJob?.isActive == true },
            nextStreamReady = { item ->
                !MusicOnlyPlayback.wants(item) &&
                    (!DirectSourceGate.isActive() || DirectSourceGate.isStreamReady(item))
            },
            mixWaveform = { item, durationMs, from, to, bins ->
                item.localConfiguration?.uri?.let { uri ->
                    trackAnalyzer.mixWaveform(item.mediaId, uri, durationMs / 1000.0, from, to, bins)
                }
            },
            loopPortOf = { target ->
                when {
                    target === player -> activeFilter.loop
                    target === spare -> spareFilter.loop
                    else -> null
                }
            },
            loopRegion = { item, durationMs, from, to, rate ->
                item.localConfiguration?.uri?.let { uri ->
                    trackAnalyzer.loopRegion(item.mediaId, uri, durationMs / 1000.0, from, to, rate)
                }
            },
            syncedLines = ::loopMixLyrics,
            loudnessGain = ::loudnessGainFor,
            onMixPositionJump = { wrapped -> activeSessionPlayer?.announceMixPosition(wrapped) },
        )

    private suspend fun loopMixLyrics(item: MediaItem, durationMs: Long): List<LyricLine>? {
        if (!AppSettings.syncedLyrics.value) return null
        val song = item.toSong()
        return kotlinx.coroutines.withTimeoutOrNull(LOOP_MIX_LYRICS_TIMEOUT_MS) {
            song.localUri?.let { EmbeddedLyrics.forUri(this@PlaybackService, it) }
                ?.takeIf(EmbeddedLyrics::isSynced)
                ?: LyricsRepository.lyrics(
                    videoId = song.videoId,
                    title = song.title,
                    artist = song.artist,
                    durationMs = durationMs,
                    album = song.albumName,
                    sources = AppSettings.lyricsSources.value,
                    order = AppSettings.lyricsSourceOrder.value,
                )?.lines
        }
    }

    private fun canLike(item: MediaItem?): Boolean = item != null

    private fun likedOnDevice(song: Song): Boolean = song.localUri != null || !SignedIn.state(this).value

    private fun isLiked(item: MediaItem?): Boolean {
        val song = item?.toSong() ?: return false
        return if (likedOnDevice(song)) {
            OfflinePlaylists.isLiked(song)
        } else {
            LikeState.overrides.value[song.videoId] == LikeStatus.LIKE
        }
    }

    private fun notificationButtons(forCar: Boolean = false): List<CommandButton> {
        val liked = isLiked(player?.currentMediaItem)
        val favorite = if (!canLike(player?.currentMediaItem)) null else CommandButton.Builder(
            if (liked) CommandButton.ICON_STAR_FILLED else CommandButton.ICON_STAR_UNFILLED,
        )
            .setCustomIconResId(if (liked) R.drawable.ic_notification_star_filled else R.drawable.ic_notification_star)
            .setSessionCommand(favoriteCommand)
            .setSlots(CommandButton.SLOT_OVERFLOW)
            .setDisplayName(getString(if (liked) R.string.remove_from_liked else R.string.like))
            .build()
        val shuffleEnabled = QueueShuffle.enabled.value
        val shuffle = CommandButton.Builder(
            if (shuffleEnabled) {
                CommandButton.ICON_SHUFFLE_ON
            } else {
                CommandButton.ICON_SHUFFLE_OFF
            },
        )
            .setCustomIconResId(
                when {
                    forCar && shuffleEnabled -> R.drawable.ic_auto_shuffle_on
                    forCar || shuffleEnabled -> R.drawable.ic_notification_shuffle
                    else -> R.drawable.ic_notification_shuffle_off
                },
            )
            .setSessionCommand(shuffleCommand)
            .setSlots(CommandButton.SLOT_OVERFLOW)
            .setDisplayName(getString(if (shuffleEnabled) R.string.shuffle_off else R.string.shuffle_on))
            .build()
        return listOfNotNull(favorite, shuffle)
    }

    private fun carButtons(): List<CommandButton> {
        if (ListenTogether.state.value.inParty) {
            val armed = SystemClock.elapsedRealtime() < partyLeaveArmedUntil
            return notificationButtons(forCar = true) + CommandButton.Builder(CommandButton.ICON_UNDEFINED)
                .setCustomIconResId(if (armed) R.drawable.ic_auto_party_leave_confirm else R.drawable.ic_auto_party_leave)
                .setSessionCommand(partyLeaveCommand)
                .setSlots(CommandButton.SLOT_OVERFLOW)
                .setDisplayName(getString(if (armed) R.string.auto_party_leave_confirm else R.string.listen_together_leave))
                .build()
        }
        val current = player?.currentMediaItem?.toSong()
        val station = current
            ?.takeIf { it.canStartStation() }
            ?.let {
                CommandButton.Builder(CommandButton.ICON_RADIO)
                    .setSessionCommand(startStationCommand)
                    .setSlots(CommandButton.SLOT_OVERFLOW)
                    .setDisplayName(getString(R.string.start_radio))
                    .build()
            }
        val party = if (!ListenTogether.hasServer || !ListenTogether.canJoin()) null else {
            val creating = partyStartJob?.isActive == true
            CommandButton.Builder(CommandButton.ICON_UNDEFINED)
                .setCustomIconResId(if (creating) R.drawable.ic_auto_party_creating else R.drawable.ic_auto_party_start)
                .setSessionCommand(partyStartCommand)
                .setSlots(CommandButton.SLOT_OVERFLOW)
                .setDisplayName(getString(if (creating) R.string.listen_together_creating else R.string.listen_together_create))
                .build()
        }
        return notificationButtons(forCar = true) + listOfNotNull(station, party)
    }

    @Volatile private var inCar = false

    private val carConnectionReceiver = object : android.content.BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = refreshCarConnection()
    }

    private fun refreshCarConnection() {
        scope.launch(Dispatchers.IO) {
            val connected = packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_AUTOMOTIVE) ||
                runCatching {
                    contentResolver.query(CAR_CONNECTION_URI, arrayOf(CAR_CONNECTION_STATE), null, null, null)
                        ?.use { it.moveToFirst() && it.getInt(0) != CAR_CONNECTION_NONE }
                }.getOrNull() == true
            withContext(Dispatchers.Main) {
                if (connected == inCar) return@withContext
                inCar = connected
                refreshCustomLayouts()
                updateLyricSubtitle()
            }
        }
    }

    private fun refreshCustomLayouts() {
        val session = mediaSession ?: return
        val buttons = if (!inCar) notificationButtons() else carButtons()
        val controller = session.getMediaNotificationControllerInfo()
        if (buttons == publishedButtons && session === publishedButtonsSession && controller === publishedButtonsController) return
        publishedButtons = buttons
        publishedButtonsSession = session
        publishedButtonsController = controller
        session.setMediaButtonPreferences(buttons)
        controller?.let { session.setMediaButtonPreferences(it, buttons) }
    }

    private var publishedButtons: List<CommandButton>? = null
    private var publishedButtonsSession: MediaSession? = null
    private var publishedButtonsController: MediaSession.ControllerInfo? = null

    private fun startStationFromSession() {
        if (ListenTogether.state.value.inParty) return
        val originalPlayer = player ?: return
        val currentItem = originalPlayer.currentMediaItem ?: return
        val seed = currentItem.toSong().takeIf { it.canStartStation() } ?: return
        val originalManualQueue = (0 until originalPlayer.mediaItemCount)
            .map { originalPlayer.getMediaItemAt(it) }
            .filterNot { it.fromAutoplay }
            .map { it.mediaId }

        stationActionJob?.cancel()
        stationActionJob = scope.launch {
            val radioSeed = seed.copy(radioName = seed.title)
            val related = loadAutoplayTracks(
                existing = listOf(radioSeed),
                seedSong = radioSeed,
                limit = INITIAL_STATION_TRACKS,
            ).getOrElse {
                TrackLog.w(
                    "Ciel",
                    "Android Auto station failed: ${it.message}",
                    about = seed.videoId,
                )
                return@launch
            }
            if (related.isEmpty()) return@launch

            val activePlayer = player ?: return@launch
            val activeManualQueue = (0 until activePlayer.mediaItemCount)
                .map { activePlayer.getMediaItemAt(it) }
                .filterNot { it.fromAutoplay }
                .map { it.mediaId }
            if (activePlayer.currentMediaItem?.mediaId != currentItem.mediaId ||
                activeManualQueue != originalManualQueue
            ) {
                return@launch
            }

            beginRadioQueue()
            val currentIndex = activePlayer.currentMediaItemIndex
            activePlayer.addMediaItems(currentIndex + 1, related.map { it.toMediaItem() })
            val oldTail = currentIndex + 1 + related.size
            if (oldTail < activePlayer.mediaItemCount) {
                activePlayer.removeMediaItems(oldTail, activePlayer.mediaItemCount)
            }
            if (currentIndex > 0) activePlayer.removeMediaItems(0, currentIndex)
            saveQueueSnapshotImmediately(activePlayer)
        }
    }

    private var versionSwapJob: Job? = null
    private var versionSwapGeneration = 0

    private fun smoothSwapCurrentTrackVersion(
        targetMediaItem: MediaItem,
        onSwapCommitted: (() -> Unit)? = null,
    ) {
        val activePlayer = player ?: return
        val currentIndex = activePlayer.currentMediaItemIndex
        if (currentIndex !in 0 until activePlayer.mediaItemCount) return
        val currentItem = activePlayer.currentMediaItem ?: return
        if (ListenTogether.state.value.inParty) {
            TrackLog.d("Ciel", "version swap ignored: in a Listen Together party", about = currentItem.mediaId)
            return
        }
        if (crossfade?.isTransitioning() == true) {
            TrackLog.d("Ciel", "version swap deferred: Automix is mid-transition", about = currentItem.mediaId)
            return
        }
        if (shouldDeferVersionSwap(remoteSpeakerActive = speakers.active)) {
            TrackLog.d("Ciel", "version swap deferred: remote speaker is active", about = currentItem.mediaId)
            return
        }

        val sourceSong = currentItem.toSong()
        val targetSong = targetMediaItem.toSong()
        val officialMap = YtMusicRepository.versionTimeMap(sourceSong.videoId, targetSong.videoId)
        val measureAlignment = officialMap == null && AppSettings.smartVersionAlignment.value
        val holdsSwitchBar = measureAlignment || officialMap != null

        versionSwapJob?.cancel()
        val generation = ++versionSwapGeneration
        versionSwapJob = scope.launch(Dispatchers.Main) {
            val mediaId = targetMediaItem.mediaId
            swappingMediaId = mediaId
            if (holdsSwitchBar) {
                AppSettings.versionAlignmentInProgress.value = true
            }
            try {
                val startPosition = activePlayer.currentPosition
                val alignmentOffsetMs = if (measureAlignment) {
                    prepareVersionAlignment(sourceSong, targetSong, startPosition)
                } else {
                    0L
                }
                val alignedPosition: (Long) -> Long = if (officialMap != null) {
                    { pos -> officialMap.map(pos).coerceAtLeast(0L) }
                } else {
                    { pos -> (pos + alignmentOffsetMs).coerceAtLeast(0L) }
                }
                if (officialMap != null) {
                    val mapped = alignedPosition(startPosition)
                    VersionAudioAligner.publishPhase(
                        VersionAudioAligner.beginAttempt(sourceSong.videoId, targetSong.videoId),
                        VersionAudioAligner.CutPhase.ALIGNED,
                        mapped - startPosition,
                    )
                    TrackLog.d(
                        "Ciel",
                        "version swap using YouTube's time map: ${startPosition}ms -> ${mapped}ms",
                        about = sourceSong.videoId,
                    )
                }

                if (player !== activePlayer ||
                    activePlayer.currentMediaItemIndex != currentIndex ||
                    activePlayer.currentMediaItem?.mediaId != sourceSong.videoId
                ) {
                    swappingMediaId = null
                    return@launch
                }

                val standbyPlayer = spare
                val canCrossfade = standbyPlayer != null &&
                    (activePlayer.isPlaying || activePlayer.playbackState == Player.STATE_READY)

                if (!canCrossfade || standbyPlayer == null) {
                    val pos = alignedPosition(activePlayer.currentPosition)
                    val wasPlaying = activePlayer.playWhenReady
                    activePlayer.replaceMediaItem(currentIndex, targetMediaItem)
                    activePlayer.seekTo(currentIndex, pos)
                    if (wasPlaying) activePlayer.play()
                    onSwapCommitted?.invoke()
                    refreshCustomLayouts()
                    swappingMediaId = null
                    return@launch
                }

                val newItems = (0 until activePlayer.mediaItemCount).map { i ->
                    if (i == currentIndex) targetMediaItem else activePlayer.getMediaItemAt(i)
                }
                val wasPlaying = activePlayer.playWhenReady
                val alignedStartPos = alignedPosition(activePlayer.currentPosition)

            standbyPlayer.stop()
            standbyPlayer.clearMediaItems()
            standbyPlayer.skipSilenceEnabled = activePlayer.skipSilenceEnabled
            standbyPlayer.repeatMode = activePlayer.repeatMode
            standbyPlayer.shuffleModeEnabled = false
            standbyPlayer.setPlaybackSpeed(AppSettings.playbackSpeed.value)
            standbyPlayer.volume = 0f
            standbyPlayer.setMediaItems(newItems, currentIndex, alignedStartPos)
            spareLoudness().track(mediaId, nextMediaIdOf(standbyPlayer))
            standbyPlayer.playWhenReady = false
            standbyPlayer.prepare()

            val timeoutAt = SystemClock.elapsedRealtime() + 7_000L
            var isReady = false
            while (isActive && SystemClock.elapsedRealtime() < timeoutAt) {
                if (player !== activePlayer ||
                    activePlayer.currentMediaItemIndex != currentIndex
                ) {
                    standbyPlayer.stop()
                    standbyPlayer.clearMediaItems()
                    standbyPlayer.volume = 1f
                    swappingMediaId = null
                    return@launch
                }

                if (standbyPlayer.playbackState == Player.STATE_READY) {
                    isReady = true
                    break
                }
                if (standbyPlayer.playbackState == Player.STATE_IDLE && standbyPlayer.playerError != null) {
                    break
                }
                delay(20)
            }

            if (!isReady) {
                TrackLog.w("Ciel", "version swap standby player failed to prepare, applying directly", about = mediaId)
                standbyPlayer.stop()
                standbyPlayer.clearMediaItems()
                standbyPlayer.volume = 1f
                swappingMediaId = null
                val pos = alignedPosition(activePlayer.currentPosition)
                activePlayer.replaceMediaItem(currentIndex, targetMediaItem)
                activePlayer.seekTo(currentIndex, pos)
                if (wasPlaying) activePlayer.play()
                onSwapCommitted?.invoke()
                onTrackBecameCurrent(
                    targetMediaItem,
                    previousEnded = false,
                    reason = Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED,
                    alreadyAudible = true,
                )
                refreshCustomLayouts()
                return@launch
            }

            standbyPlayer.seekTo(currentIndex, alignedPosition(activePlayer.currentPosition))

            val willPlay = wasPlaying && activePlayer.playWhenReady
            if (willPlay) {
                standbyPlayer.play()
                val runningTimeout = SystemClock.elapsedRealtime() + 600L
                while (isActive && !standbyPlayer.isPlaying && SystemClock.elapsedRealtime() < runningTimeout) {
                    delay(10)
                }
                if (standbyPlayer.isPlaying) {
                    standbyPlayer.seekTo(currentIndex, alignedPosition(activePlayer.currentPosition))
                    val resyncTimeout = SystemClock.elapsedRealtime() + 300L
                    while (isActive && standbyPlayer.playbackState != Player.STATE_READY && SystemClock.elapsedRealtime() < resyncTimeout) {
                        delay(10)
                    }
                }
            } else {
                val seekTimeout = SystemClock.elapsedRealtime() + 400L
                while (isActive && standbyPlayer.playbackState != Player.STATE_READY && SystemClock.elapsedRealtime() < seekTimeout) {
                    delay(10)
                }
            }

            val swapCrossfadeMs = 550L
            val fadeStart = SystemClock.elapsedRealtime()
            if (!holdsSwitchBar) {
                AppSettings.smartMixInProgress.value = true
            }

            try {
                while (isActive) {
                    val elapsed = SystemClock.elapsedRealtime() - fadeStart
                    val progress = (elapsed.toFloat() / swapCrossfadeMs).coerceIn(0f, 1f)

                    if (player !== activePlayer || activePlayer.currentMediaItemIndex != currentIndex) {
                        standbyPlayer.stop()
                        standbyPlayer.clearMediaItems()
                        standbyPlayer.volume = 1f
                        activePlayer.volume = 1f
                        swappingMediaId = null
                        return@launch
                    }

                    if (standbyPlayer.playWhenReady != activePlayer.playWhenReady) {
                        standbyPlayer.playWhenReady = activePlayer.playWhenReady
                    }

                    val inGain = sin(progress * (PI / 2.0)).toFloat()
                    val outGain = cos(progress * (PI / 2.0)).toFloat()
                    standbyPlayer.volume = inGain
                    activePlayer.volume = outGain
                    val swapTrim = 1f / sqrt((inGain + outGain).coerceAtLeast(1f))
                    loudnessA.setBlendTrim(swapTrim)
                    loudnessB.setBlendTrim(swapTrim)

                    if (progress >= 1f) break
                    delay(16)
                }

                adoptPlayerForVersionSwap(outgoing = activePlayer, incoming = standbyPlayer)
                onSwapCommitted?.invoke()
            } finally {
                loudnessA.setBlendTrim(1f)
                loudnessB.setBlendTrim(1f)
                if (!holdsSwitchBar) {
                    AppSettings.smartMixInProgress.value = false
                }
            }
            } finally {
                if (generation == versionSwapGeneration) {
                    AppSettings.versionAlignmentInProgress.value = false
                }
            }
        }
    }

    private val versionAlignmentMeasurements = ConcurrentHashMap<Pair<String, String>, Deferred<Long?>>()

    private fun measureVersionAlignmentAsync(sourceSong: Song, targetSong: Song): Deferred<Long?> {
        val sourceId = sourceSong.videoId
        val targetId = targetSong.videoId
        val key = sourceId to targetId
        VersionAudioAligner.getCachedOffsetMs(sourceId, targetId)?.let { return CompletableDeferred(it) }
        versionAlignmentMeasurements[key]?.let { return it }
        val deferred = scope.async(Dispatchers.Main) {
            try {
                val sourceUri = Uri.parse(sourceSong.localUri ?: AutomixAnalysisSource.opusUri(sourceId))
                val targetUri = Uri.parse(targetSong.localUri ?: AutomixAnalysisSource.opusUri(targetId))
                withContext(Dispatchers.IO) {
                    val sourceHead = async {
                        sourceSong.localUri != null ||
                            AudioCache.awaitAnalysisHead(sourceUri, ALIGNMENT_HEAD_TIMEOUT_MS)
                    }
                    val targetHead = async {
                        targetSong.localUri != null ||
                            AudioCache.awaitAnalysisHead(targetUri, ALIGNMENT_HEAD_TIMEOUT_MS)
                    }
                    val sourceReady = sourceHead.await()
                    val targetReady = targetHead.await()
                    if (!sourceReady || !targetReady) {
                        TrackLog.w(
                            "Ciel",
                            "version alignment head short on disk (source=$sourceReady, " +
                                "target=$targetReady) for '${sourceSong.title}'",
                            sourceId,
                        )
                    }
                }
                withTimeoutOrNull(ALIGNMENT_MEASURE_TIMEOUT_MS) {
                    VersionAudioAligner.findOffsetMs(
                        context = this@PlaybackService,
                        sourceSong = sourceSong,
                        targetSong = targetSong,
                    )
                }
            } finally {
                versionAlignmentMeasurements.remove(key)
            }
        }
        versionAlignmentMeasurements[key] = deferred
        return deferred
    }

    private suspend fun prepareVersionAlignment(
        sourceSong: Song,
        targetSong: Song,
        currentPosMs: Long,
    ): Long {
        val sourceId = sourceSong.videoId
        val targetId = targetSong.videoId

        VersionAudioAligner.getCachedOffsetMs(sourceId, targetId)?.let { cached ->
            val cachedToken = VersionAudioAligner.beginAttempt(sourceId, targetId)
            VersionAudioAligner.publishPhase(
                cachedToken,
                VersionAudioAligner.CutPhase.ALIGNED,
                cached,
                fromCache = true,
            )
            return cached
        }

        val token = VersionAudioAligner.beginAttempt(sourceId, targetId)
        try {
            VersionAudioAligner.publishPhase(token, VersionAudioAligner.CutPhase.FETCHING)
            val deferred = measureVersionAlignmentAsync(sourceSong, targetSong)
            VersionAudioAligner.publishPhase(token, VersionAudioAligner.CutPhase.MEASURING)
            val measured = deferred.await()
            if (measured == null) {
                TrackLog.w(
                    "Ciel",
                    "version alignment found nothing to measure for '${sourceSong.title}'; switching with no shift",
                    sourceId,
                )
                VersionAudioAligner.publishPhase(token, VersionAudioAligner.CutPhase.FAILED)
                return 0L
            }
            VersionAudioAligner.publishPhase(token, VersionAudioAligner.CutPhase.ALIGNED, measured)
            return measured
        } catch (e: CancellationException) {
            VersionAudioAligner.publishPhase(token, VersionAudioAligner.CutPhase.FAILED)
            throw e
        }
    }

    private fun adoptFormatOf(incoming: ExoPlayer) {
        if (incoming.audioFormat == null) return
        audioFormatFor = incoming.currentMediaItem?.mediaId
    }

    private fun adoptPlayerForVersionSwap(outgoing: ExoPlayer, incoming: ExoPlayer) {
        setSessionOwner(outgoing, owns = false)
        setSessionOwner(incoming, owns = true)

        outgoing.removeListener(playbackListener)
        outgoing.removeAnalyticsListener(formatListener)

        player = incoming
        spare = outgoing

        val heldFilter = activeFilter
        activeFilter = spareFilter
        spareFilter = heldFilter

        incoming.addListener(playbackListener)
        incoming.addAnalyticsListener(formatListener)
        adoptFormatOf(incoming)

        switchSessionPlayer(incoming, requireNotNull(crossfade))
        crossfade?.listenTo(incoming)

        incoming.volume = 1f
        outgoing.stop()
        outgoing.clearMediaItems()
        outgoing.volume = 1f

        swappingMediaId = null
        refreshCustomLayouts()

        onTrackBecameCurrent(
            incoming.currentMediaItem,
            previousEnded = false,
            reason = Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED,
            alreadyAudible = true,
        )
    }

    private fun revertCurrentToOriginal() {
        val activePlayer = player ?: return
        val index = activePlayer.currentMediaItemIndex
        if (index !in 0 until activePlayer.mediaItemCount) return
        val song = activePlayer.currentMediaItem?.toSong() ?: return
        if (!song.hasYouTubeOriginal() ||
            song.localUri != null ||
            OriginalVersion.isPinned(song.videoId)
        ) {
            return
        }

        OriginalVersion.pin(song.videoId)
        val position = activePlayer.currentPosition
        val wasPlaying = activePlayer.isPlaying
        swappingMediaId = song.videoId
        activePlayer.replaceMediaItem(index, song.toDirectYouTubeMediaItem())
        activePlayer.seekTo(index, position)
        if (wasPlaying) activePlayer.play()
        refreshCustomLayouts()
    }

    private fun swapCurrentToVersion(args: Bundle) {
        val activePlayer = player ?: return
        val index = activePlayer.currentMediaItemIndex
        if (index !in 0 until activePlayer.mediaItemCount) return
        val song = activePlayer.currentMediaItem?.toSong() ?: return

        val targetVideoId = args.getString("targetVideoId")
        val targetIsVideo = args.getBoolean("targetIsVideo", false)

        if (targetVideoId == null || targetVideoId == song.videoId) return

        val position = activePlayer.currentPosition
        val wasPlaying = activePlayer.isPlaying
        swappingMediaId = targetVideoId
        PlaybackTracker.onVersionSwapped(song.videoId, targetVideoId)

        val targetSong = song.copy(
            videoId = targetVideoId,
            isVideo = targetIsVideo,
            isVideoOrigin = if (targetIsVideo) false else song.isVideoOrigin,
        )

        activePlayer.replaceMediaItem(index, targetSong.toMediaItem())
        activePlayer.seekTo(index, position)
        if (wasPlaying) activePlayer.play()
        refreshCustomLayouts()
    }

    private fun queueUndoFingerprint(): QueueUndoFingerprint? {
        val raw = player ?: return null
        val party = ListenTogether.state.value
        val context = boundedContextRegistry.snapshot()
        return QueueUndoFingerprint(
            player = raw,
            items = (0 until raw.mediaItemCount).map(raw::getMediaItemAt),
            currentIndex = raw.currentMediaItemIndex,
            repeatMode = raw.repeatMode,
            playWhenReady = if (speakers.active) speakers.playWhenReady else raw.playWhenReady,
            contextToken = boundedContextToken,
            contextRegistryToken = context?.contextToken,
            contextVersion = context?.version,
            window = boundedContextWindow?.snapshot(),
            edits = boundedEditState,
            source = boundedContextSource,
            sourceConfigs = SourceRegistry.configs.value.toList(),
            routeRevision = queueUndoRouteRevision,
            castActive = castPlayback.active,
            outputId = resolveActiveOutputDevice()?.id,
            selectedOutputId = AudioRouting.selectedId.value,
            partyCode = party.code,
            partyQueueSeq = party.queue.seq,
            partyPlaybackSeq = party.playback.seq,
            partyPlaybackQueueSeq = party.playback.queueSeq,
            controlsLocked = party.controlsLocked,
        )
    }

    private fun invalidateQueueUndo() {
        queueUndoInvalidationRevision++
        queueUndoEdit = null
        queueUndoExpiryJob?.cancel()
        queueUndoExpiryJob = null
        QueueScreenUndo.clear()
    }

    private fun checkQueueUndoValidity() {
        val edit = queueUndoEdit ?: return
        if (SystemClock.elapsedRealtime() >= edit.expiresAt ||
            crossfade?.isTransitioning() == true || versionSwapJob?.isActive == true ||
            queueUndoFingerprint() != edit.after
        ) invalidateQueueUndo()
    }

    private fun isQueueUndoRestoring(raw: ExoPlayer): Boolean = queueUndoRestoreBatch?.let {
        it.player === raw && (it.applying || it.matches(raw))
    } == true

    private suspend fun settleQueueUndoEdit(): Boolean = withTimeoutOrNull(5_000L) {
        versionSwapJob?.join()
        if (crossfade?.isTransitioning() == true) crossfade?.onSkipRequested()
        while (crossfade?.isTransitioning() == true || versionSwapJob?.isActive == true) delay(16L)
        true
    } ?: false

    private fun queueEntryIdentities(args: Bundle): List<QueueEntryIdentity>? {
        val mediaIds = args.getStringArrayList(EXTRA_QUEUE_BULK_MEDIA_IDS) ?: return null
        val entryIds = args.getStringArrayList(EXTRA_QUEUE_BULK_ENTRY_IDS) ?: return null
        val hasEntryIds = args.getBooleanArray(EXTRA_QUEUE_BULK_ENTRY_ID_PRESENT) ?: return null
        val occurrences = args.getIntArray(EXTRA_QUEUE_BULK_OCCURRENCES) ?: return null
        if (mediaIds.isEmpty() || mediaIds.size != entryIds.size ||
            mediaIds.size != hasEntryIds.size || mediaIds.size != occurrences.size
        ) return null
        if (mediaIds.indices.any {
                mediaIds[it].isBlank() || occurrences[it] < 0 ||
                    (hasEntryIds[it] && entryIds[it].isEmpty()) ||
                    (!hasEntryIds[it] && entryIds[it].isNotEmpty())
            }
        ) return null
        return mediaIds.indices.map { index ->
            QueueEntryIdentity(
                mediaIds[index],
                entryIds[index].takeIf { hasEntryIds[index] },
                occurrences[index],
            )
        }
    }

    private fun resolveQueueEntryIndices(
        before: QueueUndoFingerprint,
        identities: List<QueueEntryIdentity>,
        window: QueueWindow?,
    ): List<Int> {
        val candidates = HashMap<Pair<String, String?>, MutableList<Int>>()
        before.items.forEachIndexed { index, item ->
            candidates.getOrPut(item.mediaId to item.queueEntryId) { mutableListOf() } += index
        }
        val requested = HashSet<QueueEntryIdentity>()
        val indices = mutableListOf<Int>()
        identities.forEach { identity ->
            if (!requested.add(identity)) return@forEach
            val index = candidates[identity.mediaId to identity.queueEntryId]
                ?.getOrNull(identity.occurrence) ?: return@forEach
            val item = before.items[index]
            if (index > before.currentIndex && item.queueTier == QueueTier.CONTEXT) {
                val canonicalIndex = item.canonicalIndex
                val cycleId = item.contextCycleId
                if (window == null || canonicalIndex == null || cycleId == null ||
                    !window.exclude(QueueWindowEntry(canonicalIndex, cycleId))
                ) return@forEach
            }
            indices += index
        }
        return indices.sorted()
    }

    private fun sameQueueUndoRoute(
        before: QueueUndoFingerprint,
        current: QueueUndoFingerprint,
    ): Boolean = before.player === current.player &&
        before.contextToken == current.contextToken &&
        before.contextRegistryToken == current.contextRegistryToken &&
        before.source == current.source &&
        before.sourceConfigs == current.sourceConfigs &&
        before.routeRevision == current.routeRevision &&
        before.castActive == current.castActive &&
        before.outputId == current.outputId &&
        before.selectedOutputId == current.selectedOutputId &&
        before.partyCode == current.partyCode &&
        before.controlsLocked == current.controlsLocked

    private suspend fun finishQueueUndoRemoval(
        before: QueueUndoFingerprint,
        raw: ExoPlayer,
        oldPosition: Long,
        removedCurrent: Boolean,
        mutationSettled: CompletableDeferred<Unit>,
        removedCount: Int,
        messageForCount: (Int) -> String,
    ): Boolean {
        partySync?.onLocalIntent()
        saveQueueSnapshotImmediately(raw)
        val synchronousAfter = queueUndoFingerprint() ?: return true
        val settlingRevision = queueUndoInvalidationRevision
        boundedTopUpJob?.join()
        val settled = withTimeoutOrNull(1_000L) { mutationSettled.await(); true } ?: false
        if (queueUndoMutationSettled === mutationSettled) queueUndoMutationSettled = null
        if (!settled) return true
        delay(1L)
        val after = queueUndoFingerprint() ?: return true
        if (queueUndoInvalidationRevision != settlingRevision ||
            after != synchronousAfter.copy(items = after.items, window = after.window, edits = after.edits) ||
            after.edits.contextGeneration != synchronousAfter.edits.contextGeneration ||
            !isQueueUndoSubsequence(synchronousAfter.items, after.items)
        ) return true
        val token = UUID.randomUUID().toString()
        val edit = QueueUndoEdit(
            token, before, oldPosition, removedCurrent, after,
            SystemClock.elapsedRealtime() + 4_500L,
        )
        queueUndoEdit = edit
        QueueScreenUndo.publish(QueueUndoNotice(token, messageForCount(removedCount)))
        queueUndoExpiryJob = scope.launch {
            while (queueUndoEdit === edit) {
                delay(minOf(100L, (edit.expiresAt - SystemClock.elapsedRealtime()).coerceAtLeast(1L)))
                checkQueueUndoValidity()
            }
        }
        return true
    }

    private suspend fun removeQueueEntriesWithUndo(args: Bundle): Boolean {
        if (ListenTogether.state.value.controlsLocked) return false
        val requested = queueUndoFingerprint() ?: return false
        val identities = queueEntryIdentities(args) ?: return false
        if (!settleQueueUndoEdit()) return false
        val before = queueUndoFingerprint() ?: return false
        if (!sameQueueUndoRoute(requested, before) || ListenTogether.state.value.controlsLocked) return false
        if (before.window != null &&
            (before.contextToken != before.contextRegistryToken || boundedContextWindow == null)
        ) return false

        val contextWindow = before.window?.let { QueueWindow.restore(it) }
        val indices = resolveQueueEntryIndices(before, identities, contextWindow)
        if (indices.isEmpty()) return false
        val raw = before.player
        val oldPosition = (if (speakers.active) speakers.positionMs else raw.currentPosition).coerceAtLeast(0L)
        val removedCurrent = before.currentIndex in indices
        invalidateQueueUndo()
        boundedContextWindow = contextWindow
        val mutationSettled = CompletableDeferred<Unit>()
        queueUndoMutationSettled = mutationSettled
        try {
            var end = indices.size
            while (end > 0) {
                var start = end - 1
                while (start > 0 && indices[start - 1] == indices[start] - 1) start--
                raw.removeMediaItems(indices[start], indices[end - 1] + 1)
                end = start
            }
        } catch (error: Exception) {
            queueUndoMutationSettled = null
            boundedContextWindow = before.window?.let { QueueWindow.restore(it) }
            throw error
        }
        val removedCount = before.items.size - raw.mediaItemCount
        if (removedCount <= 0) {
            queueUndoMutationSettled = null
            boundedContextWindow = before.window?.let { QueueWindow.restore(it) }
            return false
        }
        return finishQueueUndoRemoval(
            before = before,
            raw = raw,
            oldPosition = oldPosition,
            removedCurrent = removedCurrent,
            mutationSettled = mutationSettled,
            removedCount = removedCount,
            messageForCount = { count ->
                resources.getQuantityString(R.plurals.queue_removed_count, count, count)
            },
        )
    }

    private suspend fun removeQueueWithUndo(args: Bundle, clear: Boolean): Boolean {
        if (ListenTogether.state.value.controlsLocked) return false
        val requested = queueUndoFingerprint() ?: return false
        val requestedIndex = args.getInt(EXTRA_QUEUE_MOVE_INDEX, -1)
        if (!clear) {
            val item = requested.items.getOrNull(requestedIndex) ?: return false
            if (item.mediaId != args.getString(EXTRA_QUEUE_MOVE_MEDIA) ||
                item.queueEntryId != args.getString(EXTRA_QUEUE_MOVE_ENTRY)
            ) return false
        }
        if (!settleQueueUndoEdit() || queueUndoFingerprint() != requested) return false
        val before = queueUndoFingerprint() ?: return false
        if (before.window != null && before.contextToken != before.contextRegistryToken) return false
        val raw = before.player
        val indices = if (clear) {
            (before.currentIndex + 1 until before.items.size).filter {
                before.items[it].queueTier == QueueTier.USER_QUEUE
            }
        } else listOf(requestedIndex)
        if (indices.isEmpty()) return false
        val oldPosition = (if (speakers.active) speakers.positionMs else raw.currentPosition).coerceAtLeast(0L)
        val removedCurrent = before.currentIndex in indices
        invalidateQueueUndo()
        val mutationSettled = CompletableDeferred<Unit>()
        queueUndoMutationSettled = mutationSettled
        try {
            if (clear) QueueCoordinator.clearUserQueue(raw) else raw.removeMediaItem(requestedIndex)
        } catch (error: Exception) {
            queueUndoMutationSettled = null
            throw error
        }
        if (raw.mediaItemCount == before.items.size) {
            queueUndoMutationSettled = null
            boundedContextWindow = before.window?.let { QueueWindow.restore(it) }
            return false
        }
        val removedCount = before.items.size - raw.mediaItemCount
        return finishQueueUndoRemoval(
            before = before,
            raw = raw,
            oldPosition = oldPosition,
            removedCurrent = removedCurrent,
            mutationSettled = mutationSettled,
            removedCount = removedCount,
            messageForCount = {
                if (clear) getString(R.string.queue_cleared)
                else getString(
                    R.string.queue_removed_song,
                    before.items[requestedIndex].mediaMetadata.title?.toString().orEmpty(),
                )
            },
        )
    }

    private fun isQueueUndoSubsequence(held: List<MediaItem>, original: List<MediaItem>): Boolean {
        var next = 0
        original.forEach { if (next < held.size && held[next] === it) next++ }
        return next == held.size
    }

    private suspend fun undoQueueEdit(args: Bundle): Boolean {
        checkQueueUndoValidity()
        val edit = queueUndoEdit ?: return false
        if (args.getString(EXTRA_QUEUE_UNDO_TOKEN) != edit.token) return false
        if (!settleQueueUndoEdit()) return false
        checkQueueUndoValidity()
        if (queueUndoEdit !== edit) return false
        val raw = player ?: return false
        val before = edit.before
        val restoredWindow = before.window?.let { QueueWindow.restore(it) }
        val reinsertOnly = !edit.removedCurrent &&
            isQueueUndoSubsequence(edit.after.items, before.items)
        val position = if (edit.removedCurrent) edit.positionMs else
            (if (speakers.active) speakers.positionMs else raw.currentPosition).coerceAtLeast(0L)
        invalidateQueueUndo()
        boundedTopUpJob?.cancel()
        boundedTopUpJob = null
        boundedContextWindow = restoredWindow
        boundedEditState = before.edits
        val batch = QueueUndoRestoreBatch(raw, before.items, before.currentIndex)
        queueUndoRestoreBatch = batch
        try {
            if (reinsertOnly) {
                var index = 0
                while (index < before.items.size) {
                    if (index < raw.mediaItemCount && raw.getMediaItemAt(index) === before.items[index]) {
                        index++
                    } else {
                        val start = index
                        val nextHeld = if (index < raw.mediaItemCount) raw.getMediaItemAt(index) else null
                        while (index < before.items.size && before.items[index] !== nextHeld) index++
                        raw.addMediaItems(start, before.items.subList(start, index))
                    }
                }
            } else {
                raw.setMediaItems(before.items, before.currentIndex, position)
                raw.prepare()
                raw.playWhenReady = !speakers.active && before.playWhenReady
                if (speakers.active &&
                    !speakers.restoreQueueCurrent(raw.currentMediaItem, position, before.playWhenReady)
                ) return false
            }
            batch.applying = false
            val settled = withTimeoutOrNull(1_000L) { batch.settled.await(); true } ?: false
            if (!settled) return false
            if (!batch.matches(raw) || player !== raw) return false
            saveQueueSnapshotImmediately(raw)
            partySync?.onLocalIntent()
            return true
        } finally {
            if (queueUndoRestoreBatch === batch) queueUndoRestoreBatch = null
        }
    }

    private suspend fun replayFromHistory(args: Bundle): Boolean {
        if (ListenTogether.state.value.controlsLocked || ListenTogether.state.value.inParty) return false
        val before = mediaSession?.player ?: return false
        val requestedIndex = args.getInt(EXTRA_QUEUE_MOVE_INDEX, -1)
        val entryId = args.getString(EXTRA_QUEUE_MOVE_ENTRY)
        val mediaId = args.getString(EXTRA_QUEUE_MOVE_MEDIA)
        val candidates = (0 until before.mediaItemCount).filter { index ->
            val candidate = before.getMediaItemAt(index)
            candidate.mediaId == mediaId && candidate.queueEntryId == entryId
        }
        val originalIndex = if (entryId != null) {
            candidates.singleOrNull() ?: candidates.firstOrNull { it == requestedIndex }
        } else candidates.firstOrNull { it == requestedIndex }
        if (originalIndex == null || originalIndex >= before.currentMediaItemIndex) return false
        val original = before.getMediaItemAt(originalIndex)
        if (boundedContextWindow != null && original.queueTier == QueueTier.CONTEXT) return false
        val contextGeneration = boundedEditState.contextGeneration
        if (!settleQueueUndoEdit() || ListenTogether.state.value.controlsLocked ||
            ListenTogether.state.value.inParty || boundedEditState.contextGeneration != contextGeneration
        ) return false
        val activePlayer = activeSessionPlayer ?: return false
        val from = (0 until activePlayer.mediaItemCount)
            .filter { activePlayer.getMediaItemAt(it) === original }.singleOrNull() ?: return false
        if (!activePlayer.replayFromHistory(from)) return false
        player?.let(::saveQueueSnapshotImmediately)
        return true
    }

    private suspend fun moveQueueEntryToUser(args: Bundle): Boolean {
        if (ListenTogether.state.value.controlsLocked) return false
        val before = mediaSession?.player ?: return false
        val requestedIndex = args.getInt(EXTRA_QUEUE_MOVE_INDEX, -1)
        val entryId = args.getString(EXTRA_QUEUE_MOVE_ENTRY)
        val mediaId = args.getString(EXTRA_QUEUE_MOVE_MEDIA)
        val candidates = (0 until before.mediaItemCount).filter { index ->
            val candidate = before.getMediaItemAt(index)
            candidate.mediaId == mediaId && candidate.queueEntryId == entryId
        }
        val originalIndex = if (entryId != null) {
            candidates.singleOrNull() ?: candidates.firstOrNull { it == requestedIndex }
        } else candidates.firstOrNull { it == requestedIndex }
        if (originalIndex == null || originalIndex == before.currentMediaItemIndex) return false
        val original = before.getMediaItemAt(originalIndex)
        val wasHistory = originalIndex < before.currentMediaItemIndex
        val contextGeneration = boundedEditState.contextGeneration
        val partyCode = ListenTogether.state.value.code
        if (!settleQueueUndoEdit() || ListenTogether.state.value.controlsLocked ||
            ListenTogether.state.value.code != partyCode || boundedEditState.contextGeneration != contextGeneration
        ) return false
        val activePlayer = mediaSession?.player ?: return false
        val from = (0 until activePlayer.mediaItemCount)
            .filter { activePlayer.getMediaItemAt(it) === original }.singleOrNull() ?: return false
        if (from == activePlayer.currentMediaItemIndex ||
            (from < activePlayer.currentMediaItemIndex) != wasHistory
        ) return false
        val item = activePlayer.getMediaItemAt(from)
        val timeline = (0 until activePlayer.mediaItemCount).map { activePlayer.getMediaItemAt(it).toSong() }
        val insertion = QueueCoordinator.findUserQueueInsertionIndex(
            timeline = timeline,
            currentIndex = activePlayer.currentMediaItemIndex,
            isNext = AppSettings.swipeToPlayNext.value,
        )
        val target = if (from < insertion) insertion - 1 else insertion
        if (item.queueTier == QueueTier.USER_QUEUE && from == target) return false
        val window = boundedContextWindow
        if (!wasHistory && item.queueTier == QueueTier.CONTEXT && window != null &&
            !ListenTogether.state.value.inParty
        ) {
            if (boundedContextToken == null ||
                boundedContextRegistry.snapshot()?.contextToken != boundedContextToken
            ) return false
            val canonicalIndex = item.canonicalIndex ?: return false
            val cycleId = item.contextCycleId ?: return false
            val excluded = window.snapshot().excludedEntries
            val lastPlannedOccurrence = cycleId > window.cycleId &&
                (0 until window.canonicalSize).none { index ->
                    index != canonicalIndex && QueueWindowEntry(index, cycleId) !in excluded
                }
            if (!lastPlannedOccurrence &&
                !window.exclude(QueueWindowEntry(canonicalIndex, cycleId))
            ) return false
        }
        activePlayer.replaceMediaItem(from, QueueShuffle.withQueueMetadata(item, newTier = QueueTier.USER_QUEUE))
        if (from != target) activePlayer.moveMediaItem(from, target)
        if (from == target) {
            val entryId = item.queueEntryId
            if (entryId != null) {
                mediaSession?.let { session ->
                    val extras = Bundle(session.sessionExtras)
                    val revision = extras.getLong(EXTRA_QUEUE_REFRESH_REVISION, 0L) + 1L
                    extras.putLong(EXTRA_QUEUE_REFRESH_REVISION, revision)
                    extras.putString(EXTRA_QUEUE_REFRESH_ENTRY_ID, entryId)
                    extras.putString(EXTRA_QUEUE_REFRESH_MEDIA_ID, item.mediaId)
                    extras.putString(EXTRA_QUEUE_REFRESH_TIER, QueueTier.USER_QUEUE.name)
                    session.setSessionExtras(extras)
                }
            }
        }
        partySync?.onLocalIntent()
        player?.let(::saveQueueSnapshotImmediately)
        return true
    }

    private fun toggleShuffleFromSession() {
        if (ListenTogether.state.value.controlsLocked) {
            reportPartyLocked()
            return
        }
        crossfade?.cancelAutoMixVisual()
        val window = boundedContextWindow
        if (window != null && !ListenTogether.state.value.inParty) {
            val target = !(boundedEditState.desiredShuffle ?: window.isShuffleEnabled)
            boundedEditState = BoundedQueueEdits.requestShuffle(
                boundedEditState,
                desiredShuffle = target,
            )
            if (crossfade?.isTransitioning() != true) applyDeferredBoundedQueueEdit()
            return
        }
        if (ListenTogether.state.value.inParty) QueueShuffle.clearCanonicalContext()
        player?.let(QueueShuffle::toggle)
        refreshCustomLayouts()
    }

    private fun applyDeferredBoundedQueueEdit() {
        val exoPlayer = player ?: return
        val window = boundedContextWindow ?: return
        if (ListenTogether.state.value.inParty || crossfade?.isTransitioning() == true) return
        val settlement = BoundedQueueEdits.settle(
            state = boundedEditState,
            settledGeneration = boundedEditState.contextGeneration,
        )
        val edit = settlement.edit ?: return
        boundedEditState = settlement.state
        boundedContextAnchor(exoPlayer)?.let { anchor ->
            if (window.currentCanonicalIndex != anchor) window.jumpTo(anchor)
        }
        if (edit.desiredShuffle != null) {
            val snapshot = boundedContextRegistry.snapshot()
            if (snapshot == null || snapshot.contextToken != boundedContextToken) {
                Log.w("QueueShuffle", "Cannot reorder: bounded context is no longer available")
                return
            }
            window.setShuffle(edit.desiredShuffle, shuffleSeed = Random.nextLong())
            replaceBoundedUpcoming(exoPlayer, window)
            QueueShuffle.setEnabled(edit.desiredShuffle)
            AppSettings.setShuffleEnabled(edit.desiredShuffle)
        }
        if (edit.refresh) replaceBoundedUpcoming(exoPlayer, window)
        if (edit.topUp) {
            applyBoundedContextTopUp()
        }
        refreshCustomLayouts()
    }

    private fun replaceBoundedUpcoming(exoPlayer: ExoPlayer, window: QueueWindow) {
        val snapshot = boundedContextRegistry.snapshot() ?: return
        if (snapshot.contextToken != boundedContextToken) return
        window.extendTo(snapshot.songs.size)
        val from = exoPlayer.currentMediaItemIndex + 1
        if (from < 0) return
        val existing = (from until exoPlayer.mediaItemCount).map(exoPlayer::getMediaItemAt)
        val users = existing.filter { it.queueTier == QueueTier.USER_QUEUE }
        val autoplay = existing.filter { it.queueTier == QueueTier.AUTOPLAY }
        val existingContext = existing.filter { it.queueTier == QueueTier.CONTEXT }
            .associateBy { QueueWindowEntry(it.canonicalIndex ?: -1, it.contextCycleId ?: window.cycleId) }
        val context = BoundedQueuePlanner.physicalUpcoming(
            window = window,
            repeatAll = exoPlayer.repeatMode == Player.REPEAT_MODE_ALL &&
                BoundedQueuePlanner.canRepeat(snapshot.continuationState),
        ).map { entry ->
            existingContext[entry] ?: boundedMediaItem(
                snapshot.songs[entry.canonicalIndex], entry.canonicalIndex, entry.cycleId,
            )
        }
        QueueShuffle.replaceChanged(exoPlayer, from, exoPlayer.mediaItemCount, users + context + autoplay)
    }

    private fun startBoundedContext(args: Bundle) {
        val requestToken = args.getString(EXTRA_BOUNDED_CONTEXT_SONGS) ?: return
        val request = BoundedContextRequests.take(requestToken) ?: return
        val result = prepareBoundedContext(request) ?: return
        val exoPlayer = player ?: return
        crossfade?.cancelAutoMixVisual()
        exoPlayer.setMediaItems(result.mediaItems, result.startIndex, result.startPositionMs)
        saveBoundedContextSnapshot(exoPlayer)
        exoPlayer.prepare()
        exoPlayer.play()
    }

    private fun prepareBoundedContext(
        request: BoundedContextRequests.Request,
    ): MediaSession.MediaItemsWithStartPosition? {
        val exoPlayer = player ?: return null
        if (CastController.state.value.casting || castPlayback.active) {
            request.handoffToken?.let(BoundedContextRequests::discard)
            return null
        }
        BoundedContextPersistence.clearImmediately()
        boundedEditState = BoundedQueueEdits.invalidateContext(boundedEditState)

        val source = request.source
        val requestedSongs = request.songs
            .filterNot { it.isUnresolvedSpotify }
            .map { it.copy(
                queueTier = QueueTier.CONTEXT,
                playbackSource = source.title,
                playbackSourceType = source.type,
                playbackSourceId = source.id,
            ) }
        if (requestedSongs.isEmpty()) return null

        val requestedIndex = request.songs.take(request.startIndex.coerceAtLeast(0))
            .count { !it.isUnresolvedSpotify }
            .coerceIn(requestedSongs.indices)
        val selectedKey = requestedSongs[requestedIndex].contextEntryKey()
        val contextToken = "${source.type.name}:${source.id.orEmpty()}:${UUID.randomUUID()}"
        val registered = boundedContextRegistry.register(
            contextToken = contextToken,
            sourceKey = "${source.type.name}:${source.id.orEmpty()}",
            browseId = source.id,
            songs = requestedSongs,
            continuationToken = request.continuationToken,
        )
        val selectedIndex = registered.songs.indexOfFirst { it.contextEntryKey() == selectedKey }
            .takeIf { it >= 0 } ?: 0
        val shuffle = request.shuffle
        val window = QueueWindow(registered.songs.size, shuffleSeed = Random.nextLong())
            .startAt(selectedIndex, shuffle)

        boundedContinuationJob?.cancel()
        boundedContextWindow = window
        boundedContextToken = contextToken
        boundedContextSource = source
        boundedContextRequest = request
        BoundedContextRequests.publish(request, registered)

        val currentIndex = exoPlayer.currentMediaItemIndex
        val upcoming = if (currentIndex in 0 until exoPlayer.mediaItemCount) {
            (currentIndex + 1 until exoPlayer.mediaItemCount).map { exoPlayer.getMediaItemAt(it) }
        } else {
            emptyList()
        }
        val userQueue = upcoming.filter { it.queueTier == QueueTier.USER_QUEUE }.map(MediaItem::toSong)
        repeatAllStash = emptyList()
        repeatAllStashSeed = null
        val repeatAll = exoPlayer.repeatMode == Player.REPEAT_MODE_ALL
        val plan = BoundedQueuePlanner.buildInitialPlan(
            contextSnapshot = registered,
            selectedIndex = selectedIndex,
            queueWindow = window,
            preservedUserQueue = userQueue,
            repeatAll = repeatAll,
        )

        boundedCanonicalJob?.cancel()
        QueueShuffle.clearCanonicalContext()
        boundedCanonicalJob = scope.launch(Dispatchers.Default) {
            val canonicalItems = registered.songs.mapIndexed { index, song ->
                val canonical = song.copy(queueEntryId = "context:$contextToken:$index")
                QueueShuffle.withQueueMetadata(
                    canonical.toMediaItem(),
                    newEntryId = canonical.queueEntryId,
                    newCanonicalIndex = index,
                    newTier = QueueTier.CONTEXT,
                )
            }
            if (isActive) QueueShuffle.setCanonicalContext(canonicalItems)
        }

        val items = boundedMediaItems(plan, window)
        val start = plan.history.size
        startBoundedContinuationLoading(contextToken)
        return MediaSession.MediaItemsWithStartPosition(
            ImmutableList.copyOf(items), start.coerceIn(items.indices), 0L,
        )
    }

    private fun clearBoundedContext() {
        boundedEditState = BoundedQueueEdits.invalidateContext(boundedEditState)
        boundedContextRequest?.handoffToken?.let(BoundedContextRequests::discard)
        boundedCanonicalJob?.cancel()
        boundedCanonicalJob = null
        boundedContinuationJob?.cancel()
        boundedContinuationJob = null
        boundedTopUpJob?.cancel()
        boundedTopUpJob = null
        boundedContextRegistry.register(
            contextToken = "cleared:${UUID.randomUUID()}",
            sourceKey = "cleared",
            browseId = null,
            songs = emptyList(),
            continuationToken = null,
        )
        BoundedContextPersistence.clearImmediately()
        boundedContextWindow = null
        boundedContextToken = null
        boundedContextSource = null
        boundedContextRequest = null
        QueueShuffle.clearCanonicalContext()
    }

    private fun startBoundedContinuationLoading(contextToken: String) {
        boundedContinuationJob?.cancel()
        boundedContinuationJob = scope.launch {
            var failures = 0
            while (isActive && boundedContextToken == contextToken) {
                val request = boundedContextRegistry.claimContinuation(contextToken) ?: return@launch
                val page = withContext(Dispatchers.IO) {
                    YtMusicRepository.moreSongs(request.continuationToken).getOrNull()
                }
                if (page == null) {
                    boundedContextRegistry.fail(request)
                    if (++failures > BOUNDED_CONTINUATION_RETRIES_MS.size) {
                        boundedContextRequest?.handoffToken?.let(BoundedContextRequests::release)
                        return@launch
                    }
                    delay(BOUNDED_CONTINUATION_RETRIES_MS[failures - 1])
                    continue
                }
                failures = 0
                val source = boundedContextSource
                val songs = page.songs.map { song ->
                    if (source == null) song else song.copy(
                        queueTier = QueueTier.CONTEXT,
                        playbackSource = source.title,
                        playbackSourceType = source.type,
                        playbackSourceId = source.id,
                    )
                }
                val result = boundedContextRegistry.complete(
                    request,
                    ContinuationPage(songs = songs, continuationToken = page.continuation),
                )
                if (result.status != ContinuationResultStatus.COMPLETED) return@launch
            }
        }
    }

    private fun scheduleBoundedContextTopUp() {
        if (player?.let(::isQueueUndoRestoring) == true) return
        if (boundedContextWindow == null || boundedContextToken == null) return
        boundedEditState = BoundedQueueEdits.requestTopUp(boundedEditState)
        if (boundedTopUpJob?.isActive == true) return
        boundedTopUpJob = scope.launch {
            if (ListenTogether.state.value.inParty) return@launch
            if (crossfade?.isTransitioning() == true) {
                return@launch
            }
            applyBoundedContextTopUp()
            boundedEditState = boundedEditState.copy(topUpPending = false)
        }
    }

    private fun applyBoundedContextTopUp() {
        val exoPlayer = player ?: return
        val window = boundedContextWindow ?: return
        val snapshot = boundedContextRegistry.snapshot() ?: return
        if (snapshot.contextToken != boundedContextToken) return
        window.extendTo(snapshot.songs.size)
        val currentIndex = boundedContextAnchor(exoPlayer) ?: window.currentCanonicalIndex ?: return
        if (window.currentCanonicalIndex != currentIndex) {
            window.jumpTo(currentIndex)
        }
        val now = exoPlayer.currentMediaItemIndex
        val afterCurrent = if (now in 0 until exoPlayer.mediaItemCount) {
            (now + 1 until exoPlayer.mediaItemCount).map { exoPlayer.getMediaItemAt(it) }
        } else emptyList()
        val existingEntries = afterCurrent
            .filter { it.queueTier == QueueTier.CONTEXT }
            .mapNotNull { item ->
                val canonicalIndex = QueueShuffle.getCanonicalIndex(item) ?: return@mapNotNull null
                QueueWindowEntry(canonicalIndex, item.contextCycleId ?: window.cycleId)
            }
        val repeatAll = exoPlayer.repeatMode == Player.REPEAT_MODE_ALL &&
            BoundedQueuePlanner.canRepeat(snapshot.continuationState)
        val additions = BoundedQueuePlanner.topUpEntries(
            window = window,
            materialized = existingEntries,
            repeatAll = repeatAll,
        )
        if (additions.isEmpty()) return
        val autoplayIndex = (now + 1 until exoPlayer.mediaItemCount)
            .firstOrNull { exoPlayer.getMediaItemAt(it).queueTier == QueueTier.AUTOPLAY }
            ?: exoPlayer.mediaItemCount
        val items = additions.map { entry ->
            boundedMediaItem(snapshot.songs[entry.canonicalIndex], entry.canonicalIndex, entry.cycleId)
        }
        exoPlayer.addMediaItems(autoplayIndex, items)
    }

    private fun boundedContextAnchor(exoPlayer: ExoPlayer): Int? {
        val current = exoPlayer.currentMediaItem
        if (current?.queueTier == QueueTier.CONTEXT) {
            QueueShuffle.getCanonicalIndex(current)?.let { return it }
        }
        val currentIndex = exoPlayer.currentMediaItemIndex
        for (index in currentIndex - 1 downTo 0) {
            val item = exoPlayer.getMediaItemAt(index)
            if (item.queueTier == QueueTier.CONTEXT) {
                QueueShuffle.getCanonicalIndex(item)?.let { return it }
            }
        }
        return null
    }

    private fun syncBoundedContextCursor(exoPlayer: ExoPlayer, mediaItem: MediaItem?) {
        if (isQueueUndoRestoring(exoPlayer)) return
        val window = boundedContextWindow ?: return
        if (ListenTogether.state.value.inParty) return
        if (mediaItem?.queueTier != QueueTier.CONTEXT) return
        val canonicalIndex = QueueShuffle.getCanonicalIndex(mediaItem) ?: return
        val cycle = mediaItem.contextCycleId
        if (cycle != null) {
            window.commit(QueueWindowEntry(canonicalIndex, cycle))
        } else if (window.currentCanonicalIndex != canonicalIndex) {
            window.jumpTo(canonicalIndex)
        }
    }

    private fun rebuildBoundedContextAfterParty() {
        val exoPlayer = player ?: return
        val window = boundedContextWindow ?: return
        val snapshot = boundedContextRegistry.snapshot() ?: return
        if (snapshot.contextToken != boundedContextToken) return
        val anchor = boundedContextAnchor(exoPlayer)
        if (anchor == null || anchor !in snapshot.songs.indices) {
            clearBoundedContext()
            return
        }
        if (window.currentCanonicalIndex != anchor) window.jumpTo(anchor)
        QueueShuffle.setCanonicalContext(
            snapshot.songs.mapIndexed { index, song ->
                val canonical = song.copy(queueEntryId = "context:${snapshot.contextToken}:$index")
                QueueShuffle.withQueueMetadata(
                    canonical.toMediaItem(),
                    newEntryId = canonical.queueEntryId,
                    newCanonicalIndex = index,
                    newTier = QueueTier.CONTEXT,
                )
            },
        )
        boundedEditState = BoundedQueueEdits.requestRefresh(boundedEditState)
        if (crossfade?.isTransitioning() != true) applyDeferredBoundedQueueEdit()
    }

    private fun boundedMediaItems(plan: BoundedContextPlan, window: QueueWindow): List<MediaItem> {
        val canonical = plan.canonicalContext
        val history = plan.history.map { song ->
            boundedMediaItem(song, canonical.indexOfFirst { it.contextEntryKey() == song.contextEntryKey() }, window.cycleId)
        }
        val current = boundedMediaItem(plan.current, plan.currentCanonicalIndex, window.cycleId)
        val user = plan.userQueue.map { it.copy(queueEntryId = it.queueEntryId ?: UUID.randomUUID().toString()).toMediaItem() }
        val context = plan.contextUpcoming.map { entry ->
            boundedMediaItem(canonical[entry.canonicalIndex], entry.canonicalIndex, entry.cycleId)
        }
        val autoplay = plan.autoplay.map { it.copy(queueEntryId = it.queueEntryId ?: UUID.randomUUID().toString()).toMediaItem() }
        return history + listOf(current) + user + context + autoplay
    }

    private fun boundedMediaItem(song: Song, canonicalIndex: Int, cycleId: Long): MediaItem {
        val entry = song.copy(
            queueTier = QueueTier.CONTEXT,
            queueEntryId = "window:${UUID.randomUUID()}",
        )
        return QueueShuffle.withQueueMetadata(
            entry.toMediaItem(),
            newEntryId = entry.queueEntryId,
            newCanonicalIndex = canonicalIndex,
            newTier = QueueTier.CONTEXT,
            newContextCycleId = cycleId,
        )
    }

    private fun toggleAutoplayFromNotification() {
        val party = ListenTogether.state.value
        if (party.controlsLocked) {
            reportPartyLocked()
            return
        }
        val enabled = if (party.inParty) !party.playback.autoplayEnabled else !AppSettings.autoplay.value
        AppSettings.setAutoplay(enabled)
        if (party.inParty) {
            ListenTogether.setAutoplay(enabled)
            refreshCustomLayouts()
            return
        }
        if (enabled) {
            autoplayLoadJob?.cancel()
            autoplayLoadJob = null
            autoplaySeed = null
            loadAutoplayForCurrentTrack()
        } else {
            autoplayLoadJob?.cancel()
            autoplayLoadJob = null
            autoplaySeed = null
            dropAutoplayTracksFromQueue()
            repeatAllStash = emptyList()
            repeatAllStashSeed = null
        }
        refreshCustomLayouts()
    }

    private fun skipIfYouTubeLabelsAi(item: MediaItem) {
        if (!app.ciel.haze.data.ai.AiMusicStore.hideAll.value) return
        val videoId = item.mediaId.takeIf(app.ciel.haze.data.ai.AiMusic::isYouTubeId) ?: return
        scope.launch {
            if (!app.ciel.haze.data.ai.AiMusicStore.youtubeLabelsAi(videoId)) return@launch
            val exoPlayer = player ?: return@launch
            val now = exoPlayer.currentMediaItem ?: return@launch
            if (now.mediaId == videoId && now.fromAutoplay && exoPlayer.hasNextMediaItem()) exoPlayer.seekToNextMediaItem()
        }
    }

    private fun loadAutoplayForCurrentTrack() {
        val exoPlayer = player ?: return
        if (isQueueUndoRestoring(exoPlayer)) return
        val party = ListenTogether.state.value
        if (!autoplayEnabled(party) ||
            exoPlayer.repeatMode == Player.REPEAT_MODE_ALL ||
            (party.inParty && autoplaySupplierId(party) != party.you?.memberId)
        ) {
            return
        }
        if (boundedContextWindow != null && !boundedAutoplayEligible(exoPlayer)) {
            return
        }
        val current = exoPlayer.currentMediaItem?.toSong() ?: return
        if (AppSettings.dontRepeatSuggestions.value) sessionSongHistory += current
        if (app.ciel.haze.data.ai.AiMusic.hides(current) && exoPlayer.currentMediaItem?.fromAutoplay == true) return
        val queuedAutoplay = partyAutoplayWaiting(party, current.videoId)
            ?: (exoPlayer.currentMediaItemIndex + 1 until exoPlayer.mediaItemCount)
                .count { exoPlayer.getMediaItemAt(it).fromAutoplay }
        val needed = MAX_QUEUED_AUTOPLAY - queuedAutoplay
        if (needed <= 0) return
        if (autoplaySeed == current.videoId) return
        autoplaySeed = current.videoId
        autoplayLoadJob = scope.launch {
            var remaining = needed
            var emptyRefreshesRemaining = MAX_AUTOPLAY_EMPTY_REFRESHES
            var seedBack = 0
            while (isActive) {
                val activePlayer = player ?: return@launch
                val activeParty = ListenTogether.state.value
                if (!autoplayEnabled(activeParty) ||
                    activePlayer.repeatMode == Player.REPEAT_MODE_ALL ||
                    activePlayer.currentMediaItem?.mediaId != current.videoId ||
                    (activeParty.inParty && autoplaySupplierId(activeParty) != activeParty.you?.memberId)
                ) {
                    return@launch
                }
                val queueSongs = (0 until activePlayer.mediaItemCount)
                    .map { activePlayer.getMediaItemAt(it).toSong() } +
                    activeParty.queue.items.takeIf { activeParty.inParty }.orEmpty().map { it.toSong() }
                val existing = if (AppSettings.dontRepeatSuggestions.value) {
                    queueSongs + sessionSongHistory
                } else {
                    queueSongs
                }
                val seedSong = if (seedBack == 0) {
                    current
                } else {
                    val at = activePlayer.currentMediaItemIndex - seedBack
                    if (at >= 0) activePlayer.getMediaItemAt(at).toSong() else current
                }
                val result = loadAutoplayTracks(existing, seedSong, remaining)
                val resolved = result.getOrElse {
                    TrackLog.w(
                        "Ciel",
                        "notification autoplay failed: ${it.message}",
                        about = current.videoId,
                    )
                    emptyList()
                }
                val latestPlayer = player ?: return@launch
                val latestParty = ListenTogether.state.value
                if (!autoplayEnabled(latestParty) ||
                    latestPlayer.repeatMode == Player.REPEAT_MODE_ALL ||
                    latestPlayer.currentMediaItem?.mediaId != current.videoId ||
                    (latestParty.inParty && autoplaySupplierId(latestParty) != latestParty.you?.memberId)
                ) {
                    return@launch
                }
                if (resolved.isNotEmpty()) {
                    if (latestParty.inParty) {
                        val landed = topUpPartyAutoplay(current.videoId, resolved)
                        if (!landed) {
                            TrackLog.w(
                                "Ciel",
                                "party did not take AutoPlay's tracks; releasing the seed to retry",
                                about = current.videoId,
                            )
                            autoplaySeed = null
                            return@launch
                        }
                    } else {
                        val queuedNow = (0 until latestPlayer.mediaItemCount)
                            .map { latestPlayer.getMediaItemAt(it).toSong() }
                        val room = MAX_QUEUED_AUTOPLAY -
                            (latestPlayer.currentMediaItemIndex + 1 until latestPlayer.mediaItemCount)
                                .count { latestPlayer.getMediaItemAt(it).fromAutoplay }
                        val fresh = resolved
                            .filterNot { song -> queuedNow.any { QueueBuilder.isSameRecording(it, song) } }
                            .take(room.coerceAtLeast(0))
                        if (fresh.isNotEmpty()) latestPlayer.addMediaItems(fresh.map { it.toMediaItem() })
                    }
                    if (AppSettings.dontRepeatSuggestions.value) sessionSongHistory += resolved
                    return@launch
                }

                val at = latestPlayer.currentMediaItemIndex
                if (at < 0 || at != latestPlayer.mediaItemCount - 1) return@launch
                if (emptyRefreshesRemaining-- > 0) {
                    delay(AUTOPLAY_EMPTY_REFRESH_DELAY_MS)
                } else {
                    delay(AUTOPLAY_WATCHDOG_MS)
                    while (isActive && player?.playWhenReady == false) delay(AUTOPLAY_WATCHDOG_MS)
                    seedBack = if (at - (seedBack + 1) >= 0) seedBack + 1 else 0
                }
                remaining = MAX_QUEUED_AUTOPLAY
            }
        }
    }

    private fun partyAutoplayWaiting(party: ListenTogether.State, videoId: String): Int? {
        if (!party.inParty) return null
        if (partyQueueIndexOf(party.queue, party.playback, videoId) < 0) return null
        return partyUpcomingAfter(party.queue, party.playback, videoId).count { it.fromAutoplay }
    }

    private val partyAutoplayLock = Mutex()

    private suspend fun topUpPartyAutoplay(currentId: String, suggestions: List<Song>): Boolean =
        partyAutoplayLock.withLock {
            withContext(NonCancellable) {
                val party = ListenTogether.state.value
                val waiting = partyUpcomingAfter(party.queue, party.playback, currentId)
                val waitingIds = waiting.mapTo(HashSet()) { it.videoId }
                val room = MAX_QUEUED_AUTOPLAY - waiting.count { it.fromAutoplay }
                val fresh = suggestions.filterNot { it.videoId in waitingIds }.take(room.coerceAtLeast(0))
                if (fresh.isEmpty()) return@withContext true
                ListenTogether.queueAdd(fresh.map { it.toPartyTrack(0L) })
                val added = fresh.first().videoId
                withTimeoutOrNull(PARTY_QUEUE_ECHO_TIMEOUT_MS) {
                    ListenTogether.state.first { state -> state.queue.items.any { it.videoId == added } }
                } != null
            }
        }

    private var autoplayAheadSeen = 0

    private fun refreshAutoplayIfQueueEmpty() {
        val exoPlayer = player ?: return
        if (isQueueUndoRestoring(exoPlayer)) return
        val aheadNow = (exoPlayer.currentMediaItemIndex + 1 until exoPlayer.mediaItemCount)
            .count { exoPlayer.getMediaItemAt(it).fromAutoplay }
        val tailShrank = aheadNow < autoplayAheadSeen
        autoplayAheadSeen = aheadNow
        if (!autoplayQueueNeedsRefresh(
                enabled = autoplayEnabled(ListenTogether.state.value),
                repeatAll = exoPlayer.repeatMode == Player.REPEAT_MODE_ALL,
                currentIndex = exoPlayer.currentMediaItemIndex,
                itemCount = exoPlayer.mediaItemCount,
                loadInProgress = autoplayLoadJob?.isActive == true,
            ) && !(tailShrank && aheadNow < MAX_QUEUED_AUTOPLAY &&
                autoplayEnabled(ListenTogether.state.value) &&
                exoPlayer.repeatMode != Player.REPEAT_MODE_ALL &&
                autoplayLoadJob?.isActive != true)
        ) {
            return
        }
        autoplayLoadJob = null
        autoplaySeed = null
        loadAutoplayForCurrentTrack()
    }

    private fun boundedAutoplayEligible(exoPlayer: ExoPlayer): Boolean {
        val window = boundedContextWindow ?: return true
        val snapshot = boundedContextRegistry.snapshot() ?: return false
        if (snapshot.contextToken != boundedContextToken) return false
        boundedContextAnchor(exoPlayer)?.let { anchor ->
            if (window.currentCanonicalIndex != anchor) window.jumpTo(anchor)
        }
        return BoundedQueuePlanner.autoplayEligible(
            window = window,
            continuationState = snapshot.continuationState,
            repeatAll = exoPlayer.repeatMode == Player.REPEAT_MODE_ALL,
        )
    }

    private fun autoplayEnabled(party: ListenTogether.State): Boolean =
        autoplayEnabledFor(party, AppSettings.autoplay.value)

    private fun dropAutoplayTracksFromQueue(): List<MediaItem> {
        val exoPlayer = player ?: return emptyList()
        val dropped = mutableListOf<MediaItem>()
        for (index in exoPlayer.mediaItemCount - 1 downTo exoPlayer.currentMediaItemIndex + 1) {
            val item = exoPlayer.getMediaItemAt(index)
            if (!item.fromAutoplay) continue
            dropped += item
            exoPlayer.removeMediaItem(index)
        }
        return dropped.reversed()
    }

    private fun stashAutoplayTracks() {
        val exoPlayer = player ?: return
        if (repeatAllStash.isNotEmpty()) return
        val dropped = dropAutoplayTracksFromQueue()
        if (dropped.isEmpty()) return
        repeatAllStash = dropped
        repeatAllStashSeed = exoPlayer.currentMediaItem?.mediaId
    }

    private fun restoreAutoplayTracks() {
        val exoPlayer = player ?: return
        val stashed = repeatAllStash
        val seed = repeatAllStashSeed
        repeatAllStash = emptyList()
        repeatAllStashSeed = null
        autoplayLoadJob?.cancel()
        autoplayLoadJob = null
        autoplaySeed = null
        if (stashed.isEmpty() || !autoplayEnabled(ListenTogether.state.value)) return
        if (exoPlayer.currentMediaItem?.mediaId != seed) return
        val present = (0 until exoPlayer.mediaItemCount)
            .mapTo(mutableSetOf()) { exoPlayer.getMediaItemAt(it).mediaId }
        val restored = stashed.filter { it.mediaId !in present }
        if (restored.isEmpty()) return
        exoPlayer.addMediaItems(restored)
    }

    private fun toggleFavoriteFromNotification(videoId: String) {
        favoriteActionJob?.cancel()
        val previous = LikeState.overrides.value[videoId] ?: LikeStatus.INDIFFERENT
        val target = if (previous == LikeStatus.LIKE) {
            LikeStatus.INDIFFERENT
        } else {
            LikeStatus.LIKE
        }

        LikeState.set(videoId, target)
        refreshCustomLayouts()
        favoriteActionJob = scope.launch {
            YtMusicRepository.rate(videoId, target)
                .onFailure {
                    LikeState.set(videoId, previous)
                    refreshCustomLayouts()
                    TrackLog.w("Ciel", "notification favorite failed: ${it.message}", about = videoId)
                }
        }
    }

    private fun buildPlayer(
        spatial: SpatialAudioProcessor,
        eightD: EightDAudioProcessor,
        reverb: ReverbAudioProcessor,
        equalizer: EqualizerProcessor,
        filter: TransitionFilterProcessor,
        loudness: LoudnessProcessor,
        karaoke: KaraokeProcessor,
        ownsSession: Boolean,
    ): ExoPlayer = ExoPlayer.Builder(this)
        .setRenderersFactory(silenceSkippingRenderers(spatial, eightD, reverb, equalizer, filter, loudness, karaoke))
        .setMediaSourceFactory(requireNotNull(mediaSourceFactory))
        .setLoadControl(farBufferingLoadControl())
        .setAudioAttributes(AUDIO_ATTRIBUTES, ownsSession)
        .setHandleAudioBecomingNoisy(ownsSession)
        .setWakeMode(C.WAKE_MODE_LOCAL)
        .setMaxSeekToPreviousPositionMs(BACK_RESTARTS_AFTER_MS)
        .build()

    private fun adoptPlayer(outgoing: ExoPlayer, incoming: ExoPlayer) {
        setSessionOwner(outgoing, owns = false)
        setSessionOwner(incoming, owns = true)

        outgoing.removeListener(playbackListener)
        outgoing.removeAnalyticsListener(formatListener)
        player = incoming
        spare = outgoing
        val heldFilter = activeFilter
        activeFilter = spareFilter
        spareFilter = heldFilter
        incoming.addListener(playbackListener)
        incoming.addAnalyticsListener(formatListener)
        adoptFormatOf(incoming)

        switchSessionPlayer(incoming, requireNotNull(crossfade))

        onTrackBecameCurrent(
            incoming.currentMediaItem,
            previousEnded = true,
            reason = Player.MEDIA_ITEM_TRANSITION_REASON_AUTO,
            alreadyAudible = true,
        )
        QueueCoordinator.consumePlayedUserQueue(incoming)

        autoplayLoadJob?.cancel()
        autoplayLoadJob = null
        autoplaySeed = null
        loadAutoplayForCurrentTrack()
    }

    private fun setSessionOwner(target: ExoPlayer, owns: Boolean) {
        target.setAudioAttributes(AUDIO_ATTRIBUTES, owns)
        target.setHandleAudioBecomingNoisy(owns)
    }

    private fun updateAudioEffectSession(activePlayer: ExoPlayer) {
        val sessionId = activePlayer.audioSessionId
        val shouldAdvertise = activePlayer.playWhenReady &&
            (activePlayer.playbackState == Player.STATE_BUFFERING ||
                activePlayer.playbackState == Player.STATE_READY) &&
            sessionId != C.AUDIO_SESSION_ID_UNSET && sessionId > 0

        if (!shouldAdvertise) {
            closeAudioEffectSession()
            return
        }
        if (advertisedAudioEffectSessionId == sessionId) return

        closeAudioEffectSession()
        advertisedAudioEffectSessionId = sessionId
        sendBroadcast(
            Intent(AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION).apply {
                putExtra(AudioEffect.EXTRA_AUDIO_SESSION, sessionId)
                putExtra(AudioEffect.EXTRA_PACKAGE_NAME, packageName)
                putExtra(AudioEffect.EXTRA_CONTENT_TYPE, AudioEffect.CONTENT_TYPE_MUSIC)
            },
        )
    }

    private fun closeAudioEffectSession() {
        val sessionId = advertisedAudioEffectSessionId
        if (sessionId == C.AUDIO_SESSION_ID_UNSET) return

        advertisedAudioEffectSessionId = C.AUDIO_SESSION_ID_UNSET
        sendBroadcast(
            Intent(AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION).apply {
                putExtra(AudioEffect.EXTRA_AUDIO_SESSION, sessionId)
                putExtra(AudioEffect.EXTRA_PACKAGE_NAME, packageName)
            },
        )
    }

    private fun sessionActivity(): PendingIntent = PendingIntent.getActivity(
        this,
        0,
        Intent(this, MainActivity::class.java)
            .setAction(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_LAUNCHER)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun registerCurrentPlay() {
        player?.currentMediaItem?.mediaId?.let(PlaybackTracker::onPlaying)
    }

    private fun onTrackBecameCurrent(
        mediaItem: MediaItem?,
        previousEnded: Boolean,
        reason: Int,
        alreadyAudible: Boolean = false,
    ) {
        val exoPlayer = player ?: return
        if (AppSettings.karaokeEnabled.value && karaokeSongId != null && mediaItem?.mediaId != karaokeSongId) {
            AppSettings.karaokeEnabled.value = false
        }
        syncKaraoke()
        syncBoundedContextCursor(exoPlayer, mediaItem)
        if (boundedContextWindow != null && !ListenTogether.state.value.inParty) {
            saveBoundedContextSnapshot(exoPlayer)
        }
        currentAudioInputFormat = null
        NerdStats.onTrackTransition(mediaItem?.mediaId)
        measuredBitrateCache.clear()
        AudioOutputStatus.onTrackTransition()
        mediaItem?.let { AudioCache.notePlayed(it.toSong(), it.localConfiguration?.uri) }
        scheduleForeignCachePurge()
        mediaItem?.mediaId?.let { id ->
            resolveLocalBitrate(id, mediaItem)
        }

        activeTrackIsDolbyAtmos = NerdStats.declaredFormat(mediaItem?.mediaId)?.isDolbyAtmos == true
        applySpatialAudioEnabled()

        setupLoudness(mediaItem?.mediaId)
        scheduleLoudnessRetry(mediaItem?.mediaId)

        val expiredHistory = queueHistoryTrimCount(exoPlayer.currentMediaItemIndex)
        if (expiredHistory > 0 && !isQueueUndoRestoring(exoPlayer)) {
            if (boundedContextWindow != null) {
                exoPlayer.removeMediaItems(0, expiredHistory)
            } else if (exoPlayer.repeatMode == Player.REPEAT_MODE_ALL) {
                exoPlayer.rotateExpiredHistory(expiredHistory)
            } else {
                exoPlayer.removeMediaItems(0, expiredHistory)
            }
        }
        scheduleBoundedContextTopUp()
        val becameCurrent = mediaItem?.mediaId
        if (becameCurrent == null || becameCurrent != retryingMediaId) {
            recoveries.clear()
        }
        retryingMediaId = null

        trackSelectedAt = if (alreadyAudible) null else SystemClock.elapsedRealtime()
        if (alreadyAudible) {
            TrackLog.d(
                "Ciel",
                "TIMING first audio: 0ms, the crossfade covered it",
                about = mediaItem?.mediaId,
            )
            audibleMediaId = mediaItem?.mediaId
            consecutiveErrorSkips = 0
        }
        mediaItem?.mediaId?.let(TrackLog::onTrackStarted)
        mediaItem?.mediaId?.let {
            QualityUpgrade.onPlaybackStarted(
                it,
                mediaItem.localConfiguration?.uri?.let(QualityUpgrade::cacheTag),
            )
        }
        TrackLog.d(
            "Ciel",
            "TIMING track selected: ${mediaItem?.mediaId} (reason=$reason)",
            about = mediaItem?.mediaId,
        )

        PlaybackTracker.onTrackChanged(lastPositionSeconds)
        lastPositionSeconds = 0

        scrobbleManager?.onSongStop()
        neteaseScrobbler.onSongStop()
        ListeningRecorder.onStopped()
        val newSong = mediaItem?.toSong()
        val durationMs = exoPlayer.duration.takeIf { it > 0 }
        if (exoPlayer.isPlaying) {
            scrobbleManager?.onSongStart(newSong, durationMs)
        }
        if (exoPlayer.isPlaying) neteaseScrobbler.onPlayerStateChanged(true, newSong, durationMs)

        val ended = previousEnded
        val prevSong = listenBrainzSong
        val prevStart = listenBrainzStartMs
        if (prevSong != null && ended && prevStart > 0L) {
            submitListenBrainzFinished(prevSong, prevStart, listenBrainzDurationMs)
            if (!resonanceAlreadyCounted(prevStart)) {
                submitResonanceFinished(prevSong, prevStart, listenBrainzDurationMs)
            }
        }
        listenBrainzSong = newSong
        listenBrainzStartMs = if (exoPlayer.isPlaying) System.currentTimeMillis() else 0L
        listenBrainzDurationMs = durationMs
        resonanceThresholdJob?.cancel()
        if (newSong != null && exoPlayer.isPlaying) {
            submitListenBrainzPlayingNow(newSong, 0L, durationMs)
            submitResonancePlayingNow(newSong, 0L, durationMs)
        }

        NerdStats.current.value = null

        if (exoPlayer.isPlaying) pushDiscordPresence(exoPlayer)

        if (ended && SleepTimer.afterTrack.value) {
            pauseActiveForSleep()
            SleepTimer.cancel()
        }
        if (exoPlayer.isPlaying) registerCurrentPlay()
        savePlaybackState(exoPlayer)
        convertVideosAround(exoPlayer)
        prefetchAround(exoPlayer)
        cancelStaleUpgradeJob()
        lookForBetterCopy(exoPlayer)
        publishWidgetState()
        loadLyricsForCurrentTrack()
        if (exoPlayer.isPlaying) startLyricsTicker()
    }

    private var upgradeJob: Job? = null

    private var upgradeFor: String? = null

    private fun cancelStaleUpgradeJob() {
        if (QualityUpgrade.isAuditioning(upgradeFor)) return
        upgradeJob?.cancel()
    }

    private val recoveries = mutableMapOf<String, Int>()

    private var retryingMediaId: String? = null

    private class ManifestSourceRequired : java.io.IOException("Playback requires a manifest source")

    private class PermanentAwareLoadErrorPolicy : DefaultLoadErrorHandlingPolicy() {
        override fun getRetryDelayMsFor(loadErrorInfo: LoadErrorHandlingPolicy.LoadErrorInfo): Long {
            if (loadErrorInfo.exception is ManifestSourceRequired || isPermanent(loadErrorInfo.exception)) {
                return C.TIME_UNSET
            }
            return super.getRetryDelayMsFor(loadErrorInfo)
        }

        private fun isPermanent(error: Throwable?): Boolean {
            var cause = error
            var depth = 0
            while (cause != null && depth++ < CAUSE_DEPTH) {
                if (cause is StreamResolver.PermanentlyUnplayableException) return true
                cause = cause.cause?.takeIf { it !== cause }
            }
            return false
        }

        private companion object {
            const val CAUSE_DEPTH = 8
        }
    }

    private class CountingBandwidthMeter(private val delegate: BandwidthMeter) : BandwidthMeter by delegate {
        val bytes = AtomicLong()

        private val counter = object : TransferListener {
            override fun onTransferInitializing(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean) {
                delegate.transferListener?.onTransferInitializing(source, dataSpec, isNetwork)
            }

            override fun onTransferStart(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean) {
                delegate.transferListener?.onTransferStart(source, dataSpec, isNetwork)
            }

            override fun onBytesTransferred(
                source: DataSource,
                dataSpec: DataSpec,
                isNetwork: Boolean,
                bytesTransferred: Int,
            ) {
                bytes.addAndGet(bytesTransferred.toLong())
                delegate.transferListener?.onBytesTransferred(source, dataSpec, isNetwork, bytesTransferred)
            }

            override fun onTransferEnd(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean) {
                delegate.transferListener?.onTransferEnd(source, dataSpec, isNetwork)
            }
        }

        override fun getTransferListener(): TransferListener = counter
    }

    private fun isNetworkFault(error: PlaybackException): Boolean =
        error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED ||
            error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT ||
            error.errorCode == PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS ||
            AudioCache.isOffline()

    private fun recoverFrom(error: PlaybackException, player: ExoPlayer) {
        val item = player.currentMediaItem ?: return
        val mediaId = item.mediaId
        val uri = item.localConfiguration?.uri
        val position = player.currentPosition.coerceAtLeast(0L)
        if (error.cause is ManifestSourceRequired &&
            replayAsManifest(player, item, uri, position, beforeRead = true)
        ) return
        val attempts = recoveries.getOrDefault(mediaId, 0) + 1
        recoveries[mediaId] = attempts
        TrackLog.w(
            "Ciel",
            "playback failed for $mediaId at ${position}ms (${error.errorCodeName}), attempt $attempts",
            error,
            about = mediaId,
        )
        if (error.errorCode == PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND &&
            restreamMissingLocalFile(player, item, uri, position)
        ) {
            return
        }
        if (error.errorCode == PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED &&
            replayAsManifest(player, item, uri, position)
        ) {
            return
        }
        if (fallbackFailedAlternativeToYouTube(item, uri, position, error)) return
        val verdict = permanentReason(error)
        val givingUp = verdict != null || attempts > MAX_RECOVERIES
        val neverStarted = audibleMediaId != mediaId
        if (verdict != null) {
            TrackLog.w("Ciel", "$mediaId cannot be played: $verdict", about = mediaId)
        } else if (givingUp) {
            TrackLog.w("Ciel", "$mediaId has failed $attempts times; leaving it alone", about = mediaId)
        }
        QualityUpgrade.forget(mediaId)
        val diedOnModuleStream = uri?.let(QualityUpgrade::cacheTag)
            ?.let { it == "hifi" || it.startsWith("hifi-") } == true
        if (diedOnModuleStream) {
            QualityUpgrade.refuseUpgrades(mediaId)
        }
        NerdStats.clearDeclared(mediaId)
        uri?.getQueryParameter("v")
            ?.takeIf { diedOnModuleStream || StreamChoice.isSubstitute(it) }
            ?.let { videoId ->
                StreamChoice.refuseSubstitutes(videoId)
                TrackLog.w(
                    "Ciel",
                    "$videoId broke on a substituted stream; YouTube serves it for now",
                    about = mediaId,
                )
                QualityUpgrade.refuseUpgrades(videoId)
            }
        uri?.getQueryParameter("v")?.let(StreamChoice::forget)
        val networkFault = isNetworkFault(error)
        scope.launch(TrackLog.about(mediaId)) {
            delay(RECOVERY_DELAY_MS)
            uri?.let { withContext(Dispatchers.IO) { AudioCache.discard(it, keepComplete = networkFault) } }
            if (givingUp) {
                skipReason(verdict, error, neverStarted, attempts)?.let { reason ->
                    withContext(Dispatchers.Main) { skipPastUnplayable(mediaId, reason) }
                }
                return@launch
            }
            withContext(Dispatchers.Main) {
                val player = this@PlaybackService.player ?: return@withContext
                if (player.currentMediaItem?.mediaId != mediaId) return@withContext
                TrackLog.d("Ciel", "retrying $mediaId from ${position}ms")
                retryingMediaId = mediaId
                player.seekTo(player.currentMediaItemIndex, position)
                player.prepare()
            }
        }
    }

    private fun fallbackFailedAlternativeToYouTube(
        item: MediaItem,
        uri: Uri?,
        position: Long,
        error: PlaybackException,
    ): Boolean {
        val playbackUri = uri ?: return false
        if (playbackUri.authority == "source") return false
        val videoId = playbackUri.getQueryParameter("v")
        val substituted = videoId?.let(StreamChoice::isSubstitute) == true
        if (!PlaybackFallback.isAlternative(playbackUri.toString(), substituted)) return false
        return replaceWithYouTube(
            item = item,
            playbackUri = playbackUri,
            position = position,
            keepComplete = isNetworkFault(error),
            why = "failed on a higher-quality source",
        )
    }

    private fun replaceWithYouTube(
        item: MediaItem,
        playbackUri: Uri,
        position: Long,
        keepComplete: Boolean,
        why: String,
    ): Boolean {
        val videoId = playbackUri.getQueryParameter("v")
        val fallback = item.toYouTubeFallbackMediaItem() ?: return false
        val mediaId = item.mediaId

        QualityUpgrade.forget(mediaId)
        QualityUpgrade.refuseUpgrades(mediaId)
        videoId?.let {
            StreamChoice.refuseSubstitutes(it)
            StreamChoice.forget(it)
        }
        NerdStats.clearDeclared(mediaId)
        recoveries.remove(mediaId)
        TrackLog.w(
            "Ciel",
            "$mediaId $why; falling back to YouTube audio",
            about = mediaId,
        )

        scope.launch(TrackLog.about(mediaId)) {
            delay(RECOVERY_DELAY_MS)
            withContext(Dispatchers.IO) { AudioCache.discard(playbackUri, keepComplete = keepComplete) }
            withContext(Dispatchers.Main) {
                val live = this@PlaybackService.player ?: return@withContext
                if (live.currentMediaItem?.mediaId != mediaId) return@withContext
                swappingMediaId = mediaId
                live.replaceMediaItem(live.currentMediaItemIndex, fallback)
                live.seekTo(live.currentMediaItemIndex, position)
                live.prepare()
            }
        }
        return true
    }

    private fun restreamMissingLocalFile(
        player: ExoPlayer,
        item: MediaItem,
        uri: Uri?,
        position: Long,
    ): Boolean {
        val scheme = uri?.scheme
        if (scheme != "file" && scheme != "content") return false
        val mediaId = item.mediaId

        Downloads.forgetMissing(mediaId)
        val restreamed = item.toSong().copy(localUri = null, localPath = null).toMediaItem()
        if (restreamed.localConfiguration?.uri == uri) {
            TrackLog.w(
                "Ciel",
                "$mediaId is a local file that is gone and has no stream behind it",
                about = mediaId,
            )
            return false
        }

        TrackLog.w(
            "Ciel",
            "$mediaId was downloaded but $uri is gone; streaming it instead",
            about = mediaId,
        )
        recoveries.remove(mediaId)
        player.replaceMediaItem(player.currentMediaItemIndex, restreamed)
        player.seekTo(player.currentMediaItemIndex, position)
        player.prepare()
        return true
    }

    private fun replayAsManifest(
        player: ExoPlayer,
        item: MediaItem,
        uri: Uri?,
        position: Long,
        beforeRead: Boolean = false,
    ): Boolean {
        val mediaId = item.mediaId
        if (item.localConfiguration?.mimeType != null) return false
        val mime = StreamContainer.manifestServing(mediaId) ?: return false
        val playbackUri = uri ?: return false
        val reopenedUri = StreamContainer.markedForManifestReopen(playbackUri.toString(), mime)
        if (reopenedUri == playbackUri.toString()) return false

        if (beforeRead) {
            TrackLog.d("Ciel", "opening $mediaId as $mime before reading media", about = mediaId)
        } else {
            TrackLog.w(
                "Ciel",
                "$mediaId was served a manifest through a progressive source; reopening it as $mime",
                about = mediaId,
            )
        }
        recoveries.remove(mediaId)
        val declared = item.buildUpon()
            .setUri(reopenedUri)
            .setMimeType(mime)
            .build()
        scope.launch(TrackLog.about(mediaId)) {
            withContext(Dispatchers.IO) { AudioCache.discard(playbackUri) }
            withContext(Dispatchers.Main) {
                val live = this@PlaybackService.player ?: return@withContext
                if (live.currentMediaItem?.mediaId != mediaId) return@withContext
                live.replaceMediaItem(live.currentMediaItemIndex, declared)
                live.seekTo(live.currentMediaItemIndex, position)
                live.prepare()
            }
        }
        return true
    }

    private fun skipReason(
        verdict: String?,
        error: PlaybackException,
        neverStarted: Boolean,
        attempts: Int,
    ): String? {
        if (verdict != null) return verdict
        if (!neverStarted) return null
        if (consecutiveErrorSkips >= MAX_CONSECUTIVE_SKIPS) {
            TrackLog.w(
                "Ciel",
                "$MAX_CONSECUTIVE_SKIPS tracks in a row failed to start; " +
                    "this is the queue or the connection, not the track — stopping here",
            )
            return null
        }
        consecutiveErrorSkips++
        return "failed to start after $attempts attempts (${error.errorCodeName})"
    }

    private fun skipPastUnplayable(mediaId: String, reason: String) {
        val exoPlayer = player ?: return
        if (exoPlayer.currentMediaItem?.mediaId != mediaId) return
        if (!exoPlayer.hasNextMediaItem()) {
            TrackLog.w("Ciel", "$reason — and nothing after it in the queue", about = mediaId)
            return
        }
        TrackLog.w("Ciel", "$reason — skipping to the next track", about = mediaId)
        exoPlayer.seekToNextMediaItem()
        exoPlayer.prepare()
    }

    private fun permanentReason(error: Throwable?): String? {
        var cause = error
        var depth = 0
        while (cause != null && depth++ < PERMANENT_CAUSE_DEPTH) {
            if (cause is StreamResolver.PermanentlyUnplayableException) {
                return cause.message ?: "This track cannot be played"
            }
            cause = cause.cause?.takeIf { it !== cause }
        }
        return null
    }

    private var swappingMediaId: String? = null

    private var swapCutAt: Long? = null

    private var audioFormatFor: String? = null

    private fun lookForBetterCopy(player: ExoPlayer) {
        val item = player.currentMediaItem ?: return
        val mediaId = item.mediaId
        val uri = item.localConfiguration?.uri
        val alreadyPending = QualityUpgrade.isPending(mediaId)
        val shelved = QualityUpgrade.shelvedFor(mediaId)
        if (shelved == null && !alreadyPending && !QualityUpgrade.couldStillUpgrade(mediaId, uri)) return
        if (upgradeJob?.isActive == true) {
            if (upgradeFor == mediaId) return
            cancelStaleUpgradeJob()
        }
        upgradeFor = mediaId
        if (alreadyPending) {
            TrackLog.d("Ciel", "looking again for a better copy of $mediaId", about = mediaId)
        }
        upgradeJob = scope.launch(TrackLog.about(mediaId)) {
            if (shelved != null) {
                TrackLog.d("Ciel", "re-offering the upgrade already proved for $mediaId")
                NerdStats.onLosslessRaceStart(mediaId)
                try {
                    swapIn(mediaId, shelved)
                } finally {
                    NerdStats.onLosslessRaceEnd(mediaId)
                }
                return@launch
            }
            val playingSeconds = withTimeoutOrNull(DURATION_SETTLE_MS) {
                while (true) {
                    val ms = withContext(Dispatchers.Main) {
                        this@PlaybackService.player
                            ?.takeIf { it.currentMediaItem?.mediaId == mediaId }
                            ?.duration
                            ?: 0L
                    }
                    if (ms > 0) return@withTimeoutOrNull ((ms + 500) / 1000).toInt()
                    delay(UPGRADE_PROVE_STEP_MS)
                }
                @Suppress("UNREACHABLE_CODE") null
            }
            if (!QualityUpgrade.isPending(mediaId) &&
                (uri == null || !adoptCachedTrack(mediaId, uri, playingSeconds))
            ) {
                return@launch
            }
            val better = withContext(Dispatchers.IO) {
                QualityUpgrade.lookAgain(mediaId, playingSeconds)
            } ?: return@launch
            try {
                swapIn(mediaId, better)
            } finally {
                NerdStats.onLosslessRaceEnd(mediaId)
            }
        }
    }

    private fun upgradeQualityNow() {
        val player = player ?: return
        val mediaId = player.currentMediaItem?.mediaId ?: return
        if (mediaId in NerdStats.racingLossless.value ||
            (upgradeJob?.isActive == true && upgradeFor == mediaId)
        ) {
            TrackLog.d("Ciel", "manual upgrade ignored for $mediaId: upgrade already running", about = mediaId)
            return
        }
        val remaining = manualUpgradeThrottle.tryAcquire(SystemClock.elapsedRealtime())
        if (remaining > 0) {
            TrackLog.d(
                "Ciel",
                "manual upgrade ignored for $mediaId: ${remaining}ms cooldown remaining",
                about = mediaId,
            )
            return
        }
        OriginalVersion.unpin(mediaId)
        SourceRegistry.clearCompletedAddonTrackCalls()
        QualityUpgrade.askByHand(mediaId)
        TrackLog.d("Ciel", "upgrade asked for by hand for $mediaId", about = mediaId)
        lookForBetterCopy(player)
    }

    private suspend fun adoptCachedTrack(mediaId: String, uri: Uri, durationSec: Int?): Boolean {
        val format = withContext(Dispatchers.Main) {
            player
                ?.takeIf { it.currentMediaItem?.mediaId == mediaId && audioFormatFor == mediaId }
                ?.audioFormat
        } ?: return false
        val mime = format.sampleMimeType ?: return false
        val videoId = uri.getQueryParameter("v") ?: return false
        val downloaded = app.ciel.haze.download.Downloads.savedUri(this, videoId) != null
        if (downloaded) return false
        val target = SourceResolver.targetIn(uri)
        val expectedSec = target.durationSec
        if (TrackMatcher.isSevereMismatch(expectedSec, durationSec)) {
            TrackLog.w(
                "Ciel",
                "cached rendition duration mismatch: playing ${durationSec}s vs catalogue ${expectedSec}s for $videoId; discarding cache rendition",
                about = mediaId,
            )
            withContext(Dispatchers.IO) { AudioCache.discardRendition(uri) }
        }
        return QualityUpgrade.adoptUnresolved(
            mediaId = mediaId,
            uri = uri,
            target = target,
            playingMime = mime,
            playing = withContext(Dispatchers.IO) { cachedFloor(uri, format, durationSec) },
        )
    }

    private fun cachedFloor(uri: Uri, format: Format, durationSec: Int?): StreamFormat? {
        format.bitrate.takeIf { it != Format.NO_VALUE && it > 0 }?.let {
            return StreamFormat(kbps = it / 1000)
        }
        val seconds = durationSec?.takeIf { it > 0 } ?: return null
        val bytes = AudioCache.contentLengthOf(uri).takeIf { it > 0 } ?: return null
        return StreamFormat(kbps = (bytes * 8 / seconds / 1000).toInt())
    }

    private class SwapPoint(
        val item: MediaItem,
        val uri: String,
        val position: Long,
        val duration: Long,
    )

    private suspend fun swapIn(mediaId: String, stream: SourceStream) {
        if (!SourceRegistry.permitsForPlayback(stream.sourceConfigId)) {
            TrackLog.d("Ciel", "upgrade dropped: the quality ceiling no longer allows its source", about = mediaId)
            return
        }
        val at = withContext(Dispatchers.Main) { swapPointFor(mediaId) } ?: return
        if (at.duration > 0 && at.duration - at.position < UPGRADE_MIN_REMAINING_MS) {
            TrackLog.d("Ciel", "upgrade abandoned: only ${at.duration - at.position}ms of the track left")
            return
        }

        val upgradedUri = QualityUpgrade.upgradedUri(at.uri)
        val alreadyFilled = QualityUpgrade.forcedStream(Uri.parse(upgradedUri))?.url == stream.url
        QualityUpgrade.force(mediaId, stream)
        val warmedThrough = auditionUpgrade(mediaId, at, upgradedUri, stream, alreadyFilled)
            ?.takeIf { SourceRegistry.permitsForPlayback(stream.sourceConfigId) }
        if (warmedThrough == null) {
            QualityUpgrade.forget(mediaId)
            withContext(Dispatchers.IO) { AudioCache.discardRendition(Uri.parse(upgradedUri)) }
            return
        }

        var waitedForCrossfade = 0L
        while (withContext(Dispatchers.Main) { crossfade?.isTransitioning() } == true &&
            waitedForCrossfade < UPGRADE_CROSSFADE_WAIT_TIMEOUT_MS
        ) {
            delay(UPGRADE_CROSSFADE_POLL_MS)
            waitedForCrossfade += UPGRADE_CROSSFADE_POLL_MS
        }

        withContext(Dispatchers.Main) { crossfade?.msSinceTransition() }?.let { since ->
            if (since < UPGRADE_AFTER_CROSSFADE_MS) {
                val settle = UPGRADE_AFTER_CROSSFADE_MS - since
                TrackLog.d("Ciel", "upgrade for $mediaId holding ${settle}ms; a transition just ended")
                delay(settle)
            }
        }

        withContext(Dispatchers.Main) {
            val now = swapPointFor(mediaId)
            if (crossfade?.isTransitioning() == true) {
                QualityUpgrade.shelve(mediaId, stream)
                TrackLog.d("Ciel", "upgrade for $mediaId shelved: a crossfade was still running")
                return@withContext
            }
            if (now == null) {
                QualityUpgrade.shelve(mediaId, stream)
                TrackLog.d("Ciel", "upgrade for $mediaId proved but the queue moved on; shelved")
                return@withContext
            }
            val player = player ?: return@withContext
            if (now.duration > 0 && now.duration - now.position < UPGRADE_MIN_REMAINING_MS) {
                TrackLog.d("Ciel", "upgrade abandoned: only ${now.duration - now.position}ms of the track left")
                QualityUpgrade.forget(mediaId)
                return@withContext
            }
            if (QualityUpgrade.forcedStream(Uri.parse(upgradedUri)) == null) {
                TrackLog.d("Ciel", "upgrade abandoned: its stream was dropped while it was being proved")
                return@withContext
            }
            if (now.position > warmedThrough) {
                TrackLog.d(
                    "Ciel",
                    "upgrade landing at ${now.position}ms, past the ${warmedThrough}ms warmed for it",
                )
            }

            val previousFormat = NerdStats.declaredFormat(mediaId)
            swappingMediaId = mediaId
            swapCutAt = SystemClock.elapsedRealtime()
            val upgradedMetadata = now.item.mediaMetadata.buildUpon()
                .setExtras(Bundle(now.item.mediaMetadata.extras ?: Bundle()).apply {
                    putBoolean(EXTRA_QUALITY_UPGRADED, true)
                })
                .build()
            player.replaceMediaItem(
                player.currentMediaItemIndex,
                now.item.buildUpon()
                    .setUri(upgradedUri)
                    .setMediaMetadata(upgradedMetadata)
                    .withResolvedStreamType(stream.url)
                    .build(),
            )
            val upgradedSourceName = stream.sourceConfigId?.let { SourceRegistry.config(it)?.displayName }
                ?: "Upgrade"
            NerdStats.onSourceStream(mediaId, stream.format, upgradedSourceName)
            NerdStats.recordSource(mediaId, upgradedSourceName)
            player.seekTo(player.currentMediaItemIndex, now.position)
            player.prepare()
            QualityUpgrade.unshelve(mediaId)
            TrackLog.d("Ciel", "upgraded to ${stream.format.summary} at ${now.position}ms ($upgradedSourceName)")
            watchUpgrade(mediaId, now.uri, now.position, now.duration, previousFormat)
            if (QualityUpgrade.continueAfterLossySwap(mediaId)) {
                val firstPass = upgradeJob
                scope.launch {
                    firstPass?.join()
                    lookForBetterCopy(player)
                }
            }
            if (!ListenTogether.state.value.inParty) {
                launch(Dispatchers.IO) {
                    AudioCache.warmRange(Uri.parse(upgradedUri), 0, ANALYSIS_HEAD_BYTES)
                }
            }
        }
    }

    private fun swapPointFor(mediaId: String): SwapPoint? {
        val player = player ?: return null
        val item = player.currentMediaItem ?: return null
        if (item.mediaId != mediaId) return null
        val uri = item.localConfiguration?.uri?.toString() ?: return null
        if (uri.contains("${QualityUpgrade.MARKER}=hifi-")) return null
        if (OriginalVersion.isPinned(mediaId)) {
            TrackLog.d("Ciel", "no swap for $mediaId: it is held on the original", about = mediaId)
            return null
        }
        return SwapPoint(item, uri, player.currentPosition, player.duration)
    }

    private suspend fun auditionUpgrade(
        mediaId: String,
        at: SwapPoint,
        upgradedUri: String,
        stream: SourceStream,
        renditionAlreadyFilled: Boolean,
    ): Long? {
        QualityUpgrade.beginAudition(mediaId)
        val startedAt = SystemClock.elapsedRealtime()
        val meter = CountingBandwidthMeter(DefaultBandwidthMeter.getSingletonInstance(this))
        withContext(Dispatchers.IO) {
            if (!renditionAlreadyFilled) AudioCache.discardRendition(Uri.parse(upgradedUri))
            AudioCache.warmRange(Uri.parse(upgradedUri), 0, UPGRADE_HEADER_BYTES)
        }
        val audition = withContext(Dispatchers.Main) {
            buildAuditionPlayer(meter).apply {
                setMediaItem(
                    at.item.buildUpon()
                        .setUri(upgradedUri)
                        .withResolvedStreamType(stream.url)
                        .build(),
                )
                seekTo(at.position)
                prepare()
            }
        }
        val warmedThrough: Long?
        try {
            warmedThrough = withTimeoutOrNull(UPGRADE_AUDITION_MS) {
                while (true) {
                    val verdict = withContext(Dispatchers.Main) {
                        auditionVerdict(audition, at.duration, stream, meter.bytes.get())
                    }
                    when (verdict) {
                        is Audition.Ready -> return@withTimeoutOrNull verdict.bufferedTo
                        is Audition.Rejected -> {
                            TrackLog.w("Ciel", "upgrade dropped before it was heard: ${verdict.why}")
                            return@withTimeoutOrNull null
                        }
                        Audition.Waiting -> delay(UPGRADE_PROVE_STEP_MS)
                    }
                }
                @Suppress("UNREACHABLE_CODE") null
            }
        } finally {
            withContext(NonCancellable + Dispatchers.Main) { audition.release() }
            QualityUpgrade.endAudition(mediaId)
        }
        val took = SystemClock.elapsedRealtime() - startedAt
        if (warmedThrough == null) {
            TrackLog.d("Ciel", "upgrade for $mediaId never proved itself in ${took}ms")
            return null
        }
        TrackLog.d(
            "Ciel",
            "upgrade to ${stream.format.summary} proved in ${took}ms, buffered through ${warmedThrough}ms",
        )
        delay(AUDITION_RELEASE_MS)
        TrackLog.d("Ciel", AudioCache.cachedSummary(Uri.parse(upgradedUri)))
        return warmedThrough
    }

    private fun MediaItem.Builder.withResolvedStreamType(streamUrl: String): MediaItem.Builder =
        StreamContainer.manifestMimeOf(streamUrl)?.let(::setMimeType) ?: this

    private sealed interface Audition {
        data object Waiting : Audition

        class Ready(val bufferedTo: Long) : Audition

        class Rejected(val why: String) : Audition
    }

    private val upgradeLengthSlackMs: Long
        get() = AppSettings.upgradeLengthSlackSeconds.value * 1_000L

    private fun auditionVerdict(
        audition: ExoPlayer,
        previousDuration: Long,
        stream: SourceStream,
        bytesLoaded: Long,
    ): Audition {
        audition.playerError?.let {
            return Audition.Rejected("${it.errorCodeName} opening ${stream.format.summary}")
        }
        if (audition.playbackState == Player.STATE_ENDED) {
            return Audition.Rejected("replacement ended immediately")
        }
        if (audition.playbackState != Player.STATE_READY) return Audition.Waiting
        val length = audition.duration
        if (length <= 0) return Audition.Waiting
        if (previousDuration > 0 && abs(length - previousDuration) > upgradeLengthSlackMs) {
            return Audition.Rejected("replacement is ${length}ms against ${previousDuration}ms")
        }
        val mime = audition.audioFormat?.sampleMimeType
        if (mime != null && stream.format.isLossless == true && !NerdStats.isLosslessMime(mime)) {
            return Audition.Rejected("promised ${stream.format.summary}, decoder was handed $mime")
        }
        val buffered = audition.bufferedPosition
        val wantedThrough = (player?.currentPosition ?: 0L) + UPGRADE_PREBUFFER_MS
        if (buffered >= wantedThrough || audition.bufferedPercentage >= 100) {
            if (bytesLoaded < MIN_PROVEN_LOAD_BYTES) return Audition.Waiting
            return Audition.Ready(buffered)
        }
        return Audition.Waiting
    }

    private fun buildAuditionPlayer(meter: BandwidthMeter): ExoPlayer = ExoPlayer.Builder(this)
        .setRenderersFactory(FfmpegFallbackRenderersFactory(this))
        .setMediaSourceFactory(requireNotNull(mediaSourceFactory))
        .setBandwidthMeter(meter)
        .setLoadControl(
            DefaultLoadControl.Builder()
                .setBufferDurationsMs(
                    AUDITION_BUFFER_MS,
                    AUDITION_BUFFER_MS,
                    START_PLAYBACK_MS,
                    START_PLAYBACK_MS,
                )
                .setTargetBufferBytes(AUDITION_BUFFER_BYTES)
                .build(),
        )
        .build()
        .apply {
            playWhenReady = false
            volume = 0f
        }

    private fun watchUpgrade(
        mediaId: String,
        previousUri: String,
        position: Long,
        previousDuration: Long,
        previousFormat: StreamFormat?,
    ) {
        if (previousDuration <= 0) return
        scope.launch(TrackLog.about(mediaId)) {
            val agreed = withTimeoutOrNull(UPGRADE_PROVE_MS) {
                while (true) {
                    val current = player?.takeIf { it.currentMediaItem?.mediaId == mediaId }
                        ?: return@withTimeoutOrNull false
                    val now = current.duration
                    if (now > 0) return@withTimeoutOrNull abs(now - previousDuration) <= upgradeLengthSlackMs
                    if (current.playbackState == Player.STATE_ENDED) return@withTimeoutOrNull false
                    delay(UPGRADE_PROVE_STEP_MS)
                }
                @Suppress("UNREACHABLE_CODE") false
            }
            if (agreed == true) return@launch
            val player = player ?: return@launch
            val item = player.currentMediaItem ?: return@launch
            if (item.mediaId != mediaId) return@launch
            TrackLog.w(
                "Ciel",
                "upgrade reverted: replacement reports ${player.duration}ms against " +
                    "${previousDuration}ms (state=${player.playbackState}, " +
                    "buffered=${player.bufferedPosition}ms)",
            )
            QualityUpgrade.forget(mediaId)
            if (previousFormat != null) {
                val prevSource = StreamChoice.of(mediaId)?.sourceConfigId?.let { SourceRegistry.config(it)?.displayName }
                    ?: if (StreamChoice.isSubstitute(mediaId)) "Module" else "YouTube"
                NerdStats.onSourceStream(mediaId, previousFormat, prevSource)
            } else {
                NerdStats.clearDeclared(mediaId)
            }
            swappingMediaId = mediaId
            val abandoned = item.localConfiguration?.uri
            player.replaceMediaItem(
                player.currentMediaItemIndex,
                item.buildUpon()
                    .setUri(previousUri)
                    .setMimeType(null)
                    .build(),
            )
            player.seekTo(player.currentMediaItemIndex, position)
            player.prepare()
            abandoned?.let {
                launch(Dispatchers.IO) {
                    delay(RECOVERY_DELAY_MS)
                    AudioCache.discardRendition(it)
                }
            }
        }
    }

    private sealed interface Resolved {
        data class Module(val stream: SourceStream) : Resolved
        data class YouTube(val url: String) : Resolved
    }

    private suspend fun resolveWithModulePriority(
        videoId: String,
        target: TrackMatcher.Target,
    ): Resolved {
        if (StreamChoice.substitutesRefused(videoId)) {
            return Resolved.YouTube(StreamResolver.resolve(videoId))
        }
        if (DirectSourceGate.isActive()) return resolveDirect(videoId, target)
        NerdStats.onLosslessRaceStart(videoId)
        val lookup = scope.async(Dispatchers.IO + TrackLog.about(videoId)) {
            withTimeoutOrNull(SUBSTITUTE_TIMEOUT_MS) { SourceResolver.substituteForYouTube(target) }
        }
        val fallback = scope.async(Dispatchers.IO + TrackLog.about(videoId)) {
            runCatching { StreamResolver.resolve(videoId) }
        }

        val quick: SourceStream? = select {
            lookup.onAwait { it }
            fallback.onAwait { resolved -> if (resolved.isSuccess) null else lookup.await() }
        }

        if (quick != null && StreamContainer.isManifest(quick.url)) {
            val url = runCatching { fallback.await().getOrThrow() }.getOrNull()
            if (url != null) {
                TrackLog.d(
                    "Ciel",
                    "'${target.title}' was offered ${quick.format.summary} as a manifest; " +
                        "starting on YouTube and swapping to it under the music",
                    about = videoId,
                )
                val handed = QualityUpgrade.settledForLess(
                    mediaId = videoId,
                    target = target,
                    inFlight = CompletableDeferred(quick),
                    playing = NerdStats.pickedBitrateKbps(videoId)?.let { StreamFormat(kbps = it) },
                )
                if (!handed) NerdStats.onLosslessRaceEnd(videoId)
                return Resolved.YouTube(url)
            }
            TrackLog.w(
                "Ciel",
                "'${target.title}' has only a manifest and YouTube cannot serve it; " +
                    "letting it fail once to declare its type",
                about = videoId,
            )
            NerdStats.onLosslessRaceEnd(videoId)
            return Resolved.Module(quick)
        }

        if (quick != null) {
            fallback.cancel()
            if (!quick.belowRequest) {
                NerdStats.onLosslessRaceEnd(videoId)
                return Resolved.Module(quick)
            }
            val settled = QualityUpgrade.settledForLess(
                mediaId = videoId,
                target = target,
                playing = quick.format,
                servedBy = quick.sourceConfigId,
            )
            if (!settled) NerdStats.onLosslessRaceEnd(videoId)
            return Resolved.Module(quick)
        }

        val url = fallback.await().getOrThrow()
        val pending = QualityUpgrade.settledForLess(
            mediaId = videoId,
            target = target,
            inFlight = lookup.takeIf { lookup.isActive },
            playing = NerdStats.pickedBitrateKbps(videoId)?.let { StreamFormat(kbps = it) },
        )
        if (!pending) NerdStats.onLosslessRaceEnd(videoId)
        return Resolved.YouTube(url)
    }

    private suspend fun resolveDirect(videoId: String, target: TrackMatcher.Target): Resolved {
        val direct = runCatching { DirectSourceGate.lookup(videoId, target) }
            .onFailure { if (it is CancellationException) throw it }
            .getOrNull()
        if (direct != null) return Resolved.Module(direct)
        val running = DirectSourceGate.stillLooking(videoId)
        TrackLog.d(
            "Ciel",
            if (running != null) {
                "no addon answered for '${target.title}' within " +
                    "${DirectSourceGate.LOOKUP_TIMEOUT_MS / 1000}s; starting it on YouTube and still looking"
            } else {
                "no addon served '${target.title}' directly; playing it from YouTube"
            },
            about = videoId,
        )
        val url = try {
            StreamResolver.resolve(videoId)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            return Resolved.Module(running?.await() ?: throw e)
        }
        DirectSourceGate.startedOnYouTube(videoId, target)
        return Resolved.YouTube(url)
    }

    private class Measured(
        val sampleRateHz: Int?,
        val channels: Int?,
        val bitDepth: Int?,
    ) {
        val pcmBitrateKbps: Int?
            get() {
                val depth = bitDepth ?: return null
                val rate = sampleRateHz ?: return null
                val ch = channels ?: return null
                return (depth.toLong() * rate * ch / 1000).toInt().takeIf { it > 0 }
            }
    }

    private fun Format.measure(): Measured {
        val streamInfo = flacStreamInfo()
        val rendererDepth = if (pcmEncoding == C.ENCODING_PCM_FLOAT) null else bitDepthOf(pcmEncoding)
        return Measured(
            sampleRateHz = sampleRate.takeIf { it > 0 } ?: streamInfo?.sampleRateHz,
            channels = channelCount.takeIf { it > 0 } ?: streamInfo?.channels,
            bitDepth = rendererDepth ?: streamInfo?.bitDepth,
        )
    }

    private class FlacStreamInfo(val sampleRateHz: Int, val channels: Int, val bitDepth: Int)

    private fun Format.flacStreamInfo(): FlacStreamInfo? {
        if (sampleMimeType != MimeTypes.AUDIO_FLAC) return null
        val data = initializationData.firstOrNull() ?: return null
        fun byteAt(i: Int) = data[i].toInt() and 0xFF
        fun headerAt(i: Int) = data.size > i + 3 &&
            (byteAt(i) and 0x7F) == 0 &&
            byteAt(i + 1) == 0 && byteAt(i + 2) == 0 && byteAt(i + 3) == STREAM_INFO_BYTES
        val body = when {
            data.size >= 4 && String(data, 0, 4, Charsets.US_ASCII) == "fLaC" ->
                if (headerAt(4)) 8 else 4
            headerAt(0) -> 4
            else -> 0
        }
        if (data.size < body + STREAM_INFO_BYTES) return null
        fun at(i: Int) = byteAt(body + i)
        val sampleRate = (at(10) shl 12) or (at(11) shl 4) or (at(12) shr 4)
        val channels = ((at(12) shr 1) and 0x07) + 1
        val bitDepth = (((at(12) and 0x01) shl 4) or (at(13) shr 4)) + 1
        return FlacStreamInfo(sampleRate, channels, bitDepth).takeIf { sampleRate > 0 }
    }

    private fun isLocalPlayback(mediaId: String, mediaItem: MediaItem?): Boolean {
        if (mediaId.startsWith("content://") || mediaId.startsWith("file://") || mediaId.startsWith("/")) {
            return true
        }
        val uri = mediaItem?.localConfiguration?.uri
        if (uri != null && (uri.scheme == "file" || uri.scheme == "content")) {
            return true
        }
        val requestUri = mediaItem?.requestMetadata?.mediaUri
        if (requestUri != null && (requestUri.scheme == "file" || requestUri.scheme == "content")) {
            return true
        }
        val extras = mediaItem?.mediaMetadata?.extras
        val localUri = extras?.getString(EXTRA_LOCAL_URI)
        if (!localUri.isNullOrBlank() && (localUri.startsWith("content://") || localUri.startsWith("file://"))) {
            return true
        }
        val localPath = extras?.getString(EXTRA_LOCAL_PATH)
        if (!localPath.isNullOrBlank()) {
            return true
        }
        if (Downloads.verifiedSavedUri(mediaId) != null) {
            return true
        }
        return false
    }

    private fun currentSourceName(mediaId: String?, mediaItem: MediaItem?): String? {
        val id = mediaId ?: return null
        if (isLocalPlayback(id, mediaItem)) {
            return "Local Storage"
        }

        val uri = mediaItem?.localConfiguration?.uri
        if (uri != null) {
            QualityUpgrade.forcedStream(uri)?.let { upgraded ->
                val name = upgraded.sourceConfigId?.let { SourceRegistry.config(it)?.displayName }
                if (!name.isNullOrBlank()) return name
            }
        }

        val exactRecorded = NerdStats.exactSourceFor(id)
        if (!exactRecorded.isNullOrBlank()) return exactRecorded

        val sourceTrack = SourceRegistry.parseTrackKey(id)
        if (sourceTrack != null) {
            val config = SourceRegistry.config(sourceTrack.first)
            if (config != null) return config.displayName
            return "Unknown"
        }

        StreamChoice.of(id)?.let { serving ->
            val name = serving.sourceConfigId?.let { SourceRegistry.config(it)?.displayName }
                ?: if (StreamChoice.isSubstitute(id)) "Module" else null
            if (!name.isNullOrBlank()) return name
        }

        if (uri?.authority == "source") {
            val configId = uri.getQueryParameter("s")
            val name = configId?.let { SourceRegistry.config(it)?.displayName }
            if (!name.isNullOrBlank()) return name
            return "Unknown"
        }

        val recorded = NerdStats.sourceFor(id)
        if (!recorded.isNullOrBlank()) return recorded

        if (id.length == 11 || uri?.getQueryParameter("v") != null) {
            return "YouTube"
        }

        return "Unknown"
    }

    private fun resolveLocalUri(mediaId: String, mediaItem: MediaItem?): Uri? {
        val directUriStr = when {
            mediaId.startsWith("content://") || mediaId.startsWith("file://") -> mediaId
            mediaId.startsWith("/") -> "file://$mediaId"
            else -> null
        }
        if (directUriStr != null) return Uri.parse(directUriStr)

        val localConfigUri = mediaItem?.localConfiguration?.uri
        if (localConfigUri != null && (localConfigUri.scheme == "file" || localConfigUri.scheme == "content")) {
            return localConfigUri
        }

        val requestUri = mediaItem?.requestMetadata?.mediaUri
        if (requestUri != null && (requestUri.scheme == "file" || requestUri.scheme == "content")) {
            return requestUri
        }

        val extras = mediaItem?.mediaMetadata?.extras
        val localUriStr = extras?.getString(EXTRA_LOCAL_URI)
        if (!localUriStr.isNullOrBlank()) {
            return Uri.parse(localUriStr)
        }

        val localPath = extras?.getString(EXTRA_LOCAL_PATH)
        if (!localPath.isNullOrBlank()) {
            return Uri.fromFile(java.io.File(localPath))
        }

        val downloadedUri = Downloads.verifiedSavedUri(mediaId)
        if (downloadedUri != null) {
            return Uri.parse(downloadedUri)
        }

        return null
    }

    private fun resolveLocalBitrate(mediaId: String, mediaItem: MediaItem?) {
        if (!isLocalPlayback(mediaId, mediaItem)) return
        if (localBitrateCache.containsKey(mediaId)) return

        val uri = resolveLocalUri(mediaId, mediaItem) ?: return
        scope.launch(Dispatchers.IO) {
            val kbps = runCatching {
                val retriever = MediaMetadataRetriever()
                var bps: Long? = null
                var durMs: Long? = null
                try {
                    retriever.setDataSource(this@PlaybackService, uri)
                    bps = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)?.toLongOrNull()
                    durMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
                } finally {
                    retriever.release()
                }

                if (bps != null && bps > 0) {
                    ((bps + 500L) / 1000L).toInt()
                } else if (durMs != null && durMs > 0) {
                    val sizeBytes = when (uri.scheme) {
                        "file" -> uri.path?.let { java.io.File(it).length() }
                        "content" -> contentResolver.openFileDescriptor(uri, "r")?.use { it.statSize }
                        else -> null
                    }
                    if (sizeBytes != null && sizeBytes > 0) {
                        ((sizeBytes * 8000L) / durMs / 1000L).toInt().takeIf { it > 0 }
                    } else null
                } else null
            }.getOrNull()

            if (kbps != null && kbps > 0) {
                localBitrateCache[mediaId] = kbps
                withContext(Dispatchers.Main) {
                    if (player?.currentMediaItem?.mediaId == mediaId) {
                        publishNerdStats()
                    }
                }
            }
        }
    }

    private fun publishNerdStats() {
        val player = player ?: return
        val format = player.audioFormat
        val mediaId = player.currentMediaItem?.mediaId
        val generation = NerdStats.currentGeneration
        val measured = format?.measure()
        val dsd = format?.codecs?.takeIf { it.startsWith("dsd") }
        val dsdRateHz = dsd?.removePrefix("dsd")?.toIntOrNull()?.times(44_100)
        val isLossless = dsd != null || NerdStats.isLosslessMime(format?.sampleMimeType)
        val isRawPcm = NerdStats.isRawPcm(format?.sampleMimeType)
        val pcmDataRate = measured?.pcmBitrateKbps

        val (bitrate, provenance) = when {
            format?.averageBitrate != null && format.averageBitrate > 0 ->
                Pair((format.averageBitrate + 500) / 1000, TelemetryProvenance.AUTHORITATIVE)
            format?.bitrate != null && format.bitrate > 0 ->
                Pair((format.bitrate + 500) / 1000, TelemetryProvenance.AUTHORITATIVE)
            mediaId != null && localBitrateCache.containsKey(mediaId) ->
                Pair(localBitrateCache[mediaId], TelemetryProvenance.AUTHORITATIVE)
            dsd == null && isRawPcm && pcmDataRate != null ->
                Pair(pcmDataRate, TelemetryProvenance.DERIVED)
            else ->
                NerdStats.sourceBitrate(mediaId) { measuredStreamKbps(player) }
                    ?: Pair(null, TelemetryProvenance.UNKNOWN)
        }

        NerdStats.publish(NerdStats.Snapshot(
            mimeType = dsd?.let { "audio/$it" } ?: format?.sampleMimeType,
            bitrateKbps = bitrate,
            bitrateProvenance = provenance,
            pcmDataRateKbps = if (isLossless) pcmDataRate else null,
            sampleRateHz = dsdRateHz ?: measured?.sampleRateHz,
            channels = measured?.channels,
            bitDepth = if (dsd != null) 1 else if (isLossless) measured?.bitDepth else null,
            claimed = NerdStats.declaredFormat(mediaId),
            sourceName = currentSourceName(mediaId, player.currentMediaItem),
            container = when (format?.containerMimeType) {
                "audio/x-dsf" -> "DSF"
                "audio/x-dff" -> "DFF"
                else -> null
            },
            mediaId = mediaId,
        ), expectedGeneration = generation)
    }

    private fun measuredStreamKbps(player: Player): Int? {
        val uri = player.currentMediaItem?.localConfiguration?.uri ?: return null
        val key = uri.toString()
        measuredBitrateCache[key]?.let { return it }
        val durationMs = player.duration.takeIf { it != C.TIME_UNSET && it > 0 } ?: return null
        if (measuringBitrate.add(key)) {
            scope.launch(Dispatchers.IO) {
                try {
                    val bytes = AudioCache.contentLengthOf(uri)
                    if (bytes > 0) {
                        val kbps = (bytes * 8 / durationMs).toInt()
                        if (kbps > 0) measuredBitrateCache[key] = kbps
                    }
                } finally {
                    measuringBitrate.remove(key)
                }
            }
        }
        return null
    }

    private fun saveQueueSnapshot(player: ExoPlayer) {
        if (ListenTogether.state.value.inParty) return
        if (player.mediaItemCount == 0) {
            persistedQueueStart = 0
            LastPlayed.clear()
            BoundedContextPersistence.clear()
            return
        }
        val range = LastPlayed.window(player.mediaItemCount, player.currentMediaItemIndex)
        if (range.isEmpty()) return
        persistedQueueStart = range.first
        LastPlayed.saveQueue(
            songs = range.map { player.getMediaItemAt(it).toSong() },
            index = player.currentMediaItemIndex - range.first,
        )
        saveBoundedContextSnapshot(player)
        savePlaybackState(player)
    }

    private fun saveQueueSnapshotImmediately(player: ExoPlayer) {
        if (ListenTogether.state.value.inParty) return
        if (player.mediaItemCount == 0) {
            persistedQueueStart = 0
            LastPlayed.clearImmediately()
            BoundedContextPersistence.clearImmediately()
            return
        }
        val range = LastPlayed.window(player.mediaItemCount, player.currentMediaItemIndex)
        persistedQueueStart = range.first
        LastPlayed.saveQueueImmediately(
            songs = (0 until player.mediaItemCount).map { player.getMediaItemAt(it).toSong() },
            index = player.currentMediaItemIndex,
            positionMs = player.currentPosition,
        )
        saveBoundedContextSnapshot(player, immediately = true)
    }

    private fun saveBoundedContextSnapshot(player: ExoPlayer, immediately: Boolean = false) {
        if (ListenTogether.state.value.inParty) return
        val window = boundedContextWindow ?: return
        val context = boundedContextRegistry.snapshot() ?: return
        val source = boundedContextSource ?: return
        if (context.contextToken != boundedContextToken || context.songs.isEmpty()) return
        val currentIndex = safeCurrentIndex(player.currentMediaItemIndex, player.mediaItemCount)
        val range = LastPlayed.window(player.mediaItemCount, currentIndex)
        if (range.isEmpty()) return
        val entries = range.map { index ->
            val item = player.getMediaItemAt(index)
            BoundedContextPersistence.Entry(
                song = item.toSong(),
                canonicalIndex = if (item.queueTier == QueueTier.CONTEXT) item.canonicalIndex else null,
                cycleId = if (item.queueTier == QueueTier.CONTEXT) item.contextCycleId else null,
            )
        }
        val state = BoundedContextPersistence.State(
            context = context,
            source = source,
            window = window.snapshot(),
            entries = entries,
            currentIndex = currentIndex - range.first,
            positionMs = player.currentPosition,
        )
        if (immediately) BoundedContextPersistence.saveImmediately(state) else BoundedContextPersistence.save(state)
    }

    private fun beginRadioQueue() {
        crossfade?.onSkipRequested()
        clearBoundedContext()
        autoplayLoadJob?.cancel()
        autoplayLoadJob = null
        autoplaySeed = null
        repeatAllStash = emptyList()
        repeatAllStashSeed = null
        sessionSongHistory.clear()
        persistedQueueStart = 0
        LastPlayed.clearImmediately()
    }

    private fun savePlaybackState(player: ExoPlayer) {
        if (player.mediaItemCount == 0) return
        if (boundedContextWindow != null && !ListenTogether.state.value.inParty) {
            BoundedContextPersistence.savePlaybackState(
                currentEntryId = player.currentMediaItem?.queueEntryId,
                positionMs = player.currentPosition,
            )
        }
        LastPlayed.savePlaybackState(
            index = player.currentMediaItemIndex - persistedQueueStart,
            positionMs = player.currentPosition,
        )
    }

    private fun restoreLastQueue(player: ExoPlayer): Boolean {
        val last = LastPlayed.load() ?: return false
        persistedQueueStart = 0
        player.setMediaItems(last.songs.map { it.toMediaItem() }, last.index, last.positionMs)
        return true
    }

    private fun restoreBoundedQueueOrLast(player: ExoPlayer): Boolean {
        val persisted = BoundedContextPersistence.load()
        if (persisted != null && restoreBoundedQueue(player, persisted)) return true
        if (persisted != null) BoundedContextPersistence.clearImmediately()
        return restoreLastQueue(player)
    }

    private fun restoreBoundedQueue(
        exoPlayer: ExoPlayer,
        persisted: BoundedContextPersistence.State,
    ): Boolean {
        val projected = BoundedContextPersistence.restoreProjection(
            persisted,
            repeatAll = exoPlayer.repeatMode == Player.REPEAT_MODE_ALL,
        ) ?: return false
        val restoredWindow = runCatching { QueueWindow.restore(projected.window) }.getOrNull()
            ?: return false
        if (restoredWindow.canonicalSize != projected.context.songs.size) return false
        val restoredCurrent = restoredWindow.currentCanonicalIndex ?: return false
        if (projected.currentIndex !in projected.entries.indices) return false

        val restoredContext = runCatching {
            boundedContextRegistry.restore(projected.context)
        }.getOrNull() ?: return false
        if (restoredContext.songs.isEmpty()) return false

        val contextToken = restoredContext.contextToken
        val canonicalMediaItems = restoredContext.songs.mapIndexed { index, song ->
            val canonical = song.copy(queueEntryId = "context:$contextToken:$index")
            QueueShuffle.withQueueMetadata(
                canonical.toMediaItem(),
                newEntryId = canonical.queueEntryId,
                newCanonicalIndex = index,
                newTier = QueueTier.CONTEXT,
            )
        }
        QueueShuffle.setCanonicalContext(canonicalMediaItems)

        val items = projected.entries.map { entry ->
            val canonicalIndex = entry.canonicalIndex
            if (canonicalIndex == null) {
                entry.song.toMediaItem()
            } else {
                boundedMediaItem(
                    entry.song.copy(queueTier = QueueTier.CONTEXT),
                    canonicalIndex,
                    entry.cycleId ?: restoredWindow.cycleId,
                )
            }
        }
        if (items.size != projected.entries.size) return false

        boundedContextWindow = restoredWindow
        boundedContextToken = contextToken
        boundedContextSource = persisted.source
        boundedContextRequest = BoundedContextRequests.restore(
            BoundedContextRequests.Request(
                songs = restoredContext.songs,
                startIndex = restoredCurrent,
                source = persisted.source,
                continuationToken = restoredContext.continuationToken,
                shuffle = restoredWindow.isShuffleEnabled,
            ),
        )
        boundedEditState = BoundedQueueEdits.invalidateContext(boundedEditState)
        persistedQueueStart = 0
        exoPlayer.setMediaItems(items, projected.currentIndex, projected.positionMs)
        startBoundedContinuationLoading(contextToken)
        return true
    }

    private fun bitDepthOf(pcmEncoding: Int): Int? = when (pcmEncoding) {
        C.ENCODING_PCM_8BIT -> 8
        C.ENCODING_PCM_16BIT, C.ENCODING_PCM_16BIT_BIG_ENDIAN -> 16
        C.ENCODING_PCM_24BIT, C.ENCODING_PCM_24BIT_BIG_ENDIAN -> 24
        C.ENCODING_PCM_32BIT, C.ENCODING_PCM_32BIT_BIG_ENDIAN -> 32
        C.ENCODING_PCM_FLOAT -> 32
        else -> null
    }

    private fun publishWidgetState(playing: Boolean? = null) {
        val exoPlayer = player
        val song = exoPlayer?.currentMediaItem?.toSong()
        if (song == null) {
            MediaWidgetSnapshot.save(this, MediaWidgetSnapshot.EMPTY)
            return
        }
        val liked = (if (song.localUri != null) OfflinePlaylists.isLiked(song) else null)
            ?: LikeState.overrides.value[song.videoId]?.let { it == LikeStatus.LIKE }
            ?: MediaWidgetSnapshot.load(this).takeIf { it.mediaId == song.videoId }?.isLiked
            ?: false
        val reported: Player = mediaSession?.player ?: exoPlayer
        val snapshot = MediaWidgetSnapshot(
            mediaId = song.videoId,
            title = song.title,
            artist = song.artist,
            artworkUrl = song.thumbnailUrl,
            isPlaying = playing ?: reported.playWhenReady,
            hasPrevious = exoPlayer.hasPreviousMediaItem(),
            hasNext = exoPlayer.hasNextMediaItem(),
            isLiked = liked,
            canLike = canLike(exoPlayer.currentMediaItem),
            shuffleEnabled = QueueShuffle.enabled.value,
        )
        MediaWidgetSnapshot.save(this, snapshot)
        MediaWidget.refresh(this)
    }

    private var foreignCachePurgeJob: Job? = null

    private fun scheduleForeignCachePurge() {
        foreignCachePurgeJob?.cancel()
        foreignCachePurgeJob = scope.launch {
            delay(FOREIGN_CACHE_PURGE_DELAY_MS)
            val exoPlayer = player ?: return@launch
            val keep = buildSet {
                exoPlayer.currentMediaItem?.mediaId?.let(::add)
                val current = exoPlayer.currentMediaItemIndex
                if (current != C.INDEX_UNSET) {
                    val window = (current - 1)..(current + FOREIGN_CACHE_KEEP_AHEAD)
                    for (index in window) {
                        if (index in 0 until exoPlayer.mediaItemCount) add(exoPlayer.getMediaItemAt(index).mediaId)
                    }
                }
                spare?.currentMediaItem?.mediaId?.let(::add)
            }
            AudioCache.dropForeignEntries(keep)
        }
    }

    private fun onCeilingLowered(ceiling: AudioQuality, lost: List<SourceKind>) {
        val exoPlayer = player ?: return
        val keep = buildSet {
            exoPlayer.currentMediaItem?.mediaId?.let(::add)
            spare?.currentMediaItem?.mediaId?.let(::add)
            val duration = exoPlayer.duration
            val next = exoPlayer.nextMediaItemIndex
            if (duration != C.TIME_UNSET && next != C.INDEX_UNSET &&
                exoPlayer.totalBufferedDuration >= duration - exoPlayer.currentPosition
            ) {
                add(exoPlayer.getMediaItemAt(next).mediaId)
            }
        }
        TrackLog.d(
            "Ciel",
            "quality ceiling now ${ceiling.name}; letting go of ${lost.joinToString { it.label }} " +
                "except for ${keep.joinToString()}",
        )
        val permitted = { stream: SourceStream -> SourceRegistry.permitsForPlayback(stream.sourceConfigId) }
        cancelStaleUpgradeJob()
        cancelPrefetch()
        StreamChoice.forgetWhere(keep) { !permitted(it) }
        QualityUpgrade.onCeilingLowered(keep, permitted)
        AudioCache.dropForeignEntries(keep, keepAnalysis = true)
        prefetchAround(exoPlayer)
        lookForBetterCopy(exoPlayer)
    }

    private fun prefetchAround(player: ExoPlayer) {
        if (DirectSourceGate.isActive()) {
            driveDirectWindow()
            if (preferredPrefetchRequest != null) cancelPrefetch()
            return
        }
        val nextIndex = player.nextMediaItemIndex
        val upcomingSongs = if (nextIndex != C.INDEX_UNSET) {
            val end = (nextIndex + AudioCache.QUEUE_DEPTH - 1).coerceAtMost(player.mediaItemCount - 1)
            (nextIndex..end).map(player::getMediaItemAt)
                .filterNot(MusicOnlyPlayback::wants)
                .map { it.toSong() }
        } else {
            emptyList()
        }
        AudioCache.noteSongs(upcomingSongs)
        val request = upcomingSongs.map { it.videoId }
        if (request == preferredPrefetchRequest) return
        preferredPrefetchRequest = request

        fun warm(songs: List<Song>) {
            AudioCache.prefetchQueue(
                songs.map { song ->
                    AudioCache.Upcoming(
                        mediaId = song.videoId,
                        target = TrackMatcher.targetOf(song),
                    )
                },
            )
        }

        warm(upcomingSongs)
    }

    private val musicOnlyLookups = HashMap<String, Job>()

    private fun convertVideosAround(exoPlayer: ExoPlayer) {
        if (!MusicOnlyPlayback.isActive()) return
        if (crossfade?.isTransitioning() == true || versionSwapJob?.isActive == true) return
        val rows = listOf(exoPlayer.currentMediaItemIndex, exoPlayer.nextMediaItemIndex)
            .filter { it in 0 until exoPlayer.mediaItemCount }
            .distinct()
        MusicOnlyPlayback.forgetExcept(rows.map { exoPlayer.getMediaItemAt(it).mediaId }.toSet())
        for (index in rows) {
            val item = exoPlayer.getMediaItemAt(index)
            if (!MusicOnlyPlayback.wants(item)) continue
            val video = item.toSong()
            val audio = YtMusicRepository.cachedAudioVersion(video.videoId)
            when {
                audio == null -> lookUpMusicOnly(video)
                audio.videoId == video.videoId || audio.isVideo -> MusicOnlyPlayback.settle(video.videoId)
                else -> {
                    applyMusicOnly(exoPlayer, index, item, video, audio)
                    convertVideosAround(exoPlayer)
                    return
                }
            }
        }
    }

    private fun lookUpMusicOnly(video: Song) {
        if (musicOnlyLookups[video.videoId]?.isActive == true) return
        musicOnlyLookups[video.videoId] = scope.launch {
            val audio = withTimeoutOrNull(MusicOnlyPlayback.ANSWER_TIMEOUT_MS) {
                resolveMusicOnly(video)
            }
            musicOnlyLookups.remove(video.videoId)
            if (audio == null || audio.videoId == video.videoId || audio.isVideo) {
                TrackLog.d("Ciel", "music-only: no audio version, playing the original video", about = video.videoId)
                MusicOnlyPlayback.settle(video.videoId)
            } else if (audio != YtMusicRepository.cachedAudioVersion(video.videoId)) {
                YtMusicRepository.rememberAudioVersion(video.videoId, audio)
            }
            val live = player ?: return@launch
            convertVideosAround(live)
            if (live.isPlaying) prefetchAround(live)
        }
    }

    private suspend fun resolveMusicOnly(video: Song): Song? {
        val hasAddons = SourceRegistry.activeForPlayback().any { it.kind == SourceKind.ADDON }
        if (!hasAddons) {
            return runCatching { YtMusicRepository.resolveAudio(video) }.getOrNull()
        }
        return coroutineScope {
            val target = TrackMatcher.targetOf(video)
            val addon = async(Dispatchers.IO + TrackLog.about(video.videoId)) {
                runCatching { SourceResolver.addonAudioFor(target) }.getOrNull()
            }
            val youtube = async(Dispatchers.IO + TrackLog.about(video.videoId)) {
                runCatching { YtMusicRepository.resolveAudio(video) }.getOrNull()
            }
            val addonFirst = select<Boolean> {
                addon.onAwait { true }
                youtube.onAwait { false }
            }
            if (addonFirst) {
                val found = addon.await()
                if (found != null) {
                    youtube.cancel()
                    TrackLog.d(
                        "Ciel",
                        "music-only: addon track '${found.title}' (${found.videoId})",
                        about = video.videoId,
                    )
                    return@coroutineScope found
                }
                return@coroutineScope youtube.await()
            }
            val fromYouTube = youtube.await()
            if (fromYouTube == null || fromYouTube.videoId == video.videoId || fromYouTube.isVideo) {
                return@coroutineScope addon.await()
            }
            val nearby = withTimeoutOrNull(MusicOnlyPlayback.ADDON_PREFERENCE_WINDOW_MS) { addon.await() }
            addon.cancel()
            nearby
                ?.also {
                    TrackLog.d(
                        "Ciel",
                        "music-only: addon track '${it.title}' (${it.videoId})",
                        about = video.videoId,
                    )
                }
                ?: fromYouTube
        }
    }

    private fun applyMusicOnly(exoPlayer: ExoPlayer, index: Int, item: MediaItem, video: Song, audio: Song) {
        TrackLog.d("Ciel", "music-only: playing '${audio.title}' (${audio.videoId})", about = video.videoId)
        YtMusicRepository.rememberVideoVersion(audio.videoId, video)
        val replacement = QueueShuffle.withQueueMetadata(
            audio.asMusicOnlyOf(video).toMediaItem(),
            newCanonicalIndex = item.canonicalIndex,
            newContextCycleId = item.contextCycleId,
        )
        val isCurrent = index == exoPlayer.currentMediaItemIndex
        if (isCurrent && exoPlayer.isPlaying) {
            smoothSwapCurrentTrackVersion(replacement)
            return
        }
        val position = if (isCurrent) exoPlayer.currentPosition else 0L
        exoPlayer.replaceMediaItem(index, replacement)
        if (position > 0L) {
            val mapped = YtMusicRepository.versionTimeMap(video.videoId, audio.videoId)?.map(position) ?: position
            exoPlayer.seekTo(exoPlayer.currentMediaItemIndex, mapped.coerceAtLeast(0L))
        }
    }

    private var lengthCheckedUri: String? = null

    private fun checkSubstituteLength(exoPlayer: ExoPlayer) {
        val item = exoPlayer.currentMediaItem ?: return
        val uri = item.localConfiguration?.uri ?: return
        if (uri.scheme != "ciel" || uri.authority == "source") return
        if (QualityUpgrade.cacheTag(uri) != null) return
        val key = uri.toString()
        if (key == lengthCheckedUri) return
        if (exoPlayer.playbackState != Player.STATE_READY) return
        val decodedMs = exoPlayer.duration.takeIf { it != C.TIME_UNSET && it > 0 } ?: return
        lengthCheckedUri = key
        val videoId = uri.getQueryParameter("v") ?: return
        val expectedSec = SourceResolver.targetIn(uri).durationSec
            ?: DirectSourceGate.knownLength(videoId)
            ?: return
        val expectedMs = expectedSec * 1_000L
        val substituted = StreamChoice.isSubstitute(videoId)
        val unattributed = StreamChoice.of(videoId) == null && SourceResolver.canSubstituteForYouTube()
        val wrong = when {
            substituted -> abs(decodedMs - expectedMs) > upgradeLengthSlackMs + 1_000L
            unattributed -> decodedMs < expectedMs / 2
            else -> false
        }
        if (!wrong) return
        TrackLog.w(
            "Ciel",
            "'${item.mediaMetadata.title}' decodes to ${decodedMs}ms against ${expectedSec}s listed " +
                "(tolerance ±${AppSettings.upgradeLengthSlackSeconds.value}s) on " +
                if (substituted) "an addon copy" else "a cached copy of unknown origin",
            about = item.mediaId,
        )
        replaceWithYouTube(
            item = item,
            playbackUri = uri,
            position = 0L,
            keepComplete = false,
            why = "is the wrong length on the copy it started on",
        )
    }

    private var lastSeekAt = 0L

    private fun watchDirectWindow() {
        scope.launch {
            while (isActive) {
                driveDirectWindow()
                delay(DIRECT_WINDOW_STEP_MS)
            }
        }
    }

    private fun driveDirectWindow() {
        val exoPlayer = player ?: return
        checkSubstituteLength(exoPlayer)
        val audible = buildSet {
            exoPlayer.currentMediaItem?.mediaId?.let(::add)
            if (crossfade?.isTransitioning() == true) spare?.currentMediaItem?.mediaId?.let(::add)
        }
        if (DirectSourceGate.onPlaying(audible)) AudioCache.cancelDirect()
        if (!DirectSourceGate.isActive() || !exoPlayer.isPlaying) return
        if (SystemClock.elapsedRealtime() - lastSeekAt < SEEK_SETTLE_MS) return
        val current = exoPlayer.currentMediaItem ?: return
        val nextIndex = exoPlayer.nextMediaItemIndex
        if (nextIndex == C.INDEX_UNSET) return
        val next = exoPlayer.getMediaItemAt(nextIndex)
        if (MusicOnlyPlayback.wants(next)) return
        val duration = exoPlayer.duration
        if (duration == C.TIME_UNSET || duration <= 0L) return
        val boundary = crossfade?.plannedTransitionFor(current.mediaId) ?: duration
        val speed = exoPlayer.playbackParameters.speed.coerceAtLeast(MIN_WINDOW_SPEED)
        val remaining = ((boundary - exoPlayer.currentPosition) / speed).toLong()
        if (remaining > DirectSourceGate.WINDOW_MS) return
        if (!DirectSourceGate.openNext(next.mediaId)) return
        TrackLog.d(
            "Ciel",
            "direct window open: ${next.mediaId} with ${remaining}ms to the transition",
            about = next.mediaId,
        )
        val song = next.toSong()
        AudioCache.noteSongs(listOf(song))
        AudioCache.prefetchDirect(AudioCache.Upcoming(song.videoId, TrackMatcher.targetOf(song)))
    }

    private fun cancelPrefetch() {
        preferredPrefetchRequest = null
        AudioCache.cancel()
    }

    private fun reportProgress() {
        scope.launch {
            var remoteSampling = false
            while (isActive) {
                val player = this@PlaybackService.player
                if (player != null && player.isPlaying) {
                    lastPositionSeconds = player.currentPosition / 1000
                    player.currentMediaItem?.mediaId?.let {
                        PlaybackTracker.onProgress(it, lastPositionSeconds)
                    }
                    player.currentMediaItem?.toSong()?.let {
                        ListeningRecorder.onSample(it, player.duration)
                    }
                    savePlaybackState(player)
                    publishNerdStats()
                    lookForBetterCopy(player)
                } else if (speakers.active) {
                    val playingRemotely = speakers.isPlaying
                    if (playingRemotely) {
                        player?.currentMediaItem?.toSong()?.let {
                            val length = speakers.durationMs.takeIf { d -> d != C.TIME_UNSET && d > 0 }
                                ?: (player?.duration ?: 0L)
                            ListeningRecorder.onSample(it, length)
                        }
                    } else if (remoteSampling) {
                        ListeningRecorder.onStopped()
                    }
                    remoteSampling = playingRemotely
                } else if (remoteSampling) {
                    remoteSampling = false
                    ListeningRecorder.onStopped()
                }
                delay(PROGRESS_SAMPLE_MS)
            }
        }
    }

    private fun pauseActiveForSleep() {
        sleepPauseTarget(mediaSession?.player, player)?.pause()
    }

    private fun watchSleepTimer() {
        scope.launch {
            SleepTimer.deadline.collectLatest { deadline ->
                if (deadline == null) return@collectLatest
                var faded: ExoPlayer? = null
                try {
                    val fadeDurationMs = if (AppSettings.sleepTimerFadeOut.value) SleepTimer.FADE_OUT_DURATION_MS else 0L
                    val totalRemaining = deadline - SystemClock.elapsedRealtime()
                    val waitBeforeFade = (totalRemaining - fadeDurationMs).coerceAtLeast(0L)
                    if (waitBeforeFade > 0) delay(waitBeforeFade)

                    val remainingBeforeFade = deadline - SystemClock.elapsedRealtime()
                    if (fadeDurationMs > 0 && remainingBeforeFade > 0) {
                        val fadeStart = SystemClock.elapsedRealtime()
                        val actualDuration = remainingBeforeFade.coerceAtMost(fadeDurationMs)
                        while (true) {
                            val elapsed = SystemClock.elapsedRealtime() - fadeStart
                            val remaining = (actualDuration - elapsed).coerceAtLeast(0L)
                            player?.let {
                                it.volume = SleepTimer.calculateFadeVolume(remaining, actualDuration, true)
                                faded = it
                            }
                            if (elapsed >= actualDuration) break
                            delay(100L)
                        }
                    }

                    pauseActiveForSleep()
                    SleepTimer.cancel()
                } finally {
                    faded?.volume = 1f
                }
            }
        }
    }

    private fun farBufferingLoadControl() = DefaultLoadControl.Builder()
        .setBufferDurationsMs(
            DefaultLoadControl.DEFAULT_MIN_BUFFER_MS,
            FAR_BUFFER_MS,
            START_PLAYBACK_MS,
            RESUME_PLAYBACK_MS,
        )
        .setTargetBufferBytes(FAR_BUFFER_BYTES)
        .setBackBuffer(BACK_BUFFER_MS, true)
        .build()

    private fun silenceSkippingRenderers(
        spatial: SpatialAudioProcessor,
        eightD: EightDAudioProcessor,
        reverb: ReverbAudioProcessor,
        equalizer: EqualizerProcessor,
        transition: TransitionFilterProcessor,
        loudness: LoudnessProcessor,
        karaoke: KaraokeProcessor,
    ) = object : FfmpegFallbackRenderersFactory(this) {
        init {
            setEnableAudioFloatOutput(configuredFloatOutput)
            setMediaCodecSelector { mimeType, requiresSecureDecoder, requiresTunnelingDecoder ->
                val selector = if (mimeType == MimeTypes.AUDIO_FLAC) {
                    MediaCodecSelector.PREFER_SOFTWARE
                } else {
                    MediaCodecSelector.DEFAULT
                }
                val candidates = selector.getDecoderInfos(
                    mimeType,
                    requiresSecureDecoder,
                    requiresTunnelingDecoder,
                )
                if (mimeType == MimeTypes.AUDIO_FLAC) {
                    candidates.filterNot { AudioOutputPolicy.isUnsafeFloatFlacDecoder(it.name) }
                } else {
                    candidates
                }
            }
        }

        override fun buildAudioSink(
            context: Context,
            enableFloatOutput: Boolean,
            enableAudioTrackPlaybackParams: Boolean,
        ): AudioSink {
            val defaultSink = DefaultAudioSink.Builder(context)
                .setEnableFloatOutput(enableFloatOutput)
                .setEnableAudioTrackPlaybackParams(
                    enableAudioTrackPlaybackParams || enableFloatOutput,
                )
                .setAudioProcessorChain(
                    DefaultAudioSink.DefaultAudioProcessorChain(
                        emptyArray<AudioProcessor>(),
                        SilenceSkippingAudioProcessor(
                            MIN_SILENCE_US,
                            SilenceSkippingAudioProcessor.DEFAULT_SILENCE_RETENTION_RATIO,
                            SilenceSkippingAudioProcessor.DEFAULT_MAX_SILENCE_TO_KEEP_DURATION_US,
                            SilenceSkippingAudioProcessor.DEFAULT_MIN_VOLUME_TO_KEEP_PERCENTAGE,
                            SilenceSkippingAudioProcessor.DEFAULT_SILENCE_THRESHOLD_LEVEL,
                        ),
                        SonicAudioProcessor(),
                    ),
                )
                .build()

            val dspChain = DspChain(spatial, equalizer, transition, loudness, karaoke, eightD, reverb)
            val precision = PrecisionAudioSink(
                delegate = defaultSink,
                dspChain = dspChain,
                enableFloatOutput = enableFloatOutput,
                preferredOutputEncodingProvider = { format -> resolvePreferredOutputEncoding(format) },
                isAudible = { transition === activeFilter },
            )
            return BitPerfectRoutingSink(precision, BitPerfectAudioSink(BitPerfectOutput.forContext(context), idleScheduler = AndroidIdleReleaseScheduler()))
        }
    }

    private fun applySettings(player: ExoPlayer) {
        player.skipSilenceEnabled = AppSettings.skipSilence.value
        player.setPlaybackSpeed(AppSettings.playbackSpeed.value)
        QueueShuffle.setEnabled(AppSettings.shuffleEnabled.value)
        player.shuffleModeEnabled = false
        player.setShuffleOrder(ShuffleOrder.UnshuffledShuffleOrder(player.mediaItemCount))
        player.repeatMode = AppSettings.repeatMode.value
    }

    private fun lastReportedSampleRateHz(): Int? {
        val status = AudioOutputStatus.current.value
        return NerdStats.current.value?.sampleRateHz?.takeIf { it > 0 }
            ?: status.actualSampleRateHz?.takeIf { it > 0 }
            ?: status.negotiationResult?.output?.sampleRateHz?.takeIf { it > 0 }
    }

    private fun lastReportedChannelCount(): Int? {
        val status = AudioOutputStatus.current.value
        return NerdStats.current.value?.channels?.takeIf { it > 0 }
            ?: status.negotiationResult?.output?.channelCount?.takeIf { it > 0 }
    }

    private fun applyOutputRoute() {
        val manager = audioManager ?: return
        val usb = preferredUsbDevice()
        val chosen = AudioRouting.infoFor(manager, AudioRouting.selectedId.value)
        val preferred = chosen ?: usb.takeIf { AppSettings.preferUsbDac.value }
        eachPlayer { it.setPreferredAudioDevice(preferred) }

        val activeDevice = resolveActiveOutputDevice()
        val routeKind = resolveActiveRouteKind(activeDevice)

        val format = currentAudioInputFormat
        val measured by lazy(LazyThreadSafetyMode.NONE) { format?.measure() }
        val sampleRate = format?.sampleRate?.takeIf { it > 0 }
            ?: measured?.sampleRateHz?.takeIf { it > 0 }
            ?: lastReportedSampleRateHz()
        val channels = format?.channelCount?.takeIf { it > 0 }
            ?: measured?.channels?.takeIf { it > 0 }
            ?: lastReportedChannelCount()
            ?: 2
        val directSupport = if (sampleRate != null) {
            DirectAudioProbe.probeDirectSupport(
                audioManager = manager,
                sampleRateHz = sampleRate,
                channelCount = channels,
                activeDevice = activeDevice,
            )
        } else {
            DirectAudioProbe.DirectSupport.NONE
        }
        val btTelemetry = if (routeKind == AudioRouting.Kind.BLUETOOTH) bluetoothTracker.telemetry.value else null

        AudioOutputStatus.publish(
            manager = manager,
            requestedPcmMode = AppSettings.outputPcmMode.value,
            preferred = activeDevice,
            floatEnabled = shouldEnableFloatOutput(),
            routeKind = routeKind,
            directSupport = directSupport,
            bluetoothTelemetry = btTelemetry,
            systemMixerRateHz = if (routeKind == AudioRouting.Kind.USB) 48000 else null,
        )

        if (format != null) {
            resolvePreferredOutputEncoding(format)
        }
    }

    private fun resolvePreferredOutputEncoding(format: Format): PcmEncoding? {
        val manager = audioManager ?: return null
        val activeDevice = resolveActiveOutputDevice()
        val routeKind = resolveActiveRouteKind(activeDevice)

        if (routeKind == AudioRouting.Kind.PHONE) {
            return PcmEncoding.PCM_16BIT
        }

        val inputFormat = currentAudioInputFormat ?: format
        val measuredFormat = format.measure()
        val measuredInput by lazy(LazyThreadSafetyMode.NONE) {
            if (inputFormat === format) measuredFormat else inputFormat.measure()
        }

        val sampleRate = format.sampleRate.takeIf { it > 0 }
            ?: inputFormat.sampleRate.takeIf { it > 0 }
            ?: measuredFormat.sampleRateHz?.takeIf { it > 0 }
            ?: measuredInput.sampleRateHz?.takeIf { it > 0 }
            ?: lastReportedSampleRateHz()
            ?: return null

        val channels = format.channelCount.takeIf { it > 0 }
            ?: inputFormat.channelCount.takeIf { it > 0 }
            ?: measuredFormat.channels?.takeIf { it > 0 }
            ?: measuredInput.channels?.takeIf { it > 0 }
            ?: lastReportedChannelCount()
            ?: 2
        val bitDepth = measuredFormat.bitDepth
            ?: measuredInput.bitDepth
            ?: NerdStats.current.value?.bitDepth ?: when (inputFormat.pcmEncoding) {
            C.ENCODING_PCM_32BIT -> 32
            C.ENCODING_PCM_24BIT -> 24
            C.ENCODING_PCM_FLOAT -> 32
            else -> when (format.pcmEncoding) {
                C.ENCODING_PCM_32BIT -> 32
                C.ENCODING_PCM_24BIT -> 24
                C.ENCODING_PCM_FLOAT -> 32
                else -> 16
            }
        }

        val sourceEncoding = if (inputFormat.sampleMimeType != null && inputFormat.sampleMimeType != "audio/raw") {
            inputFormat.sampleMimeType!!
        } else {
            format.sampleMimeType ?: "audio/raw"
        }

        val source = SourceDescriptor(
            encoding = sourceEncoding,
            sampleRateHz = sampleRate,
            channelCount = channels,
            bitDepth = bitDepth,
        )

        val directSupport = DirectAudioProbe.probeDirectSupport(
            audioManager = manager,
            sampleRateHz = sampleRate,
            channelCount = channels,
            activeDevice = activeDevice,
        )
        val btTelemetry = if (routeKind == AudioRouting.Kind.BLUETOOTH) bluetoothTracker.telemetry.value else null

        val advertisedEncodings = activeDevice?.encodings?.toList() ?: emptyList()
        val advertisedSampleRates = activeDevice?.sampleRates?.toList() ?: emptyList()

        val negotiation = OutputNegotiator.negotiate(
            source = source,
            decoderName = AudioOutputStatus.current.value.decoderName,
            sampleRateHz = sampleRate,
            channelCount = channels,
            routeKind = routeKind,
            deviceName = activeDevice?.productName?.toString()?.ifBlank { null } ?: "System default",
            advertisedEncodings = advertisedEncodings,
            advertisedSampleRates = advertisedSampleRates,
            requestedMode = AppSettings.outputPcmMode.value,
            directSupport = directSupport,
            bluetoothTelemetry = btTelemetry,
            delegateSupportsFloat = shouldEnableFloatOutput(),
            delegateSupportsPcm24 = false,
            knownSystemMixerRateHz = if (routeKind == AudioRouting.Kind.USB) 48000 else null,
        )

        AudioOutputStatus.publishNegotiation(negotiation)

        return negotiation.output.encoding
    }

    private fun requestOutputReconfiguration(rebuild: Boolean = false) {
        outputReconfigureJob?.cancel()
        outputReconfigureJob = scope.launch {
            while (crossfade?.isTransitioning() == true) delay(50)
            val requestedFloat = shouldEnableFloatOutput()
            if (requestedFloat == configuredFloatOutput && !rebuild) {
                applyOutputRoute()
            } else {
                rebuildPlayersForOutput(requestedFloat)
            }
        }
    }

    private fun rebuildPlayersForOutput(enableFloat: Boolean) {
        val oldActive = player ?: return
        val oldSpare = spare ?: return
        val items = List(oldActive.mediaItemCount) { oldActive.getMediaItemAt(it) }
        val index = oldActive.currentMediaItemIndex.takeIf { it != C.INDEX_UNSET } ?: 0
        val position = oldActive.currentPosition.coerceAtLeast(0L)
        val playWhenReady = oldActive.playWhenReady
        val repeatMode = oldActive.repeatMode

        oldActive.playWhenReady = false
        crossfade?.release()
        oldActive.removeListener(playbackListener)
        oldActive.removeAnalyticsListener(formatListener)

        configuredFloatOutput = enableFloat
        activeFilter = transitionFilterA
        spareFilter = transitionFilterB
        val newActive = buildPlayer(
            spatialAudioProcessorA,
            eightDProcessorA,
            reverbProcessorA,
            equalizerProcessorA,
            transitionFilterA,
            loudnessA,
            karaokeA,
            ownsSession = true,
        )
        val newSpare = buildPlayer(
            spatialAudioProcessorB,
            eightDProcessorB,
            reverbProcessorB,
            equalizerProcessorB,
            transitionFilterB,
            loudnessB,
            karaokeB,
            ownsSession = false,
        )
        player = newActive
        spare = newSpare
        newSpare.audioSessionId = newActive.audioSessionId
        AppSettings.audioSessionId.value = newActive.audioSessionId
        applySettings(newActive)
        applySettings(newSpare)
        newActive.repeatMode = repeatMode
        applyEqualizer()
        applySpatialAudioEnabled()
        if (items.isNotEmpty()) {
            newActive.setMediaItems(items, index.coerceIn(items.indices), position)
            setupLoudness(items.getOrNull(index.coerceIn(items.indices))?.mediaId)
        }
        newActive.addListener(playbackListener)
        newActive.addAnalyticsListener(formatListener)

        val newCrossfade = createCrossfadeController()
        crossfade = newCrossfade
        newCrossfade.start()
        switchSessionPlayer(newActive, newCrossfade)
        applyOutputRoute()
        if (items.isNotEmpty()) newActive.prepare()
        retireThenStart(oldActive, oldSpare, newActive, playWhenReady)
        TrackLog.i(
            "AUDIO_OUT",
            "live output switch: ${if (enableFloat) "PCM_FLOAT" else "PCM_16BIT"}",
            about = newActive.currentMediaItem?.mediaId,
        )
    }

    private fun preferredUsbDevice(): AudioDeviceInfo? = audioManager
        ?.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        ?.firstOrNull { device ->
            device.type == AudioDeviceInfo.TYPE_USB_DEVICE ||
                device.type == AudioDeviceInfo.TYPE_USB_HEADSET ||
                device.type == AudioDeviceInfo.TYPE_USB_ACCESSORY
        }

    private fun resolveActiveOutputDevice(): AudioDeviceInfo? {
        val manager = audioManager ?: return null
        val infos = runCatching { manager.getDevices(AudioManager.GET_DEVICES_OUTPUTS) }.getOrNull() ?: return null
        val chosen = AudioRouting.infoFor(manager, AudioRouting.selectedId.value)
        val preferred = chosen ?: preferredUsbDevice().takeIf { AppSettings.preferUsbDac.value }
        return preferred ?: AudioRouting.activeOf(infos, null)
    }

    private fun resolveActiveRouteKind(device: AudioDeviceInfo?): AudioRouting.Kind {
        if (device == null) return AudioRouting.Kind.PHONE
        return AudioRouting.kindOf(device.type) ?: AudioRouting.Kind.PHONE
    }

    private fun shouldEnableFloatOutput(): Boolean {
        val activeDevice = resolveActiveOutputDevice()
        val routeKind = resolveActiveRouteKind(activeDevice)
        val advertisesFloat = activeDevice?.encodings?.contains(AudioFormat.ENCODING_PCM_FLOAT) == true
        val directFloatSupported = audioManager?.let { mgr ->
            DirectAudioProbe.probeDirectSupport(mgr, 48000, 2, activeDevice).supportsFloat
        } ?: false
        return AudioOutputPolicy.shouldUseFloatOutput(
            requestedMode = AppSettings.outputPcmMode.value,
            routeKind = routeKind,
            advertisesPcmFloat = advertisesFloat || directFloatSupported,
            bluetoothCodecBitDepth = bluetoothCodecBitDepth(routeKind),
        )
    }

    private fun bluetoothCodecBitDepth(routeKind: AudioRouting.Kind): Int? {
        if (routeKind != AudioRouting.Kind.BLUETOOTH) return null
        val telemetry = bluetoothTracker.telemetry.value
        return telemetry.bitDepth.takeIf { telemetry.isConnected && telemetry.isAuthoritative }
    }

    private inline fun eachPlayer(body: (ExoPlayer) -> Unit) {
        player?.let(body)
        spare?.let(body)
    }

    private fun observeSettings() {
        scope.launch {
            AppSettings.autoMixArtwork.collect {
                if (autoMixArtworkGeneration?.let { !allowsAnyAutoMixArtwork(it) } == true) {
                    autoMixArtworkJob?.cancel()
                    autoMixArtworkGeneration = null
                }
                discardBlockedAutoMixAmbient { allowsAutoMixArtwork(it) }
            }
        }
        scope.launch {
            AppSettings.smartFadeEnabled.collect { enabled ->
                if (!enabled) crossfade?.cancelAutoMixVisual()
            }
        }
        scope.launch {
            AppSettings.skipSilence.collect { on -> eachPlayer { it.skipSilenceEnabled = on } }
        }
        scope.launch {
            AppSettings.preferMusicOnly.drop(1).collect {
                MusicOnlyPlayback.reset()
                cancelPrefetch()
                player?.let { live ->
                    convertVideosAround(live)
                    if (live.isPlaying) prefetchAround(live)
                }
            }
        }
        scope.launch {
            AppSettings.preferUsbDac.drop(1).collect { requestOutputReconfiguration() }
        }
        scope.launch {
            AudioRouting.selectedId.drop(1).collect { requestOutputReconfiguration() }
        }
        scope.launch {
            AppSettings.outputPcmMode.drop(1).collect { requestOutputReconfiguration() }
        }
        UsbDirectDevices.init(this)
        BitPerfectOutput.watch(this)
        scope.launch {
            var available = false
            DacVolume.level.collect { level ->
                val now = level != null
                activeSessionPlayer?.onDacVolumeChanged(routeChanged = now != available)
                available = now
            }
        }
        UsbDirectDevices.onChanged = {
            BitPerfectOutput.refreshReady(this)
            scope.launch {
                if (AppSettings.bitPerfectMode.value == BitPerfectMode.USB_DIRECT) {
                    UsbDirectDevices.requestPermission(this@PlaybackService)
                    requestOutputReconfiguration(rebuild = true)
                }
            }
        }
        scope.launch {
            AppSettings.bitPerfectMode.collect { mode ->
                BitPerfectOutput.refreshReady(this@PlaybackService)
                if (mode == BitPerfectMode.USB_DIRECT) UsbDirectDevices.requestPermission(this@PlaybackService)
            }
        }
        scope.launch {
            AppSettings.bitPerfectMode.drop(1).collect { requestOutputReconfiguration(rebuild = true) }
        }
        scope.launch {
            AppSettings.usbAllowFixedVolume.drop(1).collect {
                if (AppSettings.bitPerfectMode.value == BitPerfectMode.USB_DIRECT) {
                    requestOutputReconfiguration(rebuild = true)
                }
            }
        }
        scope.launch {
            AppSettings.convertForLimitedDac.drop(1).collect {
                if (AppSettings.bitPerfectMode.value != BitPerfectMode.OFF) {
                    requestOutputReconfiguration(rebuild = true)
                }
            }
        }
        scope.launch {
            AppSettings.playbackSpeed.collect { speed ->
                if (crossfade?.isTransitioning() == true) return@collect
                crossfade?.applyPlaybackSpeed(speed) ?: eachPlayer { it.setPlaybackSpeed(speed) }
            }
        }
        scope.launch {
            lyricsSettingChanges(
                AppSettings.syncedLyrics,
                AppSettings.lyricsSources,
                AppSettings.lyricsSourceOrder,
                AppSettings.prioritizeSyllableSync,
            ).collect {
                loadLyricsForCurrentTrack()
            }
        }
        scope.launch {
            AppSettings.spatialAudio.collect { applySpatialAudioEnabled() }
        }
        scope.launch {
            AppSettings.spatialTuning.collect { tuning ->
                spatialAudioProcessorA.tuning = tuning
                spatialAudioProcessorB.tuning = tuning
            }
        }
        scope.launch {
            AppSettings.eightDAudio.collect { settings ->
                eightDProcessorA.settings = settings
                eightDProcessorB.settings = settings
            }
        }
        scope.launch {
            AppSettings.reverbAudio.collect { settings ->
                reverbProcessorA.settings = settings
                reverbProcessorB.settings = settings
            }
        }
        scope.launch {
            AppSettings.loudnessNormalization.collect {
                setupLoudness(player?.currentMediaItem?.mediaId)
            }
        }
        scope.launch {
            combine(
                AppSettings.loudnessOffOnSpeaker,
                AudioOutputStatus.current.map { it.routeKind == AudioRouting.Kind.PHONE }.distinctUntilChanged(),
            ) { off, onSpeaker -> off && onSpeaker }
                .distinctUntilChanged()
                .drop(1)
                .collect { setupLoudness(player?.currentMediaItem?.mediaId) }
        }
        scope.launch {
            combine<Any, Unit>(
                AppSettings.equalizerEnabled,
                AppSettings.equalizerMode,
                AppSettings.equalizerToneX,
                AppSettings.equalizerToneY,
                AppSettings.equalizerFocused,
                AppSettings.equalizerBalance,
                AppSettings.equalizerBands,
            ) { }.collect { applyEqualizer() }
        }
    }

    private fun applyEqualizer() {
        val enabled = AppSettings.equalizerEnabled.value
        val curve = when (AppSettings.equalizerMode.value) {
            EqualizerMode.DYNAMIC -> toneCurve(
                x = AppSettings.equalizerToneX.value,
                y = AppSettings.equalizerToneY.value,
                focused = AppSettings.equalizerFocused.value,
            )
            EqualizerMode.MANUAL -> manualCurve(AppSettings.equalizerBands.value)
        }
        val balance = AppSettings.equalizerBalance.value
        equalizerProcessorA.setTuning(enabled, curve, balance)
        equalizerProcessorB.setTuning(enabled, curve, balance)
    }

    private fun applySpatialAudioEnabled() {
        val enabled = AppSettings.spatialAudio.value && !activeTrackIsDolbyAtmos
        spatialAudioProcessorA.enabled = enabled
        spatialAudioProcessorB.enabled = enabled
    }

    private fun loudnessGainFor(mediaId: String): Float = loudnessGainMb(mediaId)
        ?.let { 10.0.pow(it / 2000.0).toFloat() }
        ?: 1f

    private fun loudnessGainMb(mediaId: String?): Int? {
        if (!AppSettings.loudnessNormalization.value) return null
        if (AppSettings.loudnessOffOnSpeaker.value &&
            AudioOutputStatus.current.value.routeKind == AudioRouting.Kind.PHONE
        ) return null
        val id = mediaId?.takeIf { it.isNotBlank() } ?: return null
        val loudnessDb = StreamResolver.loudnessDbFor(id) ?: return null
        return (-loudnessDb * 100.0).roundToInt().coerceIn(MIN_LOUDNESS_GAIN_MB, MAX_LOUDNESS_GAIN_MB)
    }

    private fun setupLoudness(mediaId: String?) {
        val exoPlayer = player ?: return
        activeLoudness().track(mediaId, nextMediaIdOf(exoPlayer))
        publishLoudnessFor(mediaId)
    }

    private fun nextMediaIdOf(exoPlayer: ExoPlayer): String? {
        val next = exoPlayer.nextMediaItemIndex
        if (next == C.INDEX_UNSET || next !in 0 until exoPlayer.mediaItemCount) return null
        return exoPlayer.getMediaItemAt(next).mediaId
    }

    private fun publishLoudnessFor(mediaId: String?) {
        val gainMb = loudnessGainMb(mediaId)
        val lufs = mediaId?.takeIf { it.isNotBlank() }?.let(StreamResolver::loudnessDbFor)
        if (gainMb == null || lufs == null) {
            AudioOutputStatus.publishLoudness(gainDb = null, lufs = null)
        } else {
            AudioOutputStatus.publishLoudness(gainDb = gainMb / 100f, lufs = lufs.toFloat())
        }
    }

    private fun scheduleLoudnessRetry(mediaId: String?) {
        loudnessRetryJob?.cancel()
        val id = mediaId?.takeIf { it.isNotBlank() } ?: return
        if (StreamResolver.loudnessDbFor(id) != null) return
        loudnessRetryJob = scope.launch {
            delay(LOUDNESS_RETRY_MS)
            if (player?.currentMediaItem?.mediaId == id) publishLoudnessFor(id)
        }
    }

    private fun observeScrobbling() {
        scope.launch {
            combine<Any, ScrobblingSnapshot>(
                AppSettings.lastfmEnabled,
                AppSettings.lastfmScrobbleEnabled,
                AppSettings.lastfmNowPlaying,
                AppSettings.lastfmPrimaryArtistOnly,
                AppSettings.lastfmSessionKey,
                AppSettings.lastfmApiKey,
                AppSettings.lastfmSecret,
                AppSettings.lastfmEndpoint,
                AppSettings.scrobbleMinDuration,
                AppSettings.scrobbleDelayPercent,
                AppSettings.scrobbleDelaySeconds,
            ) { values ->
                ScrobblingSnapshot(
                    lastfmEnabled = values[0] as Boolean,
                    scrobbleEnabled = values[1] as Boolean,
                    nowPlaying = values[2] as Boolean,
                    primaryArtistOnly = values[3] as Boolean,
                    sessionKey = values[4] as String,
                    apiKey = values[5] as String,
                    secret = values[6] as String,
                    endpoint = values[7] as String,
                    minDuration = values[8] as Int,
                    delayPercent = values[9] as Float,
                    delaySeconds = values[10] as Int,
                )
            }.collectLatest { snapshot ->
                val shouldEnable = AppSettings.scrobblingAvailable &&
                    snapshot.lastfmEnabled &&
                    snapshot.scrobbleEnabled &&
                    snapshot.sessionKey.isNotBlank() &&
                    snapshot.apiKey.isNotBlank() &&
                    snapshot.secret.isNotBlank()

                if (!shouldEnable) {
                    scrobbleManager?.destroy()
                    scrobbleManager = null
                    return@collectLatest
                }

                LastFM.configure(
                    endpoint = snapshot.endpoint.ifBlank { LastFM.DEFAULT_API_ENDPOINT },
                    apiKey = snapshot.apiKey,
                    secret = snapshot.secret,
                    sessionKey = snapshot.sessionKey,
                )
                val manager = scrobbleManager ?: ScrobbleManager(scope).also {
                    scrobbleManager = it
                }
                manager.minSongDuration = snapshot.minDuration
                manager.scrobbleDelayPercent = snapshot.delayPercent
                manager.scrobbleDelaySeconds = snapshot.delaySeconds
                manager.useNowPlaying = snapshot.nowPlaying
                manager.usePrimaryArtistOnly = snapshot.primaryArtistOnly

                player?.let { exoPlayer ->
                    if (exoPlayer.isPlaying) {
                        manager.onPlayerStateChanged(
                            isPlaying = true,
                            song = exoPlayer.currentMediaItem?.toSong(),
                            durationMs = exoPlayer.duration.takeIf { it > 0 },
                        )
                    }
                }
            }
        }
    }

    private data class ScrobblingSnapshot(
        val lastfmEnabled: Boolean,
        val scrobbleEnabled: Boolean,
        val nowPlaying: Boolean,
        val primaryArtistOnly: Boolean,
        val sessionKey: String,
        val apiKey: String,
        val secret: String,
        val endpoint: String,
        val minDuration: Int,
        val delayPercent: Float,
        val delaySeconds: Int,
    )

    private fun observeDiscord() {
        scope.launch {
            combine(
                AppSettings.discordToken,
                AppSettings.discordRpcEnabled,
            ) { token, enabled -> token.takeIf { enabled && it.isNotBlank() } }
                .distinctUntilChanged()
                .collectLatest { token ->
                    discordUpdateJob?.cancel()
                    discordRpc?.let { rpc ->
                        val wasUp = discordPresenceUp
                        discordPresenceUp = false
                        withContext(Dispatchers.IO + NonCancellable) {
                            withTimeoutOrNull(DISCORD_TEARDOWN_TIMEOUT_MS) {
                                if (wasUp) runCatching { rpc.close() }
                            }
                            runCatching { rpc.closeRPC() }
                        }
                    }
                    discordRpc = null

                    if (token == null) return@collectLatest
                    discordRpc = DiscordRPC(this@PlaybackService, token)
                    player?.takeIf { it.isPlaying }?.let(::pushDiscordPresence)
                }
        }

        scope.launch {
            combine<Any, List<Any>>(
                AppSettings.discordUseDetails,
                AppSettings.discordStatus,
                AppSettings.discordActivityType,
                AppSettings.discordActivityName,
                AppSettings.discordButton1Text,
                AppSettings.discordButton1Visible,
                AppSettings.discordButton2Text,
                AppSettings.discordButton2Visible,
                AppSettings.playbackSpeed,
            ) { it.toList() }
                .distinctUntilChanged()
                .drop(1)
                .collect {
                    player?.takeIf { p -> p.isPlaying }?.let(::pushDiscordPresence)
                }
        }

        scope.launch {
            combine(
                NerdStats.current,
                AppSettings.discordShowAudioQuality,
            ) { stats, enabled ->
                discordAudioQualityLine(stats).takeIf { enabled }
            }
                .distinctUntilChanged()
                .drop(1)
                .collect {
                    player?.takeIf { p -> p.isPlaying }?.let(::pushDiscordPresence)
                }
        }

        scope.launch {
            AppSettings.meteredConnection
                .drop(1)
                .collect { metered ->
                    if (metered == null) return@collect
                    val rpc = discordRpc ?: return@collect
                    withContext(Dispatchers.IO) { runCatching { rpc.wakeUp() } }
                    if (discordPresenceUp) {
                        player?.takeIf { p -> p.isPlaying }?.let(::pushDiscordPresence)
                    }
                }
        }
    }

    private fun pushDiscordPresence(exoPlayer: ExoPlayer) {
        val rpc = discordRpc ?: return
        val song = exoPlayer.currentMediaItem?.toSong() ?: return
        val positionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
        val durationMs = exoPlayer.duration.takeIf { it > 0 } ?: 0L
        val speed = AppSettings.playbackSpeed.value
        val audioQuality = discordAudioQualityLine(NerdStats.current.value)
            .takeIf { AppSettings.discordShowAudioQuality.value }

        discordUpdateJob?.cancel()
        discordPresenceUp = true
        discordUpdateJob = scope.launch(Dispatchers.IO) {
            rpc.updateSong(
                song = song,
                currentPlaybackTimeMillis = positionMs,
                durationMillis = durationMs,
                playbackSpeed = speed,
                useDetails = AppSettings.discordUseDetails.value,
                status = AppSettings.discordStatus.value,
                button1Text = AppSettings.discordButton1Text.value,
                button1Visible = AppSettings.discordButton1Visible.value,
                button2Text = AppSettings.discordButton2Text.value,
                button2Visible = AppSettings.discordButton2Visible.value,
                activityType = AppSettings.discordActivityType.value,
                activityName = AppSettings.discordActivityName.value,
                audioQuality = audioQuality,
            ).onFailure {
                TrackLog.d("Ciel", "Discord presence failed: ${it.message}", about = song.videoId)
            }
        }
    }

    private fun clearDiscordPresence() {
        val rpc = discordRpc ?: return
        if (!discordPresenceUp) return
        discordPresenceUp = false
        discordUpdateJob?.cancel()
        discordUpdateJob = scope.launch(Dispatchers.IO) {
            runCatching { rpc.close() }
        }
    }

    private fun submitListenBrainzFinished(song: Song, startMs: Long, durationMs: Long?) {
        val lbEnabled = AppSettings.scrobblingAvailable && AppSettings.listenBrainzEnabled.value
        val lbToken = AppSettings.listenBrainzToken.value
        if (!lbEnabled || lbToken.isBlank()) return
        val endMs = System.currentTimeMillis()
        scope.launch {
            ScrobbleRetry.submitListenBrainz(
                song = song,
                startMs = startMs,
                endMs = endMs,
                durationMs = durationMs,
                primaryArtistOnly = AppSettings.listenBrainzPrimaryArtistOnly.value,
            )
        }
    }

    private fun submitListenBrainzPlayingNow(song: Song, positionMs: Long, durationMs: Long?) {
        val lbEnabled = AppSettings.scrobblingAvailable && AppSettings.listenBrainzEnabled.value
        val lbToken = AppSettings.listenBrainzToken.value
        if (!lbEnabled || lbToken.isBlank()) return
        scope.launch {
            ListenBrainzManager.submitPlayingNow(lbToken, song, positionMs, durationMs, AppSettings.listenBrainzPrimaryArtistOnly.value)
        }
    }

    private fun submitResonanceFinished(song: Song, startMs: Long, durationMs: Long?) {
        if (!isResonanceScrobbling()) return
        val endMs = System.currentTimeMillis()
        scope.launch {
            ScrobbleRetry.submitResonance(
                song = song,
                startMs = startMs,
                endMs = endMs,
                durationMs = durationMs,
                primaryArtistOnly = AppSettings.resonancePrimaryArtistOnly.value,
            )
        }
    }

    private fun submitResonancePlayingNow(song: Song, positionMs: Long, durationMs: Long?) {
        if (!isResonanceScrobbling()) return
        val server = AppSettings.resonanceServer.value
        val username = AppSettings.resonanceUsername.value
        val apiKey = AppSettings.resonanceApiKey.value
        scope.launch {
            ResonanceManager.submitPlayingNow(
                server,
                username,
                apiKey,
                song,
                positionMs,
                durationMs,
                AppSettings.resonancePrimaryArtistOnly.value,
            )
        }
        scheduleResonanceThreshold(song, positionMs, durationMs)
    }

    private fun scheduleResonanceThreshold(song: Song, positionMs: Long, durationMs: Long?) {
        if (!isResonanceScrobbling()) return
        if (resonanceAlreadyCounted(listenBrainzStartMs)) return
        resonanceThresholdJob?.cancel()
        val thresholdMs =
            ResonanceManager.thresholdMs(
                durationMs ?: 0L,
                AppSettings.resonanceThresholdPercent.value,
            )
        if (thresholdMs < 0) {
            resonanceThresholdJob =
                scope.launch {
                    delay(RESONANCE_THRESHOLD_RETRY_MS)
                    val current = player?.currentMediaItem?.toSong() ?: return@launch
                    if (current.videoId != song.videoId) return@launch
                    scheduleResonanceThreshold(
                        current,
                        player?.currentPosition ?: 0L,
                        player?.duration?.takeIf { it > 0 },
                    )
                }
            return
        }
        val remaining = thresholdMs - positionMs.coerceAtLeast(0L)
        if (remaining <= 0) {
            fireResonanceThreshold(song)
            return
        }
        resonanceThresholdJob =
            scope.launch {
                delay(remaining)
                val current = player?.currentMediaItem?.toSong()
                val pos = player?.currentPosition ?: 0L
                if (current?.videoId == song.videoId && pos >= thresholdMs) {
                    fireResonanceThreshold(song)
                } else if (current?.videoId == song.videoId) {
                    scheduleResonanceThreshold(song, pos, player?.duration?.takeIf { it > 0 })
                }
            }
    }

    private fun fireResonanceThreshold(song: Song) {
        val startMs = listenBrainzStartMs
        if (startMs <= 0L || resonanceAlreadyCounted(startMs)) return
        resonanceCountedStartMs = startMs
        submitResonanceFinished(song, startMs, listenBrainzDurationMs)
    }

    private fun isResonanceScrobbling(): Boolean =
        AppSettings.scrobblingAvailable &&
            AppSettings.resonanceEnabled.value &&
            ResonanceManager.isConfigured(
                AppSettings.resonanceServer.value,
                AppSettings.resonanceUsername.value,
                AppSettings.resonanceApiKey.value,
            )

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession? =
        mediaSession

    override fun onTaskRemoved(rootIntent: Intent?) {
        super.onTaskRemoved(rootIntent)
        if (AppSettings.stopOnTaskRemoved.value) {
            crossfade?.cancelAutoMixVisual()
            if (castPlayback.active) CastController.disconnect(resumeHere = false)
            eachPlayer { it.stop() }
            stopSelf()
        }
    }


    override fun onDestroy() {
        runCatching { unregisterReceiver(carConnectionReceiver) }
        crossfade?.cancelAutoMixVisual()
        invalidateQueueUndo()
        queueUndoRestoreBatch = null
        queueUndoMutationSettled = null
        CastController.detach(castPlayback)
        castPlayback.release()
        closeAudioEffectSession()
        bluetoothTracker.stop()
        audioManager?.unregisterAudioDeviceCallback(outputDeviceCallback)
        partySync?.stop()
        partySync = null
        player?.let {
            saveQueueSnapshot(it)
            savePlaybackState(it)
        }
        publishWidgetState(playing = false)
        lyricsTickerJob?.cancel()
        lyricsTickerJob = null
        serviceLyricsJob?.cancel()
        serviceLyricsJob = null
        serviceLyrics = null
        cancelPrefetch()
        trackAnalyzer.release()
        loudnessRetryJob?.cancel()
        PlaybackTracker.onPlaybackFinished(
            player?.currentPosition?.div(1000) ?: lastPositionSeconds,
        )
        val lastSong = listenBrainzSong
        if (lastSong != null && listenBrainzStartMs > 0L) {
            val lbEnabled =
                AppSettings.scrobblingAvailable && AppSettings.listenBrainzEnabled.value
            val lbToken = AppSettings.listenBrainzToken.value
            if (lbEnabled && lbToken.isNotBlank()) {
                val lastStart = listenBrainzStartMs
                val lastDuration = player?.duration?.takeIf { it > 0 }
                CoroutineScope(Dispatchers.IO).launch {
                    ScrobbleRetry.submitListenBrainz(
                        song = lastSong,
                        startMs = lastStart,
                        endMs = System.currentTimeMillis(),
                        durationMs = lastDuration,
                        primaryArtistOnly = AppSettings.listenBrainzPrimaryArtistOnly.value,
                    )
                }
            }
            if (AppSettings.scrobblingAvailable && AppSettings.resonanceEnabled.value &&
                ResonanceManager.isConfigured(
                    AppSettings.resonanceServer.value,
                    AppSettings.resonanceUsername.value,
                    AppSettings.resonanceApiKey.value,
                ) &&
                !resonanceAlreadyCounted(listenBrainzStartMs) &&
                (player?.currentPosition ?: 0L) >= ResonanceManager.thresholdMs(
                    player?.duration?.takeIf { it > 0 } ?: 0L,
                    AppSettings.resonanceThresholdPercent.value,
                )
            ) {
                val lastStart = listenBrainzStartMs
                val lastDuration = player?.duration?.takeIf { it > 0 }
                CoroutineScope(Dispatchers.IO).launch {
                    ScrobbleRetry.submitResonance(
                        song = lastSong,
                        startMs = lastStart,
                        endMs = System.currentTimeMillis(),
                        durationMs = lastDuration,
                        primaryArtistOnly = AppSettings.resonancePrimaryArtistOnly.value,
                    )
                }
            }
        }
        scrobbleManager?.destroy()
        scrobbleManager = null
        resonanceThresholdJob?.cancel()
        resonanceThresholdJob = null
        ListeningRecorder.onStopped()
        discordRpc?.let { rpc ->
            discordRpc = null
            val wasUp = discordPresenceUp
            discordPresenceUp = false
            CoroutineScope(Dispatchers.IO).launch {
                withTimeoutOrNull(DISCORD_TEARDOWN_TIMEOUT_MS) {
                    if (wasUp) runCatching { rpc.close() }
                }
                runCatching { rpc.closeRPC() }
            }
        }
        scope.cancel()
        QueueShuffle.isCrossfadeTransitioning = null
        crossfade?.release()
        crossfade = null
        mediaSession?.release()
        mediaSession = null
        if (StableSessionPlayer.running === sessionFacade) StableSessionPlayer.running = null
        player?.removeListener(playbackListener)
        player?.removeAnalyticsListener(formatListener)
        player?.release()
        player = null
        spare?.release()
        spare = null
        AudioOutputStatus.reset()
        NerdStats.forgetLastSession()
        localBitrateCache.clear()
        measuredBitrateCache.clear()
        super.onDestroy()
    }

    private fun loadLyricsForCurrentTrack() {
        val currentSong = player?.currentMediaItem?.toSong() ?: run {
            serviceLyrics = null
            stopLyricsTicker()
            return
        }

        if (!AppSettings.syncedLyrics.value) {
            serviceLyrics = null
            stopLyricsTicker()
            return
        }

        val trackDurationMs = (player?.duration ?: 0L).takeIf { it > 0 } ?: 0L

        serviceLyricsJob?.cancel()
        serviceLyricsJob = scope.launch(Dispatchers.IO) {
            val localUri = currentSong.localUri
            val embedded = localUri?.let { EmbeddedLyrics.forUri(this@PlaybackService, it) }
            var lines: List<LyricLine>? = embedded?.takeIf(EmbeddedLyrics::isSynced)
            if (lines == null) {
                val found = LyricsRepository.lyrics(
                    videoId = currentSong.videoId,
                    title = currentSong.title,
                    artist = currentSong.artist,
                    durationMs = trackDurationMs,
                    album = currentSong.albumName,
                    sources = AppSettings.lyricsSources.value,
                    order = AppSettings.lyricsSourceOrder.value,
                    prioritizeSyllableSync = AppSettings.prioritizeSyllableSync.value,
                )
                lines = found?.lines?.takeIf(EmbeddedLyrics::isSynced) ?: embedded ?: found?.lines
            }
            withContext(Dispatchers.Main) {
                serviceLyrics = lines
                serviceLyricsFor = currentSong.videoId
                updateLyricSubtitle()
            }
        }
    }

    private fun startLyricsTicker() {
        if (lyricsTickerJob?.isActive == true) return
        lyricsTickerJob = scope.launch(Dispatchers.Main) {
            while (isActive) {
                updateLyricSubtitle()
                delay(500L)
            }
        }
    }

    private fun stopLyricsTicker() {
        lyricsTickerJob?.cancel()
        lyricsTickerJob = null
        updateLyricSubtitle()
    }

    private fun updateLyricSubtitle() {
        val exoPlayer = player ?: return
        val currentSong = exoPlayer.currentMediaItem?.toSong() ?: return
        val lines = serviceLyrics?.takeIf { serviceLyricsFor == currentSong.videoId }
        val pos = crossfade?.loopPositionMs() ?: exoPlayer.currentPosition
        val subtitleText = if (!inCar && lines != null && lines.isNotEmpty() && AppSettings.syncedLyrics.value) {
            val idx = lines.indexOfLast { it.timeMs <= pos }
            val currentLine = lines.getOrNull(idx)
            if (currentLine != null && !currentLine.isGap && currentLine.text.isNotBlank()) {
                "♪ ${currentLine.text}"
            } else {
                currentSong.artist
            }
        } else {
            currentSong.artist
        }

        val wanted = MediaMetadata.Builder()
            .setTitle(currentSong.playbackSource)
            .setSubtitle(subtitleText)
            .build()
        if (subtitleText != lastPublishedSubtitle || exoPlayer.playlistMetadata != wanted) {
            lastPublishedSubtitle = subtitleText
            exoPlayer.playlistMetadata = wanted
        }
    }

    private class SessionPlayer(
        player: Player,
        private val crossfade: CrossfadeController,
        private val onUserIntent: () -> Unit,
        private val onManualPlaybackState: (Boolean) -> Unit = {},
        private val deferPlayToParty: () -> Boolean,
        private val lockedTransport: (Boolean) -> Boolean,
        private val cast: RemoteSpeaker,
        private val onQueueUndoRouteChanged: () -> Unit,
        private val onShuffleRequest: () -> Unit,
        private val onLockedRefusal: () -> Unit,
        private val getSubtitle: () -> String?,
    ) : ForwardingPlayer(player), CastSink {

        private val listeners = CopyOnWriteArraySet<Player.Listener>()
        private var reportedPlayWhenReady = false
        private var reportedPlaybackState = Player.STATE_IDLE
        private var reportedIsPlaying = false

        init {
            cast.sink = this
        }

        private companion object {
            val CAST_DEVICE: DeviceInfo = DeviceInfo.Builder(DeviceInfo.PLAYBACK_TYPE_REMOTE)
                .setMinVolume(0)
                .setMaxVolume(100)
                .build()

            const val VOLUME_STEP = 0.05f

            val DAC_DEVICE: DeviceInfo = DeviceInfo.Builder(DeviceInfo.PLAYBACK_TYPE_REMOTE)
                .setMinVolume(0)
                .setMaxVolume(100)
                .build()

            val DEVICE_VOLUME_COMMANDS = intArrayOf(
                Player.COMMAND_GET_DEVICE_VOLUME,
                Player.COMMAND_SET_DEVICE_VOLUME,
                Player.COMMAND_SET_DEVICE_VOLUME_WITH_FLAGS,
                Player.COMMAND_ADJUST_DEVICE_VOLUME,
                Player.COMMAND_ADJUST_DEVICE_VOLUME_WITH_FLAGS,
            )
        }

        private val dac: Boolean get() = !cast.active && DacVolume.level.value != null

        private fun dacVolume(): Int = ((DacVolume.level.value ?: 0f) * 100).roundToInt()

        private val hasRemoteVolume: Boolean get() = cast.active || dac

        override fun getAvailableCommands(): Player.Commands =
            if (hasRemoteVolume) super.getAvailableCommands().buildUpon().addAll(*DEVICE_VOLUME_COMMANDS).build()
            else super.getAvailableCommands()

        override fun isCommandAvailable(command: Int): Boolean =
            (hasRemoteVolume && command in DEVICE_VOLUME_COMMANDS) || super.isCommandAvailable(command)

        fun onDacVolumeChanged(routeChanged: Boolean) {
            if (cast.active) return
            if (routeChanged) {
                onRemoteRouteChanged()
            } else {
                onRemoteVolumeChanged()
            }
        }

        override fun addListener(listener: Player.Listener) {
            listeners += listener
            super.addListener(listener)
        }

        override fun removeListener(listener: Player.Listener) {
            listeners -= listener
            super.removeListener(listener)
        }

        override fun getPlayWhenReady() = if (cast.active) cast.playWhenReady else super.getPlayWhenReady()

        override fun isPlaying() = if (cast.active) cast.isPlaying else super.isPlaying()

        override fun getPlaybackState() = if (cast.active) cast.playbackState else super.getPlaybackState()

        override fun getCurrentPosition() =
            if (cast.active) cast.positionMs else crossfade.loopPositionMs() ?: super.getCurrentPosition()

        override fun getContentPosition() =
            if (cast.active) cast.positionMs else crossfade.loopPositionMs() ?: super.getContentPosition()

        private var lastMixPositionMs = C.TIME_UNSET

        fun announceMixPosition(wrapped: Boolean) {
            val now = currentPosition
            val before = if (wrapped && lastMixPositionMs != C.TIME_UNSET) lastMixPositionMs else (now - 1).coerceAtLeast(0L)
            lastMixPositionMs = now
            fun info(position: Long) = Player.PositionInfo(
                null,
                currentMediaItemIndex,
                currentMediaItem,
                null,
                currentPeriodIndex,
                position,
                position,
                C.INDEX_UNSET,
                C.INDEX_UNSET,
            )
            val old = info(before)
            val new = info(now)
            listeners.forEach { it.onPositionDiscontinuity(old, new, Player.DISCONTINUITY_REASON_INTERNAL) }
            val events = Player.Events(FlagSet.Builder().add(Player.EVENT_POSITION_DISCONTINUITY).build())
            listeners.forEach { it.onEvents(this, events) }
        }

        override fun getBufferedPosition() = if (cast.active) cast.positionMs else super.getBufferedPosition()

        override fun getContentBufferedPosition() =
            if (cast.active) cast.positionMs else super.getContentBufferedPosition()

        override fun getDuration(): Long =
            if (cast.active && cast.durationMs != C.TIME_UNSET) cast.durationMs else super.getDuration()

        override fun getContentDuration(): Long =
            if (cast.active && cast.durationMs != C.TIME_UNSET) cast.durationMs else super.getContentDuration()

        override fun getDeviceInfo(): DeviceInfo = when {
            cast.active -> CAST_DEVICE
            dac -> DAC_DEVICE
            else -> super.getDeviceInfo()
        }

        override fun getDeviceVolume(): Int = when {
            cast.active -> cast.deviceVolume
            dac -> dacVolume()
            else -> super.getDeviceVolume()
        }

        override fun isDeviceMuted(): Boolean = if (cast.active || dac) false else super.isDeviceMuted()

        override fun setDeviceVolume(volume: Int, flags: Int) {
            when {
                cast.active -> cast.setVolume(volume / 100f)
                dac -> DacVolume.set(volume / 100f)
                else -> super.setDeviceVolume(volume, flags)
            }
        }

        @Suppress("DEPRECATION")
        override fun setDeviceVolume(volume: Int) {
            when {
                cast.active -> cast.setVolume(volume / 100f)
                dac -> DacVolume.set(volume / 100f)
                else -> super.setDeviceVolume(volume)
            }
        }

        override fun increaseDeviceVolume(flags: Int) {
            when {
                cast.active -> nudgeReceiverVolume(+VOLUME_STEP)
                dac -> DacVolume.step(+1)
                else -> super.increaseDeviceVolume(flags)
            }
        }

        @Suppress("DEPRECATION")
        override fun increaseDeviceVolume() {
            when {
                cast.active -> nudgeReceiverVolume(+VOLUME_STEP)
                dac -> DacVolume.step(+1)
                else -> super.increaseDeviceVolume()
            }
        }

        override fun decreaseDeviceVolume(flags: Int) {
            when {
                cast.active -> nudgeReceiverVolume(-VOLUME_STEP)
                dac -> DacVolume.step(-1)
                else -> super.decreaseDeviceVolume(flags)
            }
        }

        @Suppress("DEPRECATION")
        override fun decreaseDeviceVolume() {
            when {
                cast.active -> nudgeReceiverVolume(-VOLUME_STEP)
                dac -> DacVolume.step(-1)
                else -> super.decreaseDeviceVolume()
            }
        }

        override fun setDeviceMuted(muted: Boolean, flags: Int) {
            if (!cast.active && !dac) super.setDeviceMuted(muted, flags)
        }

        @Suppress("DEPRECATION")
        override fun setDeviceMuted(muted: Boolean) {
            if (!cast.active && !dac) super.setDeviceMuted(muted)
        }

        private fun nudgeReceiverVolume(delta: Float) =
            cast.setVolume(cast.deviceVolume / 100f + delta)

        override fun onRemotePlaybackChanged() {
            val flags = FlagSet.Builder()
            val playWhenReady = getPlayWhenReady()
            val state = getPlaybackState()
            val playing = isPlaying()
            if (playWhenReady != reportedPlayWhenReady) {
                reportedPlayWhenReady = playWhenReady
                flags.add(Player.EVENT_PLAY_WHEN_READY_CHANGED)
                listeners.forEach {
                    it.onPlayWhenReadyChanged(playWhenReady, Player.PLAY_WHEN_READY_CHANGE_REASON_REMOTE)
                }
            }
            if (state != reportedPlaybackState) {
                reportedPlaybackState = state
                flags.add(Player.EVENT_PLAYBACK_STATE_CHANGED)
                listeners.forEach { it.onPlaybackStateChanged(state) }
            }
            if (playing != reportedIsPlaying) {
                reportedIsPlaying = playing
                flags.add(Player.EVENT_IS_PLAYING_CHANGED)
                listeners.forEach { it.onIsPlayingChanged(playing) }
            }
            flags.add(Player.EVENT_POSITION_DISCONTINUITY)
            val position = Player.PositionInfo(
                null,
                currentMediaItemIndex,
                currentMediaItem,
                null,
                currentPeriodIndex,
                currentPosition,
                contentPosition,
                C.INDEX_UNSET,
                C.INDEX_UNSET,
            )
            listeners.forEach {
                it.onPositionDiscontinuity(position, position, Player.DISCONTINUITY_REASON_INTERNAL)
            }
            val events = Player.Events(flags.build())
            listeners.forEach { it.onEvents(this, events) }
        }

        override fun onRemoteRouteChanged() {
            onQueueUndoRouteChanged()
            val commands = availableCommands
            listeners.forEach { it.onAvailableCommandsChanged(commands) }
            val info = getDeviceInfo()
            listeners.forEach { it.onDeviceInfoChanged(info) }
            val events = Player.Events(
                FlagSet.Builder()
                    .add(Player.EVENT_AVAILABLE_COMMANDS_CHANGED)
                    .add(Player.EVENT_DEVICE_INFO_CHANGED)
                    .build()
            )
            listeners.forEach { it.onEvents(this, events) }
            onRemoteVolumeChanged()
        }

        override fun onRemoteVolumeChanged() {
            val volume = getDeviceVolume()
            val muted = isDeviceMuted()
            listeners.forEach { it.onDeviceVolumeChanged(volume, muted) }
            val events = Player.Events(FlagSet.Builder().add(Player.EVENT_DEVICE_VOLUME_CHANGED).build())
            listeners.forEach { it.onEvents(this, events) }
        }

        private fun castPrevious() {
            if (cast.positionMs > wrappedPlayer.maxSeekToPreviousPosition || !wrappedPlayer.hasPreviousMediaItem()) {
                cast.seekTo(0L)
            } else {
                wrappedPlayer.seekToPreviousMediaItem()
            }
        }

        private fun locked(): Boolean = ListenTogether.state.value.controlsLocked

        private fun refused(): Boolean = locked().also { if (it) onLockedRefusal() }

        private fun explainLockedPlay() {
            if (locked() && !ListenTogether.state.value.playback.isPlaying) onLockedRefusal()
        }

        override fun play() {
            if (lockedTransport(true)) {
                explainLockedPlay()
                return
            }
            onUserIntent()
            onManualPlaybackState(true)
            if (deferPlayToParty()) return
            if (cast.active) {
                cast.play()
                return
            }
            super.play()
        }

        override fun pause() {
            if (lockedTransport(false)) return
            onAutoMixInterruptingIntent()
            onManualPlaybackState(false)
            if (cast.active) {
                cast.pause()
                return
            }
            super.pause()
        }

        override fun stop() {
            crossfade.cancelAutoMixVisual()
            if (locked()) { super.stop(); return }
            onUserIntent()
            onManualPlaybackState(false)
            super.stop()
        }

        override fun setShuffleModeEnabled(shuffleModeEnabled: Boolean) {
            if (shuffleModeEnabled != QueueShuffle.enabled.value) onShuffleRequest()
        }

        override fun getShuffleModeEnabled(): Boolean = QueueShuffle.enabled.value

        fun onShuffleChanged(enabled: Boolean) {
            listeners.forEach { it.onShuffleModeEnabledChanged(enabled) }
            val events = Player.Events(FlagSet.Builder().add(Player.EVENT_SHUFFLE_MODE_ENABLED_CHANGED).build())
            listeners.forEach { it.onEvents(this, events) }
        }

        override fun setPlayWhenReady(playWhenReady: Boolean) {
            if (lockedTransport(playWhenReady)) {
                if (playWhenReady) explainLockedPlay()
                return
            }
            if (playWhenReady) onUserIntent() else onAutoMixInterruptingIntent()
            onManualPlaybackState(playWhenReady)
            if (playWhenReady && deferPlayToParty()) return
            if (cast.active) {
                if (playWhenReady) cast.play() else cast.pause()
                return
            }
            super.setPlayWhenReady(playWhenReady)
        }

        private fun onAutoMixInterruptingIntent() {
            crossfade.cancelAutoMixVisual()
            onUserIntent()
        }

        override fun seekTo(positionMs: Long) {
            if (refused()) return
            onAutoMixInterruptingIntent()
            if (cast.active) {
                cast.seekTo(positionMs)
                return
            }
            super.seekTo(positionMs)
        }

        override fun seekBack() {
            if (refused()) return
            onAutoMixInterruptingIntent()
            if (cast.active) {
                cast.seekTo(cast.positionMs - seekBackIncrement)
                return
            }
            super.seekBack()
        }

        override fun seekForward() {
            if (refused()) return
            onAutoMixInterruptingIntent()
            if (cast.active) {
                cast.seekTo(cast.positionMs + seekForwardIncrement)
                return
            }
            super.seekForward()
        }

        override fun seekToPrevious() {
            if (refused()) return
            onAutoMixInterruptingIntent()
            if (cast.active) {
                castPrevious()
                return
            }
            super.seekToPrevious()
        }

        override fun seekToDefaultPosition() {
            if (refused()) return
            onAutoMixInterruptingIntent()
            if (cast.active) {
                cast.seekTo(0L)
                return
            }
            super.seekToDefaultPosition()
        }

        override fun seekToDefaultPosition(mediaItemIndex: Int) {
            if (refused()) return
            onAutoMixInterruptingIntent()
            super.seekToDefaultPosition(mediaItemIndex)
        }

        override fun setMediaItems(mediaItems: List<MediaItem>, resetPosition: Boolean) {
            if (refused()) return
            onAutoMixInterruptingIntent()
            super.setMediaItems(mediaItems, resetPosition)
        }

        override fun setMediaItems(
            mediaItems: List<MediaItem>,
            startIndex: Int,
            startPositionMs: Long,
        ) {
            if (refused()) return
            onAutoMixInterruptingIntent()
            super.setMediaItems(mediaItems, startIndex, startPositionMs)
        }

        override fun addMediaItems(index: Int, mediaItems: List<MediaItem>) {
            if (refused()) return
            onAutoMixInterruptingIntent()
            super.addMediaItems(index, mediaItems)
        }

        override fun addMediaItems(mediaItems: List<MediaItem>) {
            if (refused()) return
            onAutoMixInterruptingIntent()
            super.addMediaItems(mediaItems)
        }

        override fun removeMediaItem(index: Int) {
            if (refused()) return
            onAutoMixInterruptingIntent()
            super.removeMediaItem(index)
        }

        override fun removeMediaItems(fromIndex: Int, toIndex: Int) {
            if (refused()) return
            onAutoMixInterruptingIntent()
            super.removeMediaItems(fromIndex, toIndex)
        }

        override fun moveMediaItem(currentIndex: Int, newIndex: Int) {
            if (refused()) return
            onAutoMixInterruptingIntent()
            super.moveMediaItem(currentIndex, newIndex)
        }

        override fun moveMediaItems(fromIndex: Int, toIndex: Int, newIndex: Int) {
            if (refused()) return
            onAutoMixInterruptingIntent()
            super.moveMediaItems(fromIndex, toIndex, newIndex)
        }

        override fun replaceMediaItems(
            fromIndex: Int,
            toIndex: Int,
            mediaItems: List<MediaItem>,
        ) {
            if (refused()) return
            onAutoMixInterruptingIntent()
            super.replaceMediaItems(fromIndex, toIndex, mediaItems)
        }

        override fun clearMediaItems() {
            if (refused()) return
            onAutoMixInterruptingIntent()
            super.clearMediaItems()
        }

        override fun getMediaMetadata(): MediaMetadata {
            val base = wrappedPlayer.mediaMetadata
            val subtitle = getSubtitle()?.takeIf { wrappedPlayer.currentMediaItem != null }
            return if (!subtitle.isNullOrBlank()) {
                base.buildUpon().setSubtitle(subtitle).build()
            } else {
                base
            }
        }

        override fun seekTo(mediaItemIndex: Int, positionMs: Long) {
            if (refused()) return
            onUserIntent()
            crossfade.onSkipRequested()
            if (mediaItemIndex !in 0 until wrappedPlayer.mediaItemCount) return
            if (cast.active && mediaItemIndex == wrappedPlayer.currentMediaItemIndex) {
                cast.seekTo(positionMs)
                return
            }
            if (mediaItemIndex <= wrappedPlayer.currentMediaItemIndex) {
                wrappedPlayer.seekTo(mediaItemIndex, positionMs)
                return
            }
            QueueCoordinator.jumpToQueueItem(
                wrappedPlayer,
                mediaItemIndex,
                positionMs = positionMs,
                play = false,
            )
        }

        fun replayFromHistory(index: Int): Boolean {
            if (refused()) return false
            if (index !in 0 until wrappedPlayer.currentMediaItemIndex) return false
            onUserIntent()
            crossfade.onSkipRequested()
            return QueueCoordinator.replayFromHistory(wrappedPlayer, index)
        }

        override fun seekToPreviousMediaItem() {
            if (refused()) return
            onUserIntent()
            crossfade.onSkipRequested()
            if (cast.active) {
                castPrevious()
                return
            }
            wrappedPlayer.seekToPrevious()
        }

        override fun seekToNextMediaItem() {
            if (refused()) return
            onUserIntent()
            crossfade.onSkipRequested()
            wrappedPlayer.seekToNextMediaItem()
        }

        override fun seekToNext() {
            if (refused()) return
            onUserIntent()
            crossfade.onSkipRequested()
            wrappedPlayer.seekToNext()
        }
    }

    private inner class MediaLibraryCallback : MediaLibrarySession.Callback {

        override fun onPlayerInteractionFinished(
            session: MediaSession,
            controllerInfo: MediaSession.ControllerInfo,
            playerCommands: Player.Commands,
        ) {
            if (playerCommands.contains(Player.COMMAND_SEEK_TO_MEDIA_ITEM) &&
                (session.isAutoCompanionController(controllerInfo) || session.isAutomotiveController(controllerInfo)) &&
                !session.player.playWhenReady
            ) {
                session.player.play()
            }
        }

        override fun onConnect(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
        ): MediaSession.ConnectionResult {
            if (!isControllerAllowed(
                    packageName = controller.packageName,
                    ownPackage = packageName,
                    trusted = controller.isTrusted,
                    automotive = session.isAutomotiveController(controller),
                    autoCompanion = session.isAutoCompanionController(controller),
                    mediaControlGranted = holdsMediaControlGrant(controller),
                )
            ) {
                return MediaSession.ConnectionResult.reject()
            }
            val sessionCommands = MediaSession.ConnectionResult.DEFAULT_SESSION_AND_LIBRARY_COMMANDS
                .buildUpon()
                .add(favoriteCommand)
                .add(boundedContextCommand)
                .add(clearBoundedContextCommand)
                .add(autoplayCommand)
                .add(shuffleCommand)
                .add(startStationCommand)
                .add(partyStartCommand)
                .add(partyLeaveCommand)
                .add(revertToOriginalCommand)
                .add(swapToVersionCommand)
                .add(beginRadioQueueCommand)
                .add(commitRadioQueueCommand)
                .add(upgradeQualityCommand)
                .add(swapVersionCommand)
                .add(queueDragCommand)
                .add(queueMoveToUserCommand)
                .add(queueReplayHistoryCommand)
                .add(queueRemoveUndoCommand)
                .add(queueRemoveEntriesUndoCommand)
                .add(queueClearUndoCommand)
                .add(queueUndoCommand)
                .build()
            return MediaSession.ConnectionResult.AcceptedResultBuilder(session, controller)
                .setAvailablePlayerCommands(MediaSession.ConnectionResult.DEFAULT_PLAYER_COMMANDS)
                .setAvailableSessionCommands(sessionCommands)
                .build()
        }

        override fun onCustomCommand(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            customCommand: SessionCommand,
            args: Bundle,
        ): ListenableFuture<SessionResult> {
            when (customCommand.customAction) {
                ACTION_QUEUE_REMOVE_WITH_UNDO, ACTION_QUEUE_REMOVE_ENTRIES_WITH_UNDO,
                ACTION_QUEUE_CLEAR_WITH_UNDO, ACTION_QUEUE_UNDO -> {
                    val editArgs = Bundle(args)
                    return scope.future {
                        queueMoveMutex.withLock {
                            val success = when (customCommand.customAction) {
                                ACTION_QUEUE_UNDO -> undoQueueEdit(editArgs)
                                ACTION_QUEUE_REMOVE_ENTRIES_WITH_UNDO ->
                                    removeQueueEntriesWithUndo(editArgs)
                                else -> removeQueueWithUndo(
                                    editArgs,
                                    customCommand.customAction == ACTION_QUEUE_CLEAR_WITH_UNDO,
                                )
                            }
                            SessionResult(if (success) SessionResult.RESULT_SUCCESS else SessionError.ERROR_INVALID_STATE)
                        }
                    }
                }
                ACTION_QUEUE_MOVE_TO_USER -> {
                    val moveArgs = Bundle(args)
                    return scope.future {
                        queueMoveMutex.withLock {
                            SessionResult(
                                if (moveQueueEntryToUser(moveArgs)) SessionResult.RESULT_SUCCESS
                                else SessionError.ERROR_INVALID_STATE,
                            )
                        }
                    }
                }
                ACTION_QUEUE_REPLAY_HISTORY -> {
                    val replayArgs = Bundle(args)
                    return scope.future {
                        queueMoveMutex.withLock {
                            SessionResult(
                                if (replayFromHistory(replayArgs)) SessionResult.RESULT_SUCCESS
                                else SessionError.ERROR_INVALID_STATE,
                            )
                        }
                    }
                }
                ACTION_START_BOUNDED_CONTEXT -> startBoundedContext(args)
                ACTION_CLEAR_BOUNDED_CONTEXT -> clearBoundedContext()
                ACTION_TOGGLE_AUTOPLAY -> toggleAutoplayFromNotification()
                ACTION_TOGGLE_SHUFFLE -> toggleShuffleFromSession()
                ACTION_START_STATION -> startStationFromSession()
                ACTION_PARTY_START -> startPartyFromCar()
                ACTION_PARTY_LEAVE -> leavePartyFromCar()
                ACTION_REVERT_TO_ORIGINAL -> revertCurrentToOriginal()
                ACTION_SWAP_TO_VERSION -> swapCurrentToVersion(args)
                ACTION_BEGIN_RADIO_QUEUE -> beginRadioQueue()
                ACTION_COMMIT_RADIO_QUEUE -> player?.let(::saveQueueSnapshotImmediately)
                ACTION_UPGRADE_QUALITY -> upgradeQualityNow()
                ACTION_SWAP_VERSION -> {
                    val bundle = args.getBundle(EXTRA_SWAP_MEDIA_ITEM)
                    if (bundle != null) {
                        val targetSong = songFromBundle(bundle)
                        if (targetSong.isVideo) {
                            MusicOnlyPlayback.keep(targetSong.videoId)
                        } else {
                            session.player.currentMediaItem?.mediaId?.let(MusicOnlyPlayback::letGo)
                        }
                        smoothSwapCurrentTrackVersion(targetSong.toMediaItem())
                    }
                }
                ACTION_QUEUE_DRAG -> {
                    if (args.getBoolean(EXTRA_QUEUE_DRAG_ACTIVE, false)) {
                        partySync?.beginQueueDrag()
                    } else {
                        partySync?.endQueueDrag()
                    }
                }
                ACTION_TOGGLE_FAVORITE -> session.player.currentMediaItem
                    ?.takeIf(::canLike)
                    ?.let { item ->
                        val song = item.toSong()
                        if (likedOnDevice(song)) {
                            OfflinePlaylists.toggleLike(song)
                        } else {
                            toggleFavoriteFromNotification(item.mediaId)
                        }
                    }
                else -> return Futures.immediateFuture(
                    SessionResult(SessionError.ERROR_NOT_SUPPORTED),
                )
            }
            return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
        }

        override fun onGetLibraryRoot(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            params: LibraryParams?,
        ): ListenableFuture<LibraryResult<MediaItem>> {
            val isRecent = params?.isRecent == true ||
                params?.extras?.getBoolean("android.service.media.extra.RECENT") == true ||
                params?.extras?.getBoolean("androidx.media.MediaBrowserCompat.EXTRA_RECENT") == true

            val rootId = if (isRecent) MEDIA_RESUME_ID else MEDIA_ROOT_ID
            (params?.extras?.getInt(MEDIA_ART_SIZE_HINT, 0)?.takeIf { it > 0 }
                ?: params?.extras?.getInt(AUTO_BROWSER_ICON_SIZE, 0)?.takeIf { it > 0 })?.let {
                CarArtwork.sizePx = it.coerceIn(NOTIFICATION_ART_PX, CarArtwork.MAX_SIZE_PX)
            }
            val rootExtras = buildContentStyleBundle(
                CONTENT_STYLE_GRID_ITEM_HINT_VALUE,
                CONTENT_STYLE_LIST_ITEM_HINT_VALUE,
            )
            val rootItem = MediaItem.Builder()
                .setMediaId(rootId)
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setTitle(getString(R.string.app_name))
                        .setIsBrowsable(true)
                        .setIsPlayable(false)
                        .setMediaType(MediaMetadata.MEDIA_TYPE_FOLDER_MIXED)
                        .setExtras(rootExtras)
                        .build(),
                )
                .build()
            val rootParams = LibraryParams.Builder()
                .setExtras(rootExtras)
                .setRecent(isRecent)
                .build()
            if (!isRecent) scope.launch(Dispatchers.IO) {
                try {
                    cachedHomeFeed()
                    cachedQuickPicksSongs()
                } catch (_: Exception) {}
            }

            return Futures.immediateFuture(LibraryResult.ofItem(rootItem, rootParams))
        }

        override fun onGetChildren(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            parentId: String,
            page: Int,
            pageSize: Int,
            params: LibraryParams?,
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> = scope.future(Dispatchers.IO) {
            val isGridFolder = parentId == MEDIA_ROOT_ID || parentId == MEDIA_PLAYLISTS_ID || parentId == MEDIA_PARTY_ID ||
                parseMoodMediaId(parentId) != null
            val items: List<MediaItem> = when (parentId) {
                MEDIA_ROOT_ID -> listOf(
                    createFolderItem(MEDIA_QUICK_PICKS_ID, getString(R.string.shelf_quick_picks), mediaType = MediaMetadata.MEDIA_TYPE_FOLDER_PLAYLISTS),
                    createFolderItem(MEDIA_RECENTS_ID, getString(R.string.shelf_recents), mediaType = MediaMetadata.MEDIA_TYPE_FOLDER_PLAYLISTS),
                    createFolderItem(MEDIA_LIKED_ID, getString(R.string.auto_liked), mediaType = MediaMetadata.MEDIA_TYPE_FOLDER_PLAYLISTS),
                    createFolderItem(MEDIA_MORE_ID, getString(R.string.library), mediaType = MediaMetadata.MEDIA_TYPE_FOLDER_MIXED),
                )
                MEDIA_MORE_ID -> listOfNotNull(
                    partyFolderItem(),
                    createFolderItem(MEDIA_PLAYLISTS_ID, getString(R.string.playlists), mediaType = MediaMetadata.MEDIA_TYPE_FOLDER_PLAYLISTS, isGrid = true),
                    createFolderItem(MEDIA_EXPLORE_ID, getString(R.string.explore), mediaType = MediaMetadata.MEDIA_TYPE_FOLDER_MIXED),
                    createFolderItem(MEDIA_DOWNLOADS_ID, getString(R.string.downloads), mediaType = MediaMetadata.MEDIA_TYPE_FOLDER_MIXED),
                    createFolderItem(MEDIA_LOCAL_MUSIC_ID, getString(R.string.local_music), mediaType = MediaMetadata.MEDIA_TYPE_FOLDER_MIXED),
                )
                MEDIA_PARTY_ID -> partyItems()
                MEDIA_PARTY_LISTENERS_ID -> if (ListenTogether.state.value.inParty) partyListeners()
                    else listOf(createInfoItem("msg:party_ended", getString(R.string.auto_party_ended)))
                MEDIA_EXPLORE_ID -> {
                    val sections = cachedExploreSections()
                    when {
                        sections == null -> listOf(loadFailedItem(parentId))
                        sections.none { it.items.isNotEmpty() } -> listOf(createInfoItem("msg:empty_explore", getString(R.string.nothing_to_explore)))
                        else -> sections.flatMap { section ->
                            section.items.map { mood ->
                                createFolderItem(moodMediaId(mood.browseId, mood.params), mood.title, mediaType = MediaMetadata.MEDIA_TYPE_FOLDER_PLAYLISTS, isGrid = true)
                                    .inGroup(section.title)
                            }
                        }
                    }
                }
                MEDIA_RESUME_ID -> listOfNotNull(resumeItem())
                MEDIA_RECENTS_ID -> if (app.ciel.haze.data.innertube.Innertube.identity == null) {
                    listOf(createLoginPromptItem()).also { promptSignIn() }
                } else {
                    val snapshot = snapshotRecents()
                    val songs = if (snapshot.isNotEmpty()) {
                        if (!isRecentsFresh()) {
                            refreshFolderInBackground(session, browser, parentId, params) {
                                cachedRecentsSongs()?.size ?: 0
                            }
                        }
                        snapshot
                    } else {
                        val asked = app.ciel.haze.data.innertube.Innertube.identity
                        cachedRecentsSongs() ?: if (asked != app.ciel.haze.data.innertube.Innertube.identity && app.ciel.haze.data.innertube.Innertube.identity != null) cachedRecentsSongs() else null
                    }
                    songs?.forEach { songCache[it.videoId] = it }
                    if (songs == null && app.ciel.haze.data.innertube.Innertube.identity == null) listOf(createLoginPromptItem()).also { promptSignIn() }
                    else if (songs == null) listOf(loadFailedItem(parentId)) else if (songs.isNotEmpty()) autoBrowseItems(songs, QueueSource(getString(R.string.shelf_recents), PlaybackSourceType.BROWSE, parentId)) else listOf(
                        createInfoItem(
                            "msg:empty_recents",
                            getString(R.string.auto_empty_recents_title),
                            getString(R.string.auto_empty_recents_subtitle),
                        ),
                    )
                }
                MEDIA_QUICK_PICKS_ID -> {
                    val snapshot = snapshotQuickPicks()
                    val songs = if (snapshot.isNotEmpty()) {
                        if (!isQuickPicksFresh()) {
                            refreshFolderInBackground(session, browser, parentId, params) {
                                cachedQuickPicksSongs()?.size ?: 0
                            }
                        }
                        snapshot
                    } else {
                        val asked = app.ciel.haze.data.innertube.Innertube.identity
                        val fetched = cachedQuickPicksSongs() ?: if (asked != app.ciel.haze.data.innertube.Innertube.identity) cachedQuickPicksSongs() else null
                        if (fetched == null) {
                            refreshFolderInBackground(session, browser, parentId, params) {
                                delay(FAILURE_MEMO_MS)
                                cachedQuickPicksSongs()?.size ?: 0
                            }
                        }
                        fetched.orEmpty().ifEmpty {
                            snapshotHome()?.shelves?.flatMap { it.items }
                                ?.mapNotNull { it.toSongOrNull() }
                                ?.distinctBy { it.videoId }
                                .orEmpty()
                        }.ifEmpty {
                            Downloads.getDownloadedSongs(this@PlaybackService).take(MAX_AUTO_PAGE_SIZE)
                        }
                    }
                    songs.forEach { songCache[it.videoId] = it }
                    if (songs.isNotEmpty()) autoBrowseItems(songs, QueueSource(getString(R.string.shelf_quick_picks), PlaybackSourceType.BROWSE, parentId)) else listOf(loadFailedItem(parentId))
                }
                MEDIA_LIKED_ID -> {
                    if (app.ciel.haze.data.innertube.Innertube.identity == null) {
                        listOf(createLoginPromptItem()).also { promptSignIn() }
                    } else {
                        val snapshot = snapshotLiked()
                        var page = cachedLikedPage
                        var pageCookie = cachedLikedCookie
                        val songs = if (snapshot.isNotEmpty()) {
                            if (!isLikedFresh()) {
                                refreshFolderInBackground(session, browser, parentId, params) {
                                    cachedLikedSongs()?.size ?: 0
                                }
                            }
                            snapshot
                        } else {
                            val asked = app.ciel.haze.data.innertube.Innertube.identity
                            (cachedLikedSongs() ?: if (asked != app.ciel.haze.data.innertube.Innertube.identity && app.ciel.haze.data.innertube.Innertube.identity != null) cachedLikedSongs() else null).also {
                                page = cachedLikedPage
                                pageCookie = cachedLikedCookie
                            }
                        }
                        songs?.forEach { songCache[it.videoId] = it }
                        if (songs == null && app.ciel.haze.data.innertube.Innertube.identity == null) {
                            listOf(createLoginPromptItem()).also { promptSignIn() }
                        } else if (songs == null) {
                            listOf(loadFailedItem(parentId))
                        } else if (songs.isNotEmpty()) {
                            if (pageCookie != app.ciel.haze.data.innertube.Innertube.identity) listOf(unavailableItem(parentId))
                            else autoBrowseItems(
                                page?.songs ?: songs,
                                QueueSource(getString(R.string.auto_liked), PlaybackSourceType.BROWSE, YtMusicRepository.LIKED_MUSIC),
                                page?.continuation,
                                pageCookie,
                                withShuffle = true,
                            )
                        } else {
                            listOf(
                                createInfoItem(
                                    "msg:empty_liked",
                                    getString(R.string.auto_empty_liked_title),
                                    getString(R.string.auto_empty_liked_subtitle),
                                ),
                            )
                        }
                    }
                }
                MEDIA_DOWNLOADS_ID -> {
                    val downloaded = Downloads.getDownloadedSongs(this@PlaybackService)
                    downloaded.forEach { songCache[it.videoId] = it }
                    if (downloaded.isNotEmpty()) autoBrowseItems(downloaded, QueueSource(getString(R.string.downloads), PlaybackSourceType.BROWSE, parentId), cookie = null, withShuffle = true) else listOf(
                        createInfoItem(
                            "msg:empty_downloads",
                            getString(R.string.auto_empty_offline_title),
                            getString(R.string.auto_empty_offline_subtitle),
                        ),
                    )
                }
                MEDIA_PLAYLISTS_ID -> {
                    if (app.ciel.haze.data.innertube.Innertube.identity == null) {
                        listOf(createLoginPromptItem()).also { promptSignIn() }
                    } else {
                        val snapshot = snapshotPlaylistCards()
                        val playlists = if (snapshot.isNotEmpty()) {
                            if (!isPlaylistsFresh()) {
                                refreshFolderInBackground(session, browser, parentId, params) {
                                    cachedPlaylistCards()?.size ?: 0
                                }
                            }
                            snapshot
                        } else {
                            val asked = app.ciel.haze.data.innertube.Innertube.identity
                            cachedPlaylistCards() ?: if (asked != app.ciel.haze.data.innertube.Innertube.identity && app.ciel.haze.data.innertube.Innertube.identity != null) cachedPlaylistCards() else null
                        }
                        if (playlists == null && app.ciel.haze.data.innertube.Innertube.identity == null) {
                            listOf(createLoginPromptItem()).also { promptSignIn() }
                        } else if (playlists == null) {
                            listOf(loadFailedItem(parentId))
                        } else if (playlists.any { !it.isLikedMusic() }) {
                            playlists.filterNot { it.isLikedMusic() }.map(::shelfToGridPlaylistItem)
                        } else {
                            listOf(createInfoItem("msg:empty_playlists", getString(R.string.auto_empty_playlists_title)))
                        }
                    }
                }
                MEDIA_LOCAL_MUSIC_ID -> {
                    val local = LocalMediaRepository.getLocalMusic(this@PlaybackService)
                    local.forEach { songCache[it.videoId] = it }
                    if (local.isNotEmpty()) {
                        autoBrowseItems(local, QueueSource(getString(R.string.local_music), PlaybackSourceType.BROWSE, parentId), cookie = null, withShuffle = true)
                    } else if (!LocalMediaRepository.hasStoragePermission(this@PlaybackService)) {
                        listOf(
                            createInfoItem(
                                "msg:local_permission",
                                getString(R.string.auto_local_permission_title),
                                getString(R.string.auto_local_permission_subtitle),
                            ),
                        )
                    } else {
                        listOf(
                            createInfoItem(
                                "msg:empty_local",
                                getString(R.string.no_local_audio_found),
                            ),
                        )
                    }
                }
                else -> {
                    when {
                        parseMoodMediaId(parentId) != null -> {
                            val (browseId, moodParams) = parseMoodMediaId(parentId)!!
                            val shelves = withTimeoutOrNull(4000L) { YtMusicRepository.moodGenreShelves(browseId, moodParams).getOrNull() }
                            val rows = shelves?.flatMap { shelf ->
                                shelf.items.filter { it.browseId != null }.map { shelfToGridPlaylistItem(it.copy(subtitle = "")).inGroup(shelf.title) }
                            }
                            when {
                                rows == null -> listOf(loadFailedItem(parentId))
                                rows.isEmpty() -> listOf(createInfoItem("msg:empty|$parentId", getString(R.string.nothing_to_explore)))
                                else -> rows
                            }
                        }
                        parentId.startsWith("playlist:") || parentId.startsWith("browse:") -> {
                            val id = parentId.substringAfter(':')
                            val browseId = if (parentId.startsWith("playlist:")) "VL$id" else id
                            val cookie = app.ciel.haze.data.innertube.Innertube.identity
                            val (songPage, artistName) = browsePage(id, browseId)
                            val rows = songPage?.let {
                                it.songs.forEach { song -> songCache[song.videoId] = song }
                                val source = QueueSource(
                                    artistName ?: it.header?.title ?: getString(R.string.playlists),
                                    PlaybackSourceType.BROWSE,
                                    browseId,
                                )
                                autoBrowseItems(it.songs, source, it.continuation, cookie, withShuffle = true).let { rows ->
                                    if (artistName == null) rows else rows.map { row ->
                                        val index = parseAutoBrowseRowId(row.mediaId)?.index
                                        index?.let { i -> row.onArtistPage(it.songs[i], artistName) } ?: row
                                    }
                                }
                            }
                            when {
                                rows == null -> listOf(loadFailedItem(parentId))
                                rows.isEmpty() -> listOf(
                                    createInfoItem(
                                        "msg:empty|$parentId",
                                        getString(if (parentId.startsWith("playlist:")) R.string.spotify_empty_tracks else R.string.no_results),
                                    ),
                                )
                                else -> rows
                            }
                        }
                        else -> {
                            val cachedSong = songCache[parentId]
                            if (cachedSong != null) {
                                listOf(cachedSong.toMediaItem())
                            } else {
                                listOf(unavailableItem(parentId))
                            }
                        }
                    }
                }
            }
            val returnParams = LibraryParams.Builder().setExtras(
                buildContentStyleBundle(
                    if (isGridFolder) CONTENT_STYLE_GRID_ITEM_HINT_VALUE else CONTENT_STYLE_LIST_ITEM_HINT_VALUE,
                    playableStyleFor(parentId),
                ),
            ).build()
            LibraryResult.ofItemList(ImmutableList.copyOf(paginate(items, page, pageSize).withInlineCovers().map { it.forCar() }), returnParams)
        }

        override fun onGetItem(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            mediaId: String,
        ): ListenableFuture<LibraryResult<MediaItem>> = scope.future(Dispatchers.IO) {
            if (mediaId.startsWith(AUTO_SHUFFLE_PREFIX)) {
                return@future LibraryResult.ofItem(shuffleRow(mediaId), null)
            }
            if (mediaId.startsWith("auto-browse:")) {
                val selection = runCatching { autoBrowseSelection(mediaId) }.getOrNull()
                if (selection != null) {
                    val (context, index) = selection
                    return@future LibraryResult.ofItem(
                        context.page.songs[index].toMediaItem().buildUpon().setMediaId(mediaId).build().forCar(), null,
                    )
                }
            }
            val item = when (mediaId) {
                MEDIA_ROOT_ID -> MediaItem.Builder()
                    .setMediaId(MEDIA_ROOT_ID)
                    .setMediaMetadata(
                        MediaMetadata.Builder()
                            .setTitle(getString(R.string.app_name))
                            .setIsBrowsable(true)
                            .setIsPlayable(false)
                            .setMediaType(MediaMetadata.MEDIA_TYPE_FOLDER_MIXED)
                            .build(),
                    ).build()
                MEDIA_RECENTS_ID -> createFolderItem(MEDIA_RECENTS_ID, getString(R.string.shelf_recents), mediaType = MediaMetadata.MEDIA_TYPE_FOLDER_PLAYLISTS)
                MEDIA_QUICK_PICKS_ID -> createFolderItem(MEDIA_QUICK_PICKS_ID, getString(R.string.shelf_quick_picks), mediaType = MediaMetadata.MEDIA_TYPE_FOLDER_PLAYLISTS)
                MEDIA_PLAYLISTS_ID -> createFolderItem(MEDIA_PLAYLISTS_ID, getString(R.string.playlists), mediaType = MediaMetadata.MEDIA_TYPE_FOLDER_PLAYLISTS, isGrid = true)
                MEDIA_EXPLORE_ID -> createFolderItem(MEDIA_EXPLORE_ID, getString(R.string.explore), mediaType = MediaMetadata.MEDIA_TYPE_FOLDER_MIXED)
                MEDIA_MORE_ID -> createFolderItem(MEDIA_MORE_ID, getString(R.string.library), mediaType = MediaMetadata.MEDIA_TYPE_FOLDER_MIXED)
                MEDIA_LIKED_ID -> createFolderItem(MEDIA_LIKED_ID, getString(R.string.auto_liked), mediaType = MediaMetadata.MEDIA_TYPE_FOLDER_PLAYLISTS)
                MEDIA_DOWNLOADS_ID -> createFolderItem(MEDIA_DOWNLOADS_ID, getString(R.string.downloads))
                MEDIA_LOCAL_MUSIC_ID -> createFolderItem(MEDIA_LOCAL_MUSIC_ID, getString(R.string.local_music))
                "msg:login_required" -> createLoginPromptItem()
                MEDIA_RESUME_ID -> resumeItem() ?: unavailableItem(mediaId)
                MEDIA_PARTY_ID -> partyFolderItem() ?: unavailableItem(mediaId)
                MEDIA_PARTY_LISTENERS_ID -> partyInviteTile() ?: unavailableItem(mediaId)
                else -> {
                    if (mediaId.startsWith("msg:")) {
                        createInfoItem(
                            mediaId,
                            getString(R.string.auto_unavailable_title),
                            getString(R.string.auto_unavailable_subtitle),
                        )
                    } else {
                        val cached = songCache[mediaId]
                        if (cached != null) {
                            cached.toMediaItem()
                        } else if (mediaId.startsWith("playlist:") || mediaId.startsWith("browse:")) {
                            val browseId = mediaId.substringAfter(':')
                            searchRanked.values.asSequence().flatten().mapNotNull { (it as? SearchResult.Browse)?.item }.firstOrNull { it.browseId == browseId }
                                ?.let(::browseItemToGridItem)
                                ?: snapshotPlaylistCards().map(::shelfToGridPlaylistItem).firstOrNull { it.mediaId == mediaId }
                                ?: createGridPlaylistItem(
                                mediaId = mediaId,
                                title = getString(if (mediaId.contains("MPREb_")) R.string.song_info_album else R.string.playlists),
                                mediaType = if (mediaId.contains("MPREb_")) MediaMetadata.MEDIA_TYPE_FOLDER_ALBUMS else MediaMetadata.MEDIA_TYPE_FOLDER_PLAYLISTS,
                            )
                        } else if (parseMoodMediaId(mediaId) != null) {
                            val title = cachedExplore?.second?.flatMap { it.items }
                                ?.firstOrNull { moodMediaId(it.browseId, it.params) == mediaId }?.title
                            createFolderItem(mediaId, title ?: getString(R.string.explore), mediaType = MediaMetadata.MEDIA_TYPE_FOLDER_PLAYLISTS, isGrid = true)
                        } else {
                            unavailableItem(mediaId)
                        }
                    }
                }
            }
            LibraryResult.ofItem(item.forCar(), null)
        }

        override fun onPlaybackResumption(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            isForPlayback: Boolean,
        ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> = scope.future(Dispatchers.IO) {
            val fromQueue = withContext(Dispatchers.Main) {
                val activePlayer = player
                if (activePlayer == null || activePlayer.mediaItemCount == 0) return@withContext null
                val count = activePlayer.mediaItemCount
                val currentIndex = activePlayer.currentMediaItemIndex.coerceIn(0, count - 1)
                val window = LastPlayed.window(count, currentIndex)
                MediaSession.MediaItemsWithStartPosition(
                    ImmutableList.copyOf(window.map { activePlayer.getMediaItemAt(it) }),
                    currentIndex - window.first,
                    activePlayer.currentPosition.coerceAtLeast(0L),
                )
            }
            if (fromQueue != null) return@future fromQueue

            val downloaded = Downloads.getDownloadedSongs(this@PlaybackService)
            if (downloaded.isNotEmpty()) {
                val items = downloaded.take(BoundedQueuePlanner.MAX_PHYSICAL_CONTEXT).map { it.toMediaItem() }
                return@future MediaSession.MediaItemsWithStartPosition(
                    ImmutableList.copyOf(items),
                    0,
                    0L,
                )
            }

            val localSongs = LocalMediaRepository.getLocalMusic(this@PlaybackService)
            if (localSongs.isNotEmpty()) {
                val items = localSongs.take(BoundedQueuePlanner.MAX_PHYSICAL_CONTEXT).map { it.toMediaItem() }
                return@future MediaSession.MediaItemsWithStartPosition(
                    ImmutableList.copyOf(items),
                    0,
                    0L,
                )
            }

            val fallbackSongs = if (!isForPlayback) emptyList() else try {
                withTimeoutOrNull(2500L) {
                    cachedHomeFeed()?.shelves?.flatMap { shelf ->
                        shelf.items.mapNotNull { it.toSongOrNull()?.toMediaItem() }
                    }?.distinctBy { it.mediaId }
                } ?: emptyList()
            } catch (_: Exception) {
                emptyList()
            }

            if (fallbackSongs.isNotEmpty()) {
                return@future MediaSession.MediaItemsWithStartPosition(
                    ImmutableList.copyOf(fallbackSongs),
                    0,
                    0L,
                )
            }

            MediaSession.MediaItemsWithStartPosition(
                ImmutableList.of(),
                0,
                0L,
            )
        }

        override fun onSearch(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            query: String,
            params: LibraryParams?,
        ): ListenableFuture<LibraryResult<Void>> = scope.future(Dispatchers.IO) {
            val ranked = searchAll(query)
            storeSearchResults(query, ranked)
            val count = ranked.size.coerceAtLeast(1)
            withContext(Dispatchers.Main) { session.notifySearchResultChanged(browser, query, count, params) }
            LibraryResult.ofVoid(params)
        }

        override fun onGetSearchResult(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            query: String,
            page: Int,
            pageSize: Int,
            params: LibraryParams?,
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> = scope.future(Dispatchers.IO) {
            val justEmpty = SystemClock.elapsedRealtime() - (searchEmptyAt[query] ?: Long.MIN_VALUE / 2) < FAILURE_MEMO_MS
            val ranked = searchRanked[query]
                ?: if (justEmpty) emptyList() else searchAll(query).also { storeSearchResults(query, it) }
            val items = searchItems(query, ranked)
            LibraryResult.ofItemList(ImmutableList.copyOf(paginate(items, page, pageSize).withInlineCovers().map { it.forCar() }), params)
        }

        override fun onSetMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: List<MediaItem>,
            startIndex: Int,
            startPositionMs: Long,
        ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> = scope.future(Dispatchers.IO) {
            try {
                setMediaItemsFor(mediaSession, controller, mediaItems, startIndex, startPositionMs)
            } catch (e: kotlin.coroutines.cancellation.CancellationException) {
                throw e
            } catch (e: PlayedInPlaceException) {
                throw e
            } catch (e: Exception) {
                if (e is PartyLockedException) {
                    reportPartyLocked()
                    throw e
                }
                reportCarError(
                    getString(
                        when (e) {
                            is ExpiredBrowseContextException -> R.string.auto_unavailable_subtitle
                            is NothingToPlayException -> R.string.no_results
                            else -> R.string.auto_unavailable_title
                        },
                    ),
                )
                throw e
            }
        }

        private suspend fun setMediaItemsFor(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: List<MediaItem>,
            startIndex: Int,
            startPositionMs: Long,
        ): MediaSession.MediaItemsWithStartPosition {
            val selected = (if (startIndex in mediaItems.indices) mediaItems[startIndex] else null)
                ?: mediaItems.singleOrNull()
                ?: mediaItems.firstOrNull { it.mediaId.startsWith("auto-browse:") || it.mediaId.startsWith(AUTO_SHUFFLE_PREFIX) }
            if (selected?.mediaId == MEDIA_RESUME_ID ||
                (
                    mediaItems.size == 1 && selected?.mediaId.isNullOrEmpty() &&
                        selected?.requestMetadata?.searchQuery.isNullOrBlank() &&
                        selected?.requestMetadata?.mediaUri == null && selected?.localConfiguration == null
                    )
            ) {
                val restarted = withContext(Dispatchers.Main) {
                    val active = mediaSession.player
                    if (active.mediaItemCount == 0) return@withContext null
                    if (active.playbackState == Player.STATE_ENDED && selected?.mediaId != MEDIA_RESUME_ID) {
                        restartEndedContext()?.let { return@withContext it }
                        active.seekToDefaultPosition(0)
                    }
                    androidx.media3.common.util.Util.handlePlayButtonAction(active)
                    throw PlayedInPlaceException()
                }
                if (restarted != null) return restarted
                return onPlaybackResumption(mediaSession, controller, isForPlayback = true).await()
                    .also { if (it.mediaItems.isEmpty()) throw NothingToPlayException() }
            }
            if (controller.packageName != packageName && ListenTogether.state.value.controlsLocked) {
                throw PartyLockedException()
            }
            val shuffleAll = selected?.mediaId?.startsWith(AUTO_SHUFFLE_PREFIX) == true
            if (selected?.mediaId?.startsWith("auto-browse:") == true || shuffleAll) {
                val (context, index) = try {
                    if (shuffleAll) autoShuffleSelection(selected!!.mediaId) else autoBrowseSelection(selected!!.mediaId)
                } catch (expired: ExpiredBrowseContextException) {
                    val fresh = refreshedRow(mediaSession, controller, selected!!.mediaId) ?: throw expired
                    return setMediaItemsFor(mediaSession, controller, listOf(fresh), 0, startPositionMs)
                }
                require(!context.page.songs[index].isUnresolvedSpotify) { "Selected track is unavailable" }
                val bounded = withContext(Dispatchers.Main) {
                    if (context.cookie != null && context.cookie != app.ciel.haze.data.innertube.Innertube.identity) throw ExpiredBrowseContextException()
                    if (shuffleAll) QueueShuffle.enableForNextQueue()
                    if (CastController.state.value.casting || castPlayback.active) return@withContext null
                    val token = BoundedContextRequests.put(
                        BoundedContextRequests.Request(
                            songs = context.page.songs,
                            startIndex = index,
                            source = context.source,
                            continuationToken = context.page.continuation,
                            shuffle = QueueShuffle.enabled.value,
                        ),
                    )
                    val request = checkNotNull(BoundedContextRequests.take(token))
                    val result = prepareBoundedContext(request)
                    if (result == null) {
                        BoundedContextRequests.discard(token)
                        error("Player unavailable or browse context contains no playable tracks")
                    }
                    MediaSession.MediaItemsWithStartPosition(
                        result.mediaItems, result.startIndex, startPositionMs.coerceAtLeast(0L),
                    )
                }
                if (bounded != null) return bounded
                val songs = context.page.songs
                val castIndex = if (shuffleAll) 0 else (0 until index).count { !songs[it].isUnresolvedSpotify }
                val items = songs.filterNot { it.isUnresolvedSpotify }.map { it.toMediaItem() }
                    .let { if (shuffleAll) it.shuffled() else it }
                withContext(Dispatchers.Main) { clearBoundedContext() }
                return MediaSession.MediaItemsWithStartPosition(
                    ImmutableList.copyOf(items), castIndex, startPositionMs.coerceAtLeast(0L),
                )
            }
            val resolved = resolveMediaItems(mediaItems)
            if (resolved.isEmpty()) throw NothingToPlayException()
            if (controller.packageName != packageName) {
                withContext(Dispatchers.Main) { clearBoundedContext() }
            }
            val validIndex = startIndex.coerceIn(0, (resolved.size - 1).coerceAtLeast(0))
            return MediaSession.MediaItemsWithStartPosition(
                ImmutableList.copyOf(resolved),
                validIndex,
                startPositionMs.coerceAtLeast(0L),
            )
        }

        override fun onAddMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: List<MediaItem>,
        ): ListenableFuture<List<MediaItem>> = scope.future(Dispatchers.IO) {
            resolveMediaItems(mediaItems).also {
                if (it.isEmpty() && mediaItems.isNotEmpty()) {
                    val first = mediaItems.first()
                    reportCarError(
                        getString(
                            when {
                                !first.requestMetadata.searchQuery.isNullOrBlank() -> R.string.no_results
                                first.mediaId.startsWith("playlist:") || first.mediaId.startsWith("browse:") ->
                                    R.string.auto_empty_playlists_subtitle
                                else -> R.string.auto_unavailable_subtitle
                            },
                        ),
                    )
                }
            }
        }

        private fun autoBrowseSelection(mediaId: String): Pair<AutoBrowseContext, Int> {
            val row = requireNotNull(parseAutoBrowseRowId(mediaId)) { "Invalid browse id" }
            val context = synchronized(autoBrowseContexts) { autoBrowseContexts[row.token] }
            if (context == null) throw ExpiredBrowseContextException()
            if (context.cookie != null && context.cookie != app.ciel.haze.data.innertube.Innertube.identity) throw ExpiredBrowseContextException()
            val index = row.index
            require(index in context.page.songs.indices) { "Invalid browse index" }
            return context to index
        }

        private suspend fun refreshedRow(session: MediaSession, controller: MediaSession.ControllerInfo, mediaId: String): MediaItem? {
            val library = session as? MediaLibrarySession ?: return null
            val shuffle = parseAutoShuffleId(mediaId)
            val row = parseAutoBrowseRowId(mediaId)
            val rows = (shuffle?.second ?: row?.parentId)?.let { parent ->
                runCatching { onGetChildren(library, controller, parent, 0, Int.MAX_VALUE, null).await().value }.getOrNull()
            }.orEmpty()
            if (shuffle != null) return rows.firstOrNull { parseAutoShuffleId(it.mediaId) != null }
            val videoId = row?.videoId ?: return null
            return rows.firstOrNull { parseAutoBrowseRowId(it.mediaId)?.videoId == videoId }
                ?: songCache[videoId]?.toMediaItem()
        }

        private fun autoShuffleSelection(mediaId: String): Pair<AutoBrowseContext, Int> {
            val token = requireNotNull(parseAutoShuffleId(mediaId)) { "Invalid shuffle id" }.first
            val context = synchronized(autoBrowseContexts) { autoBrowseContexts[token] }
                ?: throw ExpiredBrowseContextException()
            if (context.cookie != null && context.cookie != app.ciel.haze.data.innertube.Innertube.identity) throw ExpiredBrowseContextException()
            val index = shuffleStartIndex(context.page.songs) ?: throw NothingToPlayException()
            return context to index
        }

        private suspend fun resolveMediaItems(mediaItems: List<MediaItem>): List<MediaItem> {
            val resolved = mutableListOf<MediaItem>()
            for (item in mediaItems) {
                val id = item.mediaId
                val searchQuery = item.requestMetadata.searchQuery
                when {
                    id.startsWith("auto-browse:") -> {
                        val selection = runCatching { autoBrowseSelection(id) }.getOrNull()
                        if (selection != null) {
                            val (context, index) = selection
                            resolved.add(context.page.songs[index].toMediaItem())
                        }
                    }
                    !searchQuery.isNullOrBlank() -> {
                        resolved.addAll(voiceSongs(searchQuery).map { it.toMediaItem() })
                    }
                    id.startsWith("playlist:") -> {
                        val playlistId = id.removePrefix("playlist:")
                        val songs = try {
                            withTimeoutOrNull(3000L) {
                                YtMusicRepository.browseSongs("VL$playlistId").getOrNull()?.songs
                                    ?: YtMusicRepository.browseSongs(playlistId).getOrNull()?.songs
                            } ?: emptyList()
                        } catch (_: Exception) {
                            emptyList()
                        }
                        songs.forEach { songCache[it.videoId] = it }
                        resolved.addAll(songs.map { it.toMediaItem() })
                    }
                    id.startsWith("browse:") -> {
                        val browseId = id.removePrefix("browse:")
                        val songs = try {
                            withTimeoutOrNull(3000L) {
                                YtMusicRepository.browseSongs(browseId).getOrNull()?.songs
                            } ?: emptyList()
                        } catch (_: Exception) {
                            emptyList()
                        }
                        songs.forEach { songCache[it.videoId] = it }
                        resolved.addAll(songs.map { it.toMediaItem() })
                    }
                    id == MEDIA_RESUME_ID -> {
                        LastPlayed.load()?.let { resolved.add(it.songs[it.index].toMediaItem()) }
                    }
                    id == MEDIA_ROOT_ID || id == MEDIA_RECENTS_ID -> {
                        val songs = cachedRecentsSongs().orEmpty()
                        resolved.addAll(songs.map { it.toMediaItem() })
                    }
                    id == MEDIA_QUICK_PICKS_ID -> {
                        val songs = cachedQuickPicksSongs().orEmpty()
                        resolved.addAll(songs.map { it.toMediaItem() })
                    }
                    id == MEDIA_LIKED_ID -> {
                        val songs = cachedLikedSongs().orEmpty()
                        if (songs.isNotEmpty()) {
                            resolved.addAll(songs.map { it.toMediaItem() })
                        }
                    }
                    id == MEDIA_DOWNLOADS_ID -> {
                        val downloaded = Downloads.getDownloadedSongs(this@PlaybackService)
                        downloaded.forEach { songCache[it.videoId] = it }
                        resolved.addAll(downloaded.map { it.toMediaItem() })
                    }
                    id == MEDIA_PLAYLISTS_ID -> {
                        val songs = try {
                            withTimeoutOrNull(2500L) {
                                val playlists = YtMusicRepository.userPlaylists().getOrNull() ?: emptyList()
                                val first = playlists.firstOrNull()
                                if (first != null) {
                                    YtMusicRepository.browseSongs("VL${first.playlistId}").getOrNull()?.songs
                                        ?: YtMusicRepository.browseSongs(first.playlistId).getOrNull()?.songs
                                } else null
                            } ?: emptyList()
                        } catch (_: Exception) {
                            emptyList()
                        }
                        songs.forEach { songCache[it.videoId] = it }
                        resolved.addAll(songs.map { it.toMediaItem() })
                    }
                    id == MEDIA_LOCAL_MUSIC_ID -> {
                        val local = LocalMediaRepository.getLocalMusic(this@PlaybackService)
                        local.forEach { songCache[it.videoId] = it }
                        resolved.addAll(local.map { it.toMediaItem() })
                    }
                    item.mediaMetadata.extras?.getString(EXTRA_QUEUE_ENTRY_ID) != null -> {
                        resolved.add(if (item.localConfiguration != null) item else item.toSong().toMediaItem())
                    }
                    songCache.containsKey(id) -> {
                        resolved.add(songCache[id]!!.toMediaItem())
                    }
                    item.localConfiguration != null -> {
                        resolved.add(item)
                    }
                    item.requestMetadata.mediaUri != null -> {
                        val uri = item.requestMetadata.mediaUri!!
                        val videoId = uri.getQueryParameter("v") ?: uri.lastPathSegment.orEmpty()
                        if (videoId.isNotEmpty() && !videoId.startsWith("http")) {
                            val cached = songCache[videoId]
                            if (cached != null) {
                                resolved.add(cached.toMediaItem())
                            } else {
                                resolved.add(Song(videoId = videoId, title = item.mediaMetadata.title?.toString() ?: videoId, artist = item.mediaMetadata.artist?.toString() ?: getString(R.string.unknown_artist), thumbnailUrl = null).toMediaItem())
                            }
                        } else {
                            resolved.add(item.buildUpon().setUri(uri).build())
                        }
                    }
                    else -> {
                        val cached = songCache[id]
                        if (cached != null) {
                            resolved.add(cached.toMediaItem())
                        } else {
                            val song = item.toSong()
                            resolved.add(song.toMediaItem())
                        }
                    }
                }
            }
            return resolved
        }
    }

    private fun buildContentStyleBundle(browsableHint: Int, playableHint: Int): Bundle =
        Bundle().apply {
            putInt(EXTRA_CONTENT_STYLE_BROWSABLE_HINT, browsableHint)
            putInt(EXTRA_CONTENT_STYLE_PLAYABLE_HINT, playableHint)
            putInt(EXTRA_CONTENT_STYLE_BROWSABLE_HINT_AX, browsableHint)
            putInt(EXTRA_CONTENT_STYLE_PLAYABLE_HINT_AX, playableHint)
            putInt(EXTRA_CONTENT_STYLE_BROWSABLE_HINT_LEGACY, browsableHint)
            putInt(EXTRA_CONTENT_STYLE_PLAYABLE_HINT_LEGACY, playableHint)
            putInt("android.media.extras.CONTENT_STYLE_BROWSABLE_HINT", browsableHint)
            putInt("android.media.extras.CONTENT_STYLE_PLAYABLE_HINT", playableHint)
            putInt("android.media.browse.CONTENT_STYLE_BROWSABLE_HINT", browsableHint)
            putInt("android.media.browse.CONTENT_STYLE_PLAYABLE_HINT", playableHint)
            putBoolean(EXTRA_CONTENT_STYLE_SUPPORTED, true)
            putBoolean(EXTRA_CONTENT_STYLE_SUPPORTED_AX, true)
        }

    private fun <T> paginate(items: List<T>, page: Int, pageSize: Int): List<T> {
        if (page < 0 || pageSize <= 0 || items.isEmpty()) return emptyList()
        val safePageSize = pageSize.coerceAtMost(MAX_AUTO_PAGE_SIZE)
        val fromLong = page.toLong() * pageSize.toLong()
        if (fromLong >= items.size.toLong()) return emptyList()
        val from = fromLong.toInt()
        val to = (fromLong + safePageSize).coerceAtMost(items.size.toLong()).toInt()
        return items.subList(from, to)
    }

    private fun createGridPlaylistItem(
        mediaId: String,
        title: String,
        subtitle: String? = null,
        artworkUrl: String? = null,
        mediaType: Int = MediaMetadata.MEDIA_TYPE_FOLDER_PLAYLISTS,
    ): MediaItem = MediaItem.Builder()
        .setMediaId(mediaId)
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(title)
                .setSubtitle(subtitle)
                .setArtworkUri(artworkUrl?.artworkAt(NOTIFICATION_ART_PX)?.let(Uri::parse))
                .setIsBrowsable(true)
                .setIsPlayable(false)
                .setMediaType(mediaType)
                .setExtras(buildContentStyleBundle(CONTENT_STYLE_GRID_ITEM_HINT_VALUE, CONTENT_STYLE_LIST_ITEM_HINT_VALUE))
                .build(),
        )
        .build()

    private fun MediaItem.onArtistPage(song: Song, artistName: String): MediaItem {
        val subtitle = song.albumName?.takeIf { it.isNotBlank() && it != song.title }
            ?: song.artist.takeUnless { it.equals(artistName, ignoreCase = true) }
        return buildUpon().setMediaMetadata(
            mediaMetadata.buildUpon().setDisplayTitle(song.title).setSubtitle(subtitle).build(),
        ).build()
    }

    private fun ShelfItem.isLikedMusic(): Boolean = browseId == "VLLM" || browseId == "LM"

    private fun shelfToGridPlaylistItem(playlist: ShelfItem): MediaItem {
        val browseId = playlist.browseId ?: "VL${playlist.videoId}"
        val mediaId = if (browseId.startsWith("VL")) "playlist:${browseId.removePrefix("VL")}" else "browse:$browseId"
        return createGridPlaylistItem(
            mediaId = mediaId,
            title = playlist.title,
            subtitle = playlist.subtitle,
            artworkUrl = playlist.thumbnailUrl,
        )
    }

    private suspend fun searchAll(query: String): List<SearchResult> {
        val safeQuery = query.trim().take(MAX_AUTO_SEARCH_QUERY_CHARS)
        if (safeQuery.isEmpty()) return emptyList()
        val results = try {
            withTimeoutOrNull(3_500L) {
                YtMusicRepository.search(safeQuery, SearchFilter.ALL).getOrNull()
            } ?: emptyList()
        } catch (_: Exception) {
            emptyList()
        }
        return results.filter { it.song != null || it is SearchResult.Browse }
            .distinctBy { it.song?.videoId ?: (it as SearchResult.Browse).item.browseId }
    }

    private val SearchResult.song: Song?
        get() = (this as? SearchResult.Track)?.song ?: (this as? SearchResult.TopTrack)?.song

    private fun storeSearchResults(query: String, ranked: List<SearchResult>) {
        if (ranked.isEmpty()) {
            if (searchEmptyAt.size >= MAX_AUTO_SEARCH_CACHE_ENTRIES) searchEmptyAt.clear()
            searchEmptyAt[query] = SystemClock.elapsedRealtime()
            return
        }
        while (searchRanked.size >= MAX_AUTO_SEARCH_CACHE_ENTRIES) {
            searchRanked.remove(searchRanked.keys.firstOrNull() ?: break)
        }
        searchRanked[query] = ranked
        ranked.forEach { r -> r.song?.let { songCache[it.videoId] = it } }
    }

    private suspend fun searchItems(query: String, ranked: List<SearchResult>): List<MediaItem> {
        val top = (ranked.firstOrNull() as? SearchResult.Browse)?.takeIf { it.song == null }
        val topTitle = when (top?.item?.type) {
            BrowseType.ARTIST -> R.string.top_artist
            BrowseType.ALBUM -> R.string.top_album
            else -> null
        }
        val lead = if (topTitle != null) listOf(topTitle to listOf<SearchResult>(top!!)) else emptyList()
        val rest = (if (topTitle != null) ranked.drop(1) else ranked).groupBy(::searchSectionOf).toList()
            .sortedBy { (section, _) -> if (section == R.string.songs) 0 else 1 }
        return (lead + rest).flatMap { (section, results) ->
            results.map { r ->
                val item = r.song?.toMediaItem() ?: browseItemToGridItem((r as SearchResult.Browse).item)
                section?.let { item.inGroup(getString(it)) } ?: item
            }
        }
            .ifEmpty { offlineMatches(query).map { it.toMediaItem() } }
            .ifEmpty { listOf(createInfoItem("msg:no_results", getString(R.string.no_results))) }
    }

    private fun searchSectionOf(result: SearchResult): Int? = when {
        result.song?.isPodcast == true -> R.string.episodes
        result.song != null -> R.string.songs
        else -> when ((result as SearchResult.Browse).item.type) {
            BrowseType.ARTIST -> R.string.artists
            BrowseType.ALBUM -> R.string.albums
            BrowseType.PLAYLIST -> R.string.playlists
            else -> null
        }
    }

    private fun MediaItem.inGroup(title: String): MediaItem = buildUpon().setMediaMetadata(
        mediaMetadata.buildUpon().setExtras(
            Bundle(mediaMetadata.extras ?: Bundle.EMPTY).apply { putString(CONTENT_STYLE_GROUP_TITLE, title) },
        ).build(),
    ).build()

    private suspend fun offlineMatches(query: String): List<Song> {
        if (query.isBlank()) return emptyList()
        return (Downloads.getDownloadedSongs(this) + LocalMediaRepository.getLocalMusic(this))
            .filter { offlineQueryMatches(query, it.title, it.artist) }
            .sortedByDescending { offlineMatchScore(query, it.title, it.artist) }
            .distinctBy { it.videoId }
            .take(MAX_AUTO_PAGE_SIZE)
            .onEach { songCache[it.videoId] = it }
    }

    private suspend fun voiceSongs(query: String): List<Song> = coroutineScope {
        val songSearch = async {
            withTimeoutOrNull(3000L) {
                runCatching { YtMusicRepository.search(query, SearchFilter.SONGS).getOrNull() }.getOrNull()
                    ?.mapNotNull { (it as? SearchResult.Track)?.song }
            }.orEmpty()
        }
        val ranked = searchRanked[query] ?: searchAll(query).also { storeSearchResults(query, it) }
        val topHit = (ranked.firstOrNull() as? SearchResult.Browse)?.item
        val fromTopHit = topHit?.let { browsePage(it.browseId).first?.songs }.orEmpty()
        if (fromTopHit.isNotEmpty()) songSearch.cancel()
        fromTopHit.ifEmpty { songSearch.await() }
            .ifEmpty { offlineMatches(query) }
            .onEach { songCache[it.videoId] = it }
    }

    private val browsePages = ShortLivedCache<String, Pair<YtMusicRepository.SongPage, String?>>(
        ttlMs = 60_000L,
        maxEntries = 8,
        now = SystemClock::elapsedRealtime,
    )

    private suspend fun browsePage(id: String, browseId: String = id): Pair<YtMusicRepository.SongPage?, String?> {
        val identity = app.ciel.haze.data.innertube.Innertube.identity
        val key = "$identity|$id|$browseId"
        browsePages.get(key)?.let { return it }
        val (page, artistName, complete) = fetchBrowsePage(id, browseId)
        if (complete && page != null && page.songs.isNotEmpty() &&
            identity == app.ciel.haze.data.innertube.Innertube.identity
        ) {
            browsePages.put(key, page to artistName)
        }
        return page to artistName
    }

    private suspend fun fetchBrowsePage(id: String, browseId: String): Triple<YtMusicRepository.SongPage?, String?, Boolean> {
        var artistName: String? = null
        var complete = true
        val page = withTimeoutOrNull(2500L) {
            if (id.startsWith("UC")) {
                val landing = YtMusicRepository.artistLanding(id).getOrNull() ?: return@withTimeoutOrNull null
                artistName = landing.name
                landing.moreSongsBrowseId
                    ?.let { withTimeoutOrNull(1500L) { YtMusicRepository.browseSongs(it).getOrNull() } }
                    ?.takeIf { it.songs.isNotEmpty() }
                    ?: YtMusicRepository.SongPage(landing.songs, null).also { complete = false }
            } else {
                YtMusicRepository.browseSongs(browseId).getOrNull()
                    ?: if (browseId != id) YtMusicRepository.browseSongs(id).getOrNull() else null
            }
        }
        return Triple(page, artistName, complete)
    }

    private fun browseItemToGridItem(item: BrowseItem): MediaItem = createGridPlaylistItem(
        mediaId = "browse:${item.browseId}",
        title = item.title,
        subtitle = item.subtitle,
        artworkUrl = item.thumbnailUrl,
        mediaType = when (item.type) {
            BrowseType.ALBUM -> MediaMetadata.MEDIA_TYPE_FOLDER_ALBUMS
            BrowseType.ARTIST -> MediaMetadata.MEDIA_TYPE_FOLDER_ARTISTS
            else -> MediaMetadata.MEDIA_TYPE_FOLDER_PLAYLISTS
        },
    )

    private fun playableStyleFor(folderId: String): Int =
        if (folderId == MEDIA_QUICK_PICKS_ID || folderId == MEDIA_RECENTS_ID) CONTENT_STYLE_GRID_ITEM_HINT_VALUE
        else CONTENT_STYLE_LIST_ITEM_HINT_VALUE

    private fun createFolderItem(
        mediaId: String,
        title: String,
        subtitle: String? = null,
        mediaType: Int = MediaMetadata.MEDIA_TYPE_FOLDER_MIXED,
        isGrid: Boolean = false,
    ): MediaItem {
        val style = if (isGrid) CONTENT_STYLE_GRID_ITEM_HINT_VALUE else CONTENT_STYLE_LIST_ITEM_HINT_VALUE
        val extras = buildContentStyleBundle(style, playableStyleFor(mediaId))
        val icon = when (mediaId) {
            MEDIA_QUICK_PICKS_ID -> R.drawable.ic_auto_tab_quick_picks
            MEDIA_RECENTS_ID -> R.drawable.ic_auto_tab_recent
            MEDIA_LIKED_ID -> R.drawable.ic_auto_tab_liked
            MEDIA_MORE_ID -> R.drawable.ic_auto_tab_library
            MEDIA_PLAYLISTS_ID -> R.drawable.ic_auto_row_playlists
            MEDIA_EXPLORE_ID -> R.drawable.ic_auto_row_explore
            MEDIA_DOWNLOADS_ID -> R.drawable.ic_auto_row_downloads
            MEDIA_LOCAL_MUSIC_ID -> R.drawable.ic_auto_row_on_device
            MEDIA_PARTY_ID -> R.drawable.ic_auto_row_party
            else -> null
        }
        return MediaItem.Builder()
            .setMediaId(mediaId)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(title)
                    .setSubtitle(subtitle)
                    .setArtworkUri(icon?.let { Uri.parse("android.resource://$packageName/$it") })
                    .setIsBrowsable(true)
                    .setIsPlayable(false)
                    .setMediaType(if (isGrid && mediaType == MediaMetadata.MEDIA_TYPE_FOLDER_MIXED) MediaMetadata.MEDIA_TYPE_FOLDER_ALBUMS else mediaType)
                    .setExtras(extras)
                    .build(),
            )
            .build()
    }

    private fun ShelfItem.toSongOrNull(): Song? {
        val id = videoId ?: return null
        return Song(
            videoId = id,
            title = title,
            artist = InnertubeParser.artistFromSubtitle(subtitle),
            thumbnailUrl = thumbnailUrl,
        )
    }

    private fun createLoginPromptItem(): MediaItem =
        createInfoItem("msg:login_required", getString(R.string.auto_login_title), getString(R.string.auto_login_subtitle))

    private fun createInfoItem(mediaId: String, title: String, subtitle: String? = null): MediaItem =
        MediaItem.Builder()
            .setMediaId(mediaId)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(title)
                    .setSubtitle(subtitle)
                    .setIsBrowsable(false)
                    .setIsPlayable(false)
                    .setExtras(
                        buildContentStyleBundle(CONTENT_STYLE_LIST_ITEM_HINT_VALUE, CONTENT_STYLE_LIST_ITEM_HINT_VALUE).apply {
                            putInt(MediaConstants.EXTRAS_KEY_CONTENT_STYLE_SINGLE_ITEM, CONTENT_STYLE_LIST_ITEM_HINT_VALUE)
                        },
                    )
                    .build(),
            )
            .build()

    private fun restartEndedContext(): MediaSession.MediaItemsWithStartPosition? {
        if (ListenTogether.state.value.inParty) return null
        val context = boundedContextRegistry.snapshot()
            ?.takeIf { it.contextToken == boundedContextToken && it.songs.isNotEmpty() } ?: return null
        val first = context.songs.first()
        val source = boundedContextSource ?: QueueSource(
            first.playbackSource ?: return null,
            first.playbackSourceType ?: return null,
            first.playbackSourceId,
        )
        val token = BoundedContextRequests.put(
            BoundedContextRequests.Request(
                songs = context.songs,
                startIndex = 0,
                source = source,
                continuationToken = context.continuationToken,
                shuffle = QueueShuffle.enabled.value,
            ),
        )
        val result = prepareBoundedContext(checkNotNull(BoundedContextRequests.take(token)))
        if (result == null) {
            BoundedContextRequests.discard(token)
            return null
        }
        return MediaSession.MediaItemsWithStartPosition(result.mediaItems, result.startIndex, 0L)
    }

    private fun partyItems(): List<MediaItem> =
        if (!ListenTogether.state.value.inParty) listOf(createInfoItem("msg:party_ended", getString(R.string.auto_party_ended)))
        else listOfNotNull(partyInviteTile()) + partyListeners()

    private fun partyFolderItem(): MediaItem? {
        val state = ListenTogether.state.value
        if (!state.inParty) return null
        val listening = if (state.connection != ListenTogether.Connection.LIVE) {
            getString(R.string.listen_together_reconnecting)
        } else {
            getString(R.string.listen_together_listening, state.members.size, state.maxMembers)
        }
        return createFolderItem(MEDIA_PARTY_ID, getString(R.string.listen_together), subtitle = listening, mediaType = MediaMetadata.MEDIA_TYPE_FOLDER_MIXED, isGrid = true)
    }

    private fun partyInviteTile(): MediaItem? {
        val code = ListenTogether.state.value.code ?: return null
        return MediaItem.Builder()
            .setMediaId(MEDIA_PARTY_LISTENERS_ID)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(getString(R.string.listen_together_scan_qr))
                    .setSubtitle(code)
                    .setArtworkUri(Uri.parse(CarArtwork.QR_PREFIX + ListenTogether.inviteLink(code)))
                    .setIsBrowsable(true)
                    .setIsPlayable(false)
                    .setMediaType(MediaMetadata.MEDIA_TYPE_FOLDER_MIXED)
                    .setExtras(buildContentStyleBundle(CONTENT_STYLE_LIST_ITEM_HINT_VALUE, CONTENT_STYLE_LIST_ITEM_HINT_VALUE))
                    .build(),
            )
            .build()
    }

    private fun partyListeners(): List<MediaItem> {
        val state = ListenTogether.state.value
        if (!state.inParty) return emptyList()
        return state.members.map { member ->
            val tags = listOfNotNull(
                getString(R.string.listen_together_host).takeIf { member.isHost },
                getString(R.string.listen_together_you).takeIf { member.memberId == state.you?.memberId },
                getString(R.string.listen_together_away).takeIf { !member.connected },
            )
            val row = createInfoItem("msg:party_member|${member.memberId}", member.displayName, tags.joinToString(" · ").ifEmpty { null })
            row.buildUpon()
                .setMediaMetadata(row.mediaMetadata.buildUpon().setArtworkUri(member.avatarUrl?.let(Uri::parse)).build())
                .build()
        }
    }

    private fun startPartyFromCar() {
        if (ListenTogether.state.value.inParty || partyStartJob?.isActive == true) return
        if (!ListenTogether.canJoin()) {
            promptSignIn()
            return
        }
        partyStartJob = scope.launch {
            try {
                ListenTogether.createParty().onFailure { e ->
                    if ((e as? ListenTogether.PartyException)?.code == "not_signed_in") promptSignIn()
                    else reportCarError(getString(R.string.auto_unavailable_title))
                }
            } finally {
                partyStartJob = null
                refreshCustomLayouts()
            }
        }
        refreshCustomLayouts()
    }

    private var partyStartJob: Job? = null

    private fun leavePartyFromCar() {
        if (!ListenTogether.state.value.inParty) return
        val now = SystemClock.elapsedRealtime()
        if (now < partyLeaveArmedUntil) {
            partyLeaveArmedUntil = 0L
            refreshCustomLayouts()
            scope.launch { ListenTogether.leaveParty() }
            return
        }
        partyLeaveArmedUntil = now + PARTY_LEAVE_CONFIRM_MS
        refreshCustomLayouts()
        reportCarError(getString(R.string.auto_party_leave_confirm))
        scope.launch {
            delay(PARTY_LEAVE_CONFIRM_MS)
            refreshCustomLayouts()
        }
    }

    private var partyLeaveArmedUntil = 0L

    private fun resumeItem(): MediaItem? = LastPlayed.load()?.let {
        it.songs[it.index].toMediaItem().buildUpon().setMediaId(MEDIA_RESUME_ID).build()
    }

    private fun promptSignIn() {
        val now = SystemClock.elapsedRealtime()
        if (now - lastSignInPromptAt < SIGN_IN_PROMPT_INTERVAL_MS) return
        lastSignInPromptAt = now
        val extras = Bundle().apply {
            putString(MediaConstants.EXTRAS_KEY_ERROR_RESOLUTION_ACTION_LABEL_COMPAT, getString(R.string.sign_in))
            putParcelable(MediaConstants.EXTRAS_KEY_ERROR_RESOLUTION_ACTION_INTENT_COMPAT, sessionActivity())
        }
        reportCarError(getString(R.string.auto_login_title), SessionError.ERROR_SESSION_AUTHENTICATION_EXPIRED, extras)
    }

    @Volatile private var lastSignInPromptAt = Long.MIN_VALUE / 2

    private fun reportPartyLocked() {
        val now = SystemClock.elapsedRealtime()
        if (now - lastPartyLockedReportAt < PARTY_LOCKED_REPORT_INTERVAL_MS) return
        lastPartyLockedReportAt = now
        reportCarError(getString(R.string.listen_together_host_only_notice))
    }

    private var lastPartyLockedReportAt = Long.MIN_VALUE / 2

    private fun reportCarError(message: String, code: Int = SessionError.ERROR_UNKNOWN, extras: Bundle = Bundle.EMPTY) {
        scope.launch(Dispatchers.Main) {
            val session = mediaSession ?: return@launch
            val controller = session.getMediaNotificationControllerInfo() ?: return@launch
            session.sendError(controller, SessionError(code, message, extras))
        }
    }

    private fun loadFailedItem(id: String): MediaItem = createInfoItem(
        "msg:load_failed|$id",
        getString(R.string.auto_unavailable_title),
        getString(R.string.auto_empty_playlists_subtitle),
    )

    private fun unavailableItem(id: String): MediaItem = createInfoItem(
        "msg:unavailable|$id",
        getString(R.string.auto_unavailable_title),
        getString(R.string.auto_unavailable_subtitle),
    )

    private fun squareStills(metadata: MediaMetadata): MediaMetadata =
        metadata.artworkUri?.toString()?.let { CarArtwork.squareStill(it, "$packageName.carart") }
            ?.let { metadata.buildUpon().setArtworkUri(Uri.parse(it)).build() }
            ?: metadata

    private fun carSpeed(parameters: PlaybackParameters): PlaybackParameters =
        if (inCar) parameters.withSpeed(AppSettings.playbackSpeed.value) else parameters

    private suspend fun List<MediaItem>.withInlineCovers(): List<MediaItem> = coroutineScope {
        mapIndexed { index, item ->
            val url = item.mediaMetadata.artworkUri?.toString()?.takeIf {
                index < INLINE_COVERS && !it.startsWith(CarArtwork.QR_PREFIX) && CarArtwork.register(it) != null
            }
            async {
                val bytes = url?.let {
                    withTimeoutOrNull(INLINE_COVER_TIMEOUT_MS) {
                        runCatching { CarArtwork.coverBytes(this@PlaybackService, it, INLINE_COVER_PX) }.getOrNull()
                    }
                }
                if (bytes == null) item
                else item.buildUpon()
                    .setMediaMetadata(item.mediaMetadata.buildUpon().setArtworkData(bytes, MediaMetadata.PICTURE_TYPE_FRONT_COVER).build())
                    .build()
            }
        }.awaitAll()
    }

    private fun MediaItem.forCar(): MediaItem {
        val key = mediaMetadata.artworkUri?.toString()?.let { it.artworkAt(CarArtwork.sizePx) ?: it }
            ?.let(CarArtwork::register)
        val explicit = mediaMetadata.extras?.getBoolean(EXTRA_EXPLICIT) == true
        val offline = localConfiguration?.uri?.scheme.let { it == "file" || it == "content" }
        if (key == null && !explicit && !offline) return this
        val metadata = mediaMetadata.buildUpon()
        if (key != null) metadata.setArtworkUri(Uri.parse("content://$packageName.carart/$key"))
        if (explicit || offline) {
            metadata.setExtras(
                Bundle(mediaMetadata.extras ?: Bundle.EMPTY).apply {
                    if (explicit) putLong(MediaConstants.EXTRAS_KEY_IS_EXPLICIT, MediaConstants.EXTRAS_VALUE_ATTRIBUTE_PRESENT)
                    if (offline) putLong(MediaConstants.EXTRAS_KEY_DOWNLOAD_STATUS, MediaConstants.EXTRAS_VALUE_STATUS_DOWNLOADED)
                },
            )
        }
        return buildUpon().setMediaMetadata(metadata.build()).build()
    }

    private companion object {
        const val KARAOKE_TICK_MS = 250L

        const val MEDIA_ROOT_ID = "root"
        const val MEDIA_RECENTS_ID = "recents"
        const val MEDIA_QUICK_PICKS_ID = "quick_picks"
        const val MEDIA_PLAYLISTS_ID = "playlists"
        const val MEDIA_MORE_ID = "more"
        const val MEDIA_LIKED_ID = "liked"
        const val MEDIA_RESUME_ID = "resume"
        const val AUTO_SHUFFLE_PREFIX = "auto-shuffle:"
        const val INLINE_COVERS = 20
        const val INLINE_COVER_PX = 320
        const val INLINE_COVER_TIMEOUT_MS = 1_500L
        const val MEDIA_EXPLORE_ID = "explore"
        val CAR_CONNECTION_URI: Uri = Uri.parse("content://androidx.car.app.connection")
        const val CAR_CONNECTION_STATE = "CarConnectionState"
        const val CAR_CONNECTION_NONE = 0
        const val CAR_CONNECTION_UPDATED = "androidx.car.app.connection.action.CAR_CONNECTION_UPDATED"
        const val MEDIA_ART_SIZE_HINT = "android.media.extras.MEDIA_ART_SIZE_HINT_PIXELS"
        const val AUTO_BROWSER_ICON_SIZE = "com.google.android.gms.car.media.BrowserIconSize"
        const val CONTENT_STYLE_GROUP_TITLE = "android.media.browse.CONTENT_STYLE_GROUP_TITLE_HINT"
        const val MEDIA_PARTY_ID = "party"
        const val MEDIA_PARTY_LISTENERS_ID = "party_listeners"
        const val PARTY_LEAVE_CONFIRM_MS = 4_000L
        const val PARTY_LOCKED_REPORT_INTERVAL_MS = 5_000L
        const val SIGN_IN_PROMPT_INTERVAL_MS = 60_000L
        const val FAILURE_MEMO_MS = 15_000L
        const val FOREIGN_CACHE_PURGE_DELAY_MS = 30_000L
        const val FOREIGN_CACHE_KEEP_AHEAD = 3
        const val MEDIA_DOWNLOADS_ID = "downloads"
        const val MEDIA_LOCAL_MUSIC_ID = "local_music"
        const val MAX_AUTO_PAGE_SIZE = 50
        const val MAX_AUTO_SEARCH_QUERY_CHARS = 200
        const val MAX_AUTO_SEARCH_CACHE_ENTRIES = 20

        const val EXTRA_CONTENT_STYLE_SUPPORTED = "android.media.browse.extra.CONTENT_STYLE_SUPPORTED"
        const val EXTRA_CONTENT_STYLE_SUPPORTED_AX = "androidx.media.contentstyle.CONTENT_STYLE_SUPPORTED"
        const val EXTRA_CONTENT_STYLE_BROWSABLE_HINT = "android.media.browse.extra.CONTENT_STYLE_BROWSABLE_HINT"
        const val EXTRA_CONTENT_STYLE_PLAYABLE_HINT = "android.media.browse.extra.CONTENT_STYLE_PLAYABLE_HINT"
        const val EXTRA_CONTENT_STYLE_BROWSABLE_HINT_AX = "androidx.media.contentstyle.CONTENT_STYLE_BROWSABLE_HINT"
        const val EXTRA_CONTENT_STYLE_PLAYABLE_HINT_AX = "androidx.media.contentstyle.CONTENT_STYLE_PLAYABLE_HINT"
        const val EXTRA_CONTENT_STYLE_BROWSABLE_HINT_LEGACY = "androidx.media.utils.CONTENT_STYLE_BROWSABLE_HINT"
        const val EXTRA_CONTENT_STYLE_PLAYABLE_HINT_LEGACY = "androidx.media.utils.CONTENT_STYLE_PLAYABLE_HINT"
        const val CONTENT_STYLE_LIST_ITEM_HINT_VALUE = 1
        const val CONTENT_STYLE_GRID_ITEM_HINT_VALUE = 4
        val AUDIO_ATTRIBUTES: AudioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        const val STREAM_INFO_BYTES = 34

        const val CHANNEL_ID = "ciel_playback"
        const val SESSION_ID = "CielPlayback"

        const val PROGRESS_SAMPLE_MS = 5_000L

        const val DIRECT_WINDOW_STEP_MS = 500L

        const val SEEK_SETTLE_MS = 2_000L

        const val MIN_WINDOW_SPEED = 0.25f

        const val MIN_LOUDNESS_GAIN_MB = -1500
        const val MAX_LOUDNESS_GAIN_MB = 300

        const val LOUDNESS_RETRY_MS = 6_000L

        const val RESONANCE_THRESHOLD_RETRY_MS = 10_000L

        const val DISCORD_TEARDOWN_TIMEOUT_MS = 3_000L

        const val STREAM_CHUNK_BYTES = 1L * 1024 * 1024

        const val MIN_SILENCE_US = 1_000_000L

        const val LOOP_MIX_LYRICS_TIMEOUT_MS = 10_000L

        const val FAR_BUFFER_MS = 15 * 60 * 1000

        const val FAR_BUFFER_BYTES = 8 * 1024 * 1024

        const val BACK_BUFFER_MS = 30 * 1000

        const val START_PLAYBACK_MS = 500

        const val RESUME_PLAYBACK_MS = 2_000

        const val RESOLVE_TIMEOUT_MS = 120_000L

        const val SUBSTITUTE_TIMEOUT_MS = 20_000L

        const val UPGRADE_MIN_REMAINING_MS = 20_000L

        const val MANUAL_UPGRADE_COOLDOWN_MS = 30_000L

        const val UPGRADE_CROSSFADE_POLL_MS = 250L

        const val UPGRADE_CROSSFADE_WAIT_TIMEOUT_MS = 20_000L

        const val UPGRADE_AFTER_CROSSFADE_MS = 5_000L

        const val UPGRADE_PROVE_MS = 10_000L
        const val UPGRADE_PROVE_STEP_MS = 200L

        const val UPGRADE_AUDITION_MS = 25_000L

        const val UPGRADE_PREBUFFER_MS = 12_000L

        const val UPGRADE_HEADER_BYTES = 1L * 1024 * 1024

        const val MIN_PROVEN_LOAD_BYTES = UPGRADE_HEADER_BYTES

        const val ANALYSIS_HEAD_BYTES = 4L * 1024 * 1024

        const val AUDITION_BUFFER_MS = 40_000

        const val AUDITION_BUFFER_BYTES = 24 * 1024 * 1024

        const val AUDITION_RELEASE_MS = 250L

        const val DURATION_SETTLE_MS = 8_000L

        const val MAX_RECOVERIES = 2

        const val MAX_CONSECUTIVE_SKIPS = 4

        const val PERMANENT_CAUSE_DEPTH = 8

        const val RECOVERY_DELAY_MS = 350L

        const val AUTOPLAY_EMPTY_REFRESH_DELAY_MS = 2_000L

        const val MAX_AUTOPLAY_EMPTY_REFRESHES = 1

        const val AUTOPLAY_WATCHDOG_MS = 15_000L

        const val PARTY_QUEUE_ECHO_TIMEOUT_MS = 5_000L
    }
}

private open class FfmpegFallbackRenderersFactory(context: Context) : DefaultRenderersFactory(context) {
    override fun buildAudioRenderers(
        context: Context,
        extensionRendererMode: Int,
        mediaCodecSelector: MediaCodecSelector,
        enableDecoderFallback: Boolean,
        audioSink: AudioSink,
        eventHandler: Handler,
        eventListener: AudioRendererEventListener,
        out: ArrayList<Renderer>,
    ) {
        super.buildAudioRenderers(
            context,
            extensionRendererMode,
            withoutUnreliablePlatformDecoders(mediaCodecSelector),
            enableDecoderFallback,
            audioSink,
            eventHandler,
            eventListener,
            out,
        )
        out.add(FfmpegAudioRenderer(eventHandler, eventListener, audioSink))
    }
}

private fun withoutUnreliablePlatformDecoders(selector: MediaCodecSelector) =
    MediaCodecSelector { mimeType, requiresSecureDecoder, requiresTunnelingDecoder ->
        if (mimeType == MimeTypes.AUDIO_ALAC && ffmpegDecodesAlac) {
            emptyList()
        } else {
            selector.getDecoderInfos(mimeType, requiresSecureDecoder, requiresTunnelingDecoder)
        }
    }

private val ffmpegDecodesAlac by lazy { FfmpegLibrary.supportsFormat(MimeTypes.AUDIO_ALAC) }

internal fun lyricsSettingChanges(
    synced: Flow<Boolean>,
    sources: Flow<Set<LyricsSource>>,
    order: Flow<List<LyricsSource>>,
    prioritizeSyllableSync: Flow<Boolean>,
): Flow<List<Any>> = combine(synced, sources, order, prioritizeSyllableSync) { s, src, o, p ->
    listOf(s, src, o, p)
}.distinctUntilChanged()

internal fun sleepPauseTarget(sessionPlayer: Player?, localPlayer: Player?): Player? = sessionPlayer ?: localPlayer

internal fun safeCurrentIndex(current: Int, count: Int): Int =
    if (count <= 0) 0 else current.coerceIn(0, count - 1)

internal fun shouldDeferVersionSwap(remoteSpeakerActive: Boolean): Boolean = remoteSpeakerActive

internal fun retireThenStart(oldActive: ExoPlayer, oldSpare: ExoPlayer, newActive: ExoPlayer, playWhenReady: Boolean) {
    oldActive.release()
    oldSpare.release()
    newActive.playWhenReady = playWhenReady
}

private fun Context.holdsMediaControlGrant(controller: MediaSession.ControllerInfo): Boolean {
    if (controller.packageName in NotificationManagerCompat.getEnabledListenerPackages(this)) return true
    return listOf(
        "android.permission.MEDIA_CONTENT_CONTROL",
        "android.permission.STATUS_BAR_SERVICE",
    ).any { checkPermission(it, -1, controller.uid) == PackageManager.PERMISSION_GRANTED }
}

private val TRUSTED_CONTROLLER_PACKAGES = setOf(
    "android",
    "com.android.systemui",
    "com.android.bluetooth",
    "com.google.android.gms",
    "com.google.android.googlequicksearchbox",
    "com.google.android.projection.gearhead",
)

private const val MOOD_PREFIX = "mood:"

internal fun <T> ofAccount(value: T?, cachedFor: String?, current: String?): T? = value.takeIf { cachedFor == current }

internal data class AutoBrowseRowId(val token: String, val index: Int, val videoId: String?, val parentId: String?)

private fun String.idPart() = java.net.URLEncoder.encode(this, "UTF-8")
private fun String.fromIdPart() = takeIf { it.isNotEmpty() }?.let { java.net.URLDecoder.decode(it, "UTF-8") }

internal fun autoBrowseRowId(token: String, index: Int, videoId: String, parentId: String?): String =
    "auto-browse:$token:$index:${videoId.idPart()}:${parentId.orEmpty().idPart()}"

internal fun parseAutoBrowseRowId(id: String): AutoBrowseRowId? {
    val parts = id.split(':')
    if (parts.size !in setOf(3, 5) || parts[0] != "auto-browse") return null
    val index = parts[2].toIntOrNull() ?: return null
    return AutoBrowseRowId(parts[1], index, parts.getOrNull(3)?.fromIdPart(), parts.getOrNull(4)?.fromIdPart())
}

internal fun autoShuffleId(token: String, parentId: String?): String =
    "auto-shuffle:$token:${parentId.orEmpty().idPart()}"

internal fun parseAutoShuffleId(id: String): Pair<String, String?>? {
    val parts = id.split(':')
    if (parts.size !in 2..3 || parts[0] != "auto-shuffle") return null
    return parts[1] to parts.getOrNull(2)?.fromIdPart()
}

internal fun moodMediaId(browseId: String, params: String?): String = "$MOOD_PREFIX$browseId|${params.orEmpty()}"

internal fun parseMoodMediaId(id: String): Pair<String, String?>? {
    if (!id.startsWith(MOOD_PREFIX)) return null
    val browseId = id.removePrefix(MOOD_PREFIX).substringBefore('|', missingDelimiterValue = "")
    if (browseId.isEmpty()) return null
    return browseId to id.substringAfter('|').ifEmpty { null }
}

internal fun shuffleStartIndex(songs: List<Song>, random: kotlin.random.Random = kotlin.random.Random): Int? =
    songs.indices.filter { !songs[it].isUnresolvedSpotify }.randomOrNull(random)

internal fun offlineQueryMatches(query: String, title: String, artist: String): Boolean {
    val words = query.foldForMatch().split(MATCH_SEPARATORS).filter { it.isNotEmpty() }
    val needles = words.filter { it.length > 2 }.ifEmpty { words }
    if (needles.isEmpty()) return false
    val haystack = "$title $artist".foldForMatch()
    val haystackWords = haystack.split(MATCH_SEPARATORS)
    return needles.all { needle ->
        if (needle.writtenWithoutSpaces()) needle in haystack else haystackWords.any { it.startsWith(needle) }
    }
}

internal fun offlineMatchScore(query: String, title: String, artist: String): Int {
    val words = query.foldForMatch().split(MATCH_SEPARATORS).filter { it.isNotEmpty() }
    val haystackWords = "$title $artist".foldForMatch().split(MATCH_SEPARATORS)
    val wordHits = words.count { word -> haystackWords.any { it.startsWith(word) } }
    val titleWords = title.foldForMatch().split(MATCH_SEPARATORS).filter { it.isNotEmpty() }.joinToString(" ")
    val asked = words.joinToString(" ")
    val titleIsAsked = titleWords.isNotEmpty() && (asked == titleWords || asked.startsWith("$titleWords "))
    return wordHits + if (titleIsAsked) 1 else 0
}

private val MATCH_SEPARATORS = Regex("[\\s\\p{P}]+")
private val COMBINING_MARKS = Regex("\\p{Mn}+")
private val UNSPACED_SCRIPTS = setOf(
    Character.UnicodeScript.HAN, Character.UnicodeScript.HIRAGANA, Character.UnicodeScript.KATAKANA,
    Character.UnicodeScript.THAI, Character.UnicodeScript.LAO, Character.UnicodeScript.KHMER,
    Character.UnicodeScript.MYANMAR,
)

private fun String.foldForMatch(): String =
    java.text.Normalizer.normalize(lowercase(Locale.ROOT), java.text.Normalizer.Form.NFD)
        .replace(COMBINING_MARKS, "")

private fun String.writtenWithoutSpaces(): Boolean = any { Character.UnicodeScript.of(it.code) in UNSPACED_SCRIPTS }

internal fun isControllerAllowed(
    packageName: String,
    ownPackage: String,
    trusted: Boolean,
    automotive: Boolean,
    autoCompanion: Boolean,
    mediaControlGranted: Boolean = false,
): Boolean = packageName == ownPackage ||
    trusted ||
    mediaControlGranted ||
    automotive ||
    autoCompanion ||
    packageName in TRUSTED_CONTROLLER_PACKAGES

