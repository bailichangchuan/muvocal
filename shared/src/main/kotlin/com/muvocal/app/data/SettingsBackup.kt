package com.muvocal.app.data

/**
 * 个人设置备份快照（不含账号 Token、睡眠定时截止时间、播放队列与缓存文件）。
 */
data class SettingsSnapshot(
    val preferredQuality: String,
    val lyricOffsetMs: Long,
    val notificationLyricEnabled: Boolean,
    val bluetoothStandardMetadata: Boolean,
    val floatingLyricsEnabled: Boolean,
    val repeatMode: String,
    val shuffleEnabled: Boolean,
    val playbackSpeed: Float,
    val useStandardIdentity: Boolean,
    val tvModeManual: Boolean,
    val eqEnabled: Boolean,
    val lyricScriptMode: String,
    val autoCacheEnabled: Boolean,
    val maxCacheMb: Int,
)

object SettingsBackupCodec {
    const val SCHEMA_VERSION = 1
    private const val MAX_DEPTH = 64

    fun encode(snapshot: SettingsSnapshot, exportedAtMs: Long): String {
        val map = linkedMapOf<String, Any?>(
            "app" to "MuVocal",
            "schemaVersion" to SCHEMA_VERSION,
            "exportedAt" to exportedAtMs,
            "settings" to linkedMapOf<String, Any?>(
                "preferredQuality" to snapshot.preferredQuality,
                "lyricOffsetMs" to snapshot.lyricOffsetMs,
                "notificationLyricEnabled" to snapshot.notificationLyricEnabled,
                "bluetoothStandardMetadata" to snapshot.bluetoothStandardMetadata,
                "floatingLyricsEnabled" to snapshot.floatingLyricsEnabled,
                "repeatMode" to snapshot.repeatMode,
                "shuffleEnabled" to snapshot.shuffleEnabled,
                "playbackSpeed" to snapshot.playbackSpeed,
                "useStandardIdentity" to snapshot.useStandardIdentity,
                "tvModeManual" to snapshot.tvModeManual,
                "eqEnabled" to snapshot.eqEnabled,
                "lyricScriptMode" to snapshot.lyricScriptMode,
                "autoCacheEnabled" to snapshot.autoCacheEnabled,
                "maxCacheMb" to snapshot.maxCacheMb,
            ),
        )
        return toJson(map)
    }

    /**
     * 解析备份 JSON；未出现在文件中的字段沿用 [fallback]（当前设置），越界字段会被收敛到安全范围。
     * 文件损坏或缺少 settings 对象时抛出 [IllegalArgumentException]。
     */
    @Suppress("UNCHECKED_CAST")
    fun decode(text: String, fallback: SettingsSnapshot): SettingsSnapshot {
        val root = try {
            JsonMiniParser(text).parse()
        } catch (e: Exception) {
            throw IllegalArgumentException("备份文件不是有效的 JSON（${e.message ?: "格式错误"}）")
        }
        val rootMap = root as? Map<String, Any?>
            ?: throw IllegalArgumentException("备份文件根节点不是对象")
        val settingsObj = rootMap["settings"]
        val s = settingsObj as? Map<String, Any?>
            ?: throw IllegalArgumentException("备份文件缺少 settings 字段")

        fun str(key: String, default: String) = (s[key] as? String) ?: default
        fun bool(key: String, default: Boolean) = (s[key] as? Boolean) ?: default
        fun num(key: String): Double? = when (val v = s[key]) {
            is Long -> v.toDouble()
            is Int -> v.toDouble()
            is Double -> v.takeIf { !it.isNaN() && !it.isInfinite() }
            else -> null
        }

        val quality = str("preferredQuality", fallback.preferredQuality)
            .let { if (it in setOf("flac", "320", "128")) it else fallback.preferredQuality }
        val repeat = str("repeatMode", fallback.repeatMode)
            .let { if (it in setOf("off", "one", "all")) it else fallback.repeatMode }
        val script = str("lyricScriptMode", fallback.lyricScriptMode)
            .let { if (it in setOf("original", "simplified", "traditional")) it else fallback.lyricScriptMode }

        return SettingsSnapshot(
            preferredQuality = quality,
            lyricOffsetMs = num("lyricOffsetMs")?.toLong()?.coerceIn(-5000L, 5000L) ?: fallback.lyricOffsetMs,
            notificationLyricEnabled = bool("notificationLyricEnabled", fallback.notificationLyricEnabled),
            bluetoothStandardMetadata = bool("bluetoothStandardMetadata", fallback.bluetoothStandardMetadata),
            floatingLyricsEnabled = bool("floatingLyricsEnabled", fallback.floatingLyricsEnabled),
            repeatMode = repeat,
            shuffleEnabled = bool("shuffleEnabled", fallback.shuffleEnabled),
            playbackSpeed = num("playbackSpeed")?.toFloat()?.takeIf { !it.isNaN() && !it.isInfinite() }
                ?.coerceIn(0.5f, 2.5f) ?: fallback.playbackSpeed,
            useStandardIdentity = bool("useStandardIdentity", fallback.useStandardIdentity),
            tvModeManual = bool("tvModeManual", fallback.tvModeManual),
            eqEnabled = bool("eqEnabled", fallback.eqEnabled),
            lyricScriptMode = script,
            autoCacheEnabled = bool("autoCacheEnabled", fallback.autoCacheEnabled),
            maxCacheMb = num("maxCacheMb")?.toInt()?.coerceIn(100, 10240) ?: fallback.maxCacheMb,
        )
    }

