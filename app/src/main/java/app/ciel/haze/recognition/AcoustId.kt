package app.ciel.haze.recognition

import android.content.Context
import app.ciel.haze.BuildConfig
import app.ciel.haze.auth.EncryptedPrefs
import app.ciel.haze.data.Http
import okhttp3.Call
import okhttp3.Callback
import okhttp3.FormBody
import okhttp3.Request
import okhttp3.Response
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.IOException

/**
 * AcoustID's lookup (acoustid.org, backed by MusicBrainz): only the fingerprint
 * and the recording's length are sent, never the audio. Needs the app key set
 * at build time as ACOUSTID_API_KEY; without it [available] is false.
 */
object AcoustId {
    data class Match(val title: String, val artist: String, val score: Double)
    sealed interface Lookup {
        data class Found(val match: Match) : Lookup
        data object NoMatch : Lookup
        data object Unavailable : Lookup
    }

    private const val PREFS = "ciel_acoustid"
    private const val USER_KEY = "user_key"

    val available: Boolean get() = BuildConfig.ACOUSTID_API_KEY.isNotBlank()

    private fun userKey(context: Context): String =
        EncryptedPrefs.openSecure(context, PREFS)?.getString(USER_KEY, null).orEmpty()

    suspend fun lookup(context: Context, fingerprint: Fingerprint, durationSeconds: Int): Lookup {
        if (!available) return Lookup.Unavailable
        val body = FormBody.Builder()
            .add("meta", "recordings")
            .add("duration", durationSeconds.toString())
            .add("fingerprint", fingerprint.encoded)
            .build()
        val request = Request.Builder().url("https://api.acoustid.org/v2/lookup").post(body)
            .header("Acoustid-App-Key", BuildConfig.ACOUSTID_API_KEY)
        userKey(context).takeIf { it.isNotBlank() }?.let { request.header("Acoustid-User-Key", it) }
        val call = Http.client.newCall(request.build())
        return suspendCancellableCoroutine { continuation ->
            continuation.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    continuation.resumeWith(Result.failure(e))
                }

                override fun onResponse(call: Call, response: Response) {
                    continuation.resumeWith(runCatching { response.use(::lookupResult) })
                }
            })
        }
    }

    private fun lookupResult(response: Response): Lookup {
        val text = response.body.string()
        val root = runCatching { Json.parseToJsonElement(text) as? JsonObject }.getOrNull()
        return when {
            !response.isSuccessful || root?.string("status") != "ok" -> Lookup.Unavailable
            else -> parse(text)?.let { Lookup.Found(it) } ?: Lookup.NoMatch
        }
    }

    internal fun parse(json: String): Match? {
        val root = runCatching { Json.parseToJsonElement(json).jsonObject }.getOrNull() ?: return null
        if (root.string("status") != "ok") return null
        var best: Match? = null
        for (result in root["results"] as? JsonArray ?: return null) {
            val r = result.jsonObject
            val score = r["score"]?.jsonPrimitive?.doubleOrNull ?: 0.0
            for (rec in r["recordings"] as? JsonArray ?: continue) {
                val o = rec.jsonObject
                val title = o.string("title")?.takeIf { it.isNotBlank() } ?: continue
                val artist = (o["artists"] as? JsonArray).orEmpty().mapNotNull { it.jsonObject.string("name") }.joinToString(", ")
                if (best == null || score > best.score) best = Match(title, artist, score)
            }
        }
        return best
    }

    private fun JsonObject.string(key: String): String? = (this[key] as? kotlinx.serialization.json.JsonPrimitive)?.content
}
