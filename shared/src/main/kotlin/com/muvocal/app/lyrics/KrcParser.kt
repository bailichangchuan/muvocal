package com.muvocal.app.lyrics

object KrcParser {
    private val lineRegex = Regex("""^\[(\d+),(\d+)](.*)$""")
    private val wordRegex = Regex("""<(-?\d+),(-?\d+),(-?\d+)>([^<]*)""")
    private val metaRegex = Regex("""^\[(ti|ar|al|by|offset|language):(.*)]$""", RegexOption.IGNORE_CASE)

    fun parse(text: String): LyricDoc {
        val title = StringBuilder()
        val artist = StringBuilder()
        // 同时间戳第二行视为翻译（与 LrcParser/YrcParser 行为保持一致）
        val byStart = LinkedHashMap<Long, LyricLine>()

        for (rawLine in text.replace("\r\n", "\n").replace('\r', '\n').split('\n')) {
            val line = rawLine.trim()
            if (line.isEmpty()) continue
            if (line.startsWith("[")) {
                val meta = metaRegex.matchEntire(line)
                if (meta != null) {
                    when (meta.groupValues[1].lowercase()) {
                        "ti" -> title.append(meta.groupValues[2].trim())
                        "ar" -> artist.append(meta.groupValues[2].trim())
                    }
                    continue
                }
            }
            val match = lineRegex.matchEntire(line) ?: continue
            val start = match.groupValues[1].toLongOrNull() ?: continue
            val duration = match.groupValues[2].toLongOrNull() ?: 0L
            val body = match.groupValues[3]
            val words = ArrayList<LyricWord>()
            val textBuilder = StringBuilder()
            for (wordMatch in wordRegex.findAll(body)) {
                val offset = wordMatch.groupValues[1].toLongOrNull() ?: 0L
                val wordDuration = wordMatch.groupValues[2].toLongOrNull() ?: 0L
                val wordText = wordMatch.groupValues[4]
                if (wordText.isNotEmpty()) {
                    words.add(
                        LyricWord(
                            startMs = start + offset,
                            durationMs = wordDuration,
                            text = wordText,
                        ),
                    )
                    textBuilder.append(wordText)
                }
            }
            val plainText = if (words.isEmpty()) {
                wordRegex.replace(body, "").trim()
            } else {
                textBuilder.toString().trim()
            }
            if (plainText.isEmpty()) continue
            val existing = byStart[start]
            if (existing != null) {
                if (existing.text != plainText && existing.translation == null) {
                    byStart[start] = existing.copy(translation = plainText)
                }
                continue
            }
            byStart[start] = LyricLine(
                startMs = start,
                endMs = if (duration > 0) start + duration else start + 5000,
                text = plainText,
                words = words,
            )
        }
        return LyricDoc(
            lines = byStart.values.sortedBy { it.startMs },
            title = title.toString().takeIf { it.isNotBlank() },
            artist = artist.toString().takeIf { it.isNotBlank() },
        )
    }
}
