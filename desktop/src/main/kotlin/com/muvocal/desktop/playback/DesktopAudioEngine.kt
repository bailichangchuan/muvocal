package com.muvocal.desktop.playback

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.io.InputStream
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioInputStream
import javax.sound.sampled.AudioSystem
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Windows 桌面播放引擎：Java Sound SPI 解码（MP3/FLAC/WAV 等）→ PCM 处理（音量/倍速/均衡器）→ SourceDataLine 输出。
 * 与 Android 版 ExoPlayer 的职责对应：播放、暂停、Seek、倍速、音量、均衡器、播放完成/错误回调。
 */
class DesktopAudioEngine(
    private val sinkFactory: () -> AudioSink = { JavaSoundSink() },
) {
    interface Listener {
        fun onStarted(durationMs: Long)
        fun onCompleted()
        fun onError(message: String)
    }

    private val lock = Object()

    @Volatile private var generation: Long = 0L
    @Volatile private var worker: Thread? = null
    @Volatile private var activeSink: AudioSink? = null
    @Volatile private var paused = false
    @Volatile private var stopRequested = false
    @Volatile private var pendingSeekMs = -1L
    @Volatile private var speed = 1f
    @Volatile private var eqEnabled = false
    @Volatile private var volume = 1f

    @Volatile var positionMs: Long = 0L
        private set

    @Volatile var durationMs: Long = 0L
        private set

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _volumeState = MutableStateFlow(1f)
    val volumeState: StateFlow<Float> = _volumeState.asStateFlow()

    fun play(file: File, startPositionMs: Long = 0L, durationHintMs: Long = 0L, listener: Listener) {
        stopInternal()
        val token = synchronized(lock) {
            generation++
            stopRequested = false
            paused = false
            pendingSeekMs = -1L
            positionMs = startPositionMs.coerceAtLeast(0L)
            durationMs = durationHintMs.coerceAtLeast(0L)
            generation
        }
        val thread = Thread({ runSession(token, file, startPositionMs.coerceAtLeast(0L), listener) }, "muvocal-audio-$token")
        thread.isDaemon = true
        worker = thread
        thread.start()
    }

    fun pause() {
        synchronized(lock) {
            if (paused) return
            paused = true
        }
        activeSink?.pause()
        if (_isPlaying.value) _isPlaying.value = false
    }

    fun resume() {
        synchronized(lock) {
            if (!paused) return
            paused = false
            lock.notifyAll()
        }
        activeSink?.resume()
        if (worker?.isAlive == true) _isPlaying.value = true
    }

    fun toggle() {
        if (paused) resume() else pause()
    }

    fun seekTo(positionMs: Long) {
        synchronized(lock) {
            pendingSeekMs = positionMs.coerceAtLeast(0L)
            lock.notifyAll()
        }
    }

    fun stop() {
        stopInternal()
    }

    fun setVolume(value: Float) {
        val safe = value.coerceIn(0f, 1f)
        volume = safe
        _volumeState.value = safe
    }

    fun setSpeed(value: Float) {
        speed = value.coerceIn(0.5f, 2.5f)
    }

    fun setEqualizerEnabled(enabled: Boolean) {
        eqEnabled = enabled
    }

    private fun stopInternal() {
        val sink: AudioSink?
        val thread: Thread?
        synchronized(lock) {
            generation++
            stopRequested = true
            paused = false
            pendingSeekMs = -1L
            lock.notifyAll()
            sink = activeSink
            thread = worker
        }
        // 取消阻塞中的写入，让播放线程尽快退出。
        runCatching { sink?.stop() }
        runCatching { sink?.flush() }
        if (thread != null && thread !== Thread.currentThread()) {
            runCatching { thread.join(1500) }
        }
        _isPlaying.value = false
    }

    private fun isCurrent(token: Long): Boolean = synchronized(lock) { generation == token }

    private fun runSession(token: Long, file: File, startPositionMs: Long, listener: Listener) {
        var input: PcmInput? = null
        var sink: AudioSink? = null
        var basePositionMs = startPositionMs
        try {
            var opened = openPcmInput(file, startPositionMs)
            input = opened
            val created = sinkFactory()
            created.open(opened.format, BUFFER_FRAMES)
            activeSink = created
            sink = created
            created.start()
            if (!isCurrent(token)) return
            _isPlaying.value = true
            listener.onStarted(durationMs)

            val sourceRate = opened.sampleRate
            val channels = opened.format.channels
            val frameSize = opened.format.frameSize
            val chunkFrames = READ_FRAMES
            val sourceBytes = ByteArray(chunkFrames * frameSize)
            val eq = EqProcessor(sourceRate, channels)
            var carryFloatPos = 0.0
            var consumedFrames = 0L

            while (true) {
                if (!isCurrent(token) || stopRequested) break
                synchronized(lock) {
                    while (paused && isCurrent(token) && !stopRequested) {
                        lock.wait(50)
                    }
                }
                if (!isCurrent(token) || stopRequested) break

                val seekTarget = synchronized(lock) {
                    val target = pendingSeekMs
                    pendingSeekMs = -1L
                    target
                }
                if (seekTarget >= 0L) {
                    runCatching { created.pause() }
                    runCatching { created.flush() }
                    runCatching { opened.stream.close() }
                    opened = openPcmInput(file, seekTarget)
                    input = opened
                    basePositionMs = seekTarget
                    consumedFrames = 0L
                    positionMs = seekTarget
                    carryFloatPos = 0.0
                    eq.reset()
                    created.resume()
                    continue
                }

                var bytesRead = 0
                while (bytesRead < sourceBytes.size) {
                    val n = opened.stream.read(sourceBytes, bytesRead, sourceBytes.size - bytesRead)
                    if (n < 0) break
                    bytesRead += n
                }
                if (bytesRead <= 0) break
                val framesRead = bytesRead / frameSize
                if (framesRead <= 0) break

                val samples = decodeToFloat(sourceBytes, framesRead, channels)
                val speedNow = speed
                val volumeNow = volume
                val eqNow = eqEnabled
                val rendered: FloatArray
                val renderedFrames: Int
                if (abs(speedNow - 1f) < 0.001f) {
                    rendered = samples
                    renderedFrames = framesRead
                    carryFloatPos = 0.0
                } else {
                    val totalFloatFrames = framesRead - carryFloatPos
                    val outFrames = kotlin.math.floor(totalFloatFrames / speedNow).toInt().coerceAtLeast(0)
                    if (outFrames <= 0) {
                        carryFloatPos -= framesRead
                        continue
                    }
                    rendered = FloatArray(outFrames * channels)
                    for (o in 0 until outFrames) {
                        val pos = carryFloatPos + o * speedNow
                        val i0 = pos.toInt().coerceIn(0, framesRead - 1)
                        val i1 = (i0 + 1).coerceAtMost(framesRead - 1)
                        val frac = (pos - i0).toFloat()
                        for (c in 0 until channels) {
                            val s0 = samples[i0 * channels + c]
                            val s1 = samples[i1 * channels + c]
                            rendered[o * channels + c] = s0 + (s1 - s0) * frac
                        }
                    }
                    renderedFrames = outFrames
                    carryFloatPos = carryFloatPos + outFrames * speedNow - framesRead
                }
                if (eqNow) eq.process(rendered, renderedFrames, channels)
                applyGain(rendered, renderedFrames * channels, volumeNow)
                val outBytes = encodeFromFloat(rendered, renderedFrames * channels)
                if (!isCurrent(token) || stopRequested) break
                created.write(outBytes, 0, outBytes.size)
                consumedFrames += framesRead
                positionMs = (basePositionMs + consumedFrames * 1000L / sourceRate).coerceAtLeast(0L)
            }
            if (isCurrent(token) && !stopRequested) {
                runCatching { created.drain() }
                positionMs = if (durationMs > 0L) durationMs else positionMs
                _isPlaying.value = false
                runCatching { created.close() }
                activeSink = null
                runCatching { opened.stream.close() }
                if (isCurrent(token)) listener.onCompleted()
            }
        } catch (t: Throwable) {
            if (isCurrent(token) && !stopRequested) {
                _isPlaying.value = false
                val where = t.stackTrace.take(4).joinToString(" <- ") { "${it.className.substringAfterLast('.')}.${it.methodName}:${it.lineNumber}" }
                listener.onError("${t.message ?: t.javaClass.simpleName} @ $where")
            }
        } finally {
            runCatching { sink?.close() }
            runCatching { input?.stream?.close() }
            if (activeSink === sink) activeSink = null
            _isPlaying.value = false
        }
    }

    private class PcmInput(
        val stream: InputStream,
        val format: AudioFormat,
        val sampleRate: Int,
    )

    private fun openPcmInput(file: File, startPositionMs: Long): PcmInput {
        val raw: AudioInputStream = AudioSystem.getAudioInputStream(file)
        val srcRate = raw.format.sampleRate.toInt().coerceAtLeast(1)
        val targetRate = when (srcRate) {
            44100, 48000, 32000, 22050, 16000, 11025, 96000, 88200 -> srcRate
            else -> 44100
        }
        val target = AudioFormat(
            AudioFormat.Encoding.PCM_SIGNED,
            targetRate.toFloat(),
            16,
            2,
            2 * 2, // 每帧字节数：立体声 16-bit = 4 字节
            targetRate.toFloat(),
            false,
        )
        val alreadyTarget = raw.format.encoding == target.encoding &&
            raw.format.sampleRate == target.sampleRate &&
            raw.format.channels == 2 &&
            raw.format.sampleSizeInBits == 16 &&
            !raw.format.isBigEndian
        val pcm: AudioInputStream = if (alreadyTarget) raw else AudioSystem.getAudioInputStream(target, raw)
        if (startPositionMs > 0L) {
            val framesToSkip = targetRate.toLong() * startPositionMs / 1000L
            skipFrames(pcm, framesToSkip * target.frameSize)
        }
        return PcmInput(pcm, target, targetRate)
    }

    private fun skipFrames(stream: AudioInputStream, bytesToSkip: Long) {
        var remaining = bytesToSkip
        val scratch = ByteArray(64 * 1024)
        while (remaining > 0) {
            val skipped = runCatching { stream.skip(remaining) }.getOrDefault(0L)
            if (skipped > 0) {
                remaining -= skipped
                continue
            }
            val want = minOf(remaining, scratch.size.toLong()).toInt()
            val read = stream.read(scratch, 0, want)
            if (read < 0) break
            remaining -= read
        }
    }

    private fun decodeToFloat(bytes: ByteArray, frames: Int, channels: Int): FloatArray {
        val sampleCount = frames * channels
        val out = FloatArray(sampleCount)
        var idx = 0
        for (i in 0 until sampleCount) {
            val lo = bytes[idx].toInt() and 0xFF
            val hi = bytes[idx + 1].toInt()
            val value = (hi shl 8) or lo
            out[i] = value / 32768f
            idx += 2
        }
        return out
    }

    private fun applyGain(samples: FloatArray, count: Int, gain: Float) {
        if (abs(gain - 1f) < 0.0001f) return
        for (i in 0 until count) {
            samples[i] *= gain
        }
    }

    private fun encodeFromFloat(samples: FloatArray, sampleCount: Int): ByteArray {
        val out = ByteArray(sampleCount * 2)
        var idx = 0
        for (i in 0 until sampleCount) {
            val clamped = samples[i].coerceIn(-1f, 1f)
            val v = (clamped * 32767f).roundToInt()
            out[idx++] = (v and 0xFF).toByte()
            out[idx++] = ((v shr 8) and 0xFF).toByte()
        }
        return out
    }

    /** 三段均衡器：低频搁架 +18dB、中低频峰 +9dB、高频搁架 +7dB，对应 Android 版三段增益设定。 */
    private class EqProcessor(private val sampleRate: Int, private val channels: Int) {
        private val filters: List<Biquad> = listOf(
            Biquad.lowShelf(sampleRate, 80.0, 18.0),
            Biquad.peaking(sampleRate, 230.0, 9.0, 0.9),
            Biquad.highShelf(sampleRate, 8000.0, 7.0),
        )
        private val states = Array(filters.size * channels) { BiquadState() }

        fun reset() {
            states.forEach { it.reset() }
        }

        fun process(samples: FloatArray, frames: Int, ch: Int) {
            if (channels != ch) return
            for (f in 0 until frames) {
                for (c in 0 until ch) {
                    var v = samples[f * ch + c]
                    for (fi in filters.indices) {
                        v = filters[fi].process(states[fi * ch + c], v)
                    }
                    samples[f * ch + c] = v
                }
            }
        }
    }

    private class BiquadState {
        var z1 = 0f
        var z2 = 0f
        fun reset() { z1 = 0f; z2 = 0f }
    }

    private class Biquad(
        private val b0: Float, private val b1: Float, private val b2: Float,
        private val a1: Float, private val a2: Float,
    ) {
        fun process(s: BiquadState, x: Float): Float {
            val y = b0 * x + s.z1
            s.z1 = b1 * x - a1 * y + s.z2
            s.z2 = b2 * x - a2 * y
            return y
        }

        companion object {
            private const val Q_SHELF = 0.7071

            fun lowShelf(sampleRate: Int, freq: Double, gainDb: Double): Biquad {
                val a = 10.0.pow(gainDb / 40.0)
                val w0 = 2 * PI * freq / sampleRate
                val cosW = cos(w0)
                val alpha = sin(w0) / 2 * kotlin.math.sqrt((a + 1 / a) * (1 / Q_SHELF - 1) + 2)
                val twoSqrtAAlpha = 2 * kotlin.math.sqrt(a) * alpha
                val b0 = a * ((a + 1) - (a - 1) * cosW + twoSqrtAAlpha)
                val b1 = 2 * a * ((a - 1) - (a + 1) * cosW)
                val b2 = a * ((a + 1) - (a - 1) * cosW - twoSqrtAAlpha)
                val a0 = (a + 1) + (a - 1) * cosW + twoSqrtAAlpha
                val a1 = -2 * ((a - 1) + (a + 1) * cosW)
                val a2 = (a + 1) + (a - 1) * cosW - twoSqrtAAlpha
                return Biquad((b0 / a0).toFloat(), (b1 / a0).toFloat(), (b2 / a0).toFloat(), (a1 / a0).toFloat(), (a2 / a0).toFloat())
            }

            fun peaking(sampleRate: Int, freq: Double, gainDb: Double, q: Double): Biquad {
                val a = 10.0.pow(gainDb / 40.0)
                val w0 = 2 * PI * freq / sampleRate
                val cosW = cos(w0)
                val alpha = sin(w0) / (2 * q)
                val b0 = 1 + alpha * a
                val b1 = -2 * cosW
                val b2 = 1 - alpha * a
                val a0 = 1 + alpha / a
                val a1 = -2 * cosW
                val a2 = 1 - alpha / a
                return Biquad((b0 / a0).toFloat(), (b1 / a0).toFloat(), (b2 / a0).toFloat(), (a1 / a0).toFloat(), (a2 / a0).toFloat())
            }

            fun highShelf(sampleRate: Int, freq: Double, gainDb: Double): Biquad {
                val a = 10.0.pow(gainDb / 40.0)
                val w0 = 2 * PI * freq / sampleRate
                val cosW = cos(w0)
                val alpha = sin(w0) / 2 * kotlin.math.sqrt((a + 1 / a) * (1 / Q_SHELF - 1) + 2)
                val twoSqrtAAlpha = 2 * kotlin.math.sqrt(a) * alpha
                val b0 = a * ((a + 1) + (a - 1) * cosW + twoSqrtAAlpha)
                val b1 = -2 * a * ((a - 1) + (a + 1) * cosW)
                val b2 = a * ((a + 1) + (a - 1) * cosW - twoSqrtAAlpha)
                val a0 = (a + 1) - (a - 1) * cosW + twoSqrtAAlpha
                val a1 = 2 * ((a - 1) - (a + 1) * cosW)
                val a2 = (a + 1) - (a - 1) * cosW - twoSqrtAAlpha
                return Biquad((b0 / a0).toFloat(), (b1 / a0).toFloat(), (b2 / a0).toFloat(), (a1 / a0).toFloat(), (a2 / a0).toFloat())
            }
        }
    }

    private companion object {
        const val READ_FRAMES = 4096
        const val BUFFER_FRAMES = 4096
    }
}
