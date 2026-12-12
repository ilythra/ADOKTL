package com.adoktl.platform.desktop.audio

import com.adoktl.play.HitSoundEvent
import com.adoktl.util.DebugLog
import org.lwjgl.BufferUtils
import org.lwjgl.stb.STBVorbis
import org.lwjgl.system.MemoryUtil
import java.io.ByteArrayInputStream
import java.io.File
import javax.sound.sampled.*
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToLong

private const val SAMPLE_RATE_HZ = 44100.0
private const val MIXER_BUFFER_FRAMES = 2048 // ~46 ms ring buffer for tight seek/sync latency
private const val MIXER_CHUNK_FRAMES = 256   // ~5.8 ms mix chunk

/**
 * Desktop audio: unified sample-accurate [SourceDataLine] PCM mixer for music + hitsounds,
 * WAV/OGG decoding, and live hitsound pool fallback.
 */
class GameAudio {

    private var musicBytes: ByteArray? = null
    private var musicFrames: Int = 0
    private var musicVolume = 1.0

    var hasMusic: Boolean = false
        private set

    private val soundCache = HashMap<String, ClipPool>()
    private val soundPcmCache = HashMap<String, ByteArray>()

    private var hitTrackBytes: ByteArray? = null
    private var hitTrackFrames: Int = 0
    var hasHitTrack: Boolean = false
        private set

    // Unified single-stream mixer state (guarantees 0-sample drift between music and hitsounds)
    private val mixerLock = Any()
    private val lineWriteLock = Any()
    private var mixerLine: SourceDataLine? = null
    private var mixerThread: Thread? = null
    @Volatile private var mixerRunning = false
    @Volatile private var mixerActive = false
    @Volatile var hitsoundEnabled: Boolean = true

    private var musicStartDelayFrames: Long = 0L
    private var hitOriginFrames: Long = 0L
    private var anchorElapsedFrames: Long = 0L
    private var anchorLineFrame: Long = 0L
    private var maxReportedElapsedFrames: Long = 0L
    private var pausedElapsedSeconds: Double = 0.0
    private var nextMixFrame: Long = 0L
    @Volatile private var mixGeneration: Long = 0L

    fun loadMusic(path: String?, pitchPercent: Double = 100.0, volumePercent: Double = 100.0) {
        disposeMusic()
        if (path.isNullOrBlank()) return
        val file = File(path)
        if (!file.exists()) {
            DebugLog.log("Music not found: $path")
            return
        }
        try {
            val bytes = file.readBytes()
            val pcm = decode(bytes, file.extension.lowercase(), max(0.1, pitchPercent / 100.0))
            musicBytes = pcm
            musicFrames = pcm.size / 4
            musicVolume = (volumePercent / 100.0).coerceIn(0.0, 1.0)
            hasMusic = musicFrames > 0
            DebugLog.log("Music loaded: $path ($musicFrames frames @44.1k)")
        } catch (e: Exception) {
            DebugLog.log("Failed to load music: ${e.message}")
            hasMusic = false
        }
    }

    fun configureSync(musicDelaySeconds: Double, hitTimeOriginSeconds: Double) {
        synchronized(mixerLock) {
            musicStartDelayFrames = (musicDelaySeconds * SAMPLE_RATE_HZ).roundToLong()
            hitOriginFrames = (hitTimeOriginSeconds * SAMPLE_RATE_HZ).roundToLong()
        }
    }

    fun startUnifiedAt(elapsedSeconds: Double) {
        if (!hasMusic && !hasHitTrack) return
        ensureMixerLine()
        synchronized(lineWriteLock) {
            synchronized(mixerLock) {
                val line = mixerLine ?: return
                mixGeneration++
                mixerActive = false
                line.stop()
                line.flush()
                val startFrame = (elapsedSeconds * SAMPLE_RATE_HZ).roundToLong()
                anchorElapsedFrames = startFrame
                maxReportedElapsedFrames = startFrame
                nextMixFrame = startFrame
                anchorLineFrame = line.longFramePosition
                pausedElapsedSeconds = elapsedSeconds
                mixerActive = true
                line.start()
            }
        }
    }

