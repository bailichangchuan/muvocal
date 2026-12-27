package com.muvocal.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class SettingsBackupTest {

    private val fullSnapshot = SettingsSnapshot(
        preferredQuality = "flac",
        lyricOffsetMs = -350L,
        notificationLyricEnabled = true,
        bluetoothStandardMetadata = false,
        floatingLyricsEnabled = true,
        repeatMode = "one",
        shuffleEnabled = true,
        playbackSpeed = 0.8f,
        useStandardIdentity = false,
        tvModeManual = true,
        eqEnabled = true,
        lyricScriptMode = "traditional",
        autoCacheEnabled = false,
        maxCacheMb = 2048,
    )

    private val fallbackSnapshot = fullSnapshot.copy(
        preferredQuality = "320",
        lyricOffsetMs = 100L,
        notificationLyricEnabled = false,
        repeatMode = "off",
        playbackSpeed = 1.0f,
        lyricScriptMode = "original",
        maxCacheMb = 500,
    )

    @Test
    fun encodeDecode_roundTripsAllFields() {
        val json = SettingsBackupCodec.encode(fullSnapshot, exportedAtMs = 1735000000000L)
        val decoded = SettingsBackupCodec.decode(json, fallbackSnapshot)
        assertEquals(fullSnapshot, decoded)
    }

    @Test
    fun decode_missingFieldsUseFallbackAndOutOfRangeValuesAreClamped() {
        val json = """
            {
              "schemaVersion": 1,
              "settings": {
                "playbackSpeed": 9.9,
                "lyricScriptMode": "traditional",
                "lyricOffsetMs": -99999,
                "maxCacheMb": 5,
                "preferredQuality": "hires-invalid",
                "repeatMode": "bad-mode"
              }
            }
        """.trimIndent()
        val decoded = SettingsBackupCodec.decode(json, fallbackSnapshot)
        assertEquals(2.5f, decoded.playbackSpeed, 0.0001f)
        assertEquals("traditional", decoded.lyricScriptMode)
        assertEquals(-5000L, decoded.lyricOffsetMs)
        assertEquals(100, decoded.maxCacheMb)
        assertEquals(fallbackSnapshot.preferredQuality, decoded.preferredQuality)
        assertEquals(fallbackSnapshot.repeatMode, decoded.repeatMode)
        assertEquals(fallbackSnapshot.shuffleEnabled, decoded.shuffleEnabled)
        assertEquals(fallbackSnapshot.notificationLyricEnabled, decoded.notificationLyricEnabled)
        assertEquals(fallbackSnapshot.tvModeManual, decoded.tvModeManual)

        val minClamped = SettingsBackupCodec.decode("""{"settings":{"playbackSpeed":0.1}}""", fallbackSnapshot)
        assertEquals(0.5f, minClamped.playbackSpeed, 0.0001f)
    }

    @Test
    fun decode_handlesUnicodeAndEscapedCharacters() {
        val json = """{ "\u0073ettings": { "lyricScriptMode": "tradit\u0069onal" } }"""
        assertEquals("traditional", SettingsBackupCodec.decode(json, fallbackSnapshot).lyricScriptMode)

        val escaped = SettingsBackupCodec.toJson(mapOf("text" to "引号\"反斜杠\\换行\n制表\t控制\u0001"))
        assertTrue(escaped.contains("\\\""))
        assertTrue(escaped.contains("\\\\"))
        assertTrue(escaped.contains("\\n"))
        assertTrue(escaped.contains("\\t"))
        assertTrue(escaped.contains("\\u0001"))
    }

    @Test
    fun decode_rejectsCorruptedOrNonBackupJson() {
        val badInputs = listOf(
            "",
            "not json at all",
            "[]",
            "{}",
            """{"settings": [1, 2]}""",
            """{"settings": {"playbackSpeed": 1.0}} trailing""",
        )
        for (bad in badInputs) {
            try {
                SettingsBackupCodec.decode(bad, fallbackSnapshot)
                fail("期望抛出 IllegalArgumentException，但输入被接受了: $bad")
            } catch (expected: IllegalArgumentException) {
                // 预期行为：拒绝损坏文件
            }
        }
    }
}
