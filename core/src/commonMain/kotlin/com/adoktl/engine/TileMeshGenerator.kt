package com.adoktl.engine

import kotlin.math.*

/**
 * Faithful Kotlin port of `src/lib/Geo/mesh_reserve.ts` from adojas_re_ref.
 *
 * Coordinates use the same convention as the reference:
 *  - Output is y-up (the reference negates the SVG y-down coordinates).
 *  - Angles passed to [calculatePoints] are absolute path directions in degrees.
 *  - `calculatePoints` negates the angles internally (direction system).
 */
data class MeshData(
    val vertices: FloatArray,
    val indices: IntArray,
    val colors: FloatArray,
    val uvs: FloatArray = FloatArray(0)
)

object TileMeshGenerator {

    const val TILE_WIDTH = 0.2695
    const val TILE_LENGTH = 0.49
    const val OUTLINE = 0.0125

    private const val BLACK = 0f
    private const val WHITE = 1f

    /**
     * Build a tile mesh. The returned vertex colours encode the track style:
     * `r = 0` = outline/border, `r = 1` = fill. The shader mixes instance
     * background/fill colours by this channel.
     */
    fun generateTileMesh(
        previousAngle: Double,
        currentAngle: Double,
        is999: Boolean,
        trackStyle: String = "Standard"
    ): MeshData {
        val style = trackStyle.ifBlank { "Standard" }

        var adjustedLength = TILE_LENGTH
        // Full-circle turns use the special 3.2 : 2.75 aspect ratio (reference).
        if (abs((currentAngle - previousAngle) % 360.0) < 0.001) {
            adjustedLength = TILE_WIDTH * 3.2 / 2.75
        }

        val expandedWidth = style == "Basic" || style == "Neon" || style == "NeonLight" || style == "Minimal"
        val expandedLength = style == "Basic" || style == "Neon" || style == "NeonLight"
        val styleWidth = TILE_WIDTH + if (expandedWidth) 0.025 else 0.0
        val styleLength = adjustedLength + if (expandedLength) 0.02 else 0.0

        if (is999) return createMidSpinMesh(previousAngle, styleWidth, styleLength, OUTLINE)
        if (style == "Gems") return createGemsMesh(styleWidth, OUTLINE)

        return createStandardMesh(previousAngle, currentAngle, styleLength, styleWidth, OUTLINE)
    }

    fun generateTileMesh(
        previousAngle: Double,
        currentAngle: Double,
        is999: Boolean,
        trackStyle: String,
        color: com.adoktl.math.AdoktlColor,
        bgColor: com.adoktl.math.AdoktlColor
    ): MeshData = generateTileMesh(previousAngle, currentAngle, is999, trackStyle)

    private fun createStandardMesh(
        startAngle: Double,
        endAngle: Double,
        length: Double,
        width: Double,
        outline: Double
    ): MeshData {
        val vertices = ArrayList<Float>()
        val indices = ArrayList<Int>()
        val colors = ArrayList<Float>()
        val uvs = ArrayList<Float>()

        val outerWidth = width + outline
        val outerLength = length + outline
        val outerPoints = calculatePoints(startAngle, endAngle, outerWidth, outerLength, 0.0)
        polygonToMeshCentered(outerPoints, BLACK, vertices, indices, colors, uvs, 0f, 1f)

        val innerWidth = width - outline
        val innerLength = length - outline
        val innerPoints = calculatePoints(startAngle, endAngle, innerWidth, innerLength, 0.0)
        val vInner = ((2.0 * (2.0 * outline)) / max(width + outline, 1e-3)).coerceIn(0.0, 0.5).toFloat()
        polygonToMeshCentered(innerPoints, WHITE, vertices, indices, colors, uvs, vInner, 1f)

        return MeshData(
            vertices.toFloatArray(),
            indices.toIntArray(),
            colors.toFloatArray(),
            uvs.toFloatArray()
        )
    }

