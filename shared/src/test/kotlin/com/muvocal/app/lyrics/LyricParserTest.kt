package com.muvocal.app.lyrics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricParserTest {

    @Test
    fun lrc_parsesTimestampsAndTranslation() {
        val doc = LrcParser.parse(
            """
            [ti:测试歌曲]
            [ar:测试歌手]
            [00:01.00]第一行
            [00:03.50]第二行
            [00:03.50]Second line
            [00:06.000]第三行
            """.trimIndent(),
        )
        assertEquals("测试歌曲", doc.title)
        assertEquals("测试歌手", doc.artist)
        assertEquals(3, doc.lines.size)
        assertEquals(1000L, doc.lines[0].startMs)
        assertEquals("第一行", doc.lines[0].text)
        assertEquals(3500L, doc.lines[1].startMs)
        assertEquals("Second line", doc.lines[1].translation)
        assertEquals(6000L, doc.lines[2].startMs)
        assertEquals("第二行", doc.lineAt(4000)?.text)
    }

    @Test
    fun krc_parsesWordsAndLineTiming() {
        val doc = KrcParser.parse(
            """
            [ti:KRC 测试]
            [ar:歌手]
            [1000,2000]<0,500,0>你<500,500,0>好<1000,1000,0>世界
            [4000,1500]<0,1500,0>下一行
            """.trimIndent(),
        )
        assertEquals("KRC 测试", doc.title)
        assertEquals(2, doc.lines.size)
        val first = doc.lines[0]
        assertEquals(1000L, first.startMs)
        assertEquals(3000L, first.endMs)
        assertEquals("你好世界", first.text)
        assertEquals(3, first.words.size)
        assertEquals(1500L, first.words[1].startMs)
        assertEquals(500L, first.words[1].durationMs)
        assertEquals(4000L, doc.lines[1].startMs)
        assertEquals("下一行", doc.lines[1].text)
    }

    @Test
    fun krc_mergesSameTimestampLineAsTranslation() {
        val doc = KrcParser.parse(
            """
            [1000,2000]<0,500,0>Hello<500,500,0> world
            [1000,2000]你好世界
            [4000,1500]Next line
            [4000,1500]下一行
            """.trimIndent(),
        )
        assertEquals(2, doc.lines.size)
        assertEquals("Hello world", doc.lines[0].text)
        assertEquals("你好世界", doc.lines[0].translation)
        assertEquals("Next line", doc.lines[1].text)
        assertEquals("下一行", doc.lines[1].translation)
    }

    @Test
    fun lineIndex_handlesBeforeFirstAndMiddle() {
        val doc = LyricDoc(
            lines = listOf(
                LyricLine(1000, 2000, "a"),
                LyricLine(3000, 5000, "b"),
            ),
        )
        assertEquals(-1, doc.lineIndexAt(500))
        assertEquals(0, doc.lineIndexAt(1500))
        assertEquals(1, doc.lineIndexAt(3500))
        assertEquals("b", doc.currentLineText(3500))
        assertNotNull(doc.lineAt(3500))
        assertTrue(doc.lines.isNotEmpty())
    }
}
