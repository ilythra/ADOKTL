package com.adoktl.platform.desktop.gfx

import com.adoktl.render.gfx.*
import com.adoktl.util.DebugLog
import org.lwjgl.PointerBuffer
import org.lwjgl.system.MemoryStack
import org.lwjgl.system.MemoryUtil
import org.lwjgl.system.windows.WinBase
import org.lwjgl.util.shaderc.Shaderc
import org.lwjgl.vulkan.*
import java.nio.ByteBuffer
import java.nio.LongBuffer
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min

/**
 * Vulkan 1.1+ implementation of [GfxDevice] using LWJGL Vulkan bindings and runtime
 * GLSL 450 -> SPIR-V compilation via LWJGL Shaderc. Loads the host OS Vulkan loader
 * (`vulkan-1.dll` / `libvulkan.so.1` / MoltenVK) dynamically with graceful fallback.
 */
class VulkanDevice : GfxDevice, DesktopNativeTextureDevice {

    override val backend: GfxBackendType = GfxBackendType.VULKAN
    override var backendInfo: String = "Vulkan"
        private set

    var vsync: Boolean = true

    private var instance: VkInstance? = null
    private var physicalDevice: VkPhysicalDevice? = null
    private var device: VkDevice? = null
    private var graphicsQueue: VkQueue? = null
    private var graphicsQueueFamily = -1
    private var memProps: VkPhysicalDeviceMemoryProperties? = null
    private var minUboAlignment = 256L
    private var maxImageDim = 8192

    private var surface = VK10.VK_NULL_HANDLE
    private var swapchain = VK10.VK_NULL_HANDLE
    private var swapchainFormat = VK10.VK_FORMAT_B8G8R8A8_UNORM
    private var swapchainWidth = 0
    private var swapchainHeight = 0
    private var swapchainVsync = true
    private var swapchainDirty = false
    private var headless = false
    private var initialized = false

    private var swapchainImages = LongArray(0)
    private var swapchainViews = LongArray(0)
    private var swapchainLayouts = IntArray(0)
    private var swapchainClearedThisFrame = BooleanArray(0)
    private var swapchainDepthImage = VK10.VK_NULL_HANDLE
    private var swapchainDepthMemory = VK10.VK_NULL_HANDLE
    private var swapchainDepthView = VK10.VK_NULL_HANDLE
    private var swapchainFramebuffers = LongArray(0)
    private var currentImageIndex = 0
    private var frameAcquired = false
    private var inFrame = false

    private var depthFormat = VK10.VK_FORMAT_D24_UNORM_S8_UINT

    private var shadercCompiler = 0L
    private var descriptorSetLayout = VK10.VK_NULL_HANDLE
    private var pipelineLayout = VK10.VK_NULL_HANDLE
    private var uploadCmdPool = VK10.VK_NULL_HANDLE
    private var uploadCmdBuf: VkCommandBuffer? = null
    private var uploadFence = VK10.VK_NULL_HANDLE
    private var uploadStagingBuffer = VK10.VK_NULL_HANDLE
    private var uploadStagingMemory = VK10.VK_NULL_HANDLE
    private var uploadStagingMapped = 0L
    private var uploadStagingSize = 0L

    private val samplers = HashMap<Int, Long>()
    private val renderPassCache = HashMap<Long, Long>()
    private val filterFsCache = HashMap<String, Long>()
    private var sharedFullscreenVs = VK10.VK_NULL_HANDLE
    private val ownedShaderModules = ArrayList<Long>()
    private val ownedPipelines = ArrayList<Long>()
    private val ownedBuffers = ArrayList<VkBufferAlloc>()
    private val ownedTextures = ArrayList<VkTexture>()
    private val ownedRenderTargets = ArrayList<VkRenderTarget>()

    private var fallbackWhiteTex: VkTexture? = null

    private val frames = ArrayList<FrameSlot>(MAX_FRAMES_IN_FLIGHT)
    private var frameIndex = 0

    // Immediate-mode state tracking
    private var currentPipeline: VkPipelineHandle? = null
    private var boundVertexBuffer: VkBuffer? = null
    private var boundIndexBuffer: VkBuffer? = null
    private var boundInstanceBuffer: VkBuffer? = null
    private val boundTextures = arrayOfNulls<VkTexture>(MAX_TEXTURE_UNITS)
    private val uniformScratch = HashMap<GfxPipelineKey, FloatArray>()
    private var currentCamera: FloatArray? = null

    // Lazy render pass state
    private var activeRenderPassOpen = false
    private var activeRenderPassTarget: VkRenderTarget? = null
    private var pendingTarget: VkRenderTarget? = null
    private var pendingViewport = GfxViewport(0, 0, 1, 1)
    private var pendingClear: GfxClearColor? = null
    private var hasPendingTargetChange = false
    private var viewportWidth = 1
    private var viewportHeight = 1

    private var drawCalls = 0
    private var triangles = 0
    private var instances = 0

    override val stats: GfxStats
        get() = GfxStats(drawCalls, triangles, instances)

    private class VkBufferAlloc(
        val buffer: Long,
        val memory: Long,
        val sizeBytes: Long,
        val mappedPtr: Long
    )

    private class VkBuffer(
        var alloc: VkBufferAlloc?,
        val kind: GfxBufferKind,
        val usage: GfxBufferUsage,
        override var sizeBytes: Int,
        var activeVkBuffer: Long = alloc?.buffer ?: VK10.VK_NULL_HANDLE,
        var activeOffset: Long = 0L
    ) : GfxBuffer

    private class VkTexture(
        var image: Long,
        var memory: Long,
        var view: Long,
        val sampler: Long,
        val format: Int,
        override val width: Int,
        override val height: Int,
        override val logicalWidth: Int = width,
        override val logicalHeight: Int = height,
        var layout: Int = VK10.VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL,
        val isRenderTargetColor: Boolean = false
    ) : GfxTexture

    private class VkRenderTarget(
        var colorTex: VkTexture,
        var depthImage: Long,
        var depthMemory: Long,
        var depthView: Long,
        var framebuffer: Long,
        val withDepth: Boolean,
        val linearFilter: Boolean,
        override var width: Int,
        override var height: Int
    ) : GfxRenderTarget {
        override val colorTexture: GfxTexture get() = colorTex
    }

    private class VkPipelineHandle(
        val vsModule: Long,
        val fsModule: Long,
        override val desc: GfxPipelineDesc,
        val uboLayout: HlslCBufferLayout,
        val variants: HashMap<Long, Long> = HashMap()
    ) : GfxPipeline

    private class DynamicArena(
        var alloc: VkBufferAlloc,
        var offset: Long = 0L
    )

    private class FrameSlot(
        val cmdPool: Long,
        val cmdBuf: VkCommandBuffer,
        val inFlightFence: Long,
        val imageAvailableSem: Long,
        val renderFinishedSem: Long,
        val descriptorPools: MutableList<Long>,
        var activePoolIndex: Int = 0,
        var arena: DynamicArena,
        val retiredArenas: MutableList<VkBufferAlloc> = ArrayList()
    )

    fun initForWin32Window(hwnd: Long, width: Int, height: Int) {
        if (initialized) return
        val exts = arrayOf(
            KHRSurface.VK_KHR_SURFACE_EXTENSION_NAME,
            KHRWin32Surface.VK_KHR_WIN32_SURFACE_EXTENSION_NAME
        )
        createInstance(exts)
        MemoryStack.stackPush().use { stack ->
            val err = stack.callocInt(1)
            val ci = VkWin32SurfaceCreateInfoKHR.calloc(stack)
                .sType(KHRWin32Surface.VK_STRUCTURE_TYPE_WIN32_SURFACE_CREATE_INFO_KHR)
                .hinstance(WinBase.GetModuleHandle(err, null as ByteBuffer?))
                .hwnd(hwnd)
            val pSurf = stack.mallocLong(1)
            checkVk(KHRWin32Surface.vkCreateWin32SurfaceKHR(instance!!, ci, null, pSurf), "vkCreateWin32SurfaceKHR")
            surface = pSurf[0]
        }
        headless = false
        finishInit(width, height)
    }

    fun initForXlibWindow(display: Long, window: Long, width: Int, height: Int) {
        if (initialized) return
        val exts = arrayOf(
            KHRSurface.VK_KHR_SURFACE_EXTENSION_NAME,
            KHRXlibSurface.VK_KHR_XLIB_SURFACE_EXTENSION_NAME
        )
        createInstance(exts)
        MemoryStack.stackPush().use { stack ->
            val ci = VkXlibSurfaceCreateInfoKHR.calloc(stack)
                .sType(KHRXlibSurface.VK_STRUCTURE_TYPE_XLIB_SURFACE_CREATE_INFO_KHR)
                .dpy(display)
                .window(window)
            val pSurf = stack.mallocLong(1)
            checkVk(KHRXlibSurface.vkCreateXlibSurfaceKHR(instance!!, ci, null, pSurf), "vkCreateXlibSurfaceKHR")
            surface = pSurf[0]
        }
        headless = false
        finishInit(width, height)
    }

    fun initHeadless() {
        if (initialized) return
        createInstance(emptyArray())
        surface = VK10.VK_NULL_HANDLE
        headless = true
        finishInit(1, 1)
    }

    private fun createInstance(requiredExtensions: Array<String>) {
        MemoryStack.stackPush().use { stack ->
            val appInfo = VkApplicationInfo.calloc(stack)
                .sType(VK10.VK_STRUCTURE_TYPE_APPLICATION_INFO)
                .pApplicationName(stack.UTF8("ADOKTL"))
                .applicationVersion(VK10.VK_MAKE_VERSION(0, 1, 1))
                .pEngineName(stack.UTF8("ADOKTL-Gfx"))
                .engineVersion(VK10.VK_MAKE_VERSION(1, 0, 0))
                .apiVersion(VK11.VK_API_VERSION_1_1)

            val ppExts = stack.mallocPointer(requiredExtensions.size)
            for (ext in requiredExtensions) {
                ppExts.put(stack.UTF8(ext))
            }
            ppExts.flip()

            val ci = VkInstanceCreateInfo.calloc(stack)
                .sType(VK10.VK_STRUCTURE_TYPE_INSTANCE_CREATE_INFO)
                .pApplicationInfo(appInfo)
                .ppEnabledExtensionNames(if (requiredExtensions.isNotEmpty()) ppExts else null)

            val pInst = stack.mallocPointer(1)
            checkVk(VK10.vkCreateInstance(ci, null, pInst), "vkCreateInstance")
            instance = VkInstance(pInst[0], ci)
        }
    }

    private fun finishInit(width: Int, height: Int) {
        pickPhysicalDevice()
        createLogicalDevice()
        initShaderc()
        createDescriptorAndPipelineLayouts()
        createUploadResources()
        createSharedSamplers()
        createFallbackWhiteTexture()
        createFrameSlots()
        if (!headless) {
            createSwapchain(width.coerceAtLeast(1), height.coerceAtLeast(1), vsync)
        }
        initialized = true
    }

    private fun pickPhysicalDevice() {
        val inst = instance!!
        MemoryStack.stackPush().use { stack ->
            val pCount = stack.mallocInt(1)
            checkVk(VK10.vkEnumeratePhysicalDevices(inst, pCount, null), "vkEnumeratePhysicalDevices(count)")
            val count = pCount[0]
            if (count <= 0) error("No Vulkan physical devices available")
            val pDevs = stack.mallocPointer(count)
            checkVk(VK10.vkEnumeratePhysicalDevices(inst, pCount, pDevs), "vkEnumeratePhysicalDevices(list)")

            var bestDev: VkPhysicalDevice? = null
            var bestQueue = -1
            var bestScore = -1
            var bestName = "Vulkan"
            var bestMaxTex = 8192
            var bestUboAlign = 256L

            for (i in 0 until count) {
                val pd = VkPhysicalDevice(pDevs[i], inst)
                val qIdx = findGraphicsQueueFamily(pd, stack)
                if (qIdx < 0) continue
                val props = VkPhysicalDeviceProperties.calloc(stack)
                VK10.vkGetPhysicalDeviceProperties(pd, props)
                val typeScore = when (props.deviceType()) {
                    VK10.VK_PHYSICAL_DEVICE_TYPE_DISCRETE_GPU -> 1000
                    VK10.VK_PHYSICAL_DEVICE_TYPE_INTEGRATED_GPU -> 500
                    VK10.VK_PHYSICAL_DEVICE_TYPE_VIRTUAL_GPU -> 200
                    else -> 100
                }
                if (typeScore > bestScore) {
                    bestScore = typeScore
                    bestDev = pd
                    bestQueue = qIdx
                    bestName = props.deviceNameString()
                    bestMaxTex = props.limits().maxImageDimension2D().coerceAtLeast(1024)
                    bestUboAlign = props.limits().minUniformBufferOffsetAlignment().coerceAtLeast(16L)
                }
            }

            if (bestDev == null || bestQueue < 0) error("No Vulkan device with graphics+present queue found")
            physicalDevice = bestDev
            graphicsQueueFamily = bestQueue
            backendInfo = "Vulkan ($bestName)"
            maxImageDim = bestMaxTex
            minUboAlignment = bestUboAlign

            val mp = VkPhysicalDeviceMemoryProperties.calloc()
            VK10.vkGetPhysicalDeviceMemoryProperties(bestDev, mp)
            memProps = mp

            var deviceLocalBytes = 0L
            for (h in 0 until mp.memoryHeapCount()) {
                val heap = mp.memoryHeaps(h)
                if ((heap.flags() and VK10.VK_MEMORY_HEAP_DEVICE_LOCAL_BIT) != 0) {
                    deviceLocalBytes = max(deviceLocalBytes, heap.size())
                }
            }
            val vram = deviceLocalBytes.takeIf { it > 0L }
            GlDevice.lastKnownGpuMemory = GlDevice.GpuMemorySnapshot(
                maxTextureSize = maxImageDim,
                dedicatedVramBytes = vram,
                availableVramBytes = vram
            )
            depthFormat = pickDepthFormat(bestDev, stack)
        }
    }