    fun toJson(value: Any?): String {
        val sb = StringBuilder()
        writeJsonValue(sb, value, 0)
        return sb.toString()
    }

    private fun writeJsonValue(sb: StringBuilder, value: Any?, indent: Int) {
        when (value) {
            null -> sb.append("null")
            is String -> writeJsonString(sb, value)
            is Boolean -> sb.append(value.toString())
            is Long, is Int -> sb.append(value.toString())
            is Float -> {
                val f = value.toFloat()
                if (f.isNaN() || f.isInfinite()) sb.append('0') else sb.append(f.toString())
            }
            is Double -> {
                if (value.isNaN() || value.isInfinite()) sb.append('0') else sb.append(value.toString())
            }
            is Map<*, *> -> {
                sb.append("{\n")
                val entries = value.entries.toList()
                entries.forEachIndexed { idx, entry ->
                    sb.append("  ".repeat(indent + 1))
                    writeJsonString(sb, entry.key.toString())
                    sb.append(": ")
                    writeJsonValue(sb, entry.value, indent + 1)
                    if (idx < entries.lastIndex) sb.append(',')
                    sb.append('\n')
                }
                sb.append("  ".repeat(indent)).append('}')
            }
            is List<*> -> {
                sb.append('[')
                value.forEachIndexed { idx, item ->
                    if (idx > 0) sb.append(", ")
                    writeJsonValue(sb, item, indent + 1)
                }
                sb.append(']')
            }
            else -> writeJsonString(sb, value.toString())
        }
    }

    private fun writeJsonString(sb: StringBuilder, raw: String) {
        sb.append('"')
        for (c in raw) {
            when (c) {
                '"' -> sb.append("\\\"")
                '\\' -> sb.append("\\\\")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                '\b' -> sb.append("\\b")
                '\u000C' -> sb.append("\\f")
                else -> if (c.code < 0x20) {
                    sb.append("\\u").append(c.code.toString(16).padStart(4, '0'))
                } else {
                    sb.append(c)
                }
            }
        }
        sb.append('"')
    }

    private class JsonMiniParser(private val src: String) {
        private var pos = 0

        fun parse(): Any? {
            skipWs()
            val value = readValue(0)
            skipWs()
            if (pos != src.length) throw IllegalArgumentException("JSON 末尾存在多余字符")
            return value
        }

