package app.ciel.haze.ui.tv.screens

import app.ciel.haze.ui.icons.Glyphs
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.media3.session.MediaController
import app.ciel.haze.data.YouTubeSearch
import app.ciel.haze.data.model.BrowseItem
import app.ciel.haze.data.model.BrowseType
import app.ciel.haze.data.model.EntityType
import app.ciel.haze.data.model.SearchFilter
import app.ciel.haze.data.model.SearchHistoryEntity
import app.ciel.haze.data.model.SearchResult
import app.ciel.haze.data.model.Song
import app.ciel.haze.data.model.UiState
import app.ciel.haze.playback.playSongs
import app.ciel.haze.ui.MainViewModel
import app.ciel.haze.ui.tv.components.TvActivityIndicator
import app.ciel.haze.ui.tv.components.TvButton
import app.ciel.haze.ui.tv.components.TvChromeScrollEffect
import app.ciel.haze.ui.tv.components.TvEmptyState
import app.ciel.haze.ui.tv.components.TvErrorState
import app.ciel.haze.ui.tv.components.TvListRow
import app.ciel.haze.ui.tv.components.TvLockup
import app.ciel.haze.ui.tv.components.TvSegmented
import app.ciel.haze.ui.tv.components.TvShelf
import app.ciel.haze.ui.tv.components.TvShelfTitle
import app.ciel.haze.ui.tv.components.TvSongRow
import app.ciel.haze.ui.tv.components.TvTextField
import app.ciel.haze.ui.tv.dialogs.TvSongMenu
import app.ciel.haze.ui.tv.theme.TvDimensions
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val SearchFilters = listOf(
    SearchFilter.ALL,
    SearchFilter.SONGS,
    SearchFilter.ALBUMS,
    SearchFilter.ARTISTS,
    SearchFilter.PLAYLISTS,
)

