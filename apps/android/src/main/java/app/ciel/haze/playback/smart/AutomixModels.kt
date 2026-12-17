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
    val STEMS = Model(
        "stems_scnet_q8.onnx",
        26_844_529,
        "232235bc4db7dd0d3a8af381a15e17136be11fdd471da190237332da0d2f65c3",
    )
    private val ENGINES = mapOf(
        "arm64-v8a" to Model("libonnxruntime-arm64-v8a.so", 18_344_112, "a4a0bc1aa09e536077a71fa602fd6c3076180c43f0b27a216b1ed044efa37f62"),
        "armeabi-v7a" to Model("libonnxruntime-armeabi-v7a.so", 12_201_940, "7248d80245580fb2afbe473849b1702b6a32e5e9d73e9b2e98ba21c4d35b4c5c"),
        "x86_64" to Model("libonnxruntime-x86_64.so", 20_320_552, "deb19a13c5fd2b958dccda61694695aac1997652bc4b208fb8ff72bd617d0c5f"),
    )
    private val ENGINE: Model? = run {
        val abis = if (android.os.Process.is64Bit()) android.os.Build.SUPPORTED_64_BIT_ABIS else android.os.Build.SUPPORTED_32_BIT_ABIS
        abis.firstNotNullOfOrNull { ENGINES[it] }
    }
    private val AUTOMIX = listOfNotNull(ENGINE, BEAT, VOCALS)
    private val KARAOKE = listOfNotNull(ENGINE, STEMS)
    private val EVERY = (AUTOMIX + KARAOKE).distinct()
    @Volatile private var engineLoaded = false

    private fun loadEngine(): Boolean = synchronized(lock) {
        if (engineLoaded) return true
        val engine = ENGINE ?: return false
        val file = runCatching { path(engine) }.getOrNull() ?: return false
        engineLoaded = runCatching { System.load(file) }
            .onFailure { Log.w(TAG, "AI engine failed to load", it) }
            .isSuccess
        engineLoaded
    }

    private fun wanted(): List<Model> =
        if (app.ciel.haze.data.settings.AppSettings.karaokeFeature.value &&
            app.ciel.haze.playback.karaoke.KaraokeDevice.mayRun
        ) EVERY else AUTOMIX

    val totalBytes: Long get() = wanted().sumOf { it.bytes }

    val missingBytes: Long get() = wanted().filterNot(::isPresent).sumOf { it.bytes }

    val presentBytes: Long get() = EVERY.filter(::isPresent).sumOf { it.bytes }

    sealed interface State {
        data object Ready : State
        data object Missing : State
        data class Downloading(val fraction: Float) : State
        data object Failed : State
    }

    private val _state = MutableStateFlow<State>(State.Missing)
    val state: StateFlow<State> = _state.asStateFlow()

    private const val TAG = "AutomixModels"

    private const val RETRY_AFTER_MS = 2 * 60_000L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Any()
    @Volatile private var filesDir: File? = null
    private var job: Job? = null
    private var failedAt = 0L

    fun install(context: Context) {
        synchronized(lock) {
            if (filesDir != null) return
            filesDir = context.applicationContext.filesDir
            assetSource = context.applicationContext.assets
        }
        OrtNative.ready = ::loadEngine
        if (wanted().all(::isPresent)) _state.value = State.Ready
        scope.launch {
            AppSettings.smartFadeEnabled.collect { on ->
                if (on) request(AUTOMIX, force = true)
            }
        }
    }

    fun path(model: Model): String {
        val file = fileFor(model) ?: throw FileNotFoundException("AutomixModels.install was never called")
        if (isPresent(model)) return file.absolutePath
        request(if (model in KARAOKE) KARAOKE else AUTOMIX, force = false)
        throw FileNotFoundException("${model.fileName} has not been downloaded yet")
    }

    fun download() = request(wanted(), force = true)

    fun downloadKaraoke() = request(KARAOKE, force = true)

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

    private fun settle() {
        _state.value = if (wanted().all(::isPresent)) State.Ready else State.Missing
    }

    private fun fileFor(model: Model): File? = filesDir?.let { File(it, model.fileName) }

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
