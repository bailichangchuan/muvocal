package com.muvocal.desktop.data

import java.io.DataInputStream
import java.io.File
import java.io.FileInputStream
import java.io.RandomAccessFile

data class AudioTagInfo(
    val durationMs: Long = 0L,
    val title: String? = null,
    val artist: String? = null,
    val album: String? = null,
)

/**
 * 本地音频文件时长与基础标签探测：纯解析文件头，不依赖第三方库。
 * 支持 FLAC（STREAMINFO + VORBIS_COMMENT）、MP3（ID3v2 + 帧扫描）、WAV（fmt/data 块）。
 */
object AudioFileProbe {
    fun probe(file: File): AudioTagInfo {
        return when (file.extension.lowercase()) {
            "flac" -> runCatching { probeFlac(file) }.getOrElse { AudioTagInfo() }
            "mp3" -> runCatching { probeMp3(file) }.getOrElse { AudioTagInfo() }
            "wav" -> runCatching { probeWav(file) }.getOrElse { AudioTagInfo() }
            else -> AudioTagInfo()
        }
    }

    private fun probeFlac(file: File): AudioTagInfo {
        DataInputStream(FileInputStream(file).buffered()).use { input ->
            val magic = ByteArray(4)
            input.readFully(magic)
            if (String(magic, Charsets.US_ASCII) != "fLaC") return AudioTagInfo()
            var durationMs = 0L
            var title: String? = null
            var artist: String? = null
            var album: String? = null
            var last = false
            while (!last) {
                val header = input.readUnsignedByte()
                last = (header and 0x80) != 0
                val type = header and 0x7F
                val length = (input.readUnsignedByte() shl 16) or
                    (input.readUnsignedByte() shl 8) or
                    input.readUnsignedByte()
                val block = ByteArray(length)
                input.readFully(block)
                when (type) {
                    0 -> { // STREAMINFO
                        if (length >= 18) {
                            val sampleRate = ((block[10].toInt() and 0xFF) shl 12) or
                                ((block[11].toInt() and 0xFF) shl 4) or
                                ((block[12].toInt() and 0xFF) ushr 4)
                            val totalSamples = ((block[13].toLong() and 0x0F) shl 32) or
                                ((block[14].toLong() and 0xFF) shl 24) or
                                ((block[15].toLong() and 0xFF) shl 16) or
                                ((block[16].toLong() and 0xFF) shl 8) or
                                (block[17].toLong() and 0xFF)
                            if (sampleRate > 0 && totalSamples > 0) {
                                durationMs = totalSamples * 1000L / sampleRate
                            }
                        }
                    }
                    4 -> { // VORBIS_COMMENT
                        runCatching {
                            var offset = 0
                            val vendorLen = readLeInt(block, offset); offset += 4 + vendorLen
                            val count = readLeInt(block, offset); offset += 4
                            for (i in 0 until count) {
                                if (offset + 4 > block.size) break
                                val len = readLeInt(block, offset); offset += 4
                                if (len < 0 || offset + len > block.size) break
                                val entry = String(block, offset, len, Charsets.UTF_8)
                                offset += len
                                val eq = entry.indexOf('=')
                                if (eq <= 0) continue
                                val value = entry.substring(eq + 1).trim().ifEmpty { null }
                                when (entry.substring(0, eq).uppercase()) {
                                    "TITLE" -> title = value
                                    "ARTIST" -> artist = value
                                    "ALBUM" -> album = value
                                }
                            }
                        }
                    }
                    1 -> { /* PADDING */ }
                }
                if (last) break
            }
            return AudioTagInfo(durationMs, title, artist, album)
        }
    }

    private fun readLeInt(bytes: ByteArray, offset: Int): Int =
        (bytes[offset].toInt() and 0xFF) or
            ((bytes[offset + 1].toInt() and 0xFF) shl 8) or
            ((bytes[offset + 2].toInt() and 0xFF) shl 16) or
            ((bytes[offset + 3].toInt() and 0xFF) shl 24)

