package com.muvocal.app.lyrics

data class LyricWord(
    val startMs: Long,
    val durationMs: Long,
    val text: String,
)

data class LyricLine(
    val startMs: Long,
    val endMs: Long,
    val text: String,
    val words: List<LyricWord> = emptyList(),
    val translation: String? = null,
)

data class LyricDoc(
    val lines: List<LyricLine>,
    val title: String? = null,
    val artist: String? = null,
) {
    fun lineIndexAt(positionMs: Long): Int {
        if (lines.isEmpty()) return -1
        var low = 0
        var high = lines.size - 1
        var result = -1
        while (low <= high) {
            val mid = (low + high) ushr 1
            if (lines[mid].startMs <= positionMs) {
                result = mid
                low = mid + 1
            } else {
                high = mid - 1
            }
        }
        return result
    }

    fun lineAt(positionMs: Long): LyricLine? {
        val index = lineIndexAt(positionMs)
        return if (index >= 0) lines[index] else null
    }

    fun currentLineText(positionMs: Long): String? = lineAt(positionMs)?.text?.takeIf { it.isNotBlank() }

    companion object {
        val EMPTY = LyricDoc(emptyList())
    }
}
