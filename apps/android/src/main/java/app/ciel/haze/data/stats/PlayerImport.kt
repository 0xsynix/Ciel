package app.ciel.haze.data.stats

import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import app.ciel.haze.data.model.Song
import app.ciel.haze.data.spotify.LocalPlaylistStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.BufferedInputStream
import java.util.zip.ZipInputStream

/**
 * Brings a library over from another open-source YouTube Music player.
 *
 * They all keep one SQLite database, and they all key songs on the YouTube
 * video id, which is Ciel's id too — so nothing has to be matched by name.
 * - Metrolist, InnerTune, OuterTune: a `.backup` zip holding `song.db`
 *   (`song`, `artist`, `song_artist_map`, `playlist`, `playlist_song_map`, `event`).
 * - ViMusic, RiMusic: the database itself (`Song` with `artistsText`,
 *   `Playlist`, `SongPlaylistMap`, `Event`).
 * SQLite table names ignore case, so one set of queries reads both families;
 * the columns that differ are looked up before they are asked for.
 *
 * Adds, never replaces: playlists and likes arrive as playlists on this phone,
 * and each dated play is replayed into Replay at its own time.
 */
object PlayerImport {

    data class Summary(val playlists: Int, val liked: Int, val plays: Int)

    suspend fun importFrom(context: Context, source: Uri): Result<Summary> = withContext(Dispatchers.IO) {
        runCatching {
            // SQLite may need to write journal files while opening a copied database.
            // Give each import its own file in the app's writable cache directory.
            val db = File.createTempFile("player-import-", ".db", context.cacheDir)
            try {
                copyDatabase(context, source, db)
                val header = db.inputStream().use { input -> ByteArray(16).also { input.read(it) } }
                require(header.contentEquals("SQLite format 3\u0000".toByteArray())) {
                    "That file is not a SQLite music library"
                }
                SQLiteDatabase.openDatabase(
                    db.absolutePath, null, SQLiteDatabase.OPEN_READWRITE or SQLiteDatabase.NO_LOCALIZED_COLLATORS,
                ).use(::read)
            } finally {
                db.delete()
                File(db.path + "-journal").delete()
                File(db.path + "-wal").delete()
                File(db.path + "-shm").delete()
            }
        }
    }

    /** The database out of [source]: the file itself, or the first `.db` inside a zip. */
    private fun copyDatabase(context: Context, source: Uri, target: File) {
        val stream = context.contentResolver.openInputStream(source) ?: error("Couldn't open that file")
        BufferedInputStream(stream).use { input ->
            input.mark(4)
            val first = input.read()
            val second = input.read()
            input.reset()
            if (first != 'P'.code || second != 'K'.code) {
                target.outputStream().use { input.copyTo(it) }
                return
            }
            ZipInputStream(input).use { zip ->
                var entry = zip.nextEntry
                while (entry != null && (entry.isDirectory || !entry.name.substringAfterLast('/').endsWith(".db", ignoreCase = true))) {
                    entry = zip.nextEntry
                }
                requireNotNull(entry) { "There's no music library in that backup" }
                target.outputStream().use { zip.copyTo(it) }
            }
        }
    }

