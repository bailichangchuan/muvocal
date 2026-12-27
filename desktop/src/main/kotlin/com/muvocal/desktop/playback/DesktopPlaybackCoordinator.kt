package com.muvocal.desktop.playback

import com.muvocal.app.data.AppSettings
import com.muvocal.app.data.KeyValueStore
import com.muvocal.app.data.Song
import com.muvocal.app.playback.PlaybackUiState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.json.JSONArray
import org.json.JSONObject

/**
 * 桌面端播放协调器：与 Android 版 PlaybackCoordinator 同构，
 * 直接驱动本进程内的 DesktopPlaybackController，无需通过系统服务 Intent 转发。
 */
interface DesktopPlaybackBackend {
    fun onPlay()
    fun onSyncQueue()
    fun onToggle()
    fun onNext()
    fun onPrevious()
    fun onSeek(positionMs: Long)
    fun onStop()
    fun onRefreshMetadata()
    fun onApplyPlaybackOptions()
}

object PlaybackCoordinator {
    private val _state = MutableStateFlow(PlaybackUiState())
    val state: StateFlow<PlaybackUiState> = _state.asStateFlow()

    internal var pendingQueue: List<Song> = emptyList()
    internal var pendingIndex: Int = -1
    private var settings: AppSettings? = null
    private var backend: DesktopPlaybackBackend? = null
    private var recentStore: KeyValueStore? = null

    fun init(settings: AppSettings, backend: DesktopPlaybackBackend, recentStore: KeyValueStore) {
        if (this.settings != null) return
        this.settings = settings
        this.backend = backend
        this.recentStore = recentStore
        _state.update {
            it.copy(
                notificationLyricEnabled = settings.notificationLyricEnabled,
                bluetoothStandardMetadata = settings.bluetoothStandardMetadata,
                floatingLyricsEnabled = settings.floatingLyricsEnabled,
                preferredQuality = settings.preferredQuality,
                lyricOffsetMs = settings.lyricOffsetMs,
                repeatMode = settings.repeatMode,
                shuffleEnabled = settings.shuffleEnabled,
                playbackSpeed = settings.playbackSpeed,
                sleepTimerEndMs = settings.sleepTimerEndMs,
                lyricScriptMode = settings.lyricScriptMode,
            )
        }
    }

    fun update(transform: (PlaybackUiState) -> PlaybackUiState) {
        _state.update(transform)
    }

    fun markSessionExpired(message: String) {
        _state.update {
            it.copy(
                sessionExpired = true,
                isLoading = false,
                error = message,
            )
        }
    }

    fun clearSessionExpired() {
        _state.update { it.copy(sessionExpired = false) }
    }

    fun play(songs: List<Song>, index: Int) {
        if (songs.isEmpty() || index !in songs.indices) return
        pendingQueue = songs
        pendingIndex = index
        val song = songs[index]
        recordRecent(song)
        _state.update {
            it.copy(
                queue = songs,
                index = index,
                currentSong = song,
                isLoading = true,
                isPlaying = false,
                positionMs = 0L,
                durationMs = song.durationMs,
                lyric = null,
                currentLine = null,
                currentLineIndex = -1,
                error = null,
                fromCache = false,
            )
        }
        backend?.onPlay()
    }

    fun enqueue(songs: List<Song>): Int {
        val incoming = songs.filter { it.id.isNotBlank() }
        if (incoming.isEmpty()) return 0
        val state = _state.value
        if (state.currentSong == null || state.queue.isEmpty()) {
            play(incoming, 0)
            return incoming.size
        }
        val existingIds = state.queue.map { it.id }.toMutableSet()
        val toAdd = incoming.filter { existingIds.add(it.id) }
        if (toAdd.isEmpty()) return 0
        _state.update { it.copy(queue = it.queue + toAdd) }
        backend?.onSyncQueue()
        return toAdd.size
    }

    fun toggle() = backend?.onToggle()
    fun next() = backend?.onNext()
    fun previous() = backend?.onPrevious()
    fun seekTo(positionMs: Long) = backend?.onSeek(positionMs)
    fun stop() = backend?.onStop()

    fun setNotificationLyricEnabled(enabled: Boolean) {
        settings?.notificationLyricEnabled = enabled
        _state.update { it.copy(notificationLyricEnabled = enabled) }
        backend?.onRefreshMetadata()
    }

    fun setBluetoothStandardMetadata(enabled: Boolean) {
        settings?.bluetoothStandardMetadata = enabled
        _state.update { it.copy(bluetoothStandardMetadata = enabled) }
        backend?.onRefreshMetadata()
    }

    fun setFloatingLyricsEnabled(enabled: Boolean) {
        settings?.floatingLyricsEnabled = enabled
        _state.update { it.copy(floatingLyricsEnabled = enabled) }
    }

