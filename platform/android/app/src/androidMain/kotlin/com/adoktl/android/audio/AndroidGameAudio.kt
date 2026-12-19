package com.adoktl.android.audio

import android.content.Context
import android.content.res.AssetManager
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import com.adoktl.audio.PcmMixer
import com.adoktl.play.HitSoundEvent
import com.adoktl.resources.ResourcePackManager
import com.adoktl.util.DebugLog
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToLong

private const val MIXER_CHUNK_FRAMES = 512

/**
 * Android unified [AudioTrack] PCM mixer + [MediaCodec] OGG/MP3/WAV/M4A/FLAC decoder
 * sharing [PcmMixer] sample-accurate mixing with Desktop.
 */
class AndroidGameAudio {

    private var musicBytes: ByteArray? = null
    private var musicFrames: Int = 0
    private var musicVolume = 1.0

    var hasMusic: Boolean = false
        private set

    private val soundPcmCache = HashMap<String, ByteArray>()

    private var hitTrackBytes: ByteArray? = null
    private var hitTrackFrames: Int = 0
    var hasHitTrack: Boolean = false
        private set

    private val mixerLock = Any()
    private val trackWriteLock = Any()
    private var audioTrack: AudioTrack? = null
    private var mixerThread: Thread? = null
    @Volatile private var mixerRunning = false
    @Volatile private var mixerActive = false
    @Volatile var hitsoundEnabled: Boolean = true

