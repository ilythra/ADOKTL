package com.adoktl.platform.desktop.gfx

import com.adoktl.render.gfx.*
import com.adoktl.util.DebugLog
import org.lwjgl.system.MemoryUtil
import java.nio.ByteBuffer

/**
 * Windows Direct3D 11 implementation of [GfxDevice] using pure-JVM [D3D11Native] bindings
 * and HLSL Shader Model 5.0 shaders from [HlslShaders].
 */
class D3D11Device : GfxDevice, DesktopNativeTextureDevice {

    override val backend: GfxBackendType = GfxBackendType.DIRECT3D11
    override var backendInfo: String = "Direct3D 11"
        private set

    private var dev = 0L
    private var ctx = 0L
    private var swapChain = 0L
    private var initialized = false
    private var headless = false

    private var backBufferTex = 0L
    private var backBufferRtv = 0L
    private var backBufferDepthTex = 0L
    private var backBufferDsv = 0L
    private var backBufferWidth = 0
    private var backBufferHeight = 0

    private var currentRtv = 0L
    private var currentDsv = 0L
    private var currentPipeline: D3DPipeline? = null
    private var currentCamera: FloatArray? = null
    private var boundVertexBuffer: D3DBuffer? = null
    private var boundInstanceBuffer: D3DBuffer? = null
    private var cbufferDirty = false
    var syncInterval: Int = 1

    private val blendStates = HashMap<GfxBlendMode, Long>()
    private val rasterStates = HashMap<GfxCullMode, Long>()
    private val depthStates = HashMap<Int, Long>()
    private val samplerStates = HashMap<Int, Long>()
    private val filterPsCache = HashMap<String, Long>()
    private val sharedFullscreenVsCache = HashMap<String, Pair<Long, ByteArray>>()
    private val cbufferPool = HashMap<GfxPipelineKey, CBufferSlot>()

    private val ownedBuffers = ArrayList<Long>()
    private val ownedTextures = ArrayList<Long>()
    private val ownedSrvs = ArrayList<Long>()
    private val ownedRtvs = ArrayList<Long>()
    private val ownedDsvs = ArrayList<Long>()
    private val ownedLayouts = ArrayList<Long>()
    private val ownedShaders = ArrayList<Long>()

    private var uploadScratch: ByteBuffer? = null
    private var drawCalls = 0
    private var triangles = 0
    private var instances = 0

    override val stats: GfxStats
        get() = GfxStats(drawCalls, triangles, instances)

    fun initForWindow(hwnd: Long, width: Int, height: Int) {
        if (initialized) return
        val pair = try {
            D3D11Native.createDeviceAndSwapChain(hwnd, width, height, useWarp = false)
        } catch (t: Throwable) {
            DebugLog.log("D3D11 hardware device failed (${t.message}); retrying with WARP")
            D3D11Native.createDeviceAndSwapChain(hwnd, width, height, useWarp = true)
        }
        dev = pair.device
        ctx = pair.context
        swapChain = pair.swapChain
        headless = false
        finishInit()
        recreateBackBufferViews(width, height)
    }

    fun initHeadless(preferWarp: Boolean = false) {
        if (initialized) return
        val pair = try {
            D3D11Native.createHeadlessDevice(useWarp = preferWarp)
        } catch (t: Throwable) {
            if (preferWarp) throw t
            DebugLog.log("D3D11 hardware headless device failed (${t.message}); retrying with WARP")
            D3D11Native.createHeadlessDevice(useWarp = true)
        }
        dev = pair.device
        ctx = pair.context
        swapChain = 0L
        headless = true
        finishInit()
    }

    private fun finishInit() {
        val adapter = D3D11Native.queryAdapterInfo(dev)
        backendInfo = "Direct3D 11 (${adapter.description})"
        val vram = adapter.dedicatedVideoMemory.takeIf { it > 0L }
        GlDevice.lastKnownGpuMemory = GlDevice.GpuMemorySnapshot(
            maxTextureSize = 16384,
            dedicatedVramBytes = vram,
            availableVramBytes = vram
        )
        createSharedStates()
        D3D11Native.iaSetPrimitiveTopology(ctx, D3D11Native.D3D11_PRIMITIVE_TOPOLOGY_TRIANGLELIST)
        initialized = true
    }

