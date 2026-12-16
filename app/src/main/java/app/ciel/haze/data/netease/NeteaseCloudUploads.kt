package app.ciel.haze.data.netease

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import app.ciel.haze.auth.NeteaseAccount
import app.ciel.haze.data.model.Song
import app.ciel.haze.auth.neteaseErrorText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Device files going up to the signed-in NetEase cloud drive, by song id. Outlives the menu that started them. */
object NeteaseCloudUploads {
    sealed interface State {
        data object Running : State
        data object Done : State
        data class Failed(@androidx.annotation.StringRes val reason: Int) : State
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _active = MutableStateFlow<Map<String, State>>(emptyMap())
    val active: StateFlow<Map<String, State>> = _active

    fun isUploadable(song: Song) = song.videoId.startsWith("content://") || song.videoId.startsWith("file://")

    fun start(context: Context, song: Song) {
        if (_active.value[song.videoId] == State.Running) return
        _active.update { it + (song.videoId to State.Running) }
        val resolver = context.applicationContext.contentResolver
        scope.launch {
            val result = try {
                val uri = Uri.parse(song.videoId)
                var name = uri.lastPathSegment ?: "track"
                var size = -1L
                resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
                    if (c.moveToFirst()) {
                        c.getString(0)?.let { name = it }
                        if (!c.isNull(1)) size = c.getLong(1)
                    }
                }
                if (size < 0) size = resolver.openFileDescriptor(uri, "r")?.use { it.statSize } ?: -1
                if (size <= 0) {
                    State.Failed(app.ciel.haze.R.string.netease_error_unreadable_file)
                } else {
                    NeteaseAccount.client().cloudUpload(
                        name = name,
                        size = size,
                        open = { resolver.openInputStream(uri) ?: throw java.io.FileNotFoundException(name) },
                        title = song.title,
                        artist = song.artist,
                        album = song.albumName.orEmpty(),
                    )
                    State.Done
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                State.Failed(if (e is java.io.IOException) app.ciel.haze.R.string.netease_error_unreadable_file else neteaseErrorText(e))
            }
            _active.update { it + (song.videoId to result) }
        }
    }
}
