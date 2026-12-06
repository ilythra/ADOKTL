package com.adoktl.render.scene

import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Soft-particle planet trail, ported from adojas_re_ref `PlanetTrail.ts`.
 * Output is an interleaved vertex stream: pos(3) + color(4) + uv(2).
 */
object TrailBuilder {

    private const val TRAIL_LIFETIME = 0.74
    private const val ALPHA_BASE = 0.35
    private const val SCATTER_COUNT = 3
    private const val SIZE_MUL = 2.2
    private const val SCATTER_RADIUS_FACTOR = 0.2
    private const val EMIT_MIN_DIST = 0.058
    private const val MAX_SUB_EMIT = 6
    private const val SPREAD_LIFETIME = 0.7
    private const val BRIGHT_START = 0.85
    private const val BRIGHT_END = 0.45
    private const val SIZE_DECAY = 0.503937

    const val FLOATS_PER_VERTEX = 9

    private val emitX = DoubleList(1024)
    private val emitY = DoubleList(1024)
    private val emitU = DoubleList(1024)

    private fun hash(n: Double): Double {
        val v = sin(n * 12.9898) * 43758.5453
        return v - floor(v)
    }

    /**
     * @param xy old -> new XY pairs.
     * @param color packed 0xRRGGBB.
     * @param planetRadius 0.22 by default.
     */
    fun build(
        xy: DoubleArray,
        color: Int,
        planetRadius: Double = 0.22,
        outVertices: FloatList,
        outIndices: IntList
    ) {
        val n = xy.size / 2
        if (n < 2) return

        // Densify the sampled path into emission points.
        emitX.clear()
        emitY.clear()
        emitU.clear()
        for (s in 0 until n) {
            val x = xy[s * 2]
            val y = xy[s * 2 + 1]
            val u = (n - 1 - s).toDouble() / (n - 1)
            if (s > 0) {
                val px = xy[(s - 1) * 2]
                val py = xy[(s - 1) * 2 + 1]
                val uPrev = (n - 1 - (s - 1)).toDouble() / (n - 1)
                val d = hypot(x - px, y - py)
                val sub = min(MAX_SUB_EMIT, max(0, ceil(d / EMIT_MIN_DIST).toInt() - 1))
                for (k in 1..sub) {
                    val f = k.toDouble() / (sub + 1)
                    emitX.add(px + (x - px) * f)
                    emitY.add(py + (y - py) * f)
                    emitU.add(uPrev + (u - uPrev) * f)
                }
            }
            emitX.add(x)
            emitY.add(y)
            emitU.add(u)
        }

        val r = planetRadius
        val cr = ((color shr 16) and 0xFF) / 255.0
        val cg = ((color shr 8) and 0xFF) / 255.0
        val cb = (color and 0xFF) / 255.0

        for (s in 0 until emitX.size) {
            val x = emitX.data[s]
            val y = emitY.data[s]
            val age = emitU.data[s]
            for (a in 0 until SCATTER_COUNT) {
                val seed = x * 37.719 + y * 19.173 + r * 101.113 + (s * SCATTER_COUNT + a) * 3.917
                val ang = hash(seed + a * 2 + 0.13) * PI * 2
                val rnd = hash(seed + a * 2 + 1.79)
                val spread = when {
                    a == 0 -> 0.0
                    a % 3 == 0 -> 0.52 + rnd * 0.2
                    else -> 0.18 + sqrt(rnd) * 0.5
                }
                val off = spread * (r * SCATTER_RADIUS_FACTOR)
                val lifeMul = 1 - spread * (1 - SPREAD_LIFETIME)
                val u = min(1.0, age / lifeMul)
                val sizeJitter = 0.75 + hash(seed) * 0.55
                val half = r * SIZE_MUL * sizeJitter * max(0.0, 1 - u / SIZE_DECAY) / 2
                val bright = BRIGHT_START + (BRIGHT_END - BRIGHT_START) * u
                val lifeY = 0.45 + 0.55 * lifeMul
                val alpha = ALPHA_BASE * (1 - u) * lifeY
                if (alpha <= 0.0005 || half <= 0) continue

                val px = x + cos(ang) * off
                val py = y + sin(ang) * off
                val base = outVertices.size / FLOATS_PER_VERTEX
                val red = (cr * bright).toFloat()
                val green = (cg * bright).toFloat()
                val blue = (cb * bright).toFloat()
                val aF = alpha.toFloat()

                vertex(outVertices, px - half, py - half, red, green, blue, aF, 0f, 0f)
                vertex(outVertices, px + half, py - half, red, green, blue, aF, 1f, 0f)
                vertex(outVertices, px + half, py + half, red, green, blue, aF, 1f, 1f)
                vertex(outVertices, px - half, py + half, red, green, blue, aF, 0f, 1f)

                outIndices.add(base); outIndices.add(base + 1); outIndices.add(base + 2)
                outIndices.add(base); outIndices.add(base + 2); outIndices.add(base + 3)
            }
        }
    }

    private fun vertex(
        out: FloatList,
        x: Double,
        y: Double,
        r: Float,
        g: Float,
        b: Float,
        a: Float,
        u: Float,
        v: Float
    ) {
        out.add(x.toFloat()); out.add(y.toFloat()); out.add(0f)
        out.add(r); out.add(g); out.add(b); out.add(a)
        out.add(u); out.add(v)
    }

    /** Minimal growable float list to avoid boxing. */
    class FloatList(initial: Int = 4096) {
        var data = FloatArray(initial)
            private set
        var size = 0
            private set

        fun add(value: Float) {
            if (size == data.size) data = data.copyOf(data.size * 2)
            data[size++] = value
        }

        fun clear() { size = 0 }
        fun toArray(): FloatArray = data.copyOf(size)
    }

    class IntList(initial: Int = 2048) {
        var data = IntArray(initial)
            private set
        var size = 0
            private set

        fun add(value: Int) {
            if (size == data.size) data = data.copyOf(data.size * 2)
            data[size++] = value
        }

        fun clear() { size = 0 }
        fun toArray(): IntArray = data.copyOf(size)
    }

    /** Minimal growable double list to avoid boxing. */
    class DoubleList(initial: Int = 1024) {
        var data = DoubleArray(initial)
            private set
        var size = 0
            private set

        fun add(value: Double) {
            if (size == data.size) data = data.copyOf(data.size * 2)
            data[size++] = value
        }

        fun clear() { size = 0 }
    }
}

/** Fragment shader shared by the OpenGL trail pipeline. */
object TrailShader {
    const val FRAGMENT = """
#version 330 core
in vec4 vColor;
in vec2 vUv;
out vec4 fragColor;
void main() {
    vec2 centered = vUv * 2.0 - 1.0;
    float dist = length(centered);
    float gaussian = exp(-dist * dist * 2.05);
    float feather = 1.0 - smoothstep(0.68, 1.16, dist);
    float cloudNoise = 0.88 + 0.07 * sin(vUv.x * 17.0 + vUv.y * 31.0)
                          + 0.05 * sin(vUv.x * 43.0 - vUv.y * 19.0);
    float softAlpha = gaussian * feather * cloudNoise;
    float alpha = vColor.a * softAlpha;
    if (alpha <= 0.0005) discard;
    fragColor = vec4(vColor.rgb * alpha, alpha);
}
"""
}
