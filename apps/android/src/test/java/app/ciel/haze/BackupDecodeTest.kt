package app.ciel.haze

import app.ciel.haze.data.stats.Backup
import java.io.ByteArrayOutputStream
import java.util.zip.GZIPOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class BackupDecodeTest {
    @Test fun acceptsCompatibleDesktopTagsAndReplayAlias() {
        val json = """{"app":"Daze","version":1,"replay":[{"month":"2025-01"}]}"""
        val backup = Backup.decodeBackup(json.byteInputStream())
        assertEquals("2025-01", backup.listening.single().month)
    }

    @Test fun readsGzipAndRejectsUnrelatedOrFutureFiles() {
        val bytes = ByteArrayOutputStream().also { out ->
            GZIPOutputStream(out).use { it.write("""{"app":"ciel","version":1,"listening":[]}""".toByteArray()) }
        }.toByteArray()
        assertEquals(1, Backup.decodeBackup(bytes.inputStream()).version)
        assertThrows(IllegalArgumentException::class.java) {
            Backup.decodeBackup("""{"app":"other","listening":[]}""".byteInputStream())
        }
        assertThrows(IllegalArgumentException::class.java) {
            Backup.decodeBackup("""{"app":"ciel","version":2,"listening":[]}""".byteInputStream())
        }
        assertThrows(IllegalArgumentException::class.java) {
            Backup.decodeBackup("""{"app":"ciel"}""".byteInputStream())
        }
    }
}
