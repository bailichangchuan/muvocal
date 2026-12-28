package com.muvocal.app.lyrics

import java.util.TreeMap

object LrcParser {
    private val timeTag = Regex("""\[(\d{1,3}):(\d{1,2})(?:[.:](\d{1,3}))?]""")
    private val wordTimeTag = Regex("""<(\d{1,3}):(\d{1,2})(?:[.:](\d{1,3}))?>""")
    private val metaTag = Regex("""^\[(ti|ar|al|by|offset):(.*)]$""", RegexOption.IGNORE_CASE)

    fun parse(text: String): LyricDoc {
        val title = StringBuilder()
        val artist = StringBuilder()
        var offsetMs = 0L
        val map = TreeMap<Long, MutableLine>()

        for (rawLine in text.replace("\r\n", "\n").replace('\r', '\n').split('\n')) {
            val line = rawLine.trim()
            if (line.isEmpty()) continue
            val meta = metaTag.matchEntire(line)
            if (meta != null) {
                val key = meta.groupValues[1].lowercase()
                val value = meta.groupValues[2].trim()
                when (key) {
                    "ti" -> title.append(value)
                    "ar" -> artist.append(value)
                    "offset" -> offsetMs = value.toLongOrNull() ?: 0L
                }
                continue
            }
            val matches = timeTag.findAll(line).toList()
            if (matches.isEmpty()) continue
            val body = timeTag.replace(line, "")
            if (body.isBlank()) continue

            for (match in matches) {
                val start = parseClockMs(
                    match.groupValues[1],
                    match.groupValues[2],
                    match.groupValues[3],
                ) - offsetMs
                val parsed = parseBody(body, start, offsetMs)
                if (parsed.text.isEmpty()) continue

                val existing = map[start]
                if (existing == null) {
                    map[start] = MutableLine(
                        startMs = start,
                        text = parsed.text,
                        words = parsed.words,
                    )
                } else if (existing.text == parsed.text) {
                    // 同一行重复标签，忽略
                } else if (existing.translation == null) {
                    existing.translation = parsed.text
                }
            }
        }

        val entries = map.values.toList()
        val lines = entries.mapIndexed { index, line ->
            val nextStart = entries.getOrNull(index + 1)?.startMs
            val endMs = nextStart ?: (line.startMs + 5000)
            val finalWords = line.words.mapIndexed { wIndex, raw ->
                val nextWordStart = line.words.getOrNull(wIndex + 1)?.startMs
                val dur = when {
                    raw.durationHintMs != null -> raw.durationHintMs
                    nextWordStart != null -> (nextWordStart - raw.startMs).coerceAtLeast(1L)
                    else -> (endMs - raw.startMs).coerceAtLeast(200L)
                }
                LyricWord(startMs = raw.startMs, durationMs = dur, text = raw.text)
            }
            LyricLine(
                startMs = line.startMs,
                endMs = endMs,
                text = line.text,
                words = finalWords,
                translation = line.translation,
            )
        }
        return LyricDoc(
            lines = lines,
            title = title.toString().takeIf { it.isNotBlank() },
            artist = artist.toString().takeIf { it.isNotBlank() },
        )
    }

    private fun parseBody(body: String, lineStartMs: Long, offsetMs: Long): ParsedBody {
        val wordMatches = wordTimeTag.findAll(body).toList()
        if (wordMatches.isEmpty()) {
            return ParsedBody(text = body.trim(), words = emptyList())
        }
        val rawWords = ArrayList<RawWord>()
        val prefix = body.substring(0, wordMatches.first().range.first)
        if (prefix.isNotBlank()) {
            rawWords.add(RawWord(startMs = lineStartMs, durationHintMs = null, text = prefix))
        }
        wordMatches.forEachIndexed { i, wm ->
            val wStart = parseClockMs(wm.groupValues[1], wm.groupValues[2], wm.groupValues[3]) - offsetMs
            val segEnd = wordMatches.getOrNull(i + 1)?.range?.first ?: body.length
            val wText = body.substring(wm.range.last + 1, segEnd)
            if (wText.isEmpty()) return@forEachIndexed
            if (wText.isBlank() && rawWords.isNotEmpty()) {
                val previous = rawWords.last()
                rawWords[rawWords.lastIndex] = previous.copy(text = previous.text + wText)
                return@forEachIndexed
            }
            val monotonicStart = maxOf(rawWords.lastOrNull()?.startMs ?: lineStartMs, wStart)
            rawWords.add(RawWord(startMs = monotonicStart, durationHintMs = null, text = wText))
        }
        val plainText = rawWords.joinToString("") { it.text }.trim()
            .ifEmpty { body.replace(wordTimeTag, "").trim() }
        return ParsedBody(text = plainText, words = rawWords)
    }

    private fun parseClockMs(minOrHour: String, sec: String, fracRaw: String): Long {
        val minutes = minOrHour.toLongOrNull() ?: 0L
        val seconds = sec.toLongOrNull() ?: 0L
        val fracMs = when (fracRaw.length) {
            0 -> 0L
            1 -> (fracRaw.toLongOrNull() ?: 0L) * 100L
            2 -> (fracRaw.toLongOrNull() ?: 0L) * 10L
            else -> fracRaw.take(3).toLongOrNull() ?: 0L
        }
        return minutes * 60_000L + seconds * 1000L + fracMs
    }

    private data class RawWord(
        val startMs: Long,
        val durationHintMs: Long?,
        val text: String,
    )

    private data class ParsedBody(
        val text: String,
        val words: List<RawWord>,
    )

    private data class MutableLine(
        val startMs: Long,
        val text: String,
        val words: List<RawWord> = emptyList(),
        var translation: String? = null,
    )
}
