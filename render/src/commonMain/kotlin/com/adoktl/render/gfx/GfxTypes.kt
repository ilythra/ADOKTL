package com.adoktl.render.gfx

/** Graphics backends that ADOKTL targets. */
enum class GfxBackendType { OPENGL, OPENGLES, VULKAN, DIRECT3D11, DIRECT3D12 }

enum class GfxBufferKind { VERTEX, INDEX, INSTANCE, UNIFORM }

enum class GfxBufferUsage { STATIC, DYNAMIC }

enum class GfxTextureFormat { RGBA8, RGBA8_SRGB, R8 }

enum class GfxBlendMode {
    /** No blending. */
    OPAQUE,

    /** Standard source-alpha blending. */
    ALPHA,

    /** Premultiplied alpha (src = 1, dst = 1 - srcA). */
    PREMULTIPLIED,

    /** Additive blending. */
    ADDITIVE,

    /** Screen blending (1 - dstColor, 1). */
    SCREEN,

    /** Multiply blending (dstColor, 0). */
    MULTIPLY
}

enum class GfxCullMode { NONE, BACK, FRONT }

enum class GfxPrimitive { TRIANGLES }

/**
 * Pipeline identities are backend-independent. Each backend maps a key to its
 * own shader sources (GLSL for OpenGL, HLSL/SPIR-V for D3D12/Vulkan).
 */
enum class GfxPipelineKey {
    TILE,
    SPRITE,
    TRAIL,
    TEXT,
    FLASH,
    HOLD,
    DECO,
    SCREEN_EFFECT,
    FILTER,
    HUD
}

data class GfxVertexAttribute(
    val location: Int,
    val components: Int,
    val offsetBytes: Int,
    /** 0 = per-vertex, 1 = per-instance. */
    val divisor: Int = 0
)

data class GfxVertexLayout(
    val strideBytes: Int,
    val attributes: List<GfxVertexAttribute>
)

data class GfxPipelineDesc(
    val key: GfxPipelineKey,
    val vertexLayout: GfxVertexLayout,
    val instanceLayout: GfxVertexLayout? = null,
    val blend: GfxBlendMode = GfxBlendMode.ALPHA,
    val depthTest: Boolean = true,
    val depthWrite: Boolean = true,
    val cull: GfxCullMode = GfxCullMode.NONE,
    val primitive: GfxPrimitive = GfxPrimitive.TRIANGLES
)

data class GfxBufferDesc(
    val kind: GfxBufferKind,
    val usage: GfxBufferUsage = GfxBufferUsage.STATIC,
    val sizeBytes: Int
)

data class GfxTextureDesc(
    val width: Int,
    val height: Int,
    val format: GfxTextureFormat = GfxTextureFormat.RGBA8_SRGB,
    val generateMipmaps: Boolean = false,
    val clampToEdge: Boolean = true,
    val linearFilter: Boolean = true,
    val logicalWidth: Int = width,
    val logicalHeight: Int = height
)

data class GfxClearColor(val r: Float, val g: Float, val b: Float, val a: Float = 1f)

data class GfxViewport(val x: Int, val y: Int, val width: Int, val height: Int)

data class GfxStats(
    val drawCalls: Int = 0,
    val triangles: Int = 0,
    val instances: Int = 0
)

/** GPU resources shared by the scene renderer (loaded by the platform). */
data class SceneAssets(
    val tileTexture: GfxTexture? = null,
    val iconAtlas: GfxTexture? = null,
    val iconAtlasCols: Int = 15,
    val iconAtlasRows: Int = 1,
    val iconSize: Float = 0.44f,
    val iconOutlineAtlas: GfxTexture? = null,
    val perlinTexture: GfxTexture? = null,
    val gemTexture: GfxTexture? = null,
    val planetTextures: Map<Int, GfxTexture> = emptyMap(),
    val holdTexture: GfxTexture? = null,
    val trackEdgeTextures: Map<String, GfxTexture> = emptyMap(),
    val decorationTextures: List<GfxTexture?> = emptyList(),
    val decorationTextTextures: List<GfxTexture?> = emptyList(),
    val defaultBgTileTexture: GfxTexture? = null,
    val floorGlowTexture: GfxTexture? = null,
    val hudFontTexture: GfxTexture? = null,
    val hudFontCols: Int = 16,
    val hudFontRows: Int = 6,
    val hudCharAspect: Float = 0.58f
)

interface GfxRenderTarget {
    val width: Int
    val height: Int
    val colorTexture: GfxTexture
}

interface GfxBuffer {
    val sizeBytes: Int
}

interface GfxTexture {
    val width: Int
    val height: Int
    val logicalWidth: Int get() = width
    val logicalHeight: Int get() = height
}

interface GfxPipeline {
    val desc: GfxPipelineDesc
}

/**
 * Backend-neutral immediate-style device. The command stream is intentionally
 * small: bind pipeline/geometry/instances, set uniforms, draw. This maps
 * directly onto GL state, D3D12 root constants and Vulkan descriptor sets.
 */
interface GfxDevice {
    val backend: GfxBackendType
    val backendInfo: String
    val stats: GfxStats

    fun createBuffer(desc: GfxBufferDesc, floatData: FloatArray? = null, intData: IntArray? = null): GfxBuffer
    fun updateBuffer(buffer: GfxBuffer, floatData: FloatArray, count: Int = floatData.size)
    fun updateIndexBuffer(buffer: GfxBuffer, intData: IntArray, count: Int = intData.size)
    fun createTexture(desc: GfxTextureDesc, rgbaPixels: ByteArray): GfxTexture
    fun createPipeline(desc: GfxPipelineDesc): GfxPipeline
    fun createFilterPipeline(filterName: String, desc: GfxPipelineDesc): GfxPipeline? = null

    fun createRenderTarget(
        width: Int,
        height: Int,
        withDepth: Boolean = true,
        linearFilter: Boolean = true
    ): GfxRenderTarget? = null
    fun resizeRenderTarget(target: GfxRenderTarget, width: Int, height: Int): GfxRenderTarget = target
    fun bindRenderTarget(target: GfxRenderTarget?, viewport: GfxViewport? = null, clear: GfxClearColor? = null) {}
    fun copyRenderTarget(src: GfxRenderTarget?, dst: GfxRenderTarget?) {}

    fun beginFrame(viewport: GfxViewport, clear: GfxClearColor)
    fun endFrame()

    fun setCamera(viewProjection: FloatArray)

    fun bindPipeline(pipeline: GfxPipeline)
    fun bindVertexBuffer(buffer: GfxBuffer)
    fun bindIndexBuffer(buffer: GfxBuffer)
    fun bindInstanceBuffer(buffer: GfxBuffer)

    fun setUniform1f(name: String, value: Float)
    fun setUniform2f(name: String, x: Float, y: Float)
    fun setUniform3f(name: String, x: Float, y: Float, z: Float)
    fun setUniform4f(name: String, x: Float, y: Float, z: Float, w: Float)
    fun setUniformMat4(name: String, value: FloatArray)
    fun setUniformTexture(name: String, texture: GfxTexture, unit: Int = 0)

    fun drawIndexed(indexCount: Int, instanceCount: Int = 1)

    fun dispose()
}
