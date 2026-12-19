package com.adoktl.platform.desktop.gfx

import org.lwjgl.PointerBuffer
import org.lwjgl.system.MemoryStack
import org.lwjgl.system.MemoryUtil
import org.lwjgl.system.Pointer
import org.lwjgl.system.libffi.FFICIF
import org.lwjgl.system.libffi.FFIType
import org.lwjgl.system.libffi.LibFFI
import org.lwjgl.system.windows.WindowsLibrary
import java.nio.ByteBuffer
import java.nio.charset.StandardCharsets

/**
 * Pure-JVM Direct3D 11 / DXGI / D3DCompiler bindings powered by LWJGL's bundled
 * [WindowsLibrary] and [LibFFI]. Requires zero extra native DLLs or Maven dependencies.
 */
object D3D11Native {

    // DXGI formats
    const val DXGI_FORMAT_UNKNOWN = 0
    const val DXGI_FORMAT_R8G8B8A8_UNORM = 28
    const val DXGI_FORMAT_R8G8B8A8_UNORM_SRGB = 29
    const val DXGI_FORMAT_R32G32B32A32_FLOAT = 2
    const val DXGI_FORMAT_R32G32B32_FLOAT = 6
    const val DXGI_FORMAT_R32G32_FLOAT = 16
    const val DXGI_FORMAT_R32_FLOAT = 41
    const val DXGI_FORMAT_R32_UINT = 42
    const val DXGI_FORMAT_D24_UNORM_S8_UINT = 45

    // DXGI usage / swap effect
    const val DXGI_USAGE_RENDER_TARGET_OUTPUT = 0x20
    const val DXGI_SWAP_EFFECT_DISCARD = 0
    const val DXGI_SWAP_EFFECT_FLIP_DISCARD = 4

    // D3D driver types & feature levels
    const val D3D_DRIVER_TYPE_HARDWARE = 1
    const val D3D_DRIVER_TYPE_WARP = 5
    const val D3D_FEATURE_LEVEL_11_0 = 0xb000
    const val D3D_FEATURE_LEVEL_11_1 = 0xb100
    const val D3D11_SDK_VERSION = 7

    // D3D11 usage / bind / cpu access / misc flags
    const val D3D11_USAGE_DEFAULT = 0
    const val D3D11_USAGE_DYNAMIC = 2
    const val D3D11_BIND_VERTEX_BUFFER = 0x1
    const val D3D11_BIND_INDEX_BUFFER = 0x2
    const val D3D11_BIND_CONSTANT_BUFFER = 0x4
    const val D3D11_BIND_SHADER_RESOURCE = 0x8
    const val D3D11_BIND_RENDER_TARGET = 0x20
    const val D3D11_BIND_DEPTH_STENCIL = 0x40
    const val D3D11_CPU_ACCESS_WRITE = 0x10000
    const val D3D11_RESOURCE_MISC_GENERATE_MIPS = 0x1

    // Map / clear / topology / input classification
    const val D3D11_MAP_WRITE_DISCARD = 4
    const val D3D11_CLEAR_DEPTH = 0x1
    const val D3D11_PRIMITIVE_TOPOLOGY_TRIANGLELIST = 4
    const val D3D11_INPUT_PER_VERTEX_DATA = 0
    const val D3D11_INPUT_PER_INSTANCE_DATA = 1
    const val D3D11_SRV_DIMENSION_TEXTURE2D = 4

    // Blend factors / ops
    const val D3D11_BLEND_ZERO = 1
    const val D3D11_BLEND_ONE = 2
    const val D3D11_BLEND_SRC_ALPHA = 5
    const val D3D11_BLEND_INV_SRC_ALPHA = 6
    const val D3D11_BLEND_DEST_ALPHA = 7
    const val D3D11_BLEND_DEST_COLOR = 9
    const val D3D11_BLEND_INV_DEST_COLOR = 10
    const val D3D11_BLEND_OP_ADD = 1
    const val D3D11_COLOR_WRITE_ENABLE_ALL = 0xF

    // Depth / rasterizer / sampler
    const val D3D11_DEPTH_WRITE_MASK_ZERO = 0
    const val D3D11_DEPTH_WRITE_MASK_ALL = 1
    const val D3D11_COMPARISON_NEVER = 1
    const val D3D11_COMPARISON_LESS_EQUAL = 4
    const val D3D11_COMPARISON_ALWAYS = 8
    const val D3D11_FILL_SOLID = 3
    const val D3D11_CULL_NONE = 1
    const val D3D11_CULL_FRONT = 2
    const val D3D11_CULL_BACK = 3
    const val D3D11_FILTER_MIN_MAG_MIP_POINT = 0x0
    const val D3D11_FILTER_MIN_MAG_MIP_LINEAR = 0x15
    const val D3D11_TEXTURE_ADDRESS_WRAP = 1
    const val D3D11_TEXTURE_ADDRESS_CLAMP = 3

    // D3DCompile flags
    const val D3DCOMPILE_OPTIMIZATION_LEVEL3 = 1 shl 15

    // IUnknown / ID3DBlob / IDXGI* / ID3D11* vtable indices
    private const val VT_QUERY_INTERFACE = 0
    private const val VT_RELEASE = 2
    private const val VT_BLOB_GET_BUFFER_POINTER = 3
    private const val VT_BLOB_GET_BUFFER_SIZE = 4
    private const val VT_DXGI_DEVICE_GET_ADAPTER = 7
    private const val VT_DXGI_ADAPTER_GET_DESC = 8
    private const val VT_SWAPCHAIN_PRESENT = 8
    private const val VT_SWAPCHAIN_GET_BUFFER = 9
    private const val VT_SWAPCHAIN_RESIZE_BUFFERS = 13

    private const val VT_DEV_CREATE_BUFFER = 3
    private const val VT_DEV_CREATE_TEXTURE2D = 5
    private const val VT_DEV_CREATE_SRV = 7
    private const val VT_DEV_CREATE_RTV = 9
    private const val VT_DEV_CREATE_DSV = 10
    private const val VT_DEV_CREATE_INPUT_LAYOUT = 11
    private const val VT_DEV_CREATE_VS = 12
    private const val VT_DEV_CREATE_PS = 15
    private const val VT_DEV_CREATE_BLEND_STATE = 20
    private const val VT_DEV_CREATE_DEPTH_STENCIL_STATE = 21
    private const val VT_DEV_CREATE_RASTERIZER_STATE = 22
    private const val VT_DEV_CREATE_SAMPLER_STATE = 23