    private fun createSharedStates() {
        blendStates[GfxBlendMode.OPAQUE] = D3D11Native.createBlendState(dev, blendEnable = false)
        blendStates[GfxBlendMode.ALPHA] = D3D11Native.createBlendState(
            dev, true,
            D3D11Native.D3D11_BLEND_SRC_ALPHA, D3D11Native.D3D11_BLEND_INV_SRC_ALPHA,
            D3D11Native.D3D11_BLEND_ONE, D3D11Native.D3D11_BLEND_INV_SRC_ALPHA
        )
        blendStates[GfxBlendMode.PREMULTIPLIED] = D3D11Native.createBlendState(
            dev, true,
            D3D11Native.D3D11_BLEND_ONE, D3D11Native.D3D11_BLEND_INV_SRC_ALPHA,
            D3D11Native.D3D11_BLEND_ONE, D3D11Native.D3D11_BLEND_INV_SRC_ALPHA
        )
        blendStates[GfxBlendMode.ADDITIVE] = D3D11Native.createBlendState(
            dev, true,
            D3D11Native.D3D11_BLEND_SRC_ALPHA, D3D11Native.D3D11_BLEND_ONE,
            D3D11Native.D3D11_BLEND_SRC_ALPHA, D3D11Native.D3D11_BLEND_ONE
        )
        blendStates[GfxBlendMode.SCREEN] = D3D11Native.createBlendState(
            dev, true,
            D3D11Native.D3D11_BLEND_INV_DEST_COLOR, D3D11Native.D3D11_BLEND_ONE,
            D3D11Native.D3D11_BLEND_ONE, D3D11Native.D3D11_BLEND_ONE
        )
        blendStates[GfxBlendMode.MULTIPLY] = D3D11Native.createBlendState(
            dev, true,
            D3D11Native.D3D11_BLEND_DEST_COLOR, D3D11Native.D3D11_BLEND_ZERO,
            D3D11Native.D3D11_BLEND_DEST_ALPHA, D3D11Native.D3D11_BLEND_ZERO
        )

        rasterStates[GfxCullMode.NONE] = D3D11Native.createRasterizerState(dev, D3D11Native.D3D11_CULL_NONE)
        rasterStates[GfxCullMode.BACK] = D3D11Native.createRasterizerState(dev, D3D11Native.D3D11_CULL_BACK)
        rasterStates[GfxCullMode.FRONT] = D3D11Native.createRasterizerState(dev, D3D11Native.D3D11_CULL_FRONT)

        for (dt in 0..1) {
            for (dw in 0..1) {
                depthStates[dt * 2 + dw] = D3D11Native.createDepthStencilState(dev, dt == 1, dw == 1)
            }
        }
        for (lin in 0..1) {
            for (cl in 0..1) {
                samplerStates[lin * 2 + cl] = D3D11Native.createSamplerState(dev, lin == 1, cl == 1)
            }
        }
    }

    private fun releaseBackBufferViews() {
        D3D11Native.comRelease(backBufferRtv); backBufferRtv = 0L
        D3D11Native.comRelease(backBufferTex); backBufferTex = 0L
        D3D11Native.comRelease(backBufferDsv); backBufferDsv = 0L
        D3D11Native.comRelease(backBufferDepthTex); backBufferDepthTex = 0L
    }

    private fun recreateBackBufferViews(width: Int, height: Int) {
        if (swapChain == 0L) return
        val w = width.coerceAtLeast(1)
        val h = height.coerceAtLeast(1)
        releaseBackBufferViews()
        backBufferTex = D3D11Native.swapChainGetBackBuffer(swapChain)
        backBufferRtv = D3D11Native.createRtv(dev, backBufferTex)
        backBufferDepthTex = D3D11Native.createTexture2D(
            dev, w, h, 1, D3D11Native.DXGI_FORMAT_D24_UNORM_S8_UINT, D3D11Native.D3D11_BIND_DEPTH_STENCIL
        )
        backBufferDsv = D3D11Native.createDsv(dev, backBufferDepthTex)
        backBufferWidth = w
        backBufferHeight = h
    }

    private fun ensureUploadScratch(neededBytes: Int): ByteBuffer {
        val cur = uploadScratch
        if (cur != null && cur.capacity() >= neededBytes) return cur
        if (cur != null) MemoryUtil.memFree(cur)
        return MemoryUtil.memAlloc(neededBytes.coerceAtLeast(65536)).also { uploadScratch = it }
    }

    fun releaseUploadScratch() {
        uploadScratch?.let { MemoryUtil.memFree(it) }
        uploadScratch = null
    }

