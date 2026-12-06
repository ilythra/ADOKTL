package com.adoktl.platform.desktop.audio

import com.adoktl.audio.*
import com.adoktl.util.DebugLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import javax.sound.sampled.*

class DesktopHitsoundEngine(
    private val hitsoundManager: HitsoundManager
) : HitsoundEngine {
    private var sourceDataLine: SourceDataLine? = null
    private var _isSynthesized: Boolean = false
    private var _totalDuration: Double = 0.0
    private var playbackThread: Thread? = null
    private var isPlaying = false
    private var playOffset: Double = 0.0

    override suspend fun preSynthesize(
        groups: List<TimestampGroup>,
        totalDuration: Double,
        onProgress: ((Double) -> Unit)?
    ) = withContext(Dispatchers.Default) {
        hitsoundManager.preSynthesize(groups, totalDuration, onProgress)
        _isSynthesized = hitsoundManager.isSynthesized
        _totalDuration = totalDuration
    }

    override fun start(delay: Double) {
        val data = hitsoundManager.getSynthesizedData() ?: return
        if (data.length <= 0) return

        stop()

        if (delay > 0) {
            Thread.sleep((delay * 1000).toLong())
        }

        startPlayback(data, 0.0)
    }

    override fun startAtOffset(offset: Double) {
        val data = hitsoundManager.getSynthesizedData() ?: return
        if (data.length <= 0) return
        stop()
        startPlayback(data, offset)
    }

    override fun stop() {
        isPlaying = false
        playbackThread?.interrupt()
        playbackThread = null
        sourceDataLine?.stop()
        sourceDataLine?.close()
        sourceDataLine = null
        playOffset = 0.0
    }

    override val isEnabled: Boolean
        get() = hitsoundManager.isEnabled
    override fun setEnabled(enabled: Boolean) {
        hitsoundManager.setEnabled(enabled)
        if (!enabled) stop()
    }
    override val isSynthesized: Boolean
        get() = _isSynthesized
    override val totalDuration: Double
        get() = _totalDuration

    override fun dispose() {
        stop()
        hitsoundManager.clear()
    }

    private fun startPlayback(data: MixBuffer, offset: Double) {
        try {
            val sampleRate = data.sampleRate.toFloat()
            val sampleSize = 16
            val channels = data.channels
            val format = AudioFormat(sampleRate, sampleSize, channels, true, false)
            val info = DataLine.Info(SourceDataLine::class.java, format)
            val line = AudioSystem.getLine(info) as SourceDataLine
            line.open(format)
            line.start()
            sourceDataLine = line

            val startSample = (offset * data.sampleRate).toInt().coerceIn(0, data.length - 1)
            playOffset = offset

            isPlaying = true
            playbackThread = Thread {
                try {
                    val buffer = ShortArray(2048)
                    val byteBuffer = ByteArray(8192)
                    var pos = startSample
                    val totalSamples = data.length
                    val ch0 = data.data[0]
                    val ch1 = if (data.channels > 1) data.data[1] else data.data[0]

                    while (isPlaying && pos < totalSamples) {
                        var bufPos = 0
                        var bytePos = 0
                        while (bufPos < buffer.size && pos < totalSamples) {
                            val s0 = (ch0[pos] * Short.MAX_VALUE).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                            val s1 = (ch1[pos] * Short.MAX_VALUE).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                            buffer[bufPos++] = s0.toShort()
                            buffer[bufPos++] = s1.toShort()
                            pos++
                        }
                        if (bufPos > 0) {
                            val byteBuf = ByteArray(bufPos * 2)
                            for (i in 0 until bufPos) {
                                byteBuf[i * 2] = (buffer[i].toInt() and 0xFF).toByte()
                                byteBuf[i * 2 + 1] = (buffer[i].toInt() shr 8).toByte()
                            }
                            line.write(byteBuf, 0, byteBuf.size)
                        }
                    }
                } catch (e: Exception) {
                    if (e !is InterruptedException) {
                        DebugLog.log("Hitsound playback error: ${e.message}")
                    }
                } finally {
                    line.drain()
                    line.stop()
                    line.close()
                    isPlaying = false
                }
            }
            playbackThread!!.isDaemon = true
            playbackThread!!.start()
        } catch (e: Exception) {
            DebugLog.log("Failed to start hitsound playback: ${e.message}")
        }
    }
}
