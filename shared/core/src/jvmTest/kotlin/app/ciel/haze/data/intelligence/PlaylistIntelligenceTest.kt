package app.ciel.haze.data.intelligence

import app.ciel.haze.data.model.Song
import kotlinx.coroutines.flow.last
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PlaylistIntelligenceTest {

    private val rainy = "Make me a 50-song playlist for a rainy late-night drive. Alternative R&B, UK garage, " +
        "atmospheric electronic soul, deep bass, warm vocals, mostly underground artists. Avoid obvious chart hits, " +
        "don't repeat artists too often, start mellow and gradually build energy. Include discoveries I probably haven't heard."

    @Test fun parsesThePlanExample() {
        val b = RuleIntentParser.parse(rainy)
        assertEquals(50, b.songCount)
        assertTrue("alternative r&b" in b.genres, b.genres.toString())
        assertTrue("uk garage" in b.genres, b.genres.toString())
        assertTrue("rainy" in b.moods && "late-night drive" in b.moods, b.moods.toString())
        assertTrue("mellow" !in b.avoid, b.avoid.toString())
        assertEquals(EnergyCurve.BUILD, b.energy)
        assertEquals(2, b.maxPerArtist)
        assertTrue(b.underground > 0.7f)
        assertTrue(b.discovery > 0.7f)
        assertEquals("Rainy late-night drive", b.title)
        assertTrue(b.seedArtists.isEmpty(), b.seedArtists.toString())
    }

    @Test fun durationSeedsAndExclusions() {
        val b = RuleIntentParser.parse("Two hours of jazz like Kamasi Washington and Nubya Garcia, no Kenny G, clean only")
        assertEquals(120, b.targetMinutes)
        assertEquals(listOf("Kamasi Washington", "Nubya Garcia"), b.seedArtists)
        assertEquals(listOf("Kenny G"), b.avoidArtists)
        assertEquals(ExplicitPreference.CLEAN, b.explicit)
    }

    @Test fun conflictsAreNotedAndCountsClamped() {
        val b = PlaylistBrief(prompt = "x", title = " ", songCount = 900, genres = listOf("house"), avoid = listOf("House")).validated()
        assertEquals(PlaylistBrief.MAX_COUNT, b.songCount)
        assertTrue(b.genres.isEmpty())
        assertTrue(b.notes.isNotEmpty())
        assertEquals("New mix", b.title)
    }

    @Test fun undergroundIsNotSearchedForLiterally() {
        val b = RuleIntentParser.parse(rainy)
        assertTrue(QueryPlanner.plan(b).none { "underground" in it.text }, QueryPlanner.plan(b).toString())
        assertTrue("energy" !in b.moods)
    }

    @Test fun songSearchesLeaveMoodsOut() {
        val b = RuleIntentParser.parse("20 songs for a rainy night, alternative rnb and uk garage")
        assertTrue("alternative rnb" in b.genres, b.genres.toString())
        assertTrue(QueryPlanner.plan(b).filter { it.kind == QueryKind.SONGS }.none { "rainy" in it.text })
    }

    @Test fun compilationsAreNotSongs() {
        val brief = PlaylistBrief(prompt = "p", title = "t")
        fun ok(t: String) = PlaylistRanker.allowed(brief, TasteSnapshot.EMPTY, song("x", t, "A"))
        assertFalse(ok("UK Garage Mix | Midnight Neon Drive | 1 Hour UKG & Bass"))
        assertFalse(ok("Chill RnB Full Album"))
        assertTrue(ok("Wifey"))
        assertTrue(ok("Mixed Emotions"))
        assertFalse(ok("Ithu Oru Ponmalai - UK Garage Mix"))
        assertFalse(ok("Let Me Love You (House Club Version)"))
        assertTrue(ok("Open Hearts (Single Version)"))
    }

    @Test fun nothingRecognisedStillPlansASearch() {
        val b = RuleIntentParser.parse("songs for staring at the ceiling")
        assertTrue(b.notes.isNotEmpty())
        assertTrue(QueryPlanner.plan(b).isNotEmpty())
    }

    private fun song(id: String, title: String, artist: String, secs: Int = 200, explicit: Boolean? = null) =
        Song(id, title, artist, null, durationText = "${secs / 60}:${(secs % 60).toString().padStart(2, '0')}", isExplicit = explicit)

    private class FakeProvider(private val songs: List<Song>) : DiscoveryProvider {
        override val id = "fake"
        override val label = "Fake"
        override fun handles(kind: QueryKind) = kind != QueryKind.ARTIST_RADIO
        override suspend fun discover(query: DiscoveryQuery, limit: Int) = songs
    }

    private class BrokenProvider : DiscoveryProvider {
        override val id = "broken"
        override val label = "Broken"
        override fun handles(kind: QueryKind) = true
        override suspend fun discover(query: DiscoveryQuery, limit: Int): List<Song> = error("offline")
    }

    @Test fun hardRulesArtistCapsAndCount() = runBlocking {
        val songs = (1..12).map { song("a$it", "Song A$it", "Artist A") } +
            (1..12).map { song("b$it", "Song B$it", "Artist B") } +
            listOf(
                song("r1", "Tune (Remix)", "Artist C"),
                song("x1", "Dirty", "Artist D", explicit = true),
                song("k1", "Hit", "Kenny G"),
                song("s1", "Short", "Artist E", secs = 30),
            ) + (1..10).map { song("c$it", "Other $it", "Artist F$it") }
        val brief = PlaylistBrief(
            prompt = "p", title = "t", songCount = 10, genres = listOf("jazz"), moods = listOf("chill"),
            maxPerArtist = 2, avoidArtists = listOf("Kenny G"), explicit = ExplicitPreference.CLEAN,
        )
        val last = PlaylistEngine(listOf(FakeProvider(songs), BrokenProvider())).generate(brief).last()
        assertTrue(last.done)
        assertEquals(10, last.draft.size)
        assertEquals(0, last.shortfall)
        val ids = last.draft.map { it.song.videoId }
        assertFalse(listOf("r1", "x1", "k1", "s1").any { it in ids }, ids.toString())
        assertTrue(last.draft.groupBy { it.song.artist }.values.all { it.size <= 2 })
        assertEquals(ProviderStatus.FAILED, last.providers["broken"])
    }

    @Test fun shortfallIsReported() = runBlocking {
        val brief = PlaylistBrief(prompt = "p", title = "t", songCount = 20, genres = listOf("jazz"))
        val last = PlaylistEngine(listOf(FakeProvider(listOf(song("a", "One", "A"), song("b", "Two", "B"))))).generate(brief).last()
        assertEquals(2, last.draft.size)
        assertEquals(18, last.shortfall)
    }

    @Test fun lockedTracksStayAndDuplicatesMerge() = runBlocking {
        val keep = DraftTrack(song("k", "Keeper", "Lock"), 0f, 0.5f, "fake", emptyList())
        val songs = listOf(song("v1", "Same (feat. X)", "Duo"), song("v2", "Same", "Duo"), song("o", "Other", "Solo"))
        val brief = PlaylistBrief(prompt = "p", title = "t", songCount = 5, genres = listOf("pop"))
        val draft = PlaylistEngine(listOf(FakeProvider(songs))).generate(brief, locked = listOf(keep)).last().draft
        assertTrue(draft.any { it.song.videoId == "k" && it.locked })
        assertEquals(1, draft.count { it.song.title.startsWith("Same") })
    }

    @Test fun buildCurveRisesAndArtistsSpread() {
        fun t(id: String, e: Float, a: String) = DraftTrack(song(id, id, a), 1f, e, "f", emptyList())
        val brief = PlaylistBrief(prompt = "p", title = "t", energy = EnergyCurve.BUILD)
        val out = Sequencer.order(brief, listOf(t("c", 0.9f, "X"), t("a", 0.1f, "Y"), t("b", 0.5f, "Z")))
        assertEquals(listOf("a", "b", "c"), out.map { it.song.videoId })
        val spread = Sequencer.spreadArtists(listOf(t("1", 0f, "A"), t("2", 0f, "A"), t("3", 0f, "B")))
        assertEquals(listOf("1", "3", "2"), spread.map { it.song.videoId })
    }
}
