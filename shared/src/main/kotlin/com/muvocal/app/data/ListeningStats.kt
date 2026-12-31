package com.muvocal.app.data

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

/** 统计周期：本周 / 本月 / 本年。 */
enum class ListeningStatPeriod {
    WEEK, MONTH, YEAR,
}

/** 单首偏好歌曲统计：次数仅统计达到完整时长 95% 的播放，时长为该周期内该歌曲全部已听时长。 */
data class PreferredSongStat(
    val song: Song,
    val playCount: Int,
    val listenedMs: Long,
)

data class ListeningPeriodStats(
    val period: ListeningStatPeriod,
    val startDate: LocalDate,
    val endDate: LocalDate,
    val totalListenedMs: Long,
    val qualifyingPlayCount: Int,
    val preferredSongs: List<PreferredSongStat>,
)

/** 单日听歌热度：listenedMs 为该日累计已听时长，playCount 为达到 95% 完整播放的次数。 */
data class ListeningDayHeat(
    val date: LocalDate,
    val listenedMs: Long,
    val playCount: Int,
)

/** 一周听歌热度：固定 7 天，周一为每周第一天。 */
data class ListeningWeekHeat(
    val weekStart: LocalDate,
    val days: List<ListeningDayHeat>,
) {
    val totalListenedMs: Long get() = days.sumOf { it.listenedMs }
    val playCount: Int get() = days.sumOf { it.playCount }
}

/** 本地听歌记录聚合统计：纯函数，便于两端复用与单元测试。 */
object ListeningStats {

    fun dateOf(record: ListeningRecord, zone: ZoneId = ZoneId.systemDefault()): LocalDate =
        Instant.ofEpochMilli(record.playedAtMs).atZone(zone).toLocalDate()

    fun weekStart(date: LocalDate): LocalDate =
        date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

    fun periodRange(period: ListeningStatPeriod, today: LocalDate): ClosedRange<LocalDate> =
        when (period) {
            ListeningStatPeriod.WEEK -> {
                val start = weekStart(today)
                start..start.plusDays(6)
            }
            ListeningStatPeriod.MONTH -> {
                val start = today.withDayOfMonth(1)
                start..today.with(TemporalAdjusters.lastDayOfMonth())
            }
            ListeningStatPeriod.YEAR -> {
                val start = today.withDayOfYear(1)
                start..today.with(TemporalAdjusters.lastDayOfYear())
            }
        }

    fun periodStats(
        records: List<ListeningRecord>,
        period: ListeningStatPeriod,
        today: LocalDate = LocalDate.now(),
        zone: ZoneId = ZoneId.systemDefault(),
        maxSongs: Int = 10,
    ): ListeningPeriodStats {
        val range = periodRange(period, today)
        val inRange = records.filter { dateOf(it, zone) in range }
        val grouped = inRange.groupBy { it.song.id }
        val preferred = grouped.values
            .mapNotNull { list ->
                val qualified = list.filter { it.qualifiesAsPlay }
                if (qualified.isEmpty()) return@mapNotNull null
                val latest = list.maxByOrNull { it.sequence } ?: return@mapNotNull null
                PreferredSongStat(
                    song = latest.song,
                    playCount = qualified.size,
                    listenedMs = list.sumOf { it.listenedMs },
                )
            }
            .sortedWith(
                compareByDescending<PreferredSongStat> { it.playCount }
                    .thenByDescending { it.listenedMs }
                    .thenBy { it.song.name },
            )
            .take(maxSongs)
        return ListeningPeriodStats(
            period = period,
            startDate = range.start,
            endDate = range.endInclusive,
            totalListenedMs = inRange.sumOf { it.listenedMs },
            qualifyingPlayCount = inRange.count { it.qualifiesAsPlay },
            preferredSongs = preferred,
        )
    }

    /** 生成截至当前周的最近 [weeks] 周热度，按时间正序排列（最早一周在前）。 */
    fun weeklyHeatmap(
        records: List<ListeningRecord>,
        today: LocalDate = LocalDate.now(),
        weeks: Int = 12,
        zone: ZoneId = ZoneId.systemDefault(),
    ): List<ListeningWeekHeat> {
        if (weeks <= 0) return emptyList()
        val currentWeekStart = weekStart(today)
        val firstWeekStart = currentWeekStart.minusWeeks((weeks - 1).toLong())
        val byDate = records.groupBy { dateOf(it, zone) }
        return (0 until weeks).map { weekOffset ->
            val start = firstWeekStart.plusWeeks(weekOffset.toLong())
            val days = (0 until 7).map { dayOffset ->
                val date = start.plusDays(dayOffset.toLong())
                val dayRecords = byDate[date].orEmpty()
                ListeningDayHeat(
                    date = date,
                    listenedMs = dayRecords.sumOf { it.listenedMs },
                    playCount = dayRecords.count { it.qualifiesAsPlay },
                )
            }
            ListeningWeekHeat(weekStart = start, days = days)
        }
    }

    fun formatDuration(ms: Long): String {
        val safe = ms.coerceAtLeast(0L)
        val totalMinutes = safe / 60_000L
        if (totalMinutes <= 0L) return if (safe > 0L) "不足 1 分钟" else "0 分钟"
        val hours = totalMinutes / 60L
        val minutes = totalMinutes % 60L
        return when {
            hours > 0L && minutes > 0L -> "$hours 小时 $minutes 分钟"
            hours > 0L -> "$hours 小时"
            else -> "$minutes 分钟"
        }
    }
}
