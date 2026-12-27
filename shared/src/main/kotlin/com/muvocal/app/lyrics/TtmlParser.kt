package com.muvocal.app.lyrics

import org.xml.sax.Attributes
import org.xml.sax.InputSource
import org.xml.sax.helpers.DefaultHandler
import java.io.StringReader
import java.util.Locale
import java.util.TreeMap
import javax.xml.parsers.SAXParserFactory
import kotlin.math.roundToLong

/**
 * TTML（含 Apple Music / AMLL 常用逐字 TTML）解析器。
 * 支持 `<p begin end>` 行级与 `<span begin end/dur>` 词级时间（相对 `<p>` 或绝对时间均可识别），
 * 支持 `ttm:role="x-translation"` 翻译行/内嵌翻译 span，并忽略 `<rt>` 注音内容。
 */
object TtmlParser {

    fun parse(text: String): LyricDoc {
        val clean = text.trim()
        if (!clean.startsWith("<")) return LyricDoc.EMPTY
        return try {
            val factory = SAXParserFactory.newInstance()
            factory.isNamespaceAware = false
            val handler = TtmlHandler()
            factory.newSAXParser().parse(InputSource(StringReader(clean)), handler)
            handler.build()
        } catch (_: Exception) {
            LyricDoc.EMPTY
        }
    }

    internal fun parseTimeValue(raw: String?): Long? {
        val value = raw?.trim()?.replace(',', '.')?.takeIf { it.isNotEmpty() } ?: return null
        return when {
            value.endsWith("ms", ignoreCase = true) ->
                value.dropLast(2).toDoubleOrNull()?.roundToLong()
            value.endsWith("h", ignoreCase = true) ->
                value.dropLast(1).toDoubleOrNull()?.let { (it * 3_600_000.0).roundToLong() }
            value.endsWith("m", ignoreCase = true) ->
                value.dropLast(1).toDoubleOrNull()?.let { (it * 60_000.0).roundToLong() }
            value.endsWith("s", ignoreCase = true) ->
                value.dropLast(1).toDoubleOrNull()?.let { (it * 1000.0).roundToLong() }
            value.contains(':') -> {
                val parts = value.split(':')
                when (parts.size) {
                    3 -> {
                        val h = parts[0].toLongOrNull() ?: return null
                        val m = parts[1].toLongOrNull() ?: return null
                        val s = parts[2].toDoubleOrNull() ?: return null
                        h * 3_600_000L + m * 60_000L + (s * 1000.0).roundToLong()
                    }
                    2 -> {
                        val m = parts[0].toLongOrNull() ?: return null
                        val s = parts[1].toDoubleOrNull() ?: return null
                        m * 60_000L + (s * 1000.0).roundToLong()
                    }
                    else -> null
                }?.takeIf { it >= 0L }
            }
            else -> value.toDoubleOrNull()?.let { (it * 1000.0).roundToLong() }
        }?.coerceAtLeast(0L)
    }

    private class SpanCtx(
        val startMs: Long?,
        val endMs: Long?,
        val isTranslation: Boolean = false,
        val isRuby: Boolean = false,
        val text: StringBuilder = StringBuilder(),
    )

    private class MutableWord(
        val startMs: Long,
        var endMs: Long?,
        val text: StringBuilder,
    )

    private data class RawLine(
        val startMs: Long,
        var endMs: Long,
        val text: String,
        val words: List<MutableWord>,
        var translation: String? = null,
    )

    private class MutableP(
        val startMs: Long,
        val endMs: Long,
        val isTranslation: Boolean,
        val isBg: Boolean,
        val words: MutableList<MutableWord> = ArrayList(),
        val inlineTranslations: MutableList<String> = ArrayList(),
        val rawText: StringBuilder = StringBuilder(),
    )

    private class TtmlHandler : DefaultHandler() {
        private val containerBases = ArrayList<Long?>()
        private val spanStack = ArrayList<SpanCtx>()
        private var currentP: MutableP? = null
        private var inHead = false
        private var inTitle = false
        private var inCreator = false
        private val titleBuilder = StringBuilder()
        private val creatorBuilder = StringBuilder()
        private val rawLines = ArrayList<RawLine>()
        private val translationCandidates = ArrayList<Pair<Long, String>>()

        private fun localName(qName: String?, localName: String?): String {
            val name = if (!qName.isNullOrEmpty()) qName else (localName ?: "")
            return name.substringAfter(':').lowercase(Locale.ROOT)
        }

