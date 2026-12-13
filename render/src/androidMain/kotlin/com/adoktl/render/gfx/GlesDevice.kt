package com.adoktl.render.gfx

import android.opengl.GLES30.*
import com.adoktl.util.DebugLog
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.IntBuffer

/**
 * OpenGL ES 3.0 implementation of [GfxDevice] for Android.
 *
 * Uses shared shaders from [GlShaders] / [GlFilterShaders] with [GlShaderProfile.GLES_300].
 */
class GlesDevice : GfxDevice {

    override val backend: GfxBackendType = GfxBackendType.OPENGLES
    override var backendInfo: String = "OpenGL ES 3.0"
        private set

    private var vao = 0
    private var initialized = false
    private var currentPipeline: GlesPipeline? = null
    private var currentCamera: FloatArray? = null
    private var currentFboId = 0
    private val filterProgramCache = HashMap<String, Int>()
    private val ownedTextures = ArrayList<Int>()
    private val ownedBuffers = ArrayList<Int>()
    private val ownedFbos = ArrayList<Int>()
    private val ownedRbos = ArrayList<Int>()
    private val ownedPrograms = ArrayList<Int>()

    private var uploadScratch: ByteBuffer? = null
    private var scratchFloatBytes: ByteBuffer = ByteBuffer.allocateDirect(65536 * 4).order(ByteOrder.nativeOrder())
    private var scratchFloat: FloatBuffer = scratchFloatBytes.asFloatBuffer()
    private var scratchIntBytes: ByteBuffer = ByteBuffer.allocateDirect(32768 * 4).order(ByteOrder.nativeOrder())
    private var scratchInt: IntBuffer = scratchIntBytes.asIntBuffer()

    private val tmpIds = IntArray(1)

    private var drawCalls = 0
    private var triangles = 0
    private var instances = 0

    var maxTextureSize: Int = 4096
        private set

    override val stats: GfxStats
        get() = GfxStats(drawCalls, triangles, instances)

    fun init() {
        if (initialized) return
        glGenVertexArrays(1, tmpIds, 0)
        vao = tmpIds[0]
        glBindVertexArray(vao)
        glEnable(GL_BLEND)
        glDisable(GL_DEPTH_TEST)
        glDepthFunc(GL_LEQUAL)
        glDisable(GL_CULL_FACE)
        queryGpuLimits()
        initialized = true
    }

    fun queryGpuLimits(): GpuLimitsSnapshot {
        glGetIntegerv(GL_MAX_TEXTURE_SIZE, tmpIds, 0)
        val maxTex = tmpIds[0].coerceAtLeast(1024)
        maxTextureSize = maxTex
        val renderer = try { glGetString(GL_RENDERER) } catch (_: Throwable) { null }
        val version = try { glGetString(GL_VERSION) } catch (_: Throwable) { null }
        if (!renderer.isNullOrBlank() || !version.isNullOrBlank()) {
            backendInfo = listOfNotNull(version, renderer).joinToString(" · ")
        }
        return GpuLimitsSnapshot(maxTex, backendInfo).also {
            lastKnownGpuLimits = it
        }
    }

