package app.ciel.haze.data.stats

import android.content.Context
import android.net.Uri
import app.ciel.haze.BuildConfig
import app.ciel.haze.data.settings.AppSettings
import app.ciel.haze.data.settings.SearchHistory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.decodeFromStream
import kotlinx.serialization.json.encodeToStream
import java.io.InputStream
import java.io.OutputStream
import java.io.PushbackInputStream
import java.util.zip.GZIPInputStream
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

object Backup {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = true
    }

    private val compactJson = Json(json) { prettyPrint = false }

    fun suggestedName(): String =
        "ciel-backup-${DateTimeFormatter.ofPattern("yyyy-MM-dd").format(
            Instant.now().atZone(ZoneId.systemDefault()),
        )}.json"

    suspend fun exportTo(context: Context, target: Uri): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            context.contentResolver.openOutputStream(target, "wt")
                ?.use { writeTo(it, pretty = true) }
                ?: error("Couldn't open that file for writing")
        }
    }

    @OptIn(ExperimentalSerializationApi::class)
    suspend fun writeTo(out: OutputStream, pretty: Boolean): Int = withContext(Dispatchers.IO) {
        val buckets = ListeningStats.exportAll()
        val file = BackupFile(
            versionName = BuildConfig.VERSION_NAME,
            exportedAt = Instant.now().toString(),
            settings = AppSettings.exportPrefs().mapNotNull { (key, value) ->
                PrefValue.of(value)?.let { key to it }
            }.toMap(),
            listening = buckets,
            cielAccount = exportAccount(),
        )
        (if (pretty) json else compactJson).encodeToStream(BackupFile.serializer(), file, out)
        out.flush()
        buckets.size
    }

    suspend fun importFrom(context: Context, source: Uri): Result<Summary> = withContext(Dispatchers.IO) {
        runCatching {
            context.contentResolver.openInputStream(source)
                ?.use { readFrom(it, context) }
                ?: error("Couldn't open that file")
        }
    }

    @OptIn(ExperimentalSerializationApi::class)
    suspend fun readFrom(input: InputStream, context: Context): Summary = withContext(Dispatchers.IO) {
        val file = decodeBackup(input)
        require(file.version <= SCHEMA_VERSION) {
            "That backup was written by a newer version of Ciel"
        }

        ListeningStats.importAll(file.listening)
        AppSettings.importPrefs(file.settings.mapValues { it.value.decoded() })
        SearchHistory.reload()
        file.cielAccount?.takeIf { it.id == null && app.ciel.haze.auth.CielAccounts.session.value == null }?.let { account ->
            app.ciel.haze.data.listentogether.ListenTogether.setNickname(account.name)
            account.avatar?.let { app.ciel.haze.auth.CielAccounts.setAvatar(
                context, it,
            ).getOrThrow() }
        }
        Summary(
            months = file.listening.size,
            settings = file.settings.size,
            from = file.versionName,
            at = file.exportedAt,
        )
    }

    @OptIn(ExperimentalSerializationApi::class)
    internal fun decodeBackup(input: InputStream): BackupFile {
        val peek = PushbackInputStream(input, 2)
        val header = ByteArray(2)
        val count = peek.read(header)
        if (count > 0) peek.unread(header, 0, count)
        val stream = if (count == 2 && header[0] == 0x1f.toByte() && header[1] == 0x8b.toByte()) GZIPInputStream(peek) else peek
        val root = runCatching { json.decodeFromStream<JsonObject>(stream) }
            .getOrElse { error("That doesn't look like a Ciel backup") }
        val app = (root["app"] as? JsonPrimitive)?.content?.lowercase()
        require(app == null || app in setOf("ciel", "daze", "aveu", "bitchord", "nuvx", "convx", "metrolist")) {
            "That backup is from another app"
        }
        require(root["settings"] is JsonObject || root["listening"] is JsonArray || root["replay"] is JsonArray) {
            "That doesn't look like a Ciel backup"
        }
        val normalized = if ("listening" !in root && root["replay"] is JsonArray) {
            JsonObject(root + ("listening" to root.getValue("replay")))
        } else root
        val file = json.decodeFromJsonElement(BackupFile.serializer(), normalized)
        require(file.version in 0..SCHEMA_VERSION) { "That backup was written by a newer version of Ciel" }
        require(file.listening.all { runCatching { java.time.YearMonth.parse(it.month) }.isSuccess }) {
            "This backup contains undated listening data that this version cannot restore"
        }
        return file
    }

    data class Summary(
        val months: Int,
        val settings: Int,
        val from: String,
        val at: String,
    )

    private const val APP_TAG = "ciel"

    private const val SCHEMA_VERSION = 1

    @Serializable
    data class BackupFile(
        val app: String = APP_TAG,
        val version: Int = SCHEMA_VERSION,
        val versionName: String = "",
        val exportedAt: String = "",
        val settings: Map<String, PrefValue> = emptyMap(),
        val listening: List<StoredBucket> = emptyList(),
        val cielAccount: AccountSnapshot? = null,
    )

    @Serializable
    data class AccountSnapshot(
        val id: String? = null,
        val name: String,
        val avatar: String? = null,
        val provider: String? = null,
    )

    private fun exportAccount(): AccountSnapshot? {
        val user = app.ciel.haze.auth.CielAccounts.session.value?.user
        if (user != null) return AccountSnapshot(user.id, user.name, user.avatar, user.provider)
        val name = app.ciel.haze.data.listentogether.ListenTogether.nickname()
        val avatar = app.ciel.haze.auth.CielAccounts.localAvatar.value
        return if (name.isBlank() && avatar == null) null else AccountSnapshot(name = name, avatar = avatar)
    }

    @Serializable
    data class PrefValue(
        val type: String,
        val value: String? = null,
        val values: List<String> = emptyList(),
    ) {
        fun decoded(): Any? = when (type) {
            BOOLEAN -> value?.toBooleanStrictOrNull()
            INT -> value?.toIntOrNull()
            LONG -> value?.toLongOrNull()
            FLOAT -> value?.toFloatOrNull()
            STRING -> value
            STRING_SET -> values.toSet()
            else -> null
        }

        companion object {
            fun of(value: Any?): PrefValue? = when (value) {
                is Boolean -> PrefValue(BOOLEAN, value.toString())
                is Int -> PrefValue(INT, value.toString())
                is Long -> PrefValue(LONG, value.toString())
                is Float -> PrefValue(FLOAT, value.toString())
                is String -> PrefValue(STRING, value)
                is Set<*> -> PrefValue(STRING_SET, values = value.filterIsInstance<String>())
                else -> null
            }

            private const val BOOLEAN = "bool"
            private const val INT = "int"
            private const val LONG = "long"
            private const val FLOAT = "float"
            private const val STRING = "string"
            private const val STRING_SET = "stringSet"
        }
    }
}
