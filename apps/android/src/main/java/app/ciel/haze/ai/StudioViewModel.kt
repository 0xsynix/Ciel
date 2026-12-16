package app.ciel.haze.ai

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.ciel.haze.data.intelligence.DraftTrack
import app.ciel.haze.data.intelligence.PlaylistBrief
import app.ciel.haze.data.intelligence.PlaylistEngine
import app.ciel.haze.data.intelligence.PlaylistRanker
import app.ciel.haze.data.intelligence.RuleIntentParser
import app.ciel.haze.data.intelligence.StudioProgress
import app.ciel.haze.ui.screens.StudioUiState
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** AI Playlist Studio: a description in, an editable, playable draft out. */
class StudioViewModel : ViewModel() {

    private val _state = MutableStateFlow(StudioUiState())
    val state: StateFlow<StudioUiState> = _state.asStateFlow()
    private var job: Job? = null
    private val excluded = HashSet<String>()

    // Opening Studio is turning its feature on, so its text model arrives on its own.
    init { AiModels.ensure(AiModels.Id.TEXT_EMBEDDING) }

    fun setPrompt(text: String) = _state.update { it.copy(prompt = text) }

    /** Reads the prompt into a brief the listener can adjust before searching. */
    fun interpret() {
        val prompt = _state.value.prompt.trim()
        if (prompt.isEmpty()) return
        _state.update { it.copy(brief = RuleIntentParser.parse(prompt)) }
    }

    fun updateBrief(brief: PlaylistBrief) = _state.update { it.copy(brief = brief.validated()) }

    /** Searches and builds the draft; tracks the listener locked stay put. */
    fun generate() {
        if (_state.value.brief == null) interpret()
        val brief = _state.value.brief ?: return
        val locked = _state.value.draft.filter { it.locked }
        start(brief, locked)
    }

    /** Fills the gaps left by removed songs without touching the ones still there. */
    fun refill() {
        val brief = _state.value.brief ?: return
        start(brief, _state.value.draft.map { it.copy(locked = true) }, keepLockFlags = _state.value.draft)
    }

    fun cancel() {
        job?.cancel()
        _state.update { it.copy(running = false) }
    }

    fun toggleLock(track: DraftTrack) = _state.update { s ->
        s.copy(draft = s.draft.map { if (same(it, track)) it.copy(locked = !it.locked) else it })
    }

    fun remove(track: DraftTrack) {
        excluded += track.song.videoId
        TasteFeedback.record(TasteFeedback.Kind.REMOVED_FROM_DRAFT, track.song)
        _state.update { s -> s.copy(draft = s.draft.filterNot { same(it, track) }) }
    }

    fun move(from: Int, to: Int) = _state.update { s ->
        if (from !in s.draft.indices || to !in s.draft.indices) s
        else s.copy(draft = s.draft.toMutableList().apply { add(to, removeAt(from)) })
    }

    /** Uses the song's artist as a reference and searches again around it. */
    fun moreLikeThis(track: DraftTrack) {
        TasteFeedback.record(TasteFeedback.Kind.MORE_LIKE_THIS, track.song)
        val brief = _state.value.brief ?: return
        val artist = track.song.artist.substringBefore(",").trim()
        updateBrief(brief.copy(seedArtists = (listOf(artist) + brief.seedArtists).distinct()))
        // The song asked about stays in the new draft.
        _state.update { s -> s.copy(draft = s.draft.map { if (same(it, track)) it.copy(locked = true) else it }) }
        generate()
    }

    fun lessLikeThis(track: DraftTrack) {
        TasteFeedback.record(TasteFeedback.Kind.LESS_LIKE_THIS, track.song)
        remove(track)
    }

    fun saved(message: String) {
        _state.value.draft.forEach { TasteFeedback.record(TasteFeedback.Kind.SAVED_DRAFT, it.song) }
        _state.update { it.copy(savedMessage = message) }
    }

    private fun start(brief: PlaylistBrief, locked: List<DraftTrack>, keepLockFlags: List<DraftTrack>? = null) {
        job?.cancel()
        _state.update { it.copy(running = true, savedMessage = null) }
        job = viewModelScope.launch {
            val engine = PlaylistEngine(
                providers = listOf(YtSongProvider, YtPlaylistProvider, YtArtistRadioProvider) + MusicSourceProvider.active(),
                taste = localTaste(),
                // shortcut: no semantic scorer until a verified text model is published (see ModelCatalog).
                semantic = null,
            )
            engine.generate(brief, locked, excluded).collect { p ->
                _state.update { it.copy(progress = p, draft = restoreLocks(p, keepLockFlags), running = !p.done) }
            }
        }
    }

    /** After a refill, songs that were only locked to keep them in place go back to unlocked. */
    private fun restoreLocks(p: StudioProgress, before: List<DraftTrack>?): List<DraftTrack> {
        if (before == null) return p.draft
        val wasLocked = before.filter { it.locked }.map { PlaylistRanker.identity(it.song) }.toSet()
        return p.draft.map { if (it.locked) it.copy(locked = PlaylistRanker.identity(it.song) in wasLocked) else it }
    }

    private fun same(a: DraftTrack, b: DraftTrack) = a.song.videoId == b.song.videoId
}
