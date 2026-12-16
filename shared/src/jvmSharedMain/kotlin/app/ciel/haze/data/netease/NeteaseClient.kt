package app.ciel.haze.data.netease

import app.ciel.haze.data.Http
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import okhttp3.FormBody
import okhttp3.MediaType.Companion.toMediaType
import okio.source
import okhttp3.Request

class NeteaseResponse(val body: String, val setCookies: List<String>)

/** One POST; swapped for a fake in tests. Runs on the caller's thread (callers are on IO). */
fun interface NeteaseTransport {
    fun post(url: String, form: Map<String, String>, cookie: String): NeteaseResponse
}

object OkHttpNeteaseTransport : NeteaseTransport {
    private const val USER_AGENT =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Safari/537.36"

    override fun post(url: String, form: Map<String, String>, cookie: String): NeteaseResponse {
        val body = FormBody.Builder().apply { form.forEach { (k, v) -> add(k, v) } }.build()
        val request = Request.Builder().url(url).post(body)
            .header("User-Agent", USER_AGENT)
            .header("Referer", "https://music.163.com")
            .header("Cookie", cookie)
            .build()
        return Http.client.newCall(request).execute().use { r ->
            NeteaseResponse(r.body?.string().orEmpty(), r.headers("Set-Cookie"))
        }
    }
}

/**
 * The music.163.com calls Ciel makes. Endpoints and fields follow
 * NeteaseCloudMusicApiEnhanced (MIT). [cookie] supplies the stored session;
 * every response's Set-Cookie goes to [onCookies] so the session rotates.
 */
