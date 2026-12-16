package app.ciel.haze.data.netease

import java.math.BigInteger
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * The two request encodings music.163.com accepts from a web or desktop client.
 *
 * Constants and steps follow NeteaseCloudMusicApiEnhanced's util/crypto.js
 * (MIT; licence text in assets/licenses). They are obfuscation the server
 * requires, not secrets: nothing here protects the user's session.
 */
object NeteaseCrypto {
    private const val PRESET_KEY = "0CoJUm6Qyw8W8jud"
    private const val IV = "0102030405060708"
    private const val EAPI_KEY = "e82ckenh8dichen8"
    private const val KEY_CHARS = "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789"
    private val RSA_EXPONENT = BigInteger("010001", 16)
    private val RSA_MODULUS = BigInteger(
        "00e0b509f6259df8642dbc35662901477df22677ec152b5ff68ace615bb7b725152b3ab17a876aea8a5aa76d2e417629ec4ee341f56135fccf695280104e0312ecbda92557c93870114af6c9d05c4f7f0c3685b7a46bee255932575cce10b424d813cfe4875d3e82047b97ddef52741d546b8e289dc6935b3ece0462db0a22b8e7",
        16,
    )
    private val random = SecureRandom()

    /** `/weapi/…`: AES-CBC twice (preset key, then a fresh one), the fresh key sent RSA-wrapped. */
    fun weapi(json: String, secretKey: String = randomKey()): Map<String, String> {
        val once = cbc(json, PRESET_KEY)
        return mapOf("params" to cbc(once, secretKey), "encSecKey" to rsa(secretKey.reversed()))
    }

    /** `/eapi/…`: the API path (`/api/…`), the body and an MD5 of both, AES-ECB, uppercase hex. */
    fun eapi(path: String, json: String): Map<String, String> {
        val digest = md5("nobody${path}use${json}md5forencrypt")
        val text = "$path-36cd479b6b5-$json-36cd479b6b5-$digest"
        return mapOf("params" to ecb(Cipher.ENCRYPT_MODE, text.toByteArray()).toHex().uppercase())
    }

    /** Reverses [eapi]'s encoding; eapi responses can come back encoded the same way. */
    fun eapiDecrypt(hex: String): String =
        String(ecb(Cipher.DECRYPT_MODE, hex.chunked(2).map { it.toInt(16).toByte() }.toByteArray()))

    internal fun randomKey(): String = String(CharArray(16) { KEY_CHARS[random.nextInt(KEY_CHARS.length)] })

    private fun cbc(text: String, key: String): String = Cipher.getInstance("AES/CBC/PKCS5Padding").run {
        init(Cipher.ENCRYPT_MODE, SecretKeySpec(key.toByteArray(), "AES"), IvParameterSpec(IV.toByteArray()))
        Base64.getEncoder().encodeToString(doFinal(text.toByteArray()))
    }

    private fun ecb(mode: Int, bytes: ByteArray): ByteArray = Cipher.getInstance("AES/ECB/PKCS5Padding").run {
        init(mode, SecretKeySpec(EAPI_KEY.toByteArray(), "AES"))
        doFinal(bytes)
    }

    // Textbook RSA without padding, as the server expects.
    private fun rsa(text: String): String =
        BigInteger(1, text.toByteArray()).modPow(RSA_EXPONENT, RSA_MODULUS).toString(16).padStart(256, '0')

    private fun md5(text: String): String = MessageDigest.getInstance("MD5").digest(text.toByteArray()).toHex()

    private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }
}
