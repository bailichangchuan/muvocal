package com.muvocal.app.data

import org.json.JSONArray
import org.json.JSONObject

/** 单条本地听歌记录：sequence 为递增的播放序号，playedAtMs 为开始播放时间。 */
data class ListeningRecord(
    val sequence: Long,
    val playedAtMs: Long,
    val song: Song,
    /** 本次播放累计的播放进度时长（毫秒）。 */
    val listenedMs: Long = 0L,
    /** 完整歌曲时长（毫秒），用于判定是否达到 95% 完整播放。 */
    val durationMs: Long = 0L,
) {
    val fullDurationMs: Long
        get() = if (durationMs > 0L) durationMs else song.durationMs

    /** 听歌次数计入规则：累计播放时长达到完整时长的 95%。 */
    val qualifiesAsPlay: Boolean
        get() {
            val full = fullDurationMs
            if (full <= 0L) return false
            val required = (full * 95L + 99L) / 100L
            return listenedMs >= required
        }
}

/**
 * 本地听歌记录存储：按播放先后顺序追加保存每次开始播放的歌曲与时间，最新记录在最前。
 * 超过 [maxRecords] 时丢弃最早记录；数据独立于设置备份，不随设置导出。
 */
class ListeningHistoryStore(
    private val store: KeyValueStore,
    private val maxRecords: Int = DEFAULT_MAX_RECORDS,
) {
    @Synchronized
    fun record(song: Song, playedAtMs: Long = System.currentTimeMillis()): Long {
        if (song.id.isBlank() || song.name.isBlank()) return 0L
        val current = load()
        val nextSequence = (current.firstOrNull()?.sequence ?: 0L) + 1L
        val updated = ArrayList<ListeningRecord>(minOf(current.size + 1, maxRecords.coerceAtLeast(1)))
        updated.add(
            ListeningRecord(
                sequence = nextSequence,
                playedAtMs = playedAtMs,
                song = song,
                listenedMs = 0L,
                durationMs = song.durationMs.coerceAtLeast(0L),
            ),
        )
        updated.addAll(current.take((maxRecords - 1).coerceAtLeast(0)))
        store.putString(KEY_RECORDS, encode(updated))
        return nextSequence
    }

    /** 更新某条记录已累计的播放时长与完整歌曲时长。 */
    @Synchronized
    fun updateProgress(sequence: Long, listenedMs: Long, durationMs: Long) {
        if (sequence <= 0L) return
        val current = load()
        val index = current.indexOfFirst { it.sequence == sequence }
        if (index < 0) return
        val record = current[index]
        val safeListened = listenedMs.coerceAtLeast(0L)
        val safeDuration = durationMs.coerceAtLeast(0L)
        if (record.listenedMs == safeListened && record.durationMs == safeDuration) return
        val updated = current.toMutableList()
        updated[index] = record.copy(listenedMs = safeListened, durationMs = safeDuration)
        store.putString(KEY_RECORDS, encode(updated))
    }

    /** 返回按播放顺序倒序（最新在前）的记录列表。 */
    @Synchronized
    fun records(): List<ListeningRecord> = load()

    @Synchronized
    fun clear() {
        store.remove(KEY_RECORDS)
    }

    private fun load(): List<ListeningRecord> {
        val raw = store.getString(KEY_RECORDS, null) ?: return emptyList()
        return runCatching { decode(raw) }.getOrDefault(emptyList())
    }

    private fun encode(records: List<ListeningRecord>): String {
        val array = JSONArray()
        records.forEach { record ->
            val song = record.song
            array.put(
                JSONObject()
                    .put("sequence", record.sequence)
                    .put("playedAtMs", record.playedAtMs)
                    .put("listenedMs", record.listenedMs)
                    .put("durationMs", record.durationMs)
                    .put(
                        "song",
                        JSONObject()
                            .put("id", song.id)
                            .put("name", song.name)
                            .put("artist", song.artist)
                            .put("album", song.album)
                            .put("hash", song.hash)
                            .put("sqHash", song.sqHash ?: JSONObject.NULL)
                            .put("hqHash", song.hqHash ?: JSONObject.NULL)
                            .put("albumId", song.albumId)
                            .put("albumAudioId", song.albumAudioId)
                            .put("durationMs", song.durationMs)
                            .put("coverUrl", song.coverUrl ?: JSONObject.NULL)
                            .put("localUri", song.localUri ?: JSONObject.NULL)
                            .put("localPath", song.localPath ?: JSONObject.NULL)
                            .put("localFileName", song.localFileName ?: JSONObject.NULL)
                            .put("fileId", song.fileId ?: JSONObject.NULL),
                    ),
            )
        }
        return array.toString()
    }

    private fun decode(raw: String): List<ListeningRecord> {
        if (raw.isBlank()) return emptyList()
        val array = JSONArray(raw)
        val out = ArrayList<ListeningRecord>(array.length())
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            val songObj = obj.optJSONObject("song") ?: continue
            val song = Song(
                id = songObj.optString("id"),
                name = songObj.optString("name"),
                artist = songObj.optString("artist"),
                album = songObj.optString("album"),
                hash = songObj.optString("hash"),
                sqHash = songObj.optNullable("sqHash"),
                hqHash = songObj.optNullable("hqHash"),
                albumId = songObj.optString("albumId", "0"),
                albumAudioId = songObj.optString("albumAudioId", "0"),
                durationMs = songObj.optLong("durationMs", 0L),
                coverUrl = songObj.optString("coverUrl").ifBlank { null },
                localUri = songObj.optNullable("localUri"),
                localPath = songObj.optNullable("localPath"),
                localFileName = songObj.optNullable("localFileName"),
                fileId = songObj.optNullable("fileId"),
            )
            if (song.id.isBlank() || song.name.isBlank()) continue
            out.add(
                ListeningRecord(
                    sequence = obj.optLong("sequence", 0L),
                    playedAtMs = obj.optLong("playedAtMs", 0L),
                    song = song,
                    listenedMs = obj.optLong("listenedMs", 0L),
                    durationMs = obj.optLong("durationMs", 0L),
                ),
            )
        }
        return out
    }

    private fun JSONObject.optNullable(name: String): String? {
        if (!has(name) || isNull(name)) return null
        val v = opt(name)
        if (v == null || v == JSONObject.NULL) return null
        return v.toString().takeIf { it.isNotBlank() && it != "null" }
    }

    companion object {
        const val DEFAULT_MAX_RECORDS = 1000
        private const val KEY_RECORDS = "records"
    }
}

