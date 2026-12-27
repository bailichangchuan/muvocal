package com.muvocal.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AudioUrlVerifierTest {
    @Test
    fun durationMismatch_blocksDongmianWrongVersion() {
        // 《冬眠》司南原版 269s vs DJ 版 168s：绝不能当作同一首播放
        assertFalse(AudioUrlVerifier.isDurationCompatible(269_000L, 168L))
        assertFalse(AudioUrlVerifier.isDurationCompatible(269_000L, 30L))
        assertTrue(AudioUrlVerifier.isDurationCompatible(269_000L, 269L))
        assertTrue(AudioUrlVerifier.isDurationCompatible(269_000L, 270L))
    }

    @Test
    fun hashMatch_blocksSubstitutedAlbumAudioIdResults() {
        // 实测 3116 /v5/url 传错误 album_audio_id 时返回了其他歌曲的 hash，必须拦截
        assertFalse(
            AudioUrlVerifier.isHashMatch(
                "DD8CD531000000000000000000000000",
                "8BCFC688000000000000000000000000",
            ),
        )
        assertTrue(
            AudioUrlVerifier.isHashMatch(
                "dd8cd531000000000000000000000000",
                "DD8CD531000000000000000000000000",
            ),
        )
        assertTrue(AudioUrlVerifier.isHashMatch("dd8cd531", ""))
        assertTrue(AudioUrlVerifier.isHashMatch("", "8bcfc688"))
    }

    @Test
    fun trialFragment_rejectedForLongSongsButAllowedForShortTracks() {
        assertTrue(AudioUrlVerifier.isUnwantedTrial(269_000L, true))
        assertFalse(AudioUrlVerifier.isUnwantedTrial(269_000L, false))
        assertFalse(AudioUrlVerifier.isUnwantedTrial(30_000L, true))
        assertFalse(AudioUrlVerifier.isUnwantedTrial(0L, true))
    }

    @Test
    fun actualQuality_usesServerBitrateAndFormatNotRequestedLabel() {
        // 实测：请求 hash=128 & quality=flac 时服务端返回 128000bps mp3，标签必须是 128 而不是 flac
        assertEquals("128", AudioUrlVerifier.normalizeActualQuality("mp3", 128000, "flac"))
        assertEquals("flac", AudioUrlVerifier.normalizeActualQuality("flac", 921000, "flac"))
        assertEquals("320", AudioUrlVerifier.normalizeActualQuality("mp3", 320000, "flac"))
        // 格式与码率均未知时保守标低，绝不虚标无损 FLAC
        assertEquals("128", AudioUrlVerifier.normalizeActualQuality("", 0, "flac"))
    }
}
