package app.ciel.haze.data

import app.ciel.haze.data.DebugLog as Log
import app.ciel.haze.data.model.ArtistPage
import app.ciel.haze.data.model.ArtistRef
import app.ciel.haze.data.model.HomeShelf
import app.ciel.haze.data.model.ShelfItem
import app.ciel.haze.data.model.Song
import app.ciel.haze.data.model.TopPick
import app.ciel.haze.data.model.TopPickKind
import app.ciel.haze.data.model.TopPickMood
import app.ciel.haze.data.model.TopPickMood.*
import app.ciel.haze.data.model.WatchTarget
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import app.ciel.haze.data.model.normalizedArtistName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.time.LocalDateTime
import java.util.Locale
import kotlin.random.Random

object TopPicks {

    private const val TAG = "Ciel"

    private const val ARTISTS = 3

    private const val ARTIST_POOL = 10

    private const val AFFINITY_DECAY = 0.6

    private const val AFFINITY_WEIGHT = 1.5

    private const val AFFINITY_LIMIT = 200

    private const val PLAYS_CAP = 50

    private const val RECENT_LIMIT = 60

    private const val ARTIST_PREFIX = "artist:"
    private const val PICK_PREFIX = "pick:"

    private const val MIN_FILTERED_QUEUE = 12

    data class LocalTaste(
        val artists: List<ArtistRef> = emptyList(),
        val songs: List<Song> = emptyList(),
        val genres: List<String> = emptyList(),
        val artistPlays: Map<String, Int> = emptyMap(),
    )

    data class Build(
        val picks: List<TopPick>,
        val affinity: Map<String, Double> = emptyMap(),
        val recent: List<String> = emptyList(),
    )

    suspend fun build(
        homeShelves: List<HomeShelf>,
        local: LocalTaste,
        now: LocalDateTime = LocalDateTime.now(),
        affinity: Map<String, Double> = emptyMap(),
        recent: List<String> = emptyList(),
        random: Random = Random.Default,
    ): Build = coroutineScope {
        val historyAsync = async { YtMusicRepository.recentHistory().getOrNull().orEmpty() }
        val mixesAsync = async { findMixes(homeShelves) }

        val history = historyAsync.await()
        val learned = updateAffinity(affinity, history, local)
        val recentArtists = recent.asSequence()
            .filter { it.startsWith(ARTIST_PREFIX) }
            .map { it.removePrefix(ARTIST_PREFIX) }
            .toSet()
        val ranked = rankArtists(history, local.artists, learned)
        val picked = selectArtists(ranked.take(ARTIST_POOL), ARTISTS, recentArtists, random)
        val pages = picked.map { artist ->
            async { YtMusicRepository.artistLanding(artist.browseId!!).getOrNull() }
        }.awaitAll()
        val artists = picked.zip(pages).mapNotNull { (ref, page) ->
            page?.let { ArtistCard(it.copy(name = it.name ?: ref.name), ref.browseId!!) }
        }
            .distinctBy { normalizedArtistName(it.name) }
        val photos = applePhotos(artists)
        val mixes = mixesAsync.await()
        Log.d(TAG, "topPicks: history=${history.size} artists=${artists.map { it.name }} mixes=${mixes.keys}")

        val shownPicks = recent.filter { it.startsWith(PICK_PREFIX) }.toSet()
        val lead = latestRelease(artists, shownPicks)
        val rest = onePerArtist(
            cards = listOf(
                personalStation(mixes, history, local),
                moodPick(now, local, random),
                artists.getOrNull(0)?.let { andSimilar(it, photos) },
                artists.getOrNull(1)?.let { featured(it, photos) },
                mixes[Mix.NEW_RELEASE]?.let { mix ->
                    TopPick(
                        kind = TopPickKind.NEW_RELEASE_MIX,
                        title = mix.title,
                        subtitle = mix.subtitle,
                        images = listOfNotNull(mix.thumbnailUrl),
                        watch = mix.watchTarget(),
                    )
                },
                artists.getOrNull(2)?.let { andSimilar(it, photos) },
                discoveryStation(mixes, artists, history),
            ),
            preUsed = lead?.artistName?.let(::normalizedArtistName)?.let { setOf(it) }.orEmpty(),
        ).shuffled(random)
        val picks = listOfNotNull(lead) + rest
        Build(
            picks = picks,
            affinity = learned,
            recent = recentAfter(picks, picked, recent),
        )
    }

