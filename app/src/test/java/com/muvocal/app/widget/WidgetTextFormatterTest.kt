package com.muvocal.app.widget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetTextFormatterTest {

    @Test
    fun primaryLine_prefersLyricThenSongThenDefault() {
        assertEquals("春眠不觉晓", WidgetTextFormatter.primaryLine("  春眠不觉晓  ", "春晓"))
        assertEquals("春晓", WidgetTextFormatter.primaryLine("   ", "春晓"))
        assertEquals("春晓", WidgetTextFormatter.primaryLine(null, "春晓"))
        assertEquals(WidgetTextFormatter.DEFAULT_LINE, WidgetTextFormatter.primaryLine(null, null))
        assertEquals(WidgetTextFormatter.DEFAULT_LINE, WidgetTextFormatter.primaryLine("", "  "))
    }

    @Test
    fun subtitle_combinesNameAndArtistWithFallback() {
        assertEquals("春晓 · 孟浩然", WidgetTextFormatter.subtitle("春晓", "孟浩然"))
        assertEquals("春晓", WidgetTextFormatter.subtitle("春晓", ""))
        assertEquals(WidgetTextFormatter.DEFAULT_SUBTITLE, WidgetTextFormatter.subtitle("", "孟浩然"))
        assertEquals(WidgetTextFormatter.DEFAULT_SUBTITLE, WidgetTextFormatter.subtitle(null, null))
    }

    @Test
    fun truncate_limitsLongTextsWithEllipsis() {
        val longLyric = "长".repeat(300)
        val line = WidgetTextFormatter.primaryLine(longLyric, null)
        assertEquals(WidgetTextFormatter.MAX_PRIMARY_LENGTH, line.length)
        assertTrue(line.endsWith("…"))

        val longSub = WidgetTextFormatter.subtitle("歌".repeat(100), "手".repeat(100))
        assertEquals(WidgetTextFormatter.MAX_SUBTITLE_LENGTH, longSub.length)
        assertTrue(longSub.endsWith("…"))
    }
}