/**
 * 播放会话追踪器：歌曲开始时创建记录，播放过程中按进度增量累计已听时长，
 * 定时/暂停/切歌/停止时落盘，供统计与 95% 完整播放判定使用。
 */
class ListeningTracker(
    private val store: ListeningHistoryStore,
    private val flushIntervalMs: Long = DEFAULT_FLUSH_INTERVAL_MS,
) {
    private var currentSequence: Long = 0L
    private var currentListenedMs: Long = 0L
    private var currentDurationMs: Long = 0L
    private var lastFlushAtMs: Long = 0L
    private var lastPositionMs: Long = 0L

    @Synchronized
    fun onSongStarted(song: Song, durationMs: Long = 0L, atMs: Long = System.currentTimeMillis()) {
        finish(atMs)
        val sequence = store.record(song, atMs)
        currentSequence = sequence
        currentListenedMs = 0L
        currentDurationMs = if (durationMs > 0L) durationMs else song.durationMs.coerceAtLeast(0L)
        lastFlushAtMs = atMs
        lastPositionMs = 0L
    }

    /**
     * 每个播放进度 tick 调用一次：仅当正在播放且位置增量合理时累计已听时长，
     * 跳转（大跨度 seek）不计入，播放速度按媒体进度折算。
     */
    @Synchronized
    fun onPlaybackPosition(
        positionMs: Long,
        durationMs: Long,
        playing: Boolean,
        nowMs: Long = System.currentTimeMillis(),
    ) {
        if (currentSequence <= 0L) return
        if (durationMs > 0L) currentDurationMs = durationMs
        if (playing) {
            val delta = positionMs - lastPositionMs
            if (delta in 1L..MAX_TICK_DELTA_MS) currentListenedMs += delta
            if (nowMs - lastFlushAtMs >= flushIntervalMs) flush(nowMs)
        }
        lastPositionMs = positionMs.coerceAtLeast(0L)
    }

    @Synchronized
    fun flush(nowMs: Long = System.currentTimeMillis()) {
        if (currentSequence <= 0L) return
        store.updateProgress(currentSequence, currentListenedMs, currentDurationMs)
        lastFlushAtMs = nowMs
    }

    @Synchronized
    fun finish(nowMs: Long = System.currentTimeMillis()) {
        if (currentSequence <= 0L) return
        store.updateProgress(currentSequence, currentListenedMs, currentDurationMs)
        currentSequence = 0L
        currentListenedMs = 0L
        currentDurationMs = 0L
        lastFlushAtMs = 0L
        lastPositionMs = 0L
    }

    companion object {
        const val DEFAULT_FLUSH_INTERVAL_MS = 15_000L
        private const val MAX_TICK_DELTA_MS = 2_000L
    }
}