    internal fun <T> weightedSample(
        ranked: List<T>,
        count: Int,
        random: Random = Random.Default,
    ): List<T> {
        val pool = ranked.withIndex().toMutableList()
        val picked = mutableListOf<T>()
        while (picked.size < count && pool.isNotEmpty()) {
            val weights = pool.map { (ranked.size - it.index).toDouble() }
            var roll = random.nextDouble() * weights.sum()
            val index = weights.indexOfFirst { roll -= it; roll <= 0 }.coerceAtLeast(0)
            picked += pool.removeAt(index).value
        }
        return picked
    }

    internal fun selectArtists(
        ranked: List<ArtistRef>,
        count: Int,
        recent: Set<String>,
        random: Random = Random.Default,
    ): List<ArtistRef> {
        if (ranked.isEmpty() || count <= 0) return emptyList()
        val fresh = ranked.filter { it.browseId !in recent }
        val stale = ranked.filter { it.browseId in recent }
        val picked = weightedSample(fresh, count, random).toMutableList()
        if (picked.size < count) {
            picked += weightedSample(stale, count - picked.size, random)
        }
        return picked.distinctBy { it.browseId }
    }

    internal fun onePerArtist(
        cards: List<TopPick?>,
        preUsed: Set<String> = emptySet(),
    ): List<TopPick> {
        val used = preUsed.toMutableSet()
        return cards.mapNotNull { card ->
            if (card == null) {
                null
            } else {
                val artist = card.artistName?.let(::normalizedArtistName)
                if (artist == null || used.add(artist)) card else null
            }
        }
    }

    suspend fun queue(pick: TopPick): Result<List<Song>> {
        if (pick.kind == TopPickKind.MOOD) return moodQueue(pick)
        val target = pick.watch ?: return Result.failure(IllegalStateException("no queue behind ${pick.kind}"))
        if (pick.kind == TopPickKind.PERSONAL_STATION || pick.kind == TopPickKind.DISCOVERY_STATION) {
            return freshStation(pick, target)
        }
        return YtMusicRepository.watchQueue(target)
    }

    private suspend fun freshStation(pick: TopPick, target: WatchTarget): Result<List<Song>> = coroutineScope {
        val mixAsync = async { YtMusicRepository.watchQueue(target) }
        val history = YtMusicRepository.recentHistory().getOrNull().orEmpty()
        val seeds = history.take(SEED_POOL).shuffled().take(SEED_RADIOS)
        val radios = seeds.map { seed ->
            async {
                YtMusicRepository.watchQueue(WatchTarget(playlistId = "RDAMVM${seed.videoId}", videoId = seed.videoId))
                    .getOrNull().orEmpty()
            }
        }
        val mix = mixAsync.await().getOrElse { failure ->
            if (seeds.isEmpty()) return@coroutineScope Result.failure(failure)
            emptyList()
        }
        val around = radios.awaitAll().flatten()

        val discovery = pick.kind == TopPickKind.DISCOVERY_STATION
        val heard = if (discovery) history.mapTo(HashSet()) { it.videoId } + pick.exclude else emptySet()
        val seedArtist = pick.artistName?.takeIf { discovery }?.lowercase(Locale.ROOT)
        fun keep(song: Song): Boolean =
            song.videoId !in heard &&
                (seedArtist == null || !song.artist.lowercase(Locale.ROOT).contains(seedArtist))
        val core = mix.filter(::keep).shuffled().take(STATION_FROM_MIX)
        val coreIds = core.mapTo(HashSet()) { it.videoId }
        val extra = around.filter { keep(it) && it.videoId !in coreIds }
            .distinctBy { it.videoId }
            .shuffled()
            .take(STATION_SIZE - core.size)
        val station = (core + extra).shuffled()
        Log.d(TAG, "station ${pick.kind}: mix=${mix.size} core=${core.size} radios=${seeds.size} extra=${extra.size}")
        when {
            station.size >= MIN_FILTERED_QUEUE -> Result.success(station)
            mix.isNotEmpty() -> Result.success(mix.shuffled())
            else -> Result.failure(IllegalStateException("${pick.kind} came back empty"))
        }
    }