    private const val VT_CTX_VS_SET_CONSTANT_BUFFERS = 7
    private const val VT_CTX_PS_SET_SHADER_RESOURCES = 8
    private const val VT_CTX_PS_SET_SHADER = 9
    private const val VT_CTX_PS_SET_SAMPLERS = 10
    private const val VT_CTX_VS_SET_SHADER = 11
    private const val VT_CTX_MAP = 14
    private const val VT_CTX_UNMAP = 15
    private const val VT_CTX_PS_SET_CONSTANT_BUFFERS = 16
    private const val VT_CTX_IA_SET_INPUT_LAYOUT = 17
    private const val VT_CTX_IA_SET_VERTEX_BUFFERS = 18
    private const val VT_CTX_IA_SET_INDEX_BUFFER = 19
    private const val VT_CTX_DRAW_INDEXED_INSTANCED = 20
    private const val VT_CTX_IA_SET_PRIMITIVE_TOPOLOGY = 24
    private const val VT_CTX_OM_SET_RENDER_TARGETS = 33
    private const val VT_CTX_OM_SET_BLEND_STATE = 35
    private const val VT_CTX_OM_SET_DEPTH_STENCIL_STATE = 36
    private const val VT_CTX_RS_SET_STATE = 43
    private const val VT_CTX_RS_SET_VIEWPORTS = 44
    private const val VT_CTX_COPY_RESOURCE = 47
    private const val VT_CTX_UPDATE_SUBRESOURCE = 48
    private const val VT_CTX_CLEAR_RTV = 50
    private const val VT_CTX_CLEAR_DSV = 53
    private const val VT_CTX_GENERATE_MIPS = 54

    val isAvailable: Boolean by lazy {
        val os = System.getProperty("os.name", "").lowercase()
        if (!os.contains("win")) return@lazy false
        try {
            d3d11Lib != null && d3dCompilerLib != null &&
                fnCreateDevice != 0L && fnCreateDeviceAndSwapChain != 0L && fnD3DCompile != 0L
        } catch (_: Throwable) {
            false
        }
    }

    private val d3d11Lib: WindowsLibrary? by lazy {
        runCatching { WindowsLibrary("d3d11.dll") }.getOrNull()
    }
    private val d3dCompilerLib: WindowsLibrary? by lazy {
        runCatching { WindowsLibrary("d3dcompiler_47.dll") }.getOrNull()
    }

    private val fnCreateDevice: Long by lazy {
        d3d11Lib?.getFunctionAddress("D3D11CreateDevice") ?: 0L
    }
    private val fnCreateDeviceAndSwapChain: Long by lazy {
        d3d11Lib?.getFunctionAddress("D3D11CreateDeviceAndSwapChain") ?: 0L
    }
    private val fnD3DCompile: Long by lazy {
        d3dCompilerLib?.getFunctionAddress("D3DCompile") ?: 0L
    }

    // GUID byte constants (little-endian Data1/Data2/Data3, big-endian Data4)
    val IID_ID3D11Texture2D = guidBytes(
        0x6f15aaf2, 0xd208, 0x4e89, 0x9a, 0xb4, 0x48, 0x95, 0x35, 0xd3, 0x4f, 0x9c
    )
    val IID_IDXGIDevice = guidBytes(
        0x54ec77fa, 0x1377, 0x44e6, 0x8c, 0x32, 0x88, 0xfd, 0x5f, 0x44, 0xc8, 0x4c
    )

    private fun guidBytes(
        d1: Int, d2: Int, d3: Int,
        b0: Int, b1: Int, b2: Int, b3: Int, b4: Int, b5: Int, b6: Int, b7: Int
    ): ByteArray = byteArrayOf(
        (d1 and 0xFF).toByte(), ((d1 ushr 8) and 0xFF).toByte(),
        ((d1 ushr 16) and 0xFF).toByte(), ((d1 ushr 24) and 0xFF).toByte(),
        (d2 and 0xFF).toByte(), ((d2 ushr 8) and 0xFF).toByte(),
        (d3 and 0xFF).toByte(), ((d3 ushr 8) and 0xFF).toByte(),
        b0.toByte(), b1.toByte(), b2.toByte(), b3.toByte(),
        b4.toByte(), b5.toByte(), b6.toByte(), b7.toByte()
    )

    private fun vtableFn(comPtr: Long, index: Int): Long {
        val vtable = MemoryUtil.memGetAddress(comPtr)
        return MemoryUtil.memGetAddress(vtable + index.toLong() * Pointer.POINTER_SIZE)
    }

    // ---- Cached FFICIF descriptors (allocated on native heap for lifetime of process) ----

    private val P = LibFFI.ffi_type_pointer
    private val U = LibFFI.ffi_type_uint32
    private val I = LibFFI.ffi_type_sint32
    private val F = LibFFI.ffi_type_float
    private val U64 = LibFFI.ffi_type_uint64
    private val V = LibFFI.ffi_type_void

    private fun prepCif(ret: FFIType, vararg params: FFIType): FFICIF {
        val cif = FFICIF.calloc()
        val argTypes = MemoryUtil.memAllocPointer(params.size)
        for (idx in params.indices) argTypes.put(idx, params[idx])
        val status = LibFFI.ffi_prep_cif(cif, LibFFI.FFI_DEFAULT_ABI, ret, argTypes)
        check(status == LibFFI.FFI_OK) { "ffi_prep_cif failed with status $status" }
        return cif
    }

    private fun callInt(cif: FFICIF, fn: Long, stack: MemoryStack, vararg args: Long): Int {
        val ret = stack.calloc(8)
        val pArgs = stack.mallocPointer(args.size)
        for (i in args.indices) pArgs.put(i, args[i])
        LibFFI.ffi_call(cif, fn, ret, pArgs)
        return ret.getInt(0)
    }

    private fun callPtr(cif: FFICIF, fn: Long, stack: MemoryStack, vararg args: Long): Long {
        val ret = stack.calloc(8)
        val pArgs = stack.mallocPointer(args.size)
        for (i in args.indices) pArgs.put(i, args[i])
        LibFFI.ffi_call(cif, fn, ret, pArgs)
        return ret.getLong(0)
    }

    private fun callVoid(cif: FFICIF, fn: Long, stack: MemoryStack, vararg args: Long) {
        val pArgs = stack.mallocPointer(args.size)
        for (i in args.indices) pArgs.put(i, args[i])
        LibFFI.ffi_call(cif, fn, null, pArgs)
    }