    private fun createMidSpinMesh(
        angle: Double,
        width: Double = TILE_WIDTH,
        length: Double = TILE_WIDTH,
        outline: Double = OUTLINE
    ): MeshData {
        val m1 = cos(d2r(angle))
        val m2 = sin(d2r(angle))

        val vertices = ArrayList<Float>()
        val indices = ArrayList<Int>()
        val colors = ArrayList<Float>()
        val uvs = ArrayList<Float>()

        val midX = -m1 * 0.04
        val midY = -m2 * 0.04
        val vInnerMid = ((2.0 * (2.0 * outline)) / max(width + outline, 1e-3)).coerceIn(0.0, 0.5).toFloat()

        fun addVertex(x: Double, y: Double, color: Float, uvY: Float) {
            vertices.add(x.toFloat())
            vertices.add(y.toFloat())
            vertices.add(0f)
            colors.add(color)
            colors.add(color)
            colors.add(color)
            uvs.add(0.5f)
            uvs.add(uvY)
        }

        // Outer body with outline
        var widthi = width + outline
        var lengthi = length + outline
        run {
            val count = vertices.size / 3
            addVertex(midX + lengthi * m1 + widthi * m2, midY + lengthi * m2 - widthi * m1, BLACK, 0f)
            addVertex(midX + lengthi * m1 - widthi * m2, midY + lengthi * m2 + widthi * m1, BLACK, 0f)
            addVertex(midX - widthi * m2, midY + widthi * m1, BLACK, 0f)
            addVertex(midX + widthi * m2, midY - widthi * m1, BLACK, 0f)
            addVertex(midX - widthi * m1, midY - widthi * m2, BLACK, 0f)
            addVertex(midX + widthi * m2, midY - widthi * m1, BLACK, 0f)
            addVertex(midX - widthi * m2, midY + widthi * m1, BLACK, 0f)

            indices.add(count); indices.add(count + 1); indices.add(count + 2)
            indices.add(count + 2); indices.add(count + 3); indices.add(count)
            indices.add(count + 4); indices.add(count + 5); indices.add(count + 6)
        }

        // Inner part (white) with centroid-sorted fan
        widthi -= outline * 2.0
        lengthi -= outline * 2.0
        run {
            val count = vertices.size / 3
            addVertex(midX + lengthi * m1 + widthi * m2, midY + lengthi * m2 - widthi * m1, WHITE, vInnerMid)
            addVertex(midX + lengthi * m1 - widthi * m2, midY + lengthi * m2 + widthi * m1, WHITE, vInnerMid)
            addVertex(midX - widthi * m2, midY + widthi * m1, WHITE, vInnerMid)
            addVertex(midX + widthi * m2, midY - widthi * m1, WHITE, vInnerMid)
            addVertex(midX - widthi * m1, midY - widthi * m2, WHITE, vInnerMid)
            addVertex(midX + widthi * m2, midY - widthi * m1, WHITE, vInnerMid)
            addVertex(midX - widthi * m2, midY + widthi * m1, WHITE, vInnerMid)

            val ring = IntArray(5) { count + it }
            var cx = 0.0
            var cy = 0.0
            for (vi in ring) {
                cx += vertices[vi * 3].toDouble()
                cy += vertices[vi * 3 + 1].toDouble()
            }
            cx /= ring.size
            cy /= ring.size

            val ringPts = ring
                .map { vi -> vi to atan2(vertices[vi * 3 + 1].toDouble() - cy, vertices[vi * 3].toDouble() - cx) }
                .sortedBy { it.second }

            val centerIndex = vertices.size / 3
            addVertex(cx, cy, WHITE, 1f)
            for (i in ringPts.indices) {
                indices.add(centerIndex)
                indices.add(ringPts[i].first)
                indices.add(ringPts[(i + 1) % ringPts.size].first)
            }
        }

        return MeshData(
            vertices.toFloatArray(),
            indices.toIntArray(),
            colors.toFloatArray(),
            uvs.toFloatArray()
        )
    }

