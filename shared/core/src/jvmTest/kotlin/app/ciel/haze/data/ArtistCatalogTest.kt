package app.ciel.haze.data

import app.ciel.haze.data.model.Song
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ArtistCatalogTest {
    private fun song(id: String) = Song(id, id, "Artist", null)

    @Test fun followsEveryPageAndRejectsIncompleteCatalogs() = runBlocking {
        val tokens = mutableListOf<String>()
        val rows = collectCatalogPages(listOf(1), "a") { token ->
            tokens += token
            when (token) {
                "a" -> listOf(2) to "b"
                else -> listOf(3) to null
            }
        }
        assertEquals(listOf(1, 2, 3), rows)
        assertEquals(listOf("a", "b"), tokens)
        assertFailsWith<IllegalStateException> { collectCatalogPages(listOf(1), "a") { listOf(2) to "a" } }
        assertFailsWith<IllegalStateException> { collectCatalogPages(listOf(1), "a") { error("offline") } }
        assertFailsWith<IllegalStateException> { collectCatalogPages(listOf(1), "a") { emptyList<Int>() to null } }
        Unit
    }

    @Test fun removesDuplicateReleasesAndTracks() {
        val releases = listOf(
            ArtistRelease("a", "Album", null, listOf(song("1"), song("2"))),
            ArtistRelease("a", "Album", null, listOf(song("1"))),
            ArtistRelease("b", "Single", null, listOf(song("2"), song("3"))),
        )
        assertEquals(listOf("1", "2", "3"), distinctCatalog(releases).flatMap { it.songs }.map { it.videoId })
    }

    @Test fun confirmsOnlyLargeCatalogs() {
        assertFalse(needsCatalogConfirmation(200))
        assertTrue(needsCatalogConfirmation(201))
    }
}