    private fun aPtr(s: MemoryStack, v: Long): Long = s.longs(v).let { MemoryUtil.memAddress(it) }
    private fun aInt(s: MemoryStack, v: Int): Long = s.ints(v).let { MemoryUtil.memAddress(it) }
    private fun aFloat(s: MemoryStack, v: Float): Long = s.floats(v).let { MemoryUtil.memAddress(it) }
    private fun aU64(s: MemoryStack, v: Long): Long = s.longs(v).let { MemoryUtil.memAddress(it) }

    private val cifRelease by lazy { prepCif(U, P) }
    private val cifQueryInterface by lazy { prepCif(I, P, P, P) }
    private val cifBlobPtr by lazy { prepCif(P, P) }
    private val cifBlobSize by lazy { prepCif(U64, P) }
    private val cifGetAdapter by lazy { prepCif(I, P, P) }
    private val cifGetDesc by lazy { prepCif(I, P, P) }
    private val cifPresent by lazy { prepCif(I, P, U, U) }
    private val cifGetBuffer by lazy { prepCif(I, P, U, P, P) }
    private val cifResizeBuffers by lazy { prepCif(I, P, U, U, U, U, U) }
    private val cifCreateDevice by lazy { prepCif(I, P, I, P, U, P, U, U, P, P, P) }
    private val cifCreateDeviceAndSwapChain by lazy { prepCif(I, P, I, P, U, P, U, U, P, P, P, P, P) }
    private val cifD3DCompile by lazy { prepCif(I, P, U64, P, P, P, P, P, U, U, P, P) }

    private val cifCreateBuffer by lazy { prepCif(I, P, P, P, P) }
    private val cifCreateTexture2D by lazy { prepCif(I, P, P, P, P) }
    private val cifCreateSrv by lazy { prepCif(I, P, P, P, P) }
    private val cifCreateRtv by lazy { prepCif(I, P, P, P, P) }
    private val cifCreateDsv by lazy { prepCif(I, P, P, P, P) }
    private val cifCreateInputLayout by lazy { prepCif(I, P, P, U, P, U64, P) }
    private val cifCreateShader by lazy { prepCif(I, P, P, U64, P, P) }
    private val cifCreateState by lazy { prepCif(I, P, P, P) }

    private val cifSetCB by lazy { prepCif(V, P, U, U, P) }
    private val cifSetSRV by lazy { prepCif(V, P, U, U, P) }
    private val cifSetShader by lazy { prepCif(V, P, P, P, U) }
    private val cifSetSamplers by lazy { prepCif(V, P, U, U, P) }
    private val cifMap by lazy { prepCif(I, P, P, U, I, U, P) }
    private val cifUnmap by lazy { prepCif(V, P, P, U) }
    private val cifSetInputLayout by lazy { prepCif(V, P, P) }
    private val cifSetVertexBuffers by lazy { prepCif(V, P, U, U, P, P, P) }
    private val cifSetIndexBuffer by lazy { prepCif(V, P, P, U, U) }
    private val cifDrawIndexedInstanced by lazy { prepCif(V, P, U, U, U, I, U) }
    private val cifSetTopology by lazy { prepCif(V, P, U) }
    private val cifOMSetRenderTargets by lazy { prepCif(V, P, U, P, P) }
    private val cifOMSetBlendState by lazy { prepCif(V, P, P, P, U) }
    private val cifOMSetDepthStencilState by lazy { prepCif(V, P, P, U) }
    private val cifRSSetState by lazy { prepCif(V, P, P) }
    private val cifRSSetViewports by lazy { prepCif(V, P, U, P) }
    private val cifCopyResource by lazy { prepCif(V, P, P, P) }
    private val cifUpdateSubresource by lazy { prepCif(V, P, P, U, P, P, U, U) }
    private val cifClearRTV by lazy { prepCif(V, P, P, P) }
    private val cifClearDSV by lazy { prepCif(V, P, P, U, F, U) }
    private val cifGenerateMips by lazy { prepCif(V, P, P) }

    // ---- High-level safe COM helpers ----

    fun comRelease(ptr: Long) {
        if (ptr == 0L) return
        MemoryStack.stackPush().use { s ->
            callInt(cifRelease, vtableFn(ptr, VT_RELEASE), s, aPtr(s, ptr))
        }
    }

    fun checkHr(hr: Int, what: String) {
        if (hr < 0) {
            throw IllegalStateException("$what failed (HRESULT=0x${hr.toUInt().toString(16)})")
        }
    }

    fun queryInterface(comPtr: Long, iid: ByteArray): Long {
        MemoryStack.stackPush().use { s ->
            val guidBuf = s.malloc(16).put(iid).flip() as ByteBuffer
            val outPtr = s.callocPointer(1)
            val hr = callInt(
                cifQueryInterface, vtableFn(comPtr, VT_QUERY_INTERFACE), s,
                aPtr(s, comPtr), aPtr(s, MemoryUtil.memAddress(guidBuf)), aPtr(s, MemoryUtil.memAddress(outPtr))
            )
            checkHr(hr, "QueryInterface")
            return outPtr.get(0)
        }
    }

    private fun blobBytes(blob: Long): ByteArray {
        MemoryStack.stackPush().use { s ->
            val ptr = callPtr(cifBlobPtr, vtableFn(blob, VT_BLOB_GET_BUFFER_POINTER), s, aPtr(s, blob))
            val size = callPtr(cifBlobSize, vtableFn(blob, VT_BLOB_GET_BUFFER_SIZE), s, aPtr(s, blob)).toInt()
            val out = ByteArray(size)
            if (ptr != 0L && size > 0) {
                MemoryUtil.memByteBuffer(ptr, size).get(out)
            }
            return out
        }
    }

    data class AdapterInfo(val description: String, val dedicatedVideoMemory: Long)

