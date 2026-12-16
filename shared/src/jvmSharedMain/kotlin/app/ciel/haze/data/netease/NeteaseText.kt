package app.ciel.haze.data.netease

/**
 * NetEase sends chart names and update times in Chinese only, and its chart
 * covers carry the Chinese name as part of the picture. Outside a Chinese UI
 * the names and times are translated from the table below, the cover is
 * dropped (the app draws a plain tile with the translated name instead), and
 * any chart the table can't translate is left out rather than shown in Chinese.
 */
object NeteaseText {

    /** [chart] as a non-Chinese UI should show it, or null to leave it out. */
    fun localize(chart: NeteaseChart, chineseUi: Boolean): NeteaseChart? {
        if (chineseUi) return chart
        val name = chartName(chart.name) ?: return null
        return chart.copy(name = name, coverUrl = null, updateFrequency = chart.updateFrequency?.let(::frequency))
    }

    /** An English name for a NetEase chart, or null when it can't be translated. */
    fun chartName(name: String): String? {
        val trimmed = name.trim()
        if (!hasCjk(trimmed)) return trimmed
        CHARTS[trimmed]?.let { return it }
        // "云音乐…榜" is NetEase's own prefix for its genre charts.
        val core = trimmed.removePrefix("云音乐").removeSuffix("排行榜").removeSuffix("榜").trim()
        WORDS[core]?.let { return "$it chart" }
        return null
    }

    /** An English update time: "Updated every Thursday", "Just updated", and so on. */
    fun frequency(text: String): String? {
        val t = text.trim()
        if (!hasCjk(t)) return t
        when (t) {
            "刚刚更新" -> return "Just updated"
            "每天更新", "每日更新" -> return "Updated daily"
            "每周更新" -> return "Updated weekly"
            "每月更新" -> return "Updated monthly"
            "实时更新" -> return "Updated live"
        }
        Regex("每周([一二三四五六日天])更新").matchEntire(t)?.let { m ->
            return "Updated every " + DAYS.getValue(m.groupValues[1])
        }
        return null
    }

    private fun hasCjk(s: String) = s.any { Character.UnicodeScript.of(it.code) == Character.UnicodeScript.HAN }

    private val DAYS = mapOf(
        "一" to "Monday", "二" to "Tuesday", "三" to "Wednesday", "四" to "Thursday",
        "五" to "Friday", "六" to "Saturday", "日" to "Sunday", "天" to "Sunday",
    )

    /** NetEase's official charts, by their exact Chinese names. */
    private val CHARTS = mapOf(
        "飙升榜" to "Rising",
        "新歌榜" to "New songs",
        "原创榜" to "Originals",
        "热歌榜" to "Top songs",
        "黑胶VIP爱听榜" to "VIP favourites",
        "黑胶VIP新歌榜" to "VIP new songs",
        "黑胶VIP热歌榜" to "VIP top songs",
        "实时热度榜" to "Trending now",
        "美国Billboard榜" to "Billboard (US)",
        "UK排行榜周榜" to "UK weekly chart",
        "Beatport全球电子舞曲榜" to "Beatport electronic",
        "日本Oricon榜" to "Oricon (Japan)",
        "KTV唛榜" to "Karaoke chart",
        "法国 NRJ Vos Hits 周榜" to "NRJ Vos Hits (France)",
        "抖音排行榜" to "Douyin chart",
        "听歌识曲榜" to "Most recognised songs",
        "中文慢摇DJ榜" to "Chinese slow DJ chart",
        "蛋仔派对听歌榜" to "Eggy Party chart",
    )

    /** What's left of a "云音乐…榜" name once its prefix and suffix are off. */
    private val WORDS = mapOf(
        "说唱" to "Rap",
        "古典" to "Classical",
        "电音" to "Electronic",
        "ACG" to "Anime & games",
        "ACG动画" to "Anime",
        "ACG游戏" to "Game music",
        "ACG VOCALOID" to "VOCALOID",
        "VOCALOID" to "VOCALOID",
        "韩语" to "Korean",
        "日语" to "Japanese",
        "俄语" to "Russian",
        "越南语" to "Vietnamese",
        "泰语" to "Thai",
        "国电" to "Chinese electronic",
        "欧美热歌" to "Western top songs",
        "欧美新歌" to "Western new songs",
        "摇滚" to "Rock",
        "民谣" to "Folk",
        "国风" to "Chinese traditional style",
        "网络歌曲" to "Online hits",
        "中文DJ" to "Chinese DJ",
        "潜力爆款" to "Breakout",
        "BEAT" to "Beat",
        "喊麦" to "Hanmai",
        "特色" to "Featured",
        "爵士" to "Jazz",
        "流行" to "Pop",
        "粤语" to "Cantonese",
        "华语" to "Mandarin",
    )
}