    private const val SEED_POOL = 40
    private const val SEED_RADIOS = 3
    private const val STATION_FROM_MIX = 30
    private const val STATION_SIZE = 60

    private class ArtistCard(val page: ArtistPage, val browseId: String) {
        val name: String get() = page.name.orEmpty()

        val relatedNames: List<String> get() = related.keys.toList()

        val related: Map<String, String> by lazy {
            val own = normalizedArtistName(name)
            page.sections
                .firstOrNull { shelf -> shelf.items.isNotEmpty() && shelf.items.all { it.browseId?.startsWith("UC") == true } }
                ?.items.orEmpty()
                .filter { it.browseId != browseId }
                .filter { normalizedArtistName(it.title).let { key -> key.isNotEmpty() && key != own } }
                .distinctBy { normalizedArtistName(it.title) }
                .take(RELATED_CANDIDATES)
                .associate { it.title to it.browseId!! }
        }
    }

    private const val RELATED_CANDIDATES = 4
    private const val PHOTO_LOOKUPS_AT_ONCE = 4

    private suspend fun applePhotos(artists: List<ArtistCard>): Map<String, String> = coroutineScope {
        val catalogues = LinkedHashMap<String, suspend () -> Collection<String>>()
        artists.forEach { artist -> catalogues.putIfAbsent(artist.name) { AppleCatalogue.titlesOf(artist.page) } }
        artists.forEach { artist ->
            artist.related.forEach { (name, channel) ->
                catalogues.putIfAbsent(name) {
                    YtMusicRepository.artistLanding(channel).getOrNull()?.let(AppleCatalogue::titlesOf).orEmpty()
                }
            }
        }
        val limiter = Semaphore(PHOTO_LOOKUPS_AT_ONCE)
        catalogues.map { (name, catalogue) ->
            async { limiter.withPermit { AppleArtistPhotos.photoFor(name, catalogue)?.let { name to it } } }
        }.awaitAll().filterNotNull().toMap()
    }

    private fun latestRelease(
        artists: List<ArtistCard>,
        shownPicks: Set<String> = emptySet(),
    ): TopPick? {
        data class Candidate(val rank: Int, val artist: ArtistCard, val item: ShelfItem, val year: Int, val single: Boolean)
        val candidates = artists.flatMapIndexed { rank, artist ->
            artist.page.sections
                .mapNotNull { shelf -> shelf.items.firstOrNull()?.takeIf { it.browseId?.startsWith("MPRE") == true } }
                .map { item ->
                    Candidate(rank, artist, item, yearOf(item.subtitle), SINGLE.containsMatchIn(item.subtitle))
                }
        }
        val ordered = candidates.sortedWith(
            compareByDescending<Candidate> { it.year }.thenByDescending { it.single }.thenBy { it.rank },
        )
        val best = ordered.firstOrNull { candidate ->
            pickSignature(
                TopPickKind.LATEST_RELEASE,
                candidate.artist.name,
                candidate.item.title,
            ) !in shownPicks
        } ?: ordered.firstOrNull() ?: return null
        return TopPick(
            kind = TopPickKind.LATEST_RELEASE,
            title = best.item.title,
            subtitle = best.item.subtitle,
            artistName = best.artist.name,
            images = listOfNotNull(best.item.thumbnailUrl),
            browseId = best.item.browseId,
        )
    }

    private fun personalStation(mixes: Map<Mix, ShelfItem>, history: List<Song>, local: LocalTaste): TopPick? {
        val watch = mixes[Mix.SUPERMIX]?.watchTarget()
            ?: (local.songs.firstOrNull() ?: history.firstOrNull())?.let { song ->
                WatchTarget(playlistId = "RDAMVM${song.videoId}", videoId = song.videoId)
            }
            ?: return null
        return TopPick(kind = TopPickKind.PERSONAL_STATION, watch = watch)
    }