    private var musicStartDelayFrames: Long = 0L
    private var hitOriginFrames: Long = 0L
    private var anchorElapsedFrames: Long = 0L
    private var anchorTrackHeadFrames: Long = 0L
    private var lastRawHeadPos: Long = 0L
    private var wrapOffsetFrames: Long = 0L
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
            val speed = max(0.1, pitchPercent / 100.0)
            val pcm = if (file.extension.equals("wav", ignoreCase = true)) {
                PcmMixer.decodeWavPcmOrNull(file.readBytes(), speed) ?: decodeViaMediaCodec(file = file, speed = speed)
            } else {
                decodeViaMediaCodec(file = file, speed = speed)
            }
            musicBytes = pcm
            musicFrames = pcm.size / 4
            musicVolume = (volumePercent / 100.0).coerceIn(0.0, 1.0)
            hasMusic = musicFrames > 0
            DebugLog.log("Android music loaded: ${file.name} ($musicFrames frames @44.1k)")
        } catch (e: Exception) {
            DebugLog.log("Failed to load Android music: ${e.message}")
            hasMusic = false
        }
    }

    fun loadMusicFromUri(
        context: Context,
        uri: Uri,
        displayName: String,
        pitchPercent: Double = 100.0,
        volumePercent: Double = 100.0
    ) {
        disposeMusic()
        try {
            val speed = max(0.1, pitchPercent / 100.0)
            val isWav = displayName.substringAfterLast('.', "").equals("wav", ignoreCase = true)
            val pcm = if (isWav) {
                val wavBytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                (wavBytes?.let { PcmMixer.decodeWavPcmOrNull(it, speed) })
                    ?: decodeViaMediaCodec(context = context, uri = uri, nameForError = displayName, speed = speed)
            } else {
                decodeViaMediaCodec(context = context, uri = uri, nameForError = displayName, speed = speed)
            }
            musicBytes = pcm
            musicFrames = pcm.size / 4
            musicVolume = (volumePercent / 100.0).coerceIn(0.0, 1.0)
            hasMusic = musicFrames > 0
            DebugLog.log("Android music loaded from URI: $displayName ($musicFrames frames @44.1k)")
        } catch (e: Exception) {
            DebugLog.log("Failed to load Android music URI: ${e.message}")
            hasMusic = false
        }
    }

    fun configureSync(musicDelaySeconds: Double, hitTimeOriginSeconds: Double) {
        synchronized(mixerLock) {
            musicStartDelayFrames = (musicDelaySeconds * PcmMixer.SAMPLE_RATE_HZ).roundToLong()
            hitOriginFrames = (hitTimeOriginSeconds * PcmMixer.SAMPLE_RATE_HZ).roundToLong()
        }
    }

    fun startUnifiedAt(elapsedSeconds: Double) {
        if (!hasMusic && !hasHitTrack) return
        ensureAudioTrack()
        synchronized(trackWriteLock) {
            synchronized(mixerLock) {
                val track = audioTrack ?: return
                mixGeneration++
                mixerActive = false
                try {
                    track.pause()
                    track.flush()
                } catch (_: Exception) {
                }
                val startFrame = (elapsedSeconds * PcmMixer.SAMPLE_RATE_HZ).roundToLong()
                anchorElapsedFrames = startFrame
                maxReportedElapsedFrames = startFrame
                nextMixFrame = startFrame
                anchorTrackHeadFrames = readUnwrappedHeadPosLocked(track)
                pausedElapsedSeconds = elapsedSeconds
                mixerActive = true
                try {
                    track.play()
                } catch (_: Exception) {
                }
            }
        }
    }

    fun pauseUnified() {
        synchronized(trackWriteLock) {
            synchronized(mixerLock) {
                val track = audioTrack
                if (mixerActive && track != null) {
                    val played = (readUnwrappedHeadPosLocked(track) - anchorTrackHeadFrames).coerceAtLeast(0L)
                    pausedElapsedSeconds = (anchorElapsedFrames + played) / PcmMixer.SAMPLE_RATE_HZ
                }
                mixerActive = false
                mixGeneration++
                try {
                    track?.pause()
                    track?.flush()
                } catch (_: Exception) {
                }
            }
        }
    }

    fun resumeUnified() {
        startUnifiedAt(pausedElapsedSeconds)
    }

    fun stopUnified() {
        synchronized(trackWriteLock) {
            synchronized(mixerLock) {
                mixerActive = false
                mixGeneration++
                pausedElapsedSeconds = 0.0
                anchorElapsedFrames = 0L
                maxReportedElapsedFrames = 0L
                nextMixFrame = 0L
                try {
                    audioTrack?.pause()
                    audioTrack?.flush()
                } catch (_: Exception) {
                }
            }
        }
    }

    fun isUnifiedRunning(): Boolean = mixerActive && audioTrack != null

    fun unifiedElapsedSeconds(): Double? {
        synchronized(mixerLock) {
            val track = audioTrack ?: return null
            if (!mixerActive) return null
            val played = readUnwrappedHeadPosLocked(track) - anchorTrackHeadFrames
            if (played <= 0L) return null
            val currentFrames = anchorElapsedFrames + played
            if (currentFrames > maxReportedElapsedFrames) {
                maxReportedElapsedFrames = currentFrames
            }
            return maxReportedElapsedFrames / PcmMixer.SAMPLE_RATE_HZ
        }
    }

    fun musicDurationSeconds(): Double = musicFrames / PcmMixer.SAMPLE_RATE_HZ

    fun hitTrackDurationSeconds(): Double = hitTrackFrames / PcmMixer.SAMPLE_RATE_HZ

    fun extractWaveformPeaks(buckets: Int = 640): FloatArray =
        PcmMixer.extractWaveformPeaks(musicBytes, buckets)

    fun loadBundledHitsounds(assets: AssetManager, neededTypes: Set<String>? = null) {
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

        val toLoad = targetNames.filter { !soundPcmCache.containsKey(it) }
        if (toLoad.isEmpty()) return

        for (name in toLoad) {
            try {
                val bytes = ResourcePackManager.openAssetBytes("sounds/$name.wav")
                    ?: assets.open("sounds/$name.wav").use { it.readBytes() }
                val pcm = PcmMixer.decodeWavPcmOrNull(bytes, 1.0)
                if (pcm != null && pcm.isNotEmpty()) {
                    soundPcmCache[name] = pcm
                }
            } catch (e: Exception) {
                DebugLog.log("Failed to load bundled hitsound $name: ${e.message}")
            }
        }
    }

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
        synchronized(mixerLock) {
            hitTrackBytes = bytes
            hitTrackFrames = bytes.size / 4
            hasHitTrack = true
        }
        return true
    }

    fun dispose() {
        mixerRunning = false
        mixerActive = false
        mixerThread?.interrupt()
        try { mixerThread?.join(300) } catch (_: Exception) {}
        mixerThread = null
        synchronized(mixerLock) {
            try {
                audioTrack?.pause()
                audioTrack?.flush()
                audioTrack?.release()
            } catch (_: Exception) {
            }
            audioTrack = null
        }
        disposeMusic()
        disposeHitTrack()
        soundPcmCache.clear()
    }

    private fun disposeMusic() {
        synchronized(mixerLock) {
            musicBytes = null
            musicFrames = 0
            hasMusic = false
        }
    }

    private fun disposeHitTrack() {
        synchronized(mixerLock) {
            hitTrackBytes = null
            hitTrackFrames = 0
            hasHitTrack = false
        }
    }

    private fun ensureAudioTrack() {
        synchronized(mixerLock) {
            if (audioTrack != null && mixerRunning) return
            val minBuf = AudioTrack.getMinBufferSize(
                PcmMixer.SAMPLE_RATE_INT,
                AudioFormat.CHANNEL_OUT_STEREO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(MIXER_CHUNK_FRAMES * 4 * 4)
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                .build()
            val fmt = AudioFormat.Builder()
                .setSampleRate(PcmMixer.SAMPLE_RATE_INT)
                .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .build()
            val track = AudioTrack.Builder()
                .setAudioAttributes(attrs)
                .setAudioFormat(fmt)
                .setBufferSizeInBytes(minBuf)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
            audioTrack = track
            lastRawHeadPos = 0L
            wrapOffsetFrames = 0L
            mixerRunning = true
            mixerThread = Thread({ runMixerLoop() }, "ADOKTL-AndroidAudio").apply {
                isDaemon = true
                priority = Thread.MAX_PRIORITY
                start()
            }
        }
    }

    private fun readUnwrappedHeadPosLocked(track: AudioTrack): Long {
        val raw = track.playbackHeadPosition.toLong() and 0xFFFFFFFFL
        if (raw < lastRawHeadPos && (lastRawHeadPos - raw) > (1L shl 31)) {
            wrapOffsetFrames += (1L shl 32)
        }
        lastRawHeadPos = raw
        return wrapOffsetFrames + raw
    }

    private fun runMixerLoop() {
        val buf = ByteArray(MIXER_CHUNK_FRAMES * 4)
        while (mixerRunning) {
            val track: AudioTrack?
            val isActive: Boolean
            val gen: Long
            val frameCursor: Long
            val mDelay: Long
            val hOrigin: Long
            val mPcm: ByteArray?
            val mLen: Int
            val hPcm: ByteArray?
            val hLen: Int
            val mVol: Float
            val useHits: Boolean

            synchronized(mixerLock) {
                track = audioTrack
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

            if (!isActive || track == null) {
                try { Thread.sleep(5) } catch (_: InterruptedException) {}
                continue
            }

            PcmMixer.mixPcmChunk(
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

            synchronized(trackWriteLock) {
                val stillValid = synchronized(mixerLock) {
                    mixGeneration == gen && mixerActive && audioTrack === track
                }
                if (stillValid) {
                    try {
                        val written = track.write(buf, 0, buf.size, AudioTrack.WRITE_BLOCKING)
                        if (written > 0) {
                            synchronized(mixerLock) {
                                if (mixGeneration == gen && mixerActive) {
                                    nextMixFrame = frameCursor + (written / 4)
                                }
                            }
                        }
                    } catch (_: Exception) {
                    }
                }
            }
        }
    }

    private fun decodeViaMediaCodec(
        file: File? = null,
        context: Context? = null,
        uri: Uri? = null,
        nameForError: String = file?.name ?: uri?.toString() ?: "audio",
        speed: Double
    ): ByteArray {
        val extractor = MediaExtractor()
        if (file != null) {
            extractor.setDataSource(file.absolutePath)
        } else if (context != null && uri != null) {
            extractor.setDataSource(context, uri, null)
        } else {
            extractor.release()
            throw IllegalArgumentException("Missing audio source")
        }
        var trackIndex = -1
        var format: MediaFormat? = null
        for (i in 0 until extractor.trackCount) {
            val fmt = extractor.getTrackFormat(i)
            val mime = fmt.getString(MediaFormat.KEY_MIME) ?: continue
            if (mime.startsWith("audio/")) {
                trackIndex = i
                format = fmt
                break
            }
        }
        val audioFmt = format ?: run {
            extractor.release()
            throw IllegalStateException("No audio track found in $nameForError")
        }
        extractor.selectTrack(trackIndex)

        val mime = audioFmt.getString(MediaFormat.KEY_MIME)!!
        var sampleRate = audioFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
        var channels = audioFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
        var pcmEncoding = if (audioFmt.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
            audioFmt.getInteger(MediaFormat.KEY_PCM_ENCODING)
        } else {
            AudioFormat.ENCODING_PCM_16BIT
        }
        val estDurationUs = if (audioFmt.containsKey(MediaFormat.KEY_DURATION)) {
            audioFmt.getLong(MediaFormat.KEY_DURATION)
        } else {
            0L
        }
        val bytesPerSample = if (pcmEncoding == AudioFormat.ENCODING_PCM_FLOAT) 4 else 2
        val estimatedBytes = if (estDurationUs > 0L && sampleRate > 0 && channels > 0) {
            val secs = estDurationUs / 1_000_000.0
            val est = (secs * sampleRate * channels * bytesPerSample).toLong()
            est.coerceIn(256L * 1024L, 64L * 1024L * 1024L).toInt()
        } else {
            256 * 1024
        }
        val pcmOut = ByteArrayOutputStream(estimatedBytes)
        var scratch = ByteArray(32 * 1024)

        val codec = MediaCodec.createDecoderByType(mime)
        try {
            codec.configure(audioFmt, null, null, 0)
            codec.start()

            val info = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            while (!outputDone) {
                var madeProgress = false
                if (!inputDone) {
                    val inIdx = codec.dequeueInputBuffer(0)
                    if (inIdx >= 0) {
                        val inBuf = codec.getInputBuffer(inIdx)!!
                        val sampleSize = extractor.readSampleData(inBuf, 0)
                        if (sampleSize < 0) {
                            codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            codec.queueInputBuffer(inIdx, 0, sampleSize, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                        madeProgress = true
                    }
                }

                val outIdx = codec.dequeueOutputBuffer(info, if (madeProgress) 0L else 2_000L)
                when {
                    outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val outFmt = codec.outputFormat
                        if (outFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                            sampleRate = outFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        }
                        if (outFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                            channels = outFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                        }
                        if (outFmt.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
                            pcmEncoding = outFmt.getInteger(MediaFormat.KEY_PCM_ENCODING)
                        }
                    }
                    outIdx >= 0 -> {
                        val outBuf = codec.getOutputBuffer(outIdx)
                        if (outBuf != null && info.size > 0) {
                            outBuf.position(info.offset)
                            outBuf.limit(info.offset + info.size)
                            if (scratch.size < info.size) {
                                scratch = ByteArray(info.size)
                            }
                            outBuf.get(scratch, 0, info.size)
                            pcmOut.write(scratch, 0, info.size)
                        }
                        codec.releaseOutputBuffer(outIdx, false)
                        if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            outputDone = true
                        }
                    }
                }
            }
        } finally {
            try { codec.stop() } catch (_: Exception) {}
            try { codec.release() } catch (_: Exception) {}
            try { extractor.release() } catch (_: Exception) {}
        }

        val rawBytes = pcmOut.toByteArray()
        if (sampleRate == PcmMixer.SAMPLE_RATE_INT &&
            channels == 2 &&
            pcmEncoding == AudioFormat.ENCODING_PCM_16BIT &&
            abs(speed - 1.0) < 1e-4
        ) {
            return rawBytes
        }
        val shorts = when (pcmEncoding) {
            AudioFormat.ENCODING_PCM_FLOAT -> {
                val floatBuf = java.nio.ByteBuffer.wrap(rawBytes).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer()
                val arr = ShortArray(floatBuf.remaining())
                for (i in arr.indices) {
                    val sample = floatBuf.get().coerceIn(-1f, 1f)
                    arr[i] = (sample * 32767f).toInt().toShort()
                }
                arr
            }
            else -> {
                val shortBuf = java.nio.ByteBuffer.wrap(rawBytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                ShortArray(shortBuf.remaining()).also { shortBuf.get(it) }
            }
        }
        return PcmMixer.toStereo44k(shorts, max(1, channels), max(8000, sampleRate), speed)
    }
}
