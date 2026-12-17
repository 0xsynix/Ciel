package app.ciel.haze.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import app.ciel.haze.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Call
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.security.MessageDigest

object AppUpdateChecker {

    data class UpdateInfo(
        val version: String,
        val releaseUrl: String,
        val apkUrl: String?,
        val apkSha256: String? = null,
        val apkSize: Long? = null,
        val notes: String?,
    )

    internal data class UpdateAsset(
        val name: String,
        val url: String,
        val sha256: String?,
        val size: Long?,
    )

    private const val CACHE_SUBDIR = "updates"
    private const val PARTIAL_SUFFIX = ".part"
    private const val MAX_RETRIES = 5
    private const val RETRY_BASE_DELAY_MS = 1_000L

    private val downloadScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var downloadJob: Job? = null

    @Volatile
    private var activeCall: Call? = null

    private val LATEST_RELEASE_URL = BuildConfig.CIEL_RELEASE_API_URL.trim().ifBlank {
        "https://api.github.com/repos/diimhaze/Ciel/releases/latest"
    }
    private val RECENT_RELEASES_URL = LATEST_RELEASE_URL.removeSuffix("/").removeSuffix("/latest") + "?per_page=100"
    private const val TV_APK_PREFIX = "CielTV-"

    private val json = Json { ignoreUnknownKeys = true }

    private val _available = MutableStateFlow<UpdateInfo?>(null)
    val available = _available.asStateFlow()

    private val nightlyBuild = BuildConfig.VERSION_NAME.contains("-nightly.", ignoreCase = true)
    private val _nightly = MutableStateFlow(nightlyBuild)
    val nightly = _nightly.asStateFlow()
    private val checkScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @Volatile private var channelRevision = 0L

    @Synchronized
    fun init(context: Context) {
        val prefs = context.getSharedPreferences("ciel_update_channel", Context.MODE_PRIVATE)
        val editor = prefs.edit()
        if (nightlyBuild && prefs.getInt("nightly_build_code", -1) != BuildConfig.VERSION_CODE) {
            editor.putBoolean("follow_nightly", true).putInt("nightly_build_code", BuildConfig.VERSION_CODE)
            _nightly.value = true
        } else {
            _nightly.value = prefs.getBoolean("follow_nightly", nightlyBuild)
        }
        editor.apply()
    }

    @Synchronized
    fun setNightly(context: Context, enabled: Boolean) {
        if (_nightly.value == enabled) return
        context.getSharedPreferences("ciel_update_channel", Context.MODE_PRIVATE)
            .edit().putBoolean("follow_nightly", enabled).apply()
        channelRevision++
        _nightly.value = enabled
        _available.value = null
        checkScope.launch { check() }
    }

    sealed interface DownloadState {
        data object Idle : DownloadState
        data class Downloading(val fraction: Float) : DownloadState
        data class Ready(val file: File) : DownloadState
        data class Failed(val message: String) : DownloadState
    }

    private val _download = MutableStateFlow<DownloadState>(DownloadState.Idle)
    val download = _download.asStateFlow()

    @Volatile
    private var downloadCancelled = false

    internal data class Candidate(
        val release: JsonObject,
        val version: String,
        val asset: UpdateAsset?,
        val code: Int? = null,
    )