class NeteaseClient(
    private val transport: NeteaseTransport = OkHttpNeteaseTransport,
    private val cookie: () -> String,
    private val onCookies: (List<String>) -> Unit,
) {
    fun qrKey(): String = weapi("/login/qrcode/unikey", obj("type" to 1)).str("unikey")
        ?: throw NeteaseError.Unexpected(200)

    fun qrCheck(key: String): QrState {
        val code = callCode(weapiUrl("/login/qrcode/client/login"), weapiForm(obj("key" to key, "type" to 1)))
        return when (code.first) {
            800 -> QrState.Expired
            801 -> QrState.Waiting
            802 -> QrState.Scanned
            803 -> QrState.Confirmed
            else -> throw errorFor(code.first, code.second)
        }
    }

    /** Null when the stored cookie no longer signs anyone in. */
    fun account(): NeteaseProfile? {
        val profile = weapi("/w/nuser/account/get", obj()).obj("profile") ?: return null
        return NeteaseProfile(
            userId = profile.long("userId") ?: return null,
            nickname = profile.str("nickname").orEmpty(),
            avatarUrl = profile.str("avatarUrl")?.https(),
            vip = (profile.long("vipType") ?: 0) > 0,
        )
    }

    fun search(query: String, limit: Int = 25): List<NeteaseTrack> =
        weapi("/cloudsearch/get/web", obj("s" to query, "type" to 1, "limit" to limit, "offset" to 0))
            .obj("result")?.arr("songs")?.mapNotNull(::track).orEmpty()

    fun songUrl(id: Long, level: String): NeteaseUrl? {
        val data = eapi("/api/song/enhance/player/url/v1", obj("ids" to "[$id]", "level" to level, "encodeType" to "flac"))
            .arr("data")?.firstOrNull() as? JsonObject ?: return null
        val url = data.str("url") ?: return null
        return NeteaseUrl(
            url = url.https(),
            level = data.str("level"),
            bitrate = (data.long("br") ?: 0).toInt(),
            trial = data["freeTrialInfo"].let { it != null && it !is JsonNull },
        )
    }

    fun lyric(id: Long): NeteaseLyric {
        val o = eapi("/api/song/lyric/v1", obj("id" to id, "cp" to false, "tv" to 0, "lv" to 0, "rv" to 0, "kv" to 0, "yv" to 0, "ytv" to 0, "yrv" to 0))
        return NeteaseLyric(
            lrc = o.obj("lrc")?.str("lyric")?.takeIf { it.isNotBlank() },
            yrc = o.obj("yrc")?.str("lyric")?.takeIf { it.isNotBlank() },
        )
    }

    fun toplists(): List<NeteaseChart> = weapi("/toplist", obj()).arr("list")?.mapNotNull { e ->
        val o = e as? JsonObject ?: return@mapNotNull null
        NeteaseChart(o.long("id") ?: return@mapNotNull null, o.str("name").orEmpty(), o.str("coverImgUrl")?.https(), o.str("updateFrequency"))
    }.orEmpty()

    fun playlistTracks(id: Long, limit: Int = 100): List<NeteaseTrack> {
        val ids = weapi("/v6/playlist/detail", obj("id" to id, "n" to 0, "s" to 0)).obj("playlist")?.arr("trackIds")
            ?.mapNotNull { (it as? JsonObject)?.long("id") }?.take(limit).orEmpty()
        if (ids.isEmpty()) return emptyList()
        val c = JsonArray(ids.map { obj("id" to it) }).toString()
        return weapi("/v3/song/detail", obj("c" to c)).arr("songs")?.mapNotNull(::track).orEmpty()
    }

    /** Signed in only: NetEase answers 301 otherwise. */
    fun dailySongs(): List<NeteaseTrack> =
        weapi("/v3/discovery/recommend/songs", obj()).obj("data")?.arr("dailySongs")?.mapNotNull(::track).orEmpty()

    /** Reports one play to the signed-in account's listening history. */
    fun scrobble(id: Long, sourceId: String, seconds: Int) {
        val log = JsonArray(listOf(obj("action" to "play", "json" to obj(
            "download" to 0, "end" to "playend", "id" to id, "sourceId" to sourceId, "time" to seconds, "type" to "song", "wifi" to 0, "source" to "list",
        ))))
        weapi("/feedback/weblog", obj("logs" to log.toString()))
    }

    fun logout() { weapi("/logout", obj()) }

    /**
     * Puts one audio file in the signed-in account's NetEase cloud drive and
     * returns its cloud song id. A file NetEase already has (same MD5) is only
     * linked, not sent again. [open] is read twice: once for the MD5, once to send.
     */
    fun cloudUpload(
        name: String,
        size: Long,
        open: () -> java.io.InputStream,
        title: String,
        artist: String,
        album: String,
        nos: NeteaseNos = OkHttpNeteaseNos,
    ): Long {
        val md5 = open().use { input ->
            val digest = java.security.MessageDigest.getInstance("MD5")
            val buffer = ByteArray(64 * 1024)
            while (true) { val n = input.read(buffer); if (n < 0) break; digest.update(buffer, 0, n) }
            digest.digest().joinToString("") { "%02x".format(it) }
        }
        val check = weapi("/cloud/upload/check", obj("bitrate" to BITRATE, "ext" to "", "length" to size, "md5" to md5, "songId" to "0", "version" to 1))
        val ext = name.substringAfterLast('.', "").lowercase()
        val base = name.substringBeforeLast('.').filterNot(Char::isWhitespace).replace('.', '_')
        fun alloc(bucket: String) = weapi("/nos/token/alloc", obj(
            "bucket" to bucket, "ext" to ext, "filename" to base, "local" to false, "nos_product" to 3, "type" to "audio", "md5" to md5,
        )).obj("result") ?: throw NeteaseError.Unexpected(-1)
        val resourceId = alloc("").str("resourceId") ?: throw NeteaseError.Unexpected(-1)
        if ((check["needUpload"] as? JsonPrimitive)?.contentOrNull == "true") {
            val token = alloc(NOS_BUCKET)
            // The token goes only to NetEase's own object store, never a host a response names elsewhere.
            val host = nos.uploadHosts(NOS_BUCKET).firstOrNull { h ->
                runCatching { java.net.URI(h).host }.getOrNull()?.endsWith(".127.net") == true
            } ?: throw NeteaseError.Unexpected(-2)
            val url = "https://" + java.net.URI(host).host + "/$NOS_BUCKET/" + (token.str("objectKey") ?: throw NeteaseError.Unexpected(-1)) +
                "?offset=0&complete=true&version=1.0"
            nos.put(url, token.str("token") ?: throw NeteaseError.Unexpected(-1), md5, size, open)
        }
        val info = weapi("/upload/cloud/info/v2", obj(
            "md5" to md5, "songid" to (check.str("songId") ?: "0"), "filename" to name,
            "song" to title.ifBlank { name.substringBeforeLast('.') }, "album" to album, "artist" to artist,
            "bitrate" to BITRATE, "resourceId" to resourceId,
        ))
        val cloudId = info.str("songId") ?: throw NeteaseError.Unexpected(-1)
        weapi("/cloud/pub/v2", obj("songid" to cloudId))
        return cloudId.toLongOrNull() ?: 0
    }

    // --- plumbing ---

    private fun weapi(path: String, data: JsonObject): JsonObject = call(weapiUrl(path), weapiForm(data))

    // Signed-in WEAPI calls carry the __csrf cookie as csrf_token, as the MIT client does.
    private fun weapiForm(data: JsonObject): Map<String, String> {
        return NeteaseCrypto.weapi(JsonObject(data + ("csrf_token" to JsonPrimitive(csrfOf(cookie())))).toString())
    }

    private fun eapi(apiPath: String, data: JsonObject): JsonObject {
        val withHeader = JsonObject(data + ("header" to obj("os" to "pc", "appver" to "3.1.17.204416", "requestId" to System.currentTimeMillis().toString())))
        return call("https://interface.music.163.com/eapi" + apiPath.removePrefix("/api"), NeteaseCrypto.eapi(apiPath, withHeader.toString()))
    }

    private fun weapiUrl(path: String) = "https://music.163.com/weapi$path"

    private fun call(url: String, form: Map<String, String>): JsonObject {
        val (code, o) = callCode(url, form)
        if (code != 200) throw errorFor(code, o)
        return o
    }

    private fun callCode(url: String, form: Map<String, String>): Pair<Int, JsonObject> {
        val response = transport.post(url, form, cookie())
        if (response.setCookies.isNotEmpty()) onCookies(response.setCookies)
        val o = runCatching { json.parseToJsonElement(response.body) as JsonObject }.getOrNull()
            ?: throw NeteaseError.Unexpected(-1)
        return (o.long("code")?.toInt() ?: -1) to o
    }

    private fun errorFor(code: Int, o: JsonObject): NeteaseError {
        val message = o.str("message") ?: o.str("msg") ?: ""
        return when {
            code == 301 -> NeteaseError.SignedOut()
            code == 405 || "频繁" in message -> NeteaseError.Throttled()
            code == 8821 || code == -462 -> NeteaseError.NeedsVerification(o.obj("data")?.str("url"))
            code == -460 || message.equals("Cheating", ignoreCase = true) -> NeteaseError.RegionBlocked()
            else -> NeteaseError.Unexpected(code)
        }
    }

    private fun track(e: JsonElement): NeteaseTrack? {
        val o = e as? JsonObject ?: return null
        return NeteaseTrack(
            id = o.long("id") ?: return null,
            title = o.str("name") ?: return null,
            artists = o.arr("ar")?.mapNotNull { (it as? JsonObject)?.str("name") }.orEmpty(),
            album = o.obj("al")?.str("name"),
            durationMs = o.long("dt") ?: 0,
            artUrl = o.obj("al")?.str("picUrl")?.https(),
        )
    }

    internal companion object {
        /** The __csrf value in a Cookie header, or "" signed out. */
        fun csrfOf(cookieHeader: String): String =
            cookieHeader.split(';').map(String::trim).firstOrNull { it.startsWith("__csrf=") }?.substringAfter('=').orEmpty()

        private val json = Json { ignoreUnknownKeys = true }
        private const val BITRATE = "999000"
        private const val NOS_BUCKET = "jd-musicrep-privatecloud-audio-public"

        private fun obj(vararg pairs: Pair<String, Any>): JsonObject = buildJsonObject {
            pairs.forEach { (k, v) ->
                when (v) {
                    is String -> put(k, v)
                    is Number -> put(k, v)
                    is Boolean -> put(k, v)
                    is JsonElement -> put(k, v)
                    else -> error("unsupported $v")
                }
            }
        }

        private fun JsonObject.obj(key: String) = this[key] as? JsonObject
        private fun JsonObject.arr(key: String) = (this[key] as? JsonArray)
        private fun JsonObject.str(key: String) = (this[key] as? JsonPrimitive)?.takeUnless { it is JsonNull }?.contentOrNull
        private fun JsonObject.long(key: String) = (this[key] as? JsonPrimitive)?.longOrNull
        private fun String.https() = if (startsWith("http://")) "https://" + removePrefix("http://") else this
    }
}