        private fun attr(attrs: Attributes, name: String): String? {
            for (i in 0 until attrs.length) {
                val q = attrs.getQName(i) ?: continue
                if (q.equals(name, ignoreCase = true) || q.endsWith(":$name", ignoreCase = true)) {
                    return attrs.getValue(i)
                }
            }
            return null
        }

        private fun roleOf(attrs: Attributes): String? = attr(attrs, "role")?.lowercase(Locale.ROOT)

        override fun startElement(uri: String?, localName: String?, qName: String?, attributes: Attributes) {
            val name = localName(qName, localName)
            when (name) {
                "head" -> inHead = true
                "title" -> if (inHead) inTitle = true
                "creator" -> if (inHead) inCreator = true
                "body", "div" -> {
                    val base = containerBases.lastOrNull() ?: 0L
                    val ownBegin = parseTimeValue(attr(attributes, "begin")) ?: 0L
                    containerBases.add(base + ownBegin)
                }
                "p" -> {
                    if (containerBases.isEmpty()) return
                    val base = containerBases.lastOrNull() ?: 0L
                    val beginAttr = parseTimeValue(attr(attributes, "begin"))
                    val start = beginAttr?.let { base + it }
                        ?: rawLines.lastOrNull()?.endMs
                        ?: 0L
                    val endAttr = parseTimeValue(attr(attributes, "end"))
                    val durAttr = parseTimeValue(attr(attributes, "dur"))
                    val end = when {
                        endAttr != null -> base + endAttr
                        durAttr != null -> start + durAttr
                        else -> start + 5000L
                    }
                    val role = roleOf(attributes)
                    spanStack.clear()
                    currentP = MutableP(
                        startMs = start.coerceAtLeast(0L),
                        endMs = end.coerceAtLeast(start + 1L),
                        isTranslation = role == "x-translation",
                        isBg = role == "x-bg",
                    )
                }
                "span" -> {
                    val p = currentP ?: return
                    val role = roleOf(attributes)
                    val beginRaw = parseTimeValue(attr(attributes, "begin"))
                    val endRaw = parseTimeValue(attr(attributes, "end"))
                    val durRaw = parseTimeValue(attr(attributes, "dur"))
                    val wordStart = beginRaw?.let { resolveChildTime(it, p.startMs, p.endMs) }
                    val wordEnd = when {
                        endRaw != null -> resolveChildTime(endRaw, p.startMs, p.endMs)
                        wordStart != null && durRaw != null -> wordStart + durRaw
                        else -> null
                    }
                    spanStack.add(
                        SpanCtx(
                            startMs = wordStart,
                            endMs = wordEnd,
                            isTranslation = role == "x-translation",
                            isRuby = role == "x-ruby" || role == "x-ruby-annotation",
                        ),
                    )
                }
                "rt" -> {
                    val p = currentP ?: return
                    spanStack.add(SpanCtx(startMs = null, endMs = null, isRuby = true))
                }
            }
        }

        override fun characters(ch: CharArray?, start: Int, length: Int) {
            if (ch == null || length <= 0) return
            val s = String(ch, start, length)
            if (inTitle) {
                titleBuilder.append(s)
                return
            }
            if (inCreator) {
                creatorBuilder.append(s)
                return
            }
            val p = currentP ?: return
            if (p.isBg) return
            if (spanStack.any { it.isRuby }) return
            val enclosingTranslation = spanStack.lastOrNull { it.isTranslation }
            if (enclosingTranslation != null) {
                enclosingTranslation.text.append(s.replace(Regex("\\s+"), " "))
                return
            }
            val timedSpan = spanStack.lastOrNull { it.startMs != null }
            if (timedSpan != null) {
                timedSpan.text.append(s)
                p.rawText.append(s)
            } else if (s.isNotBlank()) {
                // 未计时的行内文本（排除 XML 排版换行）并入前一词与整行文本。
                if ('\n' !in s && '\r' !in s) {
                    p.rawText.append(s)
                    p.words.lastOrNull()?.let { lastWord -> lastWord.text.append(s) }
                }
            } else if ('\n' !in s && '\r' !in s && s.isNotEmpty()) {
                // 相邻逐字 span 之间的单个空格需要保留（尤其英文单词分隔）。
                if (p.rawText.isNotEmpty() && !p.rawText.endsWith(" ")) p.rawText.append(' ')
                val lastWord = p.words.lastOrNull()
                if (lastWord != null && !lastWord.text.endsWith(" ")) lastWord.text.append(' ')
            }
        }