    fun setPreferredQuality(quality: String) {
        settings?.preferredQuality = quality
        _state.update { it.copy(preferredQuality = quality) }
    }

    fun setLyricOffsetMs(offsetMs: Long) {
        val value = offsetMs.coerceIn(-5000L, 5000L)
        settings?.lyricOffsetMs = value
        _state.update { it.copy(lyricOffsetMs = value) }
    }

    fun setLyricScriptMode(mode: String) {
        val safe = when (mode) {
            "simplified", "traditional" -> mode
            else -> "original"
        }
        settings?.lyricScriptMode = safe
        _state.update { it.copy(lyricScriptMode = safe) }
        backend?.onApplyPlaybackOptions()
    }

    fun cycleRepeatMode() {
        val next = when (_state.value.repeatMode) {
            "off" -> "one"
            "one" -> "all"
            else -> "off"
        }
        setRepeatMode(next)
    }

    fun setRepeatMode(mode: String) {
        val safe = when (mode) {
            "one", "all" -> mode
            else -> "off"
        }
        settings?.repeatMode = safe
        _state.update { it.copy(repeatMode = safe) }
    }

    fun toggleShuffle() {
        setShuffleEnabled(!_state.value.shuffleEnabled)
    }

    fun setShuffleEnabled(enabled: Boolean) {
        settings?.shuffleEnabled = enabled
        _state.update { it.copy(shuffleEnabled = enabled) }
    }

    fun setPlaybackSpeed(speed: Float) {
        val value = speed.coerceIn(0.5f, 2.5f)
        settings?.playbackSpeed = value
        _state.update { it.copy(playbackSpeed = value) }
    }

    fun setSleepTimer(durationMs: Long) {
        val end = if (durationMs <= 0L) 0L else System.currentTimeMillis() + durationMs
        settings?.sleepTimerEndMs = end
        _state.update { it.copy(sleepTimerEndMs = end) }
    }

    private fun recordRecent(song: Song) {
        val store = recentStore ?: return
        runCatching {
            val existing = recentSongsFromJson(store.getString(KEY_RECENT, null)).filterNot { it.id == song.id }
            val array = JSONArray()
            (listOf(song) + existing).take(50).forEach { item ->
                array.put(
                    JSONObject()
                        .put("id", item.id)
                        .put("name", item.name)
                        .put("artist", item.artist)
                        .put("album", item.album)
                        .put("hash", item.hash)
                        .put("sqHash", item.sqHash ?: JSONObject.NULL)
                        .put("hqHash", item.hqHash ?: JSONObject.NULL)
                        .put("albumId", item.albumId)
                        .put("albumAudioId", item.albumAudioId)
                        .put("durationMs", item.durationMs)
                        .put("coverUrl", item.coverUrl ?: JSONObject.NULL)
                        .put("localUri", item.localUri ?: JSONObject.NULL)
                        .put("localPath", item.localPath ?: JSONObject.NULL)
                        .put("localFileName", item.localFileName ?: JSONObject.NULL)
                        .put("fileId", item.fileId ?: JSONObject.NULL),
                )
            }
            store.putString(KEY_RECENT, array.toString())
        }
    }

    fun recentSongs(): List<Song> {
        val store = recentStore ?: return emptyList()
        return runCatching { recentSongsFromJson(store.getString(KEY_RECENT, null)) }.getOrDefault(emptyList())
    }

    private fun recentSongsFromJson(raw: String?): List<Song> {
        if (raw.isNullOrBlank()) return emptyList()
        val array = JSONArray(raw)
        val out = ArrayList<Song>(array.length())
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            out.add(
                Song(
                    id = obj.optString("id"),
                    name = obj.optString("name"),
                    artist = obj.optString("artist"),
                    album = obj.optString("album"),
                    hash = obj.optString("hash"),
                    sqHash = obj.optNullable("sqHash"),
                    hqHash = obj.optNullable("hqHash"),
                    albumId = obj.optString("albumId", "0"),
                    albumAudioId = obj.optString("albumAudioId", "0"),
                    durationMs = obj.optLong("durationMs", 0L),
                    coverUrl = obj.optString("coverUrl").ifBlank { null },
                    localUri = obj.optNullable("localUri"),
                    localPath = obj.optNullable("localPath"),
                    localFileName = obj.optNullable("localFileName"),
                    fileId = obj.optNullable("fileId"),
                ),
            )
        }
        return out.filter { it.id.isNotBlank() && it.name.isNotBlank() }
    }

    private fun JSONObject.optNullable(name: String): String? {
        if (!has(name) || isNull(name)) return null
        val v = opt(name)
        if (v == null || v == JSONObject.NULL) return null
        return v.toString().takeIf { it.isNotBlank() && it != "null" }
    }

    private const val KEY_RECENT = "items"
}
