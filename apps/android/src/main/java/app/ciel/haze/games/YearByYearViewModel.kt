package app.ciel.haze.games

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.ciel.haze.ai.YtSongProvider
import app.ciel.haze.data.YtMusicRepository
import app.ciel.haze.data.intelligence.DiscoveryQuery
import app.ciel.haze.data.intelligence.QueryKind
import app.ciel.haze.data.model.PlaylistPrivacy
import app.ciel.haze.data.model.Song
import app.ciel.haze.ui.playlistImportBatches
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class YearByYearUiState(
    /** The open challenge, or null for the list of challenges. */
    val openId: String? = null,
    /** The year whose candidates are on screen. */
    val year: Int? = null,
    val loading: Boolean = false,
    val loadFailed: Boolean = false,
    val syncing: Boolean = false,
    val syncFailed: Boolean = false,
)

/** Year by Year in Playlist Studio: game flow only; the store owns sessions and their playlists. */
class YearByYearViewModel : ViewModel() {
    val sessions = YearByYearStore.sessions
    private val _state = MutableStateFlow(YearByYearUiState())
    val state = _state.asStateFlow()
    private var load: Job? = null

    fun create(title: String, startYear: Int, endYear: Int, perYear: Int, genre: String) =
        open(YearByYearStore.create(title, startYear, endYear, perYear, genre).id)

    /** Resumes where the challenge left off, and mends its playlist if a write was cut short. */
    fun open(id: String) {
        YearByYearStore.repair(id)
        _state.value = YearByYearUiState(openId = id)
        showYear(YearByYearStore.get(id)?.nextYear)
    }

    fun close() {
        load?.cancel()
        _state.value = YearByYearUiState()
    }

    /** Shows [year]'s candidates: kept ones on a revisit, a search on the first visit. */
    fun showYear(year: Int?) {
        load?.cancel()
        _state.update { it.copy(year = year, loading = false, loadFailed = false) }
        val s = _state.value.openId?.let(YearByYearStore::get) ?: return
        if (year == null || !s.candidates[year].isNullOrEmpty()) return
        _state.update { it.copy(loading = true) }
        load = viewModelScope.launch {
            // shortcut: candidates are YouTube Music's results for "<year> hits", not checked against release dates; verify via album years when a source exposes them.
            val query = listOf(s.genre, "$year", "hits").filter { it.isNotBlank() }.joinToString(" ")
            val taken = s.winners.filterKeys { it != year }.values.mapTo(HashSet()) { it.videoId }
            val found = runCatching { YtSongProvider.discover(DiscoveryQuery(query, QueryKind.SONGS, null, 1f), s.perYear * 3) }
                .getOrDefault(emptyList())
                .filter { it.videoId.isNotBlank() && it.videoId !in taken }
                .distinctBy { it.videoId }
                .take(s.perYear)
            if (found.isNotEmpty()) YearByYearStore.setCandidates(s.id, year, found)
            _state.update { it.copy(loading = false, loadFailed = found.isEmpty()) }
        }
    }

    /** Saves the winner, then moves on to the next year still open. */
    fun choose(song: Song) {
        val id = _state.value.openId ?: return
        val year = _state.value.year ?: return
        YearByYearStore.choose(id, year, song)
        showYear(YearByYearStore.get(id)?.nextYear)
    }

    fun delete(id: String) {
        if (_state.value.openId == id) close()
        YearByYearStore.delete(id)
    }

    /**
     * Copies the finished playlist to YouTube Music once. Gameplay never waits
     * on it, and the local playlist stays the record whatever happens here.
     */
    fun syncToYouTubeMusic() {
        val s = _state.value.openId?.let(YearByYearStore::get) ?: return
        if (!s.complete || s.remotePlaylistId != null || _state.value.syncing) return
        _state.update { it.copy(syncing = true, syncFailed = false) }
        viewModelScope.launch {
            val batches = playlistImportBatches(s.winnerSongs().map { it.videoId })
            // shortcut: if a later batch fails the remote playlist is left partial and a retry makes a new one; resume by remote id if playlists over 50 years become common.
            val result = YtMusicRepository.createPlaylist(s.title, PlaylistPrivacy.PRIVATE, batches.firstOrNull().orEmpty())
                .mapCatching { remoteId ->
                    batches.drop(1).forEach { YtMusicRepository.addToPlaylist(remoteId, it).getOrThrow() }
                    remoteId
                }
            result.onSuccess { YearByYearStore.markSynced(s.id, it) }
            _state.update { it.copy(syncing = false, syncFailed = result.isFailure) }
        }
    }
}
