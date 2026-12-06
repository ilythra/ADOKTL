package com.adoktl.android.render

import android.opengl.GLES30
import android.opengl.GLSurfaceView
import com.adoktl.math.AdoktlColor
import com.adoktl.math.Vector2
import com.adoktl.render.*
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.IntBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10

class AndroidOpenGLBackend : GLSurfaceView.Renderer, RenderBackendApi {
    override val name: String get() = "OpenGL ES 3.0 (Android)"

    private var width: Int = 0
    private var height: Int = 0
    private var vaoId: Int = 0
    private var vboId: Int = 0
    private var eboId: Int = 0
    private var programId: Int = 0
    private var drawCallCount = 0
    private var triangleCount = 0
    private var vertexCount = 0
    private var _isInitialized = false

    override fun init(config: RenderConfig): Boolean {
        _isInitialized = true
        return true
    }

    override fun shutdown() {
        if (programId != 0) GLES30.glDeleteProgram(programId)
        if (eboId != 0) {
            val ebo = intArrayOf(eboId)
            GLES30.glDeleteBuffers(1, ebo, 0)
        }
        if (vboId != 0) {
            val vbo = intArrayOf(vboId)
            GLES30.glDeleteBuffers(1, vbo, 0)
        }
        if (vaoId != 0) {
            val vao = intArrayOf(vaoId)
            GLES30.glDeleteVertexArrays(1, vao, 0)
        }
        _isInitialized = false
    }

    override fun beginFrame() {
        drawCallCount = 0
        triangleCount = 0
        vertexCount = 0
    }

    override fun endFrame() {}