        private fun readValue(depth: Int): Any? {
            if (depth > MAX_DEPTH) throw IllegalArgumentException("JSON 嵌套过深")
            skipWs()
            if (pos >= src.length) throw IllegalArgumentException("JSON 意外结束")
            return when (val c = src[pos]) {
                '{' -> readObject(depth)
                '[' -> readArray(depth)
                '"' -> readString()
                't' -> readLiteral("true", true)
                'f' -> readLiteral("false", false)
                'n' -> readLiteral("null", null)
                else -> if (c == '-' || c.isDigit()) readNumber() else {
                    throw IllegalArgumentException("无法识别的 JSON 字符 '$c'")
                }
            }
        }

        private fun readObject(depth: Int): Map<String, Any?> {
            pos++ // '{'
            skipWs()
            val map = LinkedHashMap<String, Any?>()
            if (peek() == '}') {
                pos++
                return map
            }
            while (true) {
                skipWs()
                if (peek() != '"') throw IllegalArgumentException("对象键必须是字符串")
                val key = readString()
                skipWs()
                if (peek() != ':') throw IllegalArgumentException("缺少 ':'")
                pos++
                map[key] = readValue(depth + 1)
                skipWs()
                when (peek()) {
                    ',' -> pos++
                    '}' -> {
                        pos++
                        return map
                    }
                    else -> throw IllegalArgumentException("对象缺少 ',' 或 '}'")
                }
            }
        }

        private fun readArray(depth: Int): List<Any?> {
            pos++ // '['
            skipWs()
            val list = ArrayList<Any?>()
            if (peek() == ']') {
                pos++
                return list
            }
            while (true) {
                list.add(readValue(depth + 1))
                skipWs()
                when (peek()) {
                    ',' -> pos++
                    ']' -> {
                        pos++
                        return list
                    }
                    else -> throw IllegalArgumentException("数组缺少 ',' 或 ']'")
                }
            }
        }

        private fun readString(): String {
            pos++ // '"'
            val sb = StringBuilder()
            while (pos < src.length) {
                val c = src[pos++]
                when (c) {
                    '"' -> return sb.toString()
                    '\\' -> {
                        if (pos >= src.length) throw IllegalArgumentException("转义字符不完整")
                        when (val esc = src[pos++]) {
                            '"', '\\', '/' -> sb.append(esc)
                            'b' -> sb.append('\b')
                            'f' -> sb.append('\u000C')
                            'n' -> sb.append('\n')
                            'r' -> sb.append('\r')
                            't' -> sb.append('\t')
                            'u' -> {
                                if (pos + 4 > src.length) throw IllegalArgumentException("Unicode 转义不完整")
                                val hex = src.substring(pos, pos + 4)
                                val code = hex.toIntOrNull(16)
                                    ?: throw IllegalArgumentException("非法 Unicode 转义 $hex")
                                sb.append(code.toChar())
                                pos += 4
                            }
                            else -> throw IllegalArgumentException("未知转义 \\$esc")
                        }
                    }
                    else -> sb.append(c)
                }
            }
            throw IllegalArgumentException("字符串未闭合")
        }

        private fun readNumber(): Any {
            val start = pos
            if (src[pos] == '-') pos++
            var isDecimal = false
            while (pos < src.length) {
                val c = src[pos]
                when {
                    c.isDigit() -> pos++
                    c == '.' || c == 'e' || c == 'E' || c == '+' || c == '-' -> {
                        if (c == '.' || c == 'e' || c == 'E') isDecimal = true
                        pos++
                    }
                    else -> break
                }
            }
            val text = src.substring(start, pos)
            return if (isDecimal) {
                text.toDoubleOrNull() ?: throw IllegalArgumentException("非法数字 $text")
            } else {
                text.toLongOrNull() ?: throw IllegalArgumentException("非法整数 $text")
            }
        }

        private fun readLiteral(literal: String, value: Any?): Any? {
            if (!src.startsWith(literal, pos)) throw IllegalArgumentException("非法字面量")
            pos += literal.length
            return value
        }

        private fun skipWs() {
            while (pos < src.length && src[pos].isWhitespace()) pos++
        }

        private fun peek(): Char {
            if (pos >= src.length) throw IllegalArgumentException("JSON 意外结束")
            return src[pos]
        }
    }
}