        override fun endElement(uri: String?, localName: String?, qName: String?) {
            val name = localName(qName, localName)
            when (name) {
                "head" -> inHead = false
                "title" -> if (inHead) inTitle = false
                "creator" -> if (inCreator) inCreator = false
                "body", "div" -> if (containerBases.isNotEmpty()) containerBases.removeAt(containerBases.lastIndex)
                "rt" -> removeLastMatching { it.isRuby && it.startMs == null && it.text.isEmpty() }
                "span" -> {
                    val ctx = spanStack.removeLastOrNull() ?: return
                    val p = currentP ?: return
                    if (ctx.isRuby) return
                    val clean = ctx.text.toString()
                        .replace(Regex("\\s*[\\r\\n]+\\s*"), " ")
                        .replace(Regex("[ \\t]{2,}"), " ")
                    if (ctx.isTranslation) {
                        val t = clean.trim()
                        if (t.isNotEmpty()) p.inlineTranslations.add(t)
                    } else if (ctx.startMs != null && clean.isNotBlank()) {
                        p.words.add(MutableWord(ctx.startMs, ctx.endMs, StringBuilder(clean)))
                    }
                }
                "p" -> {
                    val p = currentP ?: return
                    currentP = null
                    spanStack.clear()
                    val textValue = if (p.isBg) "" else p.rawText.toString().trim()
                    if (p.isTranslation) {
                        val t = textValue.ifEmpty { p.inlineTranslations.joinToString("\n") }
                        if (t.isNotBlank()) translationCandidates.add(p.startMs to t)
                        return
                    }
                    if (p.isBg) return
                    val words = p.words.toList()
                    val lineText = textValue.ifEmpty { words.joinToString("") { it.text }.trim() }
                    if (lineText.isEmpty()) return
                    rawLines.add(
                        RawLine(
                            startMs = p.startMs,
                            endMs = p.endMs,
                            text = lineText,
                            words = words,
                            translation = p.inlineTranslations.joinToString("\n").takeIf { it.isNotBlank() },
                        ),
                    )
                }
            }
        }

        private fun removeLastMatching(predicate: (SpanCtx) -> Boolean) {
            val idx = spanStack.indexOfLast(predicate)
            if (idx >= 0) spanStack.removeAt(idx)
        }

        fun build(): LyricDoc {
            val map = TreeMap<Long, RawLine>()
            for (line in rawLines.sortedBy { it.startMs }) {
                val existing = map[line.startMs]
                if (existing == null) {
                    map[line.startMs] = line
                } else if (existing.text != line.text && existing.translation == null) {
                    existing.translation = line.translation ?: line.text
                } else if (existing.translation == null && line.translation != null) {
                    existing.translation = line.translation
                }
            }
            val list = map.values.toList().toMutableList()
            for ((tStart, tText) in translationCandidates) {
                val target = list
                    .filter { it.translation.isNullOrBlank() }
                    .minByOrNull { kotlin.math.abs(it.startMs - tStart) }
                if (target != null && kotlin.math.abs(target.startMs - tStart) <= 1500L) {
                    target.translation = tText
                }
            }
            val lines = list.mapIndexed { index, line ->
                val nextStart = list.getOrNull(index + 1)?.startMs
                val endMs = when {
                    nextStart != null -> nextStart.coerceAtLeast(line.startMs + 1L)
                    else -> line.endMs.coerceAtLeast(line.startMs + 1L)
                }
                val finalWords = line.words.mapIndexed { i, w ->
                    val nextW = line.words.getOrNull(i + 1)?.startMs
                    val explicitEnd = w.endMs?.takeIf { it > w.startMs }
                    val dur = when {
                        explicitEnd != null && nextW != null ->
                            (minOf(explicitEnd, nextW) - w.startMs).coerceAtLeast(1L)
                        explicitEnd != null -> explicitEnd - w.startMs
                        nextW != null -> (nextW - w.startMs).coerceAtLeast(1L)
                        else -> (endMs - w.startMs).coerceAtLeast(1L)
                    }
                    LyricWord(startMs = w.startMs, durationMs = dur, text = w.text.toString())
                }.filter { it.text.isNotBlank() }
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
                title = titleBuilder.toString().trim().takeIf { it.isNotBlank() },
                artist = creatorBuilder.toString().trim().takeIf { it.isNotBlank() },
            )
        }
    }

    private fun resolveChildTime(valueMs: Long, pStart: Long, pEnd: Long): Long {
        if (pStart <= 0L) return valueMs
        return if (valueMs in (pStart - 1000L)..(pEnd + 3000L)) {
            valueMs
        } else {
            pStart + valueMs
        }
    }
}
