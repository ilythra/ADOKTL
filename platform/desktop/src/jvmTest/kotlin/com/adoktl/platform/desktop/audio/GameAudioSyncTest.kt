package com.adoktl.platform.desktop.audio

import com.adoktl.platform.desktop.session.resolvePlaybackElapsed
import kotlin.math.roundToLong
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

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

    @Test
    fun playbackClockNeverJumpsBackwardWhenHardwareAudioLagsOrStalls() {
        val baseStart = 1_000_000_000_000L
        val audioStart = baseStart
        val lastElapsed = 10.000
        val now = baseStart + 10_020_000_000L // wall = 10.020s

        // Simulate SourceDataLine.longFramePosition stalling/dropping back to 8.0s mid-playback
        val res = resolvePlaybackElapsed(
            nowNanos = now,
            startNanos = baseStart,
            lastAudioStartNanos = audioStart,
            lastPlayingElapsed = lastElapsed,
            hwElapsed = 8.0,
            audioRunning = true
        )
        assertTrue(res.elapsed >= lastElapsed, "Clock must never jump backward on audio lag (was ${res.elapsed})")

        // Simulate 40ms after start/seek (< 90ms startup grace) while hardware audio lags behind wall
        val graceNow = baseStart + 5_040_000_000L
        val graceAudioStart = baseStart + 5_000_000_000L
        val graceRes = resolvePlaybackElapsed(
            nowNanos = graceNow,
            startNanos = baseStart,
            lastAudioStartNanos = graceAudioStart,
            lastPlayingElapsed = 5.020,
            hwElapsed = 4.960,
            audioRunning = true
        )
        assertTrue(graceRes.elapsed >= 5.039, "Startup grace must hold smooth wall clock (was ${graceRes.elapsed})")

        // Simulate audio genuinely ahead after a render stall -> catch forward cleanly
        val aheadRes = resolvePlaybackElapsed(
            nowNanos = now,
            startNanos = baseStart,
            lastAudioStartNanos = audioStart,
            lastPlayingElapsed = lastElapsed,
            hwElapsed = 10.250,
            audioRunning = true
        )
        assertEquals(10.250, aheadRes.elapsed, 1e-4)
    }
}