    fun pauseUnified() {
        synchronized(lineWriteLock) {
            synchronized(mixerLock) {
                val line = mixerLine
                if (mixerActive && line != null) {
                    val played = (line.longFramePosition - anchorLineFrame).coerceAtLeast(0L)
                    pausedElapsedSeconds = (anchorElapsedFrames + played) / SAMPLE_RATE_HZ
                }
                mixerActive = false
                mixGeneration++
                try {
                    line?.stop()
                    line?.flush()
                } catch (_: Exception) {
                }
            }
        }
    }

    fun resumeUnified() {
        startUnifiedAt(pausedElapsedSeconds)
    }

    fun stopUnified() {
        synchronized(lineWriteLock) {
            synchronized(mixerLock) {
                mixerActive = false
                mixGeneration++
                pausedElapsedSeconds = 0.0
                anchorElapsedFrames = 0L
                maxReportedElapsedFrames = 0L
                nextMixFrame = 0L
                try {
                    mixerLine?.stop()
                    mixerLine?.flush()
                } catch (_: Exception) {
                }
            }
        }
    }

    fun isUnifiedRunning(): Boolean = mixerActive && mixerLine != null

    /**
     * Hardware-accurate unified playback elapsed time in seconds, or null if mixer isn't active
     * or hardware audio consumption has not yet begun for the current stream generation.
     */
    fun unifiedElapsedSeconds(): Double? {
        synchronized(mixerLock) {
            val line = mixerLine ?: return null
            if (!mixerActive) return null
            val played = line.longFramePosition - anchorLineFrame
            if (played <= 0L) return null
            val currentFrames = anchorElapsedFrames + played
            if (currentFrames > maxReportedElapsedFrames) {
                maxReportedElapsedFrames = currentFrames
            }
            return maxReportedElapsedFrames / SAMPLE_RATE_HZ
        }
    }

    fun musicDurationSeconds(): Double = musicFrames / SAMPLE_RATE_HZ

    fun hitTrackDurationSeconds(): Double = hitTrackFrames / SAMPLE_RATE_HZ

    fun setMusicVolume(percent: Double) {
        musicVolume = (percent / 100.0).coerceIn(0.0, 1.0)
    }

    private fun ensureMixerLine() {
        synchronized(mixerLock) {
            if (mixerLine != null && mixerRunning) return
            try {
                val format = AudioFormat(SAMPLE_RATE_HZ.toFloat(), 16, 2, true, false)
                val info = DataLine.Info(SourceDataLine::class.java, format)
                val line = AudioSystem.getLine(info) as SourceDataLine
                line.open(format, MIXER_BUFFER_FRAMES * 4)
                mixerLine = line
                mixerRunning = true
                mixerThread = Thread({ runMixerLoop() }, "ADOKTL-AudioMixer").apply {
                    isDaemon = true
                    priority = Thread.MAX_PRIORITY
                    start()
                }
            } catch (e: Exception) {
                DebugLog.log("Failed to open SourceDataLine mixer: ${e.message}")
            }
        }
    }

    private fun runMixerLoop() {
        val buf = ByteArray(MIXER_CHUNK_FRAMES * 4)
        while (mixerRunning) {
            val line: SourceDataLine?
            val isActive: Boolean
            val gen: Long
            var frameCursor: Long
            val mDelay: Long
            val hOrigin: Long
            val mPcm: ByteArray?
            val mLen: Int
            val hPcm: ByteArray?
            val hLen: Int
            val mVol: Float
            val useHits: Boolean

            synchronized(mixerLock) {
                line = mixerLine
                isActive = mixerActive
                gen = mixGeneration
                frameCursor = nextMixFrame
                mDelay = musicStartDelayFrames
                hOrigin = hitOriginFrames
                mPcm = musicBytes
                mLen = musicFrames
                hPcm = if (hitsoundEnabled) hitTrackBytes else null
                hLen = if (hitsoundEnabled) hitTrackFrames else 0
                mVol = musicVolume.toFloat()
                useHits = hitsoundEnabled && hPcm != null
            }

            if (!isActive || line == null) {
                try {
                    Thread.sleep(5)
                } catch (_: InterruptedException) {
                }
                continue
            }

            if (line.available() < buf.size) {
                try {
                    Thread.sleep(2)
                } catch (_: InterruptedException) {
                }
                continue
            }

            // Fill chunk sample-for-sample with shared frame index (0.000 ms skew)
            mixPcmChunk(
                outBuf = buf,
                chunkFrames = MIXER_CHUNK_FRAMES,
                startGlobalFrame = frameCursor,
                musicDelayFrames = mDelay,
                hitOriginFrames = hOrigin,
                musicPcm = mPcm,
                musicFrames = mLen,
                musicVolume = mVol,
                hitPcm = if (useHits) hPcm else null,
                hitFrames = if (useHits) hLen else 0
            )

            synchronized(lineWriteLock) {
                val stillValid = synchronized(mixerLock) {
                    mixGeneration == gen && mixerActive && mixerLine === line
                }
                if (stillValid) {
                    try {
                        line.write(buf, 0, buf.size)
                        synchronized(mixerLock) {
                            if (mixGeneration == gen && mixerActive) {
                                nextMixFrame = frameCursor + MIXER_CHUNK_FRAMES
                            }
                        }
                    } catch (_: Exception) {
                    }
                }
            }
        }
    }

