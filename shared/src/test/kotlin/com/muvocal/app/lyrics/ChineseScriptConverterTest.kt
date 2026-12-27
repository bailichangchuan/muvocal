package com.muvocal.app.lyrics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class ChineseScriptConverterTest {

    @Test
    fun simplifiedToTraditional_handlesPhrasesAndSingleChars() {
        assertEquals(
            "頭髮長了，出門發現皇后在麵條店",
            ChineseScriptConverter.convert("头发长了，出门发现皇后在面条店", ChineseScriptConverter.MODE_TRADITIONAL),
        )
        assertEquals(
            "只有夢裡看得見",
            ChineseScriptConverter.convert("只有梦里看得见", ChineseScriptConverter.MODE_TRADITIONAL),
        )
        assertEquals(
            "一隻貓",
            ChineseScriptConverter.convert("一只猫", ChineseScriptConverter.MODE_TRADITIONAL),
        )
        assertEquals(
            "以後再見",
            ChineseScriptConverter.convert("以后再见", ChineseScriptConverter.MODE_TRADITIONAL),
        )
    }

    @Test
    fun traditionalToSimplified_restoresPhrasesWithoutOverSimplifying() {
        assertEquals(
            "头发长了，发现梦里的世界，皇后",
            ChineseScriptConverter.convert("頭髮長了，發現夢裡的世界，皇后", ChineseScriptConverter.MODE_SIMPLIFIED),
        )
        assertEquals(
            "沉默与于文文在沈阳",
            ChineseScriptConverter.convert("沈默與於文文在瀋陽", ChineseScriptConverter.MODE_SIMPLIFIED),
        )
    }

    @Test
    fun convertDoc_convertsAcrossWordBoundariesKeepingTimings() {
        val line = LyricLine(
            startMs = 1000L,
            endMs = 2500L,
            text = "头发皇后",
            words = listOf(
                LyricWord(1000L, 300L, "头"),
                LyricWord(1300L, 300L, "发"),
                LyricWord(1600L, 450L, "皇"),
                LyricWord(2050L, 450L, "后"),
            ),
            translation = "头发",
        )
        val doc = LyricDoc(lines = listOf(line), title = "标题", artist = "歌手")
        val converted = ChineseScriptConverter.convertDoc(doc, ChineseScriptConverter.MODE_TRADITIONAL)

        assertEquals(1, converted.lines.size)
        val cl = converted.lines[0]
        assertEquals("頭髮皇后", cl.text)
        assertEquals("頭髮", cl.translation)
        assertEquals(listOf("頭", "髮", "皇", "后"), cl.words.map { it.text })
        assertEquals("頭髮皇后", cl.words.joinToString("") { it.text })
        assertEquals(listOf(1000L, 1300L, 1600L, 2050L), cl.words.map { it.startMs })
        assertEquals(listOf(300L, 300L, 450L, 450L), cl.words.map { it.durationMs })
        assertEquals(1000L, cl.startMs)
        assertEquals(2500L, cl.endMs)
        assertEquals("标题", converted.title)
        assertEquals("歌手", converted.artist)
    }

    @Test
    fun originalMode_returnsDocUnchanged() {
        val doc = LyricDoc(lines = listOf(LyricLine(0L, 1000L, "头发")))
        assertSame(doc, ChineseScriptConverter.convertDoc(doc, ChineseScriptConverter.MODE_ORIGINAL))
        assertEquals("头发", ChineseScriptConverter.convert("头发", "unknown"))
    }
}
