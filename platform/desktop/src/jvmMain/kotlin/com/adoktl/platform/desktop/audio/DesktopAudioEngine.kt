package com.adoktl.platform.desktop.audio

import com.adoktl.audio.AudioEngine
import com.adoktl.util.DebugLog
import java.io.File
import java.io.BufferedInputStream
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import javax.sound.sampled.*

class DesktopAudioEngine : AudioEngine {
    private var clip: Clip? = null
    private var currentFile: File? = null
    private var _volume: Double = 0.8
    private var _pitch: Double = 1.0
    private var _isPaused: Boolean = false
    private var pausePosition: Int = 0

    override fun loadMusic(path: String) {
        dispose()
        val file = File(path)
        if (!file.exists()) return
        currentFile = file
        try {
            val audioStream = AudioSystem.getAudioInputStream(file)
            val format = audioStream.format
            val info = DataLine.Info(Clip::class.java, format)
            clip = AudioSystem.getLine(info) as Clip
            clip!!.open(audioStream)
            applyVolume()
        } catch (e: Exception) {
            DebugLog.log("Failed to load audio: ${e.message}")
        }
    }

    override fun play() {
        val c = clip ?: return
        c.loop(0)
        c.framePosition = 0
        _isPaused = false
        c.start()
    }

    override fun playScheduled(whenTime: Double, offset: Double) {
        val c = clip ?: return
        val now = System.nanoTime() / 1_000_000_000.0
        val delay = whenTime - now
        if (delay > 0) {
            Thread.sleep((delay * 1000).toLong())
        }
        c.framePosition = (offset * c.format.frameRate).toInt().coerceIn(0, c.frameLength)
        _isPaused = false
        c.start()
    }

    override fun pause() {
        val c = clip ?: return
        if (c.isRunning) {
            pausePosition = c.framePosition
            c.stop()
            _isPaused = true
        }
    }

    override fun resume() {
        val c = clip ?: return
        c.framePosition = pausePosition
        _isPaused = false
        c.start()
    }

    override fun stop() {
        val c = clip ?: return
        c.stop()
        c.framePosition = 0
        _isPaused = false
    }

    override fun seek(position: Double) {
        val c = clip ?: return
        val framePos = (position * c.format.frameRate).toInt().coerceIn(0, c.frameLength)
        c.framePosition = framePos
        if (!_isPaused) {
            pausePosition = framePos
        }
    }

    override val position: Double
        get() = clip?.let { it.framePosition.toDouble() / it.format.frameRate } ?: 0.0
    override val audioTime: Double
        get() = position
    override val duration: Double
        get() = clip?.let { it.frameLength.toDouble() / it.format.frameRate } ?: 0.0
    override var volume: Double
        get() = _volume
        set(value) {
            _volume = value.coerceIn(0.0, 1.0)
            applyVolume()
        }
    override var pitch: Double
        get() = _pitch
        set(value) { _pitch = value }
    override val isPlaying: Boolean
        get() = clip?.isRunning ?: false
    override val isPaused: Boolean
        get() = _isPaused
    override val hasAudio: Boolean
        get() = clip != null && (currentFile?.exists() ?: false)
    override val amplitude: Double
        get() = 0.0

    override fun dispose() {
        clip?.close()
        clip = null
        currentFile = null
    }

    private fun applyVolume() {
        clip?.let { c ->
            if (c.isControlSupported(FloatControl.Type.MASTER_GAIN)) {
                val gainControl = c.getControl(FloatControl.Type.MASTER_GAIN) as FloatControl
                val dB = if (_volume <= 0.0) -80.0 else 20.0 * kotlin.math.log10(_volume)
                gainControl.value = dB.toFloat().coerceIn(gainControl.minimum, gainControl.maximum)
            }
        }
    }
}
