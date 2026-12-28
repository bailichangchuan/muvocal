package com.muvocal.app.lyrics

import com.muvocal.app.data.parseSidecarLyricText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExtendedLyricParserTest {

    @Test
    fun yrc_parsesWordTimingsMetaAndTranslation() {
        val doc = YrcParser.parse(
            """
            [ti:测试标题]
            [ar:测试歌手]
            [1000,2000](0,400,0)你(400,600,0)好(1000,1000,0)世界
            [1000,2000](0,2000,0)HelloWorld
            [4000,1000](0,500,0)下(500,500,0)行
            """.trimIndent(),
        )
        assertEquals("测试标题", doc.title)
        assertEquals("测试歌手", doc.artist)
        assertEquals(2, doc.lines.size)

        val first = doc.lines[0]
        assertEquals(1000L, first.startMs)
        assertEquals(3000L, first.endMs)
        assertEquals("你好世界", first.text)
        assertEquals("HelloWorld", first.translation)
        assertEquals(3, first.words.size)
        assertEquals(1000L, first.words[0].startMs)
        assertEquals(400L, first.words[0].durationMs)
        assertEquals(1400L, first.words[1].startMs)
        assertEquals(600L, first.words[1].durationMs)
        assertEquals("好", first.words[1].text)
        assertEquals(2000L, first.words[2].startMs)
        assertEquals(1000L, first.words[2].durationMs)
        assertEquals(4000L, doc.lines[1].startMs)
    }

    @Test
    fun yrc_keepsParenthesesInsideWordAndSupportsLrcHeaderVariant() {
        val doc = YrcParser.parse(
            """
            [0,1500](0,700,0)Hello (world)(700,800,0) end
            [00:02.50](0,500,0)春(500,500,0)眠
            """.trimIndent(),
        )
        assertEquals(2, doc.lines.size)
        assertEquals("Hello (world) end", doc.lines[0].text)
        assertEquals(2, doc.lines[0].words.size)
        assertEquals("Hello (world)", doc.lines[0].words[0].text)
        assertEquals(700L, doc.lines[0].words[1].startMs)

        val second = doc.lines[1]
        assertEquals(2500L, second.startMs)
        assertEquals("春眠", second.text)
        assertEquals(3000L, second.words[1].startMs)
    }

    @Test
    fun wordTaggedLyrics_preserveStandaloneSpacesBetweenEnglishWords() {
        val yrc = YrcParser.parse("[0,2000](0,400,0)Hello(400,200,0) (600,400,0)world")
        assertEquals("Hello world", yrc.lines[0].text)

        val lrc = LrcParser.parse("[00:01.00]<00:01.00>Hello<00:01.40> <00:01.60>world")
        assertEquals("Hello world", lrc.lines[0].text)
    }

    @Test
    fun enhancedLrcA2_parsesWordTagsOffsetAndTranslationWithoutRegression() {
        val doc = LrcParser.parse(
            """
            [offset:100]
            [00:01.00]<00:01.00>春<00:01.50>眠<00:02.00>不<00:02.50>觉<00:03.00>晓
            [00:05.00]普通下一行
            [00:01.00]春眠不觉晓（译）
            """.trimIndent(),
        )
        assertEquals(2, doc.lines.size)
        val first = doc.lines[0]
        assertEquals(900L, first.startMs)
        assertEquals("春眠不觉晓", first.text)
        assertEquals("春眠不觉晓（译）", first.translation)
        assertEquals(5, first.words.size)
        assertEquals(900L, first.words[0].startMs)
        assertEquals(1400L, first.words[1].startMs)
        assertEquals(500L, first.words[1].durationMs)
        assertEquals(2900L, first.words[4].startMs)
        assertEquals(2000L, first.words[4].durationMs)
        assertTrue(doc.lines[1].words.isEmpty())

        val withPrefix = LrcParser.parse("[00:02.00]前<00:02.50>后")
        assertEquals("前后", withPrefix.lines[0].text)
        assertEquals(2, withPrefix.lines[0].words.size)
        assertEquals(2000L, withPrefix.lines[0].words[0].startMs)
        assertEquals(500L, withPrefix.lines[0].words[0].durationMs)
        assertEquals(2500L, withPrefix.lines[0].words[1].startMs)
    }

    @Test
    fun ttml_parsesRelativeSpansInlineTranslationAndMetadata() {
        val xml = """
            <tt xmlns="http://www.w3.org/ns/ttml" xmlns:ttm="http://www.w3.org/ns/ttml#metadata">
              <head><metadata><title>春晓</title></metadata></head>
              <body>
                <div>
                  <p begin="00:10.00" end="00:12.50">
                    <span begin="0.00s" end="0.50s">你</span>
                    <span begin="0.50s" end="1.00s">好</span>
                    <span ttm:role="x-translation">Hello</span>
                  </p>
                </div>
              </body>
            </tt>
        """.trimIndent()
        val doc = TtmlParser.parse(xml)
        assertEquals("春晓", doc.title)
        assertEquals(1, doc.lines.size)
        val line = doc.lines[0]
        assertEquals(10000L, line.startMs)
        assertEquals(12500L, line.endMs)
        assertEquals("你好", line.text)
        assertEquals("Hello", line.translation)
        assertEquals(2, line.words.size)
        assertEquals(10000L, line.words[0].startMs)
        assertEquals(500L, line.words[0].durationMs)
        assertEquals(10500L, line.words[1].startMs)
        assertEquals(500L, line.words[1].durationMs)
    }

    @Test
    fun ttml_parsesAbsoluteSpansSkipsRubyAndBgAndMatchesSeparateTranslation() {
        val xml = """
            <tt xmlns="http://www.w3.org/ns/ttml" xmlns:ttm="http://www.w3.org/ns/ttml#metadata">
              <body>
                <div begin="10s">
                  <p begin="1s" dur="3s">
                    <span begin="11s" end="12s">漢<rt>かん</rt></span> <span begin="12s" end="13s">字</span>
                  </p>
                  <p begin="1s" ttm:role="x-translation">汉字翻译</p>
                  <p begin="4s" ttm:role="x-bg">背景人声</p>
                </div>
              </body>
            </tt>
        """.trimIndent()
        val doc = TtmlParser.parse(xml)
        assertEquals(1, doc.lines.size)
        val line = doc.lines[0]
        assertEquals(11000L, line.startMs)
        assertEquals("漢 字", line.text)
        assertEquals("汉字翻译", line.translation)
        assertEquals(2, line.words.size)
        assertEquals(11000L, line.words[0].startMs)
        assertEquals(1000L, line.words[0].durationMs)
        // span 之间的空格并入前一词，保证逐字高亮拼接后仍保留词间空格
        assertEquals("漢 ", line.words[0].text)
        assertEquals(12000L, line.words[1].startMs)
        assertEquals("字", line.words[1].text)

        val english = TtmlParser.parse(
            "<tt><body><p begin='0s' end='2s'><span begin='0s' end='1s'>Hello</span> <span begin='1s' end='2s'>world</span></p></body></tt>",
        )
        assertEquals("Hello world", english.lines[0].text)
        assertEquals("Hello world", english.lines[0].words.joinToString("") { it.text })
    }

    @Test
    fun ttml_parseTimeValueSupportsSpecFormatsAndRejectsGarbage() {
        assertEquals(3723290L, TtmlParser.parseTimeValue("01:02:03.29"))
        assertEquals(10500L, TtmlParser.parseTimeValue("00:10,50"))
        assertEquals(1500L, TtmlParser.parseTimeValue("1.5s"))
        assertEquals(250L, TtmlParser.parseTimeValue("250ms"))
        assertEquals(120000L, TtmlParser.parseTimeValue("2m"))
        assertEquals(1800000L, TtmlParser.parseTimeValue("0.5h"))
        assertEquals(12340L, TtmlParser.parseTimeValue("12.34"))
        assertNull(TtmlParser.parseTimeValue(null))
        assertNull(TtmlParser.parseTimeValue(""))
        assertNull(TtmlParser.parseTimeValue("abc"))
        assertTrue(TtmlParser.parse("<not-closed").lines.isEmpty())
    }

    @Test
    fun sidecar_routesNewFormatsAndFallsBackByContent() {
        val yrc = parseSidecarLyricText("yrc", "[100,900](0,300,0)你(300,600,0)好")
        assertNotNull(yrc)
        assertEquals(2, yrc!!.lines[0].words.size)

        val ttml = parseSidecarLyricText("ttml", "<tt><body><div><p begin='1s' end='2s'>你好</p></div></body></tt>")
        assertNotNull(ttml)
        assertEquals("你好", ttml!!.lines[0].text)

        // 扩展名写 .lrc 但内容实为 YRC 或 TTML 时按内容兜底
        val misnamedYrc = parseSidecarLyricText("lrc", "[100,900](0,300,0)你(300,600,0)好")
        assertNotNull(misnamedYrc)
        assertEquals(2, misnamedYrc!!.lines[0].words.size)

        val misnamedTtml = parseSidecarLyricText(
            "lrc",
            "<tt><body><div><p begin='1s' end='2s'>春眠</p></div></body></tt>",
        )
        assertNotNull(misnamedTtml)
        assertEquals("春眠", misnamedTtml!!.lines[0].text)

        assertNull(parseSidecarLyricText("txt", "plain"))
        assertNull(parseSidecarLyricText("lrc", "没有时间戳"))
    }
}
