package com.adoktl.render

import com.adoktl.math.EasingFunctions
import com.adoktl.math.Vector2
import kotlin.math.*

class ShakeScreen {
    private var fgState = ShakeState()
    private var bgState = ShakeState()
    private var _shakeOffset: Vector2 = Vector2.ZERO

    val shakeOffset: Vector2 get() = _shakeOffset

    fun startShake(
        currentTime: Double,
        strength: Double,
        intensity: Double,
        duration: Double,
        ease: String = "Linear",
        fadeOut: Boolean = false,
        plane: ShakePlane = ShakePlane.FG
    ) {
        val state = when (plane) {
            ShakePlane.FG -> fgState
            ShakePlane.BG -> bgState
        }
        state.active = true
        state.startTime = currentTime
        state.strength = strength
        state.intensity = intensity
        state.duration = duration
        state.ease = ease
        state.fadeOut = fadeOut
        state.vibrato = max(1.0, round(20 * intensity)).toInt()
    }

    fun update(currentTime: Double): Vector2 {
        if (!fgState.active && !bgState.active) {
            _shakeOffset = Vector2.ZERO
            return _shakeOffset
        }

        var offsetX = 0.0
        var offsetY = 0.0

        for (state in listOf(fgState, bgState)) {
            if (!state.active) continue

            val elapsed = currentTime - state.startTime
            var progress = if (state.duration > 0.0) elapsed / state.duration else 1.0
            if (progress >= 1.0) {
                state.active = false
                continue
            }
            if (progress < 0.0) progress = 0.0

            val envelope: Double
            when {
                state.ease == "Linear" -> envelope = 1.0
                state.ease.startsWith("InOut") -> {
                    val t = EasingFunctions.get(state.ease)(progress)
                    envelope = if (t < 0.5) t * 2 else 2 - t * 2
                }
                state.ease.startsWith("Out") -> {
                    val t = EasingFunctions.get(state.ease)(progress)
                    envelope = 1.0 - t
                }
                else -> {
                    envelope = EasingFunctions.get(state.ease)(progress)
                }
            }

            var resultEnvelope = envelope
            if (state.fadeOut) {
                resultEnvelope *= (1.0 - progress)
            }

            val amp = state.strength * resultEnvelope
            val vibrato = state.vibrato
            val phase = progress * vibrato * PI * 2
            val seed = state.startTime * 1000.0

            offsetX += amp * sin(phase * 1.3 + seed * 0.1)
            offsetY += amp * sin(phase * 0.7 + seed * 0.3 + 1.2)
        }

        _shakeOffset = Vector2(offsetX, offsetY)
        return _shakeOffset
    }

    fun stop() {
        fgState.active = false
        bgState.active = false
        _shakeOffset = Vector2.ZERO
    }
}

enum class ShakePlane { FG, BG }

class ShakeState {
    var active: Boolean = false
    var startTime: Double = 0.0
    var duration: Double = 0.0
    var strength: Double = 0.0
    var intensity: Double = 0.0
    var fadeOut: Boolean = false
    var ease: String = "Linear"
    var vibrato: Int = 0
}
