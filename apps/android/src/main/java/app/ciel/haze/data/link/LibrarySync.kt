// SPDX-License-Identifier: GPL-3.0-or-later
// After cielsource's LibrarySync (by haze), cut down to an additive merge.
package app.ciel.haze.data.link

import app.ciel.haze.data.GuestLibrary
import app.ciel.haze.data.OfflinePlaylists
import app.ciel.haze.data.model.ShelfItem
import app.ciel.haze.data.model.Song
import app.ciel.haze.download.Downloads
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

object LibrarySync {
    private const val SHARING = "library_sharing"

    var sharing: Boolean
        get() = LinkHub.prefs.getBoolean(SHARING, false)
        set(value) { LinkHub.prefs.edit().putBoolean(SHARING, value).apply() }

    fun export(): JSONObject {
        val lists = JSONArray()
        OfflinePlaylists.playlists.value.forEach { p ->
            val songs = p.songs.filter { it.localUri == null }
            if (songs.isNotEmpty() || !p.isLiked) {
                lists.put(JSONObject().put("id", p.id).put("title", p.title).put("songs", songs.toJsonArray()))
            }
        }
        val downloads = runBlocking { Downloads.getDownloadedSongs(LinkHub.appContext) }
            .filter { it.videoId.isNotBlank() && !it.videoId.contains("://") }
            .map { it.copy(localUri = null, localPath = null) }
        return JSONObject()
            .put("playlists", lists)
            .put("saved", GuestLibrary.saved.value.toShelfArray())
            .put("followed", GuestLibrary.followed.value.toShelfArray())
            .put("downloads", downloads.toJsonArray())
    }

    fun merge(json: JSONObject): Summary {
        var songs = 0
        json.optJSONArray("playlists")?.forEachObject { o ->
            val id = o.optString("id").ifEmpty { return@forEachObject }
            songs += OfflinePlaylists.merge(id, o.optString("title"), o.optJSONArray("songs").songs())
        }
        val cards = GuestLibrary.merge(
            json.optJSONArray("saved").shelves(),
            json.optJSONArray("followed").shelves(),
        )
        val have = Downloads.saved.value
        val missing = json.optJSONArray("downloads").songs().filter { it.videoId !in have }
        missing.forEach { Downloads.enqueue(LinkHub.appContext, it) }
        return Summary(songs, cards, missing.size)
    }

    data class Summary(val songs: Int, val cards: Int, val downloads: Int)

    suspend fun sync(device: LinkDevice): Result<Summary> = withContext(Dispatchers.IO) {
        runCatching {
            val pulled = merge(JSONObject(LinkRemote.call(device, "GET", "/library.json").getOrThrow()))
            LinkRemote.call(device, "POST", "/library", export()).getOrThrow()
            pulled
        }
    }

    private fun List<Song>.toJsonArray() = JSONArray().also { a -> forEach { with(OfflinePlaylists) { a.put(it.toJson()) } } }
    private fun List<ShelfItem>.toShelfArray() = JSONArray().also { a -> forEach { with(GuestLibrary) { a.put(it.toJson()) } } }
    private fun JSONArray?.songs(): List<Song> = buildList { this@songs?.forEachObject { OfflinePlaylists.songFrom(it)?.let(::add) } }
    private fun JSONArray?.shelves(): List<ShelfItem> = buildList { this@shelves?.forEachObject { GuestLibrary.shelfFrom(it)?.let(::add) } }
    private inline fun JSONArray.forEachObject(block: (JSONObject) -> Unit) {
        for (i in 0 until length()) optJSONObject(i)?.let(block)
    }
}