    fun queryAdapterInfo(device: Long): AdapterInfo {
        var dxgiDev = 0L
        var adapter = 0L
        try {
            dxgiDev = queryInterface(device, IID_IDXGIDevice)
            MemoryStack.stackPush().use { s ->
                val outAdapter = s.callocPointer(1)
                val hrA = callInt(
                    cifGetAdapter, vtableFn(dxgiDev, VT_DXGI_DEVICE_GET_ADAPTER), s,
                    aPtr(s, dxgiDev), aPtr(s, MemoryUtil.memAddress(outAdapter))
                )
                checkHr(hrA, "IDXGIDevice::GetAdapter")
                adapter = outAdapter.get(0)

                val desc = s.calloc(304)
                val hrD = callInt(
                    cifGetDesc, vtableFn(adapter, VT_DXGI_ADAPTER_GET_DESC), s,
                    aPtr(s, adapter), aPtr(s, MemoryUtil.memAddress(desc))
                )
                checkHr(hrD, "IDXGIAdapter::GetDesc")
                val nameBytes = ByteArray(256)
                desc.position(0)
                desc.get(nameBytes)
                val rawName = String(nameBytes, StandardCharsets.UTF_16LE)
                val nul = rawName.indexOf('\u0000')
                val cleanName = (if (nul >= 0) rawName.substring(0, nul) else rawName).trim()
                val dedicated = desc.getLong(272)
                return AdapterInfo(cleanName.ifBlank { "Direct3D 11 Adapter" }, dedicated)
            }
        } catch (_: Throwable) {
            return AdapterInfo("Direct3D 11 Adapter", 0L)
        } finally {
            comRelease(adapter)
            comRelease(dxgiDev)
        }
    }

    data class DevicePair(val device: Long, val context: Long, val swapChain: Long)

    fun createHeadlessDevice(useWarp: Boolean = false): DevicePair {
        val driver = if (useWarp) D3D_DRIVER_TYPE_WARP else D3D_DRIVER_TYPE_HARDWARE
        MemoryStack.stackPush().use { s ->
            val levels = s.ints(D3D_FEATURE_LEVEL_11_1, D3D_FEATURE_LEVEL_11_0)
            val outDev = s.callocPointer(1)
            val outCtx = s.callocPointer(1)
            val outLevel = s.callocInt(1)
            val hr = callInt(
                cifCreateDevice, fnCreateDevice, s,
                aPtr(s, 0L), aInt(s, driver), aPtr(s, 0L), aInt(s, 0),
                aPtr(s, MemoryUtil.memAddress(levels)), aInt(s, 2), aInt(s, D3D11_SDK_VERSION),
                aPtr(s, MemoryUtil.memAddress(outDev)),
                aPtr(s, MemoryUtil.memAddress(outLevel)),
                aPtr(s, MemoryUtil.memAddress(outCtx))
            )
            checkHr(hr, "D3D11CreateDevice(driver=$driver)")
            return DevicePair(outDev.get(0), outCtx.get(0), 0L)
        }
    }

    fun createDeviceAndSwapChain(hwnd: Long, width: Int, height: Int, useWarp: Boolean = false): DevicePair {
        val driver = if (useWarp) D3D_DRIVER_TYPE_WARP else D3D_DRIVER_TYPE_HARDWARE
        MemoryStack.stackPush().use { s ->
            val levels = s.ints(D3D_FEATURE_LEVEL_11_1, D3D_FEATURE_LEVEL_11_0)
            val sd = s.calloc(72)
            // ModeDesc (28 bytes @ 0)
            sd.putInt(0, width.coerceAtLeast(1))
            sd.putInt(4, height.coerceAtLeast(1))
            sd.putInt(8, 0)  // RefreshRate.Numerator
            sd.putInt(12, 1) // RefreshRate.Denominator
            sd.putInt(16, DXGI_FORMAT_R8G8B8A8_UNORM)
            sd.putInt(20, 0) // ScanlineOrdering
            sd.putInt(24, 0) // Scaling
            // SampleDesc (8 bytes @ 28)
            sd.putInt(28, 1)
            sd.putInt(32, 0)
            // BufferUsage, BufferCount @ 36, 40 (4 bytes pad @ 44)
            sd.putInt(36, DXGI_USAGE_RENDER_TARGET_OUTPUT)
            sd.putInt(40, 2)
            // OutputWindow (HWND, 8 bytes @ 48)
            sd.putLong(48, hwnd)
            // Windowed, SwapEffect, Flags @ 56, 60, 64
            sd.putInt(56, 1)
            sd.putInt(60, DXGI_SWAP_EFFECT_DISCARD)
            sd.putInt(64, 0)

            val outSc = s.callocPointer(1)
            val outDev = s.callocPointer(1)
            val outCtx = s.callocPointer(1)
            val outLevel = s.callocInt(1)
            val hr = callInt(
                cifCreateDeviceAndSwapChain, fnCreateDeviceAndSwapChain, s,
                aPtr(s, 0L), aInt(s, driver), aPtr(s, 0L), aInt(s, 0),
                aPtr(s, MemoryUtil.memAddress(levels)), aInt(s, 2), aInt(s, D3D11_SDK_VERSION),
                aPtr(s, MemoryUtil.memAddress(sd)),
                aPtr(s, MemoryUtil.memAddress(outSc)),
                aPtr(s, MemoryUtil.memAddress(outDev)),
                aPtr(s, MemoryUtil.memAddress(outLevel)),
                aPtr(s, MemoryUtil.memAddress(outCtx))
            )
            checkHr(hr, "D3D11CreateDeviceAndSwapChain(driver=$driver)")
            return DevicePair(outDev.get(0), outCtx.get(0), outSc.get(0))
        }
    }

    fun compileHlsl(source: String, entryPoint: String, target: String): ByteArray {
        val srcBytes = source.toByteArray(StandardCharsets.UTF_8)
        val srcMem = MemoryUtil.memAlloc(srcBytes.size)
        var codeBlob = 0L
        var errBlob = 0L
        try {
            srcMem.put(srcBytes).flip()
            MemoryStack.stackPush().use { s ->
                val ep = s.UTF8(entryPoint)
                val tgt = s.UTF8(target)
                val outCode = s.callocPointer(1)
                val outErr = s.callocPointer(1)
                val hr = callInt(
                    cifD3DCompile, fnD3DCompile, s,
                    aPtr(s, MemoryUtil.memAddress(srcMem)),
                    aU64(s, srcBytes.size.toLong()),
                    aPtr(s, 0L), aPtr(s, 0L), aPtr(s, 0L),
                    aPtr(s, MemoryUtil.memAddress(ep)),
                    aPtr(s, MemoryUtil.memAddress(tgt)),
                    aInt(s, D3DCOMPILE_OPTIMIZATION_LEVEL3),
                    aInt(s, 0),
                    aPtr(s, MemoryUtil.memAddress(outCode)),
                    aPtr(s, MemoryUtil.memAddress(outErr))
                )
                codeBlob = outCode.get(0)
                errBlob = outErr.get(0)
                if (hr < 0 || codeBlob == 0L) {
                    val errText = if (errBlob != 0L) String(blobBytes(errBlob), StandardCharsets.UTF_8).trim() else ""
                    throw IllegalStateException("HLSL compile failed ($entryPoint / $target, hr=0x${hr.toUInt().toString(16)}): $errText")
                }
                return blobBytes(codeBlob)
            }
        } finally {
            comRelease(codeBlob)
            comRelease(errBlob)
            MemoryUtil.memFree(srcMem)
        }
    }