    internal fun mixPcmChunk(
        outBuf: ByteArray,
        chunkFrames: Int,
        startGlobalFrame: Long,
        musicDelayFrames: Long,
        hitOriginFrames: Long,
        musicPcm: ByteArray?,
        musicFrames: Int,
        musicVolume: Float,
        hitPcm: ByteArray?,
        hitFrames: Int
    ) {
        var out = 0
        for (i in 0 until chunkFrames) {
            val g = startGlobalFrame + i
            var l = 0f
            var r = 0f

            val mf = g - musicDelayFrames
            if (musicPcm != null && mf in 0L until musicFrames.toLong()) {
                val off = mf.toInt() * 4
                l += readShort(musicPcm, off) * musicVolume
                r += readShort(musicPcm, off + 2) * musicVolume
            }

            val hf = g - hitOriginFrames
            if (hitPcm != null && hf in 0L until hitFrames.toLong()) {
                val off = hf.toInt() * 4
                l += readShort(hitPcm, off)
                r += readShort(hitPcm, off + 2)
            }

            val li = l.toInt().coerceIn(-32768, 32767)
            val ri = r.toInt().coerceIn(-32768, 32767)
            outBuf[out] = (li and 0xFF).toByte()
            outBuf[out + 1] = ((li shr 8) and 0xFF).toByte()
            outBuf[out + 2] = (ri and 0xFF).toByte()
            outBuf[out + 3] = ((ri shr 8) and 0xFF).toByte()
            out += 4
        }
    }

    fun extractWaveformPeaks(buckets: Int = 640): FloatArray {
        val pcm = musicBytes ?: return FloatArray(0)
        val totalFrames = pcm.size / 4
        if (totalFrames <= 0 || buckets <= 0) return FloatArray(0)
        val count = min(buckets, totalFrames)
        val peaks = FloatArray(count)
        var globalMax = 1e-6f
        for (b in 0 until count) {
            val f0 = (b.toLong() * totalFrames / count).toInt()
            val f1 = ((b + 1L) * totalFrames / count).toInt().coerceAtMost(totalFrames)
            val step = max(1, (f1 - f0) / 64)
            var peak = 0f
            var f = f0
            while (f < f1) {
                val off = f * 4
                val l = kotlin.math.abs(readShort(pcm, off) / 32768f)
                val r = kotlin.math.abs(readShort(pcm, off + 2) / 32768f)
                val m = max(l, r)
                if (m > peak) peak = m
                f += step
            }
            peaks[b] = peak
            if (peak > globalMax) globalMax = peak
        }
        val inv = 1f / globalMax
        for (i in peaks.indices) peaks[i] = (peaks[i] * inv).coerceIn(0f, 1f)
        return peaks
    }

    fun stopMusic() {
        stopUnified()
    }

    fun loadHitsounds(directory: File) {
        if (!directory.isDirectory) return
        for (file in directory.listFiles() ?: return) {
            if (!file.isFile) continue
            val ext = file.extension.lowercase()
            if (ext != "wav" && ext != "ogg") continue
            try {
                loadHitsound(file.nameWithoutExtension, file.readBytes(), ext)
            } catch (e: Exception) {
                DebugLog.log("Failed to load hitsound ${file.name}: ${e.message}")
            }
        }
    }

    fun loadBundledHitsounds() {
        for (name in BUNDLED_HITSOUNDS) {
            if (soundCache.containsKey(name)) continue
            try {
                val stream = GameAudio::class.java.getResourceAsStream("/sounds/$name.wav") ?: continue
                val bytes = stream.use { it.readBytes() }
                loadHitsound(name, bytes, "wav")
            } catch (e: Exception) {
                DebugLog.log("Failed to load bundled hitsound $name: ${e.message}")
            }
        }
    }

