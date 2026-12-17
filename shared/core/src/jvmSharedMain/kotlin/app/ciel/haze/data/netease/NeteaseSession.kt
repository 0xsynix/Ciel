package app.ciel.haze.data.netease

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

data class NeteaseSession(val cookies: Map<String, String> = emptyMap()) {

    val signedIn: Boolean get() = !cookies["MUSIC_U"].isNullOrEmpty()

    fun header(): String = (cookies + CLIENT_FIELDS).entries.joinToString("; ") { (k, v) -> "$k=$v" }

    fun rotate(setCookies: List<String>): NeteaseSession {
        val next = cookies.toMutableMap()
        for (line in setCookies) {
            val parts = line.split(';').map(String::trim)
            val (name, value) = parts.first().split('=', limit = 2).takeIf { it.size == 2 } ?: continue
            if (name !in KEPT) continue
            val expired = parts.drop(1).any { it.equals("Max-Age=0", ignoreCase = true) } || value.isEmpty()
            if (expired) next.remove(name) else next[name] = value
        }
        return NeteaseSession(next)
    }

    fun encode(): String = JsonObject(cookies.mapValues { JsonPrimitive(it.value) }).toString()

    companion object {
        private val KEPT = setOf("MUSIC_U", "__csrf", "NMTID", "MUSIC_A_T", "MUSIC_R_T")
        private val CLIENT_FIELDS = mapOf("os" to "pc", "appver" to "3.1.17.204416")

        fun decode(stored: String?): NeteaseSession {
            val o = stored?.let { runCatching { Json.parseToJsonElement(it) as? JsonObject }.getOrNull() } ?: return NeteaseSession()
            return NeteaseSession(o.mapNotNull { (k, v) -> (v as? JsonPrimitive)?.contentOrNull?.let { k to it } }.filter { it.first in KEPT }.toMap())
        }
    }
}
