package com.adoktl.ui.components

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin

/**
 * Material 3 Expressive polygon presets inspired by `MaterialShapes` (Cookie / Clover / Sunny / Flower).
 */
enum class ExpressiveShapeKind {
    COOKIE_12,
    CLOVER_4,
    COOKIE_9,
    SUNNY,
    COOKIE_6,
    FLOWER,
    COOKIE_4
}

/**
 * Morphing shape that smoothly interpolates and rotates between [ExpressiveShapeKind] entries,
 * matching RikkaHub's interactive Material 3 Expressive badge morphing.
 */
class ExpressiveMorphShape(
    private val position: Float,
    private val extraRotationDeg: Float = 0f
) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val kinds = ExpressiveShapeKind.entries
        val segment = floor(position).toInt()
        val fromKind = kinds[segment.mod(kinds.size)]
        val toKind = kinds[(segment + 1).mod(kinds.size)]
        val progress = (position - segment).coerceIn(-0.35f, 1.35f)
        val rotationRad = ((position * 90f + extraRotationDeg) * (PI / 180.0)).toFloat()
        return buildPolarOutline(size) { theta ->
            val r0 = sampleExpressiveRadius(fromKind, theta)
            val r1 = sampleExpressiveRadius(toKind, theta)
            val r = (r0 + (r1 - r0) * progress).coerceIn(0.24f, 0.495f)
            r to (theta + rotationRad)
        }
    }
}

class ExpressiveStaticShape(
    private val kind: ExpressiveShapeKind,
    private val rotationDeg: Float = 0f
) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val rotationRad = (rotationDeg * (PI / 180.0)).toFloat()
        return buildPolarOutline(size) { theta ->
            sampleExpressiveRadius(kind, theta) to (theta + rotationRad)
        }
    }
}

private inline fun buildPolarOutline(
    size: Size,
    crossinline radiusAndAngle: (theta: Float) -> Pair<Float, Float>
): Outline {
    val samples = 96
    val cx = size.width * 0.5f
    val cy = size.height * 0.5f
    val step = (2.0 * PI / samples).toFloat()
    val path = Path()
    for (i in 0 until samples) {
        val theta = i * step
        val (r, a) = radiusAndAngle(theta)
        val x = cx + size.width * r * cos(a)
        val y = cy + size.height * r * sin(a)
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
    return Outline.Generic(path)
}

private fun sampleExpressiveRadius(kind: ExpressiveShapeKind, theta: Float): Float = when (kind) {
    ExpressiveShapeKind.COOKIE_12 -> 0.445f + 0.045f * cos(12f * theta)
    ExpressiveShapeKind.CLOVER_4 -> 0.405f + 0.075f * cos(4f * theta) + 0.015f * cos(8f * theta)
    ExpressiveShapeKind.COOKIE_9 -> 0.438f + 0.052f * cos(9f * theta)
    ExpressiveShapeKind.SUNNY -> 0.425f + 0.064f * cos(8f * theta)
    ExpressiveShapeKind.COOKIE_6 -> 0.425f + 0.065f * cos(6f * theta)
    ExpressiveShapeKind.FLOWER -> 0.405f + 0.076f * cos(5f * theta) + 0.012f * cos(10f * theta)
    ExpressiveShapeKind.COOKIE_4 -> 0.422f + 0.065f * cos(4f * theta)
}