    override fun createBuffer(desc: GfxBufferDesc, floatData: FloatArray?, intData: IntArray?): GfxBuffer {
        val bindFlags = when (desc.kind) {
            GfxBufferKind.INDEX -> D3D11Native.D3D11_BIND_INDEX_BUFFER
            GfxBufferKind.UNIFORM -> D3D11Native.D3D11_BIND_CONSTANT_BUFFER
            else -> D3D11Native.D3D11_BIND_VERTEX_BUFFER
        }
        val isDynamic = desc.usage == GfxBufferUsage.DYNAMIC
        val usage = if (isDynamic) D3D11Native.D3D11_USAGE_DYNAMIC else D3D11Native.D3D11_USAGE_DEFAULT
        val cpuAccess = if (isDynamic) D3D11Native.D3D11_CPU_ACCESS_WRITE else 0
        val byteWidth = maxOf(
            desc.sizeBytes,
            (floatData?.size ?: 0) * 4,
            (intData?.size ?: 0) * 4,
            16
        )
        val alignedWidth = if (desc.kind == GfxBufferKind.UNIFORM) (byteWidth + 15) and 15.inv() else byteWidth
        val initBuf: ByteBuffer? = when {
            floatData != null && floatData.isNotEmpty() -> {
                val mem = ensureUploadScratch(alignedWidth)
                mem.clear()
                mem.asFloatBuffer().put(floatData)
                mem.limit(floatData.size * 4)
                mem
            }
            intData != null && intData.isNotEmpty() -> {
                val mem = ensureUploadScratch(alignedWidth)
                mem.clear()
                mem.asIntBuffer().put(intData)
                mem.limit(intData.size * 4)
                mem
            }
            else -> null
        }
        val ptr = D3D11Native.createBuffer(dev, alignedWidth, usage, bindFlags, cpuAccess, initBuf)
        ownedBuffers.add(ptr)
        return D3DBuffer(ptr, bindFlags, alignedWidth, desc.usage)
    }

    private fun growDynamicBufferIfNeeded(b: D3DBuffer, neededBytes: Int) {
        if (neededBytes <= b.sizeBytes) return
        var newCap = b.sizeBytes.coerceAtLeast(256)
        while (newCap < neededBytes) newCap *= 2
        val newPtr = D3D11Native.createBuffer(
            dev, newCap, D3D11Native.D3D11_USAGE_DYNAMIC, b.bindFlags, D3D11Native.D3D11_CPU_ACCESS_WRITE, null
        )
        ownedBuffers.add(newPtr)
        ownedBuffers.remove(b.ptr)
        D3D11Native.comRelease(b.ptr)
        b.ptr = newPtr
        b.sizeBytes = newCap
    }

    override fun updateBuffer(buffer: GfxBuffer, floatData: FloatArray, count: Int) {
        if (count <= 0) return
        val b = buffer as D3DBuffer
        val bytes = count * 4
        if (b.usage == GfxBufferUsage.DYNAMIC) {
            growDynamicBufferIfNeeded(b, bytes)
            val dst = D3D11Native.mapWriteDiscard(ctx, b.ptr)
            try {
                MemoryUtil.memByteBuffer(dst, bytes).asFloatBuffer().put(floatData, 0, count)
            } finally {
                D3D11Native.unmap(ctx, b.ptr)
            }
        } else {
            val tmp = ensureUploadScratch(bytes)
            tmp.clear()
            tmp.asFloatBuffer().put(floatData, 0, count)
            tmp.limit(bytes)
            D3D11Native.updateSubresource(ctx, b.ptr, tmp, bytes)
        }
    }

    override fun updateIndexBuffer(buffer: GfxBuffer, intData: IntArray, count: Int) {
        if (count <= 0) return
        val b = buffer as D3DBuffer
        val bytes = count * 4
        if (b.usage == GfxBufferUsage.DYNAMIC) {
            growDynamicBufferIfNeeded(b, bytes)
            val dst = D3D11Native.mapWriteDiscard(ctx, b.ptr)
            try {
                MemoryUtil.memByteBuffer(dst, bytes).asIntBuffer().put(intData, 0, count)
            } finally {
                D3D11Native.unmap(ctx, b.ptr)
            }
        } else {
            val tmp = ensureUploadScratch(bytes)
            tmp.clear()
            tmp.asIntBuffer().put(intData, 0, count)
            tmp.limit(bytes)
            D3D11Native.updateSubresource(ctx, b.ptr, tmp, bytes)
        }
    }

    override fun createTexture(desc: GfxTextureDesc, rgbaPixels: ByteArray): GfxTexture {
        val buf = ensureUploadScratch(rgbaPixels.size)
        buf.clear()
        buf.put(rgbaPixels).flip()
        return createTextureDirect(desc, buf)
    }

