package com.muvocal.desktop.playback

import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.DataLine
import javax.sound.sampled.SourceDataLine

/**
 * PCM 输出抽象：生产环境走 Java Sound SourceDataLine，测试环境可注入丢弃式 Sink 做无设备验证。
 */
interface AudioSink {
    fun open(format: AudioFormat, bufferFrames: Int)
    fun start()
    fun write(data: ByteArray, offset: Int, length: Int)
    fun pause()
    fun resume()
    fun flush()
    fun stop()
    fun drain()
    fun close()
}

class JavaSoundSink : AudioSink {
    private var line: SourceDataLine? = null

    override fun open(format: AudioFormat, bufferFrames: Int) {
        val info = DataLine.Info(SourceDataLine::class.java, format)
        val opened = AudioSystem.getLine(info) as SourceDataLine
        opened.open(format, bufferFrames * format.frameSize)
        line = opened
    }

    override fun start() {
        line?.start()
    }

    override fun write(data: ByteArray, offset: Int, length: Int) {
        line?.write(data, offset, length)
    }

    override fun pause() {
        line?.stop()
    }

    override fun resume() {
        line?.start()
    }

    override fun flush() {
        line?.flush()
    }

    override fun stop() {
        line?.stop()
    }

    override fun drain() {
        line?.drain()
    }

    override fun close() {
        runCatching { line?.stop() }
        runCatching { line?.flush() }
        runCatching { line?.close() }
        line = null
    }
}