@Composable
fun TvSearchScreen(
    viewModel: MainViewModel,
    mediaController: MediaController?,
    onNavigateToDetail: (browseId: String, title: String, subtitle: String, thumbnailUrl: String?, type: BrowseType) -> Unit,
    onNavigateToNowPlaying: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val query by viewModel.query.collectAsState()
    val resultsState by viewModel.results.collectAsState()
    val filter by viewModel.filter.collectAsState()
    val history by viewModel.searchHistory.collectAsState()
    val suggestions by viewModel.suggestions.collectAsState()
    val loadingMore by viewModel.searchLoadingMore.collectAsState()
    val keyboard = LocalSoftwareKeyboardController.current
    val scope = rememberCoroutineScope()
    var menuSong by remember { mutableStateOf<Song?>(null) }
    var youtubeMode by remember { mutableStateOf(false) }
    var youtubeResult by remember { mutableStateOf<UiState<List<Song>>?>(null) }
    var youtubeRetry by remember { mutableIntStateOf(0) }

    LaunchedEffect(query, youtubeMode, youtubeRetry) {
        youtubeResult = null
        val term = query.trim()
        if (!youtubeMode || term.isEmpty()) return@LaunchedEffect
        youtubeResult = UiState.Loading
        delay(350)
        youtubeResult = YouTubeSearch.search(term).fold(
            onSuccess = { UiState.Success(it) },
            onFailure = { UiState.Error(it.message ?: "Could not search YouTube") },
        )
    }


    val listState = rememberLazyListState()
    TvChromeScrollEffect(listState)

    val playSong: (Song) -> Unit = { song ->
        scope.launch { mediaController?.playSongs(listOf(song), 0) }
        onNavigateToNowPlaying()
    }
    val playResult: (Song) -> Unit = { song ->
        viewModel.recordEntity(
            SearchHistoryEntity(
                id = song.videoId,
                title = song.title,
                subtitle = song.artist,
                artworkUrl = song.thumbnailUrl,
                entityType = EntityType.TRACK,
            ),
        )
        playSong(song)
    }
    val openBrowse: (BrowseItem) -> Unit = { item ->
        viewModel.recordEntity(
            SearchHistoryEntity(
                id = item.browseId,
                title = item.title,
                subtitle = item.subtitle,
                artworkUrl = item.thumbnailUrl,
                entityType = when (item.type) {
                    BrowseType.ALBUM -> EntityType.ALBUM
                    BrowseType.ARTIST -> EntityType.ARTIST
                    BrowseType.PLAYLIST -> EntityType.PLAYLIST
                    BrowseType.OTHER -> EntityType.OTHER
                },
            ),
        )
        onNavigateToDetail(item.browseId, item.title, item.subtitle, item.thumbnailUrl, item.type)
    }

    val results = (resultsState as? UiState.Success)?.data
    val deduped = remember(results) { results?.deduplicated().orEmpty() }
    if (results != null && filter != SearchFilter.ALL) {
        val nearEnd by remember(listState) {
            derivedStateOf {
                val last = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
                last >= listState.layoutInfo.totalItemsCount - 3
            }
        }
        LaunchedEffect(nearEnd, results.size) { if (nearEnd) viewModel.loadMoreSearchResults() }
    }

    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = TvDimensions.ContentTop, bottom = 45.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(key = "field") {
            Column(
                modifier = Modifier.padding(horizontal = TvDimensions.SafeMarginHorizontal),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                TvTextField(
                    value = query,
                    onValueChange = viewModel::onQueryChange,
                    placeholder = "Artists, songs, albums and more",
                    leadingIcon = Glyphs.Search,
                    imeAction = ImeAction.Search,
                    onImeAction = {
                        keyboard?.hide()
                        if (youtubeMode) youtubeRetry++ else viewModel.submitSearch()
                    },
                    modifier = Modifier.widthIn(max = 576.dp),
                )
                if (resultsState != null || query.isNotBlank() || youtubeMode) {
                    Spacer(modifier = Modifier.height(14.dp))
                    TvSegmented(
                        options = SearchFilters.map { it.label } + "YouTube",
                        selectedIndex = if (youtubeMode) SearchFilters.size else SearchFilters.indexOf(filter).coerceAtLeast(0),
                        onSelect = {
                            youtubeMode = it == SearchFilters.size
                            if (!youtubeMode) viewModel.onFilterChange(SearchFilters[it])
                        },
                    )
                }
                Spacer(modifier = Modifier.height(11.dp))
            }
        }

        if (youtubeMode) {
            when (val state = youtubeResult) {
                null -> item(key = "youtubeIdle") {
                    TvEmptyState(title = "Search YouTube", message = "Enter a query to find videos.", modifier = Modifier.height(256.dp))
                }
                UiState.Loading -> item(key = "youtubeLoading") {
                    Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { TvActivityIndicator() }
                }
                is UiState.Error -> item(key = "youtubeError") {
                    TvErrorState(message = state.message, onRetry = { youtubeRetry++ }, modifier = Modifier.height(256.dp))
                }
                is UiState.Success -> if (state.data.isEmpty()) {
                    item(key = "youtubeEmpty") {
                        TvEmptyState(title = "Nothing found", message = "No YouTube videos matched “$query”.", modifier = Modifier.height(256.dp))
                    }
                } else {
                    songGrid(state.data, playResult, { menuSong = it }, keyPrefix = "youtube")
                }
            }
        } else when (val state = resultsState) {
            null -> if (query.isNotBlank() && suggestions.isNotEmpty()) {
                items(suggestions, key = { "suggest:$it" }) { suggestion ->
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        TvListRow(
                            title = suggestion,
                            leadingIcon = Glyphs.Search,
                            resting = androidx.compose.ui.graphics.Color.Transparent,
                            modifier = Modifier.widthIn(max = 576.dp),
                            onClick = {
                                keyboard?.hide()
                                viewModel.searchFor(suggestion)
                            },
                        )
                    }
                }
            } else {
                idleContent(
                    history = history,
                    onHistory = { entity ->
                        val type = when (entity.entityType) {
                            EntityType.ALBUM -> BrowseType.ALBUM
                            EntityType.ARTIST -> BrowseType.ARTIST
                            EntityType.PLAYLIST -> BrowseType.PLAYLIST
                            EntityType.TRACK -> null
                            else -> BrowseType.OTHER
                        }
                        when {
                            type != null -> onNavigateToDetail(entity.id, entity.title, entity.subtitle, entity.artworkUrl, type)
                            entity.id.startsWith("q:") || entity.id.isBlank() -> viewModel.searchFor(entity.title)
                            else -> playSong(
                                Song(
                                    videoId = entity.id,
                                    title = entity.title,
                                    artist = entity.subtitle,
                                    thumbnailUrl = entity.artworkUrl,
                                ),
                            )
                        }
                    },
                    onClearHistory = viewModel::clearSearchHistory,
                )
            }
            UiState.Loading -> item(key = "loading") {
                Box(Modifier.fillMaxWidth().padding(top = 48.dp), contentAlignment = Alignment.Center) {
                    TvActivityIndicator()
                }
            }
            is UiState.Error -> item(key = "error") {
                TvErrorState(message = state.message, onRetry = viewModel::submitSearch, modifier = Modifier.height(256.dp))
            }
            is UiState.Success -> if (deduped.isEmpty()) {
                item(key = "empty") {
                    TvEmptyState(
                        title = "Nothing found",
                        message = "Nothing matched “$query”. Check the spelling or try other words.",
                        modifier = Modifier.height(256.dp),
                    )
                }
            } else if (filter == SearchFilter.ALL) {
                groupedResults(deduped, playResult, openBrowse, onSongMenu = { menuSong = it })
            } else {
                filteredResults(deduped, playResult, openBrowse, onSongMenu = { menuSong = it })
                if (loadingMore) {
                    item(key = "more") {
                        Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                            TvActivityIndicator()
                        }
                    }
                }
            }
        }
    }

    menuSong?.let { song ->
        TvSongMenu(
            song = song,
            viewModel = viewModel,
            mediaController = mediaController,
            onNavigateToDetail = onNavigateToDetail,
            onDismiss = { menuSong = null },
        )
    }
}

