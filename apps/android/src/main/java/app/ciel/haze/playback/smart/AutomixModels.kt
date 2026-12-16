package app.ciel.haze.playback.smart

import android.content.Context
import android.os.SystemClock
import android.util.Log
import app.ciel.haze.BuildConfig
import app.ciel.haze.data.Http
import okhttp3.Request
import app.ciel.haze.data.settings.AppSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.security.MessageDigest

/** Installs verified bundled models on demand. An optional model host supplies missing assets. */
object AutomixModels {

    class Model(val fileName: String, val bytes: Long, val sha256: String)

    private var assetSource: android.content.res.AssetManager? = null

    val BEAT = Model(
        BeatTracker.MODEL_ASSET,
        23_138_816,
        "7801f9c1adfd5ff193f37ececa3320bf1fda1ddee2bf7de341cea4c25ffd0acd",
    )
    val VOCALS = Model(
        VocalTracker.MODEL_ASSET,
        9_054_206,
        "a2be987b55a29bc149d3a6ae99b08175d81f85ee292a8ea21f96c3a473bc94cb",
    )
    /**
     * SCNet, as exported by demixr/scnet-executorch v0.1.2 (`scnet_cpu.onnx`), constant-folded
     * and with its LSTM weights in int8: half its time was the LSTMs, and in int8 a segment
     * runs ~30% faster on a phone with stems within ~25 dB of the float model's.
     * Rebuilt by work/scripts/shrink_scnet.py (ORT 1.32 basic folding + LSTM-only dynamic int8).
     */
    val STEMS = Model(
        "stems_scnet_q8.onnx",
        26_844_529,
        "232235bc4db7dd0d3a8af381a15e17136be11fdd471da190237332da0d2f65c3",
    )
    private val AUTOMIX = listOf(BEAT, VOCALS)
    private val KARAOKE = listOf(STEMS)
    private val EVERY = AUTOMIX + KARAOKE

    /** The models this phone has a use for: Karaoke's only once it is on in Settings, and only where it may run. */
    private fun wanted(): List<Model> =
        if (app.ciel.haze.data.settings.AppSettings.karaokeFeature.value &&
            app.ciel.haze.playback.karaoke.KaraokeDevice.mayRun
        ) EVERY else AUTOMIX

    /** The wanted models together, for the settings line that says what is being fetched. */
    val totalBytes: Long get() = wanted().sumOf { it.bytes }

    /** What a Download in settings would fetch now. */
    val missingBytes: Long get() = wanted().filterNot(::isPresent).sumOf { it.bytes }

    /** What the models on disk take up. */
    val presentBytes: Long get() = EVERY.filter(::isPresent).sumOf { it.bytes }

    sealed interface State {
        data object Ready : State
        /** Not on disk, and nothing fetching them: Automix is off, or has not asked yet. */
        data object Missing : State
        data class Downloading(val fraction: Float) : State
        data object Failed : State
    }

    private val _state = MutableStateFlow<State>(State.Missing)
    val state: StateFlow<State> = _state.asStateFlow()

    private const val TAG = "AutomixModels"

    /** After a failed fetch, how long an analysis pass waits before trying again on its own. */
    private const val RETRY_AFTER_MS = 2 * 60_000L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Any()
    @Volatile private var filesDir: File? = null
    private var job: Job? = null
    private var failedAt = 0L

    /**
     * Called once at launch. Settles whether the models are already here and,
     * whenever Automix is (or becomes) on without them, starts fetching them.
     */
    fun install(context: Context) {
        synchronized(lock) {
            if (filesDir != null) return
            filesDir = context.applicationContext.filesDir
            assetSource = context.applicationContext.assets
        }
        if (wanted().all(::isPresent)) _state.value = State.Ready
        scope.launch {
            AppSettings.smartFadeEnabled.collect { on ->
                // Switching Automix on is the user asking for it now, so a
                // recent failure does not hold this attempt back.
                if (on) request(AUTOMIX, force = true)
            }
        }
    }

    /**
     * The path of [model] on disk, for a tracker about to open it.
     *
     * Throws [FileNotFoundException] while it is not there — the trackers treat
     * that like any unreadable model and produce nothing — and makes sure a
     * fetch is under way so a later pass finds it.
     */
    fun path(model: Model): String {
        val file = fileFor(model) ?: throw FileNotFoundException("AutomixModels.install was never called")
        if (isPresent(model)) return file.absolutePath
        request(if (model in KARAOKE) KARAOKE else AUTOMIX, force = false)
        throw FileNotFoundException("${model.fileName} has not been downloaded yet")
    }

    /** Settings' Download / Retry: fetch whatever is missing now, whether or not Automix is on. */
    fun download() = request(wanted(), force = true)

