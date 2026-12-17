package app.ciel.haze.data.canvas

enum class CanvasProvider(val label: String) {
    COMMUNITY("Ciel Community"),
    APPLE("Apple Music"),
    TIDAL("Tidal"),
    SPOTIFY("Spotify"),
    ;

    companion object {
        val DEFAULT = listOf(COMMUNITY, APPLE, TIDAL, SPOTIFY)

        fun parse(stored: String?): List<CanvasProvider> {
            val saved = stored.orEmpty().split(",").mapNotNull { n -> entries.firstOrNull { it.name == n } }.distinct()
            return saved + DEFAULT.filter { it !in saved }
        }
    }
}
