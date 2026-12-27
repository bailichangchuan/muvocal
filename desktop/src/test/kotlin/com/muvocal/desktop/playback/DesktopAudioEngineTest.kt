package com.muvocal.desktop.playback

import com.muvocal.desktop.TestAudioFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import javax.sound.sampled.AudioFormat
import kotlin.math.abs

class DesktopAudioEngineTest {
    @get:Rule
    val temp = TemporaryFolder()

    private class CaptureSink(private val captureData: Boolean) : AudioSink {
        @Volatile var bytesWritten: Long = 0L
            private set
        val captured = ByteArrayOutputStream()

        override fun open(format: AudioFormat, bufferFrames: Int) = Unit
        override fun start() = Unit
        override fun write(data: ByteArray, offset: Int, length: Int) {
            bytesWritten += length
            if (captureData) synchronized(captured) { captured.write(data, offset, length) }
        }
        override fun pause() = Unit
        override fun resume() = Unit
        override fun flush() = Unit
        override fun stop() = Unit
        override fun drain() = Unit
        override fun close() = Unit
    }

    private class RecordingListener : DesktopAudioEngine.Listener {
        val done = CountDownLatch(1)
        @Volatile var started = false
        @Volatile var completed = false
        @Volatile var error: String? = null
        @Volatile var startedDurationMs = 0L

        override fun onStarted(durationMs: Long) {
            started = true
            startedDurationMs = durationMs
        }

        override fun onCompleted() {
            completed = true
            done.countDown()
        }

        override fun onError(message: String) {
            error = message
            done.countDown()
        }
    }

    private fun runEngine(
        file: File,
        sink: CaptureSink,
        configure: (DesktopAudioEngine) -> Unit = {},
        seekToMs: Long? = null,
        durationHintMs: Long = 1000L,
        onStartedHook: (DesktopAudioEngine) -> Unit = {},
    ): Pair<DesktopAudioEngine, RecordingListener> {
        val engine = DesktopAudioEngine { sink }
        configure(engine)
        val listener = RecordingListener()
        engine.play(file, durationHintMs = durationHintMs, listener = listener)
        if (seekToMs != null) engine.seekTo(seekToMs)
        onStartedHook(engine)
        assertTrue("engine did not complete in time, error=${listener.error}", listener.done.await(10, TimeUnit.SECONDS))
        return engine to listener
    }

    @Test
    fun playsWavAndReportsDurationAndPosition() {
        val file = File(temp.root, "one-second.wav")
        TestAudioFactory.writeWav(file, durationMs = 1000)
        val sink = CaptureSink(captureData = false)
        val (engine, listener) = runEngine(file, sink)
        assertTrue("started=false, error=${listener.error}", listener.started)
        assertTrue("completed=${listener.completed}, error=${listener.error}", listener.completed)
        assertEquals(null, listener.error)
        assertEquals(1000L, listener.startedDurationMs)
        // 1s × 44100 帧 × 4 字节 = 176400 字节
        assertTrue("bytesWritten=${sink.bytesWritten}", abs(sink.bytesWritten - 176_400L) <= 2048L)
        assertEquals(1000L, engine.positionMs)
    }

    @Test
    fun doubleSpeedProducesHalfOutputFrames() {
        val file = File(temp.root, "speed.wav")
        TestAudioFactory.writeWav(file, durationMs = 1000)
        val sink = CaptureSink(captureData = false)
        val (_, listener) = runEngine(file, sink, configure = { it.setSpeed(2f) })
        assertTrue(listener.completed)
        // 2x 倍速输出帧数减半
        assertTrue("bytesWritten=${sink.bytesWritten}", abs(sink.bytesWritten - 88_200L) <= 4096L)
    }

    @Test
    fun volumeAndEqualizerChangeOutputSamples() {
        val file = File(temp.root, "volume.wav")
        TestAudioFactory.writeWav(file, durationMs = 600)

        val fullSink = CaptureSink(captureData = true)
        runEngine(file, fullSink, configure = { it.setVolume(1f) })
        val halfSink = CaptureSink(captureData = true)
        runEngine(file, halfSink, configure = { it.setVolume(0.5f) })
        val eqSink = CaptureSink(captureData = true)
        runEngine(file, eqSink, configure = { it.setEqualizerEnabled(true) })

        val fullBytes = fullSink.captured.toByteArray()
        val halfBytes = halfSink.captured.toByteArray()
        val eqBytes = eqSink.captured.toByteArray()
        assertTrue(fullBytes.isNotEmpty())
        assertEquals(fullBytes.size, halfBytes.size)
        assertTrue("均衡器输出应与原声不同", !fullBytes.contentEquals(eqBytes))

        val fullAvg = averageAmplitude(fullBytes)
        val halfAvg = averageAmplitude(halfBytes)
        assertTrue("fullAvg=$fullAvg halfAvg=$halfAvg", fullAvg > 1000.0)
        val ratio = halfAvg / fullAvg
        assertTrue("volume ratio=$ratio", abs(ratio - 0.5) < 0.06)
    }

    @Test
    fun seekStartsFromTargetPosition() {
        val file = File(temp.root, "seek.wav")
        TestAudioFactory.writeWav(file, durationMs = 5000)
        val sink = CaptureSink(captureData = false)
        val (engine, listener) = runEngine(file, sink, seekToMs = 3000L, durationHintMs = 5000L)
        assertTrue(listener.completed)
        assertNotNull(engine)
        // 从 3s 开始播放 5s 音频 → 约 2s 输出（允许一个解码块误差）
        val expected = 2 * 176_400L
        assertTrue("bytesWritten=${sink.bytesWritten}, expected≈$expected", abs(sink.bytesWritten - expected) <= 120_000L)
        assertTrue("position should be near end, got ${engine.positionMs}", engine.positionMs >= 4800L)
    }

    private fun averageAmplitude(pcm16Stereo: ByteArray): Double {
        var sum = 0.0
        var count = 0
        var i = 0
        while (i + 1 < pcm16Stereo.size) {
            val lo = pcm16Stereo[i].toInt() and 0xFF
            val hi = pcm16Stereo[i + 1].toInt()
            val value = ((hi shl 8) or lo).toShort().toInt()
            sum += abs(value)
            count++
            i += 2
        }
        return if (count == 0) 0.0 else sum / count
    }
}
