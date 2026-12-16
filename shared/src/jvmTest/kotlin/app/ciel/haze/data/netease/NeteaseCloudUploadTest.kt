package app.ciel.haze.data.netease

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class NeteaseCloudUploadTest {

    private class Api(needUpload: Boolean) : NeteaseTransport {
        val urls = mutableListOf<String>()
        // One body answers every step: check, token alloc, info and publish.
        val body = """{"code":200,"needUpload":$needUpload,"songId":"55","result":{"resourceId":"r1","objectKey":"ok","token":"t"}}"""
        override fun post(url: String, form: Map<String, String>, cookie: String): NeteaseResponse {
            urls += url
            return NeteaseResponse(body, emptyList())
        }
    }

    private class Nos(val hosts: List<String>) : NeteaseNos {
        val puts = mutableListOf<Triple<String, String, String>>()
        override fun uploadHosts(bucket: String) = hosts
        override fun put(url: String, token: String, md5: String, size: Long, open: () -> java.io.InputStream) {
            puts += Triple(url, token, md5)
        }
    }

    private fun upload(api: Api, nos: Nos) =
        NeteaseClient(api, cookie = { "MUSIC_U=x" }, onCookies = {})
            .cloudUpload("my song.mp3", 3, { "abc".byteInputStream() }, "Song", "Artist", "Album", nos)

    @Test
    fun sendsTheFileToNeteaseStorageAndPublishesIt() {
        val api = Api(needUpload = true)
        val nos = Nos(listOf("http://evil.example.com", "https://nosup-hz1.127.net"))
        assertEquals(55L, upload(api, nos))
        val (url, token, md5) = nos.puts.single()
        assertEquals("https://nosup-hz1.127.net/jd-musicrep-privatecloud-audio-public/ok?offset=0&complete=true&version=1.0", url)
        assertEquals("t", token)
        assertEquals("900150983cd24fb0d6963f7d28e17f72", md5)
        assertTrue(api.urls.first().endsWith("/cloud/upload/check"))
        assertTrue(api.urls.last().endsWith("/cloud/pub/v2"))
    }

    @Test
    fun aFileNeteaseAlreadyHasIsOnlyLinked() {
        val nos = Nos(listOf("https://nosup-hz1.127.net"))
        assertEquals(55L, upload(Api(needUpload = false), nos))
        assertEquals(0, nos.puts.size)
    }

    @Test
    fun noNeteaseHostMeansNothingIsSent() {
        val nos = Nos(listOf("https://evil.example.com", "https://127.net.evil.example.com"))
        assertFailsWith<NeteaseError.Unexpected> { upload(Api(needUpload = true), nos) }
        assertEquals(0, nos.puts.size)
    }
}
