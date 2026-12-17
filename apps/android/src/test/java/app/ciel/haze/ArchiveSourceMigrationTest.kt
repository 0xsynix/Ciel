package app.ciel.haze

import app.ciel.haze.data.sources.SourceConfig
import app.ciel.haze.data.sources.SourceKind
import app.ciel.haze.data.sources.SourceRegistry
import org.junit.Assert.assertEquals
import org.junit.Test

class ArchiveSourceMigrationTest {
    @Test fun migratesOnlyTheArchiveHostAndPreservesProtocol() {
        val oldHost = "archives" + ".ciel.party"
        val urls = listOf("http://$oldHost/path", "https://$oldHost", "https://$oldHost.example")
        val configs = urls.map { SourceConfig(kind = SourceKind.ADDON, baseUrl = it) }
        assertEquals(
            listOf("http://archive.ciel.party/path", "https://archive.ciel.party", urls.last()),
            SourceRegistry.sourcesForInit(configs, false).map { it.baseUrl }.take(configs.size),
        )
    }
}