    // ---- Device creation methods ----

    fun createBuffer(device: Long, byteWidth: Int, usage: Int, bindFlags: Int, cpuAccess: Int, initialData: ByteBuffer? = null): Long {
        MemoryStack.stackPush().use { s ->
            val desc = s.calloc(24)
            desc.putInt(0, byteWidth.coerceAtLeast(16))
            desc.putInt(4, usage)
            desc.putInt(8, bindFlags)
            desc.putInt(12, cpuAccess)
            val initPtr = if (initialData != null) {
                val sub = s.calloc(16)
                sub.putLong(0, MemoryUtil.memAddress(initialData))
                MemoryUtil.memAddress(sub)
            } else 0L
            val out = s.callocPointer(1)
            val hr = callInt(
                cifCreateBuffer, vtableFn(device, VT_DEV_CREATE_BUFFER), s,
                aPtr(s, device), aPtr(s, MemoryUtil.memAddress(desc)), aPtr(s, initPtr), aPtr(s, MemoryUtil.memAddress(out))
            )
            checkHr(hr, "CreateBuffer(bytes=$byteWidth, bind=0x${bindFlags.toString(16)})")
            return out.get(0)
        }
    }

    fun createTexture2D(
        device: Long,
        width: Int,
        height: Int,
        mipLevels: Int,
        format: Int,
        bindFlags: Int,
        miscFlags: Int = 0,
        initialPixels: ByteBuffer? = null,
        rowPitch: Int = 0
    ): Long {
        MemoryStack.stackPush().use { s ->
            val desc = s.calloc(44)
            desc.putInt(0, width.coerceAtLeast(1))
            desc.putInt(4, height.coerceAtLeast(1))
            desc.putInt(8, mipLevels)
            desc.putInt(12, 1) // ArraySize
            desc.putInt(16, format)
            desc.putInt(20, 1) // SampleDesc.Count
            desc.putInt(24, 0) // SampleDesc.Quality
            desc.putInt(28, D3D11_USAGE_DEFAULT)
            desc.putInt(32, bindFlags)
            desc.putInt(36, 0)
            desc.putInt(40, miscFlags)
            val initPtr = if (initialPixels != null) {
                val sub = s.calloc(16)
                sub.putLong(0, MemoryUtil.memAddress(initialPixels))
                sub.putInt(8, rowPitch)
                MemoryUtil.memAddress(sub)
            } else 0L
            val out = s.callocPointer(1)
            val hr = callInt(
                cifCreateTexture2D, vtableFn(device, VT_DEV_CREATE_TEXTURE2D), s,
                aPtr(s, device), aPtr(s, MemoryUtil.memAddress(desc)), aPtr(s, initPtr), aPtr(s, MemoryUtil.memAddress(out))
            )
            checkHr(hr, "CreateTexture2D(${width}x${height})")
            return out.get(0)
        }
    }

    fun createSrvTexture2D(device: Long, resource: Long, format: Int): Long {
        MemoryStack.stackPush().use { s ->
            val desc = s.calloc(24)
            desc.putInt(0, format)
            desc.putInt(4, D3D11_SRV_DIMENSION_TEXTURE2D)
            desc.putInt(8, 0)  // MostDetailedMip
            desc.putInt(12, -1) // MipLevels = all
            val out = s.callocPointer(1)
            val hr = callInt(
                cifCreateSrv, vtableFn(device, VT_DEV_CREATE_SRV), s,
                aPtr(s, device), aPtr(s, resource), aPtr(s, MemoryUtil.memAddress(desc)), aPtr(s, MemoryUtil.memAddress(out))
            )
            checkHr(hr, "CreateShaderResourceView")
            return out.get(0)
        }
    }

    fun createRtv(device: Long, resource: Long): Long {
        MemoryStack.stackPush().use { s ->
            val out = s.callocPointer(1)
            val hr = callInt(
                cifCreateRtv, vtableFn(device, VT_DEV_CREATE_RTV), s,
                aPtr(s, device), aPtr(s, resource), aPtr(s, 0L), aPtr(s, MemoryUtil.memAddress(out))
            )
            checkHr(hr, "CreateRenderTargetView")
            return out.get(0)
        }
    }

    fun createDsv(device: Long, resource: Long): Long {
        MemoryStack.stackPush().use { s ->
            val out = s.callocPointer(1)
            val hr = callInt(
                cifCreateDsv, vtableFn(device, VT_DEV_CREATE_DSV), s,
                aPtr(s, device), aPtr(s, resource), aPtr(s, 0L), aPtr(s, MemoryUtil.memAddress(out))
            )
            checkHr(hr, "CreateDepthStencilView")
            return out.get(0)
        }
    }

    fun createVertexShader(device: Long, bytecode: ByteArray): Long {
        val mem = MemoryUtil.memAlloc(bytecode.size)
        try {
            mem.put(bytecode).flip()
            MemoryStack.stackPush().use { s ->
                val out = s.callocPointer(1)
                val hr = callInt(
                    cifCreateShader, vtableFn(device, VT_DEV_CREATE_VS), s,
                    aPtr(s, device), aPtr(s, MemoryUtil.memAddress(mem)), aU64(s, bytecode.size.toLong()),
                    aPtr(s, 0L), aPtr(s, MemoryUtil.memAddress(out))
                )
                checkHr(hr, "CreateVertexShader")
                return out.get(0)
            }
        } finally {
            MemoryUtil.memFree(mem)
        }
    }

    fun createPixelShader(device: Long, bytecode: ByteArray): Long {
        val mem = MemoryUtil.memAlloc(bytecode.size)
        try {
            mem.put(bytecode).flip()
            MemoryStack.stackPush().use { s ->
                val out = s.callocPointer(1)
                val hr = callInt(
                    cifCreateShader, vtableFn(device, VT_DEV_CREATE_PS), s,
                    aPtr(s, device), aPtr(s, MemoryUtil.memAddress(mem)), aU64(s, bytecode.size.toLong()),
                    aPtr(s, 0L), aPtr(s, MemoryUtil.memAddress(out))
                )
                checkHr(hr, "CreatePixelShader")
                return out.get(0)
            }
        } finally {
            MemoryUtil.memFree(mem)
        }
    }