    override fun createBuffer(desc: GfxBufferDesc, floatData: FloatArray?, intData: IntArray?): GfxBuffer {
        glGenBuffers(1, tmpIds, 0)
        val id = tmpIds[0]
        ownedBuffers.add(id)
        val target = if (desc.kind == GfxBufferKind.INDEX) GL_ELEMENT_ARRAY_BUFFER else GL_ARRAY_BUFFER
        glBindBuffer(target, id)
        val usage = if (desc.usage == GfxBufferUsage.DYNAMIC) GL_DYNAMIC_DRAW else GL_STATIC_DRAW
        when {
            floatData != null -> {
                val buf = ByteBuffer.allocateDirect(floatData.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
                buf.put(floatData).flip()
                glBufferData(target, floatData.size * 4, buf, usage)
            }
            intData != null -> {
                val buf = ByteBuffer.allocateDirect(intData.size * 4).order(ByteOrder.nativeOrder()).asIntBuffer()
                buf.put(intData).flip()
                glBufferData(target, intData.size * 4, buf, usage)
            }
            else -> glBufferData(target, desc.sizeBytes, null, usage)
        }
        return GlesBuffer(id, target, desc.sizeBytes, desc.usage)
    }

    override fun updateBuffer(buffer: GfxBuffer, floatData: FloatArray, count: Int) {
        if (count <= 0) return
        val b = buffer as GlesBuffer
        glBindBuffer(b.target, b.id)
        val bytes = count * 4
        if (count > scratchFloat.capacity()) {
            var newCap = scratchFloat.capacity()
            while (newCap < count) newCap *= 2
            scratchFloatBytes = ByteBuffer.allocateDirect(newCap * 4).order(ByteOrder.nativeOrder())
            scratchFloat = scratchFloatBytes.asFloatBuffer()
        }
        scratchFloat.clear()
        scratchFloat.put(floatData, 0, count)
        scratchFloat.flip()
        if (bytes > b.sizeBytes) {
            glBufferData(b.target, bytes, scratchFloat, GL_DYNAMIC_DRAW)
            b.sizeBytes = bytes
        } else {
            glBufferSubData(b.target, 0, bytes, scratchFloat)
        }
    }

    override fun updateIndexBuffer(buffer: GfxBuffer, intData: IntArray, count: Int) {
        if (count <= 0) return
        val b = buffer as GlesBuffer
        glBindBuffer(b.target, b.id)
        val bytes = count * 4
        if (count > scratchInt.capacity()) {
            var newCap = scratchInt.capacity()
            while (newCap < count) newCap *= 2
            scratchIntBytes = ByteBuffer.allocateDirect(newCap * 4).order(ByteOrder.nativeOrder())
            scratchInt = scratchIntBytes.asIntBuffer()
        }
        scratchInt.clear()
        scratchInt.put(intData, 0, count)
        scratchInt.flip()
        if (bytes > b.sizeBytes) {
            glBufferData(b.target, bytes, scratchInt, GL_DYNAMIC_DRAW)
            b.sizeBytes = bytes
        } else {
            glBufferSubData(b.target, 0, bytes, scratchInt)
        }
    }

    override fun createTexture(desc: GfxTextureDesc, rgbaPixels: ByteArray): GfxTexture {
        glGenTextures(1, tmpIds, 0)
        val id = tmpIds[0]
        ownedTextures.add(id)
        glBindTexture(GL_TEXTURE_2D, id)

        val isSingleChannel = desc.format == GfxTextureFormat.R8 && rgbaPixels.size == desc.width * desc.height
        val pixelFormat = if (isSingleChannel) GL_RED else GL_RGBA
        // OpenGL ES 3.0 forbids glGenerateMipmap on non-color-renderable GL_SRGB8_ALPHA8.
        val internal = when {
            isSingleChannel -> GL_R8
            desc.format == GfxTextureFormat.RGBA8_SRGB && !desc.generateMipmaps -> GL_SRGB8_ALPHA8
            else -> GL_RGBA8
        }

        var uploadW = desc.width.coerceAtLeast(1)
        var uploadH = desc.height.coerceAtLeast(1)
        while (glGetError() != GL_NO_ERROR) { /* clear prior GL error */ }
        glPixelStorei(GL_UNPACK_ALIGNMENT, if (isSingleChannel) 1 else 4)

        val uploadedOk = try {
            val pixels = ensureUploadScratch(rgbaPixels.size)
            pixels.clear()
            pixels.put(rgbaPixels).flip()
            glTexImage2D(GL_TEXTURE_2D, 0, internal, uploadW, uploadH, 0, pixelFormat, GL_UNSIGNED_BYTE, pixels)
            glGetError() == GL_NO_ERROR
        } catch (t: Throwable) {
            DebugLog.log("GLES texture upload failed (${uploadW}x${uploadH}): ${t.message}")
            false
        }
        if (!uploadedOk) {
            DebugLog.log("GLES rejected ${uploadW}x${uploadH} texture (OOM or >GL_MAX_TEXTURE_SIZE=$maxTextureSize); using 1x1 placeholder")
            uploadW = 1
            uploadH = 1
            glPixelStorei(GL_UNPACK_ALIGNMENT, 4)
            val blank = ensureUploadScratch(4)
            blank.clear()
            blank.putInt(0).flip()
            val fallbackInternal = if (desc.format == GfxTextureFormat.RGBA8_SRGB) GL_SRGB8_ALPHA8 else GL_RGBA8
            glTexImage2D(GL_TEXTURE_2D, 0, fallbackInternal, 1, 1, 0, GL_RGBA, GL_UNSIGNED_BYTE, blank)
        }
        glPixelStorei(GL_UNPACK_ALIGNMENT, 4)

        val wrap = if (desc.clampToEdge) GL_CLAMP_TO_EDGE else GL_REPEAT
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, wrap)
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, wrap)
        val magFilter = if (desc.linearFilter) GL_LINEAR else GL_NEAREST
        val canMipmap = desc.generateMipmaps && uploadedOk && internal != GL_SRGB8_ALPHA8
        val minFilter = when {
            canMipmap && desc.linearFilter -> GL_LINEAR_MIPMAP_LINEAR
            canMipmap -> GL_NEAREST_MIPMAP_NEAREST
            else -> magFilter
        }
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, minFilter)
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, magFilter)
        if (canMipmap) glGenerateMipmap(GL_TEXTURE_2D)
        return GlesTexture(id, uploadW, uploadH, desc.logicalWidth, desc.logicalHeight)
    }

    private fun ensureUploadScratch(neededBytes: Int): ByteBuffer {
        val cur = uploadScratch
        if (cur != null && cur.capacity() >= neededBytes) return cur
        uploadScratch = null
        val alloc = neededBytes.coerceAtLeast(65536)
        return ByteBuffer.allocateDirect(alloc).order(ByteOrder.nativeOrder()).also { uploadScratch = it }
    }

    fun releaseUploadScratch() {
        uploadScratch = null
    }

    override fun createPipeline(desc: GfxPipelineDesc): GfxPipeline {
        val (vs, fs) = GlShaders.shaderSources(desc.key, GlShaderProfile.GLES_300)
        val program = linkProgram(vs, fs)
        return GlesPipeline(program, desc)
    }

    override fun createFilterPipeline(filterName: String, desc: GfxPipelineDesc): GfxPipeline {
        val key = GlFilterShaders.resolveKey(filterName)
        val program = filterProgramCache.getOrPut(key) {
            linkProgram(
                GlShaders.filterVertexSource(GlShaderProfile.GLES_300),
                GlFilterShaders.fragmentSource(key, GlShaderProfile.GLES_300)
            )
        }
        return GlesPipeline(program, desc)
    }

    override fun createRenderTarget(
        width: Int,
        height: Int,
        withDepth: Boolean,
        linearFilter: Boolean
    ): GfxRenderTarget {
        val w = width.coerceAtLeast(1)
        val h = height.coerceAtLeast(1)
        glGenTextures(1, tmpIds, 0)
        val texId = tmpIds[0]
        ownedTextures.add(texId)
        glBindTexture(GL_TEXTURE_2D, texId)
        glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA8, w, h, 0, GL_RGBA, GL_UNSIGNED_BYTE, null as ByteBuffer?)
        val flt = if (linearFilter) GL_LINEAR else GL_NEAREST
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, flt)
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, flt)
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE)
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE)

        glGenFramebuffers(1, tmpIds, 0)
        val fboId = tmpIds[0]
        ownedFbos.add(fboId)
        glBindFramebuffer(GL_FRAMEBUFFER, fboId)
        glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, texId, 0)

        var depthId = 0
        if (withDepth) {
            glGenRenderbuffers(1, tmpIds, 0)
            depthId = tmpIds[0]
            ownedRbos.add(depthId)
            glBindRenderbuffer(GL_RENDERBUFFER, depthId)
            glRenderbufferStorage(GL_RENDERBUFFER, GL_DEPTH_COMPONENT24, w, h)
            glFramebufferRenderbuffer(GL_FRAMEBUFFER, GL_DEPTH_ATTACHMENT, GL_RENDERBUFFER, depthId)
        }
        glBindFramebuffer(GL_FRAMEBUFFER, currentFboId)
        return GlesRenderTarget(fboId, GlesTexture(texId, w, h), depthId, withDepth, linearFilter, w, h)
    }

    override fun resizeRenderTarget(target: GfxRenderTarget, width: Int, height: Int): GfxRenderTarget {
        val rt = target as GlesRenderTarget
        val w = width.coerceAtLeast(1)
        val h = height.coerceAtLeast(1)
        if (rt.width == w && rt.height == h) return rt
        glBindTexture(GL_TEXTURE_2D, rt.colorTextureImpl.id)
        glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA8, w, h, 0, GL_RGBA, GL_UNSIGNED_BYTE, null as ByteBuffer?)
        if (rt.withDepth && rt.depthRboId != 0) {
            glBindRenderbuffer(GL_RENDERBUFFER, rt.depthRboId)
            glRenderbufferStorage(GL_RENDERBUFFER, GL_DEPTH_COMPONENT24, w, h)
        }
        rt.width = w
        rt.height = h
        rt.colorTextureImpl = GlesTexture(rt.colorTextureImpl.id, w, h)
        return rt
    }

    override fun bindRenderTarget(target: GfxRenderTarget?, viewport: GfxViewport?, clear: GfxClearColor?) {
        val fbo = (target as? GlesRenderTarget)?.fboId ?: 0
        currentFboId = fbo
        glBindFramebuffer(GL_FRAMEBUFFER, fbo)
        if (viewport != null) {
            glViewport(viewport.x, viewport.y, viewport.width, viewport.height)
        }
        if (clear != null) {
            glDisable(GL_SCISSOR_TEST)
            glClearColor(clear.r, clear.g, clear.b, clear.a)
            glDepthMask(true)
            glClear(GL_COLOR_BUFFER_BIT or GL_DEPTH_BUFFER_BIT)
        }
    }

    override fun copyRenderTarget(src: GfxRenderTarget?, dst: GfxRenderTarget?) {
        val s = src as? GlesRenderTarget ?: return
        val d = dst as? GlesRenderTarget
        val dstFbo = d?.fboId ?: 0
        val dstW = d?.width ?: s.width
        val dstH = d?.height ?: s.height
        glBindFramebuffer(GL_READ_FRAMEBUFFER, s.fboId)
        glBindFramebuffer(GL_DRAW_FRAMEBUFFER, dstFbo)
        glBlitFramebuffer(0, 0, s.width, s.height, 0, 0, dstW, dstH, GL_COLOR_BUFFER_BIT, GL_LINEAR)
        glBindFramebuffer(GL_FRAMEBUFFER, currentFboId)
    }

    override fun beginFrame(viewport: GfxViewport, clear: GfxClearColor) {
        if (!initialized) init()
        currentFboId = 0
        glBindFramebuffer(GL_FRAMEBUFFER, 0)
        glBindVertexArray(vao)
        glViewport(viewport.x, viewport.y, viewport.width, viewport.height)
        glDisable(GL_SCISSOR_TEST)
        glDisable(GL_DEPTH_TEST)
        glEnable(GL_BLEND)
        glClearColor(clear.r, clear.g, clear.b, clear.a)
        glDepthMask(true)
        glClear(GL_COLOR_BUFFER_BIT or GL_DEPTH_BUFFER_BIT)
        drawCalls = 0
        triangles = 0
        instances = 0
    }

    override fun endFrame() {
        // GLSurfaceView swaps EGL buffers automatically after Renderer.onDrawFrame returns.
    }

    override fun setCamera(viewProjection: FloatArray) {
        currentCamera = viewProjection.copyOf()
        currentPipeline?.let { setUniformMat4(it, "uViewProj", currentCamera!!) }
    }

    override fun bindPipeline(pipeline: GfxPipeline) {
        val p = pipeline as GlesPipeline
        currentPipeline = p
        glUseProgram(p.id)
        applyState(p.desc)
        for (i in 0 until 16) glDisableVertexAttribArray(i)
        currentCamera?.let { setUniformMat4(p, "uViewProj", it) }
    }

    private fun applyState(desc: GfxPipelineDesc) {
        if (desc.depthTest) {
            glEnable(GL_DEPTH_TEST)
            glDepthFunc(GL_LEQUAL)
        } else {
            glDisable(GL_DEPTH_TEST)
        }
        glDepthMask(desc.depthWrite)
        when (desc.cull) {
            GfxCullMode.NONE -> glDisable(GL_CULL_FACE)
            GfxCullMode.BACK -> {
                glEnable(GL_CULL_FACE); glCullFace(GL_BACK)
            }
            GfxCullMode.FRONT -> {
                glEnable(GL_CULL_FACE); glCullFace(GL_FRONT)
            }
        }
        when (desc.blend) {
            GfxBlendMode.OPAQUE -> glDisable(GL_BLEND)
            GfxBlendMode.ALPHA -> {
                glEnable(GL_BLEND)
                glBlendFuncSeparate(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA, GL_ONE, GL_ONE_MINUS_SRC_ALPHA)
            }
            GfxBlendMode.PREMULTIPLIED -> {
                glEnable(GL_BLEND)
                glBlendFuncSeparate(GL_ONE, GL_ONE_MINUS_SRC_ALPHA, GL_ONE, GL_ONE_MINUS_SRC_ALPHA)
            }
            GfxBlendMode.ADDITIVE -> {
                glEnable(GL_BLEND)
                glBlendFunc(GL_SRC_ALPHA, GL_ONE)
            }
            GfxBlendMode.SCREEN -> {
                glEnable(GL_BLEND)
                glBlendFunc(GL_ONE_MINUS_DST_COLOR, GL_ONE)
            }
            GfxBlendMode.MULTIPLY -> {
                glEnable(GL_BLEND)
                glBlendFunc(GL_DST_COLOR, GL_ZERO)
            }
        }
    }

    override fun bindVertexBuffer(buffer: GfxBuffer) {
        val p = currentPipeline ?: return
        val b = buffer as GlesBuffer
        glBindBuffer(GL_ARRAY_BUFFER, b.id)
        for (attr in p.desc.vertexLayout.attributes) {
            glEnableVertexAttribArray(attr.location)
            glVertexAttribPointer(
                attr.location,
                attr.components,
                GL_FLOAT,
                false,
                p.desc.vertexLayout.strideBytes,
                attr.offsetBytes
            )
            glVertexAttribDivisor(attr.location, attr.divisor)
        }
    }

    override fun bindIndexBuffer(buffer: GfxBuffer) {
        val b = buffer as GlesBuffer
        glBindBuffer(GL_ELEMENT_ARRAY_BUFFER, b.id)
    }

    override fun bindInstanceBuffer(buffer: GfxBuffer) {
        val p = currentPipeline ?: return
        val layout = p.desc.instanceLayout ?: return
        val b = buffer as GlesBuffer
        glBindBuffer(GL_ARRAY_BUFFER, b.id)
        for (attr in layout.attributes) {
            glEnableVertexAttribArray(attr.location)
            glVertexAttribPointer(
                attr.location,
                attr.components,
                GL_FLOAT,
                false,
                layout.strideBytes,
                attr.offsetBytes
            )
            glVertexAttribDivisor(attr.location, attr.divisor)
        }
    }

    override fun setUniform1f(name: String, value: Float) {
        val p = currentPipeline ?: return
        val loc = location(p, name)
        if (loc >= 0) glUniform1f(loc, value)
    }

    override fun setUniform2f(name: String, x: Float, y: Float) {
        val p = currentPipeline ?: return
        val loc = location(p, name)
        if (loc >= 0) glUniform2f(loc, x, y)
    }

    override fun setUniform3f(name: String, x: Float, y: Float, z: Float) {
        val p = currentPipeline ?: return
        val loc = location(p, name)
        if (loc >= 0) glUniform3f(loc, x, y, z)
    }

    override fun setUniform4f(name: String, x: Float, y: Float, z: Float, w: Float) {
        val p = currentPipeline ?: return
        val loc = location(p, name)
        if (loc >= 0) glUniform4f(loc, x, y, z, w)
    }

    override fun setUniformMat4(name: String, value: FloatArray) {
        val p = currentPipeline ?: return
        setUniformMat4(p, name, value)
    }

    override fun setUniformTexture(name: String, texture: GfxTexture, unit: Int) {
        val p = currentPipeline ?: return
        val t = texture as GlesTexture
        glActiveTexture(GL_TEXTURE0 + unit)
        glBindTexture(GL_TEXTURE_2D, t.id)
        val loc = location(p, name)
        if (loc >= 0) glUniform1i(loc, unit)
    }

    override fun drawIndexed(indexCount: Int, instanceCount: Int) {
        if (indexCount <= 0 || instanceCount <= 0) return
        glDrawElementsInstanced(GL_TRIANGLES, indexCount, GL_UNSIGNED_INT, 0, instanceCount)
        drawCalls++
        triangles += indexCount / 3 * instanceCount
        instances += instanceCount
    }

    fun disposeGpuOnCurrentContext() {
        if (!initialized) {
            releaseUploadScratch()
            return
        }
        try {
            if (ownedTextures.isNotEmpty()) {
                val arr = ownedTextures.toIntArray()
                glDeleteTextures(arr.size, arr, 0)
            }
            if (ownedBuffers.isNotEmpty()) {
                val arr = ownedBuffers.toIntArray()
                glDeleteBuffers(arr.size, arr, 0)
            }
            if (ownedFbos.isNotEmpty()) {
                val arr = ownedFbos.toIntArray()
                glDeleteFramebuffers(arr.size, arr, 0)
            }
            if (ownedRbos.isNotEmpty()) {
                val arr = ownedRbos.toIntArray()
                glDeleteRenderbuffers(arr.size, arr, 0)
            }
            for (p in ownedPrograms) glDeleteProgram(p)
            if (vao != 0) {
                tmpIds[0] = vao
                glDeleteVertexArrays(1, tmpIds, 0)
            }
        } catch (_: Throwable) {
        }
        ownedTextures.clear()
        ownedBuffers.clear()
        ownedFbos.clear()
        ownedRbos.clear()
        ownedPrograms.clear()
        filterProgramCache.clear()
        vao = 0
        dispose()
    }

    /** Resets CPU-side handle bookkeeping if the Android EGLContext was discarded by OS sleep. */
    fun resetForContextLoss() {
        ownedTextures.clear()
        ownedBuffers.clear()
        ownedFbos.clear()
        ownedRbos.clear()
        ownedPrograms.clear()
        filterProgramCache.clear()
        vao = 0
        currentFboId = 0
        dispose()
    }

    override fun dispose() {
        releaseUploadScratch()
        currentPipeline = null
        initialized = false
    }

    private fun location(pipeline: GlesPipeline, name: String): Int =
        pipeline.locations.getOrPut(name) { glGetUniformLocation(pipeline.id, name) }

    private fun setUniformMat4(pipeline: GlesPipeline, name: String, value: FloatArray) {
        val loc = location(pipeline, name)
        if (loc >= 0) glUniformMatrix4fv(loc, 1, false, value, 0)
    }

    private fun linkProgram(vertex: String, fragment: String): Int {
        val vs = compileShader(GL_VERTEX_SHADER, vertex, "Vertex")
        val fs = compileShader(GL_FRAGMENT_SHADER, fragment, "Fragment")
        val program = glCreateProgram()
        ownedPrograms.add(program)
        glAttachShader(program, vs)
        glAttachShader(program, fs)
        glLinkProgram(program)
        glGetProgramiv(program, GL_LINK_STATUS, tmpIds, 0)
        if (tmpIds[0] == GL_FALSE) {
            val log = glGetProgramInfoLog(program)
            glDeleteShader(vs)
            glDeleteShader(fs)
            error("GLES program link:\n$log")
        }
        glDeleteShader(vs)
        glDeleteShader(fs)
        return program
    }

    private fun compileShader(type: Int, source: String, label: String): Int {
        val shader = glCreateShader(type)
        glShaderSource(shader, source)
        glCompileShader(shader)
        glGetShaderiv(shader, GL_COMPILE_STATUS, tmpIds, 0)
        if (tmpIds[0] == GL_FALSE) {
            val log = glGetShaderInfoLog(shader)
            glDeleteShader(shader)
            error("GLES $label shader:\n$log")
        }
        return shader
    }

    private class GlesBuffer(
        val id: Int,
        val target: Int,
        override var sizeBytes: Int,
        val usage: GfxBufferUsage
    ) : GfxBuffer

    private class GlesTexture(
        val id: Int,
        override val width: Int,
        override val height: Int,
        override val logicalWidth: Int = width,
        override val logicalHeight: Int = height
    ) : GfxTexture

    private class GlesRenderTarget(
        val fboId: Int,
        var colorTextureImpl: GlesTexture,
        val depthRboId: Int,
        val withDepth: Boolean,
        val linearFilter: Boolean,
        override var width: Int,
        override var height: Int
    ) : GfxRenderTarget {
        override val colorTexture: GfxTexture get() = colorTextureImpl
    }

    private class GlesPipeline(val id: Int, override val desc: GfxPipelineDesc) : GfxPipeline {
        val locations = HashMap<String, Int>()
    }

    data class GpuLimitsSnapshot(
        val maxTextureSize: Int,
        val rendererInfo: String
    )

    companion object {
        @Volatile
        var lastKnownGpuLimits: GpuLimitsSnapshot? = null
            private set
    }
}
