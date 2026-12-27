package com.muvocal.desktop.playback

import com.muvocal.desktop.data.AudioFileProbe
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import javax.sound.sampled.AudioFormat
import kotlin.math.abs

/**
 * 真实音源解码验证：需要设置环境变量 MUVOCAL_TEST_AUDIO_DIR 指向包含 mp3 / flac 样本的目录后运行，
 * 未设置时自动跳过（不影响常规单测）。
 */
class RealFormatDecodeTest {
    private class CountingSink : AudioSink {
        @Volatile var bytesWritten = 0L
            private set
        override fun open(format: AudioFormat, bufferFrames: Int) = Unit
        override fun start() = Unit
        override fun write(data: ByteArray, offset: Int, length: Int) {
            bytesWritten += length
        }
        override fun pause() = Unit
        override fun resume() = Unit
        override fun flush() = Unit
        override fun stop() = Unit
        override fun drain() = Unit
        override fun close() = Unit
    }

    @Test
    fun decodesRealMp3AndFlacSamples() {
        val dirPath = System.getProperty("muvocal.test.audio.dir") ?: System.getenv("MUVOCAL_TEST_AUDIO_DIR")
        assumeTrue("未指定真实音源目录，跳过真实音源解码验证", !dirPath.isNullOrBlank())
        val dir = File(dirPath!!)
        val samples = dir.listFiles { f -> f.isFile && f.extension.lowercase() in setOf("mp3", "flac") }.orEmpty()
        assertTrue("目录中没有 mp3/flac 样本", samples.isNotEmpty())
        for (sample in samples) {
            val info = AudioFileProbe.probe(sample)
            val durationMs = info.durationMs
            assertTrue("${sample.name} 时长探测失败", durationMs > 0L)
            val sink = CountingSink()
            val engine = DesktopAudioEngine { sink }
            val latch = CountDownLatch(1)
            var error: String? = null
            var completed = false
            engine.play(
                file = sample,
                durationHintMs = durationMs,
                listener = object : DesktopAudioEngine.Listener {
                    override fun onStarted(durationMs: Long) = Unit
                    override fun onCompleted() {
                        completed = true
                        latch.countDown()
                    }
                    override fun onError(message: String) {
                        error = message
                        latch.countDown()
                    }
                },
            )
            assertTrue("${sample.name} 解码超时", latch.await(30, TimeUnit.SECONDS))
            assertNull("${sample.name} 解码失败: $error", error)
            assertTrue("${sample.name} 未完成", completed)
            val expectedBytes = durationMs * 176_400L / 1000L // 44.1k 立体声 16-bit
            val ratio = sink.bytesWritten.toDouble() / expectedBytes.toDouble()
            assertTrue("${sample.name} 输出字节数异常: written=${sink.bytesWritten}, expected≈$expectedBytes, ratio=$ratio", abs(ratio - 1.0) < 0.15)
        }
    }
}
