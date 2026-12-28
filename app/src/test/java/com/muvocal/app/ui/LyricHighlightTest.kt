package com.muvocal.app.ui

import androidx.compose.ui.graphics.Color
import com.muvocal.app.lyrics.LyricWord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricHighlightTest {

    @Test
    fun resolveDarkTheme_handlesSystemLightDark() {
        assertEquals(true, resolveDarkTheme("system", true))
        assertEquals(false, resolveDarkTheme("system", false))
        assertEquals(true, resolveDarkTheme("dark", false))
        assertEquals(false, resolveDarkTheme("light", true))
        assertEquals(true, resolveDarkTheme("unknown", true))
    }

    @Test
    fun karaokeBlendFraction_smoothlyTransitionsWithoutHardCut() {
        val start = 1_000f
        val feather = 300f
        assertEquals(0f, karaokeCharBlendFraction(start, feather, 900), 0.0001f)
        assertEquals(1f, karaokeCharBlendFraction(start, feather, 1_300), 0.0001f)
        val mid = karaokeCharBlendFraction(start, feather, 1_150)
        assertTrue("mid=$mid", mid in 0.45f..0.55f)
        val values = (0..12).map { karaokeCharBlendFraction(start, feather, 980L + it * 25L) }
        for (i in 1 until values.size) {
            assertTrue(values[i] >= values[i - 1])
        }
    }

    @Test
    fun karaokeCharColor_lerpsBetweenPendingAndSung() {
        val pending = Color(0xFF666666)
        val sung = Color(0xFF3482FF)
        val start = 2_000f
        val feather = 200f
        assertEquals(pending, karaokeCharColor(start, feather, 1_900, sung, pending))
        assertEquals(sung, karaokeCharColor(start, feather, 2_300, sung, pending))
        val mid = karaokeCharColor(start, feather, 2_100, sung, pending)
        assertNotEquals(pending, mid)
        assertNotEquals(sung, mid)
    }

    @Test
    fun lineProgressAnnotatedString_worksForPlainLrcWithoutWords() {
        val text = buildLineProgressAnnotatedString(
            lineText = "渐变的歌词颜色",
            lineStartMs = 0L,
            lineEndMs = 4_000L,
            words = emptyList(),
            positionMs = 2_000L,
            sungColor = Color(0xFF3482FF),
            pendingColor = Color(0x66FFFFFF),
        )
        assertEquals("渐变的歌词颜色", text.text)
        assertTrue(text.spanStyles.size >= 2)
    }

    @Test
    fun lineProgressAnnotatedString_keepsFullLineTextWhenWordTextMissesSpaces() {
        val fullLine = "Hello world, 完整歌词不能丢"
        val words = listOf(
            com.muvocal.app.lyrics.LyricWord(startMs = 1000L, durationMs = 300L, text = "Hello"),
            com.muvocal.app.lyrics.LyricWord(startMs = 1300L, durationMs = 300L, text = "world,"),
        )
        val result = buildLineProgressAnnotatedString(
            lineText = fullLine,
            lineStartMs = 1000L,
            lineEndMs = 4000L,
            words = words,
            positionMs = 1800L,
            sungColor = Color(0xFFFFFFFF),
            pendingColor = Color(0x66FFFFFF),
        )
        assertEquals(fullLine, result.text)
    }

    @Test
    fun selectDominantAccentHsv_picksVibrantColorAndIgnoresGray() {
        val pixels = mutableListOf<FloatArray>()
        repeat(500) { pixels.add(floatArrayOf(355f, 0.85f, 0.9f)) } // 偏红
        repeat(150) { pixels.add(floatArrayOf(10f, 0.80f, 0.88f)) } // 邻近橙红
        repeat(400) { pixels.add(floatArrayOf(0f, 0.03f, 0.95f)) } // 白色忽略
        repeat(300) { pixels.add(floatArrayOf(0f, 0.02f, 0.2f)) } // 黑色忽略
        val result = selectDominantAccentHsv(pixels)
        assertNotNull(result)
        val hsv = result!!
        assertTrue("hue=${hsv[0]}", hsv[0] < 20f || hsv[0] > 340f)
        assertTrue(hsv[1] >= 0.42f)
        assertTrue(hsv[2] in 0.58f..0.86f)
    }

    @Test
    fun selectDominantAccentHsv_returnsNullForMonochromeCover() {
        val grayPixels = List(200) { floatArrayOf(0f, 0.02f, 0.5f) }
        assertNull(selectDominantAccentHsv(grayPixels))
    }

    @Test
    fun themePresetsAndHighlightStyles_areWellDefined() {
        assertEquals(LyricHighlightStyles.PILL, LyricHighlightStyles.next(LyricHighlightStyles.GRADIENT))
        assertEquals(LyricHighlightStyles.GLOW, LyricHighlightStyles.next(LyricHighlightStyles.PILL))
        assertEquals(LyricHighlightStyles.GRADIENT, LyricHighlightStyles.next(LyricHighlightStyles.GLOW))
        assertNotNull(accentPresetColor("purple"))
        assertNull(accentPresetColor("cover"))
        val hsv = colorToHsv(hsvToColor(215f, 0.8f, 0.9f))
        assertEquals(215f, hsv[0], 2.0f)
        assertEquals(0.8f, hsv[1], 0.03f)
    }

    @Test
    fun ktvCharFillFraction_staysWithinUnitIntervalAndProgresses() {
        assertEquals(0f, ktvCharFillFraction(1000f, 200f, 900L), 0.0001f)
        assertEquals(0f, ktvCharFillFraction(1000f, 200f, 1000L), 0.0001f)
        assertEquals(1f, ktvCharFillFraction(1000f, 200f, 1200L), 0.0001f)
        assertEquals(1f, ktvCharFillFraction(1000f, 200f, 5000L), 0.0001f)
        val mid = ktvCharFillFraction(1000f, 200f, 1100L)
        assertEquals(0.5f, mid, 0.0001f)
    }

    @Test
    fun buildKtvWipeAnnotatedString_preservesFullTextAndSwitchesColors() {
        val sung = Color(0xFFFFD54F)
        val pending = Color.White
        val words = listOf(
            LyricWord(text = "Hello ", startMs = 1000L, durationMs = 600L),
            LyricWord(text = "world", startMs = 1600L, durationMs = 600L),
        )
        val lineText = "Hello world"
        val before = buildKtvWipeAnnotatedString(lineText, 1000L, 3000L, words, 500L, sung, pending)
        assertEquals(lineText, before.text)
        assertEquals(pending, before.spanStyles.first().item.color)

        val after = buildKtvWipeAnnotatedString(lineText, 1000L, 3000L, words, 5000L, sung, pending)
        assertEquals(lineText, after.text)
        after.spanStyles.forEach { span -> assertEquals(sung, span.item.color) }

        // 词段与整行文本不一致时也必须输出完整行文本（含空格）
        val mismatched = buildKtvWipeAnnotatedString(
            lineText = "Hello  world",
            lineStartMs = 1000L,
            lineEndMs = 3000L,
            words = words,
            positionMs = 1500L,
            sungColor = sung,
            pendingColor = pending,
        )
        assertEquals("Hello  world", mismatched.text)
    }

    @Test
    fun ktvSlotIndices_keepsCurrentLineAndPreviewsNextInOppositeSlot() {
        // 左槽播放第0句 → 进入右侧播放第1句：右槽保持1不变，左槽换成1的下一句2
        assertEquals(Pair(0, 1), ktvSlotIndices(0, 10))
        assertEquals(Pair(2, 1), ktvSlotIndices(1, 10))
        // 进入左侧播放第2句：左槽保持2不变，右槽换成2的下一句3
        assertEquals(Pair(2, 3), ktvSlotIndices(2, 10))
        assertEquals(Pair(4, 3), ktvSlotIndices(3, 10))
        assertEquals(Pair(0, 1), ktvSlotIndices(-1, 10))
        // 最后一句时下一槽留空，当前句仍在当前槽位继续显示
        assertEquals(Pair(8, -1), ktvSlotIndices(8, 9))
        assertEquals(Pair(8, -1), ktvSlotIndices(99, 9))
        assertEquals(Pair(-1, 7), ktvSlotIndices(7, 8))
        assertEquals(Pair(-1, -1), ktvSlotIndices(0, 0))
    }
}
