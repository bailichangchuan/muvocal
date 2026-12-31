package com.muvocal.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class ListeningStatsTest {

    private class MemoryStore : KeyValueStore {
        private val map = HashMap<String, Any?>()
        override fun getString(key: String, defaultValue: String?): String? = map[key] as? String ?: defaultValue
        override fun getInt(key: String, defaultValue: Int): Int = map[key] as? Int ?: defaultValue
        override fun getLong(key: String, defaultValue: Long): Long = map[key] as? Long ?: defaultValue
        override fun getFloat(key: String, defaultValue: Float): Float = map[key] as? Float ?: defaultValue
        override fun getBoolean(key: String, defaultValue: Boolean): Boolean = map[key] as? Boolean ?: defaultValue
        override fun putString(key: String, value: String?) { map[key] = value }
        override fun putInt(key: String, value: Int) { map[key] = value }
        override fun putLong(key: String, value: Long) { map[key] = value }
        override fun putFloat(key: String, value: Float) { map[key] = value }
        override fun putBoolean(key: String, value: Boolean) { map[key] = value }
        override fun remove(key: String) { map.remove(key) }
    }

    private val zone = ZoneId.of("Asia/Shanghai")

    private fun song(id: String, name: String = "歌曲$id", durationMs: Long = 200_000L) = Song(
        id = id,
        name = name,
        artist = "歌手$id",
        album = "专辑$id",
        hash = "hash$id",
        durationMs = durationMs,
    )

    private fun at(date: LocalDate, hour: Int = 12): Long =
        date.atTime(hour, 0).atZone(zone).toInstant().toEpochMilli()

    private fun record(
        sequence: Long,
        date: LocalDate,
        song: Song,
        listenedMs: Long,
        durationMs: Long = 200_000L,
    ) = ListeningRecord(
        sequence = sequence,
        playedAtMs = at(date),
        song = song,
        listenedMs = listenedMs,
        durationMs = durationMs,
    )

    @Test
    fun qualifiesAsPlay_requires95PercentOfFullDuration() {
        val s = song("1", durationMs = 200_000L)
        val partial = record(1, LocalDate.of(2026, 12, 28), s, listenedMs = 189_999L, durationMs = 200_000L)
        val complete = record(2, LocalDate.of(2026, 12, 28), s, listenedMs = 190_000L, durationMs = 200_000L)
        assertFalse(partial.qualifiesAsPlay)
        assertTrue(complete.qualifiesAsPlay)

        val fallbackDuration = ListeningRecord(
            sequence = 3,
            playedAtMs = at(LocalDate.of(2026, 12, 28)),
            song = s,
            listenedMs = 190_000L,
            durationMs = 0L,
        )
        assertTrue(fallbackDuration.qualifiesAsPlay)

        val unknownDuration = ListeningRecord(
            sequence = 4,
            playedAtMs = at(LocalDate.of(2026, 12, 28)),
            song = song("2", durationMs = 0L),
            listenedMs = 10_000L,
            durationMs = 0L,
        )
        assertFalse(unknownDuration.qualifiesAsPlay)
    }

    @Test
    fun periodStats_weekMonthYearAggregateDurationAndPreferredSongs() {
        val today = LocalDate.of(2026, 12, 30) // 周三
        val a = song("a", "歌曲A")
        val b = song("b", "歌曲B")
        val records = listOf(
            // 本周：A 完整听完 2 次、B 听完 1 次、A 半听 1 次
            record(1, LocalDate.of(2026, 12, 28), a, listenedMs = 200_000L),
            record(2, LocalDate.of(2026, 12, 29), a, listenedMs = 200_000L),
            record(3, LocalDate.of(2026, 12, 30), b, listenedMs = 195_000L),
            record(4, LocalDate.of(2026, 12, 30), a, listenedMs = 50_000L),
            // 本月早些时候：B 完整听完 1 次
            record(5, LocalDate.of(2026, 12, 3), b, listenedMs = 200_000L),
            // 本年更早：A 完整听完 1 次
            record(6, LocalDate.of(2026, 2, 1), a, listenedMs = 200_000L),
            // 去年：不应计入本年
            record(7, LocalDate.of(2025, 12, 31), a, listenedMs = 200_000L),
        )

        val week = ListeningStats.periodStats(records, ListeningStatPeriod.WEEK, today, zone)
        assertEquals(LocalDate.of(2026, 12, 28), week.startDate)
        assertEquals(LocalDate.of(2027, 1, 3), week.endDate)
        assertEquals(645_000L, week.totalListenedMs)
        assertEquals(3, week.qualifyingPlayCount)
        assertEquals(listOf("a", "b"), week.preferredSongs.map { it.song.id })
        assertEquals(listOf(2, 1), week.preferredSongs.map { it.playCount })
        // A 的时长包含两次完整 + 一次半听
        assertEquals(450_000L, week.preferredSongs.first().listenedMs)

        val month = ListeningStats.periodStats(records, ListeningStatPeriod.MONTH, today, zone)
        assertEquals(LocalDate.of(2026, 12, 1), month.startDate)
        assertEquals(LocalDate.of(2026, 12, 31), month.endDate)
        assertEquals(845_000L, month.totalListenedMs)
        assertEquals(4, month.qualifyingPlayCount)
        assertEquals(listOf("a", "b"), month.preferredSongs.map { it.song.id })
        assertEquals(listOf(2, 2), month.preferredSongs.map { it.playCount })

        val year = ListeningStats.periodStats(records, ListeningStatPeriod.YEAR, today, zone)
        assertEquals(LocalDate.of(2026, 1, 1), year.startDate)
        assertEquals(LocalDate.of(2026, 12, 31), year.endDate)
        assertEquals(1_045_000L, year.totalListenedMs)
        assertEquals(5, year.qualifyingPlayCount)
        assertEquals(listOf("a", "b"), year.preferredSongs.map { it.song.id })
        assertEquals(listOf(3, 2), year.preferredSongs.map { it.playCount })
    }

    @Test
    fun periodStats_excludesSongsNeverReaching95PercentFromPreferred() {
        val today = LocalDate.of(2026, 12, 30)
        val a = song("a")
        val records = listOf(
            record(1, LocalDate.of(2026, 12, 30), a, listenedMs = 100_000L),
        )
        val stats = ListeningStats.periodStats(records, ListeningStatPeriod.WEEK, today, zone)
        assertEquals(100_000L, stats.totalListenedMs)
        assertEquals(0, stats.qualifyingPlayCount)
        assertTrue(stats.preferredSongs.isEmpty())
    }

    @Test
    fun weeklyHeatmap_coversLast12WeeksMondayToSunday() {
        val today = LocalDate.of(2026, 12, 30) // 周三
        val a = song("a")
        val records = listOf(
            record(1, LocalDate.of(2026, 12, 28), a, listenedMs = 120_000L),
            record(2, LocalDate.of(2026, 12, 30), a, listenedMs = 60_000L),
            record(3, LocalDate.of(2026, 12, 30), a, listenedMs = 190_000L),
            record(4, LocalDate.of(2026, 12, 20), a, listenedMs = 30_000L),
            record(5, LocalDate.of(2026, 1, 1), a, listenedMs = 30_000L),
        )
        val weeks = ListeningStats.weeklyHeatmap(records, today, weeks = 12, zone = zone)
        assertEquals(12, weeks.size)
        assertEquals(LocalDate.of(2026, 10, 12), weeks.first().weekStart)
        assertEquals(LocalDate.of(2026, 12, 28), weeks.last().weekStart)
        assertTrue(weeks.all { it.days.size == 7 })
        assertTrue(weeks.all { it.days.first().date.dayOfWeek.value == 1 })

        val current = weeks.last()
        assertEquals(370_000L, current.totalListenedMs)
        assertEquals(1, current.playCount)
        assertEquals(120_000L, current.days[0].listenedMs) // 周一 12-28
        assertEquals(0L, current.days[1].listenedMs) // 周二
        assertEquals(250_000L, current.days[2].listenedMs) // 周三 12-30
        assertEquals(1, current.days[2].playCount)

        val previous = weeks[weeks.size - 2]
        assertEquals(LocalDate.of(2026, 12, 21), previous.weekStart)
        assertEquals(0L, previous.days[6].listenedMs)
        // 12-20 是周日，属于 weekStart=2026-12-14 那一周
        assertEquals(30_000L, weeks[weeks.size - 3].days[6].listenedMs)
    }

    @Test
    fun tracker_accumulatesOnlyNormalProgressAndPersistsOnFinish() {
        val store = ListeningHistoryStore(MemoryStore())
        val tracker = ListeningTracker(store, flushIntervalMs = 60_000L)
        val a = song("a", durationMs = 200_000L)

        tracker.onSongStarted(a, durationMs = 200_000L, atMs = 1_000L)
        // 正常播放推进：每次 +150ms
        var position = 0L
        repeat(400) {
            position += 150L
            tracker.onPlaybackPosition(position, 200_000L, playing = true, nowMs = 1_500L)
        }
        // 暂停期间不累计
        tracker.onPlaybackPosition(position, 200_000L, playing = false, nowMs = 2_000L)
        // 大跨度 seek 不计入
        position += 100_000L
        tracker.onPlaybackPosition(position, 200_000L, playing = true, nowMs = 2_500L)
        // 继续正常推进
        position += 150L
        tracker.onPlaybackPosition(position, 200_000L, playing = true, nowMs = 3_000L)
        tracker.finish()

        val record = store.records().single()
        assertEquals(400 * 150L + 150L, record.listenedMs)
        assertFalse(record.qualifiesAsPlay)

        // 再听一次完整播放，达到 95% 计入次数
        tracker.onSongStarted(a, durationMs = 200_000L, atMs = 4_000L)
        var p = 0L
        repeat(1267) {
            p += 150L
            tracker.onPlaybackPosition(p, 200_000L, playing = true, nowMs = 5_000L)
        }
        tracker.finish()
        val latest = store.records().first()
        assertEquals(1267 * 150L, latest.listenedMs)
        assertTrue(latest.qualifiesAsPlay)
        assertEquals(2, store.records().size)
    }

    @Test
    fun formatDuration_formatsMinutesAndHours() {
        assertEquals("0 分钟", ListeningStats.formatDuration(0L))
        assertEquals("不足 1 分钟", ListeningStats.formatDuration(30_000L))
        assertEquals("12 分钟", ListeningStats.formatDuration(12 * 60_000L))
        assertEquals("1 小时 5 分钟", ListeningStats.formatDuration(65 * 60_000L))
        assertEquals("2 小时", ListeningStats.formatDuration(120 * 60_000L))
    }
}
