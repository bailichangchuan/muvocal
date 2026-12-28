package com.muvocal.app.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import com.muvocal.app.lyrics.LyricWord
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

object LyricHighlightStyles {
    const val GRADIENT = "gradient"
    const val PILL = "pill"
    const val GLOW = "glow"

    val ALL: List<String> = listOf(GRADIENT, PILL, GLOW)

    fun label(style: String): String = when (style) {
        PILL -> "柔光胶囊"
        GLOW -> "霓虹发光"
        else -> "渐变扫色"
    }

    fun next(style: String): String {
        val index = ALL.indexOf(style).coerceAtLeast(0)
        return ALL[(index + 1) % ALL.size]
    }
}

/**
 * 深浅色模式解析：system 跟随系统，light 强制浅色，dark 强制深色。
 */
fun resolveDarkTheme(mode: String, systemDark: Boolean): Boolean = when (mode) {
    "dark" -> true
    "light" -> false
    else -> systemDark
}

fun lerpColor(start: Color, stop: Color, fraction: Float): Color {
    val f = fraction.coerceIn(0f, 1f)
    return Color(
        red = start.red + (stop.red - start.red) * f,
        green = start.green + (stop.green - start.green) * f,
        blue = start.blue + (stop.blue - start.blue) * f,
        alpha = start.alpha + (stop.alpha - start.alpha) * f,
    )
}

fun hsvToColor(hueDeg: Float, saturation: Float, value: Float, alpha: Float = 1f): Color {
    val h = ((hueDeg % 360f) + 360f) % 360f
    val s = saturation.coerceIn(0f, 1f)
    val v = value.coerceIn(0f, 1f)
    val c = v * s
    val x = c * (1f - kotlin.math.abs(((h / 60f) % 2f) - 1f))
    val m = v - c
    val (r1, g1, b1) = when {
        h < 60f -> Triple(c, x, 0f)
        h < 120f -> Triple(x, c, 0f)
        h < 180f -> Triple(0f, c, x)
        h < 240f -> Triple(0f, x, c)
        h < 300f -> Triple(x, 0f, c)
        else -> Triple(c, 0f, x)
    }
    return Color(r1 + m, g1 + m, b1 + m, alpha.coerceIn(0f, 1f))
}

fun colorToHsv(color: Color): FloatArray {
    val r = color.red
    val g = color.green
    val b = color.blue
    val max = maxOf(r, g, b)
    val min = minOf(r, g, b)
    val delta = max - min
    val hue = when {
        delta < 1e-5f -> 0f
        max == r -> 60f * (((g - b) / delta) % 6f)
        max == g -> 60f * (((b - r) / delta) + 2f)
        else -> 60f * (((r - g) / delta) + 4f)
    }.let { ((it % 360f) + 360f) % 360f }
    val sat = if (max < 1e-5f) 0f else delta / max
    return floatArrayOf(hue, sat, max)
}

/**
 * 逐字进度渐变过渡：带羽化窗口的 smoothstep 曲线，让相邻字的色彩自然交叠成连续渐变带，
 * 并在演唱前沿叠加轻微高光流动感。
 */
fun karaokeCharBlendFraction(charStartMs: Float, featherMs: Float, positionMs: Long): Float {
    val safeFeather = featherMs.coerceAtLeast(1f)
    val raw = ((positionMs - charStartMs) / safeFeather).coerceIn(0f, 1f)
    return raw * raw * (3f - 2f * raw)
}

fun karaokeCharColor(
    charStartMs: Float,
    featherMs: Float,
    positionMs: Long,
    sungColor: Color,
    pendingColor: Color,
    sheenColor: Color = lerpColor(sungColor, Color.White, 0.55f),
): Color {
    val t = karaokeCharBlendFraction(charStartMs, featherMs, positionMs)
    val base = lerpColor(pendingColor, sungColor, t)
    val safeFeather = featherMs.coerceAtLeast(1f)
    val raw = ((positionMs - charStartMs) / safeFeather).coerceIn(0f, 1f)
    val sheen = if (raw <= 0f || raw >= 1f) 0f else (sin(PI * raw).toFloat() * 0.24f)
    return if (sheen > 0f) lerpColor(base, sheenColor, sheen) else base
}