    private fun createGemsMesh(width: Double, outline: Double): MeshData {
        val vertices = ArrayList<Float>()
        val indices = ArrayList<Int>()
        val colors = ArrayList<Float>()
        val uvs = ArrayList<Float>()

        val hexRadius = width
        val hexOutlineRadius = hexRadius + outline
        val hexInnerRadius = hexRadius - outline

        val sides = 8
        val step = PI * 2.0 / sides
        val phase = PI / sides

        fun addRing(radius: Double, color: Float): Int {
            val start = vertices.size / 3
            for (i in 0 until sides) {
                val a = step * i + phase
                vertices.add((cos(a) * radius).toFloat())
                vertices.add((sin(a) * radius).toFloat())
                vertices.add(0f)
                colors.add(color)
                colors.add(color)
                colors.add(color)
                uvs.add(0.5f)
                uvs.add(1f)
            }
            return start
        }

        val outerStart = addRing(hexOutlineRadius, BLACK)
        val blackInnerStart = addRing(hexRadius, BLACK)
        val whiteInnerStart = addRing(hexInnerRadius, WHITE)

        // Outer border ring.
        for (i in 0 until sides) {
            val next = (i + 1) % sides
            indices.add(outerStart + i)
            indices.add(blackInnerStart + i)
            indices.add(blackInnerStart + next)
            indices.add(outerStart + i)
            indices.add(blackInnerStart + next)
            indices.add(outerStart + next)
        }
        // Inner border ring.
        for (i in 0 until sides) {
            val next = (i + 1) % sides
            indices.add(blackInnerStart + i)
            indices.add(whiteInnerStart + i)
            indices.add(whiteInnerStart + next)
            indices.add(blackInnerStart + i)
            indices.add(whiteInnerStart + next)
            indices.add(blackInnerStart + next)
        }
        // White centre.
        for (i in 1 until sides - 1) {
            indices.add(whiteInnerStart)
            indices.add(whiteInnerStart + i)
            indices.add(whiteInnerStart + i + 1)
        }

        return MeshData(
            vertices.toFloatArray(),
            indices.toIntArray(),
            colors.toFloatArray(),
            uvs.toFloatArray()
        )
    }

    private fun polygonToMeshCentered(
        points: List<Pair<Double, Double>>,
        color: Float,
        vertices: MutableList<Float>,
        indices: MutableList<Int>,
        colors: MutableList<Float>,
        uvs: MutableList<Float>,
        vEdge: Float,
        vCenter: Float
    ) {
        if (points.size < 3) return
        val start = vertices.size / 3
        vertices.add(0f)
        vertices.add(0f)
        vertices.add(0f)
        colors.add(color)
        colors.add(color)
        colors.add(color)
        uvs.add(0.5f)
        uvs.add(vCenter)

        for ((x, y) in points) {
            vertices.add(x.toFloat())
            vertices.add((-y).toFloat())
            vertices.add(0f)
            colors.add(color)
            colors.add(color)
            colors.add(color)
            uvs.add(0.5f)
            uvs.add(vEdge)
        }
        for (i in points.indices) {
            indices.add(start)
            indices.add(start + 1 + i)
            indices.add(start + 1 + ((i + 1) % points.size))
        }
    }

    // ── Geometry helpers (all angle arguments in degrees) ───────────────────

    fun calculatePoints(
        ang1: Double,
        ang2: Double,
        wid: Double,
        len: Double,
        mr: Double
    ): List<Pair<Double, Double>> {
        val a1 = -ang1
        val a2 = -ang2

        val alpha = min(fmod(a1 - a2, 360.0), fmod(a2 - a1, 360.0))

        val a = if (fmod(a1 - a2, 360.0) > fmod(a2 - a1, 360.0)) {
            doubleArrayOf(fmod(a1, 360.0), fmod(a2, 360.0))
        } else {
            doubleArrayOf(fmod(a2, 360.0), fmod(a1, 360.0))
        }

        val m = a[0] + alpha / 2.0
        val x0 = -f(alpha, wid) * cosDeg(m)
        val y0 = -f(alpha, wid) * sinDeg(m)
        val r0 = abs(f(alpha, wid) * sinDeg(alpha / 2.0) - wid)

        val pts = ArrayList<Pair<Double, Double>>(24)
        pts.add(Pair(-r0 * sinDeg(a[1]) + x0, r0 * cosDeg(a[1]) + y0))
        pts.add(Pair(-wid * sinDeg(a[1]) + len * cosDeg(a[1]), wid * cosDeg(a[1]) + len * sinDeg(a[1])))

        if (mr == 0.0) {
            if (2.0 * atan(wid / len) < d2r(alpha)) {
                pts.add(Pair(wid * sinDeg(a[1]) + len * cosDeg(a[1]), -wid * cosDeg(a[1]) + len * sinDeg(a[1])))
                pts.add(Pair((wid / sinDeg(alpha / 2.0)) * cosDeg(m), (wid / sinDeg(alpha / 2.0)) * sinDeg(m)))
                pts.add(Pair(-wid * sinDeg(a[0]) + len * cosDeg(a[0]), wid * cosDeg(a[0]) + len * sinDeg(a[0])))
            } else {
                pts.add(Pair(
                    (len * cosDeg(a[0]) - wid * sinDeg(a[1])) / cosDeg(alpha),
                    (len * sinDeg(a[0]) + wid * cosDeg(a[1])) / cosDeg(alpha)
                ))
                pts.add(Pair(-wid * sinDeg(a[0]) + len * cosDeg(a[0]), wid * cosDeg(a[0]) + len * sinDeg(a[0])))
                pts.add(Pair(
                    (len * cosDeg(m)) / cosDeg(alpha / 2.0),
                    (len * sinDeg(m)) / cosDeg(alpha / 2.0)
                ))
                pts.add(Pair(wid * sinDeg(a[1]) + len * cosDeg(a[1]), -wid * cosDeg(a[1]) + len * sinDeg(a[1])))
                pts.add(Pair(
                    (len * cosDeg(a[1]) + wid * sinDeg(a[0])) / cosDeg(alpha),
                    (len * sinDeg(a[1]) - wid * cosDeg(a[0])) / cosDeg(alpha)
                ))
            }
            pts.add(Pair(wid * sinDeg(a[0]) + len * cosDeg(a[0]), -wid * cosDeg(a[0]) + len * sinDeg(a[0])))
            pts.add(Pair(r0 * sinDeg(a[0]) + x0, -r0 * cosDeg(a[0]) + y0))

            val arcStart = a[0] - 90.0
            val arcSpan = fmod(arcStart - (a[1] + 90.0), 360.0)
            val arcDir = if (arcSpan > 180.0) 1.0 else -1.0
            return sector(x0, y0, r0, 180.0 - alpha, arcDir, arcStart, 6.0, pts)
        } else {
            pts.add(Pair(wid * sinDeg(a[1]) + len * cosDeg(a[1]), -wid * cosDeg(a[1]) + len * sinDeg(a[1])))
            pts.add(Pair(r0 * sinDeg(a[0]) + x0, -r0 * cosDeg(a[0]) + y0))
            pts.add(Pair(x0 + r0 * cosDeg(a1 + 180.0), y0 + r0 * sinDeg(a1 + 180.0)))
            return pts
        }
    }

