package com.adoktl.platform.desktop.gfx

import com.adoktl.render.gfx.*
import com.adoktl.util.DebugLog
import org.lwjgl.BufferUtils
import org.lwjgl.opengl.GL
import org.lwjgl.opengl.GL33.*
import org.lwjgl.system.MemoryUtil
import java.nio.ByteBuffer

/**
 * OpenGL 3.3 core implementation of [GfxDevice].
 *
 * This class knows nothing about the game; it only implements the backend
 * contract. Future Vulkan/D3D12 backends implement the same interface.
 */
class GlDevice : GfxDevice, DesktopNativeTextureDevice {

    override val backend: GfxBackendType = GfxBackendType.OPENGL
    override val backendInfo: String = "OpenGL 3.3 Core (LWJGL)"

    private var vao = 0
    private var initialized = false
    private var currentPipeline: GlPipeline? = null
    private var currentCamera: FloatArray? = null
    private var currentFboId = 0
    private val filterProgramCache = HashMap<String, Int>()
    private val ownedTextures = ArrayList<Int>()
    private val ownedBuffers = ArrayList<Int>()
    private val ownedFbos = ArrayList<Int>()
    private val ownedRbos = ArrayList<Int>()
    private val ownedPrograms = ArrayList<Int>()
    private var uploadScratch: ByteBuffer? = null
    private var scratchFloat = BufferUtils.createFloatBuffer(65536)
    private var scratchInt = BufferUtils.createIntBuffer(32768)

    private var drawCalls = 0
    private var triangles = 0
    private var instances = 0
    var maxTextureSize: Int = 8192
        private set

    override val stats: GfxStats
        get() = GfxStats(drawCalls, triangles, instances)

    fun init() {
        if (initialized) return
        vao = glGenVertexArrays()
        glBindVertexArray(vao)
        glEnable(GL_BLEND)
        glDisable(GL_DEPTH_TEST)
        glDepthFunc(GL_LEQUAL)
        glDisable(GL_CULL_FACE)
        queryAndCacheGpuMemory()
        initialized = true
    }

    fun queryAndCacheGpuMemory(): GpuMemorySnapshot {
        val maxTex = glGetInteger(GL_MAX_TEXTURE_SIZE).coerceAtLeast(1024)
        maxTextureSize = maxTex
        var dedicatedBytes: Long? = null
        var availableBytes: Long? = null
        try {
            val caps = GL.getCapabilities()
            if (caps.GL_NVX_gpu_memory_info) {
                val dedKb = glGetInteger(0x9047)
                val availKb = glGetInteger(0x9049)
                if (dedKb > 0) dedicatedBytes = dedKb.toLong() * 1024L
                if (availKb > 0) availableBytes = availKb.toLong() * 1024L
            } else if (caps.GL_ATI_meminfo) {
                val buf = IntArray(4)
                glGetIntegerv(0x87FC, buf)
                if (buf[0] > 0) availableBytes = buf[0].toLong() * 1024L
            }
        } catch (_: Throwable) {
        }
        return GpuMemorySnapshot(maxTex, dedicatedBytes, availableBytes).also {
            lastKnownGpuMemory = it
        }
    }

    override fun createBuffer(desc: GfxBufferDesc, floatData: FloatArray?, intData: IntArray?): GfxBuffer {
        val id = glGenBuffers()
        ownedBuffers.add(id)
        val target = if (desc.kind == GfxBufferKind.INDEX) GL_ELEMENT_ARRAY_BUFFER else GL_ARRAY_BUFFER
        glBindBuffer(target, id)
        val usage = if (desc.usage == GfxBufferUsage.DYNAMIC) GL_DYNAMIC_DRAW else GL_STATIC_DRAW
        when {
            floatData != null -> {
                val buffer = BufferUtils.createFloatBuffer(floatData.size)
                buffer.put(floatData).flip()
                glBufferData(target, buffer, usage)
            }
            intData != null -> {
                val buffer = BufferUtils.createIntBuffer(intData.size)
                buffer.put(intData).flip()
                glBufferData(target, buffer, usage)
            }
            else -> glBufferData(target, desc.sizeBytes.toLong(), usage)
        }
        return GlBuffer(id, target, desc.sizeBytes, desc.usage)
    }

    override fun updateBuffer(buffer: GfxBuffer, floatData: FloatArray, count: Int) {
        if (count <= 0) return
        val b = buffer as GlBuffer
        glBindBuffer(b.target, b.id)
        val bytes = count * 4
        if (count > scratchFloat.capacity()) {
            var newCap = scratchFloat.capacity()
            while (newCap < count) newCap *= 2
            scratchFloat = BufferUtils.createFloatBuffer(newCap)
        }
        scratchFloat.clear()
        scratchFloat.put(floatData, 0, count)
        scratchFloat.flip()
        if (bytes > b.sizeBytes) {
            glBufferData(b.target, scratchFloat, GL_DYNAMIC_DRAW)
            b.sizeBytes = bytes
        } else {
            glBufferSubData(b.target, 0L, scratchFloat)
        }
    }