    data class InputElement(
        val semanticIndex: Int,
        val format: Int,
        val inputSlot: Int,
        val alignedByteOffset: Int,
        val isPerInstance: Boolean
    )

    fun createInputLayout(device: Long, elements: List<InputElement>, vsBytecode: ByteArray): Long {
        val bcMem = MemoryUtil.memAlloc(vsBytecode.size)
        try {
            bcMem.put(vsBytecode).flip()
            MemoryStack.stackPush().use { s ->
                val semName = s.UTF8("TEXCOORD")
                val semAddr = MemoryUtil.memAddress(semName)
                val descs = s.calloc(elements.size * 32)
                for (idx in elements.indices) {
                    val el = elements[idx]
                    val off = idx * 32
                    descs.putLong(off, semAddr)
                    descs.putInt(off + 8, el.semanticIndex)
                    descs.putInt(off + 12, el.format)
                    descs.putInt(off + 16, el.inputSlot)
                    descs.putInt(off + 20, el.alignedByteOffset)
                    descs.putInt(off + 24, if (el.isPerInstance) D3D11_INPUT_PER_INSTANCE_DATA else D3D11_INPUT_PER_VERTEX_DATA)
                    descs.putInt(off + 28, if (el.isPerInstance) 1 else 0)
                }
                val out = s.callocPointer(1)
                val hr = callInt(
                    cifCreateInputLayout, vtableFn(device, VT_DEV_CREATE_INPUT_LAYOUT), s,
                    aPtr(s, device), aPtr(s, MemoryUtil.memAddress(descs)), aInt(s, elements.size),
                    aPtr(s, MemoryUtil.memAddress(bcMem)), aU64(s, vsBytecode.size.toLong()),
                    aPtr(s, MemoryUtil.memAddress(out))
                )
                checkHr(hr, "CreateInputLayout")
                return out.get(0)
            }
        } finally {
            MemoryUtil.memFree(bcMem)
        }
    }

    fun createBlendState(
        device: Long,
        blendEnable: Boolean,
        srcBlend: Int = D3D11_BLEND_ONE,
        dstBlend: Int = D3D11_BLEND_ZERO,
        srcBlendAlpha: Int = D3D11_BLEND_ONE,
        dstBlendAlpha: Int = D3D11_BLEND_ZERO
    ): Long {
        MemoryStack.stackPush().use { s ->
            val desc = s.calloc(264)
            desc.putInt(0, 0) // AlphaToCoverageEnable
            desc.putInt(4, 0) // IndependentBlendEnable
            val rt = 8
            desc.putInt(rt + 0, if (blendEnable) 1 else 0)
            desc.putInt(rt + 4, srcBlend)
            desc.putInt(rt + 8, dstBlend)
            desc.putInt(rt + 12, D3D11_BLEND_OP_ADD)
            desc.putInt(rt + 16, srcBlendAlpha)
            desc.putInt(rt + 20, dstBlendAlpha)
            desc.putInt(rt + 24, D3D11_BLEND_OP_ADD)
            desc.put(rt + 28, D3D11_COLOR_WRITE_ENABLE_ALL.toByte())
            val out = s.callocPointer(1)
            val hr = callInt(
                cifCreateState, vtableFn(device, VT_DEV_CREATE_BLEND_STATE), s,
                aPtr(s, device), aPtr(s, MemoryUtil.memAddress(desc)), aPtr(s, MemoryUtil.memAddress(out))
            )
            checkHr(hr, "CreateBlendState")
            return out.get(0)
        }
    }

    fun createDepthStencilState(device: Long, depthTest: Boolean, depthWrite: Boolean): Long {
        MemoryStack.stackPush().use { s ->
            val desc = s.calloc(52)
            desc.putInt(0, if (depthTest) 1 else 0)
            desc.putInt(4, if (depthWrite) D3D11_DEPTH_WRITE_MASK_ALL else D3D11_DEPTH_WRITE_MASK_ZERO)
            desc.putInt(8, D3D11_COMPARISON_LESS_EQUAL)
            desc.putInt(12, 0) // StencilEnable
            desc.put(16, 0xFF.toByte())
            desc.put(17, 0xFF.toByte())
            // FrontFace & BackFace (each 16 bytes: failOp, depthFailOp, passOp, func)
            for (base in intArrayOf(20, 36)) {
                desc.putInt(base + 0, 1) // KEEP
                desc.putInt(base + 4, 1)
                desc.putInt(base + 8, 1)
                desc.putInt(base + 12, D3D11_COMPARISON_ALWAYS)
            }
            val out = s.callocPointer(1)
            val hr = callInt(
                cifCreateState, vtableFn(device, VT_DEV_CREATE_DEPTH_STENCIL_STATE), s,
                aPtr(s, device), aPtr(s, MemoryUtil.memAddress(desc)), aPtr(s, MemoryUtil.memAddress(out))
            )
            checkHr(hr, "CreateDepthStencilState")
            return out.get(0)
        }
    }

    fun createRasterizerState(device: Long, cullMode: Int): Long {
        MemoryStack.stackPush().use { s ->
            val desc = s.calloc(40)
            desc.putInt(0, D3D11_FILL_SOLID)
            desc.putInt(4, cullMode)
            desc.putInt(8, 1) // FrontCounterClockwise = TRUE (matches OpenGL winding)
            desc.putInt(24, 0) // DepthClipEnable = FALSE
            desc.putInt(28, 0) // ScissorEnable
            desc.putInt(32, 0) // MultisampleEnable
            desc.putInt(36, 0) // AntialiasedLineEnable
            val out = s.callocPointer(1)
            val hr = callInt(
                cifCreateState, vtableFn(device, VT_DEV_CREATE_RASTERIZER_STATE), s,
                aPtr(s, device), aPtr(s, MemoryUtil.memAddress(desc)), aPtr(s, MemoryUtil.memAddress(out))
            )
            checkHr(hr, "CreateRasterizerState")
            return out.get(0)
        }
    }