    private fun sector(
        cx: Double,
        cy: Double,
        radius: Double,
        angle: Double,
        dir: Double,
        startAngle: Double,
        acc: Double,
        pts: MutableList<Pair<Double, Double>>
    ): List<Pair<Double, Double>> {
        val last = pts.last()
        val ax = cx + radius * cosDeg(startAngle)
        val ay = cy + radius * sinDeg(startAngle)
        val bx = cx + radius * cosDeg(startAngle + dir * angle)
        val by = cy + radius * sinDeg(startAngle + dir * angle)
        val distA = (ax - last.first).pow(2) + (ay - last.second).pow(2)
        val distB = (bx - last.first).pow(2) + (by - last.second).pow(2)

        val angleStart: Double
        val d: Double
        if (distA <= distB) {
            angleStart = startAngle
            d = dir
        } else {
            angleStart = startAngle + dir * angle
            d = -dir
        }

        val seg = max(1, ceil(angle / acc).toInt())
        for (i in 1 until seg) {
            val t = angleStart + (d * i * angle) / seg
            pts.add(Pair(cx + radius * cosDeg(t), cy + radius * sinDeg(t)))
        }
        val end = angleStart + d * angle
        pts.add(Pair(cx + radius * cosDeg(end), cy + radius * sinDeg(end)))
        return pts
    }

    private fun f(x: Double, w: Double): Double {
        if (x <= 5.0) return 0.0
        return -1.0 * (lerp(0.0, w, q(x)) - w) / sinDeg(x / 2.0)
    }

    private fun q(x: Double): Double {
        return when {
            x <= 5.0 -> 1.0
            x <= 30.0 -> lerp(1.0, 0.83, sqrt((x - 5.0) / 25.0))
            x <= 45.0 -> lerp(0.83, 0.77, (x - 30.0) / 15.0)
            x <= 90.0 -> lerp(0.77, 0.15, ((x - 45.0) / 45.0).pow(0.7))
            x <= 120.0 -> lerp(0.15, 0.0, sqrt((x - 90.0) / 45.0))
            else -> 0.0
        }
    }

    private fun fmod(a: Double, b: Double): Double = a - b * floor(a / b)
    private fun lerp(a: Double, b: Double, t: Double): Double = a + (b - a) * t
    private fun d2r(deg: Double): Double = deg * PI / 180.0
    private fun sinDeg(deg: Double): Double = sin(d2r(deg))
    private fun cosDeg(deg: Double): Double = cos(d2r(deg))
}
