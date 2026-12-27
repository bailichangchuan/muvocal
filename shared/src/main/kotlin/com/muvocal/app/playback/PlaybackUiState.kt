package com.muvocal.app.playback

import com.muvocal.app.data.Song
import com.muvocal.app.lyrics.LyricDoc

/**
 * 播放界面状态模型：Android 与 Windows 桌面端共用同一份字段语义。
 */
data class PlaybackUiState(
    val currentSong: Song? = null,
    val queue: List<Song> = emptyList(),
    val index: Int = -1,
    val isPlaying: Boolean = false,
    val isLoading: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val lyric: LyricDoc? = null,
    val currentLine: String? = null,
    val currentLineIndex: Int = -1,
    val quality: String? = null,
    val error: String? = null,
    val notificationLyricEnabled: Boolean = true,
    val bluetoothStandardMetadata: Boolean = false,
    val floatingLyricsEnabled: Boolean = false,
    val preferredQuality: String = "flac",
    val lyricOffsetMs: Long = 0L,
    val repeatMode: String = "off",
    val shuffleEnabled: Boolean = false,
    val playbackSpeed: Float = 1.0f,
    val sleepTimerEndMs: Long = 0L,
    val fromCache: Boolean = false,
    val sessionExpired: Boolean = false,
    val lyricScriptMode: String = "original",
) {
    val hasNext: Boolean get() = queue.size > 1 || repeatMode == "all"
    val hasPrevious: Boolean get() = currentSong != null
}