    private fun moodPick(now: LocalDateTime, local: LocalTaste, random: Random = Random.Default): TopPick =
        TopPick(
            kind = TopPickKind.MOOD,
            mood = moodFor(now, random),
            hints = (local.genres.map { it.lowercase(Locale.ROOT) } + regionHints()).distinct(),
        )

    private fun andSimilar(artist: ArtistCard, photos: Map<String, String>): TopPick? {
        val radio = artist.page.radio ?: return null
        val face = photos[artist.name] ?: return null
        val related = artist.relatedNames
            .mapNotNull { photos[it] }
            .filter { it != face }
            .distinct()
            .take(2)
        return TopPick(
            kind = TopPickKind.ARTIST_AND_SIMILAR,
            title = artist.name,
            artistName = artist.name,
            artistBrowseId = artist.browseId,
            images = listOf(face) + related,
            watch = radio,
        )
    }

    private fun featured(artist: ArtistCard, photos: Map<String, String>): TopPick? {
        val shuffle = artist.page.shuffle ?: artist.page.radio ?: return null
        val face = photos[artist.name] ?: return null
        return TopPick(
            kind = TopPickKind.FEATURED_ARTIST,
            title = artist.name,
            subtitle = artist.page.monthlyListenerCount ?: artist.page.subscriberCountText.orEmpty(),
            artistName = artist.name,
            artistBrowseId = artist.browseId,
            images = listOf(face),
            watch = shuffle,
        )
    }

    private fun discoveryStation(
        mixes: Map<Mix, ShelfItem>,
        artists: List<ArtistCard>,
        history: List<Song>,
    ): TopPick? {
        mixes[Mix.DISCOVER]?.watchTarget()?.let { watch ->
            return TopPick(kind = TopPickKind.DISCOVERY_STATION, watch = watch)
        }
        val seed = artists.firstOrNull() ?: return null
        val radio = seed.page.radio ?: return null
        return TopPick(
            kind = TopPickKind.DISCOVERY_STATION,
            artistName = seed.name,
            watch = radio,
            exclude = history.take(200).map { it.videoId },
        )
    }

    internal fun rankArtists(
        history: List<Song>,
        local: List<ArtistRef>,
        affinity: Map<String, Double> = emptyMap(),
    ): List<ArtistRef> {
        val scores = LinkedHashMap<String, Pair<String, Double>>()
        fun credit(id: String?, name: String, weight: Double) {
            if (id == null || !id.startsWith("UC") || name.isBlank()) return
            if (name.equals("Various Artists", ignoreCase = true)) return
            val (_, score) = scores[id] ?: (name to 0.0)
            scores[id] = name to score + weight
        }
        history.forEachIndexed { index, song ->
            val recency = 1.0 - index.toDouble() / history.size.coerceAtLeast(1)
            val lead = song.artists.firstOrNull { it.browseId != null }
            if (lead != null) credit(lead.browseId, lead.name, 1.0 + recency * 0.5)
            else credit(song.artistId, song.artist, 1.0 + recency * 0.5)
        }
        local.forEachIndexed { index, artist ->
            credit(artist.browseId, artist.name, (local.size - index).toDouble() * 0.5)
        }
        if (affinity.isNotEmpty()) {
            scores.entries.toList().forEach { (id, value) ->
                val bonus = affinity[id] ?: return@forEach
                if (bonus <= 0.0) return@forEach
                scores[id] = value.first to value.second + bonus * AFFINITY_WEIGHT
            }
        }
        return scores.entries
            .sortedByDescending { it.value.second }
            .map { ArtistRef(name = it.value.first, browseId = it.key) }
    }