    override fun createTextureDirect(desc: GfxTextureDesc, rgbaBuffer: ByteBuffer): GfxTexture {
        val w = desc.width.coerceAtLeast(1)
        val h = desc.height.coerceAtLeast(1)
        val format = if (desc.format == GfxTextureFormat.RGBA8_SRGB) {
            D3D11Native.DXGI_FORMAT_R8G8B8A8_UNORM_SRGB
        } else {
            D3D11Native.DXGI_FORMAT_R8G8B8A8_UNORM
        }
        val samplerKey = (if (desc.linearFilter) 2 else 0) + (if (desc.clampToEdge) 1 else 0)
        val buf = if (rgbaBuffer.isDirect) {
            rgbaBuffer.duplicate()
        } else {
            ensureUploadScratch(rgbaBuffer.remaining()).also { scratch ->
                scratch.clear()
                scratch.put(rgbaBuffer.duplicate()).flip()
            }
        }
        val rowPitch = w * 4
        var texPtr = 0L
        var srvPtr = 0L
        var uploadW = w
        var uploadH = h
        try {
            if (desc.generateMipmaps) {
                texPtr = D3D11Native.createTexture2D(
                    dev, w, h, 0, format,
                    D3D11Native.D3D11_BIND_SHADER_RESOURCE or D3D11Native.D3D11_BIND_RENDER_TARGET,
                    D3D11Native.D3D11_RESOURCE_MISC_GENERATE_MIPS,
                    null, 0
                )
                D3D11Native.updateSubresource(ctx, texPtr, buf, rowPitch)
                srvPtr = D3D11Native.createSrvTexture2D(dev, texPtr, format)
                D3D11Native.generateMips(ctx, srvPtr)
            } else {
                texPtr = D3D11Native.createTexture2D(
                    dev, w, h, 1, format,
                    D3D11Native.D3D11_BIND_SHADER_RESOURCE,
                    0, buf, rowPitch
                )
                srvPtr = D3D11Native.createSrvTexture2D(dev, texPtr, format)
            }
        } catch (t: Throwable) {
            DebugLog.log("D3D11 texture upload failed (${w}x${h}): ${t.message}; using 1x1 placeholder")
            if (srvPtr != 0L) { D3D11Native.comRelease(srvPtr); srvPtr = 0L }
            if (texPtr != 0L) { D3D11Native.comRelease(texPtr); texPtr = 0L }
            uploadW = 1
            uploadH = 1
            val blank = ensureUploadScratch(4)
            blank.clear()
            blank.putInt(0).flip()
            texPtr = D3D11Native.createTexture2D(
                dev, 1, 1, 1, format,
                D3D11Native.D3D11_BIND_SHADER_RESOURCE,
                0, blank, 4
            )
            srvPtr = D3D11Native.createSrvTexture2D(dev, texPtr, format)
        }
        ownedTextures.add(texPtr)
        ownedSrvs.add(srvPtr)
        return D3DTexture(texPtr, srvPtr, samplerStates[samplerKey]!!, uploadW, uploadH, desc.logicalWidth, desc.logicalHeight)
    }

    private fun buildInputElements(desc: GfxPipelineDesc): List<D3D11Native.InputElement> {
        val out = ArrayList<D3D11Native.InputElement>()
        for (a in desc.vertexLayout.attributes) {
            out.add(
                D3D11Native.InputElement(
                    semanticIndex = a.location,
                    format = formatForComponents(a.components),
                    inputSlot = 0,
                    alignedByteOffset = a.offsetBytes,
                    isPerInstance = a.divisor != 0
                )
            )
        }
        desc.instanceLayout?.attributes?.forEach { a ->
            out.add(
                D3D11Native.InputElement(
                    semanticIndex = a.location,
                    format = formatForComponents(a.components),
                    inputSlot = 1,
                    alignedByteOffset = a.offsetBytes,
                    isPerInstance = true
                )
            )
        }
        return out
    }

    private fun formatForComponents(components: Int): Int = when (components) {
        1 -> D3D11Native.DXGI_FORMAT_R32_FLOAT
        2 -> D3D11Native.DXGI_FORMAT_R32G32_FLOAT
        3 -> D3D11Native.DXGI_FORMAT_R32G32B32_FLOAT
        else -> D3D11Native.DXGI_FORMAT_R32G32B32A32_FLOAT
    }

