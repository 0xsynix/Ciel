package app.ciel.haze.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import app.ciel.haze.R
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.ciel.haze.playback.playSongs
import app.ciel.haze.playback.rememberMediaController
import coil3.compose.AsyncImage
import kotlinx.coroutines.launch
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.ciel.haze.data.sources.SourceFeeds
import app.ciel.haze.data.sources.SourceRegistry

val NeteaseHomeRows: @Composable () -> Unit = {
    Column {
        NeteaseHomeSection()
        SourceFeedRows { it.home }
    }
}

val SourceExploreRows: @Composable () -> Unit = { SourceFeedRows { it.explore } }

val SourceRadioRows: @Composable () -> Unit = { SourceFeedRows { it.radio } }

@Composable
private fun SourceFeedRows(pick: (SourceFeeds.Feeds) -> List<SourceFeeds.Row>) {
    val configs by SourceRegistry.configs.collectAsStateWithLifecycle()
    LaunchedEffect(configs.filter { it.enabled }.map { it.id }) { SourceFeeds.refresh() }
    val feeds by SourceFeeds.feeds.collectAsStateWithLifecycle()
    val rows = pick(feeds)
    if (rows.isEmpty()) return
    val controller = rememberMediaController()
    val scope = rememberCoroutineScope()
    Column(verticalArrangement = Arrangement.spacedBy(16.dp), modifier = Modifier.padding(vertical = 8.dp)) {
        rows.forEach { row ->
            Row(row.title) {
                itemsIndexed(row.songs, key = { _, song -> row.key + song.videoId }) { i, song ->
                    Card(song.thumbnailUrl, song.title, song.artist) { scope.launch { controller?.playSongs(row.songs, i) } }
                }
            }
        }
    }
}

@Composable
fun NeteaseHomeSection() {
    val home = app.ciel.haze.data.netease.rememberNeteaseHome()
    if (home.configId == null || (home.charts.isEmpty() && home.daily.isEmpty())) return
    val controller = rememberMediaController()
    val scope = rememberCoroutineScope()

    Column(verticalArrangement = Arrangement.spacedBy(16.dp), modifier = Modifier.padding(vertical = 8.dp)) {
        if (home.daily.isNotEmpty()) Row(stringResource(R.string.netease_daily_picks)) {
            itemsIndexed(home.daily) { i, song ->
                Card(song.thumbnailUrl, song.title, song.artist) { scope.launch { controller?.playSongs(home.daily, i) } }
            }
        }
        if (home.charts.isNotEmpty()) Row(stringResource(R.string.netease_charts)) {
            itemsIndexed(home.charts) { _, chart ->
                Card(chart.coverUrl, chart.name, chart.updateFrequency) {
                    scope.launch { controller?.playSongs(home.chartSongs(chart), 0) }
                }
            }
        }
    }
}

@Composable
private fun Row(title: String, content: androidx.compose.foundation.lazy.LazyListScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, color = MaterialTheme.colorScheme.onBackground, style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = 16.dp))
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(horizontal = 16.dp),
            content = content,
        )
    }
}

@Composable
private fun Card(art: String?, title: String, subtitle: String?, onClick: () -> Unit) {
    Column(Modifier.width(140.dp).clickable(onClick = onClick)) {
        if (art != null) {
            AsyncImage(
                model = art,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(140.dp).clip(RoundedCornerShape(10.dp)),
            )
        } else {
            Box(
                Modifier
                    .size(140.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(Color(0xFFE0313F), Color(0xFF6A1B9A)))),
                contentAlignment = Alignment.Center,
            ) {
                Text(title, color = Color.White, style = MaterialTheme.typography.titleMedium, textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.padding(12.dp))
            }
        }
        Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onBackground, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 6.dp))
        if (!subtitle.isNullOrBlank()) {
            Text(subtitle, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
