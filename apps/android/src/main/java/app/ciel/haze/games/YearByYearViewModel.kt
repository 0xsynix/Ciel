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
    val openId: String? = null,
    val year: Int? = null,
    val loading: Boolean = false,
    val loadFailed: Boolean = false,
    val syncing: Boolean = false,
    val syncFailed: Boolean = false,
)

class YearByYearViewModel : ViewModel() {
    val sessions = YearByYearStore.sessions
    private val _state = MutableStateFlow(YearByYearUiState())
    val state = _state.asStateFlow()
    private var load: Job? = null

    fun create(title: String, startYear: Int, endYear: Int, perYear: Int, genre: String) =
        open(YearByYearStore.create(title, startYear, endYear, perYear, genre).id)

    fun open(id: String) {
        YearByYearStore.repair(id)
        _state.value = YearByYearUiState(openId = id)
        showYear(YearByYearStore.get(id)?.nextYear)
    }

    fun close() {
        load?.cancel()
        _state.value = YearByYearUiState()
    }

    fun showYear(year: Int?) {
        load?.cancel()
        _state.update { it.copy(year = year, loading = false, loadFailed = false) }
        val s = _state.value.openId?.let(YearByYearStore::get) ?: return
        if (year == null || s.candidates[year].orEmpty().count { YearByYear.fits(it.toSong()) } >= s.perYear) return
        _state.update { it.copy(loading = true) }
        load = viewModelScope.launch {
            val query = listOf(s.genre, "$year", "hits").filter { it.isNotBlank() }.joinToString(" ")
            val taken = s.winners.filterKeys { it != year }.values.mapTo(HashSet()) { it.videoId }
            val found = runCatching { YtSongProvider.discover(DiscoveryQuery(query, QueryKind.SONGS, null, 1f), s.perYear * 3) }
                .getOrDefault(emptyList())
                .filter { it.videoId.isNotBlank() && it.videoId !in taken && YearByYear.fits(it) }
                .distinctBy { it.videoId }
                .take(s.perYear)
            if (found.isNotEmpty()) YearByYearStore.setCandidates(s.id, year, found)
            _state.update { it.copy(loading = false, loadFailed = found.isEmpty()) }
        }
    }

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

    fun syncToYouTubeMusic() {
        val s = _state.value.openId?.let(YearByYearStore::get) ?: return
        if (!s.complete || s.remotePlaylistId != null || _state.value.syncing) return
        _state.update { it.copy(syncing = true, syncFailed = false) }
        viewModelScope.launch {
            val batches = playlistImportBatches(s.winnerSongs().map { it.videoId })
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