internal fun buildKaraokeAnnotatedString(
    words: List<LyricWord>,
    positionMs: Long,
    sungColor: Color,
    pendingColor: Color,
    sheenColor: Color = lerpColor(sungColor, Color.White, 0.55f),
): AnnotatedString {
    return buildAnnotatedString {
        words.forEach { word ->
            val text = word.text
            if (text.isNotEmpty()) {
                val duration = word.durationMs.coerceAtLeast(1L).toFloat()
                val charDur = duration / text.length.toFloat()
                val feather = (charDur * 2.2f).coerceIn(160f, 650f)
                for (index in text.indices) {
                    val charStart = word.startMs + index * charDur
                    val color = karaokeCharColor(
                        charStartMs = charStart,
                        featherMs = feather,
                        positionMs = positionMs,
                        sungColor = sungColor,
                        pendingColor = pendingColor,
                        sheenColor = sheenColor,
                    )
                    withStyle(SpanStyle(color = color)) {
                        append(text[index])
                    }
                }
            }
        }
    }
}

/**
 * 普通 LRC 行（无逐字时间戳）按整行时长做字符级渐变扫色；有逐字时间戳则走逐字渐变。
 */
fun buildLineProgressAnnotatedString(
    lineText: String,
    lineStartMs: Long,
    lineEndMs: Long,
    words: List<LyricWord>,
    positionMs: Long,
    sungColor: Color,
    pendingColor: Color,
    sheenColor: Color = lerpColor(sungColor, Color.White, 0.55f),
): AnnotatedString {
    if (words.isNotEmpty()) {
        if (words.joinToString("") { it.text } == lineText) {
            return buildKaraokeAnnotatedString(words, positionMs, sungColor, pendingColor, sheenColor)
        }
        // 逐字词数据缺空格或字符与整行不一致时，以完整 lineText 为准，保证一个字符都不丢
        return buildAlignedLineKaraokeString(
            lineText = lineText,
            lineStartMs = lineStartMs,
            lineEndMs = lineEndMs,
            words = words,
            positionMs = positionMs,
            sungColor = sungColor,
            pendingColor = pendingColor,
            sheenColor = sheenColor,
        )
    }
    val duration = (lineEndMs - lineStartMs).coerceIn(1200L, 15_000L).toFloat()
    val charDur = if (lineText.isEmpty()) duration else duration / lineText.length.toFloat()
    val feather = (charDur * 1.8f).coerceIn(220f, 720f)
    return buildAnnotatedString {
        for (index in lineText.indices) {
            val charStart = lineStartMs.toFloat() + index * charDur
            val color = karaokeCharColor(charStart, feather, positionMs, sungColor, pendingColor, sheenColor)
            withStyle(SpanStyle(color = color)) { append(lineText[index]) }
        }
    }
}

/**
 * 卡拉 OK 字幕单字覆盖进度：高亮色只在该字自身演唱时长内完成填充，不做宽羽化串色与高光叠加。
 */
internal fun ktvCharFillFraction(charStartMs: Float, charDurationMs: Float, positionMs: Long): Float {
    val dur = charDurationMs.coerceIn(40f, 600f)
    val raw = ((positionMs - charStartMs) / dur).coerceIn(0f, 1f)
    return raw * raw * (3f - 2f * raw)
}

/**
 * 卡拉 OK 双行字幕的当前行填充文本：逐字平滑推进，输出字符严格等于完整 [lineText]。
 */
fun buildKtvWipeAnnotatedString(
    lineText: String,
    lineStartMs: Long,
    lineEndMs: Long,
    words: List<LyricWord>,
    positionMs: Long,
    sungColor: Color,
    pendingColor: Color,
): AnnotatedString {
    if (lineText.isEmpty()) return AnnotatedString("")
    val starts = FloatArray(lineText.length)
    val durations = FloatArray(lineText.length)
    if (words.isNotEmpty() && words.joinToString("") { it.text } == lineText) {
        var offset = 0
        for (word in words) {
            val text = word.text
            if (text.isEmpty()) continue
            val charDur = word.durationMs.coerceAtLeast(1L).toFloat() / text.length.toFloat()
            for (i in text.indices) {
                val idx = offset + i
                if (idx < lineText.length) {
                    starts[idx] = word.startMs + i * charDur
                    durations[idx] = charDur
                }
            }
            offset += text.length
        }
    } else {
        val duration = (lineEndMs - lineStartMs).coerceIn(1200L, 15_000L).toFloat()
        val charDur = duration / lineText.length.toFloat()
        for (i in lineText.indices) {
            starts[i] = lineStartMs.toFloat() + i * charDur
            durations[i] = charDur
        }
    }
    return buildAnnotatedString {
        for (i in lineText.indices) {
            val fraction = ktvCharFillFraction(starts[i], durations[i], positionMs)
            withStyle(SpanStyle(color = lerpColor(pendingColor, sungColor, fraction))) {
                append(lineText[i])
            }
        }
    }
}

