package com.muvocal.app.lyrics

import org.junit.Assert.assertEquals
import org.junit.Test

class SubtitleParserTest {
    @Test
    fun srtParsesMultipleBlocks() {
        val text = """
            1
            00:00:01,000 --> 00:00:03,500
            第一句歌词

            2
            00:00:04.000 --> 00:00:06.000
            第二句
        """.trimIndent()
        val doc = SrtParser.parse(text)
        assertEquals(2, doc.lines.size)
        assertEquals(1000L, doc.lines[0].startMs)
        assertEquals(3500L, doc.lines[0].endMs)
        assertEquals("第二句", doc.lines[1].text)
    }

    @Test
    fun assParsesDialogueAndStripsTags() {
        val text = """
            [Events]
            Dialogue: 0,0:00:01.50,0:00:03.00,Default,,0,0,0,,{\an8}你好\N世界
        """.trimIndent()
        val doc = AssParser.parse(text)
        assertEquals(1, doc.lines.size)
        assertEquals(1500L, doc.lines[0].startMs)
        assertEquals(3000L, doc.lines[0].endMs)
        assertEquals("你好 世界", doc.lines[0].text)
    }
}