    private fun findGraphicsQueueFamily(pd: VkPhysicalDevice, stack: MemoryStack): Int {
        val pCount = stack.mallocInt(1)
        VK10.vkGetPhysicalDeviceQueueFamilyProperties(pd, pCount, null)
        val families = VkQueueFamilyProperties.calloc(pCount[0], stack)
        VK10.vkGetPhysicalDeviceQueueFamilyProperties(pd, pCount, families)
        val pSupported = stack.mallocInt(1)
        for (q in 0 until pCount[0]) {
            val hasGfx = (families[q].queueFlags() and VK10.VK_QUEUE_GRAPHICS_BIT) != 0
            if (!hasGfx) continue
            if (headless) return q
            pSupported.put(0, 0)
            KHRSurface.vkGetPhysicalDeviceSurfaceSupportKHR(pd, q, surface, pSupported)
            if (pSupported[0] == VK10.VK_TRUE) return q
        }
        return -1
    }

    private fun pickDepthFormat(pd: VkPhysicalDevice, stack: MemoryStack): Int {
        val candidates = intArrayOf(
            VK10.VK_FORMAT_D24_UNORM_S8_UINT,
            VK10.VK_FORMAT_D32_SFLOAT,
            VK10.VK_FORMAT_D32_SFLOAT_S8_UINT,
            VK10.VK_FORMAT_D16_UNORM
        )
        val props = VkFormatProperties.calloc(stack)
        for (fmt in candidates) {
            VK10.vkGetPhysicalDeviceFormatProperties(pd, fmt, props)
            if ((props.optimalTilingFeatures() and VK10.VK_FORMAT_FEATURE_DEPTH_STENCIL_ATTACHMENT_BIT) != 0) {
                return fmt
            }
        }
        return VK10.VK_FORMAT_D32_SFLOAT
    }

    private fun createLogicalDevice() {
        val pd = physicalDevice!!
        MemoryStack.stackPush().use { stack ->
            val qPrio = stack.floats(1.0f)
            val qci = VkDeviceQueueCreateInfo.calloc(1, stack)
                .sType(VK10.VK_STRUCTURE_TYPE_DEVICE_QUEUE_CREATE_INFO)
                .queueFamilyIndex(graphicsQueueFamily)
                .pQueuePriorities(qPrio)

            val ppDevExts = if (!headless) {
                stack.mallocPointer(1).apply {
                    put(stack.UTF8(KHRSwapchain.VK_KHR_SWAPCHAIN_EXTENSION_NAME))
                    flip()
                }
            } else null

            val ci = VkDeviceCreateInfo.calloc(stack)
                .sType(VK10.VK_STRUCTURE_TYPE_DEVICE_CREATE_INFO)
                .pQueueCreateInfos(qci)
                .ppEnabledExtensionNames(ppDevExts)

            val pDev = stack.mallocPointer(1)
            checkVk(VK10.vkCreateDevice(pd, ci, null, pDev), "vkCreateDevice")
            val dev = VkDevice(pDev[0], pd, ci)
            device = dev

            val pQueue = stack.mallocPointer(1)
            VK10.vkGetDeviceQueue(dev, graphicsQueueFamily, 0, pQueue)
            graphicsQueue = VkQueue(pQueue[0], dev)
        }
    }

    private fun initShaderc() {
        shadercCompiler = Shaderc.shaderc_compiler_initialize()
        if (shadercCompiler == 0L) error("Failed to initialize Shaderc GLSL compiler")
    }

    private fun createDescriptorAndPipelineLayouts() {
        val dev = device!!
        MemoryStack.stackPush().use { stack ->
            val bindings = VkDescriptorSetLayoutBinding.calloc(1 + MAX_TEXTURE_UNITS, stack)
            bindings[0]
                .binding(0)
                .descriptorType(VK10.VK_DESCRIPTOR_TYPE_UNIFORM_BUFFER)
                .descriptorCount(1)
                .stageFlags(VK10.VK_SHADER_STAGE_VERTEX_BIT or VK10.VK_SHADER_STAGE_FRAGMENT_BIT)
            for (u in 0 until MAX_TEXTURE_UNITS) {
                bindings[1 + u]
                    .binding(1 + u)
                    .descriptorType(VK10.VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER)
                    .descriptorCount(1)
                    .stageFlags(VK10.VK_SHADER_STAGE_FRAGMENT_BIT)
            }
            val dslCi = VkDescriptorSetLayoutCreateInfo.calloc(stack)
                .sType(VK10.VK_STRUCTURE_TYPE_DESCRIPTOR_SET_LAYOUT_CREATE_INFO)
                .pBindings(bindings)
            val pDsl = stack.mallocLong(1)
            checkVk(VK10.vkCreateDescriptorSetLayout(dev, dslCi, null, pDsl), "vkCreateDescriptorSetLayout")
            descriptorSetLayout = pDsl[0]

            val plCi = VkPipelineLayoutCreateInfo.calloc(stack)
                .sType(VK10.VK_STRUCTURE_TYPE_PIPELINE_LAYOUT_CREATE_INFO)
                .pSetLayouts(pDsl)
            val pPl = stack.mallocLong(1)
            checkVk(VK10.vkCreatePipelineLayout(dev, plCi, null, pPl), "vkCreatePipelineLayout")
            pipelineLayout = pPl[0]
        }
    }

    private fun createUploadResources() {
        val dev = device!!
        MemoryStack.stackPush().use { stack ->
            val cpCi = VkCommandPoolCreateInfo.calloc(stack)
                .sType(VK10.VK_STRUCTURE_TYPE_COMMAND_POOL_CREATE_INFO)
                .queueFamilyIndex(graphicsQueueFamily)
                .flags(VK10.VK_COMMAND_POOL_CREATE_RESET_COMMAND_BUFFER_BIT)
            val pCp = stack.mallocLong(1)
            checkVk(VK10.vkCreateCommandPool(dev, cpCi, null, pCp), "vkCreateCommandPool(upload)")
            uploadCmdPool = pCp[0]

            val allocInfo = VkCommandBufferAllocateInfo.calloc(stack)
                .sType(VK10.VK_STRUCTURE_TYPE_COMMAND_BUFFER_ALLOCATE_INFO)
                .commandPool(uploadCmdPool)
                .level(VK10.VK_COMMAND_BUFFER_LEVEL_PRIMARY)
                .commandBufferCount(1)
            val pCb = stack.mallocPointer(1)
            checkVk(VK10.vkAllocateCommandBuffers(dev, allocInfo, pCb), "vkAllocateCommandBuffers(upload)")
            uploadCmdBuf = VkCommandBuffer(pCb[0], dev)

            val fCi = VkFenceCreateInfo.calloc(stack).sType(VK10.VK_STRUCTURE_TYPE_FENCE_CREATE_INFO)
            val pF = stack.mallocLong(1)
            checkVk(VK10.vkCreateFence(dev, fCi, null, pF), "vkCreateFence(upload)")
            uploadFence = pF[0]
        }
    }

    private fun ensureUploadStaging(neededBytes: Long) {
        if (uploadStagingBuffer != VK10.VK_NULL_HANDLE && uploadStagingSize >= neededBytes) return
        releaseUploadScratch()
        val size = max(neededBytes, 1024L * 1024L)
        val alloc = allocateBuffer(
            size,
            VK10.VK_BUFFER_USAGE_TRANSFER_SRC_BIT,
            VK10.VK_MEMORY_PROPERTY_HOST_VISIBLE_BIT or VK10.VK_MEMORY_PROPERTY_HOST_COHERENT_BIT,
            track = false
        )
        uploadStagingBuffer = alloc.buffer
        uploadStagingMemory = alloc.memory
        uploadStagingMapped = alloc.mappedPtr
        uploadStagingSize = size
    }

    fun releaseUploadScratch() {
        val dev = device ?: return
        if (uploadStagingBuffer != VK10.VK_NULL_HANDLE) {
            if (uploadStagingMapped != 0L) VK10.vkUnmapMemory(dev, uploadStagingMemory)
            VK10.vkDestroyBuffer(dev, uploadStagingBuffer, null)
            VK10.vkFreeMemory(dev, uploadStagingMemory, null)
            uploadStagingBuffer = VK10.VK_NULL_HANDLE
            uploadStagingMemory = VK10.VK_NULL_HANDLE
            uploadStagingMapped = 0L
            uploadStagingSize = 0L
        }
    }

    private fun createSharedSamplers() {
        val dev = device!!
        MemoryStack.stackPush().use { stack ->
            for (lin in 0..1) {
                for (cl in 0..1) {
                    val flt = if (lin == 1) VK10.VK_FILTER_LINEAR else VK10.VK_FILTER_NEAREST
                    val mip = if (lin == 1) VK10.VK_SAMPLER_MIPMAP_MODE_LINEAR else VK10.VK_SAMPLER_MIPMAP_MODE_NEAREST
                    val addr = if (cl == 1) VK10.VK_SAMPLER_ADDRESS_MODE_CLAMP_TO_EDGE else VK10.VK_SAMPLER_ADDRESS_MODE_REPEAT
                    val ci = VkSamplerCreateInfo.calloc(stack)
                        .sType(VK10.VK_STRUCTURE_TYPE_SAMPLER_CREATE_INFO)
                        .magFilter(flt)
                        .minFilter(flt)
                        .mipmapMode(mip)
                        .addressModeU(addr)
                        .addressModeV(addr)
                        .addressModeW(addr)
                        .maxLod(16.0f)
                        .borderColor(VK10.VK_BORDER_COLOR_INT_OPAQUE_BLACK)
                    val pS = stack.mallocLong(1)
                    checkVk(VK10.vkCreateSampler(dev, ci, null, pS), "vkCreateSampler")
                    samplers[lin * 2 + cl] = pS[0]
                }
            }
        }
    }

    private fun createFallbackWhiteTexture() {
        val pixels = byteArrayOf(-1, -1, -1, -1)
        fallbackWhiteTex = createTexture(
            GfxTextureDesc(1, 1, GfxTextureFormat.RGBA8, clampToEdge = true, linearFilter = false),
            pixels
        ) as VkTexture
    }

    private fun createDescriptorPool(dev: VkDevice): Long {
        MemoryStack.stackPush().use { stack ->
            val maxSets = 2048
            val sizes = VkDescriptorPoolSize.calloc(2, stack)
            sizes[0].type(VK10.VK_DESCRIPTOR_TYPE_UNIFORM_BUFFER).descriptorCount(maxSets)
            sizes[1].type(VK10.VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER).descriptorCount(maxSets * MAX_TEXTURE_UNITS)
            val ci = VkDescriptorPoolCreateInfo.calloc(stack)
                .sType(VK10.VK_STRUCTURE_TYPE_DESCRIPTOR_POOL_CREATE_INFO)
                .maxSets(maxSets)
                .pPoolSizes(sizes)
            val pPool = stack.mallocLong(1)
            checkVk(VK10.vkCreateDescriptorPool(dev, ci, null, pPool), "vkCreateDescriptorPool")
            return pPool[0]
        }
    }

    private fun createFrameSlots() {
        val dev = device!!
        MemoryStack.stackPush().use { stack ->
            repeat(MAX_FRAMES_IN_FLIGHT) {
                val cpCi = VkCommandPoolCreateInfo.calloc(stack)
                    .sType(VK10.VK_STRUCTURE_TYPE_COMMAND_POOL_CREATE_INFO)
                    .queueFamilyIndex(graphicsQueueFamily)
                    .flags(VK10.VK_COMMAND_POOL_CREATE_RESET_COMMAND_BUFFER_BIT)
                val pCp = stack.mallocLong(1)
                checkVk(VK10.vkCreateCommandPool(dev, cpCi, null, pCp), "vkCreateCommandPool(frame)")
                val cp = pCp[0]

                val allocInfo = VkCommandBufferAllocateInfo.calloc(stack)
                    .sType(VK10.VK_STRUCTURE_TYPE_COMMAND_BUFFER_ALLOCATE_INFO)
                    .commandPool(cp)
                    .level(VK10.VK_COMMAND_BUFFER_LEVEL_PRIMARY)
                    .commandBufferCount(1)
                val pCb = stack.mallocPointer(1)
                checkVk(VK10.vkAllocateCommandBuffers(dev, allocInfo, pCb), "vkAllocateCommandBuffers(frame)")
                val cb = VkCommandBuffer(pCb[0], dev)

                val fCi = VkFenceCreateInfo.calloc(stack)
                    .sType(VK10.VK_STRUCTURE_TYPE_FENCE_CREATE_INFO)
                    .flags(VK10.VK_FENCE_CREATE_SIGNALED_BIT)
                val pF = stack.mallocLong(1)
                checkVk(VK10.vkCreateFence(dev, fCi, null, pF), "vkCreateFence(frame)")

                val sCi = VkSemaphoreCreateInfo.calloc(stack)
                    .sType(VK10.VK_STRUCTURE_TYPE_SEMAPHORE_CREATE_INFO)
                val pS1 = stack.mallocLong(1)
                val pS2 = stack.mallocLong(1)
                checkVk(VK10.vkCreateSemaphore(dev, sCi, null, pS1), "vkCreateSemaphore(avail)")
                checkVk(VK10.vkCreateSemaphore(dev, sCi, null, pS2), "vkCreateSemaphore(done)")

                val pool = createDescriptorPool(dev)
                val arenaAlloc = allocateBuffer(
                    INITIAL_ARENA_BYTES,
                    VK10.VK_BUFFER_USAGE_VERTEX_BUFFER_BIT or
                        VK10.VK_BUFFER_USAGE_INDEX_BUFFER_BIT or
                        VK10.VK_BUFFER_USAGE_UNIFORM_BUFFER_BIT,
                    VK10.VK_MEMORY_PROPERTY_HOST_VISIBLE_BIT or VK10.VK_MEMORY_PROPERTY_HOST_COHERENT_BIT,
                    track = false
                )
                frames.add(
                    FrameSlot(
                        cmdPool = cp,
                        cmdBuf = cb,
                        inFlightFence = pF[0],
                        imageAvailableSem = pS1[0],
                        renderFinishedSem = pS2[0],
                        descriptorPools = mutableListOf(pool),
                        arena = DynamicArena(arenaAlloc)
                    )
                )
            }
        }
    }