    internal fun updateAffinity(
        previous: Map<String, Double>,
        history: List<Song>,
        local: LocalTaste,
    ): Map<String, Double> {
        val next = LinkedHashMap<String, Double>()
        previous.forEach { (id, score) ->
            if (id.startsWith("UC") && score > 0.0) next[id] = score * AFFINITY_DECAY
        }
        history.forEachIndexed { index, song ->
            val id = song.artists.firstOrNull { it.browseId != null }?.browseId
                ?: song.artistId
            if (id == null || !id.startsWith("UC")) return@forEachIndexed
            val recency = 1.0 - index.toDouble() / history.size.coerceAtLeast(1)
            next[id] = (next[id] ?: 0.0) + 1.0 + recency * 0.75
        }
        local.artists.forEachIndexed { index, artist ->
            val id = artist.browseId?.takeIf { it.startsWith("UC") } ?: return@forEachIndexed
            val position = (local.artists.size - index).toDouble()
            val plays = local.artistPlays[id]?.coerceAtMost(PLAYS_CAP)?.toDouble() ?: 0.0
            next[id] = (next[id] ?: 0.0) + position * 0.5 + plays * 0.2
        }
        return next.entries
            .filter { it.value > 0.01 }
            .sortedByDescending { it.value }
            .take(AFFINITY_LIMIT)
            .associate { it.key to it.value }
    }

    private fun recentAfter(
        picks: List<TopPick>,
        artists: List<ArtistRef>,
        previous: List<String>,
    ): List<String> {
        val fresh = buildList {
            addAll(picks.map(::pickSignature))
            addAll(artists.mapNotNull { it.browseId?.takeIf { id -> id.startsWith("UC") } }
                .map { ARTIST_PREFIX + it })
        }
        return (fresh + previous).distinct().take(RECENT_LIMIT)
    }

    private enum class Mix { SUPERMIX, DISCOVER, NEW_RELEASE }

    private suspend fun findMixes(homeShelves: List<HomeShelf>): Map<Mix, ShelfItem> {
        val onHome = homeShelves.flatMap { it.items }.filter { it.isMix() }
        val mixes = onHome.takeIf { it.isNotEmpty() }
            ?: YtMusicRepository.mixedForYou().getOrNull().orEmpty().filter { it.isMix() }
        if (mixes.isEmpty()) return emptyMap()
        val found = mutableMapOf<Mix, ShelfItem>()
        mixes.forEach { item ->
            val title = item.title.lowercase(Locale.ROOT)
            val kind = when {
                "supermix" in title -> Mix.SUPERMIX
                "discover" in title -> Mix.DISCOVER
                "new release" in title -> Mix.NEW_RELEASE
                else -> null
            }
            if (kind != null) found.putIfAbsent(kind, item)
        }
        if (found.isEmpty()) found[Mix.SUPERMIX] = mixes.first()
        return found
    }

    private fun ShelfItem.isMix(): Boolean =
        browseId?.removePrefix("VL")?.startsWith("RDTMAK") == true

    private fun ShelfItem.watchTarget(): WatchTarget? =
        browseId?.removePrefix("VL")?.let { WatchTarget(playlistId = it) }

    fun moodsForHour(now: LocalDateTime): List<TopPickMood> {
        val day = now.toLocalDate().toEpochDay()
        val hour = day * 24 + now.hour
        val suited = moodsForTimeOfDay(now.hour)
        val start = Math.floorMod(day + now.hour, suited.size.toLong()).toInt()
        return suited.drop(start) + suited.take(start) + (TopPickMood.entries - suited.toSet()).shuffled(Random(hour))
    }

    fun moodFor(now: LocalDateTime, random: Random = Random.Default): TopPickMood =
        if (random.nextFloat() < 0.7f) moodsForTimeOfDay(now.hour).random(random)
        else TopPickMood.entries.random(random)

    private fun moodsForTimeOfDay(hour: Int): List<TopPickMood> =
        when (hour) {
            in 5..8 -> listOf(MORNING, ENERGY, COMMUTING, FITNESS, WELLBEING)
            in 9..11 -> listOf(FOCUS, WORK, MOTIVATION, OUTDOORS, FEEL_GOOD)
            in 12..16 -> listOf(FEEL_GOOD, EATING_COOKING, SPORTS, SUMMERTIME, HOLIDAY)
            in 17..19 -> listOf(EVENING, COMMUTING, HOME, CHILL, SOCIAL, GAMING)
            in 20..22 -> listOf(LOVE, RELAX, PARTY, WEEKEND, HEARTBREAK)
            else -> listOf(SLEEP, AFTER_HOURS, ALONE_TIME, FEELING_BLUE, RELAX)
        }