private fun LazyListScope.idleContent(
    history: List<app.ciel.haze.data.model.SearchHistoryEntity>,
    onHistory: (app.ciel.haze.data.model.SearchHistoryEntity) -> Unit,
    onClearHistory: () -> Unit,
) {
    if (history.isEmpty()) {
        item(key = "idleEmpty") {
            TvEmptyState(
                title = "Search Ciel",
                message = "Look for songs, albums, artists and playlists.",
                modifier = Modifier.height(240.dp),
            )
        }
        return
    }
    item(key = "recentTitle") {
        TvShelfTitle(
            title = "Recent searches",
            trailing = { TvButton(text = "Clear", onClick = onClearHistory) },
            modifier = Modifier.padding(top = 6.dp, bottom = 5.dp),
        )
    }
    items(history.chunked(GridColumns), key = { row -> "recent:" + row.first().let { "${it.entityType}:${it.id}:${it.title}" } }) { row ->
        TvGridRow(count = row.size) { index, cell ->
            val entity = row[index]
            TvLockup(
                title = entity.title,
                subtitle = entity.subtitle.takeIf { it.isNotBlank() },
                artworkUrl = entity.artworkUrl,
                circle = entity.entityType == EntityType.ARTIST,
                width = Dp.Unspecified,
                onClick = { onHistory(entity) },
                modifier = cell,
            )
        }
    }
}

private const val GridColumns = 5

