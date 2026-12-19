package com.adoktl.platform.desktop.audio

import com.adoktl.audio.PcmMixer
import com.adoktl.play.HitSoundEvent
import com.adoktl.resources.ResourcePackManager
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
        PcmMixer.mixPcmChunk(
            outBuf = outBuf,
            chunkFrames = chunkFrames,
            startGlobalFrame = startGlobalFrame,
            musicDelayFrames = musicDelayFrames,
            hitOriginFrames = hitOriginFrames,
            musicPcm = musicPcm,
            musicFrames = musicFrames,
            musicVolume = musicVolume,
            hitPcm = hitPcm,
            hitFrames = hitFrames
        )
    }

    fun extractWaveformPeaks(buckets: Int = 640): FloatArray =
        PcmMixer.extractWaveformPeaks(musicBytes, buckets)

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

    fun loadBundledHitsounds(neededTypes: Set<String>? = null) {
        val targetNames = if (neededTypes != null) {
            val emptyMap = emptyMap<String, ByteArray>()
            val resolved = HashSet<String>()
            for (t in neededTypes) {
                resolved.add(PcmMixer.resolveSoundKey(t, emptyMap))
                resolved.add("snd$t")
                resolved.add(t)
            }
            PcmMixer.BUNDLED_HITSOUNDS.filter { it in resolved }.ifEmpty { listOf("sndKick") }
        } else {
            PcmMixer.BUNDLED_HITSOUNDS
        }

        for (name in targetNames) {
            if (soundCache.containsKey(name)) continue
            try {
                val bytes = ResourcePackManager.openAssetBytes("sounds/$name.wav")
                    ?: GameAudio::class.java.getResourceAsStream("/sounds/$name.wav")?.use { it.readBytes() }
                    ?: continue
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
     * linked-stereo envelope limiter. This avoids per-hit clipping
     * and avoids spawning many Clips during playback.
     */
    fun synthesizeHitsounds(
        events: List<HitSoundEvent>,
        totalDuration: Double,
        isCancelled: () -> Boolean = { false },
        onProgress: (processed: Int, total: Int) -> Unit = { _, _ -> }
    ): Boolean {
        disposeHitTrack()
        val bytes = PcmMixer.synthesizeHitsoundTrack(
            events = events,
            soundPcmCache = soundPcmCache,
            totalDuration = totalDuration,
            isCancelled = isCancelled,
            onProgress = onProgress
        ) ?: return false
        hitTrackBytes = bytes
        hitTrackFrames = bytes.size / 4
        hasHitTrack = true
        return true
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
        if (extension == "ogg") {
            return decodeOggToStereo44k(bytes, speed)
        }
        PcmMixer.decodeWavPcmOrNull(bytes, speed)?.let { return it }
        val decoded = decodeWav(bytes)
        return PcmMixer.toStereo44k(decoded.samples, decoded.channels, decoded.sampleRate, speed)
    }

    private data class Pcm(val samples: ShortArray, val channels: Int, val sampleRate: Int)

    private fun decodeOggToStereo44k(bytes: ByteArray, speed: Double): ByteArray {
        val mem = MemoryUtil.memAlloc(bytes.size)
        try {
            mem.put(bytes).flip()
            val channels = BufferUtils.createIntBuffer(1)
            val rate = BufferUtils.createIntBuffer(1)
            val samples = STBVorbis.stb_vorbis_decode_memory(mem, channels, rate)
                ?: throw IllegalStateException("stb_vorbis decode failed")
            try {
                val ch = channels.get(0)
                val sr = rate.get(0)
                val sampleCount = samples.remaining()
                // Fast zero-copy path: 44.1 kHz stereo at 1.0x speed copies native LE bytes directly.
                if (ch == 2 && sr == PcmMixer.SAMPLE_RATE_INT && kotlin.math.abs(speed - 1.0) < 1e-6) {
                    val byteLen = (sampleCount * 2) and 3.inv()
                    val out = ByteArray(byteLen)
                    MemoryUtil.memByteBuffer(MemoryUtil.memAddress(samples), byteLen).get(out)
                    return out
                }
                val arr = ShortArray(sampleCount)
                samples.get(arr)
                return PcmMixer.toStereo44k(arr, ch, sr, speed)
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
}