    private fun ensureCBufferSlot(key: GfxPipelineKey): CBufferSlot =
        cbufferPool.getOrPut(key) {
            val layout = HlslUniformLayouts.layoutFor(key)
            val ptr = D3D11Native.createBuffer(
                dev, layout.sizeBytes,
                D3D11Native.D3D11_USAGE_DYNAMIC,
                D3D11Native.D3D11_BIND_CONSTANT_BUFFER,
                D3D11Native.D3D11_CPU_ACCESS_WRITE,
                null
            )
            ownedBuffers.add(ptr)
            CBufferSlot(ptr, layout, FloatArray(layout.sizeBytes / 4))
        }

    override fun createPipeline(desc: GfxPipelineDesc): GfxPipeline {
        val (vsSrc, psSrc) = HlslShaders.shaderSources(desc.key)
        val vsBc = D3D11Native.compileHlsl(vsSrc, "VSMain", "vs_5_0")
        val psBc = D3D11Native.compileHlsl(psSrc, "PSMain", "ps_5_0")
        val vs = D3D11Native.createVertexShader(dev, vsBc)
        val ps = D3D11Native.createPixelShader(dev, psBc)
        val layout = D3D11Native.createInputLayout(dev, buildInputElements(desc), vsBc)
        ownedShaders.add(vs)
        ownedShaders.add(ps)
        ownedLayouts.add(layout)
        return D3DPipeline(vs, ps, layout, ensureCBufferSlot(desc.key), desc)
    }

    override fun createFilterPipeline(filterName: String, desc: GfxPipelineDesc): GfxPipeline {
        val (vs, vsBc) = sharedFullscreenVsCache.getOrPut("FILTER") {
            val bc = D3D11Native.compileHlsl(HlslShaders.filterVertexSource(), "VSMain", "vs_5_0")
            val ptr = D3D11Native.createVertexShader(dev, bc)
            ownedShaders.add(ptr)
            ptr to bc
        }
        val key = GlFilterShaders.resolveKey(filterName)
        val ps = filterPsCache.getOrPut(key) {
            val bc = D3D11Native.compileHlsl(HlslFilterShaders.fragmentSource(key), "PSMain", "ps_5_0")
            D3D11Native.createPixelShader(dev, bc).also { ownedShaders.add(it) }
        }
        val layout = D3D11Native.createInputLayout(dev, buildInputElements(desc), vsBc)
        ownedLayouts.add(layout)
        return D3DPipeline(vs, ps, layout, ensureCBufferSlot(GfxPipelineKey.FILTER), desc)
    }

    override fun createRenderTarget(
        width: Int,
        height: Int,
        withDepth: Boolean,
        linearFilter: Boolean
    ): GfxRenderTarget {
        val w = width.coerceAtLeast(1)
        val h = height.coerceAtLeast(1)
        val tex = D3D11Native.createTexture2D(
            dev, w, h, 1, D3D11Native.DXGI_FORMAT_R8G8B8A8_UNORM,
            D3D11Native.D3D11_BIND_SHADER_RESOURCE or D3D11Native.D3D11_BIND_RENDER_TARGET
        )
        val srv = D3D11Native.createSrvTexture2D(dev, tex, D3D11Native.DXGI_FORMAT_R8G8B8A8_UNORM)
        val rtv = D3D11Native.createRtv(dev, tex)
        var dTex = 0L
        var dsv = 0L
        if (withDepth) {
            dTex = D3D11Native.createTexture2D(
                dev, w, h, 1, D3D11Native.DXGI_FORMAT_D24_UNORM_S8_UINT, D3D11Native.D3D11_BIND_DEPTH_STENCIL
            )
            dsv = D3D11Native.createDsv(dev, dTex)
            ownedTextures.add(dTex)
            ownedDsvs.add(dsv)
        }
        ownedTextures.add(tex)
        ownedSrvs.add(srv)
        ownedRtvs.add(rtv)
        val samplerKey = (if (linearFilter) 2 else 0) + 1 // clampToEdge = true
        val colorTex = D3DTexture(tex, srv, samplerStates[samplerKey]!!, w, h)
        return D3DRenderTarget(colorTex, rtv, dTex, dsv, withDepth, linearFilter, w, h)
    }

