package com.muvocal.app.playback

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import com.muvocal.app.data.AppSettings
import com.muvocal.app.data.Song
import com.muvocal.app.lyrics.LyricDoc
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.json.JSONArray
import org.json.JSONObject

object PlaybackCoordinator {
    private val _state = MutableStateFlow(PlaybackUiState())
    val state: StateFlow<PlaybackUiState> = _state.asStateFlow()

    internal var pendingQueue: List<Song> = emptyList()
    internal var pendingIndex: Int = -1
    private var settings: AppSettings? = null

    fun init(context: Context) {
        if (settings != null) return
        val s = AppSettings(context.applicationContext)
        settings = s
        _state.update {
            it.copy(
                notificationLyricEnabled = s.notificationLyricEnabled,
                bluetoothStandardMetadata = s.bluetoothStandardMetadata,
                floatingLyricsEnabled = s.floatingLyricsEnabled,
                preferredQuality = s.preferredQuality,
                lyricOffsetMs = s.lyricOffsetMs,
                repeatMode = s.repeatMode,
                shuffleEnabled = s.shuffleEnabled,
                playbackSpeed = s.playbackSpeed,
                sleepTimerEndMs = s.sleepTimerEndMs,
                lyricScriptMode = s.lyricScriptMode,
            )
        }
    }

    fun update(transform: (PlaybackUiState) -> PlaybackUiState) {
        _state.update(transform)
    }

    fun markSessionExpired(context: Context, message: String) {
        _state.update {
            it.copy(
                sessionExpired = true,
                isLoading = false,
                error = message,
            )
        }
    }

    fun clearSessionExpired(context: Context) {
        _state.update { it.copy(sessionExpired = false) }
    }

    fun play(context: Context, songs: List<Song>, index: Int) {
        if (songs.isEmpty() || index !in songs.indices) return
        pendingQueue = songs
        pendingIndex = index
        val song = songs[index]
        recordRecent(context.applicationContext, song)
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
        val intent = Intent(context, PlaybackService::class.java).setAction(PlaybackService.ACTION_PLAY)
        ContextCompat.startForegroundService(context, intent)
    }

    /**
     * 将歌曲追加到当前播放队列；若当前没有播放内容则直接开始播放。
     * 返回实际新增到队列的歌曲数量。
     */
    fun enqueue(context: Context, songs: List<Song>): Int {
        val incoming = songs.filter { it.id.isNotBlank() }
        if (incoming.isEmpty()) return 0
        val state = _state.value
        if (state.currentSong == null || state.queue.isEmpty()) {
            play(context, incoming, 0)
            return incoming.size
        }
        val existingIds = state.queue.map { it.id }.toMutableSet()
        val toAdd = incoming.filter { existingIds.add(it.id) }
        if (toAdd.isEmpty()) return 0
        _state.update { it.copy(queue = it.queue + toAdd) }
        val intent = Intent(context, PlaybackService::class.java)
            .setAction(PlaybackService.ACTION_SYNC_QUEUE)
        ContextCompat.startForegroundService(context, intent)
        return toAdd.size
    }

    fun toggle(context: Context) = send(context, PlaybackService.ACTION_TOGGLE)
    fun next(context: Context) = send(context, PlaybackService.ACTION_NEXT)
    fun previous(context: Context) = send(context, PlaybackService.ACTION_PREVIOUS)
    fun seekTo(context: Context, positionMs: Long) {
        val intent = Intent(context, PlaybackService::class.java)
            .setAction(PlaybackService.ACTION_SEEK)
            .putExtra(PlaybackService.EXTRA_POSITION_MS, positionMs)
        context.startService(intent)
    }

    fun stop(context: Context) {
        val intent = Intent(context, PlaybackService::class.java).setAction(PlaybackService.ACTION_STOP)
        ContextCompat.startForegroundService(context, intent)
    }

    fun setNotificationLyricEnabled(context: Context, enabled: Boolean) {
        settings?.notificationLyricEnabled = enabled
        _state.update { it.copy(notificationLyricEnabled = enabled) }
        send(context, PlaybackService.ACTION_REFRESH_METADATA)
    }

