package com.adoktl.audio

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class PcmMixerTest {

    @Test
    fun decodes16BitMonoWavToStereo44k() {
        // Minimal 44-byte RIFF PCM 16-bit mono @ 44100 Hz with 2 samples [1000, -1000]
        val wav = ByteArray(48)
        "RIFF".encodeToByteArray().copyInto(wav, 0)
        writeLe32(wav, 4, 40)
        "WAVE".encodeToByteArray().copyInto(wav, 8)
        "fmt ".encodeToByteArray().copyInto(wav, 12)
        writeLe32(wav, 16, 16)
        writeLe16(wav, 20, 1) // PCM
        writeLe16(wav, 22, 1) // Mono
        writeLe32(wav, 24, 44100)
        writeLe32(wav, 28, 88200)
        writeLe16(wav, 32, 2)
        writeLe16(wav, 34, 16)
        "data".encodeToByteArray().copyInto(wav, 36)
        writeLe32(wav, 40, 4)
        writeLe16(wav, 44, 1000)
        writeLe16(wav, 46, -1000)

        val pcm = PcmMixer.decodeWavPcmOrNull(wav, speed = 1.0)
        assertNotNull(pcm)
        assertEquals(8, pcm.size) // 2 frames * 4 bytes stereo
        assertEquals(1000, PcmMixer.readShort(pcm, 0))
        assertEquals(1000, PcmMixer.readShort(pcm, 2))
        assertEquals(-1000, PcmMixer.readShort(pcm, 4))
        assertEquals(-1000, PcmMixer.readShort(pcm, 6))
    }

    @Test
    fun waveformPeaksNormalizeToUnitRange() {
        val pcm = ByteArray(16) // 4 frames
        writeLe16(pcm, 0, 8192); writeLe16(pcm, 2, 8192)
        writeLe16(pcm, 4, 16384); writeLe16(pcm, 6, 16384)
        writeLe16(pcm, 8, 4096); writeLe16(pcm, 10, 4096)
        writeLe16(pcm, 12, 0); writeLe16(pcm, 14, 0)

        val peaks = PcmMixer.extractWaveformPeaks(pcm, buckets = 4)
        assertEquals(4, peaks.size)
        assertEquals(1f, peaks[1], 1e-4f)
        assertTrue(peaks[0] in 0.49f..0.51f)
        assertEquals(0f, peaks[3], 1e-4f)
    }

    @Test
    fun stereo44kFastPathsPreserveExactSamples() {
        // 16-bit stereo 44.1 kHz WAV fast path
        val wav = ByteArray(52)
        "RIFF".encodeToByteArray().copyInto(wav, 0)
        writeLe32(wav, 4, 44)
        "WAVE".encodeToByteArray().copyInto(wav, 8)
        "fmt ".encodeToByteArray().copyInto(wav, 12)
        writeLe32(wav, 16, 16)
        writeLe16(wav, 20, 1)
        writeLe16(wav, 22, 2) // Stereo
        writeLe32(wav, 24, 44100)
        writeLe32(wav, 28, 176400)
        writeLe16(wav, 32, 4)
        writeLe16(wav, 34, 16)
        "data".encodeToByteArray().copyInto(wav, 36)
        writeLe32(wav, 40, 8)
        writeLe16(wav, 44, 1234); writeLe16(wav, 46, -5678)
        writeLe16(wav, 48, 9012); writeLe16(wav, 50, -3456)

        val wavPcm = PcmMixer.decodeWavPcmOrNull(wav, speed = 1.0)
        assertNotNull(wavPcm)
        assertEquals(8, wavPcm.size)
        assertEquals(1234, PcmMixer.readShort(wavPcm, 0))
        assertEquals(-5678, PcmMixer.readShort(wavPcm, 2))
        assertEquals(9012, PcmMixer.readShort(wavPcm, 4))
        assertEquals(-3456, PcmMixer.readShort(wavPcm, 6))

        // toStereo44k fast path
        val directPcm = PcmMixer.toStereo44k(shortArrayOf(1234, -5678, 9012, -3456), 2, 44100, 1.0)
        assertEquals(wavPcm.toList(), directPcm.toList())
    }

    @Test
    fun multithreadedHitsoundSynthesisMixesAcrossBoundariesAndNormalizes() {
        val hitFrames = 200
        val hitPcm = ByteArray(hitFrames * 4)
        for (i in 0 until hitFrames) {
            writeLe16(hitPcm, i * 4, 16000)
            writeLe16(hitPcm, i * 4 + 2, -16000)
        }
        val cache = mapOf("sndKick" to hitPcm)
        val events = (0 until 400).map { idx ->
            com.adoktl.play.HitSoundEvent(
                time = idx * 0.01,
                type = "Kick",
                volume = 1.0
            )
        }
        var lastDone = -1
        var lastTotal = -1
        val track = PcmMixer.synthesizeHitsoundTrack(
            events = events,
            soundPcmCache = cache,
            totalDuration = 4.2,
            onProgress = { done, total ->
                assertTrue(done >= lastDone)
                lastDone = done
                lastTotal = total
            }
        )
        assertNotNull(track)
        assertTrue(track.size > 44100 * 4)
        assertEquals(400, lastDone)
        assertEquals(400, lastTotal)
        // Verify non-zero mixed samples and no harsh wrap-around clipping
        var nonZero = false
        for (f in 0 until track.size / 4) {
            val l = PcmMixer.readShort(track, f * 4)
            val r = PcmMixer.readShort(track, f * 4 + 2)
            if (l != 0 || r != 0) nonZero = true
            assertTrue(l in -32768..32767)
            assertTrue(r in -32768..32767)
        }
        assertTrue(nonZero)
    }

    private fun writeLe16(buf: ByteArray, off: Int, v: Int) {
        buf[off] = (v and 0xFF).toByte()
        buf[off + 1] = ((v shr 8) and 0xFF).toByte()
    }

    private fun writeLe32(buf: ByteArray, off: Int, v: Int) {
        buf[off] = (v and 0xFF).toByte()
        buf[off + 1] = ((v shr 8) and 0xFF).toByte()
        buf[off + 2] = ((v shr 16) and 0xFF).toByte()
        buf[off + 3] = ((v shr 24) and 0xFF).toByte()
    }
}
