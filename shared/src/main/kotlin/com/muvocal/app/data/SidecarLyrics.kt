package com.muvocal.app.data

import com.muvocal.app.lyrics.KrcParser
import com.muvocal.app.lyrics.LrcParser
import com.muvocal.app.lyrics.LyricDoc
import com.muvocal.app.lyrics.SrtParser
import com.muvocal.app.lyrics.TtmlParser
import com.muvocal.app.lyrics.YrcParser
import com.muvocal.app.lyrics.AssParser

/**
 * 本地同目录歌词文件解析（Android 与 Windows 桌面共用）。
 */
fun parseSidecarLyricText(ext: String, text: String): LyricDoc? {
    val clean = text.removePrefix("\uFEFF")
    val normalizedExt = ext.lowercase()
    val primary: LyricDoc? = when (normalizedExt) {
        "lrc" -> LrcParser.parse(clean)
        "yrc" -> YrcParser.parse(clean)
        "ttml", "xml" -> TtmlParser.parse(clean)
        "srt" -> SrtParser.parse(clean)
        "ass" -> AssParser.parse(clean)
        else -> null
    }
    if (primary != null && primary.lines.isNotEmpty()) return primary

    // 扩展名与实际内容不符时按内容特征兜底识别（如 .lrc 内实为 YRC/TTML/KRC）。
    val trimmed = clean.trimStart()
    val fallbacks = buildList {
        if (trimmed.startsWith("<") && trimmed.contains("tt", ignoreCase = true)) {
            add(TtmlParser.parse(clean))
        }
        add(YrcParser.parse(clean))
        add(LrcParser.parse(clean))
        add(KrcParser.parse(clean))
    }
    return fallbacks.firstOrNull { it.lines.isNotEmpty() }
}