    fun setBluetoothStandardMetadata(context: Context, enabled: Boolean) {
        settings?.bluetoothStandardMetadata = enabled
        _state.update { it.copy(bluetoothStandardMetadata = enabled) }
        send(context, PlaybackService.ACTION_REFRESH_METADATA)
    }

    fun setFloatingLyricsEnabled(context: Context, enabled: Boolean) {
        settings?.floatingLyricsEnabled = enabled
        _state.update { it.copy(floatingLyricsEnabled = enabled) }
    }

    fun setPreferredQuality(context: Context, quality: String) {
        settings?.preferredQuality = quality
        _state.update { it.copy(preferredQuality = quality) }
    }

    fun setLyricOffsetMs(context: Context, offsetMs: Long) {
        val value = offsetMs.coerceIn(-5000L, 5000L)
        settings?.lyricOffsetMs = value
        _state.update { it.copy(lyricOffsetMs = value) }
        send(context, PlaybackService.ACTION_REFRESH_METADATA)
    }

    fun setLyricScriptMode(context: Context, mode: String) {
        val safe = when (mode) {
            "simplified", "traditional" -> mode
            else -> "original"
        }
        settings?.lyricScriptMode = safe
        _state.update { it.copy(lyricScriptMode = safe) }
        send(context, PlaybackService.ACTION_APPLY_PLAYBACK_OPTIONS)
    }

    fun cycleRepeatMode(context: Context) {
        val next = when (_state.value.repeatMode) {
            "off" -> "one"
            "one" -> "all"
            else -> "off"
        }
        settings?.repeatMode = next
        _state.update { it.copy(repeatMode = next) }
        send(context, PlaybackService.ACTION_APPLY_PLAYBACK_OPTIONS)
    }

    fun toggleShuffle(context: Context) {
        val next = !_state.value.shuffleEnabled
        settings?.shuffleEnabled = next
        _state.update { it.copy(shuffleEnabled = next) }
    }

    fun setPlaybackSpeed(context: Context, speed: Float) {
        val value = speed.coerceIn(0.5f, 2.5f)
        settings?.playbackSpeed = value
        _state.update { it.copy(playbackSpeed = value) }
        send(context, PlaybackService.ACTION_APPLY_PLAYBACK_OPTIONS)
    }

    fun setSleepTimer(context: Context, durationMs: Long) {
        val end = if (durationMs <= 0L) 0L else System.currentTimeMillis() + durationMs
        settings?.sleepTimerEndMs = end
        _state.update { it.copy(sleepTimerEndMs = end) }
    }

    private fun send(context: Context, action: String) {
        val intent = Intent(context, PlaybackService::class.java).setAction(action)
        ContextCompat.startForegroundService(context, intent)
    }

    private fun recordRecent(context: Context, song: Song) {
        runCatching {
            val prefs = context.getSharedPreferences("muvocal_recent", Context.MODE_PRIVATE)
            val existing = recentSongsFromJson(prefs.getString("items", null)).filterNot { it.id == song.id }
            val array = JSONArray()
            (listOf(song) + existing).take(50).forEach { item ->
                array.put(
                    JSONObject()
                        .put("id", item.id)
                        .put("name", item.name)
                        .put("artist", item.artist)
                        .put("album", item.album)
                        .put("hash", item.hash)
                        .put("sqHash", item.sqHash)
                        .put("hqHash", item.hqHash)
                        .put("albumId", item.albumId)
                        .put("albumAudioId", item.albumAudioId)
                        .put("durationMs", item.durationMs)
                        .put("coverUrl", item.coverUrl)
                        .put("localUri", item.localUri)
                        .put("fileId", item.fileId),
                )
            }
            prefs.edit().putString("items", array.toString()).apply()
        }
    }

    fun recentSongs(context: Context): List<Song> = runCatching {
        val raw = context.getSharedPreferences("muvocal_recent", Context.MODE_PRIVATE).getString("items", null)
        recentSongsFromJson(raw)
    }.getOrDefault(emptyList())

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
}
