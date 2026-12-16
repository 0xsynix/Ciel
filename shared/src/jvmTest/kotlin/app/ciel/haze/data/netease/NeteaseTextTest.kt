package app.ciel.haze.data.netease

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class NeteaseTextTest {
    private fun chart(name: String, freq: String?) = NeteaseChart(1, name, "https://p1.music.126.net/x.jpg", freq)

    @Test fun officialChartIsTranslatedAndLosesItsChineseCover() {
        val out = NeteaseText.localize(chart("飙升榜", "刚刚更新"), chineseUi = false)!!
        assertEquals("Rising", out.name)
        assertEquals("Just updated", out.updateFrequency)
        assertNull(out.coverUrl)
    }

    @Test fun genreChartAndWeekday() {
        val out = NeteaseText.localize(chart("云音乐说唱榜", "每周四更新"), chineseUi = false)!!
        assertEquals("Rap chart", out.name)
        assertEquals("Updated every Thursday", out.updateFrequency)
    }

    @Test fun untranslatableChartIsLeftOut() {
        assertNull(NeteaseText.localize(chart("某某神秘榜", null), chineseUi = false))
    }

    @Test fun chineseUiKeepsEverything() {
        val c = chart("飙升榜", "刚刚更新")
        assertEquals(c, NeteaseText.localize(c, chineseUi = true))
    }
}
