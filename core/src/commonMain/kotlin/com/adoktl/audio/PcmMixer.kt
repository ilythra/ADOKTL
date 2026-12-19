package com.adoktl.audio

import com.adoktl.play.HitSoundEvent
import com.adoktl.util.MonotonicProgress
import com.adoktl.util.availableParallelism
import com.adoktl.util.runParallelWorkers
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Shared 44.1 kHz 16-bit signed little-endian stereo PCM mixing utilities used by both
 * Desktop (`SourceDataLine`) and Android (`AudioTrack`) unified audio mixers.
 */
object PcmMixer {

    const val SAMPLE_RATE_HZ = 44100.0
    const val SAMPLE_RATE_INT = 44100

    val BUNDLED_HITSOUNDS = listOf(
        "sndChuck", "sndClapHit", "sndClapHitEcho", "sndFireTile", "sndHammer",
        "sndHat", "sndHatHouse", "sndIceTile", "sndKick", "sndKickChroma",
        "sndKickHouse", "sndKickRupture", "sndPowerDown", "sndPowerUp",
        "sndReverbClack", "sndReverbClap", "sndShaker", "sndShakerLoud",
        "sndSidestick", "sndSizzle", "sndSnareAcoustic2", "sndSnareHouse",
        "sndSnareVapor", "sndSquareshot", "sndStick", "sndVehicleNegative",
        "sndVehiclePositive"
    )

    fun readShort(bytes: ByteArray, offset: Int): Int {
        val lo = bytes[offset].toInt() and 0xFF
        val hi = bytes[offset + 1].toInt()
        return (hi shl 8) or lo
    }

    fun writeShort(bytes: ByteArray, offset: Int, value: Float) {
        val sample = (value.coerceIn(-1f, 1f) * 32767f).toInt()
        bytes[offset] = (sample and 0xFF).toByte()
        bytes[offset + 1] = ((sample shr 8) and 0xFF).toByte()
    }