    override fun resizeRenderTarget(target: GfxRenderTarget, width: Int, height: Int): GfxRenderTarget {
        val rt = target as D3DRenderTarget
        val w = width.coerceAtLeast(1)
        val h = height.coerceAtLeast(1)
        if (rt.width == w && rt.height == h) return rt
        val oldTex = rt.colorTextureImpl.texPtr
        val oldSrv = rt.colorTextureImpl.srvPtr
        val oldRtv = rt.rtvPtr
        val oldDTex = rt.depthTexPtr
        val oldDsv = rt.dsvPtr

        val tex = D3D11Native.createTexture2D(
            dev, w, h, 1, D3D11Native.DXGI_FORMAT_R8G8B8A8_UNORM,
            D3D11Native.D3D11_BIND_SHADER_RESOURCE or D3D11Native.D3D11_BIND_RENDER_TARGET
        )
        val srv = D3D11Native.createSrvTexture2D(dev, tex, D3D11Native.DXGI_FORMAT_R8G8B8A8_UNORM)
        val rtv = D3D11Native.createRtv(dev, tex)
        ownedTextures.add(tex); ownedTextures.remove(oldTex); D3D11Native.comRelease(oldTex)
        ownedSrvs.add(srv); ownedSrvs.remove(oldSrv); D3D11Native.comRelease(oldSrv)
        ownedRtvs.add(rtv); ownedRtvs.remove(oldRtv); D3D11Native.comRelease(oldRtv)

        if (rt.withDepth) {
            val dTex = D3D11Native.createTexture2D(
                dev, w, h, 1, D3D11Native.DXGI_FORMAT_D24_UNORM_S8_UINT, D3D11Native.D3D11_BIND_DEPTH_STENCIL
            )
            val dsv = D3D11Native.createDsv(dev, dTex)
            ownedTextures.add(dTex); ownedTextures.remove(oldDTex); D3D11Native.comRelease(oldDTex)
            ownedDsvs.add(dsv); ownedDsvs.remove(oldDsv); D3D11Native.comRelease(oldDsv)
            rt.depthTexPtr = dTex
            rt.dsvPtr = dsv
        }

        val samplerKey = (if (rt.linearFilter) 2 else 0) + 1
        rt.colorTextureImpl = D3DTexture(tex, srv, samplerStates[samplerKey]!!, w, h)
        rt.rtvPtr = rtv
        rt.width = w
        rt.height = h
        return rt
    }

    override fun bindRenderTarget(target: GfxRenderTarget?, viewport: GfxViewport?, clear: GfxClearColor?) {
        // Always unbind PS SRVs before attaching a render target so D3D11 never triggers read/write hazard unbinding.
        D3D11Native.psClearShaderResources(ctx, 10)
        val rt = target as? D3DRenderTarget
        val rtv = rt?.rtvPtr ?: backBufferRtv
        val dsv = rt?.dsvPtr ?: backBufferDsv
        currentRtv = rtv
        currentDsv = dsv
        D3D11Native.omSetRenderTargets(ctx, rtv, dsv)
        if (viewport != null) {
            D3D11Native.rsSetViewport(ctx, viewport.x.toFloat(), viewport.y.toFloat(), viewport.width.toFloat(), viewport.height.toFloat())
        }
        if (clear != null && rtv != 0L) {
            D3D11Native.clearRtv(ctx, rtv, clear.r, clear.g, clear.b, clear.a)
            if (dsv != 0L) D3D11Native.clearDsv(ctx, dsv)
        }
    }

    override fun copyRenderTarget(src: GfxRenderTarget?, dst: GfxRenderTarget?) {
        val s = src as? D3DRenderTarget ?: return
        val d = dst as? D3DRenderTarget
        val dstTex = d?.colorTextureImpl?.texPtr ?: backBufferTex
        if (dstTex == 0L) return
        if (d == null || (s.width == d.width && s.height == d.height)) {
            D3D11Native.copyResource(ctx, dstTex, s.colorTextureImpl.texPtr)
        }
    }

    override fun beginFrame(viewport: GfxViewport, clear: GfxClearColor) {
        if (!initialized) return
        if (swapChain != 0L && (viewport.width != backBufferWidth || viewport.height != backBufferHeight)) {
            D3D11Native.omSetRenderTargets(ctx, 0L, 0L)
            releaseBackBufferViews()
            D3D11Native.swapChainResizeBuffers(swapChain, viewport.width, viewport.height)
            recreateBackBufferViews(viewport.width, viewport.height)
        }
        D3D11Native.psClearShaderResources(ctx, 10)
        currentRtv = backBufferRtv
        currentDsv = backBufferDsv
        if (backBufferRtv != 0L) {
            D3D11Native.omSetRenderTargets(ctx, backBufferRtv, backBufferDsv)
            D3D11Native.rsSetViewport(ctx, viewport.x.toFloat(), viewport.y.toFloat(), viewport.width.toFloat(), viewport.height.toFloat())
            D3D11Native.clearRtv(ctx, backBufferRtv, clear.r, clear.g, clear.b, clear.a)
            if (backBufferDsv != 0L) D3D11Native.clearDsv(ctx, backBufferDsv)
        }
        drawCalls = 0
        triangles = 0
        instances = 0
    }

