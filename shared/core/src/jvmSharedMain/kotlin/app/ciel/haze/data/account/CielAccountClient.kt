package app.ciel.haze.data.account

import app.ciel.haze.data.Http
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

/** The server answered 401: the session is missing, expired or revoked. */
class SignedOutException : Exception("Signed out of your Ciel account")

/**
 * Talks to the Ciel account server (server/accounts) for the phone and the
 * TV. Blocking: call it off the main thread. Where the session is kept, and
 * how the browser is opened, are each app's own business.
 */
class CielAccountClient(server: String, private val http: OkHttpClient = Http.client) {
    private val base = server.trimEnd('/')

    @Serializable
    data class DeviceStart(
        @SerialName("device_code") val deviceCode: String,
        @SerialName("user_code") val userCode: String,
        @SerialName("verification_uri_complete") val verificationUri: String,
        @SerialName("expires_in") val expiresInSec: Int,
        val interval: Int,
    )

    @Serializable
    private data class Error(val error: String = "")

    fun providers(): List<String> = runCatching {
        http.newCall(Request.Builder().url("$base/api/auth/providers").build()).execute().use {
            if (it.isSuccessful) json.decodeFromString<CielProviders>(it.body.string()).known else emptyList()
        }
    }.getOrDefault(emptyList())

    fun exchange(code: String, verifier: String, deviceName: String): CielSession =
        token(mapOf("code" to code, "code_verifier" to verifier, "device_name" to deviceName))
            ?: error("Sign-in did not finish. Try again.")

    fun startDevice(): DeviceStart = post("/api/auth/device", "{}").use {
        check(it.isSuccessful) { "The Ciel server could not start a TV sign-in" }
        json.decodeFromString(it.body.string())
    }

    /** The session once the phone has finished, or null while it is still pending. */
    fun pollDevice(deviceCode: String, deviceName: String): CielSession? =
        token(mapOf("device_code" to deviceCode, "device_name" to deviceName))

    private fun token(body: Map<String, String>): CielSession? =
        post("/api/auth/token", json.encodeToString(body)).use {
            val text = it.body.string()
            when {
                it.isSuccessful -> json.decodeFromString<CielSession>(text)
                runCatching { json.decodeFromString<Error>(text).error }.getOrNull() == "authorization_pending" -> null
                else -> error("Sign-in did not finish. Try again.")
            }
        }

    fun me(session: CielSession): CielUser = authed(session, "GET", "/api/me").use {
        check(it.isSuccessful) { "HTTP ${it.code}" }
        json.decodeFromString<MeResponse>(it.body.string()).user
    }

    fun updateIdentity(
        session: CielSession,
        avatar: String? = null,
        appLockEnabled: Boolean? = null,
        name: String? = null,
    ): CielUser {
        val update = IdentityUpdate(avatar, appLockEnabled, name)
        return authed(session, "PUT", "/api/me/identity", json.encodeToString(update)).use {
            check(it.isSuccessful) { "HTTP ${it.code}" }
            json.decodeFromString<MeResponse>(it.body.string()).user
        }
    }

    @Serializable
    private data class IdentityUpdate(
        val avatar: String? = null,
        @SerialName("app_lock_enabled") val appLockEnabled: Boolean? = null,
        /** The name chosen in the app; empty goes back to the sign-in provider's. */
        val name: String? = null,
    )

    /** Ends this session, or every session of the account. A failure here is not fatal: the device forgets it anyway. */
    fun logout(session: CielSession, everywhere: Boolean) {
        runCatching { authed(session, "POST", if (everywhere) "/api/auth/logout-all" else "/api/auth/logout").close() }
    }

    fun deleteAccount(session: CielSession) = authed(session, "DELETE", "/api/me").use {
        check(it.code == 204) { "The account could not be deleted. Try again." }
    }

    /** The account's synced customization profile and the server time it was stored (ms); null when none is. */
    fun getProfile(session: CielSession): Pair<String, Long>? = authed(session, "GET", "/api/me/profile").use {
        if (it.code == 204 || it.code == 404) return null
        check(it.isSuccessful) { "HTTP ${it.code}" }
        it.body.string() to (it.header("X-Ciel-Updated-At")?.toLongOrNull() ?: 0L)
    }

    /** Stores [json] as the account's profile; returns the server time it was stored (ms). */
    fun putProfile(session: CielSession, json: String): Long = authed(session, "PUT", "/api/me/profile", json).use {
        check(it.isSuccessful) { "HTTP ${it.code}" }
        Companion.json.decodeFromString<UpdatedAt>(it.body.string()).updatedAt
    }

    @Serializable
    private data class UpdatedAt(@kotlinx.serialization.SerialName("updated_at") val updatedAt: Long)

    @Serializable
    private data class MeResponse(val user: CielUser)

    private fun post(path: String, body: String): Response = http.newCall(
        Request.Builder().url(base + path).post(body.toRequestBody(JSON)).build(),
    ).execute()

    private fun authed(session: CielSession, method: String, path: String, json: String? = null): Response {
        val body = when {
            method == "GET" -> null
            json != null -> json.toRequestBody(JSON)
            else -> ByteArray(0).toRequestBody(null)
        }
        val response = http.newCall(
            Request.Builder().url(base + path).method(method, body)
                .header("Authorization", "Bearer ${session.token}").build(),
        ).execute()
        if (response.code == 401) {
            response.close()
            throw SignedOutException()
        }
        return response
    }

    companion object {
        private val JSON = "application/json".toMediaType()
        private val json = Json { ignoreUnknownKeys = true }
        private val random = SecureRandom()

        fun randomString(bytes: Int): String =
            Base64.getUrlEncoder().withoutPadding().encodeToString(ByteArray(bytes).also(random::nextBytes))

        /** A PKCE verifier and its S256 challenge (RFC 7636). */
        fun pkcePair(): Pair<String, String> {
            val verifier = randomString(48)
            val digest = MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray())
            return verifier to Base64.getUrlEncoder().withoutPadding().encodeToString(digest)
        }

        fun encodeSession(session: CielSession): String = json.encodeToString(session)
        fun decodeSession(text: String?): CielSession? = text?.let { runCatching { json.decodeFromString<CielSession>(it) }.getOrNull() }
    }
}