    suspend fun check() = withContext(Dispatchers.IO) {
        val revision = channelRevision
        val includeNightly = _nightly.value
        runCatching {
            val prefix = BuildConfig.UPDATE_APK_PREFIX
            val abis = Build.SUPPORTED_ABIS.toList()
            val isTv = prefix == TV_APK_PREFIX
            val request = Request.Builder().url(if (isTv || includeNightly) RECENT_RELEASES_URL else LATEST_RELEASE_URL).build()
            val body = Http.client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) null else response.body?.string()
            } ?: return@runCatching
            val parsed = json.parseToJsonElement(body)
            val releases = when (parsed) {
                is JsonArray -> parsed
                is JsonObject -> JsonArray(listOf(parsed))
                else -> return@runCatching
            }
            val candidate = findUpdate(
                releases, abis, prefix, includeNightly, BuildConfig.VERSION_CODE, BuildConfig.VERSION_NAME,
            )
            if (revision != channelRevision) return@runCatching
            if (candidate == null) {
                _available.value = null
                return@runCatching
            }
            val release = candidate.release
            val url = release["html_url"]?.jsonPrimitive?.contentOrNull ?: return@runCatching
            val asset = candidate.asset
            _available.value = UpdateInfo(
                    version = candidate.version,
                    releaseUrl = url,
                    apkUrl = asset?.url,
                    apkSha256 = asset?.sha256,
                    apkSize = asset?.size,
                    notes = release["body"]?.jsonPrimitive?.contentOrNull,
            )
        }
    }

    private data class ReleaseMetadata(val code: Int, val channel: String, val version: String, val run: Int)
    private val metadataMarker = Regex("""<!--\s*ciel-release\s+(\{[^\r\n]*?\})\s*-->""")
    private val versionPattern = Regex("""\d+\.\d+(?:\.\d+){0,2}""")

    private fun metadata(body: String): ReleaseMetadata? = runCatching {
        val raw = metadataMarker.find(body)?.groupValues?.get(1) ?: return null
        val obj = json.parseToJsonElement(raw) as? JsonObject ?: return null
        val code = obj["code"]?.jsonPrimitive?.contentOrNull?.toIntOrNull() ?: return null
        val channel = obj["channel"]?.jsonPrimitive?.contentOrNull ?: return null
        val version = obj["version"]?.jsonPrimitive?.contentOrNull ?: return null
        val run = obj["run"]?.jsonPrimitive?.contentOrNull?.toIntOrNull() ?: return null
        if (code <= 0 || run < 0 || channel !in setOf("stable", "nightly") || !versionPattern.matches(version)) return null
        ReleaseMetadata(code, channel, version, run)
    }.getOrNull()

    internal fun findUpdate(
        releases: JsonArray,
        supportedAbis: List<String>,
        prefix: String,
        includeNightly: Boolean,
        currentCode: Int?,
        currentVersion: String?,
    ): Candidate? {
        var best: Candidate? = null
        for (release in releases.filterIsInstance<JsonObject>()) {
            if (release["draft"]?.jsonPrimitive?.contentOrNull == "true") continue
            val prerelease = release["prerelease"]?.jsonPrimitive?.contentOrNull == "true"
            val body = release["body"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val meta = metadata(body)
            if (meta == null && (prerelease || body.contains("ciel-release"))) continue
            if (meta?.channel == "nightly" && !includeNightly) continue
            if (meta?.channel == "stable" && prerelease) continue
            val asset = selectUpdateApk(release, supportedAbis, prefix) ?: continue
            val fileVersion = asset.name.substring(prefix.length).dropLast(".apk".length)
                .substringBefore('_').removePrefix("v")
            val version = if (meta != null) {
                val expected = if (meta.channel == "nightly") "${meta.version}-nightly.${meta.run}" else meta.version
                if (fileVersion != expected) continue
                expected
            } else {
                if (!versionPattern.matches(fileVersion)) continue
                fileVersion
            }
            if (currentCode != null && meta != null && meta.code <= currentCode) continue
            if (meta == null && currentVersion != null) {
                val legacyCurrent = if (currentVersion.contains("-nightly.", true)) currentVersion.substringBefore('-') else currentVersion
                if (!isNewer(version, legacyCurrent)) continue
            }
            val candidate = Candidate(release, version, asset, meta?.code)
            val previous = best
            if (previous == null || when {
                    candidate.code != null && previous.code != null -> candidate.code > previous.code
                    candidate.code != null -> true
                    previous.code != null -> false
                    else -> isNewer(candidate.version, previous.version)
                }
            ) {
                best = candidate
            }
        }
        return best
    }

    suspend fun clearCache(context: Context) = withContext(Dispatchers.IO) {
        if (downloadJob?.isActive == true || _download.value is DownloadState.Ready) return@withContext
        File(context.cacheDir, CACHE_SUBDIR).listFiles()?.forEach {
            if (!it.name.endsWith(PARTIAL_SUFFIX)) it.delete()
        }
    }

    internal fun selectUpdateApk(
        release: JsonObject,
        supportedAbis: List<String>,
        prefix: String,
    ): UpdateAsset? {
        val apks = release["assets"]?.jsonArray
            ?.mapNotNull { it as? JsonObject }
            ?.mapNotNull { asset ->
                val name = asset["name"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                val url = asset["browser_download_url"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                val ours = name.startsWith(prefix, ignoreCase = true) &&
                    name.endsWith(".apk", ignoreCase = true) &&
                    asset["state"]?.jsonPrimitive?.contentOrNull == "uploaded"
                if (!ours) return@mapNotNull null
                val digest = asset["digest"]?.jsonPrimitive?.contentOrNull
                    ?.removePrefix("sha256:")
                    ?.takeIf { it.length == 64 }
                val size = asset["size"]?.jsonPrimitive?.contentOrNull?.toLongOrNull()
                UpdateAsset(name, url, digest, size)
            }
            .orEmpty()

        supportedAbis.forEach { abi ->
            apks.firstOrNull { it.name.substringBeforeLast('.').endsWith("_$abi", ignoreCase = true) }
                ?.let { return it }
        }
        return apks.firstOrNull { asset ->
            asset.name.substringBeforeLast('.').substringAfter(prefix).none { it == '_' }
        }
    }

    fun startDownload(context: Context) {
        if (downloadJob?.isActive == true) return
        val appContext = context.applicationContext
        val previous = downloadJob
        downloadJob = downloadScope.launch {
            previous?.join()
            downloadApk(appContext)
        }
    }

    suspend fun downloadApk(context: Context): Unit = withContext(Dispatchers.IO) {
        val info = _available.value ?: return@withContext
        val url = info.apkUrl ?: return@withContext
        downloadCancelled = false
        _download.value = DownloadState.Downloading(0f)

        val dir = File(context.cacheDir, CACHE_SUBDIR).apply { mkdirs() }
        val target = File(dir, "ciel-${info.version}.apk")
        val partial = File(dir, target.name + PARTIAL_SUFFIX)
        dir.listFiles()?.forEach { if (it != partial) it.delete() }

        var attempt = 0
        while (true) {
            try {
                if (!transfer(url, partial)) {
                    _download.value = DownloadState.Idle
                    return@withContext
                }
                val failure = verifyDownload(info.apkSize, info.apkSha256, partial)
                if (failure != null) {
                    partial.delete()
                    _download.value = DownloadState.Failed(failure)
                    return@withContext
                }
                if (!partial.renameTo(target)) throw IOException("Couldn't save the downloaded update")
                _download.value = DownloadState.Ready(target)
                return@withContext
            } catch (e: CancellationException) {
                _download.value = DownloadState.Idle
                throw e
            } catch (e: IOException) {
                if (downloadCancelled) {
                    _download.value = DownloadState.Idle
                    return@withContext
                }
                if (++attempt > MAX_RETRIES) {
                    _download.value = DownloadState.Failed(e.message ?: "Download failed")
                    return@withContext
                }
                delay(RETRY_BASE_DELAY_MS shl (attempt - 1))
            } catch (e: Exception) {
                _download.value = if (downloadCancelled) {
                    DownloadState.Idle
                } else {
                    DownloadState.Failed(e.message ?: "Download failed")
                }
                return@withContext
            }
        }
    }

    private fun isTransient(code: Int) =
        code == 408 || code == 425 || code == 429 || code >= 500

    internal fun transfer(url: String, partial: File): Boolean {
        val have = partial.length()
        val request = Request.Builder().url(url)
            .header("Accept-Encoding", "identity")
            .apply { if (have > 0) header("Range", "bytes=$have-") }
            .build()
        val call = Http.client.newCall(request)
        activeCall = call
        try {
            if (downloadCancelled) return false
            call.execute().use { response ->
                if (response.code == 416) {
                    val size = response.header("Content-Range")?.substringAfter("/")?.toLongOrNull()
                    if (size == have) return true
                    partial.delete()
                    throw IOException("Download restarted")
                }
                if (isTransient(response.code)) throw IOException("Download failed: HTTP ${response.code}")
                check(response.isSuccessful) { "Download failed: HTTP ${response.code}" }
                val body = response.body ?: throw IOException("Empty download body")

                val resumed = response.code == 206 && have > 0
                if (resumed) {
                    val start = response.header("Content-Range")
                        ?.removePrefix("bytes ")?.substringBefore("-")?.toLongOrNull()
                    if (start != have) {
                        partial.delete()
                        throw IOException("Server resumed from the wrong place")
                    }
                }
                val offset = if (resumed) have else 0L
                val remaining = body.contentLength().takeIf { it > 0 }
                val total = remaining?.let { it + offset }

                var written = offset
                body.byteStream().use { input ->
                    java.io.FileOutputStream(partial, resumed).use { output ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            if (downloadCancelled) return false
                            val read = input.read(buffer)
                            if (read == -1) break
                            output.write(buffer, 0, read)
                            written += read
                            total?.let {
                                _download.value =
                                    DownloadState.Downloading((written.toFloat() / it).coerceIn(0f, 1f))
                            }
                        }
                    }
                }
                if (total != null && written != total) throw IOException("Connection closed early")
            }
        } finally {
            activeCall = null
        }
        return true
    }

    fun cancelDownload() {
        downloadCancelled = true
        activeCall?.cancel()
        downloadJob?.cancel()
    }

    internal fun verifyDownload(expectedSize: Long?, expectedSha256: String?, file: File): String? {
        if (expectedSize != null && file.length() != expectedSize) {
            return "Downloaded APK size does not match the release"
        }
        if (expectedSha256 != null) {
            val digest = MessageDigest.getInstance("SHA-256")
            file.inputStream().use { input ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val read = input.read(buffer)
                    if (read == -1) break
                    digest.update(buffer, 0, read)
                }
            }
            val actual = digest.digest().joinToString("") { "%02x".format(java.util.Locale.ROOT, it) }
            if (!expectedSha256.equals(actual, ignoreCase = true)) return "Downloaded APK failed its SHA-256 check"
        }
        return null
    }

    fun resetDownload() {
        _download.value = DownloadState.Idle
    }

    fun installApk(context: Context, file: File) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !context.packageManager.canRequestPackageInstalls()
        ) {
            val opened = runCatching {
                context.startActivity(
                    Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES)
                        .setData(Uri.parse("package:${context.packageName}"))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            }.isSuccess
            if (opened) return
        }
        val archive = runCatching { context.packageManager.getPackageArchiveInfo(file.absolutePath, 0) }.getOrNull()
        if (!isExpectedPackage(archive?.packageName, context.packageName)) {
            file.delete()
            _download.value = DownloadState.Failed("Downloaded APK is not ${context.packageName}")
            return
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        context.startActivity(
            Intent(Intent.ACTION_INSTALL_PACKAGE)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .putExtra(Intent.EXTRA_NOT_UNKNOWN_SOURCE, true)
                .putExtra(Intent.EXTRA_RETURN_RESULT, true)
                .addFlags(
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or
                        Intent.FLAG_ACTIVITY_NEW_TASK,
                ),
        )
    }

    internal fun isExpectedPackage(archivePackage: String?, ownPackage: String): Boolean =
        archivePackage != null && archivePackage == ownPackage

    private data class ParsedVersion(val parts: List<Int>, val isPreRelease: Boolean)

    private fun parseVersion(raw: String): ParsedVersion {
        val dash = raw.indexOf('-')
        val base = if (dash >= 0) raw.substring(0, dash) else raw
        return ParsedVersion(base.split(".").map { it.toIntOrNull() ?: 0 }, dash >= 0)
    }

    private fun isNewer(latest: String, current: String): Boolean {
        val l = parseVersion(latest)
        val c = parseVersion(current)
        for (i in 0 until maxOf(l.parts.size, c.parts.size)) {
            val a = l.parts.getOrElse(i) { 0 }
            val b = c.parts.getOrElse(i) { 0 }
            if (a != b) return a > b
        }
        return c.isPreRelease && !l.isPreRelease
    }
}