    override fun endFrame() {
        if (swapChain != 0L) {
            D3D11Native.swapChainPresent(swapChain, syncInterval)
        }
    }

    override fun setCamera(viewProjection: FloatArray) {
        currentCamera = viewProjection.copyOf()
        currentPipeline?.let { writeMat4(it.cbuffer, "uViewProj", currentCamera!!) }
    }

    override fun bindPipeline(pipeline: GfxPipeline) {
        val p = pipeline as D3DPipeline
        currentPipeline = p
        boundVertexBuffer = null
        boundInstanceBuffer = null
        D3D11Native.iaSetInputLayout(ctx, p.inputLayout)
        D3D11Native.vsSetShader(ctx, p.vsPtr)
        D3D11Native.psSetShader(ctx, p.psPtr)
        D3D11Native.omSetBlendState(ctx, blendStates[p.desc.blend]!!)
        D3D11Native.rsSetState(ctx, rasterStates[p.desc.cull]!!)
        val dsKey = (if (p.desc.depthTest) 2 else 0) + (if (p.desc.depthWrite) 1 else 0)
        D3D11Native.omSetDepthStencilState(ctx, depthStates[dsKey]!!)
        D3D11Native.vsSetConstantBuffer(ctx, 0, p.cbuffer.bufferPtr)
        D3D11Native.psSetConstantBuffer(ctx, 0, p.cbuffer.bufferPtr)
        currentCamera?.let { writeMat4(p.cbuffer, "uViewProj", it) }
        cbufferDirty = true
    }

    override fun bindVertexBuffer(buffer: GfxBuffer) {
        val p = currentPipeline ?: return
        val b = buffer as D3DBuffer
        boundVertexBuffer = b
        D3D11Native.iaSetVertexBuffer(ctx, 0, b.ptr, p.desc.vertexLayout.strideBytes)
    }

    override fun bindIndexBuffer(buffer: GfxBuffer) {
        val b = buffer as D3DBuffer
        D3D11Native.iaSetIndexBuffer(ctx, b.ptr)
    }

    override fun bindInstanceBuffer(buffer: GfxBuffer) {
        val p = currentPipeline ?: return
        val instLayout = p.desc.instanceLayout ?: return
        val b = buffer as D3DBuffer
        boundInstanceBuffer = b
        D3D11Native.iaSetVertexBuffer(ctx, 1, b.ptr, instLayout.strideBytes)
    }

    private fun write1f(cb: CBufferSlot, name: String, value: Float) {
        val off = cb.layout.offsetOf(name)
        if (off < 0) return
        cb.staging[off] = value
        cbufferDirty = true
    }

    private fun write2f(cb: CBufferSlot, name: String, x: Float, y: Float) {
        val off = cb.layout.offsetOf(name)
        if (off < 0) return
        cb.staging[off] = x
        cb.staging[off + 1] = y
        cbufferDirty = true
    }

    private fun write3f(cb: CBufferSlot, name: String, x: Float, y: Float, z: Float) {
        val off = cb.layout.offsetOf(name)
        if (off < 0) return
        cb.staging[off] = x
        cb.staging[off + 1] = y
        cb.staging[off + 2] = z
        cbufferDirty = true
    }

    private fun write4f(cb: CBufferSlot, name: String, x: Float, y: Float, z: Float, w: Float) {
        val off = cb.layout.offsetOf(name)
        if (off < 0) return
        cb.staging[off] = x
        cb.staging[off + 1] = y
        cb.staging[off + 2] = z
        cb.staging[off + 3] = w
        cbufferDirty = true
    }

    private fun writeMat4(cb: CBufferSlot, name: String, value: FloatArray) {
        val off = cb.layout.offsetOf(name)
        if (off < 0) return
        value.copyInto(cb.staging, destinationOffset = off, startIndex = 0, endIndex = 16)
        cbufferDirty = true
    }

    override fun setUniform1f(name: String, value: Float) {
        currentPipeline?.let { write1f(it.cbuffer, name, value) }
    }

    override fun setUniform2f(name: String, x: Float, y: Float) {
        currentPipeline?.let { write2f(it.cbuffer, name, x, y) }
    }