    private fun loadHitsound(name: String, bytes: ByteArray, extension: String) {
        val pcm = decode(bytes, extension, 1.0)
        soundCache[name] = ClipPool(pcm, 4) { createClip(it) }
        soundPcmCache[name] = pcm
    }

    /**
     * Synthesizes the entire hitsound track at load time, then applies the
     * reference's linked-stereo envelope limiter. This avoids per-hit clipping
     * and avoids spawning many Clips during playback.
     */
    fun synthesizeHitsounds(
        events: List<HitSoundEvent>,
        totalDuration: Double,
        isCancelled: () -> Boolean = { false },
        onProgress: (processed: Int, total: Int) -> Unit = { _, _ -> }
    ): Boolean {
        disposeHitTrack()
        if (events.isEmpty()) {
            onProgress(0, 0)
            return false
        }
        val sampleRate = 44100
        val maxHitFrames = events.maxOfOrNull { event ->
            (soundPcmCache[soundKey(event.type)]?.size ?: 0) / 4
        } ?: 0
        if (maxHitFrames <= 0) {
            onProgress(events.size, events.size)
            return false
        }
        val bufferFrames = ((totalDuration + maxHitFrames / sampleRate.toDouble() + 1.0) * sampleRate)
            .toInt().coerceAtLeast(sampleRate)
        val left = FloatArray(bufferFrames)
        val right = FloatArray(bufferFrames)
        var processed = 0
        val reportStep = max(1, events.size / 100)
        onProgress(0, events.size)
        for (event in events) {
            if (isCancelled()) return false
            val pcm = soundPcmCache[soundKey(event.type)] ?: continue
            val frames = pcm.size / 4
            val start = (event.time * sampleRate).toInt()
            if (start < 0) continue
            val len = min(frames, bufferFrames - start)
            if (len <= 0) continue
            val gain = event.volume.toFloat()
            var src = 0
            for (i in 0 until len) {
                val l = readShort(pcm, src) / 32768f
                val r = readShort(pcm, src + 2) / 32768f
                left[start + i] += l * gain
                right[start + i] += r * gain
                src += 4
            }
            processed++
            if (processed % reportStep == 0) {
                onProgress(processed, events.size)
            }
        }
        if (isCancelled()) return false
        onProgress(events.size, events.size)
        limitBuffer(left, right, bufferFrames, sampleRate)
        if (isCancelled()) return false
        val bytes = ByteArray(bufferFrames * 4)
        var out = 0
        for (i in 0 until bufferFrames) {
            writeShort(bytes, out, left[i])
            writeShort(bytes, out + 2, right[i])
            out += 4
        }
        if (isCancelled()) return false
        hitTrackBytes = bytes
        hitTrackFrames = bufferFrames
        hasHitTrack = true
        return true
    }

    private fun soundKey(type: String): String {
        val direct = when (type) {
            "Kick" -> "sndKick"
            "KickHouse" -> "sndKickHouse"
            "KickChroma" -> "sndKickChroma"
            "KickRupture" -> "sndKickRupture"
            "Snare" -> "sndSnareAcoustic2"
            "SnareHouse" -> "sndSnareHouse"
            "SnareVapor" -> "sndSnareVapor"
            "Clap", "ClapHit" -> "sndClapHit"
            "ClapHitEcho" -> "sndClapHitEcho"
            "Hat" -> "sndHat"
            "HatHouse" -> "sndHatHouse"
            "Chuck" -> "sndChuck"
            "Hammer" -> "sndHammer"
            "Shaker" -> "sndShaker"
            "ShakerLoud" -> "sndShakerLoud"
            "Sidestick" -> "sndSidestick"
            "Stick" -> "sndStick"
            "ReverbClack" -> "sndReverbClack"
            "ReverbClap" -> "sndReverbClap"
            "Squareshot" -> "sndSquareshot"
            "FireTile" -> "sndFireTile"
            "IceTile" -> "sndIceTile"
            "PowerUp" -> "sndPowerUp"
            "PowerDown" -> "sndPowerDown"
            "VehiclePositive" -> "sndVehiclePositive"
            "VehicleNegative" -> "sndVehicleNegative"
            "Sizzle" -> "sndSizzle"
            else -> type
        }
        return if (soundPcmCache.containsKey(direct)) direct else "snd$type"
    }