/** The binary half of a cloud upload: NetEase's object store (NOS), outside music.163.com. */
interface NeteaseNos {
    fun uploadHosts(bucket: String): List<String>
    fun put(url: String, token: String, md5: String, size: Long, open: () -> java.io.InputStream)
}

object OkHttpNeteaseNos : NeteaseNos {
    override fun uploadHosts(bucket: String): List<String> {
        val request = Request.Builder().url("https://wanproxy.127.net/lbs?version=1.0&bucketname=$bucket").build()
        return Http.client.newCall(request).execute().use { r ->
            val o = runCatching { Json.parseToJsonElement(r.body?.string().orEmpty()) as JsonObject }.getOrNull()
            (o?.get("upload") as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }.orEmpty()
        }
    }

    override fun put(url: String, token: String, md5: String, size: Long, open: () -> java.io.InputStream) {
        val body = object : okhttp3.RequestBody() {
            // shortcut: generic type for every format; send the real MIME if NOS ever rejects or mislabels a FLAC.
            override fun contentType() = "application/octet-stream".toMediaType()
            override fun contentLength() = size
            override fun isOneShot() = true
            override fun writeTo(sink: okio.BufferedSink) { open().use { sink.writeAll(it.source()) } }
        }
        val request = Request.Builder().url(url).post(body).header("x-nos-token", token).header("Content-MD5", md5).build()
        Http.client.newCall(request).execute().use { r -> if (!r.isSuccessful) throw NeteaseError.Unexpected(r.code) }
    }
}