private fun buildAlignedLineKaraokeString(
    lineText: String,
    lineStartMs: Long,
    lineEndMs: Long,
    words: List<LyricWord>,
    positionMs: Long,
    sungColor: Color,
    pendingColor: Color,
    sheenColor: Color,
): AnnotatedString {
    if (lineText.isEmpty()) return AnnotatedString("")
    val fallbackDuration = (lineEndMs - lineStartMs).coerceIn(1200L, 15_000L).toFloat()
    val charStarts = FloatArray(lineText.length) { index ->
        lineStartMs.toFloat() + fallbackDuration * index / lineText.length.toFloat()
    }
    var searchFrom = 0
    for (word in words) {
        val token = word.text.trim()
        if (token.isEmpty()) continue
        val idx = lineText.indexOf(token, searchFrom).let { found ->
            if (found >= 0) found else lineText.indexOf(token)
        }
        if (idx >= 0) {
            val charDur = word.durationMs.coerceAtLeast(1L).toFloat() / token.length.toFloat()
            for (i in idx until (idx + token.length).coerceAtMost(lineText.length)) {
                charStarts[i] = word.startMs + (i - idx) * charDur
            }
            searchFrom = (idx + token.length).coerceAtMost(lineText.length)
        }
    }
    val feather = (fallbackDuration / lineText.length.toFloat() * 1.8f).coerceIn(160f, 650f)
    return buildAnnotatedString {
        lineText.forEachIndexed { index, ch ->
            val color = karaokeCharColor(
                charStartMs = charStarts[index],
                featherMs = feather,
                positionMs = positionMs,
                sungColor = sungColor,
                pendingColor = pendingColor,
                sheenColor = sheenColor,
            )
            withStyle(SpanStyle(color = color)) {
                append(ch)
            }
        }
    }
}

/**
 * 封面像素主色提取（纯 Kotlin，便于单测）：按色相分桶，滤掉黑白灰低饱和像素后求圆形均值 HSV。
 */
internal fun selectDominantAccentHsv(pixelsHsv: List<FloatArray>): FloatArray? {
    if (pixelsHsv.isEmpty()) return null
    val buckets = DoubleArray(36)
    data class Sample(val bucket: Int, val hue: Float, val sat: Float, val value: Float, val weight: Double)
    val samples = ArrayList<Sample>(pixelsHsv.size)
    for (hsv in pixelsHsv) {
        val h = ((hsv[0] % 360f) + 360f) % 360f
        val s = hsv[1].coerceIn(0f, 1f)
        val v = hsv[2].coerceIn(0f, 1f)
        if (s < 0.15f || v < 0.16f) continue
        if (v > 0.94f && s < 0.26f) continue
        val bucket = ((h / 10f).toInt() % 36).coerceIn(0, 35)
        val weight = (s.toDouble() * 0.78 + 0.22) * (0.35 + 0.65 * v)
        buckets[bucket] += weight
        samples.add(Sample(bucket, h, s, v, weight))
    }
    var bestBucket = -1
    var bestScore = 0.0
    for (i in buckets.indices) {
        if (buckets[i] > bestScore) {
            bestScore = buckets[i]
            bestBucket = i
        }
    }
    if (bestBucket < 0 || bestScore <= 0.0) return null
    val allowed = setOf((bestBucket + 35) % 36, bestBucket, (bestBucket + 1) % 36)
    val neighborScale = doubleArrayOf(0.65, 1.0, 0.65)
    var sinSum = 0.0
    var cosSum = 0.0
    var satSum = 0.0
    var valSum = 0.0
    var weightSum = 0.0
    for (sample in samples) {
        if (sample.bucket !in allowed) continue
        val relative = ((sample.bucket - bestBucket + 36) % 36)
        val scale = when (relative) {
            0 -> neighborScale[1]
            1 -> neighborScale[2]
            else -> neighborScale[0]
        }
        val w = sample.weight * scale
        val rad = Math.toRadians(sample.hue.toDouble())
        sinSum += sin(rad) * w
        cosSum += kotlin.math.cos(rad) * w
        satSum += sample.sat * w
        valSum += sample.value * w
        weightSum += w
    }
    if (weightSum <= 0.0) return null
    var hue = Math.toDegrees(kotlin.math.atan2(sinSum, cosSum))
    if (hue < 0) hue += 360.0
    val avgSat = (satSum / weightSum).toFloat()
    val avgValue = (valSum / weightSum).toFloat()
    val sat = (avgSat * 1.14f).coerceIn(0.42f, 0.90f)
    val value = avgValue.coerceIn(0.58f, 0.86f)
    return floatArrayOf(hue.toFloat().roundToInt().toFloat() % 360f, sat, value)
}
