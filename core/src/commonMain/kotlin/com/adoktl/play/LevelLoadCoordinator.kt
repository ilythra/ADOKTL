package com.adoktl.play

import com.adoktl.level.LevelData
import com.adoktl.util.DebugLog
import com.adoktl.util.runParallelWorkers

/**
 * Shared cross-platform level loading orchestration used identically by Desktop and Android:
 * computes audio/hitsound sync timing and runs music decoding, hitsound loading + multithreaded
 * synthesis, and texture probing concurrently across background workers.
 */
object LevelLoadCoordinator {

    fun computeSyncTiming(level: LevelData, chart: Chart): Pair<Double, Double> {
        val settings = level.settings
        val separate = isEnabled(settings.separateCountdownTime, true)
        val countdown = (settings.countdownTicks.takeIf { it > 0 } ?: 4) *
            (60.0 / (settings.bpm.takeIf { it > 0 } ?: 100.0))
        val musicStartDelay = if (separate) countdown else 0.0
        val hitTimeOrigin = chart.timeOrigin()
        return musicStartDelay to hitTimeOrigin
    }

    fun collectNeededHitsoundTypes(hitEvents: List<HitSoundEvent>): Set<String> {
        val out = HashSet<String>(8)
        for (e in hitEvents) out.add(e.type)
        return out
    }

    fun <P> runParallelMediaAndProbe(
        needProbe: Boolean,
        musicLabel: String,
        isCancelled: () -> Boolean,
        loadMusic: () -> Unit,
        loadAndSynthesizeHitsounds: () -> Unit,
        probeTextures: () -> P?
    ): P? {
        var probeResult: P? = null
        var hitErr: Throwable? = null
        var probeErr: Throwable? = null
        val workers = if (needProbe) 3 else 2

        runParallelWorkers(workers) { idx ->
            if (isCancelled()) return@runParallelWorkers
            when (idx) {
                0 -> {
                    try {
                        loadMusic()
                    } catch (t: Throwable) {
                        DebugLog.log("Music load error ($musicLabel): ${t.message}")
                    }
                }
                1 -> {
                    try {
                        loadAndSynthesizeHitsounds()
                    } catch (t: Throwable) {
                        hitErr = t
                    }
                }
                2 -> {
                    try {
                        probeResult = probeTextures()
                    } catch (t: Throwable) {
                        probeErr = t
                    }
                }
            }
        }

        hitErr?.let { throw it }
        probeErr?.let { throw it }
        return probeResult
    }
}