    private fun destroySwapchain() {
        val dev = device ?: return
        for (fb in swapchainFramebuffers) if (fb != VK10.VK_NULL_HANDLE) VK10.vkDestroyFramebuffer(dev, fb, null)
        swapchainFramebuffers = LongArray(0)
        for (v in swapchainViews) if (v != VK10.VK_NULL_HANDLE) VK10.vkDestroyImageView(dev, v, null)
        swapchainViews = LongArray(0)
        swapchainImages = LongArray(0)
        swapchainLayouts = IntArray(0)
        swapchainClearedThisFrame = BooleanArray(0)
        if (swapchainDepthView != VK10.VK_NULL_HANDLE) {
            VK10.vkDestroyImageView(dev, swapchainDepthView, null)
            swapchainDepthView = VK10.VK_NULL_HANDLE
        }
        if (swapchainDepthImage != VK10.VK_NULL_HANDLE) {
            VK10.vkDestroyImage(dev, swapchainDepthImage, null)
            swapchainDepthImage = VK10.VK_NULL_HANDLE
        }
        if (swapchainDepthMemory != VK10.VK_NULL_HANDLE) {
            VK10.vkFreeMemory(dev, swapchainDepthMemory, null)
            swapchainDepthMemory = VK10.VK_NULL_HANDLE
        }
        if (swapchain != VK10.VK_NULL_HANDLE) {
            KHRSwapchain.vkDestroySwapchainKHR(dev, swapchain, null)
            swapchain = VK10.VK_NULL_HANDLE
        }
    }

    private fun createSwapchain(width: Int, height: Int, enableVsync: Boolean) {
        val dev = device!!
        val pd = physicalDevice!!
        destroySwapchain()
        MemoryStack.stackPush().use { stack ->
            val caps = VkSurfaceCapabilitiesKHR.calloc(stack)
            checkVk(KHRSurface.vkGetPhysicalDeviceSurfaceCapabilitiesKHR(pd, surface, caps), "getSurfaceCapabilities")

            val pFmtCount = stack.mallocInt(1)
            checkVk(KHRSurface.vkGetPhysicalDeviceSurfaceFormatsKHR(pd, surface, pFmtCount, null), "getSurfaceFormats")
            val fmts = VkSurfaceFormatKHR.calloc(pFmtCount[0], stack)
            checkVk(KHRSurface.vkGetPhysicalDeviceSurfaceFormatsKHR(pd, surface, pFmtCount, fmts), "getSurfaceFormats")
            var chosenFmt = fmts[0].format()
            var chosenCs = fmts[0].colorSpace()
            for (i in 0 until pFmtCount[0]) {
                val f = fmts[i].format()
                val cs = fmts[i].colorSpace()
                if (f == VK10.VK_FORMAT_B8G8R8A8_UNORM || f == VK10.VK_FORMAT_R8G8B8A8_UNORM) {
                    chosenFmt = f
                    chosenCs = cs
                    break
                }
            }
            swapchainFormat = chosenFmt

            val pModeCount = stack.mallocInt(1)
            checkVk(KHRSurface.vkGetPhysicalDeviceSurfacePresentModesKHR(pd, surface, pModeCount, null), "getPresentModes")
            val modes = stack.mallocInt(pModeCount[0])
            checkVk(KHRSurface.vkGetPhysicalDeviceSurfacePresentModesKHR(pd, surface, pModeCount, modes), "getPresentModes")
            var presentMode = KHRSurface.VK_PRESENT_MODE_FIFO_KHR
            if (!enableVsync) {
                var hasMailbox = false
                var hasImmediate = false
                for (i in 0 until pModeCount[0]) {
                    when (modes[i]) {
                        KHRSurface.VK_PRESENT_MODE_MAILBOX_KHR -> hasMailbox = true
                        KHRSurface.VK_PRESENT_MODE_IMMEDIATE_KHR -> hasImmediate = true
                    }
                }
                presentMode = when {
                    hasImmediate -> KHRSurface.VK_PRESENT_MODE_IMMEDIATE_KHR
                    hasMailbox -> KHRSurface.VK_PRESENT_MODE_MAILBOX_KHR
                    else -> KHRSurface.VK_PRESENT_MODE_FIFO_KHR
                }
            }

            val extW = if (caps.currentExtent().width() != -1) {
                caps.currentExtent().width().coerceAtLeast(1)
            } else {
                width.coerceIn(caps.minImageExtent().width(), caps.maxImageExtent().width()).coerceAtLeast(1)
            }
            val extH = if (caps.currentExtent().height() != -1) {
                caps.currentExtent().height().coerceAtLeast(1)
            } else {
                height.coerceIn(caps.minImageExtent().height(), caps.maxImageExtent().height()).coerceAtLeast(1)
            }
            swapchainWidth = extW
            swapchainHeight = extH
            swapchainVsync = enableVsync

            var minImgs = caps.minImageCount() + 1
            if (caps.maxImageCount() > 0 && minImgs > caps.maxImageCount()) {
                minImgs = caps.maxImageCount()
            }

            val sci = VkSwapchainCreateInfoKHR.calloc(stack)
                .sType(KHRSwapchain.VK_STRUCTURE_TYPE_SWAPCHAIN_CREATE_INFO_KHR)
                .surface(surface)
                .minImageCount(minImgs)
                .imageFormat(chosenFmt)
                .imageColorSpace(chosenCs)
                .imageExtent(VkExtent2D.calloc(stack).set(extW, extH))
                .imageArrayLayers(1)
                .imageUsage(VK10.VK_IMAGE_USAGE_COLOR_ATTACHMENT_BIT or VK10.VK_IMAGE_USAGE_TRANSFER_DST_BIT)
                .imageSharingMode(VK10.VK_SHARING_MODE_EXCLUSIVE)
                .preTransform(caps.currentTransform())
                .compositeAlpha(KHRSurface.VK_COMPOSITE_ALPHA_OPAQUE_BIT_KHR)
                .presentMode(presentMode)
                .clipped(true)

            val pSc = stack.mallocLong(1)
            checkVk(KHRSwapchain.vkCreateSwapchainKHR(dev, sci, null, pSc), "vkCreateSwapchainKHR")
            swapchain = pSc[0]

            val pImgCount = stack.mallocInt(1)
            checkVk(KHRSwapchain.vkGetSwapchainImagesKHR(dev, swapchain, pImgCount, null), "getSwapchainImages")
            val imgBuf = stack.mallocLong(pImgCount[0])
            checkVk(KHRSwapchain.vkGetSwapchainImagesKHR(dev, swapchain, pImgCount, imgBuf), "getSwapchainImages")
            swapchainImages = LongArray(pImgCount[0]) { imgBuf[it] }
            swapchainViews = LongArray(pImgCount[0])
            swapchainLayouts = IntArray(pImgCount[0]) { VK10.VK_IMAGE_LAYOUT_UNDEFINED }
            swapchainClearedThisFrame = BooleanArray(pImgCount[0])

            for (i in swapchainImages.indices) {
                swapchainViews[i] = createImageView(swapchainImages[i], chosenFmt, VK10.VK_IMAGE_ASPECT_COLOR_BIT, 1)
            }

            val (dImg, dMem) = createImage(
                extW, extH, 1, depthFormat,
                VK10.VK_IMAGE_USAGE_DEPTH_STENCIL_ATTACHMENT_BIT
            )
            swapchainDepthImage = dImg
            swapchainDepthMemory = dMem
            swapchainDepthView = createImageView(dImg, depthFormat, VK10.VK_IMAGE_ASPECT_DEPTH_BIT, 1)

            val rp = getOrCreateRenderPass(chosenFmt, withDepth = true, clearColor = true, isSwapchain = true)
            swapchainFramebuffers = LongArray(swapchainImages.size) { i ->
                createFramebuffer(rp, extW, extH, swapchainViews[i], swapchainDepthView)
            }
            swapchainDirty = false
        }
    }

    private fun renderPassKey(format: Int, withDepth: Boolean, clearColor: Boolean, isSwapchain: Boolean): Long =
        (format.toLong() and 0xFFFFFFFFL) or
            ((if (withDepth) 1L else 0L) shl 32) or
            ((if (clearColor) 1L else 0L) shl 33) or
            ((if (isSwapchain) 1L else 0L) shl 34)

    private fun pipelineCompatKey(format: Int, withDepth: Boolean): Long =
        (format.toLong() and 0xFFFFFFFFL) or ((if (withDepth) 1L else 0L) shl 32)

    private fun getOrCreateRenderPass(
        colorFormat: Int,
        withDepth: Boolean,
        clearColor: Boolean,
        isSwapchain: Boolean
    ): Long {
        val key = renderPassKey(colorFormat, withDepth, clearColor, isSwapchain)
        renderPassCache[key]?.let { return it }
        val dev = device!!
        MemoryStack.stackPush().use { stack ->
            val attCount = if (withDepth) 2 else 1
            val atts = VkAttachmentDescription.calloc(attCount, stack)
            val finalLayout = if (isSwapchain) {
                KHRSwapchain.VK_IMAGE_LAYOUT_PRESENT_SRC_KHR
            } else {
                VK10.VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL
            }
            val initLayout = if (clearColor) {
                VK10.VK_IMAGE_LAYOUT_UNDEFINED
            } else {
                VK10.VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL
            }
            atts[0]
                .format(colorFormat)
                .samples(VK10.VK_SAMPLE_COUNT_1_BIT)
                .loadOp(if (clearColor) VK10.VK_ATTACHMENT_LOAD_OP_CLEAR else VK10.VK_ATTACHMENT_LOAD_OP_LOAD)
                .storeOp(VK10.VK_ATTACHMENT_STORE_OP_STORE)
                .stencilLoadOp(VK10.VK_ATTACHMENT_LOAD_OP_DONT_CARE)
                .stencilStoreOp(VK10.VK_ATTACHMENT_STORE_OP_DONT_CARE)
                .initialLayout(initLayout)
                .finalLayout(finalLayout)

            val colorRef = VkAttachmentReference.calloc(1, stack)
                .attachment(0)
                .layout(VK10.VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL)

            var depthRef: VkAttachmentReference? = null
            if (withDepth) {
                atts[1]
                    .format(depthFormat)
                    .samples(VK10.VK_SAMPLE_COUNT_1_BIT)
                    .loadOp(if (clearColor) VK10.VK_ATTACHMENT_LOAD_OP_CLEAR else VK10.VK_ATTACHMENT_LOAD_OP_LOAD)
                    .storeOp(VK10.VK_ATTACHMENT_STORE_OP_DONT_CARE)
                    .stencilLoadOp(VK10.VK_ATTACHMENT_LOAD_OP_DONT_CARE)
                    .stencilStoreOp(VK10.VK_ATTACHMENT_STORE_OP_DONT_CARE)
                    .initialLayout(if (clearColor) VK10.VK_IMAGE_LAYOUT_UNDEFINED else VK10.VK_IMAGE_LAYOUT_DEPTH_STENCIL_ATTACHMENT_OPTIMAL)
                    .finalLayout(VK10.VK_IMAGE_LAYOUT_DEPTH_STENCIL_ATTACHMENT_OPTIMAL)
                depthRef = VkAttachmentReference.calloc(stack)
                    .attachment(1)
                    .layout(VK10.VK_IMAGE_LAYOUT_DEPTH_STENCIL_ATTACHMENT_OPTIMAL)
            }

            val subpass = VkSubpassDescription.calloc(1, stack)
                .pipelineBindPoint(VK10.VK_PIPELINE_BIND_POINT_GRAPHICS)
                .colorAttachmentCount(1)
                .pColorAttachments(colorRef)
                .pDepthStencilAttachment(depthRef)

            val deps = VkSubpassDependency.calloc(2, stack)
            deps[0]
                .srcSubpass(VK10.VK_SUBPASS_EXTERNAL)
                .dstSubpass(0)
                .srcStageMask(VK10.VK_PIPELINE_STAGE_FRAGMENT_SHADER_BIT or VK10.VK_PIPELINE_STAGE_COLOR_ATTACHMENT_OUTPUT_BIT or VK10.VK_PIPELINE_STAGE_TRANSFER_BIT)
                .dstStageMask(VK10.VK_PIPELINE_STAGE_COLOR_ATTACHMENT_OUTPUT_BIT)
                .srcAccessMask(VK10.VK_ACCESS_SHADER_READ_BIT or VK10.VK_ACCESS_COLOR_ATTACHMENT_WRITE_BIT or VK10.VK_ACCESS_TRANSFER_WRITE_BIT)
                .dstAccessMask(VK10.VK_ACCESS_COLOR_ATTACHMENT_READ_BIT or VK10.VK_ACCESS_COLOR_ATTACHMENT_WRITE_BIT)
                .dependencyFlags(VK10.VK_DEPENDENCY_BY_REGION_BIT)
            deps[1]
                .srcSubpass(0)
                .dstSubpass(VK10.VK_SUBPASS_EXTERNAL)
                .srcStageMask(VK10.VK_PIPELINE_STAGE_COLOR_ATTACHMENT_OUTPUT_BIT)
                .dstStageMask(VK10.VK_PIPELINE_STAGE_FRAGMENT_SHADER_BIT or VK10.VK_PIPELINE_STAGE_TRANSFER_BIT)
                .srcAccessMask(VK10.VK_ACCESS_COLOR_ATTACHMENT_WRITE_BIT)
                .dstAccessMask(VK10.VK_ACCESS_SHADER_READ_BIT or VK10.VK_ACCESS_TRANSFER_READ_BIT)
                .dependencyFlags(VK10.VK_DEPENDENCY_BY_REGION_BIT)

            val rpCi = VkRenderPassCreateInfo.calloc(stack)
                .sType(VK10.VK_STRUCTURE_TYPE_RENDER_PASS_CREATE_INFO)
                .pAttachments(atts)
                .pSubpasses(subpass)
                .pDependencies(deps)
            val pRp = stack.mallocLong(1)
            checkVk(VK10.vkCreateRenderPass(dev, rpCi, null, pRp), "vkCreateRenderPass")
            val rp = pRp[0]
            renderPassCache[key] = rp
            return rp
        }
    }

    private fun createFramebuffer(rp: Long, w: Int, h: Int, colorView: Long, depthView: Long): Long {
        val dev = device!!
        MemoryStack.stackPush().use { stack ->
            val atts = if (depthView != VK10.VK_NULL_HANDLE) {
                stack.longs(colorView, depthView)
            } else {
                stack.longs(colorView)
            }
            val ci = VkFramebufferCreateInfo.calloc(stack)
                .sType(VK10.VK_STRUCTURE_TYPE_FRAMEBUFFER_CREATE_INFO)
                .renderPass(rp)
                .pAttachments(atts)
                .width(w)
                .height(h)
                .layers(1)
            val pFb = stack.mallocLong(1)
            checkVk(VK10.vkCreateFramebuffer(dev, ci, null, pFb), "vkCreateFramebuffer")
            return pFb[0]
        }
    }

