package com.adoktl.audio

import com.adoktl.play.HitSoundEvent
import kotlin.math.abs
import kotlin.math.exp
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
        val maxHitFrames = events.maxOfOrNull { event ->
            (soundPcmCache[resolveSoundKey(event.type, soundPcmCache)]?.size ?: 0) / 4
        } ?: 0
        if (maxHitFrames <= 0) {
            onProgress(events.size, events.size)
            return null
        }
        val bufferFrames = ((totalDuration + maxHitFrames / SAMPLE_RATE_HZ + 1.0) * SAMPLE_RATE_HZ)
            .toInt().coerceAtLeast(SAMPLE_RATE_INT)
        val left = FloatArray(bufferFrames)
        val right = FloatArray(bufferFrames)
        var processed = 0
        val reportStep = max(1, events.size / 100)
        onProgress(0, events.size)
        for (event in events) {
            if (isCancelled()) return null
            val pcm = soundPcmCache[resolveSoundKey(event.type, soundPcmCache)] ?: continue
            val frames = pcm.size / 4
            val start = (event.time * SAMPLE_RATE_INT).toInt()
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
        if (isCancelled()) return null
        onProgress(events.size, events.size)
        limitBuffer(left, right, bufferFrames, SAMPLE_RATE_INT)
        if (isCancelled()) return null
        val bytes = ByteArray(bufferFrames * 4)
        var out = 0
        for (i in 0 until bufferFrames) {
            writeShort(bytes, out, left[i])
            writeShort(bytes, out + 2, right[i])
            out += 4
        }
        if (isCancelled()) return null
        return bytes
    }

    fun toStereo44k(samples: ShortArray, channels: Int, sampleRate: Int, speed: Double): ByteArray {
        val safeChannels = max(1, channels)
        val frames = samples.size / safeChannels
        if (frames <= 0 || sampleRate <= 0) return ByteArray(0)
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

    private fun limitBuffer(left: FloatArray, right: FloatArray, length: Int, sampleRate: Int, threshold: Float = 0.9f) {
        val attack = 1.0 - exp(-1.0 / max(1, (sampleRate * 0.002).toInt()))
        val release = 1.0 - exp(-1.0 / max(1, (sampleRate * 0.080).toInt()))
        var env = 0.0
        for (i in 0 until length) {
            val l = left[i]
            val r = right[i]
            val a = max(abs(l), abs(r))
            env = if (a > env) env + (a - env) * attack else env + (a - env) * release
            if (env > threshold) {
                val g = (threshold / env).toFloat()
                left[i] = l * g
                right[i] = r * g
            }
        }
    }
}
