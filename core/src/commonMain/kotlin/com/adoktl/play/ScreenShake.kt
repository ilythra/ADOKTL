package com.adoktl.play

import com.adoktl.math.EasingFunctions
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/** Port of adojas_re_ref `effects/ShakeScreen.ts`. */
class ScreenShake {

    private data class State(
        var active: Boolean = false,
        var startTime: Double = 0.0,
        var duration: Double = 0.0,
        var strength: Double = 0.0,
        var intensity: Double = 0.0,
        var fadeOut: Boolean = false,
        var ease: String = "Linear",
        var vibrato: Int = 0
    )

    private val fg = State()
    private val bg = State()

    fun start(
        currentTime: Double,
        strength: Double,
        intensity: Double,
        duration: Double,
        ease: String,
        fadeOut: Boolean,
        planeBackground: Boolean
    ) {
        val state = if (planeBackground) bg else fg
        state.active = true
        state.startTime = currentTime
        state.strength = strength
        state.intensity = intensity
        state.duration = duration
        state.ease = ease.ifBlank { "Linear" }
        state.fadeOut = fadeOut
        state.vibrato = max(1, (20.0 * intensity).roundToInt())
    }

    fun update(currentTime: Double): Pair<Double, Double> {
        if (!fg.active && !bg.active) return 0.0 to 0.0
        var x = 0.0
        var y = 0.0
        for (state in listOf(fg, bg)) {
            if (!state.active) continue
            val elapsed = currentTime - state.startTime
            var progress = if (state.duration > 0) elapsed / state.duration else 1.0
            if (progress >= 1.0) {
                state.active = false
                continue
            }
            if (progress < 0) progress = 0.0

            val envelope = when {
                state.ease == "Linear" -> 1.0
                state.ease.startsWith("InOut") -> {
                    val t = EasingFunctions.getFriendly(state.ease)(progress)
                    if (t < 0.5) t * 2 else 2 - t * 2
                }
                state.ease.startsWith("Out") -> 1.0 - EasingFunctions.getFriendly(state.ease)(progress)
                else -> EasingFunctions.getFriendly(state.ease)(progress)
            } * if (state.fadeOut) (1.0 - progress) else 1.0

            val amp = state.strength * envelope
            val phase = progress * state.vibrato * PI * 2
            val seed = state.startTime * 1000
            x += amp * sin(phase * 1.3 + seed * 0.1)
            y += amp * sin(phase * 0.7 + seed * 0.3 + 1.2)
        }
        return x to y
    }

    fun reset() {
        fg.active = false
        bg.active = false
    }
}
