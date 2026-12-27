package com.muvocal.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class LocalSidecarLyricTest {
    @Test
    fun lrcWithBomAndTimestamps_parsesLines() {
        val lrc = "﻿[00:00.00]本地第一行歌词\r\n[00:05.00]本地第二行歌词"
        val doc = parseSidecarLyricText("LRC", lrc)
        assertNotNull(doc)
        assertEquals(2, doc!!.lines.size)
        assertEquals("本地第一行歌词", doc.lines[0].text)
        assertEquals(5000L, doc.lines[1].startMs)
    }

    @Test
    fun srtAndAss_textAndUnsupportedExtension() {
        val srt = parseSidecarLyricText("srt", "1\n00:00:01,000 --> 00:00:03,000\n<b>Hello</b>\n")
        assertNotNull(srt)
        assertEquals("Hello", srt!!.lines[0].text)

        val ass = parseSidecarLyricText("ass", "Dialogue: 0,0:00:02.00,0:00:05.00,Default,,0,0,0,,{\\pos(0,0)}第二句\\N世界")
        assertNotNull(ass)
        assertEquals("第二句 世界", ass!!.lines[0].text)

        assertNull(parseSidecarLyricText("txt", "plain"))
        assertNull(parseSidecarLyricText("lrc", "没有时间戳"))
    }
}
