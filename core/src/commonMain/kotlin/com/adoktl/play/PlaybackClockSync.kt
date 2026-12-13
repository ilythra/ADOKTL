package com.adoktl.play

import kotlin.math.min

data class ClockSyncResult(
    val elapsed: Double,
    val updatedStartNanos: Long
)

/**
 * Resolves playback elapsed time against the hardware audio clock while guaranteeing
 * monotonic non-decreasing playback progress during uninterrupted playback so audio
 * driver stalls or hardware frame-counter jitter never snap the timeline backward.
 */
fun resolvePlaybackElapsed(
    nowNanos: Long,
    startNanos: Long,
    lastAudioStartNanos: Long,
    lastPlayingElapsed: Double,
    hwElapsed: Double?,
    audioRunning: Boolean
): ClockSyncResult {
    val wall = (nowNanos - startNanos) / 1_000_000_000.0
    var newStart = startNanos
    var elapsed = wall

    if (hwElapsed != null && audioRunning) {
        val withinStartupGrace = (nowNanos - lastAudioStartNanos) < 90_000_000L
        if (!withinStartupGrace || hwElapsed > wall) {
            val diff = hwElapsed - wall
            if (diff > 0.045) {
                // Audio clock ran ahead (e.g. render hitch): catch visual clock forward to audio.
                newStart = nowNanos - (hwElapsed * 1_000_000_000.0).toLong()
                elapsed = hwElapsed
            } else if (diff < -0.045) {
                // Hardware counter lagged/stalled: gently slow convergence without jumping backward.
                val nudgeSec = min(0.012, (-diff) * 0.08)
                newStart += (nudgeSec * 1_000_000_000.0).toLong()
                elapsed = (nowNanos - newStart) / 1_000_000_000.0
            } else {
                // Gentle PLL toward hardware audio frame counter preserves silky trail motion.
                newStart -= (diff * 0.12 * 1_000_000_000.0).toLong()
                elapsed = (nowNanos - newStart) / 1_000_000_000.0
            }
        }
    }

    if (elapsed < lastPlayingElapsed) {
        elapsed = lastPlayingElapsed
        val floorStart = nowNanos - (lastPlayingElapsed * 1_000_000_000.0).toLong()
        if (newStart > floorStart) newStart = floorStart
    }
    return ClockSyncResult(elapsed = elapsed, updatedStartNanos = newStart)
}