    fun mixPcmChunk(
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

    fun extractWaveformPeaks(pcm: ByteArray?, buckets: Int = 640): FloatArray {
        val bytes = pcm ?: return FloatArray(0)
        val totalFrames = bytes.size / 4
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
                val l = abs(readShort(bytes, off) / 32768f)
                val r = abs(readShort(bytes, off + 2) / 32768f)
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

    fun resolveSoundKey(type: String, soundPcmCache: Map<String, ByteArray>): String {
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

    private class DecodedHitFloat(
        val frames: Int,
        val left: FloatArray,
        val right: FloatArray
    )

    private fun decodeHitToFloat(pcm: ByteArray): DecodedHitFloat {
        val frames = pcm.size / 4
        val left = FloatArray(frames)
        val right = FloatArray(frames)
        var off = 0
        for (i in 0 until frames) {
            left[i] = readShort(pcm, off) / 32768f
            right[i] = readShort(pcm, off + 2) / 32768f
            off += 4
        }
        return DecodedHitFloat(frames, left, right)
    }

    private fun softClip(x: Float): Float {
        val absX = abs(x)
        if (absX < 0.5f) return x
        if (absX < 1.5f) return x * (1f - x * x / 3f)
        return if (x < 0f) -1f else 1f
    }

    /**
     * Multithreaded hitsound track synthesizer modeled on ADOJAS HitsoundManager:
     * pre-decodes unique hit buffers to float once, mixes across CPU cores over
     * disjoint output-frame slices (lock-free, zero duplicate large buffers), then
     * normalizes peak headroom and packs 16-bit stereo PCM in parallel.
     */
    fun synthesizeHitsoundTrack(
        events: List<HitSoundEvent>,
        soundPcmCache: Map<String, ByteArray>,
        totalDuration: Double,
        isCancelled: () -> Boolean = { false },
        onProgress: (processed: Int, total: Int) -> Unit = { _, _ -> }
    ): ByteArray? {
        if (events.isEmpty()) {
            onProgress(0, 0)
            return null
        }

        val decodedHits = HashMap<String, DecodedHitFloat>()
        val keyResolveCache = HashMap<String, String>()
        var maxHitFrames = 0

        val eventStarts = IntArray(events.size)
        val eventHits = arrayOfNulls<DecodedHitFloat>(events.size)
        val eventGains = FloatArray(events.size)
        var validCount = 0

        for (event in events) {
            if (isCancelled()) return null
            if (event.time < 0.0) continue
            val resolvedKey = keyResolveCache.getOrPut(event.type) {
                resolveSoundKey(event.type, soundPcmCache)
            }
            val hitFloat = decodedHits[resolvedKey] ?: run {
                val pcm = soundPcmCache[resolvedKey] ?: return@run null
                if (pcm.size < 4) return@run null
                decodeHitToFloat(pcm).also { decodedHits[resolvedKey] = it }
            } ?: continue
            val start = (event.time * SAMPLE_RATE_INT).toInt()
            if (start < 0) continue
            if (hitFloat.frames > maxHitFrames) maxHitFrames = hitFloat.frames
            eventStarts[validCount] = start
            eventHits[validCount] = hitFloat
            eventGains[validCount] = event.volume.toFloat()
            validCount++
        }

        if (maxHitFrames <= 0 || validCount == 0) {
            onProgress(events.size, events.size)
            return null
        }

        val bufferFrames = ((totalDuration + maxHitFrames / SAMPLE_RATE_HZ + 1.0) * SAMPLE_RATE_HZ)
            .toInt().coerceAtLeast(SAMPLE_RATE_INT)
        val left = FloatArray(bufferFrames)
        val right = FloatArray(bufferFrames)

        val workerCount = if (validCount >= 64 && bufferFrames >= 8192) {
            availableParallelism().coerceIn(1, 8)
        } else {
            1
        }

        val progress = MonotonicProgress(validCount, onProgress)
        val reportStep = max(1, validCount / 100)
        val workerPeaks = FloatArray(workerCount)
        onProgress(0, validCount)

        runParallelWorkers(workerCount) { w ->
            val rangeStart = ((w.toLong() * bufferFrames) / workerCount).toInt()
            val rangeEnd = (((w + 1L) * bufferFrames) / workerCount).toInt()
            var localPeak = 0f
            var pendingDone = 0

            for (idx in 0 until validCount) {
                if ((idx and 255) == 0 && isCancelled()) return@runParallelWorkers
                val start = eventStarts[idx]
                if (start >= bufferFrames) continue
                val hit = eventHits[idx] ?: continue
                val end = start + hit.frames
                if (end <= rangeStart || start >= rangeEnd) continue

                val mixStart = max(start, rangeStart)
                val mixEnd = min(end, rangeEnd)
                val gain = eventGains[idx]
                val srcL = hit.left
                val srcR = hit.right
                var srcIdx = mixStart - start
                for (dstIdx in mixStart until mixEnd) {
                    val l = left[dstIdx] + srcL[srcIdx] * gain
                    val r = right[dstIdx] + srcR[srcIdx] * gain
                    left[dstIdx] = l
                    right[dstIdx] = r
                    val al = abs(l)
                    val ar = abs(r)
                    if (al > localPeak) localPeak = al
                    if (ar > localPeak) localPeak = ar
                    srcIdx++
                }

                if (start in rangeStart until rangeEnd) {
                    pendingDone++
                    if (pendingDone >= reportStep) {
                        progress.add(pendingDone)
                        pendingDone = 0
                    }
                }
            }
            if (pendingDone > 0) {
                progress.add(pendingDone)
            }
            workerPeaks[w] = localPeak
        }

        if (isCancelled()) return null
        progress.finish()

        var globalPeak = 0f
        for (p in workerPeaks) {
            if (p > globalPeak) globalPeak = p
        }
        val targetHeadroom = 0.9f
        val normGain = if (globalPeak > targetHeadroom) targetHeadroom / globalPeak else 1.0f

        val bytes = ByteArray(bufferFrames * 4)
        runParallelWorkers(workerCount) { w ->
            val rangeStart = ((w.toLong() * bufferFrames) / workerCount).toInt()
            val rangeEnd = (((w + 1L) * bufferFrames) / workerCount).toInt()
            var out = rangeStart * 4
            if (normGain < 1.0f) {
                for (i in rangeStart until rangeEnd) {
                    if ((i and 8191) == 0 && isCancelled()) return@runParallelWorkers
                    val l = softClip(left[i] * normGain)
                    val r = softClip(right[i] * normGain)
                    writeShort(bytes, out, l)
                    writeShort(bytes, out + 2, r)
                    out += 4
                }
            } else {
                for (i in rangeStart until rangeEnd) {
                    if ((i and 8191) == 0 && isCancelled()) return@runParallelWorkers
                    val rawL = left[i]
                    val rawR = right[i]
                    val l = if (abs(rawL) > 0.5f) softClip(rawL) else rawL
                    val r = if (abs(rawR) > 0.5f) softClip(rawR) else rawR
                    writeShort(bytes, out, l)
                    writeShort(bytes, out + 2, r)
                    out += 4
                }
            }
        }
        if (isCancelled()) return null
        return bytes
    }

    fun toStereo44k(samples: ShortArray, channels: Int, sampleRate: Int, speed: Double): ByteArray {
        val safeChannels = max(1, channels)
        val frames = samples.size / safeChannels
        if (frames <= 0 || sampleRate <= 0) return ByteArray(0)
        // Fast path: already 44.1 kHz stereo at 1.0x speed — pack directly with no resampling allocation.
        if (safeChannels == 2 && sampleRate == SAMPLE_RATE_INT && abs(speed - 1.0) < 1e-6) {
            val count = frames * 2
            val bytes = ByteArray(count * 2)
            var i = 0
            var b = 0
            while (i < count) {
                val s = samples[i].toInt()
                bytes[b] = (s and 0xFF).toByte()
                bytes[b + 1] = ((s shr 8) and 0xFF).toByte()
                i++
                b += 2
            }
            return bytes
        }
        val outFrames = max(1, (frames / speed * SAMPLE_RATE_HZ / sampleRate).toInt())
        val out = ShortArray(outFrames * 2)
        val step = speed * sampleRate / SAMPLE_RATE_HZ
        for (i in 0 until outFrames) {
            val srcPos = i * step
            val i0 = srcPos.toInt().coerceIn(0, max(0, frames - 1))
            val i1 = min(frames - 1, i0 + 1)
            val frac = srcPos - i0
            val l0 = samples[i0 * safeChannels].toInt()
            val l1 = samples[i1 * safeChannels].toInt()
            val left = l0 + ((l1 - l0) * frac).toInt()
            val right = if (safeChannels >= 2) {
                val r0 = samples[i0 * safeChannels + 1].toInt()
                val r1 = samples[i1 * safeChannels + 1].toInt()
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

    /** Fast pure-Kotlin RIFF WAVE PCM decoder (8/16/24/32-bit int or 32-bit float). */
    fun decodeWavPcmOrNull(bytes: ByteArray, speed: Double = 1.0): ByteArray? {
        if (bytes.size < 44) return null
        if (bytes[0] != 'R'.code.toByte() || bytes[1] != 'I'.code.toByte() ||
            bytes[2] != 'F'.code.toByte() || bytes[3] != 'F'.code.toByte()
        ) return null
        if (bytes[8] != 'W'.code.toByte() || bytes[9] != 'A'.code.toByte() ||
            bytes[10] != 'V'.code.toByte() || bytes[11] != 'E'.code.toByte()
        ) return null

        fun u16(off: Int): Int = (bytes[off].toInt() and 0xFF) or ((bytes[off + 1].toInt() and 0xFF) shl 8)
        fun u32(off: Int): Int =
            (bytes[off].toInt() and 0xFF) or
                ((bytes[off + 1].toInt() and 0xFF) shl 8) or
                ((bytes[off + 2].toInt() and 0xFF) shl 16) or
                ((bytes[off + 3].toInt() and 0xFF) shl 24)

        var audioFormat = 0
        var channels = 0
        var sampleRate = 0
        var bitsPerSample = 0
        var dataOffset = -1
        var dataSize = 0
        var pos = 12
        while (pos + 8 <= bytes.size) {
            val id0 = bytes[pos]; val id1 = bytes[pos + 1]; val id2 = bytes[pos + 2]; val id3 = bytes[pos + 3]
            val chunkSize = u32(pos + 4).coerceAtLeast(0)
            val bodyStart = pos + 8
            if (bodyStart > bytes.size) break
            val safeSize = min(chunkSize, bytes.size - bodyStart)
            if (id0 == 'f'.code.toByte() && id1 == 'm'.code.toByte() && id2 == 't'.code.toByte() && id3 == ' '.code.toByte()) {
                if (safeSize >= 16) {
                    audioFormat = u16(bodyStart)
                    channels = u16(bodyStart + 2)
                    sampleRate = u32(bodyStart + 4)
                    bitsPerSample = u16(bodyStart + 14)
                }
            } else if (id0 == 'd'.code.toByte() && id1 == 'a'.code.toByte() && id2 == 't'.code.toByte() && id3 == 'a'.code.toByte()) {
                dataOffset = bodyStart
                dataSize = safeSize
                break
            }
            pos = bodyStart + chunkSize + (chunkSize and 1)
        }
        if (dataOffset < 0 || channels <= 0 || sampleRate <= 0) return null
        if (audioFormat != 1 && audioFormat != 3) return null

        val bytesPerSample = bitsPerSample / 8
        if (bytesPerSample <= 0) return null
        // Fast path: already 16-bit signed LE stereo 44.1 kHz at 1.0x speed — single memcpy!
        if (audioFormat == 1 && bitsPerSample == 16 && channels == 2 &&
            sampleRate == SAMPLE_RATE_INT && abs(speed - 1.0) < 1e-6
        ) {
            val aligned = dataSize and 3.inv()
            return if (aligned > 0) bytes.copyOfRange(dataOffset, dataOffset + aligned) else ByteArray(0)
        }
        val sampleCount = dataSize / bytesPerSample
        val shorts = ShortArray(sampleCount)
        when {
            audioFormat == 1 && bitsPerSample == 8 -> {
                for (i in 0 until sampleCount) {
                    val v = (bytes[dataOffset + i].toInt() and 0xFF) - 128
                    shorts[i] = (v shl 8).toShort()
                }
            }
            audioFormat == 1 && bitsPerSample == 16 -> {
                for (i in 0 until sampleCount) {
                    shorts[i] = readShort(bytes, dataOffset + i * 2).toShort()
                }
            }
            audioFormat == 1 && bitsPerSample == 24 -> {
                for (i in 0 until sampleCount) {
                    val p = dataOffset + i * 3
                    val s24 = (bytes[p].toInt() and 0xFF) or
                        ((bytes[p + 1].toInt() and 0xFF) shl 8) or
                        (bytes[p + 2].toInt() shl 16)
                    shorts[i] = (s24 shr 8).coerceIn(-32768, 32767).toShort()
                }
            }
            audioFormat == 3 && bitsPerSample == 32 -> {
                for (i in 0 until sampleCount) {
                    val f = Float.fromBits(u32(dataOffset + i * 4))
                    shorts[i] = (f.coerceIn(-1f, 1f) * 32767f).toInt().toShort()
                }
            }
            else -> return null
        }
        return toStereo44k(shorts, channels, sampleRate, speed)
    }
}
