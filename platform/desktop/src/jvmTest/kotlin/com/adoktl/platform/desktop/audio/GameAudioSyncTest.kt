package com.adoktl.platform.desktop.audio

import kotlin.math.roundToLong
import kotlin.test.Test
import kotlin.test.assertEquals

class GameAudioSyncTest {

    private fun writeStereoFrame(buf: ByteArray, frameIndex: Int, left: Short, right: Short) {
        val off = frameIndex * 4
        buf[off] = (left.toInt() and 0xFF).toByte()
        buf[off + 1] = ((left.toInt() shr 8) and 0xFF).toByte()
        buf[off + 2] = (right.toInt() and 0xFF).toByte()
        buf[off + 3] = ((right.toInt() shr 8) and 0xFF).toByte()
    }

    private fun readLeft(buf: ByteArray, frameIndex: Int): Int {
        val off = frameIndex * 4
        val lo = buf[off].toInt() and 0xFF
        val hi = buf[off + 1].toInt()
        return (hi shl 8) or lo
    }

    @Test
    fun musicAndHitsoundLandOnExactSameSampleWhenAligned() {
        val audio = GameAudio()
        // 120 BPM, countdownTicks=4 -> musicDelay = 2.0s; straight tile1 at t1 = 1.5s -> hitOrigin = 0.5s.
        val sampleRate = 44100.0
        val musicDelayFrames = (2.0 * sampleRate).roundToLong()
        val hitOriginFrames = (0.5 * sampleRate).roundToLong()

        val musicFrames = 4410
        val musicPcm = ByteArray(musicFrames * 4)
        writeStereoFrame(musicPcm, 0, 5000, 5000)

        val hitTile1Frame = (1.5 * sampleRate).toInt()
        val hitFrames = hitTile1Frame + 100
        val hitPcm = ByteArray(hitFrames * 4)
        writeStereoFrame(hitPcm, hitTile1Frame, 4000, 4000)

        val outBuf = ByteArray(64 * 4)
        audio.mixPcmChunk(
            outBuf = outBuf,
            chunkFrames = 64,
            startGlobalFrame = musicDelayFrames, // elapsed = 2.0s -> both music[0] and hit[t1] fire here
            musicDelayFrames = musicDelayFrames,
            hitOriginFrames = hitOriginFrames,
            musicPcm = musicPcm,
            musicFrames = musicFrames,
            musicVolume = 1.0f,
            hitPcm = hitPcm,
            hitFrames = hitFrames
        )

        // Frame 0 in outBuf must contain exact sum 5000 + 4000 = 9000, and frame 1 must be 0
        assertEquals(9000, readLeft(outBuf, 0))
        assertEquals(0, readLeft(outBuf, 1))
    }
}
