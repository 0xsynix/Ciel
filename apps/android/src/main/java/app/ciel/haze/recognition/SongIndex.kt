package app.ciel.haze.recognition

import android.content.Context
import android.media.MediaDataSource
import android.net.Uri
import android.util.Log
import app.ciel.haze.data.LocalMediaRepository
import app.ciel.haze.download.Downloads
import app.ciel.haze.playback.smart.AudioDecoder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileInputStream

/**
 * Fingerprints of the songs stored on this phone, so a recording can be
 * recognised with no connection. Built a song at a time in the background and
 * kept in one file; a song deleted from Downloads drops out on the next build.
 */
object SongIndex {
    private const val TAG = "SongIndex"
    private const val FILE = "recognition_index.bin"
    private const val VERSION = 1
    /** Six minutes covers nearly every song; a longer one is matched on its first six. */
    private const val MAX_SECONDS = 360.0

    class Entry(val videoId: String, val title: String, val artist: String, val frames: IntArray)

    private val lock = Mutex()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** Brings the index up to date in the background; safe to call often. */
    fun refresh(context: Context) {
        val app = context.applicationContext
        scope.launch { runCatching { update(app) }.onFailure { Log.w(TAG, "Index update failed", it) } }
    }
    @Volatile private var entries: List<Entry>? = null

    suspend fun match(context: Context, clip: IntArray): Pair<Entry, Double>? = withContext(Dispatchers.Default) {
        // Not behind the lock: a build in progress must not hold up a recognition,
        // which then matches against the songs indexed so far.
        loadLocked(context).map { it to FingerprintMatch.similarity(clip, it.frames) }.maxByOrNull { it.second }
    }

    suspend fun songsOnDevice(context: Context) =
        (Downloads.getDownloadedSongs(context) + LocalMediaRepository.getLocalMusic(context)).distinctBy { it.videoId }

    /** Fingerprints new local files and Ciel downloads and forgets deleted songs. */
    suspend fun update(context: Context) = withContext(Dispatchers.IO) {
        lock.withLock {
            val songs = songsOnDevice(context)
            val saved = Downloads.saved.value
            val known = loadLocked(context).associateBy { it.videoId }
            val next = ArrayList<Entry>(songs.size)
            var added = 0
            for (song in songs) {
                known[song.videoId]?.let { next += it; continue }
                val uri = saved[song.videoId] ?: song.localUri ?: continue
                fingerprintFile(context, Uri.parse(uri))?.let { next += Entry(song.videoId, song.title, song.artist, it.frames); added++ }
            }
            if (added > 0 || next.size != known.size) save(context, next)
            entries = next
        }
    }

    private fun loadLocked(context: Context): List<Entry> = entries ?: runCatching {
        DataInputStream(File(context.filesDir, FILE).inputStream().buffered()).use { input ->
            check(input.readInt() == VERSION)
            List(input.readInt()) {
                val id = input.readUTF(); val title = input.readUTF(); val artist = input.readUTF()
                Entry(id, title, artist, IntArray(input.readInt()) { input.readInt() })
            }
        }
    }.getOrDefault(emptyList()).also { entries = it }

    private fun save(context: Context, list: List<Entry>) {
        val target = File(context.filesDir, FILE)
        val part = File(context.filesDir, "$FILE.part")
        DataOutputStream(part.outputStream().buffered()).use { out ->
            out.writeInt(VERSION); out.writeInt(list.size)
            for (e in list) {
                out.writeUTF(e.videoId); out.writeUTF(e.title); out.writeUTF(e.artist)
                out.writeInt(e.frames.size); e.frames.forEach(out::writeInt)
            }
        }
        part.renameTo(target)
    }

    private fun fingerprintFile(context: Context, uri: Uri): Fingerprint? = runCatching {
        context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
            val source = FileDataSource(FileInputStream(pfd.fileDescriptor), pfd.statSize)
            val (pcm, _) = AudioDecoder.decodeRegion(source, 0.0, MAX_SECONDS) ?: return null
            Chromaprint.fingerprint(toShorts(pcm.samples), pcm.sampleRate.toInt(), 1)
        }
    }.onFailure { Log.w(TAG, "Could not fingerprint $uri", it) }.getOrNull()

    internal fun toShorts(samples: FloatArray) = ShortArray(samples.size) { (samples[it].coerceIn(-1f, 1f) * 32767f).toInt().toShort() }

    /** MediaExtractor's random-access reads, over a file descriptor's channel. */
    private class FileDataSource(stream: FileInputStream, private val length: Long) : MediaDataSource() {
        private val channel = stream.channel
        override fun readAt(position: Long, buffer: ByteArray, offset: Int, size: Int): Int {
            if (position >= length) return -1
            return channel.read(java.nio.ByteBuffer.wrap(buffer, offset, size), position)
        }
        override fun getSize(): Long = length
        override fun close() = channel.close()
    }

}
