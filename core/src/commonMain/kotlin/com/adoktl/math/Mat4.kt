package com.adoktl.math

import kotlin.math.cos
import kotlin.math.sin

/**
 * Minimal column-major 4x4 matrix helpers.
 *
 * The renderer uses column-major storage to match OpenGL / Vulkan conventions.
 */
object Mat4 {

    fun identity(out: FloatArray = FloatArray(16)): FloatArray {
        out.fill(0f)
        out[0] = 1f
        out[5] = 1f
        out[10] = 1f
        out[15] = 1f
        return out
    }

    fun orthographic(
        left: Float,
        right: Float,
        bottom: Float,
        top: Float,
        near: Float,
        far: Float,
        out: FloatArray = FloatArray(16)
    ): FloatArray {
        out.fill(0f)
        out[0] = 2f / (right - left)
        out[5] = 2f / (top - bottom)
        out[10] = -2f / (far - near)
        out[12] = -(right + left) / (right - left)
        out[13] = -(top + bottom) / (top - bottom)
        out[14] = -(far + near) / (far - near)
        out[15] = 1f
        return out
    }

    fun translation(x: Float, y: Float, z: Float, out: FloatArray = FloatArray(16)): FloatArray {
        identity(out)
        out[12] = x
        out[13] = y
        out[14] = z
        return out
    }

    fun rotationZ(radians: Float, out: FloatArray = FloatArray(16)): FloatArray {
        identity(out)
        val c = cos(radians)
        val s = sin(radians)
        out[0] = c
        out[1] = s
        out[4] = -s
        out[5] = c
        return out
    }

    fun scale(sx: Float, sy: Float, sz: Float = 1f, out: FloatArray = FloatArray(16)): FloatArray {
        identity(out)
        out[0] = sx
        out[5] = sy
        out[10] = sz
        return out
    }

    /** out = a * b (both column-major). */
    fun multiply(a: FloatArray, b: FloatArray, out: FloatArray = FloatArray(16)): FloatArray {
        val r = if (out === a || out === b) FloatArray(16) else out
        for (col in 0 until 4) {
            for (row in 0 until 4) {
                var v = 0f
                for (k in 0 until 4) {
                    v += a[k * 4 + row] * b[col * 4 + k]
                }
                r[col * 4 + row] = v
            }
        }
        if (r !== out) r.copyInto(out)
        return out
    }

    /** Compose translate * rotateZ * scale. */
    fun trs(
        x: Float,
        y: Float,
        rotationRadians: Float,
        sx: Float,
        sy: Float,
        z: Float = 0f,
        out: FloatArray = FloatArray(16)
    ): FloatArray {
        val c = cos(rotationRadians)
        val s = sin(rotationRadians)
        out.fill(0f)
        out[0] = c * sx
        out[1] = s * sx
        out[4] = -s * sy
        out[5] = c * sy
        out[10] = 1f
        out[12] = x
        out[13] = y
        out[14] = z
        out[15] = 1f
        return out
    }
}
