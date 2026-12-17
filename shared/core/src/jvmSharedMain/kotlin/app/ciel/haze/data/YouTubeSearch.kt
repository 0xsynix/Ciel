package app.ciel.haze.data

import app.ciel.haze.data.innertube.Innertube
import app.ciel.haze.data.model.Song
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/** Results from youtube.com, whose catalogue includes non-music videos. */
object YouTubeSearch {
    suspend fun search(query: String): Result<List<Song>> = try {
        val response = Innertube.webSearch(query)
        check(response["contents"] != null) { "YouTube search returned no results page" }
        Result.success(parse(response))
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    internal fun parse(root: JsonElement): List<Song> {
        fun JsonElement.renderers(): Sequence<JsonObject> = sequence {
            when (val node = this@renderers) {
                is JsonObject -> for ((key, value) in node) {
                    if (key == "videoRenderer" && value is JsonObject) yield(value)
                    else yieldAll(value.renderers())
                }
                is JsonArray -> for (value in node) yieldAll(value.renderers())
                else -> Unit
            }
        }
        fun JsonElement?.text(): String? {
            val obj = this as? JsonObject ?: return null
            return (obj["simpleText"] as? JsonPrimitive)?.contentOrNull
                ?: (obj["runs"] as? JsonArray)?.joinToString("") {
                    (((it as? JsonObject)?.get("text")) as? JsonPrimitive)?.contentOrNull.orEmpty()
                }
        }
        fun JsonObject.string(key: String) = (get(key) as? JsonPrimitive)?.contentOrNull
        return root.renderers().mapNotNull { row ->
            val id = row.string("videoId")?.takeIf { it.matches(Regex("[A-Za-z0-9_-]{11}")) } ?: return@mapNotNull null
            val title = row["title"].text()?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val thumbnails = (row["thumbnail"] as? JsonObject)?.get("thumbnails") as? JsonArray
            val thumbnail = thumbnails?.lastOrNull()?.let { (it as? JsonObject)?.string("url") }
            Song(
                videoId = id,
                title = title,
                artist = row["ownerText"].text() ?: row["shortBylineText"].text().orEmpty(),
                thumbnailUrl = thumbnail ?: "https://i.ytimg.com/vi/$id/hqdefault.jpg",
                durationText = row["lengthText"].text(),
                isVideo = true,
            )
        }.distinctBy { it.videoId }.take(50).toList()
    }
}
