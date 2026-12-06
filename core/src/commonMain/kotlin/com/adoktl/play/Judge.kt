package com.adoktl.play

import kotlin.math.max

enum class HitMargin {
    TooEarly, VeryEarly, EarlyPerfect, Perfect, LatePerfect, VeryLate, TooLate,
    Multipress, FailMiss, FailOverload, Auto, OverPress
}

enum class HitMarginLimit { None, PerfectsOnly, PurePerfectOnly }

enum class JudgeDifficulty { Lenient, Normal, Strict }

data class JudgeConfig(
    val difficulty: JudgeDifficulty = JudgeDifficulty.Normal,
    val mobile: Boolean = false,
    val speedTrial: Double = 1.0,
    val hitMarginCounted: Double = 60.0,
    val hitMarginLimit: HitMarginLimit = HitMarginLimit.None
)

data class MarginBounds(val countedDeg: Double, val perfectDeg: Double, val pureDeg: Double)

object Judge {

    private fun baseTime(difficulty: JudgeDifficulty): Double = when (difficulty) {
        JudgeDifficulty.Lenient -> 0.091
        JudgeDifficulty.Normal -> 0.065
        JudgeDifficulty.Strict -> 0.040
    }

    fun boundaries(bpmTimesSpeed: Double, pitch: Double, marginScale: Double, config: JudgeConfig = JudgeConfig()): MarginBounds {
        val speedTrial = max(config.speedTrial, 0.1)
        val rate = 3.0 * bpmTimesSpeed * pitch
        val countedT = max(if (config.mobile) 0.09 else baseTime(config.difficulty) / speedTrial, 0.025)
        val perfectT = max(if (config.mobile) 0.07 else 0.03 / speedTrial, 0.025)
        val pureT = max(if (config.mobile) 0.05 else 0.02 / speedTrial, 0.025)
        return MarginBounds(
            countedDeg = max(config.hitMarginCounted * marginScale, countedT * rate),
            perfectDeg = max(45.0 * marginScale, perfectT * rate),
            pureDeg = max(30.0 * marginScale, pureT * rate)
        )
    }

    fun marginFromErrorDeg(errorDeg: Double, bounds: MarginBounds): HitMargin {
        if (errorDeg > bounds.countedDeg) return HitMargin.TooLate
        if (errorDeg > bounds.perfectDeg) return HitMargin.VeryLate
        if (errorDeg > bounds.pureDeg) return HitMargin.LatePerfect
        if (errorDeg >= -bounds.pureDeg) return HitMargin.Perfect
        if (errorDeg >= -bounds.perfectDeg) return HitMargin.EarlyPerfect
        if (errorDeg >= -bounds.countedDeg) return HitMargin.VeryEarly
        return HitMargin.TooEarly
    }

    fun marginFromErrorMs(
        errorMs: Double,
        bpmTimesSpeed: Double,
        pitch: Double,
        marginScale: Double,
        config: JudgeConfig = JudgeConfig()
    ): HitMargin {
        val errorDeg = (errorMs / 1000.0) * 3.0 * bpmTimesSpeed * pitch
        return marginFromErrorDeg(errorDeg, boundaries(bpmTimesSpeed, pitch, marginScale, config))
    }

    fun isValidHit(margin: HitMargin, limit: HitMarginLimit = HitMarginLimit.None): Boolean {
        if (margin == HitMargin.Auto) return true
        return when (limit) {
            HitMarginLimit.PerfectsOnly -> margin in HitMargin.EarlyPerfect..HitMargin.LatePerfect
            HitMarginLimit.PurePerfectOnly -> margin == HitMargin.Perfect
            HitMarginLimit.None -> margin in HitMargin.VeryEarly..HitMargin.VeryLate
        }
    }
}
