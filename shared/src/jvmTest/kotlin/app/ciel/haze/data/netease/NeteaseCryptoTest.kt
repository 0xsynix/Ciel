package app.ciel.haze.data.netease

import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec
import kotlin.test.Test
import kotlin.test.assertEquals

class NeteaseCryptoTest {

    // Vectors computed outside Kotlin: openssl for EAPI, Python pow() for the RSA step.
    @Test
    fun eapiMatchesUpstreamVector() {
        val params = NeteaseCrypto.eapi("/api/test", """{"a":1}""")["params"]
        assertEquals(
            "4DC723619A991588865191FD2F319BAD0918BC9C604E1E84A5C3578922E3A7E8810405B5500AF5BEABA2DEAB687471586CE47DE62C9D523E260A0250C7F3AC2802B572BD7B95623F10A1D55EF99B9A8C",
            params,
        )
    }

    @Test
    fun eapiDecryptReversesEapi() {
        val hex = NeteaseCrypto.eapi("/api/test", """{"a":1}""").getValue("params")
        assertEquals(
            "/api/test-36cd479b6b5-{\"a\":1}-36cd479b6b5-435f786c66f763a5cead90d96636d9d3",
            NeteaseCrypto.eapiDecrypt(hex),
        )
    }

    @Test
    fun weapiRoundTrips() {
        val json = """{"s":"hello","limit":5}"""
        val out = NeteaseCrypto.weapi(json, secretKey = "0123456789abcdef")
        val once = cbcDecrypt(out.getValue("params"), "0123456789abcdef")
        assertEquals(json, cbcDecrypt(once, "0CoJUm6Qyw8W8jud"))
    }

    @Test
    fun encSecKeyIsRsaOfReversedKey() {
        assertEquals(
            "35701388baf89fed412e11269b9c76625d095ecaf17f03fa018abe19ea2d38b949debf242ee39a71ca1f6cda71b1b86a45aa909ee27f7e78e267d34e732f0de948206c3340a788d0003372183e2f753c1f78b66ac23d134ac1fc9b993156520ea826b8aa89a962d4491b4b8d7e08738e1da9b07aa39bf4a7ef0b1c210728cd52",
            NeteaseCrypto.weapi("{}", secretKey = "0123456789abcdef")["encSecKey"],
        )
    }

    @Test
    fun randomKeyIsSixteenAlphanumerics() {
        val key = NeteaseCrypto.randomKey()
        assertEquals(16, key.length)
        assert(key.all { it.isLetterOrDigit() }) { key }
    }

    private fun cbcDecrypt(base64: String, key: String): String =
        Cipher.getInstance("AES/CBC/PKCS5Padding").run {
            init(Cipher.DECRYPT_MODE, SecretKeySpec(key.toByteArray(), "AES"), IvParameterSpec("0102030405060708".toByteArray()))
            String(doFinal(Base64.getDecoder().decode(base64)))
        }
}