    private fun readShort(bytes: ByteArray, offset: Int): Int {
        val lo = bytes[offset].toInt() and 0xFF
        val hi = bytes[offset + 1].toInt()
        return (hi shl 8) or lo
    }

    private fun writeShort(bytes: ByteArray, offset: Int, value: Float) {
        val sample = (value.coerceIn(-1f, 1f) * 32767f).toInt()
        bytes[offset] = (sample and 0xFF).toByte()
        bytes[offset + 1] = ((sample shr 8) and 0xFF).toByte()
    }

    private fun limitBuffer(left: FloatArray, right: FloatArray, length: Int, sampleRate: Int, threshold: Float = 0.9f) {
        val attack = 1.0 - kotlin.math.exp(-1.0 / max(1, (sampleRate * 0.002).toInt()))
        val release = 1.0 - kotlin.math.exp(-1.0 / max(1, (sampleRate * 0.080).toInt()))
        var env = 0.0
        for (i in 0 until length) {
            val l = left[i]
            val r = right[i]
            val a = max(kotlin.math.abs(l), kotlin.math.abs(r))
            env = if (a > env) env + (a - env) * attack else env + (a - env) * release
            if (env > threshold) {
                val g = (threshold / env).toFloat()
                left[i] = l * g
                right[i] = r * g
            }
        }
    }

    private fun disposeHitTrack() {
        synchronized(mixerLock) {
            hitTrackBytes = null
            hitTrackFrames = 0
            hasHitTrack = false
        }
    }

    fun playHitsound(type: String, volume: Double) {
        val pool = soundCache[type]
            ?: soundCache["snd$type"]
            ?: soundCache[type.replaceFirstChar { it.uppercase() }]
            ?: soundCache["sndKick"]
            ?: return
        pool.play((volume.coerceIn(0.0, 2.0)).toFloat())
    }

    fun dispose() {
        mixerRunning = false
        mixerActive = false
        mixerThread?.interrupt()
        try { mixerThread?.join(300) } catch (_: Exception) {}
        mixerThread = null
        synchronized(mixerLock) {
            try { mixerLine?.stop(); mixerLine?.flush(); mixerLine?.close() } catch (_: Exception) {}
            mixerLine = null
        }
        disposeMusic()
        disposeHitTrack()
        for (pool in soundCache.values) {
            pool.closeAll()
        }
        soundCache.clear()
        soundPcmCache.clear()
    }

    private fun disposeMusic() {
        synchronized(mixerLock) {
            musicBytes = null
            musicFrames = 0
            hasMusic = false
        }
    }

    private fun createClip(pcm: ByteArray): Clip {
        val format = AudioFormat(44100f, 16, 2, true, false)
        val info = DataLine.Info(Clip::class.java, format)
        val clip = AudioSystem.getLine(info) as Clip
        clip.open(format, pcm, 0, pcm.size)
        return clip
    }

    private fun applyVolume(clip: Clip, volume: Double) {
        try {
            if (clip.isControlSupported(FloatControl.Type.MASTER_GAIN)) {
                val control = clip.getControl(FloatControl.Type.MASTER_GAIN) as FloatControl
                val db = if (volume <= 0.0001) control.minimum else (20.0 * kotlin.math.log10(volume)).toFloat()
                control.value = db.coerceIn(control.minimum, control.maximum)
            }
        } catch (_: Exception) {
        }
    }

    /** Decode OGG/WAV to 44.1 kHz stereo 16-bit PCM, optionally pitch-shifted. */
    private fun decode(bytes: ByteArray, extension: String, speed: Double): ByteArray {
        val decoded = when (extension) {
            "ogg" -> decodeOgg(bytes)
            else -> decodeWav(bytes)
        }
        return toStereo44k(decoded.samples, decoded.channels, decoded.sampleRate, speed)
    }

    private data class Pcm(val samples: ShortArray, val channels: Int, val sampleRate: Int)

    private fun decodeOgg(bytes: ByteArray): Pcm {
        val mem = MemoryUtil.memAlloc(bytes.size)
        try {
            mem.put(bytes).flip()
            val channels = BufferUtils.createIntBuffer(1)
            val rate = BufferUtils.createIntBuffer(1)
            val samples = STBVorbis.stb_vorbis_decode_memory(mem, channels, rate)
                ?: throw IllegalStateException("stb_vorbis decode failed")
            try {
                val frames = samples.remaining()
                val arr = ShortArray(frames)
                samples.get(arr)
                return Pcm(arr, channels.get(0), rate.get(0))
            } finally {
                MemoryUtil.memFree(samples)
            }
        } finally {
            MemoryUtil.memFree(mem)
        }
    }