    fun createSamplerState(device: Long, linear: Boolean, clamp: Boolean): Long {
        MemoryStack.stackPush().use { s ->
            val desc = s.calloc(52)
            desc.putInt(0, if (linear) D3D11_FILTER_MIN_MAG_MIP_LINEAR else D3D11_FILTER_MIN_MAG_MIP_POINT)
            val addr = if (clamp) D3D11_TEXTURE_ADDRESS_CLAMP else D3D11_TEXTURE_ADDRESS_WRAP
            desc.putInt(4, addr)
            desc.putInt(8, addr)
            desc.putInt(12, addr)
            desc.putFloat(16, 0f) // MipLODBias
            desc.putInt(20, 1)    // MaxAnisotropy
            desc.putInt(24, D3D11_COMPARISON_NEVER)
            desc.putFloat(44, 0f) // MinLOD
            desc.putFloat(48, Float.MAX_VALUE) // MaxLOD
            val out = s.callocPointer(1)
            val hr = callInt(
                cifCreateState, vtableFn(device, VT_DEV_CREATE_SAMPLER_STATE), s,
                aPtr(s, device), aPtr(s, MemoryUtil.memAddress(desc)), aPtr(s, MemoryUtil.memAddress(out))
            )
            checkHr(hr, "CreateSamplerState")
            return out.get(0)
        }
    }

    // ---- SwapChain helpers ----

    fun swapChainGetBackBuffer(swapChain: Long): Long {
        MemoryStack.stackPush().use { s ->
            val guidBuf = s.malloc(16).put(IID_ID3D11Texture2D).flip() as ByteBuffer
            val out = s.callocPointer(1)
            val hr = callInt(
                cifGetBuffer, vtableFn(swapChain, VT_SWAPCHAIN_GET_BUFFER), s,
                aPtr(s, swapChain), aInt(s, 0), aPtr(s, MemoryUtil.memAddress(guidBuf)),
                aPtr(s, MemoryUtil.memAddress(out))
            )
            checkHr(hr, "IDXGISwapChain::GetBuffer")
            return out.get(0)
        }
    }

    fun swapChainResizeBuffers(swapChain: Long, width: Int, height: Int) {
        MemoryStack.stackPush().use { s ->
            val hr = callInt(
                cifResizeBuffers, vtableFn(swapChain, VT_SWAPCHAIN_RESIZE_BUFFERS), s,
                aPtr(s, swapChain), aInt(s, 0), aInt(s, width.coerceAtLeast(1)),
                aInt(s, height.coerceAtLeast(1)), aInt(s, DXGI_FORMAT_UNKNOWN), aInt(s, 0)
            )
            checkHr(hr, "IDXGISwapChain::ResizeBuffers(${width}x${height})")
        }
    }

    fun swapChainPresent(swapChain: Long, syncInterval: Int) {
        MemoryStack.stackPush().use { s ->
            callInt(
                cifPresent, vtableFn(swapChain, VT_SWAPCHAIN_PRESENT), s,
                aPtr(s, swapChain), aInt(s, syncInterval), aInt(s, 0)
            )
        }
    }

    // ---- Immediate context commands ----

    fun mapWriteDiscard(ctx: Long, resource: Long): Long {
        MemoryStack.stackPush().use { s ->
            val mapped = s.calloc(16)
            val hr = callInt(
                cifMap, vtableFn(ctx, VT_CTX_MAP), s,
                aPtr(s, ctx), aPtr(s, resource), aInt(s, 0),
                aInt(s, D3D11_MAP_WRITE_DISCARD), aInt(s, 0), aPtr(s, MemoryUtil.memAddress(mapped))
            )
            checkHr(hr, "ID3D11DeviceContext::Map")
            return mapped.getLong(0)
        }
    }

    fun unmap(ctx: Long, resource: Long) {
        MemoryStack.stackPush().use { s ->
            callVoid(cifUnmap, vtableFn(ctx, VT_CTX_UNMAP), s, aPtr(s, ctx), aPtr(s, resource), aInt(s, 0))
        }
    }

    fun updateSubresource(ctx: Long, resource: Long, data: ByteBuffer, rowPitch: Int) {
        MemoryStack.stackPush().use { s ->
            callVoid(
                cifUpdateSubresource, vtableFn(ctx, VT_CTX_UPDATE_SUBRESOURCE), s,
                aPtr(s, ctx), aPtr(s, resource), aInt(s, 0), aPtr(s, 0L),
                aPtr(s, MemoryUtil.memAddress(data)), aInt(s, rowPitch), aInt(s, 0)
            )
        }
    }

    fun copyResource(ctx: Long, dst: Long, src: Long) {
        MemoryStack.stackPush().use { s ->
            callVoid(cifCopyResource, vtableFn(ctx, VT_CTX_COPY_RESOURCE), s, aPtr(s, ctx), aPtr(s, dst), aPtr(s, src))
        }
    }

    fun generateMips(ctx: Long, srv: Long) {
        MemoryStack.stackPush().use { s ->
            callVoid(cifGenerateMips, vtableFn(ctx, VT_CTX_GENERATE_MIPS), s, aPtr(s, ctx), aPtr(s, srv))
        }
    }

    fun omSetRenderTargets(ctx: Long, rtv: Long, dsv: Long) {
        MemoryStack.stackPush().use { s ->
            val rtvArr = s.pointers(rtv)
            callVoid(
                cifOMSetRenderTargets, vtableFn(ctx, VT_CTX_OM_SET_RENDER_TARGETS), s,
                aPtr(s, ctx), aInt(s, if (rtv != 0L) 1 else 0),
                aPtr(s, if (rtv != 0L) MemoryUtil.memAddress(rtvArr) else 0L),
                aPtr(s, dsv)
            )
        }
    }

    fun omSetBlendState(ctx: Long, blendState: Long) {
        MemoryStack.stackPush().use { s ->
            callVoid(
                cifOMSetBlendState, vtableFn(ctx, VT_CTX_OM_SET_BLEND_STATE), s,
                aPtr(s, ctx), aPtr(s, blendState), aPtr(s, 0L), aInt(s, -1)
            )
        }
    }

    fun omSetDepthStencilState(ctx: Long, dsState: Long) {
        MemoryStack.stackPush().use { s ->
            callVoid(
                cifOMSetDepthStencilState, vtableFn(ctx, VT_CTX_OM_SET_DEPTH_STENCIL_STATE), s,
                aPtr(s, ctx), aPtr(s, dsState), aInt(s, 0)
            )
        }
    }

    fun rsSetState(ctx: Long, rsState: Long) {
        MemoryStack.stackPush().use { s ->
            callVoid(cifRSSetState, vtableFn(ctx, VT_CTX_RS_SET_STATE), s, aPtr(s, ctx), aPtr(s, rsState))
        }
    }