    private fun probeMp3(file: File): AudioTagInfo {
        RandomAccessFile(file, "r").use { raf ->
            val length = raf.length()
            var title: String? = null
            var artist: String? = null
            var album: String? = null
            var audioStart = 0L
            val head = ByteArray(10)
            if (length >= 10) {
                raf.readFully(head)
                if (head[0] == 'I'.code.toByte() && head[1] == 'D'.code.toByte() && head[2] == '3'.code.toByte()) {
                    val version = head[3].toInt() and 0xFF
                    val flags = head[5].toInt() and 0xFF
                    val tagSize = ((head[6].toInt() and 0x7F) shl 21) or
                        ((head[7].toInt() and 0x7F) shl 14) or
                        ((head[8].toInt() and 0x7F) shl 7) or
                        (head[9].toInt() and 0x7F)
                    audioStart = 10L + tagSize + (if ((flags and 0x10) != 0) 10 else 0)
                    // 读取 ID3v2 帧标签（TIT2/TPE1/TALB）
                    val frameBuf = ByteArray(tagSize.coerceAtMost(1024 * 1024))
                    raf.seek(10)
                    val read = raf.read(frameBuf).coerceAtLeast(0)
                    var offset = 0
                    while (offset + 10 <= read) {
                        val id = String(frameBuf, offset, 4, Charsets.ISO_8859_1)
                        if (!id.all { it.isLetterOrDigit() }) break
                        val size = if (version >= 4) {
                            ((frameBuf[offset + 4].toInt() and 0x7F) shl 21) or
                                ((frameBuf[offset + 5].toInt() and 0x7F) shl 14) or
                                ((frameBuf[offset + 6].toInt() and 0x7F) shl 7) or
                                (frameBuf[offset + 7].toInt() and 0x7F)
                        } else {
                            ((frameBuf[offset + 4].toInt() and 0xFF) shl 24) or
                                ((frameBuf[offset + 5].toInt() and 0xFF) shl 16) or
                                ((frameBuf[offset + 6].toInt() and 0xFF) shl 8) or
                                (frameBuf[offset + 7].toInt() and 0xFF)
                        }
                        val dataStart = offset + 10
                        if (size <= 0 || dataStart + size > read) break
                        val text = decodeId3Text(frameBuf, dataStart, size)
                        when (id) {
                            "TIT2" -> title = text
                            "TPE1" -> artist = text
                            "TALB" -> album = text
                        }
                        offset = dataStart + size
                    }
                }
            }
            raf.seek(0)
            val fileBytes = ByteArray(length.coerceAtMost(Int.MAX_VALUE.toLong()).toInt())
            raf.readFully(fileBytes)
            val durationMs = scanMp3Duration(fileBytes, audioStart.toInt())
            return AudioTagInfo(durationMs, title, artist, album)
        }
    }

    private fun decodeId3Text(buf: ByteArray, start: Int, size: Int): String? {
        if (size <= 1) return null
        return runCatching {
            val encoding = buf[start].toInt() and 0xFF
            val text = when (encoding) {
                0 -> String(buf, start + 1, size - 1, Charsets.ISO_8859_1)
                1, 2 -> {
                    val raw = buf.copyOfRange(start + 1, start + size)
                    val charset = when {
                        encoding == 2 -> Charsets.UTF_16BE
                        raw.size >= 2 && raw[0] == 0xFE.toByte() && raw[1] == 0xFF.toByte() ->
                            Charsets.UTF_16BE
                        raw.size >= 2 && (raw[0] == 0xFF.toByte() || raw[0] == 0xFE.toByte()) ->
                            Charsets.UTF_16
                        else -> Charsets.UTF_16BE
                    }
                    String(raw, charset)
                }
                else -> String(buf, start + 1, size - 1, Charsets.UTF_8)
            }
            text.trim('\u0000', ' ', '\t', '\r', '\n').takeIf { it.isNotBlank() }
        }.getOrNull()
    }

