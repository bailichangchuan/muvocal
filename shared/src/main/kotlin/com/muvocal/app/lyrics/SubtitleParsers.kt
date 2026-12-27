package com.muvocal.app.lyrics

object SrtParser {
    private val timeRegex = Regex("""(\d{1,3}):(\d{1,2}):(\d{1,2})[,.](\d{1,3})\s*-->\s*(\d{1,3}):(\d{1,2}):(\d{1,2})[,.](\d{1,3})""")

    fun parse(text: String): LyricDoc {
        val result = mutableListOf<LyricLine>()
        val blocks = text.replace("\r\n", "\n").replace('\r', '\n').split(Regex("\n\\s*\n"))
        for (block in blocks) {
            val lines = block.lines().map { it.trim() }.filter { it.isNotEmpty() }
            val timeLineIndex = lines.indexOfFirst { timeRegex.containsMatchIn(it) }
            if (timeLineIndex < 0) continue
            val match = timeRegex.find(lines[timeLineIndex]) ?: continue
            val g = match.groupValues
            val start = toMs(g[1], g[2], g[3], g[4])
            val end = toMs(g[5], g[6], g[7], g[8])
            val content = lines.drop(timeLineIndex + 1)
                .joinToString(" ")
                .replace(Regex("<[^>]+>"), "")
                .trim()
            if (content.isNotEmpty() && end > start) {
                result.add(LyricLine(startMs = start, endMs = end, text = content))
            }
        }
        return LyricDoc(lines = result.sortedBy { it.startMs })
    }

    private fun toMs(h: String, m: String, s: String, ms: String): Long {
        val millis = ms.take(3).padEnd(3, '0').toLongOrNull() ?: 0L
        return (h.toLongOrNull() ?: 0L) * 3_600_000L +
            (m.toLongOrNull() ?: 0L) * 60_000L +
            (s.toLongOrNull() ?: 0L) * 1000L + millis
    }
}

object AssParser {
    fun parse(text: String): LyricDoc {
        val result = mutableListOf<LyricLine>()
        for (rawLine in text.replace("\r\n", "\n").split('\n')) {
            val line = rawLine.trim()
            if (!line.startsWith("Dialogue:", ignoreCase = true)) continue
            val payload = line.substringAfter(':').trim()
            val parts = payload.split(',', limit = 10)
            if (parts.size < 10) continue
            val start = parseAssTime(parts[1].trim()) ?: continue
            val end = parseAssTime(parts[2].trim()) ?: continue
            val textValue = parts[9]
                .replace(Regex("""\{[^}]*}"""), "")
                .replace("\\N", " ")
                .replace("\\n", " ")
                .trim()
            if (textValue.isNotEmpty() && end > start) {
                result.add(LyricLine(startMs = start, endMs = end, text = textValue))
            }
        }
        return LyricDoc(lines = result.sortedBy { it.startMs })
    }

    private fun parseAssTime(value: String): Long? {
        val parts = value.split(':')
        if (parts.size != 3) return null
        val h = parts[0].toLongOrNull() ?: return null
        val m = parts[1].toLongOrNull() ?: return null
        val secParts = parts[2].split('.', ',')
        val s = secParts[0].toLongOrNull() ?: return null
        val fraction = (secParts.getOrNull(1) ?: "0").take(3).padEnd(3, '0').toLongOrNull() ?: 0L
        return h * 3_600_000L + m * 60_000L + s * 1000L + fraction
    }
}
