package com.adoktl.ui

import kotlin.math.max
import kotlin.math.min

/**
 * Computes the device's landscape aspect ratio (`width / height`) so non-fullscreen
 * stages preserve natural widescreen proportions on both portrait and desktop displays.
 */
fun landscapeScreenAspect(
    screenWidth: Int,
    screenHeight: Int,
    fallback: Float = 16f / 9f
): Float {
    if (screenWidth <= 0 || screenHeight <= 0) return fallback
    val w = max(screenWidth, screenHeight).toFloat()
    val h = min(screenWidth, screenHeight).toFloat()
    return (w / h).coerceIn(1.2f, 2.5f)
}

/**
 * Fits an active render stage inside `[containerWidth] x [containerHeight]` preserving
 * `[targetAspect]`, leaving outer space to be filled with solid black bars.
 */
fun fitStageToAspect(
    containerWidth: Float,
    containerHeight: Float,
    targetAspect: Float
): Pair<Float, Float> {
    if (containerWidth <= 0f || containerHeight <= 0f) return 0f to 0f
    val aspect = targetAspect.coerceIn(0.5f, 4f)
    return if (containerWidth / containerHeight >= aspect) {
        (containerHeight * aspect) to containerHeight
    } else {
        containerWidth to (containerWidth / aspect)
    }
}
