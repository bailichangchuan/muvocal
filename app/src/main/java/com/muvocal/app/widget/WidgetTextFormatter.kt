package com.muvocal.app.widget

/**
 * 桌面小组件文本格式化（纯 Kotlin，便于 JVM 单元测试）。
 */
object WidgetTextFormatter {
    const val DEFAULT_LINE = "MuVocal 歌词"
    const val DEFAULT_SUBTITLE = "点击打开 MuVocal"
    const val MAX_PRIMARY_LENGTH = 120
    const val MAX_SUBTITLE_LENGTH = 80

    fun primaryLine(lyricLine: String?, songName: String?): String {
        val line = lyricLine?.trim().orEmpty()
        val fallback = songName?.trim().orEmpty()
        val chosen = when {
            line.isNotEmpty() -> line
            fallback.isNotEmpty() -> fallback
            else -> DEFAULT_LINE
        }
        return truncate(chosen, MAX_PRIMARY_LENGTH)
    }

    fun subtitle(songName: String?, artist: String?): String {
        val name = songName?.trim().orEmpty()
        val singer = artist?.trim().orEmpty()
        val text = when {
            name.isNotEmpty() && singer.isNotEmpty() -> "$name · $singer"
            name.isNotEmpty() -> name
            else -> return DEFAULT_SUBTITLE
        }
        return truncate(text, MAX_SUBTITLE_LENGTH)
    }

    private fun truncate(text: String, maxLength: Int): String {
        if (text.length <= maxLength) return text
        val prefix = text.take(maxLength - 1).trimEnd()
        val safePrefix = if (prefix.lastOrNull()?.isHighSurrogate() == true) prefix.dropLast(1) else prefix
        return safePrefix + "…"
    }
}