    override fun clear(color: AdoktlColor) {
        GLES30.glClearColor(color.r, color.g, color.b, color.a)
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)
    }

    override fun setViewport(x: Int, y: Int, width: Int, height: Int) {
        GLES30.glViewport(x, y, width, height)
    }

    override fun setCamera(camera: CameraData) {
        GLES30.glUseProgram(programId)
        val projLoc = GLES30.glGetUniformLocation(programId, "uProjection")
        val viewLoc = GLES30.glGetUniformLocation(programId, "uView")

        val aspect = camera.projectionRatio
        val zoom = camera.zoom / 100.0
        val left = (-aspect * zoom).toFloat()
        val right = (aspect * zoom).toFloat()
        val bottom = (-1.0 * zoom).toFloat()
        val top = (1.0 * zoom).toFloat()

        val cosR = kotlin.math.cos(camera.rotation * kotlin.math.PI / 180.0).toFloat()
        val sinR = kotlin.math.sin(camera.rotation * kotlin.math.PI / 180.0).toFloat()
        val tx = (-camera.position.x).toFloat()
        val ty = (-camera.position.y).toFloat()

        val ortho = floatArrayOf(
            2f / (right - left), 0f, 0f, 0f,
            0f, 2f / (top - bottom), 0f, 0f,
            0f, 0f, -1f, 0f,
            -(right + left) / (right - left), -(top + bottom) / (top - bottom), 0f, 1f
        )
        val view = floatArrayOf(
            cosR, -sinR, 0f, 0f,
            sinR, cosR, 0f, 0f,
            0f, 0f, 1f, 0f,
            tx * cosR - ty * sinR, tx * sinR + ty * cosR, 0f, 1f
        )
        GLES30.glUniformMatrix4fv(projLoc, 1, false, ortho, 0)
        GLES30.glUniformMatrix4fv(viewLoc, 1, false, view, 0)
    }

    override fun drawMesh(mesh: Mesh) {
        if (mesh.isEmpty()) return
        GLES30.glUseProgram(programId)
        GLES30.glBindVertexArray(vaoId)

        val vertexData = FloatArray(mesh.vertices.size + (mesh.colors?.size ?: mesh.vertices.size / 3 * 4))
        var vi = 0; var ci = 0; var di = 0
        val colors = mesh.colors ?: FloatArray(mesh.vertices.size / 3 * 4) { 1f }
        while (vi < mesh.vertices.size) {
            vertexData[di++] = mesh.vertices[vi++]
            vertexData[di++] = mesh.vertices[vi++]
            vertexData[di++] = mesh.vertices[vi++]
            vertexData[di++] = colors[ci++]
            vertexData[di++] = colors[ci++]
            vertexData[di++] = colors[ci++]
            vertexData[di++] = if (ci < colors.size) colors[ci++] else 1f
        }

        val vb = ByteBuffer.allocateDirect(vertexData.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
        vb.put(vertexData).flip()
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vboId)
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, vertexData.size * 4, vb, GLES30.GL_DYNAMIC_DRAW)

        val ib = ByteBuffer.allocateDirect(mesh.indices.size * 4).order(ByteOrder.nativeOrder()).asIntBuffer()
        ib.put(mesh.indices).flip()
        GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, eboId)
        GLES30.glBufferData(GLES30.GL_ELEMENT_ARRAY_BUFFER, mesh.indices.size * 4, ib, GLES30.GL_DYNAMIC_DRAW)

        GLES30.glDrawElements(GLES30.GL_TRIANGLES, mesh.indices.size, GLES30.GL_UNSIGNED_INT, 0)
        drawCallCount++
        triangleCount += mesh.indices.size / 3
        vertexCount += mesh.vertices.size / 3
    }

    override fun drawInstanced(mesh: Mesh, positions: List<Vector2>, colors: List<AdoktlColor>) {
        for (i in positions.indices) {
            drawMesh(mesh)
        }
    }

    override fun createTexture(width: Int, height: Int, data: ByteArray): Int {
        val texIds = IntArray(1)
        GLES30.glGenTextures(1, texIds, 0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texIds[0])
        val buf = ByteBuffer.allocateDirect(data.size).put(data).flip()
        GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, GLES30.GL_RGBA, width, height, 0, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, buf)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        return texIds[0]
    }

    override fun updateTexture(id: Int, width: Int, height: Int, data: ByteArray) {
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, id)
        val buf = ByteBuffer.allocateDirect(data.size).put(data).flip()
        GLES30.glTexSubImage2D(GLES30.GL_TEXTURE_2D, 0, 0, 0, width, height, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, buf)
    }

    override fun deleteTexture(id: Int) {
        GLES30.glDeleteTextures(1, intArrayOf(id), 0)
    }

    override fun pushScissor(x: Int, y: Int, width: Int, height: Int) {
        GLES30.glEnable(GLES30.GL_SCISSOR_TEST)
        GLES30.glScissor(x, this.height - y - height, width, height)
    }

    override fun popScissor() {
        GLES30.glDisable(GLES30.GL_SCISSOR_TEST)
    }

    override val stats: RenderStats
        get() = RenderStats(
            triangleCount = triangleCount,
            drawCalls = drawCallCount,
            vertexCount = vertexCount,
            backendInfo = "OpenGL ES 3.0"
        )

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)

        val vao = IntArray(1)
        GLES30.glGenVertexArrays(1, vao, 0)
        vaoId = vao[0]

        val vbo = IntArray(1)
        GLES30.glGenBuffers(1, vbo, 0)
        vboId = vbo[0]

        val ebo = IntArray(1)
        GLES30.glGenBuffers(1, ebo, 0)
        eboId = ebo[0]

        programId = createShaderProgram()

        GLES30.glBindVertexArray(vaoId)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vboId)
        GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, eboId)

        GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, 7 * 4, 0)
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(1, 4, GLES30.GL_FLOAT, false, 7 * 4, 3 * 4)
        GLES30.glEnableVertexAttribArray(1)
    }

    override fun onSurfaceChanged(gl: GL10?, w: Int, h: Int) {
        width = w
        height = h
        GLES30.glViewport(0, 0, w, h)
    }

    override fun onDrawFrame(gl: GL10?) {
        if (!_isInitialized) return
        beginFrame()
    }

    private fun createShaderProgram(): Int {
        val vertexSrc = """
            #version 300 es
            layout(location = 0) in vec3 aPos;
            layout(location = 1) in vec4 aColor;
            uniform mat4 uProjection;
            uniform mat4 uView;
            out vec4 vColor;
            void main() {
                gl_Position = uProjection * uView * vec4(aPos, 1.0);
                vColor = aColor;
            }
        """
        val fragmentSrc = """
            #version 300 es
            precision mediump float;
            in vec4 vColor;
            out vec4 fragColor;
            void main() {
                fragColor = vColor;
            }
        """

        val vsId = GLES30.glCreateShader(GLES30.GL_VERTEX_SHADER)
        GLES30.glShaderSource(vsId, vertexSrc)
        GLES30.glCompileShader(vsId)

        val fsId = GLES30.glCreateShader(GLES30.GL_FRAGMENT_SHADER)
        GLES30.glShaderSource(fsId, fragmentSrc)
        GLES30.glCompileShader(fsId)

        val progId = GLES30.glCreateProgram()
        GLES30.glAttachShader(progId, vsId)
        GLES30.glAttachShader(progId, fsId)
        GLES30.glLinkProgram(progId)

        GLES30.glDeleteShader(vsId)
        GLES30.glDeleteShader(fsId)
        return progId
    }
}