    override fun updateIndexBuffer(buffer: GfxBuffer, intData: IntArray, count: Int) {
        if (count <= 0) return
        val b = buffer as GlBuffer
        glBindBuffer(b.target, b.id)
        val bytes = count * 4
        if (count > scratchInt.capacity()) {
            var newCap = scratchInt.capacity()
            while (newCap < count) newCap *= 2
            scratchInt = BufferUtils.createIntBuffer(newCap)
        }
        scratchInt.clear()
        scratchInt.put(intData, 0, count)
        scratchInt.flip()
        if (bytes > b.sizeBytes) {
            glBufferData(b.target, scratchInt, GL_DYNAMIC_DRAW)
            b.sizeBytes = bytes
        } else {
            glBufferSubData(b.target, 0L, scratchInt)
        }
    }

    override fun createTexture(desc: GfxTextureDesc, rgbaPixels: ByteArray): GfxTexture {
        val pixels = ensureUploadScratch(rgbaPixels.size)
        pixels.clear()
        pixels.put(rgbaPixels).flip()
        return createTextureDirect(desc, pixels)
    }

    override fun createTextureDirect(desc: GfxTextureDesc, rgbaBuffer: ByteBuffer): GfxTexture {
        val id = glGenTextures()
        ownedTextures.add(id)
        glBindTexture(GL_TEXTURE_2D, id)
        val internal = if (desc.format == GfxTextureFormat.RGBA8_SRGB) GL_SRGB8_ALPHA8 else GL_RGBA8
        var uploadW = desc.width
        var uploadH = desc.height
        val src = if (rgbaBuffer.isDirect) {
            rgbaBuffer.duplicate()
        } else {
            ensureUploadScratch(rgbaBuffer.remaining()).also { scratch ->
                scratch.clear()
                scratch.put(rgbaBuffer.duplicate()).flip()
            }
        }
        while (glGetError() != GL_NO_ERROR) { /* clear prior GL error */ }
        val uploadedOk = try {
            glTexImage2D(GL_TEXTURE_2D, 0, internal, uploadW, uploadH, 0, GL_RGBA, GL_UNSIGNED_BYTE, src)
            glGetError() == GL_NO_ERROR
        } catch (t: Throwable) {
            DebugLog.log("Texture upload failed (${uploadW}x${uploadH}): ${t.message}")
            false
        }
        if (!uploadedOk) {
            DebugLog.log("GPU rejected ${uploadW}x${uploadH} texture (OOM or >GL_MAX_TEXTURE_SIZE=$maxTextureSize); using 1x1 placeholder")
            uploadW = 1
            uploadH = 1
            val blank = ensureUploadScratch(4)
            blank.clear()
            blank.putInt(0).flip()
            glTexImage2D(GL_TEXTURE_2D, 0, internal, 1, 1, 0, GL_RGBA, GL_UNSIGNED_BYTE, blank)
        }
        val wrap = if (desc.clampToEdge) GL_CLAMP_TO_EDGE else GL_REPEAT
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, wrap)
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, wrap)
        val filter = if (desc.linearFilter) GL_LINEAR else GL_NEAREST
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, filter)
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, filter)
        if (desc.generateMipmaps) glGenerateMipmap(GL_TEXTURE_2D)
        return GlTexture(id, uploadW, uploadH, desc.logicalWidth, desc.logicalHeight)
    }

    private fun ensureUploadScratch(neededBytes: Int): ByteBuffer {
        val cur = uploadScratch
        if (cur != null && cur.capacity() >= neededBytes) return cur
        if (cur != null) MemoryUtil.memFree(cur)
        val alloc = neededBytes.coerceAtLeast(65536)
        return MemoryUtil.memAlloc(alloc).also { uploadScratch = it }
    }

    fun releaseUploadScratch() {
        uploadScratch?.let { MemoryUtil.memFree(it) }
        uploadScratch = null
    }

    override fun createPipeline(desc: GfxPipelineDesc): GfxPipeline {
        val (vs, fs) = shaderSources(desc.key)
        val program = linkProgram(vs, fs)
        return GlPipeline(program, desc)
    }

    override fun createFilterPipeline(filterName: String, desc: GfxPipelineDesc): GfxPipeline {
        val key = GlFilterShaders.resolveKey(filterName)
        val program = filterProgramCache.getOrPut(key) {
            linkProgram(
                GlShaders.filterVertexSource(GlShaderProfile.GL_330_CORE),
                GlFilterShaders.fragmentSource(key, GlShaderProfile.GL_330_CORE)
            )
        }
        return GlPipeline(program, desc)
    }

    override fun createRenderTarget(
        width: Int,
        height: Int,
        withDepth: Boolean,
        linearFilter: Boolean
    ): GfxRenderTarget {
        val w = width.coerceAtLeast(1)
        val h = height.coerceAtLeast(1)
        val texId = glGenTextures()
        ownedTextures.add(texId)
        glBindTexture(GL_TEXTURE_2D, texId)
        glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA8, w, h, 0, GL_RGBA, GL_UNSIGNED_BYTE, 0L)
        val flt = if (linearFilter) GL_LINEAR else GL_NEAREST
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, flt)
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, flt)
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE)
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE)

        val fboId = glGenFramebuffers()
        ownedFbos.add(fboId)
        glBindFramebuffer(GL_FRAMEBUFFER, fboId)
        glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, texId, 0)
        var depthId = 0
        if (withDepth) {
            depthId = glGenRenderbuffers()
            ownedRbos.add(depthId)
            glBindRenderbuffer(GL_RENDERBUFFER, depthId)
            glRenderbufferStorage(GL_RENDERBUFFER, GL_DEPTH_COMPONENT24, w, h)
            glFramebufferRenderbuffer(GL_FRAMEBUFFER, GL_DEPTH_ATTACHMENT, GL_RENDERBUFFER, depthId)
        }
        glBindFramebuffer(GL_FRAMEBUFFER, currentFboId)
        return GlRenderTarget(fboId, GlTexture(texId, w, h), depthId, withDepth, linearFilter, w, h)
    }

    override fun resizeRenderTarget(target: GfxRenderTarget, width: Int, height: Int): GfxRenderTarget {
        val rt = target as GlRenderTarget
        val w = width.coerceAtLeast(1)
        val h = height.coerceAtLeast(1)
        if (rt.width == w && rt.height == h) return rt
        glBindTexture(GL_TEXTURE_2D, rt.colorTextureImpl.id)
        glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA8, w, h, 0, GL_RGBA, GL_UNSIGNED_BYTE, 0L)
        if (rt.withDepth && rt.depthRboId != 0) {
            glBindRenderbuffer(GL_RENDERBUFFER, rt.depthRboId)
            glRenderbufferStorage(GL_RENDERBUFFER, GL_DEPTH_COMPONENT24, w, h)
        }
        rt.width = w
        rt.height = h
        rt.colorTextureImpl = GlTexture(rt.colorTextureImpl.id, w, h)
        return rt
    }

    override fun bindRenderTarget(target: GfxRenderTarget?, viewport: GfxViewport?, clear: GfxClearColor?) {
        val fbo = (target as? GlRenderTarget)?.fboId ?: 0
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
        val s = src as? GlRenderTarget ?: return
        val d = dst as? GlRenderTarget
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
        // The AWTGLCanvas swaps buffers after paintGL.
    }

    override fun setCamera(viewProjection: FloatArray) {
        currentCamera = viewProjection.copyOf()
        currentPipeline?.let { setUniformMat4(it.id, "uViewProj", currentCamera!!) }
    }

    override fun bindPipeline(pipeline: GfxPipeline) {
        val p = pipeline as GlPipeline
        currentPipeline = p
        glUseProgram(p.id)
        applyState(p.desc)
        for (i in 0 until 16) glDisableVertexAttribArray(i)
        currentCamera?.let { setUniformMat4(p.id, "uViewProj", it) }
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
        val b = buffer as GlBuffer
        glBindBuffer(GL_ARRAY_BUFFER, b.id)
        for (attr in p.desc.vertexLayout.attributes) {
            glEnableVertexAttribArray(attr.location)
            glVertexAttribPointer(
                attr.location,
                attr.components,
                GL_FLOAT,
                false,
                p.desc.vertexLayout.strideBytes,
                attr.offsetBytes.toLong()
            )
            glVertexAttribDivisor(attr.location, attr.divisor)
        }
    }

    override fun bindIndexBuffer(buffer: GfxBuffer) {
        val b = buffer as GlBuffer
        glBindBuffer(GL_ELEMENT_ARRAY_BUFFER, b.id)
    }

    override fun bindInstanceBuffer(buffer: GfxBuffer) {
        val p = currentPipeline ?: return
        val layout = p.desc.instanceLayout ?: return
        val b = buffer as GlBuffer
        glBindBuffer(GL_ARRAY_BUFFER, b.id)
        for (attr in layout.attributes) {
            glEnableVertexAttribArray(attr.location)
            glVertexAttribPointer(
                attr.location,
                attr.components,
                GL_FLOAT,
                false,
                layout.strideBytes,
                attr.offsetBytes.toLong()
            )
            glVertexAttribDivisor(attr.location, attr.divisor)
        }
    }

    override fun setUniform1f(name: String, value: Float) {
        val p = currentPipeline ?: return
        glUniform1f(location(p, name), value)
    }

    override fun setUniform2f(name: String, x: Float, y: Float) {
        val p = currentPipeline ?: return
        glUniform2f(location(p, name), x, y)
    }

    override fun setUniform3f(name: String, x: Float, y: Float, z: Float) {
        val p = currentPipeline ?: return
        glUniform3f(location(p, name), x, y, z)
    }

    override fun setUniform4f(name: String, x: Float, y: Float, z: Float, w: Float) {
        val p = currentPipeline ?: return
        glUniform4f(location(p, name), x, y, z, w)
    }

    override fun setUniformMat4(name: String, value: FloatArray) {
        val p = currentPipeline ?: return
        glUniformMatrix4fv(location(p, name), false, value)
    }

    override fun setUniformTexture(name: String, texture: GfxTexture, unit: Int) {
        val p = currentPipeline ?: return
        val t = texture as GlTexture
        glActiveTexture(GL_TEXTURE0 + unit)
        glBindTexture(GL_TEXTURE_2D, t.id)
        glUniform1i(location(p, name), unit)
    }

    override fun drawIndexed(indexCount: Int, instanceCount: Int) {
        if (indexCount <= 0) return
        glDrawElementsInstanced(GL_TRIANGLES, indexCount, GL_UNSIGNED_INT, 0L, instanceCount)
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
            for (t in ownedTextures) glDeleteTextures(t)
            for (b in ownedBuffers) glDeleteBuffers(b)
            for (f in ownedFbos) glDeleteFramebuffers(f)
            for (r in ownedRbos) glDeleteRenderbuffers(r)
            for (p in ownedPrograms) glDeleteProgram(p)
            if (vao != 0) glDeleteVertexArrays(vao)
        } catch (_: Exception) {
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

    override fun dispose() {
        releaseUploadScratch()
        currentPipeline = null
        initialized = false
    }

    private fun location(pipeline: GlPipeline, name: String): Int {
        return pipeline.locations.getOrPut(name) { glGetUniformLocation(pipeline.id, name) }
    }

    private fun setUniformMat4(program: Int, name: String, value: FloatArray) {
        val loc = glGetUniformLocation(program, name)
        if (loc >= 0) glUniformMatrix4fv(loc, false, value)
    }

    private fun linkProgram(vertex: String, fragment: String): Int {
        val vs = glCreateShader(GL_VERTEX_SHADER)
        glShaderSource(vs, vertex)
        glCompileShader(vs)
        if (glGetShaderi(vs, GL_COMPILE_STATUS) == GL_FALSE) {
            error("Vertex shader:\n${glGetShaderInfoLog(vs)}")
        }
        val fs = glCreateShader(GL_FRAGMENT_SHADER)
        glShaderSource(fs, fragment)
        glCompileShader(fs)
        if (glGetShaderi(fs, GL_COMPILE_STATUS) == GL_FALSE) {
            error("Fragment shader:\n${glGetShaderInfoLog(fs)}")
        }
        val program = glCreateProgram()
        ownedPrograms.add(program)
        glAttachShader(program, vs)
        glAttachShader(program, fs)
        glLinkProgram(program)
        if (glGetProgrami(program, GL_LINK_STATUS) == GL_FALSE) {
            error("Program link:\n${glGetProgramInfoLog(program)}")
        }
        glDeleteShader(vs)
        glDeleteShader(fs)
        return program
    }

    private fun shaderSources(key: GfxPipelineKey): Pair<String, String> =
        GlShaders.shaderSources(key, GlShaderProfile.GL_330_CORE)

    private class GlBuffer(
        val id: Int,
        val target: Int,
        override var sizeBytes: Int,
        val usage: GfxBufferUsage
    ) : GfxBuffer

    private class GlTexture(
        val id: Int,
        override val width: Int,
        override val height: Int,
        override val logicalWidth: Int = width,
        override val logicalHeight: Int = height
    ) : GfxTexture

    private class GlRenderTarget(
        val fboId: Int,
        var colorTextureImpl: GlTexture,
        val depthRboId: Int,
        val withDepth: Boolean,
        val linearFilter: Boolean,
        override var width: Int,
        override var height: Int
    ) : GfxRenderTarget {
        override val colorTexture: GfxTexture get() = colorTextureImpl
    }

    private class GlPipeline(val id: Int, override val desc: GfxPipelineDesc) : GfxPipeline {
        val locations = HashMap<String, Int>()
    }

    data class GpuMemorySnapshot(
        val maxTextureSize: Int,
        val dedicatedVramBytes: Long?,
        val availableVramBytes: Long?
    )

    companion object {
        @Volatile
        var lastKnownGpuMemory: GpuMemorySnapshot? = null
            internal set
    }
}