    private fun findMemoryType(typeBits: Int, requiredProps: Int): Int {
        val mp = memProps!!
        for (i in 0 until mp.memoryTypeCount()) {
            if ((typeBits and (1 shl i)) != 0 && (mp.memoryTypes(i).propertyFlags() and requiredProps) == requiredProps) {
                return i
            }
        }
        error("No suitable Vulkan memory type (bits=$typeBits, props=$requiredProps)")
    }

    private fun allocateBuffer(
        sizeBytes: Long,
        usage: Int,
        memFlags: Int,
        track: Boolean = true
    ): VkBufferAlloc {
        val dev = device!!
        val safeSize = sizeBytes.coerceAtLeast(16L)
        MemoryStack.stackPush().use { stack ->
            val bi = VkBufferCreateInfo.calloc(stack)
                .sType(VK10.VK_STRUCTURE_TYPE_BUFFER_CREATE_INFO)
                .size(safeSize)
                .usage(usage)
                .sharingMode(VK10.VK_SHARING_MODE_EXCLUSIVE)
            val pBuf = stack.mallocLong(1)
            checkVk(VK10.vkCreateBuffer(dev, bi, null, pBuf), "vkCreateBuffer")
            val buf = pBuf[0]

            val req = VkMemoryRequirements.calloc(stack)
            VK10.vkGetBufferMemoryRequirements(dev, buf, req)
            val ai = VkMemoryAllocateInfo.calloc(stack)
                .sType(VK10.VK_STRUCTURE_TYPE_MEMORY_ALLOCATE_INFO)
                .allocationSize(req.size())
                .memoryTypeIndex(findMemoryType(req.memoryTypeBits(), memFlags))
            val pMem = stack.mallocLong(1)
            checkVk(VK10.vkAllocateMemory(dev, ai, null, pMem), "vkAllocateMemory(buffer)")
            val mem = pMem[0]
            checkVk(VK10.vkBindBufferMemory(dev, buf, mem, 0L), "vkBindBufferMemory")

            var mappedPtr = 0L
            if ((memFlags and VK10.VK_MEMORY_PROPERTY_HOST_VISIBLE_BIT) != 0) {
                val pp = stack.mallocPointer(1)
                checkVk(VK10.vkMapMemory(dev, mem, 0L, safeSize, 0, pp), "vkMapMemory")
                mappedPtr = pp[0]
            }
            val alloc = VkBufferAlloc(buf, mem, safeSize, mappedPtr)
            if (track) ownedBuffers.add(alloc)
            return alloc
        }
    }

    private fun createImage(w: Int, h: Int, mipLevels: Int, format: Int, usage: Int): Pair<Long, Long> {
        val dev = device!!
        MemoryStack.stackPush().use { stack ->
            val ici = VkImageCreateInfo.calloc(stack)
                .sType(VK10.VK_STRUCTURE_TYPE_IMAGE_CREATE_INFO)
                .imageType(VK10.VK_IMAGE_TYPE_2D)
                .extent(VkExtent3D.calloc(stack).set(w, h, 1))
                .mipLevels(mipLevels)
                .arrayLayers(1)
                .format(format)
                .tiling(VK10.VK_IMAGE_TILING_OPTIMAL)
                .initialLayout(VK10.VK_IMAGE_LAYOUT_UNDEFINED)
                .usage(usage)
                .samples(VK10.VK_SAMPLE_COUNT_1_BIT)
                .sharingMode(VK10.VK_SHARING_MODE_EXCLUSIVE)
            val pImg = stack.mallocLong(1)
            checkVk(VK10.vkCreateImage(dev, ici, null, pImg), "vkCreateImage")
            val img = pImg[0]

            val req = VkMemoryRequirements.calloc(stack)
            VK10.vkGetImageMemoryRequirements(dev, img, req)
            val ai = VkMemoryAllocateInfo.calloc(stack)
                .sType(VK10.VK_STRUCTURE_TYPE_MEMORY_ALLOCATE_INFO)
                .allocationSize(req.size())
                .memoryTypeIndex(findMemoryType(req.memoryTypeBits(), VK10.VK_MEMORY_PROPERTY_DEVICE_LOCAL_BIT))
            val pMem = stack.mallocLong(1)
            checkVk(VK10.vkAllocateMemory(dev, ai, null, pMem), "vkAllocateMemory(image)")
            val mem = pMem[0]
            checkVk(VK10.vkBindImageMemory(dev, img, mem, 0L), "vkBindImageMemory")
            return img to mem
        }
    }

    private fun createImageView(image: Long, format: Int, aspectMask: Int, mipLevels: Int): Long {
        val dev = device!!
        MemoryStack.stackPush().use { stack ->
            val ci = VkImageViewCreateInfo.calloc(stack)
                .sType(VK10.VK_STRUCTURE_TYPE_IMAGE_VIEW_CREATE_INFO)
                .image(image)
                .viewType(VK10.VK_IMAGE_VIEW_TYPE_2D)
                .format(format)
                .subresourceRange { sr ->
                    sr.aspectMask(aspectMask)
                        .baseMipLevel(0)
                        .levelCount(mipLevels)
                        .baseArrayLayer(0)
                        .layerCount(1)
                }
            val pView = stack.mallocLong(1)
            checkVk(VK10.vkCreateImageView(dev, ci, null, pView), "vkCreateImageView")
            return pView[0]
        }
    }

    private fun transitionImageLayout(
        cmd: VkCommandBuffer,
        image: Long,
        oldLayout: Int,
        newLayout: Int,
        aspectMask: Int = VK10.VK_IMAGE_ASPECT_COLOR_BIT,
        baseMip: Int = 0,
        levelCount: Int = 1
    ) {
        if (oldLayout == newLayout) return
        MemoryStack.stackPush().use { stack ->
            var srcAccess = 0
            var dstAccess = 0
            var srcStage = VK10.VK_PIPELINE_STAGE_TOP_OF_PIPE_BIT
            var dstStage = VK10.VK_PIPELINE_STAGE_BOTTOM_OF_PIPE_BIT
            when (oldLayout) {
                VK10.VK_IMAGE_LAYOUT_UNDEFINED -> {
                    srcAccess = 0
                    srcStage = VK10.VK_PIPELINE_STAGE_TOP_OF_PIPE_BIT
                }
                VK10.VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL -> {
                    srcAccess = VK10.VK_ACCESS_TRANSFER_WRITE_BIT
                    srcStage = VK10.VK_PIPELINE_STAGE_TRANSFER_BIT
                }
                VK10.VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL -> {
                    srcAccess = VK10.VK_ACCESS_TRANSFER_READ_BIT
                    srcStage = VK10.VK_PIPELINE_STAGE_TRANSFER_BIT
                }
                VK10.VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL -> {
                    srcAccess = VK10.VK_ACCESS_SHADER_READ_BIT
                    srcStage = VK10.VK_PIPELINE_STAGE_FRAGMENT_SHADER_BIT
                }
                VK10.VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL -> {
                    srcAccess = VK10.VK_ACCESS_COLOR_ATTACHMENT_WRITE_BIT
                    srcStage = VK10.VK_PIPELINE_STAGE_COLOR_ATTACHMENT_OUTPUT_BIT
                }
                KHRSwapchain.VK_IMAGE_LAYOUT_PRESENT_SRC_KHR -> {
                    srcAccess = 0
                    srcStage = VK10.VK_PIPELINE_STAGE_BOTTOM_OF_PIPE_BIT
                }
            }
            when (newLayout) {
                VK10.VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL -> {
                    dstAccess = VK10.VK_ACCESS_TRANSFER_WRITE_BIT
                    dstStage = VK10.VK_PIPELINE_STAGE_TRANSFER_BIT
                }
                VK10.VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL -> {
                    dstAccess = VK10.VK_ACCESS_TRANSFER_READ_BIT
                    dstStage = VK10.VK_PIPELINE_STAGE_TRANSFER_BIT
                }
                VK10.VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL -> {
                    dstAccess = VK10.VK_ACCESS_SHADER_READ_BIT
                    dstStage = VK10.VK_PIPELINE_STAGE_FRAGMENT_SHADER_BIT
                }
                VK10.VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL -> {
                    dstAccess = VK10.VK_ACCESS_COLOR_ATTACHMENT_READ_BIT or VK10.VK_ACCESS_COLOR_ATTACHMENT_WRITE_BIT
                    dstStage = VK10.VK_PIPELINE_STAGE_COLOR_ATTACHMENT_OUTPUT_BIT
                }
                KHRSwapchain.VK_IMAGE_LAYOUT_PRESENT_SRC_KHR -> {
                    dstAccess = 0
                    dstStage = VK10.VK_PIPELINE_STAGE_BOTTOM_OF_PIPE_BIT
                }
            }

            val barrier = VkImageMemoryBarrier.calloc(1, stack)
                .sType(VK10.VK_STRUCTURE_TYPE_IMAGE_MEMORY_BARRIER)
                .oldLayout(oldLayout)
                .newLayout(newLayout)
                .srcQueueFamilyIndex(VK10.VK_QUEUE_FAMILY_IGNORED)
                .dstQueueFamilyIndex(VK10.VK_QUEUE_FAMILY_IGNORED)
                .image(image)
                .srcAccessMask(srcAccess)
                .dstAccessMask(dstAccess)
                .subresourceRange { sr ->
                    sr.aspectMask(aspectMask)
                        .baseMipLevel(baseMip)
                        .levelCount(levelCount)
                        .baseArrayLayer(0)
                        .layerCount(1)
                }
            VK10.vkCmdPipelineBarrier(cmd, srcStage, dstStage, 0, null, null, barrier)
        }
    }

    override fun createBuffer(desc: GfxBufferDesc, floatData: FloatArray?, intData: IntArray?): GfxBuffer {
        val usageBits = when (desc.kind) {
            GfxBufferKind.INDEX -> VK10.VK_BUFFER_USAGE_INDEX_BUFFER_BIT
            GfxBufferKind.UNIFORM -> VK10.VK_BUFFER_USAGE_UNIFORM_BUFFER_BIT
            else -> VK10.VK_BUFFER_USAGE_VERTEX_BUFFER_BIT
        }
        val sizeBytes = maxOf(desc.sizeBytes, (floatData?.size ?: 0) * 4, (intData?.size ?: 0) * 4, 16)
        if (desc.usage == GfxBufferUsage.DYNAMIC) {
            val b = VkBuffer(null, desc.kind, desc.usage, sizeBytes)
            if (floatData != null && floatData.isNotEmpty()) {
                val alloc = allocateBuffer(
                    sizeBytes.toLong(),
                    usageBits,
                    VK10.VK_MEMORY_PROPERTY_HOST_VISIBLE_BIT or VK10.VK_MEMORY_PROPERTY_HOST_COHERENT_BIT
                )
                MemoryUtil.memByteBuffer(alloc.mappedPtr, sizeBytes).asFloatBuffer().put(floatData)
                b.alloc = alloc
                b.activeVkBuffer = alloc.buffer
                b.activeOffset = 0L
            } else if (intData != null && intData.isNotEmpty()) {
                val alloc = allocateBuffer(
                    sizeBytes.toLong(),
                    usageBits,
                    VK10.VK_MEMORY_PROPERTY_HOST_VISIBLE_BIT or VK10.VK_MEMORY_PROPERTY_HOST_COHERENT_BIT
                )
                MemoryUtil.memByteBuffer(alloc.mappedPtr, sizeBytes).asIntBuffer().put(intData)
                b.alloc = alloc
                b.activeVkBuffer = alloc.buffer
                b.activeOffset = 0L
            }
            return b
        }
        val alloc = allocateBuffer(
            sizeBytes.toLong(),
            usageBits,
            VK10.VK_MEMORY_PROPERTY_HOST_VISIBLE_BIT or VK10.VK_MEMORY_PROPERTY_HOST_COHERENT_BIT
        )
        if (floatData != null && floatData.isNotEmpty()) {
            MemoryUtil.memByteBuffer(alloc.mappedPtr, sizeBytes).asFloatBuffer().put(floatData)
        } else if (intData != null && intData.isNotEmpty()) {
            MemoryUtil.memByteBuffer(alloc.mappedPtr, sizeBytes).asIntBuffer().put(intData)
        }
        return VkBuffer(alloc, desc.kind, desc.usage, sizeBytes)
    }

    private fun alignUp(value: Long, alignment: Long): Long =
        (value + alignment - 1L) and (alignment - 1L).inv()

    private fun allocArenaSlice(neededBytes: Long, alignment: Long): Pair<Long, Long> {
        val slot = frames[frameIndex]
        val arena = slot.arena
        val alignedOff = alignUp(arena.offset, alignment)
        if (alignedOff + neededBytes > arena.alloc.sizeBytes) {
            slot.retiredArenas.add(arena.alloc)
            val newSize = max(arena.alloc.sizeBytes * 2L, alignUp(neededBytes, 1024L * 1024L))
            arena.alloc = allocateBuffer(
                newSize,
                VK10.VK_BUFFER_USAGE_VERTEX_BUFFER_BIT or
                    VK10.VK_BUFFER_USAGE_INDEX_BUFFER_BIT or
                    VK10.VK_BUFFER_USAGE_UNIFORM_BUFFER_BIT,
                VK10.VK_MEMORY_PROPERTY_HOST_VISIBLE_BIT or VK10.VK_MEMORY_PROPERTY_HOST_COHERENT_BIT,
                track = false
            )
            arena.offset = neededBytes
            return arena.alloc.buffer to 0L
        }
        arena.offset = alignedOff + neededBytes
        return arena.alloc.buffer to alignedOff
    }

