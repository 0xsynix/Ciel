package app.ciel.haze.data

import android.content.Context
import android.content.SharedPreferences
import app.ciel.haze.data.model.ShelfItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

/**
 * Albums and playlists saved, and artists followed, while signed out: kept on
 * this device as the cards Library draws, since there is no account to hold them.
 * Newest first.
 */
object GuestLibrary {
    private const val KEY_SAVED = "saved"
    private const val KEY_FOLLOWED = "followed"

    private lateinit var prefs: SharedPreferences
    private val _saved = MutableStateFlow<List<ShelfItem>>(emptyList())
    private val _followed = MutableStateFlow<List<ShelfItem>>(emptyList())
    val saved: StateFlow<List<ShelfItem>> = _saved.asStateFlow()
    val followed: StateFlow<List<ShelfItem>> = _followed.asStateFlow()

    fun init(context: Context) {
        prefs = context.getSharedPreferences("ciel_guest_library", Context.MODE_PRIVATE)
        _saved.value = read(KEY_SAVED)
        _followed.value = read(KEY_FOLLOWED)
    }

    fun isSaved(browseId: String): Boolean = _saved.value.any { it.browseId == browseId }
    fun isFollowed(browseId: String): Boolean = _followed.value.any { it.browseId == browseId }

    /** Returns whether [item] is saved now. */
    fun toggleSaved(item: ShelfItem): Boolean = toggle(_saved, KEY_SAVED, item)

    /** Returns whether [item] is followed now. */
    fun toggleFollowed(item: ShelfItem): Boolean = toggle(_followed, KEY_FOLLOWED, item)

    /** Adds the cards not already here; returns how many were added. */
    @Synchronized
    fun merge(saved: List<ShelfItem>, followed: List<ShelfItem>): Int =
        add(_saved, KEY_SAVED, saved) + add(_followed, KEY_FOLLOWED, followed)

    private fun add(flow: MutableStateFlow<List<ShelfItem>>, key: String, items: List<ShelfItem>): Int {
        val known = flow.value.mapTo(HashSet()) { it.browseId }
        val fresh = items.filter { it.browseId != null && known.add(it.browseId) }
        if (fresh.isNotEmpty()) {
            flow.value = flow.value + fresh
            persist(key, flow.value)
        }
        return fresh.size
    }

    @Synchronized
    private fun toggle(flow: MutableStateFlow<List<ShelfItem>>, key: String, item: ShelfItem): Boolean {
        val id = item.browseId ?: return false
        val had = flow.value.any { it.browseId == id }
        flow.value = if (had) flow.value.filterNot { it.browseId == id } else listOf(item) + flow.value
        persist(key, flow.value)
        return !had
    }

    private fun persist(key: String, items: List<ShelfItem>) {
        if (!::prefs.isInitialized) return
        val array = JSONArray()
        items.forEach { array.put(it.toJson()) }
        prefs.edit().putString(key, array.toString()).apply()
    }

    private fun read(key: String): List<ShelfItem> = runCatching {
        val array = JSONArray(prefs.getString(key, null) ?: return emptyList())
        (0 until array.length()).mapNotNull { i -> shelfFrom(array.getJSONObject(i)) }
    }.getOrDefault(emptyList())

    internal fun shelfFrom(obj: JSONObject): ShelfItem? {
        val id = obj.optString("browseId").takeIf { it.isNotEmpty() } ?: return null
        return ShelfItem(
            title = obj.optString("title"),
            subtitle = obj.optString("subtitle"),
            thumbnailUrl = obj.optString("thumbnailUrl").takeIf { it.isNotEmpty() },
            videoId = null,
            browseId = id,
        )
    }

    internal fun ShelfItem.toJson() = JSONObject()
        .put("browseId", browseId)
        .put("title", title)
        .put("subtitle", subtitle)
        .putOpt("thumbnailUrl", thumbnailUrl)
}