    private fun read(db: SQLiteDatabase): Summary {
        val tables = db.strings("SELECT lower(name) FROM sqlite_master WHERE type='table'").toSet()
        require("song" in tables) { "That isn't a music player's library" }
        val songCols = db.columns("song")
        val songs = readSongs(db, songCols, tables)

        var playlists = 0
        if ("playlist" in tables) {
            val mapTable = listOf("playlist_song_map", "songplaylistmap").firstOrNull { it in tables }
            if (mapTable != null) {
                val order = if ("position" in db.columns(mapTable)) "ORDER BY m.position" else ""
                db.rawQuery("SELECT id, name FROM playlist", null).use { c ->
                    while (c.moveToNext()) {
                        val name = c.getString(1)?.takeIf { it.isNotBlank() } ?: continue
                        val ids = db.strings(
                            "SELECT m.songId FROM $mapTable m WHERE m.playlistId = ? $order",
                            c.getString(0),
                        )
                        val list = ids.mapNotNull(songs::get)
                        if (list.isNotEmpty()) {
                            LocalPlaylistStore.savePlaylist(name, list)
                            playlists++
                        }
                    }
                }
            }
        }

        val likedWhere = when {
            "liked" in songCols -> "liked = 1"
            "likedat" in songCols -> "likedAt IS NOT NULL"
            else -> null
        }
        val liked = likedWhere?.let { db.strings("SELECT id FROM song WHERE $it").mapNotNull(songs::get) }.orEmpty()
        if (liked.isNotEmpty()) LocalPlaylistStore.savePlaylist("Liked songs (imported)", liked)

        var plays = 0
        if ("event" in tables) {
            val hasPlayTime = "playtime" in db.columns("event")
            val playTime = if (hasPlayTime) "playTime" else "0"
            db.rawQuery("SELECT id, songId, timestamp, $playTime FROM event ORDER BY timestamp", null).use { c ->
                while (c.moveToNext()) {
                    val song = songs[c.getString(1)] ?: continue
                    val at = c.getLong(2).takeIf { it > 0 } ?: continue
                    val ms = c.getLong(3).coerceAtLeast(0)
                    ListeningStats.record(
                        song = song,
                        playedMs = ms,
                        countsAsPlay = true,
                        sessionId = "import-${c.getString(0)}-$at",
                        startedAt = at,
                        sessionListenedMs = ms,
                        sessionCountsAsPlay = true,
                        heardAt = at,
                    )
                    plays++
                }
            }
            ListeningStats.flush()
        }
        return Summary(playlists, liked.size, plays)
    }

    private fun readSongs(db: SQLiteDatabase, cols: Set<String>, tables: Set<String>): Map<String, Song> {
        // Metrolist and friends credit artists through a map table; ViMusic keeps a string.
        val credits: Map<String, String> =
            if ("artiststext" !in cols && "song_artist_map" in tables && "artist" in tables) {
                val byOrder = if ("position" in db.columns("song_artist_map")) "ORDER BY m.position" else ""
                buildMap<String, MutableList<String>> {
                    db.rawQuery("SELECT m.songId, a.name FROM song_artist_map m JOIN artist a ON a.id = m.artistId $byOrder", null).use { c ->
                        while (c.moveToNext()) getOrPut(c.getString(0)) { mutableListOf() } += c.getString(1).orEmpty()
                    }
                }.mapValues { it.value.filter(String::isNotBlank).joinToString(", ") }
            } else {
                emptyMap()
            }
        val artist = if ("artiststext" in cols) "artistsText" else "NULL"
        val thumb = if ("thumbnailurl" in cols) "thumbnailUrl" else "NULL"
        val album = if ("albumname" in cols) "albumName" else "NULL"
        val albumId = if ("albumid" in cols) "albumId" else "NULL"
        return buildMap {
            db.rawQuery("SELECT id, title, $artist, $thumb, $album, $albumId FROM song", null).use { c ->
                while (c.moveToNext()) {
                    val id = c.getString(0)?.takeIf { it.isNotBlank() } ?: continue
                    put(
                        id,
                        Song(
                            videoId = id,
                            title = c.getString(1).orEmpty(),
                            artist = c.getString(2) ?: credits[id].orEmpty(),
                            thumbnailUrl = c.getString(3),
                            albumName = c.getString(4),
                            albumId = c.getString(5),
                        ),
                    )
                }
            }
        }
    }

    private fun SQLiteDatabase.columns(table: String): Set<String> =
        rawQuery("PRAGMA table_info($table)", null).use { c -> buildSet { while (c.moveToNext()) add(c.getString(1).lowercase()) } }

    private fun SQLiteDatabase.strings(sql: String, vararg args: String): List<String> =
        rawQuery(sql, args).use { c: Cursor -> buildList { while (c.moveToNext()) c.getString(0)?.let(::add) } }
}