    private fun scanMp3Duration(bytes: ByteArray, startOffset: Int): Long {
        val bitrateMpeg1Layer3 = intArrayOf(0, 32, 40, 48, 56, 64, 80, 96, 112, 128, 160, 192, 224, 256, 320)
        val bitrateMpeg2Layer3 = intArrayOf(0, 8, 16, 24, 32, 40, 48, 56, 64, 80, 96, 112, 128, 144, 160)
        val bitrateMpeg1Layer12 = intArrayOf(0, 32, 48, 56, 64, 80, 96, 112, 128, 160, 192, 224, 256, 320, 384)
        val bitrateMpeg2Layer12 = intArrayOf(0, 8, 16, 24, 32, 40, 48, 56, 64, 80, 96, 112, 128, 144, 160)
        val sampleRates = arrayOf(
            intArrayOf(11025, 12000, 8000), // MPEG 2.5
            intArrayOf(0, 0, 0),
            intArrayOf(22050, 24000, 16000), // MPEG 2
            intArrayOf(44100, 48000, 32000), // MPEG 1
        )
        var i = startOffset.coerceIn(0, bytes.size)
        var totalSamples = 0L
        var sampleRate = 0
        while (i + 4 <= bytes.size) {
            if (bytes[i].toInt() and 0xFF != 0xFF) { i++; continue }
            val b1 = bytes[i + 1].toInt() and 0xFF
            if (b1 and 0xE0 != 0xE0) { i++; continue }
            val versionBits = (b1 ushr 3) and 0x3
            val layerBits = (b1 ushr 1) and 0x3
            if (versionBits == 1 || layerBits == 0) { i++; continue }
            val b2 = bytes[i + 2].toInt() and 0xFF
            val b3 = bytes[i + 3].toInt() and 0xFF
            val bitrateIndex = (b2 ushr 4) and 0xF
            val srIndex = (b2 ushr 2) and 0x3
            val padding = (b2 ushr 1) and 0x1
            if (bitrateIndex == 0 || bitrateIndex == 15 || srIndex == 3) { i++; continue }
            val sr = sampleRates[versionBits][srIndex]
            if (sr <= 0) { i++; continue }
            val isMpeg1 = versionBits == 3
            val layer = when (layerBits) {
                1 -> 3 // Layer III
                2 -> 2 // Layer II
                else -> 1 // Layer I
            }
            val bitrateKbps = when {
                isMpeg1 && layer == 3 -> bitrateMpeg1Layer3[bitrateIndex]
                !isMpeg1 && layer == 3 -> bitrateMpeg2Layer3[bitrateIndex]
                isMpeg1 -> bitrateMpeg1Layer12[bitrateIndex]
                else -> bitrateMpeg2Layer12[bitrateIndex]
            }
            if (bitrateKbps <= 0) { i++; continue }
            val samplesPerFrame = when (layer) {
                1 -> 384
                2 -> 1152
                else -> if (isMpeg1) 1152 else 576
            }
            val frameSize = if (layer == 1) {
                (12 * bitrateKbps * 1000 / sr + padding) * 4
            } else {
                samplesPerFrame / 8 * bitrateKbps * 1000 / sr + padding
            }
            if (frameSize < 24) { i++; continue }
            totalSamples += samplesPerFrame
            if (sampleRate == 0) sampleRate = sr
            i += frameSize
        }
        if (sampleRate <= 0 || totalSamples <= 0) return 0L
        return totalSamples * 1000L / sampleRate
    }

    private fun probeWav(file: File): AudioTagInfo {
        RandomAccessFile(file, "r").use { raf ->
            if (raf.length() < 44) return AudioTagInfo()
            val header = ByteArray(12)
            raf.readFully(header)
            if (String(header, 0, 4, Charsets.US_ASCII) != "RIFF" ||
                String(header, 8, 4, Charsets.US_ASCII) != "WAVE"
            ) {
                return AudioTagInfo()
            }
            var byteRate = 0L
            var dataSize = 0L
            val chunkHeader = ByteArray(8)
            while (raf.filePointer + 8 <= raf.length()) {
                raf.readFully(chunkHeader)
                val id = String(chunkHeader, 0, 4, Charsets.US_ASCII)
                val size = readLeInt(chunkHeader, 4).toLong() and 0xFFFFFFFFL
                if (id == "fmt ") {
                    val fmt = ByteArray(size.coerceAtMost(64).toInt())
                    raf.readFully(fmt)
                    if (fmt.size >= 12) {
                        byteRate = readLeInt(fmt, 8).toLong() and 0xFFFFFFFFL
                    }
                    raf.seek(raf.filePointer - fmt.size + size + (size and 1L))
                } else if (id == "data") {
                    dataSize = size
                    break
                } else {
                    raf.seek(raf.filePointer + size + (size and 1L))
                }
            }
            val durationMs = if (byteRate > 0 && dataSize > 0) dataSize * 1000L / byteRate else 0L
            return AudioTagInfo(durationMs = durationMs)
        }
    }
}
