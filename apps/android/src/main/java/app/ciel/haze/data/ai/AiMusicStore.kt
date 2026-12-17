package app.ciel.haze.data.ai

import android.content.Context
import android.content.SharedPreferences
import app.ciel.haze.data.innertube.Innertube
import app.ciel.haze.data.model.Song
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Collections

object AiMusicStore {
    private const val PREF_NAME = "ciel_ai_music"
    private const val KEY_HIDE = "hide_ai_music"
    private const val KEY_REPORTED = "reported"
    private const val KEY_LABELED = "labeled"
    private const val KEY_ARTISTS = "blocked_artists"
    private const val KEY_HIDE_LONG = "hide_long_songs"

    private var prefs: SharedPreferences? = null
    private val checked: MutableSet<String> = Collections.synchronizedSet(HashSet())

    private val _hideAll = MutableStateFlow(false)
    val hideAll = _hideAll.asStateFlow()
    private val _hideLong = MutableStateFlow(false)
    val hideLong = _hideLong.asStateFlow()
    private val _reported = MutableStateFlow<Set<String>>(emptySet())
    val reported = _reported.asStateFlow()
    private val _revision = MutableStateFlow(0)
    val revision = _revision.asStateFlow()

    fun init(context: Context) {
        val p = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        prefs = p
        _hideAll.value = p.getBoolean(KEY_HIDE, false)
        _reported.value = p.getStringSet(KEY_REPORTED, emptySet()).orEmpty().toSet()
        AiMusic.hideAll = _hideAll.value
        _hideLong.value = p.getBoolean(KEY_HIDE_LONG, false)
        LongSongs.hideAll = _hideLong.value
        AiMusic.reported = _reported.value
        AiMusic.labeled = p.getStringSet(KEY_LABELED, emptySet()).orEmpty().toSet()
        AiMusic.blockedArtists = p.getStringSet(KEY_ARTISTS, emptySet()).orEmpty().toSet()
    }

    fun setHideAll(value: Boolean) {
        _hideAll.value = value
        AiMusic.hideAll = value
        prefs?.edit()?.putBoolean(KEY_HIDE, value)?.apply()
        _revision.value++
    }

    fun setHideLong(value: Boolean) {
        _hideLong.value = value
        LongSongs.hideAll = value
        prefs?.edit()?.putBoolean(KEY_HIDE_LONG, value)?.apply()
        _revision.value++
    }

    fun isReported(videoId: String) = videoId in _reported.value

    fun report(song: Song) = setReported(_reported.value + song.videoId, AiMusic.blockedArtists + AiMusic.artistKeys(song))

    fun unreport(song: Song) = setReported(_reported.value - song.videoId, AiMusic.blockedArtists - AiMusic.artistKeys(song))

    private fun setReported(ids: Set<String>, artists: Set<String>) {
        _reported.value = ids
        AiMusic.reported = ids
        AiMusic.blockedArtists = artists
        prefs?.edit()?.putStringSet(KEY_REPORTED, ids)?.putStringSet(KEY_ARTISTS, artists)?.apply()
        _revision.value++
    }

    suspend fun youtubeLabelsAi(videoId: String): Boolean {
        if (videoId in AiMusic.labeled) return true
        if (!checked.add(videoId)) return false
        val labeled = runCatching { AiMusic.youtubeSaysAi(Innertube.webNext(videoId)) }
            .onFailure { checked.remove(videoId) }
            .getOrDefault(false)
        if (labeled) {
            val ids = AiMusic.labeled + videoId
            AiMusic.labeled = ids
            prefs?.edit()?.putStringSet(KEY_LABELED, ids)?.apply()
        }
        return labeled
    }
}
