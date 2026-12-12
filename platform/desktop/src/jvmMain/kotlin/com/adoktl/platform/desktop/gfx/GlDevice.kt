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
class GlDevice : GfxDevice {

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
        val id = glGenTextures()
        ownedTextures.add(id)
        glBindTexture(GL_TEXTURE_2D, id)
        val internal = if (desc.format == GfxTextureFormat.RGBA8_SRGB) GL_SRGB8_ALPHA8 else GL_RGBA8
        var uploadW = desc.width
        var uploadH = desc.height
        while (glGetError() != GL_NO_ERROR) { /* clear prior GL error */ }
        val uploadedOk = try {
            val pixels = ensureUploadScratch(rgbaPixels.size)
            pixels.clear()
            pixels.put(rgbaPixels).flip()
            glTexImage2D(GL_TEXTURE_2D, 0, internal, uploadW, uploadH, 0, GL_RGBA, GL_UNSIGNED_BYTE, pixels)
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
            linkProgram(GlFilterShaders.FULLSCREEN_VERT, GlFilterShaders.fragmentSource(key))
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

    private fun shaderSources(key: GfxPipelineKey): Pair<String, String> = when (key) {
        GfxPipelineKey.TILE -> TILE_VERT to TILE_FRAG
        GfxPipelineKey.SPRITE -> SPRITE_VERT to SPRITE_FRAG
        GfxPipelineKey.TRAIL -> TRAIL_VERT to TRAIL_FRAG
        GfxPipelineKey.TEXT -> SPRITE_VERT to SPRITE_FRAG
        GfxPipelineKey.FLASH -> FLASH_VERT to FLASH_FRAG
        GfxPipelineKey.HOLD -> HOLD_VERT to HOLD_FRAG
        GfxPipelineKey.DECO -> DECO_VERT to DECO_FRAG
        GfxPipelineKey.SCREEN_EFFECT -> SCREEN_EFFECT_VERT to SCREEN_EFFECT_FRAG
        GfxPipelineKey.FILTER -> GlFilterShaders.FULLSCREEN_VERT to GlFilterShaders.fragmentSource("Passthrough")
    }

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
            private set

        private val TILE_VERT = """
#version 330 core
layout(location = 0) in vec3 aPos;
layout(location = 1) in vec3 aColor;
layout(location = 2) in vec2 aUv;
layout(location = 3) in vec4 iModel0;
layout(location = 4) in vec4 iModel1;
layout(location = 5) in vec4 iModel2;
layout(location = 6) in vec4 iModel3;
layout(location = 7) in vec3 iColor;
layout(location = 8) in vec3 iBgColor;
layout(location = 9) in float iOpacity;
layout(location = 10) in float iTexSeed;
layout(location = 11) in float iFloorIconType;
layout(location = 12) in float iFloorIconAngle;
layout(location = 13) in float iIconScale;
uniform mat4 uViewProj;
out vec3 vColor;
out vec3 vInstanceColor;
out vec3 vInstanceBgColor;
out float vOpacity;
out float vTexSeed;
out vec2 vWorldPosition;
out vec2 vUv;
out vec2 vIconLocalPos;
out float vFloorIconType;
out float vFloorIconAngle;
out float vIconScale;
void main() {
    mat4 model = mat4(iModel0, iModel1, iModel2, iModel3);
    vec4 world = model * vec4(aPos, 1.0);
    vColor = aColor;
    vInstanceColor = iColor;
    vInstanceBgColor = iBgColor;
    vOpacity = iOpacity;
    vTexSeed = iTexSeed;
    vWorldPosition = world.xy;
    vUv = aUv;
    vIconLocalPos = aPos.xy;
    vFloorIconType = iFloorIconType;
    vFloorIconAngle = iFloorIconAngle;
    vIconScale = iIconScale;
    gl_Position = uViewProj * world;
}
"""

        private val TILE_FRAG = """
#version 330 core
in vec3 vColor;
in vec3 vInstanceColor;
in vec3 vInstanceBgColor;
in float vOpacity;
in float vTexSeed;
in vec2 vWorldPosition;
in vec2 vUv;
in vec2 vIconLocalPos;
in float vFloorIconType;
in float vFloorIconAngle;
in float vIconScale;
uniform sampler2D uTileTexture;
uniform float uTexScale;
uniform float uTextureEnabled;
uniform sampler2D uIconAtlas;
uniform float uIconAtlasCols;
uniform float uIconSize;
uniform sampler2D uTrackEdge;
uniform float uEdgeGradient;
uniform float uEdgeTune;
uniform float uEdgeBaseBorder;
out vec4 fragColor;
vec3 srgbToLinear(vec3 c) {
    return pow(max(c, vec3(0.0)), vec3(2.2));
}
vec3 linearToSrgb(vec3 c) {
    return pow(max(c, vec3(0.0)), vec3(1.0 / 2.2));
}
void main() {
    if (vOpacity < 0.005) discard;
    vec3 instColor = srgbToLinear(vInstanceColor);
    vec3 instBgColor = srgbToLinear(vInstanceBgColor);
    vec3 color;
    if (uEdgeGradient > 0.5) {
        vec3 base = mix(instColor, instBgColor, uEdgeBaseBorder);
        vec3 edge = srgbToLinear(texture(uTrackEdge, vec2(0.5, clamp(vUv.y, 0.0, 1.0))).rgb);
        color = base * min(edge * uEdgeTune, vec3(1.0));
    } else {
        color = mix(instBgColor, instColor, vColor.r);
    }
    if (vTexSeed > 0.5 && uTextureEnabled > 0.5) {
        vec2 uv = vWorldPosition * uTexScale;
        float angle = vTexSeed * 6.2832;
        float c = cos(angle);
        float s = sin(angle);
        uv = vec2(uv.x * c - uv.y * s, uv.x * s + uv.y * c);
        uv += vec2(vTexSeed * 3.7, vTexSeed * 1.3);
        vec4 texColor = texture(uTileTexture, uv);
        if (texColor.a < 0.05) discard;
        color *= srgbToLinear(texColor.rgb);
    }
    if (vFloorIconType > 0.5 && uIconSize > 0.0) {
        float iconAngle = -vFloorIconAngle;
        float c = cos(iconAngle);
        float s = sin(iconAngle);
        vec2 rotatedPos = vec2(
            vIconLocalPos.x * c - vIconLocalPos.y * s,
            vIconLocalPos.x * s + vIconLocalPos.y * c
        );
        if (vIconScale < 0.0) rotatedPos.x = -rotatedPos.x;
        vec2 iconUv = clamp(rotatedPos / (uIconSize * max(abs(vIconScale), 0.0001)) + 0.5, 0.004, 0.996);
        iconUv.x = iconUv.x / uIconAtlasCols + (vFloorIconType - 1.0) / uIconAtlasCols;
        vec4 iconColor = texture(uIconAtlas, iconUv);
        if (iconColor.a > 0.1) {
            color = mix(color, srgbToLinear(iconColor.rgb), iconColor.a);
        }
    }
    fragColor = vec4(linearToSrgb(color), vOpacity);
}
"""

        private val SPRITE_VERT = """
#version 330 core
layout(location = 0) in vec3 aPos;
layout(location = 1) in vec2 aUv;
layout(location = 2) in vec4 iModel0;
layout(location = 3) in vec4 iModel1;
layout(location = 4) in vec4 iModel2;
layout(location = 5) in vec4 iModel3;
layout(location = 6) in vec4 iColor;
uniform mat4 uViewProj;
out vec2 vUv;
out vec4 vColor;
void main() {
    mat4 model = mat4(iModel0, iModel1, iModel2, iModel3);
    vUv = aUv;
    vColor = iColor;
    gl_Position = uViewProj * model * vec4(aPos, 1.0);
}
"""

        private val SPRITE_FRAG = """
#version 330 core
in vec2 vUv;
in vec4 vColor;
uniform sampler2D uPlanetTexture;
uniform float uUseTexture;
uniform float uFrame;
uniform vec4 uTint;
out vec4 fragColor;
void main() {
    if (uUseTexture > 0.5) {
        vec2 uv = vec2(vUv.x / 11.0 + uFrame / 11.0, vUv.y);
        vec4 tex = texture(uPlanetTexture, uv);
        if (tex.a < 0.01) discard;
        fragColor = vec4(tex.rgb * uTint.rgb * vColor.rgb, tex.a * vColor.a);
        return;
    }
    vec2 centered = vUv * 2.0 - 1.0;
    float d = length(centered);
    float body = 1.0 - smoothstep(0.86, 1.0, d);
    float glow = exp(-d * d * 3.0) * 0.35;
    float alpha = clamp(body + glow * (1.0 - body), 0.0, 1.0);
    if (alpha <= 0.004) discard;
    vec3 color = vColor.rgb * (0.85 + 0.15 * body);
    fragColor = vec4(color, alpha * vColor.a);
}
"""

        private val TRAIL_VERT = """
#version 330 core
layout(location = 0) in vec3 aPos;
layout(location = 1) in vec4 aColor;
layout(location = 2) in vec2 aUv;
uniform mat4 uViewProj;
out vec4 vColor;
out vec2 vUv;
void main() {
    vColor = aColor;
    vUv = aUv;
    gl_Position = uViewProj * vec4(aPos, 1.0);
}
"""

        private val TRAIL_FRAG = """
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

        private val FLASH_VERT = """
#version 330 core
layout(location = 0) in vec3 aPos;
void main() {
    gl_Position = vec4(aPos, 1.0);
}
"""

        private val FLASH_FRAG = """
#version 330 core
uniform vec4 uColor;
out vec4 fragColor;
void main() {
    fragColor = uColor;
}
"""

        private val HOLD_VERT = """
#version 330 core
layout(location = 0) in vec3 aPos;
layout(location = 1) in vec2 aUv;
uniform mat4 uViewProj;
uniform vec2 uOffset;
out vec2 vUv;
void main() {
    vUv = aUv;
    gl_Position = uViewProj * vec4(aPos.xy + uOffset, aPos.z, 1.0);
}
"""

        private val HOLD_FRAG = """
#version 330 core
uniform sampler2D uMap;
uniform float uCompletion;
uniform vec3 uColor;
uniform float uOpacity;
in vec2 vUv;
out vec4 fragColor;
void main() {
    vec4 tex = texture(uMap, vUv);
    float filled = vUv.y <= uCompletion ? 1.0 : 0.0;
    vec3 base = tex.rgb;
    vec3 col = base * mix(0.55, 1.15, filled);
    col = mix(col, col * uColor, 0.35 * filled);
    float core = smoothstep(0.4, 0.0, abs(vUv.x - 0.5));
    col = mix(col, vec3(1.0), core * mix(0.25, 0.5, filled));
    float a = tex.a * uOpacity;
    if (a <= 0.003) discard;
    fragColor = vec4(col, a);
}
"""

        private val DECO_VERT = """
#version 330 core
layout(location = 0) in vec3 aPos;
layout(location = 1) in vec2 aUv;
uniform mat4 uViewProj;
uniform mat4 uModel;
out vec2 vUv;
out vec2 vWorldPos;
void main() {
    vec4 wp = uModel * vec4(aPos, 1.0);
    vUv = aUv;
    vWorldPos = wp.xy;
    gl_Position = uViewProj * wp;
}
"""

        private val DECO_FRAG = """
#version 330 core
in vec2 vUv;
in vec2 vWorldPos;
uniform sampler2D uMap;
uniform sampler2D uBgTex;
uniform vec4 uColor;
uniform vec2 uTileRepeat;
uniform float uBlendMode;
uniform vec2 uViewportSize;
uniform float uMaskMode;
uniform float uMaskCount;
uniform sampler2D uMaskTex0;
uniform sampler2D uMaskTex1;
uniform sampler2D uMaskTex2;
uniform sampler2D uMaskTex3;
uniform mat4 uMaskInv0;
uniform mat4 uMaskInv1;
uniform mat4 uMaskInv2;
uniform mat4 uMaskInv3;
uniform vec2 uMaskTile0;
uniform vec2 uMaskTile1;
uniform vec2 uMaskTile2;
uniform vec2 uMaskTile3;
out vec4 fragColor;

bool hitMask(sampler2D tex, mat4 invMat, vec2 tileRep) {
    vec2 lp = (invMat * vec4(vWorldPos, 0.0, 1.0)).xy + 0.5;
    if (lp.x < 0.0 || lp.x > 1.0 || lp.y < 0.0 || lp.y > 1.0) return false;
    return texture(tex, fract(lp * tileRep)).a > 0.2;
}

void main() {
    vec2 uv = fract(vUv * max(uTileRepeat, vec2(0.001)));
    vec4 tex = texture(uMap, uv) * uColor;
    if (uMaskMode > 0.5 && uMaskCount > 0.5) {
        bool masked = false;
        if (uMaskCount > 0.5) masked = masked || hitMask(uMaskTex0, uMaskInv0, uMaskTile0);
        if (uMaskCount > 1.5) masked = masked || hitMask(uMaskTex1, uMaskInv1, uMaskTile1);
        if (uMaskCount > 2.5) masked = masked || hitMask(uMaskTex2, uMaskInv2, uMaskTile2);
        if (uMaskCount > 3.5) masked = masked || hitMask(uMaskTex3, uMaskInv3, uMaskTile3);
        if (uMaskMode < 1.5 && !masked) discard;
        if (uMaskMode > 1.5 && masked) discard;
    }
    if (tex.a <= 0.002) discard;

    int bm = int(uBlendMode + 0.5);
    if (bm == 1) {
        // Screen (SrcBlend = OneMinusDstColor, DstBlend = One): output c.rgb * c.a
        fragColor = vec4(tex.rgb * tex.a, 0.0);
    } else if (bm == 2) {
        // LinearDodge (Additive under premultiplied pipeline): alpha = 0
        fragColor = vec4(tex.rgb * tex.a, 0.0);
    } else if (bm == 6) {
        // Multiply (SrcBlend = DstColor, DstBlend = Zero): lerp(1, rgb, alpha)
        fragColor = vec4(mix(vec3(1.0), tex.rgb, tex.a), 1.0);
    } else if (bm == 3 || bm == 4 || bm == 5) {
        // Screen-space readback blend (Overlay / SoftLight / Difference)
        vec2 suv = clamp(gl_FragCoord.xy / max(uViewportSize, vec2(1.0)), 0.0, 1.0);
        vec3 dst = texture(uBgTex, suv).rgb;
        vec3 b = tex.rgb;
        vec3 res;
        if (bm == 3) {
            res = vec3(
                dst.r > 0.5 ? 1.0 - 2.0 * (1.0 - dst.r) * (1.0 - b.r) : 2.0 * dst.r * b.r,
                dst.g > 0.5 ? 1.0 - 2.0 * (1.0 - dst.g) * (1.0 - b.g) : 2.0 * dst.g * b.g,
                dst.b > 0.5 ? 1.0 - 2.0 * (1.0 - dst.b) * (1.0 - b.b) : 2.0 * dst.b * b.b
            );
        } else if (bm == 4) {
            res = (1.0 - dst) * dst * b + dst * (1.0 - (1.0 - dst) * (1.0 - b));
        } else {
            res = abs(dst - b);
        }
        fragColor = vec4(mix(dst, res, tex.a), 1.0);
    } else {
        // Normal (premultiplied)
        fragColor = vec4(tex.rgb * tex.a, tex.a);
    }
}
"""

        private val SCREEN_EFFECT_VERT = """
#version 330 core
layout(location = 0) in vec3 aPos;
layout(location = 1) in vec2 aUv;
out vec2 vUv;
void main() {
    vUv = aUv;
    gl_Position = vec4(aPos, 1.0);
}
"""

        private val SCREEN_EFFECT_FRAG = """
#version 330 core
in vec2 vUv;
uniform sampler2D uSourceTex;
uniform sampler2D uBloomTex;
uniform vec2 uSourceTexel;
uniform vec2 uTile;
uniform vec2 uScroll;
uniform vec4 uParam0;
uniform vec4 uParam1;
uniform float uParam2;
uniform float uPass;
out vec4 fragColor;

vec4 blur5(vec2 uv) {
    vec2 a = uSourceTexel * uParam0.xy;
    vec2 b = uSourceTexel * uParam0.zw;
    vec4 center = texture(uSourceTex, clamp(uv, 0.0, 1.0));
    vec4 sum = texture(uSourceTex, clamp(uv + a, 0.0, 1.0))
             + texture(uSourceTex, clamp(uv - a, 0.0, 1.0))
             + texture(uSourceTex, clamp(uv + b, 0.0, 1.0))
             + texture(uSourceTex, clamp(uv - b, 0.0, 1.0));
    return 0.182 * center + 0.2045 * sum;
}

void main() {
    int pass = int(uPass + 0.5);
    if (pass == 0) {
        fragColor = texture(uSourceTex, fract(vUv * max(uTile, vec2(0.001))));
    } else if (pass == 1) {
        fragColor = texture(uSourceTex, fract(vUv + uScroll));
    } else if (pass == 2) {
        vec4 col = clamp(texture(uSourceTex, clamp(vUv, 0.0, 1.0)), 0.0, 1.0);
        float lum = dot(col.rgb, vec3(0.3, 0.59, 0.11));
        fragColor = lum < uParam2 ? vec4(0.0) : col;
    } else if (pass == 3) {
        fragColor = blur5(vUv);
    } else if (pass == 4) {
        vec4 center = texture(uSourceTex, clamp(vUv, 0.0, 1.0));
        vec4 blurred = blur5(vUv);
        fragColor = mix(center, blurred, uParam2);
    } else if (pass == 5) {
        vec4 col = clamp(texture(uSourceTex, clamp(vUv, 0.0, 1.0)), 0.0, 1.0);
        vec4 bloom = texture(uBloomTex, clamp(vUv, 0.0, 1.0)) * uParam1 * uParam0.x;
        fragColor = col + bloom;
    } else {
        fragColor = texture(uSourceTex, clamp(vUv, 0.0, 1.0));
    }
}
"""
    }
}