    private fun decodeWav(bytes: ByteArray): Pcm {
        val input = AudioSystem.getAudioInputStream(ByteArrayInputStream(bytes))
        val base = input.format
        val target = AudioFormat(
            AudioFormat.Encoding.PCM_SIGNED,
            base.sampleRate,
            16,
            base.channels,
            base.channels * 2,
            base.sampleRate,
            false
        )
        val converted = AudioSystem.getAudioInputStream(target, input)
        val pcm = converted.readBytes()
        val shorts = ShortArray(pcm.size / 2)
        var i = 0
        while (i < shorts.size) {
            val lo = pcm[i * 2].toInt() and 0xFF
            val hi = pcm[i * 2 + 1].toInt()
            shorts[i] = ((hi shl 8) or lo).toShort()
            i++
        }
        return Pcm(shorts, target.channels, target.sampleRate.toInt())
    }

    private fun toStereo44k(samples: ShortArray, channels: Int, sampleRate: Int, speed: Double): ByteArray {
        val frames = samples.size / max(1, channels)
        val dstRate = 44100.0
        val outFrames = max(1, (frames / speed * dstRate / sampleRate).toInt())
        val out = ShortArray(outFrames * 2)
        val step = speed * sampleRate / dstRate
        for (i in 0 until outFrames) {
            val srcPos = i * step
            val i0 = srcPos.toInt().coerceIn(0, max(0, frames - 1))
            val i1 = min(frames - 1, i0 + 1)
            val frac = srcPos - i0
            val l0 = samples[i0 * channels].toInt()
            val l1 = samples[i1 * channels].toInt()
            val left = l0 + ((l1 - l0) * frac).toInt()
            val right = if (channels >= 2) {
                val r0 = samples[i0 * channels + 1].toInt()
                val r1 = samples[i1 * channels + 1].toInt()
                r0 + ((r1 - r0) * frac).toInt()
            } else left
            out[i * 2] = left.coerceIn(-32768, 32767).toShort()
            out[i * 2 + 1] = right.coerceIn(-32768, 32767).toShort()
        }
        val bytes = ByteArray(out.size * 2)
        for (i in out.indices) {
            bytes[i * 2] = (out[i].toInt() and 0xFF).toByte()
            bytes[i * 2 + 1] = ((out[i].toInt() shr 8) and 0xFF).toByte()
        }
        return bytes
    }

    private class ClipPool(
        private val pcm: ByteArray,
        size: Int,
        factory: (ByteArray) -> Clip
    ) {
        private val clips: List<Clip> = List(size) { factory(pcm) }
        private var cursor = 0

        fun play(volume: Float) {
            val c = clips[cursor]
            cursor = (cursor + 1) % clips.size
            try {
                if (c.isRunning) c.stop()
                c.framePosition = 0
                if (c.isControlSupported(FloatControl.Type.MASTER_GAIN)) {
                    val control = c.getControl(FloatControl.Type.MASTER_GAIN) as FloatControl
                    val db = if (volume <= 0.0001f) control.minimum else (20.0 * kotlin.math.log10(volume.toDouble())).toFloat()
                    control.value = db.coerceIn(control.minimum, control.maximum)
                }
                c.start()
            } catch (_: Exception) {
            }
        }

        fun closeAll() {
            for (clip in clips) {
                try { clip.close() } catch (_: Exception) {}
            }
        }
    }

    companion object {
        private val BUNDLED_HITSOUNDS = listOf(
            "sndChuck", "sndClapHit", "sndClapHitEcho", "sndFireTile", "sndHammer",
            "sndHat", "sndHatHouse", "sndIceTile", "sndKick", "sndKickChroma",
            "sndKickHouse", "sndKickRupture", "sndPowerDown", "sndPowerUp",
            "sndReverbClack", "sndReverbClap", "sndShaker", "sndShakerLoud",
            "sndSidestick", "sndSizzle", "sndSnareAcoustic2", "sndSnareHouse",
            "sndSnareVapor", "sndSquareshot", "sndStick", "sndVehicleNegative",
            "sndVehiclePositive"
        )
    }
}
