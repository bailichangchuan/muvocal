package com.muvocal.app.lyrics

import java.util.TreeMap

/**
 * YRC 逐字歌词解析器（`[行起点ms,时长ms](相对偏移ms,时长ms,标记)词...`）。
 * 同时兼容行首写作 `[mm:ss.xx]` 的变体，以及同时间戳第二行作为翻译文本。
 */
object YrcParser {
    private val lineRegex = Regex("""^\[(\d+),(\d+)](.*)$""")
    private val lrcHeaderRegex = Regex("""^\[(\d{1,3}):(\d{1,2})(?:[.:](\d{1,3}))?](.*)$""")
    private val wordRegex = Regex("""\((-?\d+),(-?\d+),(-?\d+)\)(.*?)(?=\(-?\d+,-?\d+,-?\d+\)|$)""")
    private val metaRegex = Regex("""^\[(ti|ar|al|by|offset|language):(.*)]$""", RegexOption.IGNORE_CASE)

    fun parse(text: String): LyricDoc {
        val title = StringBuilder()
        val artist = StringBuilder()
        var offsetMs = 0L
        val map = TreeMap<Long, MutableEntry>()

        for (rawLine in text.replace("\r\n", "\n").replace('\r', '\n').split('\n')) {
            val trimmed = rawLine.trim()
            if (trimmed.isEmpty()) continue
            metaRegex.matchEntire(trimmed)?.let { meta ->
                when (meta.groupValues[1].lowercase()) {
                    "ti" -> title.append(meta.groupValues[2].trim())
                    "ar" -> artist.append(meta.groupValues[2].trim())
                    "offset" -> offsetMs = meta.groupValues[2].trim().toLongOrNull() ?: 0L
                }
                return@let
            }
            if (metaRegex.matches(trimmed)) continue

            val headerMatch = lineRegex.matchEntire(trimmed)
            val startRaw: Long
            val durationRaw: Long
            val body: String
            if (headerMatch != null) {
                startRaw = headerMatch.groupValues[1].toLongOrNull() ?: continue
                durationRaw = headerMatch.groupValues[2].toLongOrNull() ?: 0L
                body = headerMatch.groupValues[3]
            } else {
                val lrcHeader = lrcHeaderRegex.matchEntire(trimmed) ?: continue
                val m = lrcHeader.groupValues[1].toLongOrNull() ?: continue
                val s = lrcHeader.groupValues[2].toLongOrNull() ?: continue
                val frac = lrcHeader.groupValues[3]
                val fracMs = when (frac.length) {
                    0 -> 0L
                    1 -> (frac.toLongOrNull() ?: 0L) * 100L
                    2 -> (frac.toLongOrNull() ?: 0L) * 10L
                    else -> frac.take(3).toLongOrNull() ?: 0L
                }
                startRaw = m * 60_000L + s * 1000L + fracMs
                durationRaw = 0L
                body = lrcHeader.groupValues[4]
            }

            val start = (startRaw - offsetMs).coerceAtLeast(0L)
            val words = ArrayList<LyricWord>()
            for (wm in wordRegex.findAll(body)) {
                val relOffset = wm.groupValues[1].toLongOrNull() ?: 0L
                val dur = (wm.groupValues[2].toLongOrNull() ?: 0L).coerceAtLeast(0L)
                val textPart = wm.groupValues[4]
                if (textPart.isEmpty()) continue
                val wStart = (start + relOffset).coerceAtLeast(start)
                val previous = words.lastOrNull()
                if (textPart.isBlank() && previous != null) {
                    // 纯空格词段并入前一词，避免英文单词拼接时丢失分隔空格
                    words[words.lastIndex] = previous.copy(text = previous.text + textPart)
                } else {
                    words.add(LyricWord(startMs = wStart, durationMs = dur, text = textPart))
                }
            }
            val plainText = if (words.isNotEmpty()) {
                words.joinToString("") { it.text }.trim()
            } else {
                body.replace(Regex("""\([^)]*\)"""), "").trim()
            }
            if (plainText.isEmpty()) continue

            val effectiveEnd = when {
                durationRaw > 0L -> (startRaw + durationRaw - offsetMs).coerceAtLeast(start + 1L)
                else -> start + 5000L
            }
            val entry = map[start]
            if (entry == null) {
                map[start] = MutableEntry(
                    startMs = start,
                    endMs = effectiveEnd,
                    text = plainText,
                    words = words,
                )
            } else if (entry.text != plainText && entry.translation == null) {
                entry.translation = plainText
            }
        }

        val entries = map.values.toList()
        val lines = entries.mapIndexed { index, entry ->
            val nextStart = entries.getOrNull(index + 1)?.startMs
            val end = nextStart?.let { minOf(entry.endMs, it.coerceAtLeast(entry.startMs + 1L)) } ?: entry.endMs
            val clampedWords = entry.words.map { w ->
                if (w.durationMs > 0L) w else w.copy(durationMs = (end - w.startMs).coerceAtLeast(1L))
            }
            entry.copy(endMs = end, words = clampedWords).toModel()
        }
        return LyricDoc(
            lines = lines,
            title = title.toString().takeIf { it.isNotBlank() },
            artist = artist.toString().takeIf { it.isNotBlank() },
        )
    }

    private data class MutableEntry(
        val startMs: Long,
        var endMs: Long,
        val text: String,
        val words: List<LyricWord>,
        var translation: String? = null,
    ) {
        fun toModel() = LyricLine(
            startMs = startMs,
            endMs = endMs,
            text = text,
            words = words,
            translation = translation,
        )
    }
}