    override fun updateBuffer(buffer: GfxBuffer, floatData: FloatArray, count: Int) {
        if (count <= 0) return
        val b = buffer as VkBuffer
        val bytes = count * 4
        if (b.usage == GfxBufferUsage.DYNAMIC && inFrame) {
            val (vkBuf, off) = allocArenaSlice(bytes.toLong(), 16L)
            val mapped = frames[frameIndex].arena.alloc.mappedPtr + off
            MemoryUtil.memByteBuffer(mapped, bytes).asFloatBuffer().put(floatData, 0, count)
            b.activeVkBuffer = vkBuf
            b.activeOffset = off
            if (bytes > b.sizeBytes) b.sizeBytes = bytes
        } else {
            var alloc = b.alloc
            if (alloc == null || alloc.sizeBytes < bytes) {
                alloc = allocateBuffer(
                    bytes.toLong(),
                    if (b.kind == GfxBufferKind.INDEX) VK10.VK_BUFFER_USAGE_INDEX_BUFFER_BIT else VK10.VK_BUFFER_USAGE_VERTEX_BUFFER_BIT,
                    VK10.VK_MEMORY_PROPERTY_HOST_VISIBLE_BIT or VK10.VK_MEMORY_PROPERTY_HOST_COHERENT_BIT
                )
                b.alloc = alloc
            }
            MemoryUtil.memByteBuffer(alloc.mappedPtr, bytes).asFloatBuffer().put(floatData, 0, count)
            b.activeVkBuffer = alloc.buffer
            b.activeOffset = 0L
            b.sizeBytes = max(b.sizeBytes, bytes)
        }
    }

    override fun updateIndexBuffer(buffer: GfxBuffer, intData: IntArray, count: Int) {
        if (count <= 0) return
        val b = buffer as VkBuffer
        val bytes = count * 4
        if (b.usage == GfxBufferUsage.DYNAMIC && inFrame) {
            val (vkBuf, off) = allocArenaSlice(bytes.toLong(), 16L)
            val mapped = frames[frameIndex].arena.alloc.mappedPtr + off
            MemoryUtil.memByteBuffer(mapped, bytes).asIntBuffer().put(intData, 0, count)
            b.activeVkBuffer = vkBuf
            b.activeOffset = off
            if (bytes > b.sizeBytes) b.sizeBytes = bytes
        } else {
            var alloc = b.alloc
            if (alloc == null || alloc.sizeBytes < bytes) {
                alloc = allocateBuffer(
                    bytes.toLong(),
                    VK10.VK_BUFFER_USAGE_INDEX_BUFFER_BIT,
                    VK10.VK_MEMORY_PROPERTY_HOST_VISIBLE_BIT or VK10.VK_MEMORY_PROPERTY_HOST_COHERENT_BIT
                )
                b.alloc = alloc
            }
            MemoryUtil.memByteBuffer(alloc.mappedPtr, bytes).asIntBuffer().put(intData, 0, count)
            b.activeVkBuffer = alloc.buffer
            b.activeOffset = 0L
            b.sizeBytes = max(b.sizeBytes, bytes)
        }
    }

    override fun createTexture(desc: GfxTextureDesc, rgbaPixels: ByteArray): GfxTexture {
        val w = desc.width.coerceAtLeast(1)
        val h = desc.height.coerceAtLeast(1)
        ensureUploadStaging(rgbaPixels.size.toLong())
        val dst = MemoryUtil.memByteBuffer(uploadStagingMapped, rgbaPixels.size)
        dst.clear()
        dst.put(rgbaPixels)
        return uploadFromStaging(desc, w, h, rgbaPixels.size.toLong())
    }

    override fun createTextureDirect(desc: GfxTextureDesc, rgbaBuffer: ByteBuffer): GfxTexture {
        val w = desc.width.coerceAtLeast(1)
        val h = desc.height.coerceAtLeast(1)
        val byteLen = rgbaBuffer.remaining().coerceAtLeast(4)
        ensureUploadStaging(byteLen.toLong())
        val dst = MemoryUtil.memByteBuffer(uploadStagingMapped, byteLen)
        dst.clear()
        if (rgbaBuffer.isDirect) {
            MemoryUtil.memCopy(MemoryUtil.memAddress(rgbaBuffer), uploadStagingMapped, byteLen.toLong())
        } else {
            dst.put(rgbaBuffer.duplicate())
        }
        return uploadFromStaging(desc, w, h, byteLen.toLong())
    }

    private fun uploadFromStaging(desc: GfxTextureDesc, reqW: Int, reqH: Int, byteLen: Long): GfxTexture {
        val dev = device!!
        val format = if (desc.format == GfxTextureFormat.RGBA8_SRGB) {
            VK10.VK_FORMAT_R8G8B8A8_SRGB
        } else {
            VK10.VK_FORMAT_R8G8B8A8_UNORM
        }
        val samplerKey = (if (desc.linearFilter) 2 else 0) + (if (desc.clampToEdge) 1 else 0)
        val sampler = samplers[samplerKey]!!

        return try {
            val mipLevels = if (desc.generateMipmaps) {
                (floor(ln(max(reqW, reqH).toDouble()) / ln(2.0)).toInt() + 1).coerceAtLeast(1)
            } else 1
            val usage = VK10.VK_IMAGE_USAGE_TRANSFER_DST_BIT or VK10.VK_IMAGE_USAGE_SAMPLED_BIT or
                (if (mipLevels > 1) VK10.VK_IMAGE_USAGE_TRANSFER_SRC_BIT else 0)
            val (img, mem) = createImage(reqW, reqH, mipLevels, format, usage)
            val view = createImageView(img, format, VK10.VK_IMAGE_ASPECT_COLOR_BIT, mipLevels)

            MemoryStack.stackPush().use { stack ->
                VK10.vkResetCommandBuffer(uploadCmdBuf!!, 0)
                val bi = VkCommandBufferBeginInfo.calloc(stack)
                    .sType(VK10.VK_STRUCTURE_TYPE_COMMAND_BUFFER_BEGIN_INFO)
                    .flags(VK10.VK_COMMAND_BUFFER_USAGE_ONE_TIME_SUBMIT_BIT)
                checkVk(VK10.vkBeginCommandBuffer(uploadCmdBuf!!, bi), "vkBeginCommandBuffer(upload)")

                transitionImageLayout(
                    uploadCmdBuf!!, img,
                    VK10.VK_IMAGE_LAYOUT_UNDEFINED,
                    VK10.VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL,
                    baseMip = 0, levelCount = mipLevels
                )

                val region = VkBufferImageCopy.calloc(1, stack)
                    .bufferOffset(0L)
                    .bufferRowLength(0)
                    .bufferImageHeight(0)
                region.imageSubresource()
                    .aspectMask(VK10.VK_IMAGE_ASPECT_COLOR_BIT)
                    .mipLevel(0)
                    .baseArrayLayer(0)
                    .layerCount(1)
                region.imageExtent().set(reqW, reqH, 1)
                VK10.vkCmdCopyBufferToImage(
                    uploadCmdBuf!!,
                    uploadStagingBuffer,
                    img,
                    VK10.VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL,
                    region
                )

                if (mipLevels > 1) {
                    var mipW = reqW
                    var mipH = reqH
                    for (level in 1 until mipLevels) {
                        transitionImageLayout(
                            uploadCmdBuf!!, img,
                            VK10.VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL,
                            VK10.VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL,
                            baseMip = level - 1, levelCount = 1
                        )
                        val nextW = (mipW / 2).coerceAtLeast(1)
                        val nextH = (mipH / 2).coerceAtLeast(1)
                        val blit = VkImageBlit.calloc(1, stack)
                        blit.srcOffsets(0).set(0, 0, 0)
                        blit.srcOffsets(1).set(mipW, mipH, 1)
                        blit.srcSubresource()
                            .aspectMask(VK10.VK_IMAGE_ASPECT_COLOR_BIT)
                            .mipLevel(level - 1)
                            .baseArrayLayer(0)
                            .layerCount(1)
                        blit.dstOffsets(0).set(0, 0, 0)
                        blit.dstOffsets(1).set(nextW, nextH, 1)
                        blit.dstSubresource()
                            .aspectMask(VK10.VK_IMAGE_ASPECT_COLOR_BIT)
                            .mipLevel(level)
                            .baseArrayLayer(0)
                            .layerCount(1)
                        VK10.vkCmdBlitImage(
                            uploadCmdBuf!!,
                            img, VK10.VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL,
                            img, VK10.VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL,
                            blit, VK10.VK_FILTER_LINEAR
                        )
                        transitionImageLayout(
                            uploadCmdBuf!!, img,
                            VK10.VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL,
                            VK10.VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL,
                            baseMip = level - 1, levelCount = 1
                        )
                        mipW = nextW
                        mipH = nextH
                    }
                    transitionImageLayout(
                        uploadCmdBuf!!, img,
                        VK10.VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL,
                        VK10.VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL,
                        baseMip = mipLevels - 1, levelCount = 1
                    )
                } else {
                    transitionImageLayout(
                        uploadCmdBuf!!, img,
                        VK10.VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL,
                        VK10.VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL,
                        baseMip = 0, levelCount = 1
                    )
                }

                checkVk(VK10.vkEndCommandBuffer(uploadCmdBuf!!), "vkEndCommandBuffer(upload)")
                VK10.vkResetFences(dev, uploadFence)
                val si = VkSubmitInfo.calloc(stack)
                    .sType(VK10.VK_STRUCTURE_TYPE_SUBMIT_INFO)
                    .pCommandBuffers(stack.pointers(uploadCmdBuf!!.address()))
                checkVk(VK10.vkQueueSubmit(graphicsQueue!!, si, uploadFence), "vkQueueSubmit(upload)")
                checkVk(VK10.vkWaitForFences(dev, uploadFence, true, Long.MAX_VALUE), "vkWaitForFences(upload)")
            }

            VkTexture(img, mem, view, sampler, format, reqW, reqH, desc.logicalWidth, desc.logicalHeight).also {
                ownedTextures.add(it)
            }
        } catch (t: Throwable) {
            DebugLog.log("Vulkan texture upload failed (${reqW}x${reqH}): ${t.message}; using 1x1 placeholder")
            fallbackWhiteTex ?: error("Vulkan fallback white texture unavailable: ${t.message}")
        }
    }

    private fun compileGlslToSpirv(source: String, stage: Int, filename: String): ByteBuffer {
        val result = Shaderc.shaderc_compile_into_spv(shadercCompiler, source, stage, filename, "main", 0L)
        if (result == 0L) error("Shaderc returned null for $filename")
        try {
            val status = Shaderc.shaderc_result_get_compilation_status(result)
            if (status != Shaderc.shaderc_compilation_status_success) {
                val errMsg = Shaderc.shaderc_result_get_error_message(result) ?: "Unknown shader compile error"
                error("Vulkan shader compile failed ($filename): $errMsg")
            }
            val bytes = Shaderc.shaderc_result_get_bytes(result) ?: error("Empty SPIR-V for $filename")
            val copy = MemoryUtil.memAlloc(bytes.remaining())
            copy.put(bytes)
            copy.flip()
            return copy
        } finally {
            Shaderc.shaderc_result_release(result)
        }
    }

    private fun createShaderModuleFromGlsl(source: String, stage: Int, filename: String): Long {
        val spirv = compileGlslToSpirv(source, stage, filename)
        try {
            MemoryStack.stackPush().use { stack ->
                val ci = VkShaderModuleCreateInfo.calloc(stack)
                    .sType(VK10.VK_STRUCTURE_TYPE_SHADER_MODULE_CREATE_INFO)
                    .pCode(spirv)
                val pMod = stack.mallocLong(1)
                checkVk(VK10.vkCreateShaderModule(device!!, ci, null, pMod), "vkCreateShaderModule($filename)")
                return pMod[0].also { ownedShaderModules.add(it) }
            }
        } finally {
            MemoryUtil.memFree(spirv)
        }
    }

    override fun createPipeline(desc: GfxPipelineDesc): GfxPipeline {
        val (vsSrc, fsSrc) = VulkanShaders.shaderSources(desc.key)
        val vsMod = createShaderModuleFromGlsl(vsSrc, Shaderc.shaderc_vertex_shader, "${desc.key}.vert")
        val fsMod = createShaderModuleFromGlsl(fsSrc, Shaderc.shaderc_fragment_shader, "${desc.key}.frag")
        return VkPipelineHandle(vsMod, fsMod, desc, HlslUniformLayouts.layoutFor(desc.key))
    }

    override fun createFilterPipeline(filterName: String, desc: GfxPipelineDesc): GfxPipeline {
        if (sharedFullscreenVs == VK10.VK_NULL_HANDLE) {
            sharedFullscreenVs = createShaderModuleFromGlsl(
                VulkanShaders.filterVertexSource(),
                Shaderc.shaderc_vertex_shader,
                "FILTER.vert"
            )
        }
        val key = GlFilterShaders.resolveKey(filterName)
        val fsMod = filterFsCache.getOrPut(key) {
            createShaderModuleFromGlsl(
                VulkanFilterShaders.fragmentSource(key),
                Shaderc.shaderc_fragment_shader,
                "FILTER_$key.frag"
            )
        }
        return VkPipelineHandle(sharedFullscreenVs, fsMod, desc, HlslUniformLayouts.FILTER)
    }