    fun rsSetViewport(ctx: Long, x: Float, y: Float, w: Float, h: Float) {
        MemoryStack.stackPush().use { s ->
            val vp = s.calloc(24)
            vp.putFloat(0, x)
            vp.putFloat(4, y)
            vp.putFloat(8, w.coerceAtLeast(1f))
            vp.putFloat(12, h.coerceAtLeast(1f))
            vp.putFloat(16, 0f)
            vp.putFloat(20, 1f)
            callVoid(cifRSSetViewports, vtableFn(ctx, VT_CTX_RS_SET_VIEWPORTS), s, aPtr(s, ctx), aInt(s, 1), aPtr(s, MemoryUtil.memAddress(vp)))
        }
    }

    fun clearRtv(ctx: Long, rtv: Long, r: Float, g: Float, b: Float, a: Float) {
        MemoryStack.stackPush().use { s ->
            val color = s.floats(r, g, b, a)
            callVoid(cifClearRTV, vtableFn(ctx, VT_CTX_CLEAR_RTV), s, aPtr(s, ctx), aPtr(s, rtv), aPtr(s, MemoryUtil.memAddress(color)))
        }
    }

    fun clearDsv(ctx: Long, dsv: Long) {
        MemoryStack.stackPush().use { s ->
            callVoid(cifClearDSV, vtableFn(ctx, VT_CTX_CLEAR_DSV), s, aPtr(s, ctx), aPtr(s, dsv), aInt(s, D3D11_CLEAR_DEPTH), aFloat(s, 1f), aInt(s, 0))
        }
    }

    fun iaSetInputLayout(ctx: Long, layout: Long) {
        MemoryStack.stackPush().use { s ->
            callVoid(cifSetInputLayout, vtableFn(ctx, VT_CTX_IA_SET_INPUT_LAYOUT), s, aPtr(s, ctx), aPtr(s, layout))
        }
    }

    fun iaSetVertexBuffer(ctx: Long, slot: Int, buffer: Long, strideBytes: Int) {
        MemoryStack.stackPush().use { s ->
            val bufPtr = s.pointers(buffer)
            val stride = s.ints(strideBytes)
            val offset = s.ints(0)
            callVoid(
                cifSetVertexBuffers, vtableFn(ctx, VT_CTX_IA_SET_VERTEX_BUFFERS), s,
                aPtr(s, ctx), aInt(s, slot), aInt(s, 1),
                aPtr(s, MemoryUtil.memAddress(bufPtr)),
                aPtr(s, MemoryUtil.memAddress(stride)),
                aPtr(s, MemoryUtil.memAddress(offset))
            )
        }
    }

    fun iaSetIndexBuffer(ctx: Long, buffer: Long) {
        MemoryStack.stackPush().use { s ->
            callVoid(
                cifSetIndexBuffer, vtableFn(ctx, VT_CTX_IA_SET_INDEX_BUFFER), s,
                aPtr(s, ctx), aPtr(s, buffer), aInt(s, DXGI_FORMAT_R32_UINT), aInt(s, 0)
            )
        }
    }

    fun iaSetPrimitiveTopology(ctx: Long, topology: Int) {
        MemoryStack.stackPush().use { s ->
            callVoid(cifSetTopology, vtableFn(ctx, VT_CTX_IA_SET_PRIMITIVE_TOPOLOGY), s, aPtr(s, ctx), aInt(s, topology))
        }
    }

    fun vsSetShader(ctx: Long, shader: Long) {
        MemoryStack.stackPush().use { s ->
            callVoid(cifSetShader, vtableFn(ctx, VT_CTX_VS_SET_SHADER), s, aPtr(s, ctx), aPtr(s, shader), aPtr(s, 0L), aInt(s, 0))
        }
    }

    fun psSetShader(ctx: Long, shader: Long) {
        MemoryStack.stackPush().use { s ->
            callVoid(cifSetShader, vtableFn(ctx, VT_CTX_PS_SET_SHADER), s, aPtr(s, ctx), aPtr(s, shader), aPtr(s, 0L), aInt(s, 0))
        }
    }

    fun vsSetConstantBuffer(ctx: Long, slot: Int, buffer: Long) {
        MemoryStack.stackPush().use { s ->
            val arr = s.pointers(buffer)
            callVoid(cifSetCB, vtableFn(ctx, VT_CTX_VS_SET_CONSTANT_BUFFERS), s, aPtr(s, ctx), aInt(s, slot), aInt(s, 1), aPtr(s, MemoryUtil.memAddress(arr)))
        }
    }

    fun psSetConstantBuffer(ctx: Long, slot: Int, buffer: Long) {
        MemoryStack.stackPush().use { s ->
            val arr = s.pointers(buffer)
            callVoid(cifSetCB, vtableFn(ctx, VT_CTX_PS_SET_CONSTANT_BUFFERS), s, aPtr(s, ctx), aInt(s, slot), aInt(s, 1), aPtr(s, MemoryUtil.memAddress(arr)))
        }
    }

    fun psSetShaderResource(ctx: Long, slot: Int, srv: Long) {
        MemoryStack.stackPush().use { s ->
            val arr = s.pointers(srv)
            callVoid(cifSetSRV, vtableFn(ctx, VT_CTX_PS_SET_SHADER_RESOURCES), s, aPtr(s, ctx), aInt(s, slot), aInt(s, 1), aPtr(s, MemoryUtil.memAddress(arr)))
        }
    }

    fun psClearShaderResources(ctx: Long, count: Int) {
        MemoryStack.stackPush().use { s ->
            val arr: PointerBuffer = s.callocPointer(count)
            callVoid(cifSetSRV, vtableFn(ctx, VT_CTX_PS_SET_SHADER_RESOURCES), s, aPtr(s, ctx), aInt(s, 0), aInt(s, count), aPtr(s, MemoryUtil.memAddress(arr)))
        }
    }

    fun psSetSampler(ctx: Long, slot: Int, sampler: Long) {
        MemoryStack.stackPush().use { s ->
            val arr = s.pointers(sampler)
            callVoid(cifSetSamplers, vtableFn(ctx, VT_CTX_PS_SET_SAMPLERS), s, aPtr(s, ctx), aInt(s, slot), aInt(s, 1), aPtr(s, MemoryUtil.memAddress(arr)))
        }
    }

    fun drawIndexedInstanced(ctx: Long, indexCount: Int, instanceCount: Int) {
        MemoryStack.stackPush().use { s ->
            callVoid(
                cifDrawIndexedInstanced, vtableFn(ctx, VT_CTX_DRAW_INDEXED_INSTANCED), s,
                aPtr(s, ctx), aInt(s, indexCount), aInt(s, instanceCount), aInt(s, 0), aInt(s, 0), aInt(s, 0)
            )
        }
    }
}