    /** Karaoke switched on: its model now, whatever a recent failure says. */
    fun downloadKaraoke() = request(KARAOKE, force = true)

    /**
     * Karaoke's model only, once this phone has turned out too slow for it: the space
     * goes back and nothing fetches it again. Left alone while a download is running.
     */
    fun deleteKaraoke() {
        synchronized(lock) {
            if (job?.isActive == true) return
            deleteFiles(KARAOKE)
            settle()
        }
    }

    /**
     * Settings' Delete: removes every model (and any half-finished download)
     * to free the space. Refused while a download is running. The caller turns
     * Automix and Karaoke off first, or they would fetch theirs straight back.
     */
    fun delete(): Boolean {
        synchronized(lock) {
            if (job?.isActive == true) return false
            deleteFiles(EVERY)
            failedAt = 0L
            _state.value = State.Missing
        }
        Log.i(TAG, "Automix and Karaoke models deleted")
        return true
    }

    private fun deleteFiles(models: List<Model>) {
        for (model in models) {
            fileFor(model)?.let { file ->
                file.delete()
                File(file.parentFile, "${model.fileName}.part").delete()
            }
        }
    }

    /** The state for what is on disk now, with nothing fetching. */
    private fun settle() {
        _state.value = if (wanted().all(::isPresent)) State.Ready else State.Missing
    }

    private fun fileFor(model: Model): File? = filesDir?.let { File(it, model.fileName) }

    /**
     * A file of exactly the published size is taken as the model. Every copy
     * this class writes is checked against its SHA-256 before it is renamed
     * into place, and the copies older versions unpacked from the APK are the
     * same bytes; a copy cut short by a crash mid-unpack is the wrong size and
     * gets fetched again.
     */
    private fun isPresent(model: Model): Boolean = fileFor(model)?.length() == model.bytes

    private fun request(models: List<Model>, force: Boolean) {
        synchronized(lock) {
            if (filesDir == null || job?.isActive == true) return
            if (models.all(::isPresent)) {
                settle()
                return
            }
            if (!force && failedAt != 0L && SystemClock.elapsedRealtime() - failedAt < RETRY_AFTER_MS) return
            job = scope.launch { fetchMissing(models) }
        }
    }

    private fun fetchMissing(models: List<Model>) {
        val missing = models.filterNot(::isPresent)
        val total = missing.sumOf { it.bytes }.toFloat()
        var done = 0L
        _state.value = State.Downloading(0f)
        try {
            for (model in missing) {
                fetch(model) { read ->
                    _state.value = State.Downloading(((done + read) / total).coerceIn(0f, 1f))
                }
                done += model.bytes
            }
            synchronized(lock) { failedAt = 0L }
            settle()
            Log.i(TAG, "Models ready: ${missing.joinToString { it.fileName }}")
        } catch (e: Exception) {
            Log.w(TAG, "Model download failed", e)
            synchronized(lock) { failedAt = SystemClock.elapsedRealtime() }
            _state.value = State.Failed
        }
    }

    private fun fetch(model: Model, progress: (Long) -> Unit) {
        val target = fileFor(model) ?: return
        val part = File(target.parentFile, "${model.fileName}.part")
        val bundled = assetSource?.let { runCatching { it.open(model.fileName) }.getOrNull() }
        if (bundled != null) {
            bundled.use { input -> part.outputStream().use { input.copyTo(it) } }
        } else {
            val base = BuildConfig.CIEL_MODEL_BASE_URL.trimEnd('/')
            if (base.isBlank()) throw IOException("Model host not configured: ${model.fileName}")
            val request = Request.Builder().url("$base/${model.fileName}").build()
            Http.client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
                val body = response.body ?: throw IOException("Empty model response")
                body.byteStream().use { input ->
                    part.outputStream().use { output ->
                        val buffer = ByteArray(64 * 1024)
                        var total = 0L
                        while (true) {
                            val count = input.read(buffer)
                            if (count < 0) break
                            total += count
                            if (total > model.bytes) throw IOException("Model exceeds expected size")
                            output.write(buffer, 0, count)
                            progress(total)
                        }
                    }
                }
            }
        }
        val digest = MessageDigest.getInstance("SHA-256")
        part.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        val hash = digest.digest().joinToString("") { "%02x".format(it) }
        if (part.length() != model.bytes || hash != model.sha256) {
            part.delete()
            throw IOException("Model asset failed verification: ${model.fileName}")
        }
        progress(model.bytes)

        if (!part.renameTo(target)) {
            part.delete()
            throw IOException("Could not move ${model.fileName} into place")
        }
        progress(model.bytes)
    }
}