    private fun getOrCreateVkPipeline(handle: VkPipelineHandle, colorFormat: Int, withDepth: Boolean, isSwapchain: Boolean): Long {
        val compatKey = pipelineCompatKey(colorFormat, withDepth)
        handle.variants[compatKey]?.let { return it }
        val dev = device!!
        val rp = getOrCreateRenderPass(colorFormat, withDepth, clearColor = true, isSwapchain = isSwapchain)
        val desc = handle.desc

        MemoryStack.stackPush().use { stack ->
            val stages = VkPipelineShaderStageCreateInfo.calloc(2, stack)
            stages[0]
                .sType(VK10.VK_STRUCTURE_TYPE_PIPELINE_SHADER_STAGE_CREATE_INFO)
                .stage(VK10.VK_SHADER_STAGE_VERTEX_BIT)
                .module(handle.vsModule)
                .pName(stack.UTF8("main"))
            stages[1]
                .sType(VK10.VK_STRUCTURE_TYPE_PIPELINE_SHADER_STAGE_CREATE_INFO)
                .stage(VK10.VK_SHADER_STAGE_FRAGMENT_BIT)
                .module(handle.fsModule)
                .pName(stack.UTF8("main"))

            val hasInst = desc.instanceLayout != null
            val bindings = VkVertexInputBindingDescription.calloc(if (hasInst) 2 else 1, stack)
            bindings[0].binding(0).stride(desc.vertexLayout.strideBytes).inputRate(VK10.VK_VERTEX_INPUT_RATE_VERTEX)
            if (hasInst) {
                bindings[1].binding(1).stride(desc.instanceLayout!!.strideBytes).inputRate(VK10.VK_VERTEX_INPUT_RATE_INSTANCE)
            }

            val totalAttrs = desc.vertexLayout.attributes.size + (desc.instanceLayout?.attributes?.size ?: 0)
            val attrs = VkVertexInputAttributeDescription.calloc(totalAttrs, stack)
            var idx = 0
            for (a in desc.vertexLayout.attributes) {
                attrs[idx++]
                    .location(a.location)
                    .binding(0)
                    .format(vkFormatForComponents(a.components))
                    .offset(a.offsetBytes)
            }
            desc.instanceLayout?.attributes?.forEach { a ->
                attrs[idx++]
                    .location(a.location)
                    .binding(1)
                    .format(vkFormatForComponents(a.components))
                    .offset(a.offsetBytes)
            }

            val vi = VkPipelineVertexInputStateCreateInfo.calloc(stack)
                .sType(VK10.VK_STRUCTURE_TYPE_PIPELINE_VERTEX_INPUT_STATE_CREATE_INFO)
                .pVertexBindingDescriptions(bindings)
                .pVertexAttributeDescriptions(attrs)

            val ia = VkPipelineInputAssemblyStateCreateInfo.calloc(stack)
                .sType(VK10.VK_STRUCTURE_TYPE_PIPELINE_INPUT_ASSEMBLY_STATE_CREATE_INFO)
                .topology(VK10.VK_PRIMITIVE_TOPOLOGY_TRIANGLE_LIST)

            val vp = VkPipelineViewportStateCreateInfo.calloc(stack)
                .sType(VK10.VK_STRUCTURE_TYPE_PIPELINE_VIEWPORT_STATE_CREATE_INFO)
                .viewportCount(1)
                .scissorCount(1)

            val cullMode = when (desc.cull) {
                GfxCullMode.NONE -> VK10.VK_CULL_MODE_NONE
                GfxCullMode.BACK -> VK10.VK_CULL_MODE_BACK_BIT
                GfxCullMode.FRONT -> VK10.VK_CULL_MODE_FRONT_BIT
            }
            val rs = VkPipelineRasterizationStateCreateInfo.calloc(stack)
                .sType(VK10.VK_STRUCTURE_TYPE_PIPELINE_RASTERIZATION_STATE_CREATE_INFO)
                .polygonMode(VK10.VK_POLYGON_MODE_FILL)
                .lineWidth(1.0f)
                .cullMode(cullMode)
                .frontFace(VK10.VK_FRONT_FACE_CLOCKWISE)

            val ms = VkPipelineMultisampleStateCreateInfo.calloc(stack)
                .sType(VK10.VK_STRUCTURE_TYPE_PIPELINE_MULTISAMPLE_STATE_CREATE_INFO)
                .rasterizationSamples(VK10.VK_SAMPLE_COUNT_1_BIT)

            val ds = VkPipelineDepthStencilStateCreateInfo.calloc(stack)
                .sType(VK10.VK_STRUCTURE_TYPE_PIPELINE_DEPTH_STENCIL_STATE_CREATE_INFO)
                .depthTestEnable(desc.depthTest && withDepth)
                .depthWriteEnable(desc.depthWrite && withDepth)
                .depthCompareOp(VK10.VK_COMPARE_OP_LESS_OR_EQUAL)

            val blendAtt = VkPipelineColorBlendAttachmentState.calloc(1, stack)
                .colorWriteMask(
                    VK10.VK_COLOR_COMPONENT_R_BIT or VK10.VK_COLOR_COMPONENT_G_BIT or
                        VK10.VK_COLOR_COMPONENT_B_BIT or VK10.VK_COLOR_COMPONENT_A_BIT
                )
            configureBlend(blendAtt[0], desc.blend)

            val cb = VkPipelineColorBlendStateCreateInfo.calloc(stack)
                .sType(VK10.VK_STRUCTURE_TYPE_PIPELINE_COLOR_BLEND_STATE_CREATE_INFO)
                .pAttachments(blendAtt)

            val dyn = VkPipelineDynamicStateCreateInfo.calloc(stack)
                .sType(VK10.VK_STRUCTURE_TYPE_PIPELINE_DYNAMIC_STATE_CREATE_INFO)
                .pDynamicStates(stack.ints(VK10.VK_DYNAMIC_STATE_VIEWPORT, VK10.VK_DYNAMIC_STATE_SCISSOR))

            val gpci = VkGraphicsPipelineCreateInfo.calloc(1, stack)
                .sType(VK10.VK_STRUCTURE_TYPE_GRAPHICS_PIPELINE_CREATE_INFO)
                .pStages(stages)
                .pVertexInputState(vi)
                .pInputAssemblyState(ia)
                .pViewportState(vp)
                .pRasterizationState(rs)
                .pMultisampleState(ms)
                .pDepthStencilState(ds)
                .pColorBlendState(cb)
                .pDynamicState(dyn)
                .layout(pipelineLayout)
                .renderPass(rp)
                .subpass(0)

            val pPipe = stack.mallocLong(1)
            checkVk(VK10.vkCreateGraphicsPipelines(dev, VK10.VK_NULL_HANDLE, gpci, null, pPipe), "vkCreateGraphicsPipelines(${desc.key})")
            val pipe = pPipe[0]
            ownedPipelines.add(pipe)
            handle.variants[compatKey] = pipe
            return pipe
        }
    }

    private fun configureBlend(att: VkPipelineColorBlendAttachmentState, mode: GfxBlendMode) {
        when (mode) {
            GfxBlendMode.OPAQUE -> att.blendEnable(false)
            GfxBlendMode.ALPHA -> att
                .blendEnable(true)
                .srcColorBlendFactor(VK10.VK_BLEND_FACTOR_SRC_ALPHA)
                .dstColorBlendFactor(VK10.VK_BLEND_FACTOR_ONE_MINUS_SRC_ALPHA)
                .colorBlendOp(VK10.VK_BLEND_OP_ADD)
                .srcAlphaBlendFactor(VK10.VK_BLEND_FACTOR_ONE)
                .dstAlphaBlendFactor(VK10.VK_BLEND_FACTOR_ONE_MINUS_SRC_ALPHA)
                .alphaBlendOp(VK10.VK_BLEND_OP_ADD)
            GfxBlendMode.PREMULTIPLIED -> att
                .blendEnable(true)
                .srcColorBlendFactor(VK10.VK_BLEND_FACTOR_ONE)
                .dstColorBlendFactor(VK10.VK_BLEND_FACTOR_ONE_MINUS_SRC_ALPHA)
                .colorBlendOp(VK10.VK_BLEND_OP_ADD)
                .srcAlphaBlendFactor(VK10.VK_BLEND_FACTOR_ONE)
                .dstAlphaBlendFactor(VK10.VK_BLEND_FACTOR_ONE_MINUS_SRC_ALPHA)
                .alphaBlendOp(VK10.VK_BLEND_OP_ADD)
            GfxBlendMode.ADDITIVE -> att
                .blendEnable(true)
                .srcColorBlendFactor(VK10.VK_BLEND_FACTOR_SRC_ALPHA)
                .dstColorBlendFactor(VK10.VK_BLEND_FACTOR_ONE)
                .colorBlendOp(VK10.VK_BLEND_OP_ADD)
                .srcAlphaBlendFactor(VK10.VK_BLEND_FACTOR_SRC_ALPHA)
                .dstAlphaBlendFactor(VK10.VK_BLEND_FACTOR_ONE)
                .alphaBlendOp(VK10.VK_BLEND_OP_ADD)
            GfxBlendMode.SCREEN -> att
                .blendEnable(true)
                .srcColorBlendFactor(VK10.VK_BLEND_FACTOR_ONE_MINUS_DST_COLOR)
                .dstColorBlendFactor(VK10.VK_BLEND_FACTOR_ONE)
                .colorBlendOp(VK10.VK_BLEND_OP_ADD)
                .srcAlphaBlendFactor(VK10.VK_BLEND_FACTOR_ONE)
                .dstAlphaBlendFactor(VK10.VK_BLEND_FACTOR_ONE)
                .alphaBlendOp(VK10.VK_BLEND_OP_ADD)
            GfxBlendMode.MULTIPLY -> att
                .blendEnable(true)
                .srcColorBlendFactor(VK10.VK_BLEND_FACTOR_DST_COLOR)
                .dstColorBlendFactor(VK10.VK_BLEND_FACTOR_ZERO)
                .colorBlendOp(VK10.VK_BLEND_OP_ADD)
                .srcAlphaBlendFactor(VK10.VK_BLEND_FACTOR_DST_ALPHA)
                .dstAlphaBlendFactor(VK10.VK_BLEND_FACTOR_ZERO)
                .alphaBlendOp(VK10.VK_BLEND_OP_ADD)
        }
    }

    private fun vkFormatForComponents(components: Int): Int = when (components) {
        1 -> VK10.VK_FORMAT_R32_SFLOAT
        2 -> VK10.VK_FORMAT_R32G32_SFLOAT
        3 -> VK10.VK_FORMAT_R32G32B32_SFLOAT
        else -> VK10.VK_FORMAT_R32G32B32A32_SFLOAT
    }

    override fun createRenderTarget(
        width: Int,
        height: Int,
        withDepth: Boolean,
        linearFilter: Boolean
    ): GfxRenderTarget {
        val w = width.coerceAtLeast(1)
        val h = height.coerceAtLeast(1)
        val format = VK10.VK_FORMAT_R8G8B8A8_UNORM
        val (img, mem) = createImage(
            w, h, 1, format,
            VK10.VK_IMAGE_USAGE_COLOR_ATTACHMENT_BIT or
                VK10.VK_IMAGE_USAGE_SAMPLED_BIT or
                VK10.VK_IMAGE_USAGE_TRANSFER_SRC_BIT or
                VK10.VK_IMAGE_USAGE_TRANSFER_DST_BIT
        )
        val view = createImageView(img, format, VK10.VK_IMAGE_ASPECT_COLOR_BIT, 1)
        val samplerKey = (if (linearFilter) 2 else 0) + 1
        val colorTex = VkTexture(
            img, mem, view, samplers[samplerKey]!!, format, w, h,
            layout = VK10.VK_IMAGE_LAYOUT_UNDEFINED,
            isRenderTargetColor = true
        )
        var dImg = VK10.VK_NULL_HANDLE
        var dMem = VK10.VK_NULL_HANDLE
        var dView = VK10.VK_NULL_HANDLE
        if (withDepth) {
            val pair = createImage(w, h, 1, depthFormat, VK10.VK_IMAGE_USAGE_DEPTH_STENCIL_ATTACHMENT_BIT)
            dImg = pair.first
            dMem = pair.second
            dView = createImageView(dImg, depthFormat, VK10.VK_IMAGE_ASPECT_DEPTH_BIT, 1)
        }
        val rp = getOrCreateRenderPass(format, withDepth, clearColor = true, isSwapchain = false)
        val fb = createFramebuffer(rp, w, h, view, dView)
        return VkRenderTarget(colorTex, dImg, dMem, dView, fb, withDepth, linearFilter, w, h).also {
            ownedRenderTargets.add(it)
        }
    }

    override fun resizeRenderTarget(target: GfxRenderTarget, width: Int, height: Int): GfxRenderTarget {
        val rt = target as VkRenderTarget
        val w = width.coerceAtLeast(1)
        val h = height.coerceAtLeast(1)
        if (rt.width == w && rt.height == h) return rt
        VK10.vkDeviceWaitIdle(device!!)
        destroyRenderTargetResources(rt)

        val format = VK10.VK_FORMAT_R8G8B8A8_UNORM
        val (img, mem) = createImage(
            w, h, 1, format,
            VK10.VK_IMAGE_USAGE_COLOR_ATTACHMENT_BIT or
                VK10.VK_IMAGE_USAGE_SAMPLED_BIT or
                VK10.VK_IMAGE_USAGE_TRANSFER_SRC_BIT or
                VK10.VK_IMAGE_USAGE_TRANSFER_DST_BIT
        )
        val view = createImageView(img, format, VK10.VK_IMAGE_ASPECT_COLOR_BIT, 1)
        val samplerKey = (if (rt.linearFilter) 2 else 0) + 1
        rt.colorTex = VkTexture(
            img, mem, view, samplers[samplerKey]!!, format, w, h,
            layout = VK10.VK_IMAGE_LAYOUT_UNDEFINED,
            isRenderTargetColor = true
        )
        if (rt.withDepth) {
            val pair = createImage(w, h, 1, depthFormat, VK10.VK_IMAGE_USAGE_DEPTH_STENCIL_ATTACHMENT_BIT)
            rt.depthImage = pair.first
            rt.depthMemory = pair.second
            rt.depthView = createImageView(pair.first, depthFormat, VK10.VK_IMAGE_ASPECT_DEPTH_BIT, 1)
        }
        val rp = getOrCreateRenderPass(format, rt.withDepth, clearColor = true, isSwapchain = false)
        rt.framebuffer = createFramebuffer(rp, w, h, view, rt.depthView)
        rt.width = w
        rt.height = h
        return rt
    }

    private fun destroyRenderTargetResources(rt: VkRenderTarget) {
        val dev = device ?: return
        for (u in 0 until MAX_TEXTURE_UNITS) {
            if (boundTextures[u] === rt.colorTex) {
                boundTextures[u] = null
            }
        }
        if (rt.framebuffer != VK10.VK_NULL_HANDLE) VK10.vkDestroyFramebuffer(dev, rt.framebuffer, null)
        if (rt.colorTex.view != VK10.VK_NULL_HANDLE) VK10.vkDestroyImageView(dev, rt.colorTex.view, null)
        if (rt.colorTex.image != VK10.VK_NULL_HANDLE) VK10.vkDestroyImage(dev, rt.colorTex.image, null)
        if (rt.colorTex.memory != VK10.VK_NULL_HANDLE) VK10.vkFreeMemory(dev, rt.colorTex.memory, null)
        if (rt.depthView != VK10.VK_NULL_HANDLE) VK10.vkDestroyImageView(dev, rt.depthView, null)
        if (rt.depthImage != VK10.VK_NULL_HANDLE) VK10.vkDestroyImage(dev, rt.depthImage, null)
        if (rt.depthMemory != VK10.VK_NULL_HANDLE) VK10.vkFreeMemory(dev, rt.depthMemory, null)
        rt.colorTex.view = VK10.VK_NULL_HANDLE
        rt.colorTex.image = VK10.VK_NULL_HANDLE
        rt.colorTex.memory = VK10.VK_NULL_HANDLE
        rt.framebuffer = VK10.VK_NULL_HANDLE
        rt.depthView = VK10.VK_NULL_HANDLE
        rt.depthImage = VK10.VK_NULL_HANDLE
        rt.depthMemory = VK10.VK_NULL_HANDLE
    }

