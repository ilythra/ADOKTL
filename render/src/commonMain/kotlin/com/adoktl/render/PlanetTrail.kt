package com.adoktl.render

import com.adoktl.math.Vector2
import kotlin.math.*

class PlanetTrail(
    private val planetRadius: Double = 0.25
) {
    private var maxPoints: Int = 200
    private var segmentsPerPoint: Int = 4
    private var _visible: Boolean = true

    var visible: Boolean
        get() = _visible
        set(value) { _visible = value }

    private var trailPoints: List<Vector2> = emptyList()

    fun setPoints(points: List<Vector2>) {
        trailPoints = points
    }

    fun setPointsFromArray(xy: DoubleArray) {
        val n = xy.size / 2
        if (n < 2) {
            _visible = false
            return
        }
        val pts = mutableListOf<Vector2>()
        for (i in 0 until n) {
            pts.add(Vector2(xy[i * 2], xy[i * 2 + 1]))
        }
        trailPoints = pts
        _visible = true
    }

    fun buildTrailMesh(): Mesh {
        val pts = trailPoints
        if (pts.size < 2) {
            return Mesh.EMPTY
        }

        val count = pts.size
        val maxWidth = (planetRadius * 2).toFloat()
        val vertexList = mutableListOf<Float>()
        val indicesList = mutableListOf<Int>()

        val p0 = Vector2.ZERO
        val p1 = Vector2.ZERO
        val p2 = Vector2.ZERO
        val p3 = Vector2.ZERO

        var vertexIndex = 0

        for (i in 0 until count - 1) {
            val cp0 = if (i - 1 >= 0) pts[i - 1] else pts[0]
            val cp1 = pts[i]
            val cp2 = pts[i + 1]
            val cp3 = if (i + 2 < count) pts[i + 2] else pts[count - 1]

            for (j in 0 until segmentsPerPoint) {
                val t1 = j.toDouble() / segmentsPerPoint
                val t2 = (j + 1).toDouble() / segmentsPerPoint

                val pos1 = catmullRom(cp0, cp1, cp2, cp3, t1)
                val tangent1 = catmullRomTangent(cp0, cp1, cp2, cp3, t1)

                val pos2 = catmullRom(cp0, cp1, cp2, cp3, t2)
                val tangent2 = catmullRomTangent(cp0, cp1, cp2, cp3, t2)

                val globalT1 = (i + t1) / (count - 1)
                val globalT2 = (i + t2) / (count - 1)
                val width1 = (maxWidth * globalT1).toFloat()
                val width2 = (maxWidth * globalT2).toFloat()

                val nx1 = (-tangent1.y).toFloat()
                val ny1 = tangent1.x.toFloat()
                val len1 = sqrt(nx1 * nx1 + ny1 * ny1)
                val normX1 = if (len1 > 0f) nx1 / len1 else 0f
                val normY1 = if (len1 > 0f) ny1 / len1 else 1f

                val nx2 = (-tangent2.y).toFloat()
                val ny2 = tangent2.x.toFloat()
                val len2 = sqrt(nx2 * nx2 + ny2 * ny2)
                val normX2 = if (len2 > 0f) nx2 / len2 else 0f
                val normY2 = if (len2 > 0f) ny2 / len2 else 1f

                val px1 = pos1.x.toFloat() + normX1 * width1 / 2f
                val py1 = pos1.y.toFloat() + normY1 * width1 / 2f
                val px2 = pos1.x.toFloat() - normX1 * width1 / 2f
                val py2 = pos1.y.toFloat() - normY1 * width1 / 2f

                vertexList.addAll(listOf(px1, py1, 0f))
                vertexList.addAll(listOf(px2, py2, 0f))

                val idx1 = vertexIndex++
                val idx2 = vertexIndex++

                val px3 = pos2.x.toFloat() + normX2 * width2 / 2f
                val py3 = pos2.y.toFloat() + normY2 * width2 / 2f
                val px4 = pos2.x.toFloat() - normX2 * width2 / 2f
                val py4 = pos2.y.toFloat() - normY2 * width2 / 2f

                vertexList.addAll(listOf(px3, py3, 0f))
                vertexList.addAll(listOf(px4, py4, 0f))

                val idx3 = vertexIndex++
                val idx4 = vertexIndex++

                indicesList.addAll(listOf(idx1, idx2, idx3, idx2, idx4, idx3))
            }
        }

        val vertices = vertexList.toFloatArray()
        val indices = indicesList.toIntArray()

        return if (indices.isNotEmpty()) Mesh(vertices, indices) else Mesh.EMPTY
    }

    fun clear() {
        trailPoints = emptyList()
        _visible = false
    }

    private fun catmullRom(p0: Vector2, p1: Vector2, p2: Vector2, p3: Vector2, t: Double): Vector2 {
        val t2 = t * t
        val t3 = t2 * t
        return Vector2(
            (-0.5 * t3 + t2 - 0.5 * t) * p0.x + (1.5 * t3 - 2.5 * t2 + 1.0) * p1.x + (-1.5 * t3 + 2.0 * t2 + 0.5 * t) * p2.x + (0.5 * t3 - 0.5 * t2) * p3.x,
            (-0.5 * t3 + t2 - 0.5 * t) * p0.y + (1.5 * t3 - 2.5 * t2 + 1.0) * p1.y + (-1.5 * t3 + 2.0 * t2 + 0.5 * t) * p2.y + (0.5 * t3 - 0.5 * t2) * p3.y
        )
    }

    private fun catmullRomTangent(p0: Vector2, p1: Vector2, p2: Vector2, p3: Vector2, t: Double): Vector2 {
        val t2 = t * t
        return Vector2(
            (-1.5 * t2 + 2.0 * t - 0.5) * p0.x + (4.5 * t2 - 5.0 * t) * p1.x + (-4.5 * t2 + 4.0 * t + 0.5) * p2.x + (1.5 * t2 - t) * p3.x,
            (-1.5 * t2 + 2.0 * t - 0.5) * p0.y + (4.5 * t2 - 5.0 * t) * p1.y + (-4.5 * t2 + 4.0 * t + 0.5) * p2.y + (1.5 * t2 - t) * p3.y
        ).normalized()
    }
}