    private suspend fun moodQueue(pick: TopPick): Result<List<Song>> = coroutineScope {
        val mood = pick.mood ?: return@coroutineScope Result.failure(IllegalStateException("mood card without a mood"))
        val shelves = YtMusicRepository.moodGenreShelves(TopPickMood.CATEGORY_BROWSE_ID, mood.params)
            .getOrElse { return@coroutineScope Result.failure(it) }
        val playlists = { shelf: HomeShelf -> shelf.items.filter { it.browseId?.startsWith("VL") == true } }
        val candidates = shelves.filter { playlists(it).isNotEmpty() }
        val score = { shelf: HomeShelf ->
            val title = shelf.title.lowercase(Locale.ROOT)
            2 * mood.shelfWords.count { it in title } + pick.hints.count { it.isNotBlank() && it in title }
        }
        val best = candidates.maxOfOrNull(score)
            ?: return@coroutineScope Result.failure(IllegalStateException("no playlists for $mood"))
        val shelf = candidates.filter { score(it) == best }.random()
        val chosen = playlists(shelf).take(6).shuffled().take(MOOD_PLAYLISTS)
        val songs = chosen.map { item ->
            async {
                val playlistId = item.browseId!!.removePrefix("VL")
                YtMusicRepository.playlistAsAudio(playlistId).getOrNull()?.takeIf { it.isNotEmpty() }
                    ?: YtMusicRepository.browseSongs(item.browseId!!).getOrNull()?.songs.orEmpty()
            }
        }.awaitAll().flatten()
            .distinctBy { it.videoId }
            .shuffled()
            .take(MOOD_QUEUE)
        if (songs.isEmpty()) Result.failure(IllegalStateException("$mood playlists were empty"))
        else Result.success(songs)
    }

    private const val MOOD_PLAYLISTS = 3
    private const val MOOD_QUEUE = 60

    fun moodStation(mood: TopPickMood, hints: List<String> = regionHints()): TopPick =
        TopPick(kind = TopPickKind.MOOD, mood = mood, hints = hints)

    fun regionHints(): List<String> = when (Locale.getDefault().country) {
        "IN" -> listOf("bollywood", "indian", "hindi", "punjabi", "desi")
        "PK" -> listOf("pakistani", "urdu", "punjabi")
        "KR" -> listOf("k-pop", "korean")
        "JP" -> listOf("j-pop", "japanese")
        "BR" -> listOf("brazil", "sertanejo", "funk")
        "MX", "ES", "AR", "CO", "CL", "PE" -> listOf("latin", "latino", "reggaeton")
        else -> emptyList()
    }

    private val YEAR = Regex("""\b(19|20)\d{2}\b""")
    private val SINGLE = Regex("""\b(Single|EP)\b""")

    private fun yearOf(subtitle: String): Int =
        YEAR.findAll(subtitle).lastOrNull()?.value?.toIntOrNull() ?: 0

    private fun pickSignature(pick: TopPick): String = pickSignature(
        kind = pick.kind,
        artist = pick.artistName.orEmpty(),
        title = pick.title,
    )

    private fun pickSignature(kind: TopPickKind, artist: String, title: String): String =
        PICK_PREFIX + kind.name + ":" + normalizedArtistName(artist) + ":" + title.trim().lowercase(Locale.ROOT)

    @Serializable
    data class Stored(
        val listener: String?,
        val day: String,
        val picks: List<TopPick>,
        val photos: Map<String, String> = emptyMap(),
        val affinity: Map<String, Double> = emptyMap(),
        val recent: List<String> = emptyList(),
    )

    private val json = Json { ignoreUnknownKeys = true }

    fun encode(stored: Stored): String = json.encodeToString(Stored.serializer(), stored)

    fun decode(text: String): Stored? = runCatching { json.decodeFromString(Stored.serializer(), text) }.getOrNull()
}