    override fun beginFrame(viewport: GfxViewport, clear: GfxClearColor) {
        if (!initialized) return
        val dev = device!!
        viewportWidth = viewport.width.coerceAtLeast(1)
        viewportHeight = viewport.height.coerceAtLeast(1)

        if (!headless && (swapchainDirty || viewportWidth != swapchainWidth || viewportHeight != swapchainHeight || vsync != swapchainVsync)) {
            VK10.vkDeviceWaitIdle(dev)
            createSwapchain(viewportWidth, viewportHeight, vsync)
        }

        val slot = frames[frameIndex]
        checkVk(VK10.vkWaitForFences(dev, slot.inFlightFence, true, Long.MAX_VALUE), "vkWaitForFences(frame)")
        // Free arenas retired in the previous use of this frame slot
        for (old in slot.retiredArenas) {
            if (old.mappedPtr != 0L) VK10.vkUnmapMemory(dev, old.memory)
            VK10.vkDestroyBuffer(dev, old.buffer, null)
            VK10.vkFreeMemory(dev, old.memory, null)
        }
        slot.retiredArenas.clear()
        slot.arena.offset = 0L

        for (pool in slot.descriptorPools) {
            checkVk(VK10.vkResetDescriptorPool(dev, pool, 0), "vkResetDescriptorPool")
        }
        slot.activePoolIndex = 0

        frameAcquired = false
        if (!headless) {
            MemoryStack.stackPush().use { stack ->
                val pIdx = stack.mallocInt(1)
                val res = KHRSwapchain.vkAcquireNextImageKHR(
                    dev, swapchain, Long.MAX_VALUE, slot.imageAvailableSem, VK10.VK_NULL_HANDLE, pIdx
                )
                if (res == KHRSwapchain.VK_ERROR_OUT_OF_DATE_KHR) {
                    swapchainDirty = true
                    inFrame = false
                    return
                }
                if (res == KHRSwapchain.VK_SUBOPTIMAL_KHR) {
                    swapchainDirty = true
                } else {
                    checkVk(res, "vkAcquireNextImageKHR")
                }
                currentImageIndex = pIdx[0]
                swapchainClearedThisFrame[currentImageIndex] = false
                frameAcquired = true
            }
        }

        checkVk(VK10.vkResetFences(dev, slot.inFlightFence), "vkResetFences(frame)")
        checkVk(VK10.vkResetCommandBuffer(slot.cmdBuf, 0), "vkResetCommandBuffer")
        MemoryStack.stackPush().use { stack ->
            val bi = VkCommandBufferBeginInfo.calloc(stack)
                .sType(VK10.VK_STRUCTURE_TYPE_COMMAND_BUFFER_BEGIN_INFO)
                .flags(VK10.VK_COMMAND_BUFFER_USAGE_ONE_TIME_SUBMIT_BIT)
            checkVk(VK10.vkBeginCommandBuffer(slot.cmdBuf, bi), "vkBeginCommandBuffer")
        }

        boundTextures.fill(null)
        inFrame = true
        activeRenderPassOpen = false
        activeRenderPassTarget = null
        pendingTarget = null
        pendingViewport = viewport
        pendingClear = clear
        hasPendingTargetChange = true
        drawCalls = 0
        triangles = 0
        instances = 0
    }

    private fun closeActiveRenderPass() {
        if (!inFrame) return
        if (activeRenderPassOpen) {
            VK10.vkCmdEndRenderPass(frames[frameIndex].cmdBuf)
            val prev = activeRenderPassTarget
            if (prev != null) {
                prev.colorTex.layout = VK10.VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL
            } else if (!headless && frameAcquired) {
                swapchainLayouts[currentImageIndex] = KHRSwapchain.VK_IMAGE_LAYOUT_PRESENT_SRC_KHR
            }
            activeRenderPassOpen = false
            activeRenderPassTarget = null
        } else if (pendingClear != null && hasPendingTargetChange) {
            // Execute a clear-only pass so no clear request is lost before switching targets.
            openRenderPassForPending()
            if (activeRenderPassOpen) {
                closeActiveRenderPass()
            }
        }
    }

    private fun openRenderPassForPending() {
        if (!inFrame) return
        val target = pendingTarget
        if (target == null && headless) {
            hasPendingTargetChange = false
            pendingClear = null
            return
        }
        if (target == null && !frameAcquired) {
            hasPendingTargetChange = false
            pendingClear = null
            return
        }

        val cmd = frames[frameIndex].cmdBuf
        val shouldClear = pendingClear != null
        val clearCol = pendingClear ?: GfxClearColor(0f, 0f, 0f, 1f)
        val colorFormat = target?.colorTex?.format ?: swapchainFormat
        val withDepth = target?.withDepth ?: true
        val isSwapchain = target == null
        val fb = target?.framebuffer ?: swapchainFramebuffers[currentImageIndex]
        val rpW = target?.width ?: swapchainWidth
        val rpH = target?.height ?: swapchainHeight

        val loadClear = shouldClear || (isSwapchain && !swapchainClearedThisFrame[currentImageIndex])
        if (!loadClear) {
            if (target != null) {
                transitionImageLayout(cmd, target.colorTex.image, target.colorTex.layout, VK10.VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL)
                target.colorTex.layout = VK10.VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL
            } else {
                transitionImageLayout(
                    cmd, swapchainImages[currentImageIndex],
                    swapchainLayouts[currentImageIndex],
                    VK10.VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL
                )
                swapchainLayouts[currentImageIndex] = VK10.VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL
            }
        }

        val rp = getOrCreateRenderPass(colorFormat, withDepth, loadClear, isSwapchain)
        MemoryStack.stackPush().use { stack ->
            val clearVals = VkClearValue.calloc(if (withDepth) 2 else 1, stack)
            clearVals[0].color().float32(0, clearCol.r).float32(1, clearCol.g).float32(2, clearCol.b).float32(3, clearCol.a)
            if (withDepth) {
                clearVals[1].depthStencil().depth(1.0f).stencil(0)
            }
            val rpi = VkRenderPassBeginInfo.calloc(stack)
                .sType(VK10.VK_STRUCTURE_TYPE_RENDER_PASS_BEGIN_INFO)
                .renderPass(rp)
                .framebuffer(fb)
                .pClearValues(clearVals)
            rpi.renderArea().offset().set(0, 0)
            rpi.renderArea().extent().set(rpW, rpH)
            VK10.vkCmdBeginRenderPass(cmd, rpi, VK10.VK_SUBPASS_CONTENTS_INLINE)

            // Apply dynamic viewport & scissor
            val vpW = pendingViewport.width.coerceAtLeast(1).coerceAtMost(rpW).toFloat()
            val vpH = pendingViewport.height.coerceAtLeast(1).coerceAtMost(rpH).toFloat()
            val vpX = pendingViewport.x.coerceIn(0, max(0, rpW - 1)).toFloat()
            val vpY = pendingViewport.y.coerceIn(0, max(0, rpH - 1)).toFloat()
            val vkVp = VkViewport.calloc(1, stack)
                .x(vpX).y(vpY).width(vpW).height(vpH).minDepth(0f).maxDepth(1f)
            VK10.vkCmdSetViewport(cmd, 0, vkVp)
            val vkSc = VkRect2D.calloc(1, stack)
            vkSc.offset().set(vpX.toInt(), vpY.toInt())
            vkSc.extent().set(vpW.toInt().coerceAtLeast(1), vpH.toInt().coerceAtLeast(1))
            VK10.vkCmdSetScissor(cmd, 0, vkSc)
        }

        if (isSwapchain) {
            swapchainClearedThisFrame[currentImageIndex] = true
        }
        activeRenderPassOpen = true
        activeRenderPassTarget = target
        hasPendingTargetChange = false
        pendingClear = null
    }

    override fun bindRenderTarget(target: GfxRenderTarget?, viewport: GfxViewport?, clear: GfxClearColor?) {
        if (!inFrame) return
        val vkRt = target as? VkRenderTarget
        closeActiveRenderPass()
        // Clear bound descriptor texture slots so no destroyed or active RT color attachment is sampled.
        boundTextures.fill(null)
        pendingTarget = vkRt
        if (viewport != null) {
            pendingViewport = viewport
        } else if (vkRt != null) {
            pendingViewport = GfxViewport(0, 0, vkRt.width, vkRt.height)
        } else {
            pendingViewport = GfxViewport(0, 0, viewportWidth, viewportHeight)
        }
        pendingClear = clear
        hasPendingTargetChange = true
    }

    override fun copyRenderTarget(src: GfxRenderTarget?, dst: GfxRenderTarget?) {
        if (!inFrame) return
        val s = src as? VkRenderTarget ?: return
        val d = dst as? VkRenderTarget
        if (d == null && (headless || !frameAcquired)) return

        closeActiveRenderPass()
        val cmd = frames[frameIndex].cmdBuf
        val dstImage = d?.colorTex?.image ?: swapchainImages[currentImageIndex]
        val dstW = d?.width ?: swapchainWidth
        val dstH = d?.height ?: swapchainHeight
        val dstOldLayout = d?.colorTex?.layout ?: swapchainLayouts[currentImageIndex]
        val dstFinalLayout = if (d != null) VK10.VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL else KHRSwapchain.VK_IMAGE_LAYOUT_PRESENT_SRC_KHR

        transitionImageLayout(cmd, s.colorTex.image, s.colorTex.layout, VK10.VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL)
        transitionImageLayout(cmd, dstImage, dstOldLayout, VK10.VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL)

        MemoryStack.stackPush().use { stack ->
            val blit = VkImageBlit.calloc(1, stack)
            blit.srcOffsets(0).set(0, 0, 0)
            blit.srcOffsets(1).set(s.width, s.height, 1)
            blit.srcSubresource().aspectMask(VK10.VK_IMAGE_ASPECT_COLOR_BIT).mipLevel(0).baseArrayLayer(0).layerCount(1)
            blit.dstOffsets(0).set(0, 0, 0)
            blit.dstOffsets(1).set(dstW, dstH, 1)
            blit.dstSubresource().aspectMask(VK10.VK_IMAGE_ASPECT_COLOR_BIT).mipLevel(0).baseArrayLayer(0).layerCount(1)
            VK10.vkCmdBlitImage(
                cmd,
                s.colorTex.image, VK10.VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL,
                dstImage, VK10.VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL,
                blit, VK10.VK_FILTER_LINEAR
            )
        }

        transitionImageLayout(cmd, s.colorTex.image, VK10.VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL, VK10.VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL)
        s.colorTex.layout = VK10.VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL
        transitionImageLayout(cmd, dstImage, VK10.VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL, dstFinalLayout)
        if (d != null) {
            d.colorTex.layout = dstFinalLayout
        } else {
            swapchainLayouts[currentImageIndex] = dstFinalLayout
            swapchainClearedThisFrame[currentImageIndex] = true
        }
    }

    override fun endFrame() {
        if (!inFrame) return
        val slot = frames[frameIndex]
        closeActiveRenderPass()
        if (!headless && frameAcquired && swapchainLayouts[currentImageIndex] != KHRSwapchain.VK_IMAGE_LAYOUT_PRESENT_SRC_KHR) {
            transitionImageLayout(
                slot.cmdBuf,
                swapchainImages[currentImageIndex],
                swapchainLayouts[currentImageIndex],
                KHRSwapchain.VK_IMAGE_LAYOUT_PRESENT_SRC_KHR
            )
            swapchainLayouts[currentImageIndex] = KHRSwapchain.VK_IMAGE_LAYOUT_PRESENT_SRC_KHR
        }
        checkVk(VK10.vkEndCommandBuffer(slot.cmdBuf), "vkEndCommandBuffer")

        MemoryStack.stackPush().use { stack ->
            val si = VkSubmitInfo.calloc(stack)
                .sType(VK10.VK_STRUCTURE_TYPE_SUBMIT_INFO)
                .pCommandBuffers(stack.pointers(slot.cmdBuf.address()))
            if (!headless && frameAcquired) {
                si.waitSemaphoreCount(1)
                    .pWaitSemaphores(stack.longs(slot.imageAvailableSem))
                    .pWaitDstStageMask(stack.ints(VK10.VK_PIPELINE_STAGE_COLOR_ATTACHMENT_OUTPUT_BIT))
                    .pSignalSemaphores(stack.longs(slot.renderFinishedSem))
            }
            checkVk(VK10.vkQueueSubmit(graphicsQueue!!, si, slot.inFlightFence), "vkQueueSubmit")

            if (!headless && frameAcquired) {
                val pi = VkPresentInfoKHR.calloc(stack)
                    .sType(KHRSwapchain.VK_STRUCTURE_TYPE_PRESENT_INFO_KHR)
                    .pWaitSemaphores(stack.longs(slot.renderFinishedSem))
                    .swapchainCount(1)
                    .pSwapchains(stack.longs(swapchain))
                    .pImageIndices(stack.ints(currentImageIndex))
                val res = KHRSwapchain.vkQueuePresentKHR(graphicsQueue!!, pi)
                if (res == KHRSwapchain.VK_ERROR_OUT_OF_DATE_KHR || res == KHRSwapchain.VK_SUBOPTIMAL_KHR) {
                    swapchainDirty = true
                } else {
                    checkVk(res, "vkQueuePresentKHR")
                }
            } else {
                checkVk(VK10.vkWaitForFences(device!!, slot.inFlightFence, true, Long.MAX_VALUE), "vkWaitForFences(headless)")
            }
        }
        inFrame = false
        frameAcquired = false
        frameIndex = (frameIndex + 1) % MAX_FRAMES_IN_FLIGHT
    }

    override fun setCamera(viewProjection: FloatArray) {
        currentCamera = viewProjection.copyOf()
        currentPipeline?.let { pipe ->
            val off = pipe.uboLayout.offsetOf("uViewProj")
            if (off >= 0) {
                val arr = uniformArrayFor(pipe.desc.key, pipe.uboLayout.sizeBytes)
                System.arraycopy(viewProjection, 0, arr, off, min(16, viewProjection.size))
            }
        }
    }

