package app.ciel.haze.ai

import android.content.Context
import android.util.Log
import app.ciel.haze.data.Http
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.security.MessageDigest

/**
 * Ciel Intelligence's optional models, separate from Automix's. Nothing is
 * bundled: each model is fetched only when the listener asks for it, resumed
 * if the download breaks off, checked against its size and SHA-256, and only
 * then moved into place. Deleting one frees its space and the feature falls
 * back to working without it.
 */
object AiModels {

    enum class Id { TEXT_EMBEDDING, ARTWORK_UPSCALER }

    class ModelFile(val name: String, val url: String, val bytes: Long, val sha256: String)

    class Model(
        val id: Id,
        val title: String,
        val purpose: String,
        val license: String,
        val source: String,
        val version: Int,
        val files: List<ModelFile>,
    ) {
        val bytes get() = files.sumOf { it.bytes }
    }

    sealed interface State {
        data object NotInstalled : State
        data class Downloading(val fraction: Float) : State
        data object Ready : State
        data class Failed(val reason: String) : State
        /** No verified download is published for this model yet. */
        data object Unavailable : State
    }

    /** The models, in the order Settings lists them. See docs/AI_MODEL_CATALOG.md. */
    val catalog: List<Model> = ModelCatalog.models

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _states = MutableStateFlow<Map<Id, State>>(emptyMap())
    val states: StateFlow<Map<Id, State>> = _states.asStateFlow()
    private val jobs = HashMap<Id, Job>()
    private var root: File? = null

    fun init(context: Context) {
        root = File(context.filesDir, "ai/models")
        _states.value = catalog.associate { it.id to settled(it) }
    }

    fun model(id: Id): Model = catalog.first { it.id == id }

    fun isReady(id: Id): Boolean = states.value[id] == State.Ready

    /** The installed copy of [file] of model [id], or null until it is ready. */
    fun file(id: Id, file: String): File? = if (isReady(id)) dir(model(id))?.let { File(it, file) } else null

    /** Fetches [id]'s model if it isn't on the phone yet; called when its feature is turned on or opened. */
    fun ensure(id: Id) {
        val st = states.value[id]
        if (st == State.NotInstalled || st is State.Failed) download(id)
    }

    fun download(id: Id) {
        val model = model(id)
        if (model.files.isEmpty()) return
        synchronized(jobs) {
            if (jobs[id]?.isActive == true) return
            jobs[id] = scope.launch {
                try {
                    var done = 0L
                    model.files.forEach { f ->
                        fetch(model, f) { read -> set(id, State.Downloading(((done + read).toFloat() / model.bytes).coerceIn(0f, 1f))) }
                        done += f.bytes
                    }
                    set(id, settled(model))
                } catch (e: Exception) {
                    Log.w(TAG, "Download of ${model.id} failed", e)
                    set(id, State.Failed(e.message ?: "unknown error"))
                }
            }
        }
    }

    fun cancel(id: Id) {
        synchronized(jobs) { jobs.remove(id)?.cancel() }
        set(id, settled(model(id)))
    }

    fun delete(id: Id) {
        cancel(id)
        dir(model(id))?.deleteRecursively()
        set(id, settled(model(id)))
    }

    fun usedBytes(): Long = root?.walkBottomUp()?.filter { it.isFile }?.sumOf { it.length() } ?: 0L

    private fun settled(model: Model): State = when {
        model.files.isEmpty() -> State.Unavailable
        model.files.all { f -> dir(model)?.let { File(it, f.name).length() == f.bytes } == true } -> State.Ready
        else -> State.NotInstalled
    }

    private fun set(id: Id, state: State) = _states.update { it + (id to state) }

    private fun dir(model: Model): File? = root?.let { File(it, "${model.id.name.lowercase()}/v${model.version}") }

    /** Resumes a .part file with a Range request, verifies it, then renames it into place. */
    private fun fetch(model: Model, file: ModelFile, progress: (Long) -> Unit) {
        val dir = dir(model) ?: throw IOException("Not initialised")
        dir.mkdirs()
        val target = File(dir, file.name)
        if (target.length() == file.bytes) return
        val part = File(dir, file.name + ".part")
        if (part.length() > file.bytes) part.delete()
        val have = part.length()
        val request = Request.Builder().url(file.url).apply { if (have > 0) header("Range", "bytes=$have-") }.build()
        Http.client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
            val append = have > 0 && response.code == 206
            val body = response.body ?: throw IOException("Empty response")
            FileOutputStream(part, append).use { out ->
                var total = if (append) have else 0L
                body.byteStream().use { input ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val n = input.read(buffer)
                        if (n < 0) break
                        total += n
                        if (total > file.bytes) throw IOException("${file.name} is larger than expected")
                        out.write(buffer, 0, n)
                        progress(total)
                    }
                }
            }
        }
        if (part.length() != file.bytes || sha256(part) != file.sha256) {
            part.delete()
            throw IOException("${file.name} failed verification")
        }
        if (!part.renameTo(target)) { part.delete(); throw IOException("Couldn't move ${file.name} into place") }
    }

    private fun sha256(f: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        f.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) { val n = input.read(buffer); if (n < 0) break; digest.update(buffer, 0, n) }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private const val TAG = "AiModels"
}
