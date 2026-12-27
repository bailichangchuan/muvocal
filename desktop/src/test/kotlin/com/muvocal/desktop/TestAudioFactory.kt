package com.muvocal.desktop

import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

/** 测试用音频生成工具：输出标准 44.1kHz 16-bit 立体声 PCM WAV。 */
object TestAudioFactory {
    fun writeWav(
        file: File,
        durationMs: Int = 1000,
        sampleRate: Int = 44100,
        frequencyHz: Double = 440.0,
        amplitude: Double = 0.5,
    ) {
        val channels = 2
        val bitsPerSample = 16
        val totalFrames = sampleRate * durationMs / 1000
        val dataSize = totalFrames * channels * bitsPerSample / 8
        val byteRate = sampleRate * channels * bitsPerSample / 8
        file.parentFile?.mkdirs()
        BufferedOutputStream(FileOutputStream(file), 64 * 1024).use { out ->
            fun writeAscii(text: String) = out.write(text.toByteArray(Charsets.US_ASCII))
            fun writeLeInt(value: Int) {
                out.write(value and 0xFF)
                out.write((value shr 8) and 0xFF)
                out.write((value shr 16) and 0xFF)
                out.write((value shr 24) and 0xFF)
            }
            fun writeLeShort(value: Int) {
                out.write(value and 0xFF)
                out.write((value shr 8) and 0xFF)
            }
            writeAscii("RIFF")
            writeLeInt(36 + dataSize)
            writeAscii("WAVE")
            writeAscii("fmt ")
            writeLeInt(16)
            writeLeShort(1) // PCM
            writeLeShort(channels)
            writeLeInt(sampleRate)
            writeLeInt(byteRate)
            writeLeShort(channels * bitsPerSample / 8)
            writeLeShort(bitsPerSample)
            writeAscii("data")
            writeLeInt(dataSize)
            val buffer = ByteArray(8192)
            var bufferPos = 0
            for (frame in 0 until totalFrames) {
                val sample = (sin(2 * PI * frequencyHz * frame / sampleRate) * amplitude * 32767.0).roundToInt()
                    .coerceIn(-32768, 32767)
                for (c in 0 until channels) {
                    if (bufferPos + 2 > buffer.size) {
                        out.write(buffer, 0, bufferPos)
                        bufferPos = 0
                    }
                    buffer[bufferPos++] = (sample and 0xFF).toByte()
                    buffer[bufferPos++] = ((sample shr 8) and 0xFF).toByte()
                }
            }
            if (bufferPos > 0) out.write(buffer, 0, bufferPos)
        }
    }
}