    private fun uniformArrayFor(key: GfxPipelineKey, sizeBytes: Int): FloatArray =
        uniformScratch.getOrPut(key) { FloatArray(sizeBytes / 4) }

    override fun bindPipeline(pipeline: GfxPipeline) {
        val p = pipeline as VkPipelineHandle
        currentPipeline = p
        currentCamera?.let { cam ->
            val off = p.uboLayout.offsetOf("uViewProj")
            if (off >= 0) {
                val arr = uniformArrayFor(p.desc.key, p.uboLayout.sizeBytes)
                System.arraycopy(cam, 0, arr, off, min(16, cam.size))
            }
        }
    }

    override fun bindVertexBuffer(buffer: GfxBuffer) {
        boundVertexBuffer = buffer as VkBuffer
    }

    override fun bindIndexBuffer(buffer: GfxBuffer) {
        boundIndexBuffer = buffer as VkBuffer
    }

    override fun bindInstanceBuffer(buffer: GfxBuffer) {
        boundInstanceBuffer = buffer as VkBuffer
    }

    override fun setUniform1f(name: String, value: Float) {
        val p = currentPipeline ?: return
        val off = p.uboLayout.offsetOf(name)
        if (off >= 0) uniformArrayFor(p.desc.key, p.uboLayout.sizeBytes)[off] = value
    }

    override fun setUniform2f(name: String, x: Float, y: Float) {
        val p = currentPipeline ?: return
        val off = p.uboLayout.offsetOf(name)
        if (off >= 0) {
            val arr = uniformArrayFor(p.desc.key, p.uboLayout.sizeBytes)
            arr[off] = x; arr[off + 1] = y
        }
    }

    override fun setUniform3f(name: String, x: Float, y: Float, z: Float) {
        val p = currentPipeline ?: return
        val off = p.uboLayout.offsetOf(name)
        if (off >= 0) {
            val arr = uniformArrayFor(p.desc.key, p.uboLayout.sizeBytes)
            arr[off] = x; arr[off + 1] = y; arr[off + 2] = z
        }
    }

    override fun setUniform4f(name: String, x: Float, y: Float, z: Float, w: Float) {
        val p = currentPipeline ?: return
        val off = p.uboLayout.offsetOf(name)
        if (off >= 0) {
            val arr = uniformArrayFor(p.desc.key, p.uboLayout.sizeBytes)
            arr[off] = x; arr[off + 1] = y; arr[off + 2] = z; arr[off + 3] = w
        }
    }

    override fun setUniformMat4(name: String, value: FloatArray) {
        val p = currentPipeline ?: return
        val off = p.uboLayout.offsetOf(name)
        if (off >= 0) {
            val arr = uniformArrayFor(p.desc.key, p.uboLayout.sizeBytes)
            System.arraycopy(value, 0, arr, off, min(16, value.size))
        }
    }

    override fun setUniformTexture(name: String, texture: GfxTexture, unit: Int) {
        if (unit in 0 until MAX_TEXTURE_UNITS) {
            boundTextures[unit] = texture as VkTexture
        }
    }

    private fun allocateDescriptorSet(slot: FrameSlot): Long {
        val dev = device!!
        MemoryStack.stackPush().use { stack ->
            val pSet = stack.mallocLong(1)
            while (true) {
                val pool = slot.descriptorPools[slot.activePoolIndex]
                val ai = VkDescriptorSetAllocateInfo.calloc(stack)
                    .sType(VK10.VK_STRUCTURE_TYPE_DESCRIPTOR_SET_ALLOCATE_INFO)
                    .descriptorPool(pool)
                    .pSetLayouts(stack.longs(descriptorSetLayout))
                val res = VK10.vkAllocateDescriptorSets(dev, ai, pSet)
                if (res == VK10.VK_SUCCESS) return pSet[0]
                if (res == VK11.VK_ERROR_OUT_OF_POOL_MEMORY || res == VK10.VK_ERROR_FRAGMENTED_POOL) {
                    slot.activePoolIndex++
                    if (slot.activePoolIndex >= slot.descriptorPools.size) {
                        slot.descriptorPools.add(createDescriptorPool(dev))
                    }
                    continue
                }
                checkVk(res, "vkAllocateDescriptorSets")
            }
        }
    }

    override fun drawIndexed(indexCount: Int, instanceCount: Int) {
        if (!inFrame || indexCount <= 0 || instanceCount <= 0) return
        val pipe = currentPipeline ?: return
        val vb = boundVertexBuffer ?: return
        val ib = boundIndexBuffer ?: return
        if (vb.activeVkBuffer == VK10.VK_NULL_HANDLE || ib.activeVkBuffer == VK10.VK_NULL_HANDLE) return

        if (hasPendingTargetChange || !activeRenderPassOpen) {
            openRenderPassForPending()
        }
        if (!activeRenderPassOpen) return

        val slot = frames[frameIndex]
        val cmd = slot.cmdBuf
        val target = activeRenderPassTarget
        val vkPipe = getOrCreateVkPipeline(
            pipe,
            target?.colorTex?.format ?: swapchainFormat,
            target?.withDepth ?: true,
            target == null
        )

        // Upload UBO slice into this frame's dynamic arena
        val uboBytes = pipe.uboLayout.sizeBytes
        val (uboBuf, uboOff) = allocArenaSlice(uboBytes.toLong(), minUboAlignment)
        val uboData = uniformArrayFor(pipe.desc.key, uboBytes)
        MemoryUtil.memByteBuffer(slot.arena.alloc.mappedPtr + uboOff, uboBytes).asFloatBuffer().put(uboData)

        // Allocate & populate descriptor set
        val ds = allocateDescriptorSet(slot)
        val fallback = fallbackWhiteTex!!
        MemoryStack.stackPush().use { stack ->
            val bufInfo = VkDescriptorBufferInfo.calloc(1, stack)
                .buffer(uboBuf)
                .offset(uboOff)
                .range(uboBytes.toLong())

            val writes = VkWriteDescriptorSet.calloc(1 + MAX_TEXTURE_UNITS, stack)
            writes[0]
                .sType(VK10.VK_STRUCTURE_TYPE_WRITE_DESCRIPTOR_SET)
                .dstSet(ds)
                .dstBinding(0)
                .descriptorType(VK10.VK_DESCRIPTOR_TYPE_UNIFORM_BUFFER)
                .descriptorCount(1)
                .pBufferInfo(bufInfo)

            for (u in 0 until MAX_TEXTURE_UNITS) {
                val rawTex = boundTextures[u]
                val tex = if (rawTex != null && rawTex.view != VK10.VK_NULL_HANDLE && rawTex !== target?.colorTex) {
                    rawTex
                } else {
                    fallback
                }
                val imgInfo = VkDescriptorImageInfo.calloc(1, stack)
                    .imageLayout(VK10.VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL)
                    .imageView(tex.view)
                    .sampler(tex.sampler)
                writes[1 + u]
                    .sType(VK10.VK_STRUCTURE_TYPE_WRITE_DESCRIPTOR_SET)
                    .dstSet(ds)
                    .dstBinding(1 + u)
                    .descriptorType(VK10.VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER)
                    .descriptorCount(1)
                    .pImageInfo(imgInfo)
            }
            VK10.vkUpdateDescriptorSets(device!!, writes, null)

            VK10.vkCmdBindPipeline(cmd, VK10.VK_PIPELINE_BIND_POINT_GRAPHICS, vkPipe)
            VK10.vkCmdBindDescriptorSets(
                cmd, VK10.VK_PIPELINE_BIND_POINT_GRAPHICS, pipelineLayout, 0, stack.longs(ds), null
            )

            val inst = if (pipe.desc.instanceLayout != null) boundInstanceBuffer else null
            if (inst != null && inst.activeVkBuffer != VK10.VK_NULL_HANDLE) {
                VK10.vkCmdBindVertexBuffers(
                    cmd, 0,
                    stack.longs(vb.activeVkBuffer, inst.activeVkBuffer),
                    stack.longs(vb.activeOffset, inst.activeOffset)
                )
            } else {
                VK10.vkCmdBindVertexBuffers(
                    cmd, 0,
                    stack.longs(vb.activeVkBuffer),
                    stack.longs(vb.activeOffset)
                )
            }
            VK10.vkCmdBindIndexBuffer(cmd, ib.activeVkBuffer, ib.activeOffset, VK10.VK_INDEX_TYPE_UINT32)
            VK10.vkCmdDrawIndexed(cmd, indexCount, instanceCount, 0, 0, 0)
        }

        drawCalls++
        triangles += (indexCount / 3) * instanceCount
        instances += instanceCount
    }

    override fun dispose() {
        val dev = device
        if (dev != null) {
            runCatching { VK10.vkDeviceWaitIdle(dev) }
            releaseUploadScratch()
            for (slot in frames) {
                for (old in slot.retiredArenas) {
                    if (old.mappedPtr != 0L) VK10.vkUnmapMemory(dev, old.memory)
                    VK10.vkDestroyBuffer(dev, old.buffer, null)
                    VK10.vkFreeMemory(dev, old.memory, null)
                }
                if (slot.arena.alloc.mappedPtr != 0L) VK10.vkUnmapMemory(dev, slot.arena.alloc.memory)
                VK10.vkDestroyBuffer(dev, slot.arena.alloc.buffer, null)
                VK10.vkFreeMemory(dev, slot.arena.alloc.memory, null)
                for (pool in slot.descriptorPools) VK10.vkDestroyDescriptorPool(dev, pool, null)
                VK10.vkDestroySemaphore(dev, slot.imageAvailableSem, null)
                VK10.vkDestroySemaphore(dev, slot.renderFinishedSem, null)
                VK10.vkDestroyFence(dev, slot.inFlightFence, null)
                VK10.vkDestroyCommandPool(dev, slot.cmdPool, null)
            }
            frames.clear()

            for (p in ownedPipelines) VK10.vkDestroyPipeline(dev, p, null)
            ownedPipelines.clear()
            for (sm in ownedShaderModules) VK10.vkDestroyShaderModule(dev, sm, null)
            ownedShaderModules.clear()
            filterFsCache.clear()
            sharedFullscreenVs = VK10.VK_NULL_HANDLE

            for (rt in ownedRenderTargets) destroyRenderTargetResources(rt)
            ownedRenderTargets.clear()
            for (t in ownedTextures) {
                if (t.view != VK10.VK_NULL_HANDLE) VK10.vkDestroyImageView(dev, t.view, null)
                if (t.image != VK10.VK_NULL_HANDLE) VK10.vkDestroyImage(dev, t.image, null)
                if (t.memory != VK10.VK_NULL_HANDLE) VK10.vkFreeMemory(dev, t.memory, null)
            }
            ownedTextures.clear()
            fallbackWhiteTex = null

            for (b in ownedBuffers) {
                if (b.mappedPtr != 0L) VK10.vkUnmapMemory(dev, b.memory)
                VK10.vkDestroyBuffer(dev, b.buffer, null)
                VK10.vkFreeMemory(dev, b.memory, null)
            }
            ownedBuffers.clear()

            for (s in samplers.values) VK10.vkDestroySampler(dev, s, null)
            samplers.clear()
            for (rp in renderPassCache.values) VK10.vkDestroyRenderPass(dev, rp, null)
            renderPassCache.clear()

            destroySwapchain()
            if (uploadFence != VK10.VK_NULL_HANDLE) VK10.vkDestroyFence(dev, uploadFence, null)
            if (uploadCmdPool != VK10.VK_NULL_HANDLE) VK10.vkDestroyCommandPool(dev, uploadCmdPool, null)
            if (pipelineLayout != VK10.VK_NULL_HANDLE) VK10.vkDestroyPipelineLayout(dev, pipelineLayout, null)
            if (descriptorSetLayout != VK10.VK_NULL_HANDLE) VK10.vkDestroyDescriptorSetLayout(dev, descriptorSetLayout, null)
            VK10.vkDestroyDevice(dev, null)
            device = null
        }
        if (shadercCompiler != 0L) {
            Shaderc.shaderc_compiler_release(shadercCompiler)
            shadercCompiler = 0L
        }
        val inst = instance
        if (inst != null) {
            if (surface != VK10.VK_NULL_HANDLE) {
                KHRSurface.vkDestroySurfaceKHR(inst, surface, null)
                surface = VK10.VK_NULL_HANDLE
            }
            VK10.vkDestroyInstance(inst, null)
            instance = null
        }
        memProps?.free()
        memProps = null
        initialized = false
    }

    private fun checkVk(res: Int, op: String) {
        if (res != VK10.VK_SUCCESS) error("Vulkan call $op failed with VkResult=$res")
    }

    companion object {
        private const val MAX_FRAMES_IN_FLIGHT = 2
        private const val MAX_TEXTURE_UNITS = 10
        private const val INITIAL_ARENA_BYTES = 8L * 1024L * 1024L

        @Volatile
        private var cachedSupport: Boolean? = null

        fun isSupportedOnCurrentHost(): Boolean {
            cachedSupport?.let { return it }
            val supported = probeVulkanSupport()
            cachedSupport = supported
            return supported
        }

        private fun probeVulkanSupport(): Boolean {
            return try {
                if (VK.getFunctionProvider() == null) return false
                val compiler = Shaderc.shaderc_compiler_initialize()
                if (compiler == 0L) return false
                Shaderc.shaderc_compiler_release(compiler)

                MemoryStack.stackPush().use { stack ->
                    val appInfo = VkApplicationInfo.calloc(stack)
                        .sType(VK10.VK_STRUCTURE_TYPE_APPLICATION_INFO)
                        .pApplicationName(stack.UTF8("ADOKTL-Probe"))
                        .apiVersion(VK11.VK_API_VERSION_1_1)
                    val ci = VkInstanceCreateInfo.calloc(stack)
                        .sType(VK10.VK_STRUCTURE_TYPE_INSTANCE_CREATE_INFO)
                        .pApplicationInfo(appInfo)
                    val pInst = stack.mallocPointer(1)
                    if (VK10.vkCreateInstance(ci, null, pInst) != VK10.VK_SUCCESS) return false
                    val inst = VkInstance(pInst[0], ci)
                    try {
                        val pCount = stack.mallocInt(1)
                        VK10.vkEnumeratePhysicalDevices(inst, pCount, null) == VK10.VK_SUCCESS && pCount[0] > 0
                    } finally {
                        VK10.vkDestroyInstance(inst, null)
                    }
                }
            } catch (_: Throwable) {
                false
            }
        }
    }
}