    override fun setUniform3f(name: String, x: Float, y: Float, z: Float) {
        currentPipeline?.let { write3f(it.cbuffer, name, x, y, z) }
    }

    override fun setUniform4f(name: String, x: Float, y: Float, z: Float, w: Float) {
        currentPipeline?.let { write4f(it.cbuffer, name, x, y, z, w) }
    }

    override fun setUniformMat4(name: String, value: FloatArray) {
        currentPipeline?.let { writeMat4(it.cbuffer, name, value) }
    }

    override fun setUniformTexture(name: String, texture: GfxTexture, unit: Int) {
        if (currentPipeline == null) return
        val t = texture as D3DTexture
        D3D11Native.psSetShaderResource(ctx, unit, t.srvPtr)
        D3D11Native.psSetSampler(ctx, unit, t.samplerPtr)
    }

    override fun drawIndexed(indexCount: Int, instanceCount: Int) {
        val p = currentPipeline ?: return
        if (indexCount <= 0 || instanceCount <= 0) return
        if (cbufferDirty) {
            val cb = p.cbuffer
            val dst = D3D11Native.mapWriteDiscard(ctx, cb.bufferPtr)
            try {
                MemoryUtil.memByteBuffer(dst, cb.layout.sizeBytes).asFloatBuffer().put(cb.staging, 0, cb.staging.size)
            } finally {
                D3D11Native.unmap(ctx, cb.bufferPtr)
            }
            cbufferDirty = false
        }
        D3D11Native.drawIndexedInstanced(ctx, indexCount, instanceCount)
        drawCalls++
        triangles += (indexCount / 3) * instanceCount
        instances += instanceCount
    }

    override fun dispose() {
        if (!initialized && dev == 0L) return
        initialized = false
        releaseUploadScratch()
        releaseBackBufferViews()
        ownedSrvs.forEach(D3D11Native::comRelease); ownedSrvs.clear()
        ownedRtvs.forEach(D3D11Native::comRelease); ownedRtvs.clear()
        ownedDsvs.forEach(D3D11Native::comRelease); ownedDsvs.clear()
        ownedTextures.forEach(D3D11Native::comRelease); ownedTextures.clear()
        ownedBuffers.forEach(D3D11Native::comRelease); ownedBuffers.clear()
        ownedLayouts.forEach(D3D11Native::comRelease); ownedLayouts.clear()
        ownedShaders.forEach(D3D11Native::comRelease); ownedShaders.clear()
        blendStates.values.forEach(D3D11Native::comRelease); blendStates.clear()
        rasterStates.values.forEach(D3D11Native::comRelease); rasterStates.clear()
        depthStates.values.forEach(D3D11Native::comRelease); depthStates.clear()
        samplerStates.values.forEach(D3D11Native::comRelease); samplerStates.clear()
        filterPsCache.clear()
        sharedFullscreenVsCache.clear()
        cbufferPool.clear()
        D3D11Native.comRelease(swapChain); swapChain = 0L
        D3D11Native.comRelease(ctx); ctx = 0L
        D3D11Native.comRelease(dev); dev = 0L
        headless = false
    }

    private class CBufferSlot(
        val bufferPtr: Long,
        val layout: HlslCBufferLayout,
        val staging: FloatArray
    )

    private class D3DBuffer(
        var ptr: Long,
        val bindFlags: Int,
        override var sizeBytes: Int,
        val usage: GfxBufferUsage
    ) : GfxBuffer

    private class D3DTexture(
        val texPtr: Long,
        val srvPtr: Long,
        val samplerPtr: Long,
        override val width: Int,
        override val height: Int,
        override val logicalWidth: Int = width,
        override val logicalHeight: Int = height
    ) : GfxTexture

    private class D3DPipeline(
        val vsPtr: Long,
        val psPtr: Long,
        val inputLayout: Long,
        val cbuffer: CBufferSlot,
        override val desc: GfxPipelineDesc
    ) : GfxPipeline

    private class D3DRenderTarget(
        var colorTextureImpl: D3DTexture,
        var rtvPtr: Long,
        var depthTexPtr: Long,
        var dsvPtr: Long,
        val withDepth: Boolean,
        val linearFilter: Boolean,
        override var width: Int,
        override var height: Int
    ) : GfxRenderTarget {
        override val colorTexture: GfxTexture
            get() = colorTextureImpl
    }

    companion object {
        fun isSupportedOnCurrentHost(): Boolean = D3D11Native.isAvailable
    }
}