@Composable
private fun TvGridRow(count: Int, cell: @Composable RowScope.(index: Int, cell: Modifier) -> Unit) {
    Row(
        modifier = Modifier.padding(horizontal = TvDimensions.SafeMarginHorizontal, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(TvDimensions.CardSpacing),
    ) {
        repeat(count) { index -> cell(index, Modifier.weight(1f)) }
        repeat(GridColumns - count) { Spacer(Modifier.weight(1f)) }
    }
}

private fun LazyListScope.groupedResults(
    results: List<SearchResult>,
    onPlaySong: (Song) -> Unit,
    onOpen: (BrowseItem) -> Unit,
    onSongMenu: (Song) -> Unit,
) {
    val songs = results.mapNotNull { it.song() }
    val browse = results.filterIsInstance<SearchResult.Browse>().map { it.item }

    item(key = "top") {
        TvShelf(title = "Best matches", items = results.take(10), key = { it.resultKey() }) { result ->
            ResultLockup(result, onPlaySong, onOpen, onSongMenu)
        }
    }
    if (songs.isNotEmpty()) {
        item(key = "songsTitle") { TvShelfTitle(title = "Songs") }
        songGrid(songs.take(12), onPlaySong, onSongMenu, keyPrefix = "song")
    }
    listOf(
        BrowseType.ARTIST to "Artists",
        BrowseType.ALBUM to "Albums",
        BrowseType.PLAYLIST to "Playlists",
        BrowseType.OTHER to "More",
    ).forEach { (type, title) ->
        val group = browse.filter { it.type == type }
        if (group.isNotEmpty()) {
            item(key = "group:$type") {
                TvShelf(title = title, items = group, key = { it.browseId }) { item ->
                    TvLockup(
                        title = item.title,
                        subtitle = if (type == BrowseType.ARTIST) null else item.subtitle,
                        artworkUrl = item.thumbnailUrl,
                        circle = type == BrowseType.ARTIST,
                        width = if (type == BrowseType.ARTIST) 120.dp else 131.dp,
                        onClick = { onOpen(item) },
                    )
                }
            }
        }
    }
}

private fun LazyListScope.filteredResults(
    results: List<SearchResult>,
    onPlaySong: (Song) -> Unit,
    onOpen: (BrowseItem) -> Unit,
    onSongMenu: (Song) -> Unit,
) {
    val songs = results.mapNotNull { it.song() }
    if (songs.size >= results.size / 2) {
        songGrid(songs, onPlaySong, onSongMenu, keyPrefix = "fsong")
        return
    }
    val browse = results.filterIsInstance<SearchResult.Browse>().map { it.item }
    items(browse.chunked(GridColumns), key = { row -> "frow:${row.first().browseId}" }) { row ->
        TvGridRow(count = row.size) { index, cell ->
            val item = row[index]
            TvLockup(
                title = item.title,
                subtitle = if (item.type == BrowseType.ARTIST) null else item.subtitle,
                artworkUrl = item.thumbnailUrl,
                circle = item.type == BrowseType.ARTIST,
                width = Dp.Unspecified,
                onClick = { onOpen(item) },
                modifier = cell,
            )
        }
    }
}

private fun LazyListScope.songGrid(
    songs: List<Song>,
    onPlaySong: (Song) -> Unit,
    onSongMenu: (Song) -> Unit,
    keyPrefix: String,
) {
    items(songs.chunked(3), key = { row -> "$keyPrefix:${row.first().videoId}" }) { row ->
        Row(
            modifier = Modifier.padding(horizontal = TvDimensions.SafeMarginHorizontal - 11.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            row.forEach { song ->
                TvSongRow(
                    song = song,
                    showArtwork = true,
                    onClick = { onPlaySong(song) },
                    onLongClick = { onSongMenu(song) },
                    modifier = Modifier.weight(1f),
                )
            }
            repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

@Composable
private fun ResultLockup(
    result: SearchResult,
    onPlaySong: (Song) -> Unit,
    onOpen: (BrowseItem) -> Unit,
    onSongMenu: (Song) -> Unit,
) {
    val song = result.song()
    if (song != null) {
        TvLockup(
            title = song.title,
            subtitle = song.artist,
            artworkUrl = song.thumbnailUrl,
            width = 131.dp,
            onClick = { onPlaySong(song) },
            onLongClick = { onSongMenu(song) },
        )
    } else if (result is SearchResult.Browse) {
        val item = result.item
        TvLockup(
            title = item.title,
            subtitle = if (item.type == BrowseType.ARTIST) null else item.subtitle,
            artworkUrl = item.thumbnailUrl,
            circle = item.type == BrowseType.ARTIST,
            width = if (item.type == BrowseType.ARTIST) 120.dp else 131.dp,
            onClick = { onOpen(item) },
        )
    }
}

private fun SearchResult.song(): Song? = when (this) {
    is SearchResult.TopTrack -> song
    is SearchResult.Track -> song
    is SearchResult.Browse -> null
}

private fun SearchResult.resultKey(): String = when (this) {
    is SearchResult.TopTrack -> "t:${song.videoId}"
    is SearchResult.Track -> "t:${song.videoId}"
    is SearchResult.Browse -> "b:${item.browseId}"
}

private fun List<SearchResult>.deduplicated(): List<SearchResult> {
    val ids = HashSet<String>()
    val names = HashSet<String>()
    return filter { result ->
        when (result) {
            is SearchResult.Browse -> result.item.browseId.isBlank() || ids.add("b:" + result.item.browseId)
            else -> {
                val song = result.song() ?: return@filter true
                val name = song.title.trim().lowercase() + "|" + song.artist.trim().lowercase()
                (song.videoId.isBlank() || ids.add("t:" + song.videoId)) && names.add(name)
            }
        }
    }
}
