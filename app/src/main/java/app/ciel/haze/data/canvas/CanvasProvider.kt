package app.ciel.haze.data.canvas

/** Where moving covers come from, in the order Settings → Appearance asks them; dragged by the listener. */
enum class CanvasProvider(val label: String) {
    COMMUNITY("Ciel Community"),
    APPLE("Apple Music"),
    TIDAL("Tidal"),
    SPOTIFY("Spotify"),
    ;

    companion object {
        /** Community clips first: they were made for Ciel by its listeners. */
        val DEFAULT = listOf(COMMUNITY, APPLE, TIDAL, SPOTIFY)

        /** A stored order, with unknown names dropped and providers added since appended. */
        fun parse(stored: String?): List<CanvasProvider> {
            val saved = stored.orEmpty().split(",").mapNotNull { n -> entries.firstOrNull { it.name == n } }.distinct()
            return saved + DEFAULT.filter { it !in saved }
        }
    }
}
