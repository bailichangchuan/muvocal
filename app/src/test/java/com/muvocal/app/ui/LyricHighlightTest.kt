package com.muvocal.app.ui

import androidx.compose.ui.graphics.Color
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
}
