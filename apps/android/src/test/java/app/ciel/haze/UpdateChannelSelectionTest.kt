package app.ciel.haze

import app.ciel.haze.data.AppUpdateChecker
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class UpdateChannelSelectionTest {
    private fun release(
        file: String,
        code: Int? = null,
        channel: String = "stable",
        version: String = "2.0.1",
        run: Int = 1,
        prerelease: Boolean = channel == "nightly",
        body: String? = null,
        draft: Boolean = false,
    ) = buildJsonObject {
        put("draft", draft)
        put("prerelease", prerelease)
        put("body", body ?: code?.let { """<!-- ciel-release {"code":$it,"channel":"$channel","version":"$version","run":$run} -->""" }.orEmpty())
        put("html_url", "https://example.test/release")
        put("assets", buildJsonArray {
            add(buildJsonObject {
                put("name", file)
                put("state", "uploaded")
                put("browser_download_url", "https://example.test/$file")
            })
        })
    }

    private fun select(
        releases: JsonArray,
        nightly: Boolean,
        code: Int = 1,
        version: String = "2.0.0",
        prefix: String = "Ciel-",
    ) = AppUpdateChecker.findUpdate(releases, listOf("arm64-v8a"), prefix, nightly, code, version)

    @Test fun `stable defaults exclude nightly and model releases`() {
        val releases = JsonArray(listOf(
            release("Ciel-v2.0.1-nightly.1.apk", 2, "nightly"),
            release("aimodels.zip", prerelease = true),
            release("Ciel-v2.0.1.apk", 3, run = 0),
        ))
        assertEquals(3, select(releases, false)?.code)
        assertEquals(3, select(releases, true)?.code)
        assertNull(select(JsonArray(releases.take(2)), false))
    }

    @Test fun `code orders nightly and stable regardless of display version`() {
        val releases = JsonArray(listOf(
            release("Ciel-v2.0.1-nightly.4.apk", 4, "nightly", run = 4),
            release("Ciel-v2.0.1.apk", 3, run = 0),
            release("Ciel-v2.0.1-nightly.2.apk", 2, "nightly", run = 2),
        ))
        assertEquals(4, select(releases, true, 3, "2.0.1")?.code)
        assertNull(select(releases, false, 3, "2.0.1"))
        assertNull(select(releases, true, 4, "2.0.1-nightly.4"))
    }

    @Test fun `legacy stable uses its APK version and rejects other prereleases`() {
        val releases = JsonArray(listOf(
            release("Ciel-v1.10.0.apk"),
            release("Ciel-v1.9.0.apk"),
            release("Ciel-v9.9.9.apk", prerelease = true),
            release("Ciel-v8.0.0.apk", body = "<!-- ciel-release invalid -->"),
        ))
        assertEquals("1.10.0", select(releases, false, 1, "1.8.0")?.version)
        assertNull(select(releases, true, 1, "2.0.0"))
    }

    @Test fun `TV requires its own matching asset and ignores drafts or mismatched metadata`() {
        val releases = JsonArray(listOf(
            release("Ciel-v2.0.1.apk", 5),
            release("CielTV-v2.0.1.apk", 3, run = 0),
            release("CielTV-v2.0.2.apk", 9, version = "2.0.3"),
            release("CielTV-v2.0.1.apk", 8, draft = true),
        ))
        assertEquals(3, select(releases, true, prefix = "CielTV-")?.code)
    }

    @Test fun `nightly is never inferred from an unmarked prerelease`() {
        val releases = JsonArray(listOf(release("Ciel-v2.0.1-nightly.1.apk", prerelease = true)))
        assertNull(select(releases, true))
    }
}
