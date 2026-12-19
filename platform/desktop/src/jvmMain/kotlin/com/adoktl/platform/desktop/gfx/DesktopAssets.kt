package com.adoktl.platform.desktop.gfx

import com.adoktl.render.gfx.GfxDevice
import com.adoktl.render.gfx.GfxTextureDesc
import com.adoktl.render.gfx.GfxTextureFormat
import com.adoktl.render.gfx.SceneAssets
import com.adoktl.resources.ResourcePackManager
import com.adoktl.util.DebugLog
import org.lwjgl.stb.STBImage
import org.lwjgl.stb.STBImageResize
import org.lwjgl.system.MemoryStack
import org.lwjgl.system.MemoryUtil
import java.awt.Color
import java.awt.Font
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.awt.image.DataBufferInt
import java.io.ByteArrayInputStream
import java.io.File
import java.io.RandomAccessFile
import java.lang.management.ManagementFactory
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.util.Base64
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Semaphore
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import javax.imageio.ImageIO
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Loads the original ADOJAS PNG assets and per-level decoration/background images. */
object DesktopAssets {

    private val PLANET_COLORS = intArrayOf(
        0xFF0000, 0x0000FF, 0x4DB300, 0xFFCC00,
        0xB31AFF, 0xFF1AB3, 0xFF661A, 0x1ACCE6
    )

    fun load(device: GfxDevice): SceneAssets {
        val tile = loadPng(device, "assets/tile/tile_cracks.png", repeat = true)
            ?: loadPng(device, "assets/texture.png", repeat = true)
        val perlin = loadPng(device, "assets/tile/perlin.png", repeat = true)
        val gem = loadPng(device, "assets/tile/gem_floorMesh.png", repeat = false)
        val hold = loadJsonPng(device, "assets/hold/hold_texture.json")
        val floorGlow = loadPng(device, "assets/tile/floor-top-glow.png")
        val red = loadPng(device, "assets/planets/planet_red.png")
        val blue = loadPng(device, "assets/planets/planet_blue.png")

        val planets = LinkedHashMap<Int, com.adoktl.render.gfx.GfxTexture>()
        if (red != null) planets[0] = red
        if (blue != null) planets[1] = blue
        if (red != null) {
            val redImage = readPng("assets/planets/planet_red.png")
            if (redImage != null) {
                // Neutral white animated sprite base so Custom/Overseer object planets can tint cleanly.
                val whiteBase = tint(redImage, 0xFFFFFF)
                planets[-1] = device.createTexture(
                    GfxTextureDesc(whiteBase.width, whiteBase.height, GfxTextureFormat.RGBA8),
                    toRgba(whiteBase)
                )
                for (id in 2 until PLANET_COLORS.size) {
                    val tinted = tint(redImage, PLANET_COLORS[id])
                    planets[id] = device.createTexture(
                        GfxTextureDesc(tinted.width, tinted.height, GfxTextureFormat.RGBA8),
                        toRgba(tinted)
                    )
                }
            }
        }
        val (iconAtlas, iconOutlineAtlas, iconCols, iconRows, iconSize) = loadIconAtlases(device)
        return SceneAssets(
            tileTexture = tile,
            iconAtlas = iconAtlas,
            iconAtlasCols = iconCols,
            iconAtlasRows = iconRows,
            iconSize = iconSize,
            iconOutlineAtlas = iconOutlineAtlas,
            perlinTexture = perlin,
            gemTexture = gem,
            planetTextures = planets,
            holdTexture = hold,
            trackEdgeTextures = loadTrackEdgeTextures(device),
            defaultBgTileTexture = buildDefaultBgTileTexture(device),
            floorGlowTexture = floorGlow,
            hudFontTexture = buildHudFontAtlas(device),
            hudFontCols = 16,
            hudFontRows = 6,
            hudCharAspect = 48f / 72f
        )
    }

    private fun buildHudFontAtlas(device: GfxDevice): com.adoktl.render.gfx.GfxTexture {
        val cols = 16
        val rows = 6
        val cellW = 48
        val cellH = 72
        val w = cols * cellW
        val h = rows * cellH
        val img = BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB)
        val g = img.createGraphics()
        try {
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
            g.font = Font(Font.MONOSPACED, Font.BOLD, 46)
            g.color = Color(255, 255, 255, 255)
            val fm = g.fontMetrics
            val baselineInCell = ((cellH - fm.height) / 2f + fm.ascent).roundToInt()
            for (idx in 1 until 95) {
                val ch = (idx + 32).toChar().toString()
                val col = idx % cols
                val row = idx / cols
                val charW = fm.stringWidth(ch)
                val x = col * cellW + ((cellW - charW) / 2f).roundToInt()
                val y = row * cellH + baselineInCell
                g.drawString(ch, x, y)
            }
        } finally {
            g.dispose()
        }
        return device.createTexture(
            GfxTextureDesc(
                width = w,
                height = h,
                format = GfxTextureFormat.RGBA8,
                generateMipmaps = true,
                clampToEdge = true,
                linearFilter = true
            ),
            toRgba(img, flipY = false)
        )
    }

    class DecodedBitmap(
        val width: Int,
        val height: Int,
        val linearFilter: Boolean,
        val clampToEdge: Boolean,
        val nativeRgba: ByteBuffer? = null,
        private val heapRgba: ByteArray? = null,
        val logicalWidth: Int = width,
        val logicalHeight: Int = height
    ) {
        private val freed = AtomicBoolean(false)

        constructor(
            width: Int,
            height: Int,
            linearFilter: Boolean,
            clampToEdge: Boolean,
            rgba: ByteArray,
            logicalWidth: Int = width,
            logicalHeight: Int = height
        ) : this(
            width = width,
            height = height,
            linearFilter = linearFilter,
            clampToEdge = clampToEdge,
            nativeRgba = null,
            heapRgba = rgba,
            logicalWidth = logicalWidth,
            logicalHeight = logicalHeight
        )

        val byteCount: Int
            get() = heapRgba?.size ?: nativeRgba?.capacity() ?: 0

        val rgba: ByteArray
            get() {
                heapRgba?.let { return it }
                val nb = nativeRgba ?: return ByteArray(0)
                val dup = nb.duplicate()
                val out = ByteArray(dup.remaining())
                dup.get(out)
                return out
            }

        fun releaseNative() {
            val nb = nativeRgba ?: return
            if (freed.compareAndSet(false, true)) {
                MemoryUtil.memFree(nb)
            }
        }
    }

    data class TextureProbeItem(
        val width: Int,
        val height: Int
    ) {
        val rawBytes: Long get() = width.toLong() * height.toLong() * 4L
    }

    data class TextureProbeResult(
        val imageCount: Int,
        val textCount: Int,
        val items: List<TextureProbeItem>,
        val totalRawBytes: Long,
        val maxSingleBytes: Long,
        val maxWidth: Int,
        val maxHeight: Int
    )

    data class TextureMemoryAssessment(
        val needsCompressionPrompt: Boolean,
        val estimatedVramBytes: Long,
        val compressedVramBytes: Long,
        val availableVramBytes: Long?,
        val availableRamBytes: Long,
        val targetMaxEdge: Int,
        val exceedsHardwareMaxTextureSize: Boolean
    )

    class DecodedLevelAssets(
        val images: MutableList<DecodedBitmap?>,
        val texts: MutableList<DecodedBitmap?>
    ) {
        val totalCount: Int get() = images.size + texts.size
    }

    private val RICH_TEXT_TAG_REGEX = Regex("</?(?:color|size|b|i|material|quad)[^>]*>", RegexOption.IGNORE_CASE)

    fun probeLevelTextures(
        baseDir: String?,
        imagePaths: List<String>,
        texts: List<String>
    ): TextureProbeResult {
        val rootDir = baseDir?.takeIf { it.isNotBlank() }?.let { File(it) }
        val dirCache = ConcurrentHashMap<File, Map<String, File>>()
        val probed = arrayOfNulls<TextureProbeItem>(imagePaths.size)
        val probeOne: (Int) -> Unit = { idx ->
            val dims = probeImageDimensions(rootDir, imagePaths[idx], dirCache)
            if (dims != null) {
                probed[idx] = TextureProbeItem(dims.first, dims.second)
            }
        }

        if (imagePaths.size >= 8) {
            val workers = Runtime.getRuntime().availableProcessors().coerceIn(2, 6).coerceAtMost(imagePaths.size)
            val cursor = AtomicInteger(0)
            val threads = Array(workers) { w ->
                Thread({
                    while (true) {
                        val idx = cursor.getAndIncrement()
                        if (idx >= imagePaths.size) break
                        probeOne(idx)
                    }
                }, "ADOKTL-TexProbe-$w").apply { isDaemon = true; start() }
            }
            for (t in threads) {
                try { t.join() } catch (_: InterruptedException) { break }
            }
        } else {
            for (i in imagePaths.indices) probeOne(i)
        }

        val items = ArrayList<TextureProbeItem>(imagePaths.size)
        var totalBytes = 0L
        var maxSingle = 0L
        var maxW = 0
        var maxH = 0
        for (item in probed) {
            if (item == null) continue
            items.add(item)
            val b = item.rawBytes
            totalBytes += b
            if (b > maxSingle) maxSingle = b
            if (item.width > maxW) maxW = item.width
            if (item.height > maxH) maxH = item.height
        }
        val textEstBytes = texts.size.toLong() * 512L * 1024L
        totalBytes += textEstBytes
        if (texts.isNotEmpty()) maxSingle = max(maxSingle, 2L * 1024L * 1024L)
        return TextureProbeResult(
            imageCount = items.size,
            textCount = texts.size,
            items = items,
            totalRawBytes = totalBytes,
            maxSingleBytes = maxSingle,
            maxWidth = maxW,
            maxHeight = maxH
        )
    }

    fun assessTextureMemory(
        probe: TextureProbeResult,
        gpuMem: GlDevice.GpuMemorySnapshot? = GlDevice.lastKnownGpuMemory,
        freeHeapBytes: Long = queryFreeJvmHeapBytes(),
        freeSystemRamBytes: Long? = queryFreeSystemRamBytes()
    ): TextureMemoryAssessment {
        if (probe.totalRawBytes <= 0L) {
            return TextureMemoryAssessment(
                needsCompressionPrompt = false,
                estimatedVramBytes = 0L,
                compressedVramBytes = 0L,
                availableVramBytes = gpuMem?.availableVramBytes,
                availableRamBytes = min(freeHeapBytes, freeSystemRamBytes ?: Long.MAX_VALUE),
                targetMaxEdge = 2048,
                exceedsHardwareMaxTextureSize = false
            )
        }
        val glMaxTex = (gpuMem?.maxTextureSize ?: 8192).coerceAtLeast(1024)
        val exceedsMaxTex = max(probe.maxWidth, probe.maxHeight) > glMaxTex
        val gpuAvail = gpuMem?.availableVramBytes
        val effectiveRam = min(freeHeapBytes, freeSystemRamBytes ?: Long.MAX_VALUE).coerceAtLeast(1L)
        val fboReserve = 128L * 1024L * 1024L

        val vramTight = gpuAvail != null && (probe.totalRawBytes + fboReserve) > (gpuAvail * 75L) / 100L
        val ramTight = (probe.totalRawBytes + probe.maxSingleBytes) > (effectiveRam * 55L) / 100L
        val largeHeuristic = probe.totalRawBytes > 384L * 1024L * 1024L || max(probe.maxWidth, probe.maxHeight) > 4096
        val needsPrompt = exceedsMaxTex || vramTight || ramTight || largeHeuristic

        val targetVramBudget = if (gpuAvail != null) {
            ((gpuAvail * 65L) / 100L - fboReserve).coerceAtLeast(64L * 1024L * 1024L)
        } else {
            min(1536L * 1024L * 1024L, (effectiveRam * 50L) / 100L).coerceAtLeast(128L * 1024L * 1024L)
        }
        val targetRamBudget = ((effectiveRam * 50L) / 100L).coerceAtLeast(64L * 1024L * 1024L)

        var targetEdge = min(2048, glMaxTex)
        var compressedBytes = estimateCompressedBytes(probe, targetEdge)
        for (candidate in intArrayOf(1536, 1024, 768, 512, 384, 256, 192, 128)) {
            val stillOverVram = compressedBytes > targetVramBudget
            val stillOverRam = compressedBytes > targetRamBudget
            if (!stillOverVram && !stillOverRam) break
            val capped = min(candidate, glMaxTex)
            targetEdge = capped
            compressedBytes = estimateCompressedBytes(probe, targetEdge)
        }

        return TextureMemoryAssessment(
            needsCompressionPrompt = needsPrompt,
            estimatedVramBytes = probe.totalRawBytes,
            compressedVramBytes = compressedBytes,
            availableVramBytes = gpuAvail,
            availableRamBytes = effectiveRam,
            targetMaxEdge = targetEdge,
            exceedsHardwareMaxTextureSize = exceedsMaxTex
        )
    }

    private fun estimateCompressedBytes(probe: TextureProbeResult, maxEdge: Int): Long {
        var total = probe.textCount.toLong() * 512L * 1024L
        for (item in probe.items) {
            val (dw, dh) = scaledDimensions(item.width, item.height, maxEdge)
            total += dw.toLong() * dh.toLong() * 4L
        }
        return total
    }

    private fun scaledDimensions(w: Int, h: Int, maxEdge: Int): Pair<Int, Int> {
        if (maxEdge <= 0 || (w <= maxEdge && h <= maxEdge)) return w to h
        val scale = maxEdge.toDouble() / max(w, h).toDouble()
        val dw = (w * scale).roundToInt().coerceIn(1, maxEdge)
        val dh = (h * scale).roundToInt().coerceIn(1, maxEdge)
        return dw to dh
    }

    private fun queryFreeJvmHeapBytes(): Long {
        val rt = Runtime.getRuntime()
        val used = (rt.totalMemory() - rt.freeMemory()).coerceAtLeast(0L)
        return (rt.maxMemory() - used).coerceAtLeast(1L)
    }

    private fun queryFreeSystemRamBytes(): Long? = try {
        val bean = ManagementFactory.getOperatingSystemMXBean()
        val method = bean.javaClass.getMethod("getFreeMemorySize")
        (method.invoke(bean) as? Number)?.toLong()?.takeIf { it > 0L }
    } catch (_: Throwable) {
        null
    }

    internal data class DeduplicatedImages(
        val slotToUnique: IntArray,
        val uniqueFiles: List<File>
    )

    internal fun deduplicateImageFiles(
        rootDir: File?,
        imagePaths: List<String>,
        dirCache: ConcurrentHashMap<File, Map<String, File>>
    ): DeduplicatedImages {
        val slotToUnique = IntArray(imagePaths.size) { -1 }
        val uniqueFiles = ArrayList<File>()
        val byCanonicalPath = HashMap<String, Int>(imagePaths.size)
        val bySize = HashMap<Long, MutableList<Pair<Int, String>>>()
        val fullHashCache = HashMap<Int, String>()

        for (i in imagePaths.indices) {
            val file = resolveAssetFile(rootDir, imagePaths[i], dirCache) ?: continue
            val canon = try { file.canonicalPath } catch (_: Exception) { file.absolutePath }
            val existingIdx = byCanonicalPath[canon]
            if (existingIdx != null) {
                slotToUnique[i] = existingIdx
                continue
            }
            val len = file.length()
            val sampleHash = if (len > 0L) fastFileSampleHash(file, len) else null
            var matchedIdx = -1
            if (sampleHash != null) {
                val candidates = bySize[len]
                if (candidates != null) {
                    var myFullHash: String? = null
                    for ((candIdx, candSample) in candidates) {
                        if (candSample != sampleHash) continue
                        if (myFullHash == null) {
                            myFullHash = sha256File(file)
                        }
                        val candFull = fullHashCache.getOrPut(candIdx) {
                            sha256File(uniqueFiles[candIdx]) ?: ""
                        }
                        if (myFullHash != null && candFull.isNotEmpty() && myFullHash == candFull) {
                            matchedIdx = candIdx
                            break
                        }
                    }
                }
            }
            if (matchedIdx >= 0) {
                slotToUnique[i] = matchedIdx
                byCanonicalPath[canon] = matchedIdx
            } else {
                val newIdx = uniqueFiles.size
                uniqueFiles.add(file)
                slotToUnique[i] = newIdx
                byCanonicalPath[canon] = newIdx
                if (sampleHash != null) {
                    bySize.getOrPut(len) { ArrayList(2) }.add(newIdx to sampleHash)
                }
            }
        }
        return DeduplicatedImages(slotToUnique, uniqueFiles)
    }

    private fun fastFileSampleHash(file: File, len: Long): String? = try {
        val md = MessageDigest.getInstance("SHA-256")
        val buf = ByteArray(4096)
        RandomAccessFile(file, "r").use { raf ->
            val n0 = raf.read(buf)
            if (n0 > 0) md.update(buf, 0, n0)
            if (len > 8192L) {
                raf.seek((len / 2L) - 2048L)
                val nm = raf.read(buf)
                if (nm > 0) md.update(buf, 0, nm)
            }
            if (len > 4096L) {
                raf.seek(max(0L, len - 4096L))
                val nl = raf.read(buf)
                if (nl > 0) md.update(buf, 0, nl)
            }
        }
        md.digest().joinToString("") { "%02x".format(it) }
    } catch (_: Exception) {
        null
    }

    private fun sha256File(file: File): String? = try {
        val md = MessageDigest.getInstance("SHA-256")
        val buf = ByteArray(65536)
        java.io.FileInputStream(file).use { fis ->
            while (true) {
                val n = fis.read(buf)
                if (n <= 0) break
                md.update(buf, 0, n)
            }
        }
        md.digest().joinToString("") { "%02x".format(it) }
    } catch (_: Exception) {
        null
    }

    /**
     * Bounded off-heap streaming decoder that overlaps CPU decoding & SIMD resizing with
     * GPU texture upload on the render thread. Caps in-flight native pixel memory to ~64 MB
     * and deduplicates identical texture files so massive charts (2,500+ images) load without OOM.
     */
    class TextureStreamSession(
        private val baseAssets: SceneAssets,
        private val baseDir: String?,
        private val imagePaths: List<String>,
        private val texts: List<String>,
        private val maxTextureEdge: Int = 0,
        private val isCancelled: () -> Boolean = { false },
        private val onDecodeProgress: (done: Int, total: Int) -> Unit = { _, _ -> }
    ) {
        private class StreamedItem(
            val isText: Boolean,
            val uniqueIndex: Int,
            val bitmap: DecodedBitmap,
            val permits: Int
        )

        private val dirCache = ConcurrentHashMap<File, Map<String, File>>()
        private val rootDir = baseDir?.takeIf { it.isNotBlank() }?.let { File(it) }
        private val dedup: DeduplicatedImages = deduplicateImageFiles(rootDir, imagePaths, dirCache)
        val uniqueImageCount: Int = dedup.uniqueFiles.size
        val duplicateImageCount: Int = (imagePaths.size - uniqueImageCount).coerceAtLeast(0)
        val totalUnique: Int = uniqueImageCount + texts.size
        val totalSlots: Int = imagePaths.size + texts.size

        private val uniqueTextures = arrayOfNulls<com.adoktl.render.gfx.GfxTexture>(uniqueImageCount)
        private val textTextures = arrayOfNulls<com.adoktl.render.gfx.GfxTexture>(texts.size)
        private val queue = ArrayBlockingQueue<StreamedItem>(24)
        private val byteBudgetKb = Semaphore(MAX_INFLIGHT_KB)
        private val nextTask = AtomicInteger(0)
        private val decodedCount = AtomicInteger(0)
        private val missingCount = AtomicInteger(0)
        private val uploadedCount = AtomicInteger(0)
        private val cancelled = AtomicBoolean(false)
        private val started = AtomicBoolean(false)
        private val finishedProducing = AtomicBoolean(false)
        private val activeWorkers = AtomicInteger(0)
        private val workerThreads = ArrayList<Thread>()
        private val fatalErrorRef = AtomicReference<Throwable?>(null)
        @Volatile private var cachedMerged: SceneAssets? = null

        val fatalError: Throwable? get() = fatalErrorRef.get()
        val decoded: Int get() = decodedCount.get()
        val uploaded: Int get() = uploadedCount.get() + missingCount.get()
        val isProducingDone: Boolean get() = finishedProducing.get()
        val isDone: Boolean get() = cachedMerged != null
        val mergedAssets: SceneAssets? get() = cachedMerged

        fun start() {
            if (!started.compareAndSet(false, true)) return
            if (totalUnique == 0) {
                finishedProducing.set(true)
                cachedMerged = buildMergedAssets(baseAssets)
                return
            }
            if (duplicateImageCount > 0) {
                DebugLog.log("Texture dedup: $duplicateImageCount duplicate image refs skipped ($uniqueImageCount unique of ${imagePaths.size})")
            }
            STBImage.stbi_set_flip_vertically_on_load(true)
            val cores = Runtime.getRuntime().availableProcessors().coerceAtLeast(2)
            val workerCount = cores.coerceIn(2, 6).coerceAtMost(totalUnique)
            activeWorkers.set(workerCount)
            synchronized(workerThreads) {
                for (w in 0 until workerCount) {
                    val t = Thread({
                        try {
                            runWorker()
                        } catch (t: Throwable) {
                            if (t !is InterruptedException) {
                                DebugLog.log("TextureStream worker failed: ${t.message}")
                                fatalErrorRef.compareAndSet(null, t)
                            }
                        } finally {
                            if (activeWorkers.decrementAndGet() == 0) {
                                finishedProducing.set(true)
                            }
                        }
                    }, "ADOKTL-TexStream-$w").apply {
                        isDaemon = true
                        start()
                    }
                    workerThreads.add(t)
                }
            }
        }

        private fun isStopped(): Boolean = cancelled.get() || isCancelled() || fatalErrorRef.get() != null

        private fun acquirePermits(permits: Int): Boolean {
            var remainingCheck = true
            while (remainingCheck && !isStopped()) {
                if (byteBudgetKb.tryAcquire(permits, 50L, TimeUnit.MILLISECONDS)) {
                    return true
                }
                remainingCheck = !isStopped()
            }
            return false
        }

        private fun runWorker() {
            while (!isStopped()) {
                val idx = nextTask.getAndIncrement()
                if (idx >= totalUnique) break
                val isText = idx >= uniqueImageCount
                val localIdx = if (isText) idx - uniqueImageCount else idx

                val estBytes = if (isText) {
                    512L * 1024L
                } else {
                    val file = dedup.uniqueFiles[localIdx]
                    val dims = probeFileDimensions(file)
                    if (dims != null) {
                        val (dw, dh) = scaledDimensions(dims.first, dims.second, maxTextureEdge)
                        dw.toLong() * dh.toLong() * 4L
                    } else {
                        1024L * 1024L
                    }
                }
                val permits = ((estBytes + 1023L) / 1024L).toInt().coerceIn(1, MAX_INFLIGHT_KB)
                if (!acquirePermits(permits)) break

                var bmp: DecodedBitmap? = null
                var enqueued = false
                try {
                    bmp = if (isText) {
                        decodeTextBitmap(texts[localIdx])
                    } else {
                        decodeFileFast(dedup.uniqueFiles[localIdx], maxTextureEdge)
                    }
                    if (bmp == null) {
                        missingCount.incrementAndGet()
                    } else if (!isStopped()) {
                        val item = StreamedItem(isText, localIdx, bmp, permits)
                        while (!isStopped()) {
                            if (queue.offer(item, 50L, TimeUnit.MILLISECONDS)) {
                                enqueued = true
                                break
                            }
                        }
                    }
                } finally {
                    if (!enqueued) {
                        bmp?.releaseNative()
                        byteBudgetKb.release(permits)
                    }
                }
                val d = decodedCount.incrementAndGet()
                if (d == totalUnique || (d and 3) == 0) {
                    onDecodeProgress(d, totalUnique)
                }
            }
        }

        fun uploadStep(
            device: GfxDevice,
            maxNanos: Long = 12_000_000L,
            latestBaseAssets: SceneAssets = baseAssets
        ): SceneAssets? {
            cachedMerged?.let { return it }
            if (totalUnique == 0) {
                return buildMergedAssets(latestBaseAssets).also { cachedMerged = it }
            }
            val start = System.nanoTime()
            while (!isStopped()) {
                val item = queue.poll() ?: break
                try {
                    val tex = uploadBitmap(device, item.bitmap)
                    if (item.isText) {
                        textTextures[item.uniqueIndex] = tex
                    } else {
                        uniqueTextures[item.uniqueIndex] = tex
                    }
                    uploadedCount.incrementAndGet()
                } finally {
                    item.bitmap.releaseNative()
                    byteBudgetKb.release(item.permits)
                }
                if (System.nanoTime() - start >= maxNanos) break
            }
            if (finishedProducing.get() && queue.isEmpty() && uploaded >= totalUnique) {
                return buildMergedAssets(latestBaseAssets).also { cachedMerged = it }
            }
            return null
        }

        private fun buildMergedAssets(targetBase: SceneAssets): SceneAssets {
            val fullDeco = ArrayList<com.adoktl.render.gfx.GfxTexture?>(imagePaths.size)
            for (slot in imagePaths.indices) {
                val uIdx = dedup.slotToUnique[slot]
                fullDeco.add(if (uIdx >= 0) uniqueTextures[uIdx] else null)
            }
            return targetBase.copy(
                decorationTextures = fullDeco,
                decorationTextTextures = textTextures.toList()
            )
        }

        fun cancel() {
            if (!cancelled.compareAndSet(false, true)) {
                drainQueue()
                return
            }
            synchronized(workerThreads) {
                for (t in workerThreads) t.interrupt()
            }
            drainQueue()
        }

        private fun drainQueue() {
            while (true) {
                val item = queue.poll() ?: break
                item.bitmap.releaseNative()
                byteBudgetKb.release(item.permits)
            }
        }

        companion object {
            const val MAX_INFLIGHT_KB = 64 * 1024 // 64 MB cap for in-flight off-heap pixels
        }
    }

    fun decodeLevelAssets(
        baseDir: String?,
        imagePaths: List<String>,
        texts: List<String>,
        maxTextureEdge: Int = 0,
        sequentialThresholdBytes: Long = 256L * 1024L * 1024L,
        estimatedRawBytes: Long = 0L,
        isCancelled: () -> Boolean = { false },
        onProgress: (done: Int, total: Int) -> Unit = { _, _ -> }
    ): DecodedLevelAssets {
        val rootDir = baseDir?.takeIf { it.isNotBlank() }?.let { File(it) }
        val imgCount = imagePaths.size
        val txtCount = texts.size
        val total = imgCount + txtCount
        if (total == 0) return DecodedLevelAssets(mutableListOf(), mutableListOf())

        val decodedImages = arrayOfNulls<DecodedBitmap>(imgCount)
        val decodedTexts = arrayOfNulls<DecodedBitmap>(txtCount)
        val dirCache = ConcurrentHashMap<File, Map<String, File>>()
        val nextTask = AtomicInteger(0)
        val doneCount = AtomicInteger(0)

        STBImage.stbi_set_flip_vertically_on_load(true)

        val cores = Runtime.getRuntime().availableProcessors().coerceAtLeast(2)
        val workerCount = if (estimatedRawBytes >= sequentialThresholdBytes && maxTextureEdge <= 0) {
            2.coerceAtMost(total)
        } else {
            cores.coerceIn(2, 6).coerceAtMost(total)
        }
        val worker = {
            while (!isCancelled()) {
                val idx = nextTask.getAndIncrement()
                if (idx >= total) break
                try {
                    if (idx < imgCount) {
                        decodedImages[idx] = decodeDiskImageFast(rootDir, imagePaths[idx], dirCache, maxTextureEdge)
                    } else {
                        decodedTexts[idx - imgCount] = decodeTextBitmap(texts[idx - imgCount])
                    }
                } catch (t: Throwable) {
                    DebugLog.log("Texture decode failed at idx=$idx: ${t.message}")
                }
                val d = doneCount.incrementAndGet()
                if (d == total || (d and 3) == 0) {
                    onProgress(d, total)
                }
            }
        }

        if (workerCount <= 1) {
            worker()
        } else {
            val threads = Array(workerCount) { w ->
                Thread(worker, "ADOKTL-TexDecode-$w").apply {
                    isDaemon = true
                    start()
                }
            }
            for (t in threads) {
                try {
                    t.join()
                } catch (_: InterruptedException) {
                    break
                }
            }
        }
        onProgress(doneCount.get().coerceAtMost(total), total)
        return DecodedLevelAssets(decodedImages.toMutableList(), decodedTexts.toMutableList())
    }

    class GpuUploadSession(
        private val baseAssets: SceneAssets,
        private val decoded: DecodedLevelAssets
    ) {
        private val decoTex = ArrayList<com.adoktl.render.gfx.GfxTexture?>(decoded.images.size)
        private val textTex = ArrayList<com.adoktl.render.gfx.GfxTexture?>(decoded.texts.size)
        private var imageCursor = 0
        private var textCursor = 0
        val total: Int get() = decoded.totalCount
        val uploaded: Int get() = imageCursor + textCursor
        val isDone: Boolean get() = imageCursor >= decoded.images.size && textCursor >= decoded.texts.size

        fun uploadStep(device: GfxDevice, maxNanos: Long = 12_000_000L): SceneAssets? {
            val start = System.nanoTime()
            while (imageCursor < decoded.images.size) {
                val idx = imageCursor++
                val bmp = decoded.images[idx]
                decoded.images[idx] = null // Reclaim immediately after uploading to GPU
                decoTex.add(bmp?.let { uploadBitmap(device, it) })
                if (System.nanoTime() - start >= maxNanos && !isDone) return null
            }
            while (textCursor < decoded.texts.size) {
                val idx = textCursor++
                val bmp = decoded.texts[idx]
                decoded.texts[idx] = null
                textTex.add(bmp?.let { uploadBitmap(device, it) })
                if (System.nanoTime() - start >= maxNanos && !isDone) return null
            }
            return baseAssets.copy(
                decorationTextures = decoTex,
                decorationTextTextures = textTex
            )
        }
    }

    private fun uploadBitmap(device: GfxDevice, bmp: DecodedBitmap): com.adoktl.render.gfx.GfxTexture {
        val desc = GfxTextureDesc(
            width = bmp.width,
            height = bmp.height,
            format = GfxTextureFormat.RGBA8,
            clampToEdge = bmp.clampToEdge,
            linearFilter = bmp.linearFilter,
            logicalWidth = bmp.logicalWidth,
            logicalHeight = bmp.logicalHeight
        )
        return try {
            val nativeBuf = bmp.nativeRgba
            if (nativeBuf != null && device is DesktopNativeTextureDevice) {
                device.createTextureDirect(desc, nativeBuf)
            } else {
                device.createTexture(desc, bmp.rgba)
            }
        } finally {
            bmp.releaseNative()
        }
    }

    private fun resolveAssetFile(
        baseDir: File?,
        rawPath: String,
        dirCache: ConcurrentHashMap<File, Map<String, File>>
    ): File? {
        if (rawPath.isBlank() || baseDir == null) return null
        val norm = rawPath.replace('\\', '/').trim().removePrefix("./")
        var file = File(baseDir, norm)
        if (!file.exists()) {
            val direct = File(rawPath)
            if (direct.isAbsolute && direct.exists()) {
                file = direct
            } else {
                file = resolveCaseInsensitiveCached(baseDir, norm, dirCache) ?: return null
            }
        }
        return if (file.isFile) file else null
    }

    private fun readHeaderDimensions(header: ByteArray, count: Int): Pair<Int, Int>? {
        fun u8(i: Int): Int = header[i].toInt() and 0xFF
        fun u16Le(i: Int): Int = u8(i) or (u8(i + 1) shl 8)
        fun i32Be(i: Int): Int = (u8(i) shl 24) or (u8(i + 1) shl 16) or (u8(i + 2) shl 8) or u8(i + 3)
        fun i32Le(i: Int): Int = u8(i) or (u8(i + 1) shl 8) or (u8(i + 2) shl 16) or (u8(i + 3) shl 24)
        fun u24Le(i: Int): Int = u8(i) or (u8(i + 1) shl 8) or (u8(i + 2) shl 16)

        // PNG signature + IHDR width/height (big-endian at offsets 16, 20)
        if (count >= 24 && u8(0) == 0x89 && u8(1) == 0x50 && u8(2) == 0x4E && u8(3) == 0x47 &&
            u8(4) == 0x0D && u8(5) == 0x0A && u8(6) == 0x1A && u8(7) == 0x0A
        ) {
            val w = i32Be(16)
            val h = i32Be(20)
            if (w > 0 && h > 0) return w to h
        }
        // GIF87a / GIF89a
        if (count >= 10 && header[0] == 'G'.code.toByte() && header[1] == 'I'.code.toByte() &&
            header[2] == 'F'.code.toByte() && header[3] == '8'.code.toByte() && header[5] == 'a'.code.toByte()
        ) {
            val w = u16Le(6)
            val h = u16Le(8)
            if (w > 0 && h > 0) return w to h
        }
        // BMP
        if (count >= 26 && header[0] == 'B'.code.toByte() && header[1] == 'M'.code.toByte()) {
            val w = i32Le(18)
            val h = kotlin.math.abs(i32Le(22))
            if (w > 0 && h > 0) return w to h
        }
        // WebP (RIFF....WEBP)
        if (count >= 30 && header[0] == 'R'.code.toByte() && header[1] == 'I'.code.toByte() &&
            header[2] == 'F'.code.toByte() && header[3] == 'F'.code.toByte() &&
            header[8] == 'W'.code.toByte() && header[9] == 'E'.code.toByte() &&
            header[10] == 'B'.code.toByte() && header[11] == 'P'.code.toByte()
        ) {
            val c0 = header[12].toInt().toChar()
            val c1 = header[13].toInt().toChar()
            val c2 = header[14].toInt().toChar()
            val c3 = header[15].toInt().toChar()
            if (c0 == 'V' && c1 == 'P' && c2 == '8') {
                when (c3) {
                    'X' -> {
                        val w = u24Le(24) + 1
                        val h = u24Le(27) + 1
                        if (w > 0 && h > 0) return w to h
                    }
                    ' ' -> {
                        val w = u16Le(26) and 0x3FFF
                        val h = u16Le(28) and 0x3FFF
                        if (w > 0 && h > 0) return w to h
                    }
                    'L' -> {
                        val bits = i32Le(21)
                        val w = (bits and 0x3FFF) + 1
                        val h = ((bits ushr 14) and 0x3FFF) + 1
                        if (w > 0 && h > 0) return w to h
                    }
                }
            }
        }
        return null
    }

    private fun probeImageDimensions(
        baseDir: File?,
        rawPath: String,
        dirCache: ConcurrentHashMap<File, Map<String, File>>
    ): Pair<Int, Int>? {
        val file = resolveAssetFile(baseDir, rawPath, dirCache) ?: return null
        return probeFileDimensions(file)
    }

    private fun probeFileDimensions(file: File): Pair<Int, Int>? {
        val fileLen = file.length()
        if (fileLen <= 0L || fileLen > 256L * 1024L * 1024L) return null

        // 1. Ultra-fast 64-byte header read for PNG, GIF, BMP, and WebP.
        val hdr = ByteArray(64)
        val hdrRead = try {
            java.io.FileInputStream(file).use { it.read(hdr) }
        } catch (_: Exception) {
            -1
        }
        if (hdrRead > 0) {
            readHeaderDimensions(hdr, hdrRead)?.let { return it }
        }

        // 2. For JPEG or unknown containers, read at most 64 KB for header probe.
        val capSize = min(fileLen, 65_536L).toInt()
        val capMem = MemoryUtil.memAlloc(capSize)
        try {
            java.io.FileInputStream(file).channel.use { ch ->
                while (capMem.hasRemaining()) {
                    if (ch.read(capMem) < 0) break
                }
            }
            capMem.flip()
            MemoryStack.stackPush().use { stack ->
                val x = stack.mallocInt(1)
                val y = stack.mallocInt(1)
                val comp = stack.mallocInt(1)
                if (STBImage.stbi_info_from_memory(capMem, x, y, comp)) {
                    val w = x[0]
                    val h = y[0]
                    if (w > 0 && h > 0) return w to h
                }
            }
        } finally {
            MemoryUtil.memFree(capMem)
        }

        // 3. Fallback header read via ImageIO without decoding pixel buffers
        return try {
            ImageIO.createImageInputStream(file)?.use { stream ->
                val readers = ImageIO.getImageReaders(stream)
                if (readers.hasNext()) {
                    val reader = readers.next()
                    try {
                        reader.input = stream
                        val w = reader.getWidth(0)
                        val h = reader.getHeight(0)
                        if (w > 0 && h > 0) w to h else null
                    } finally {
                        reader.dispose()
                    }
                } else null
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun downsampleToNativeRgba(src: ByteBuffer, srcW: Int, srcH: Int, dstW: Int, dstH: Int): ByteBuffer {
        val byteLen = dstW * dstH * 4
        val out = MemoryUtil.memAlloc(byteLen)
        val resized = try {
            STBImageResize.stbir_resize_uint8_linear(
                src,
                srcW,
                srcH,
                srcW * 4,
                out,
                dstW,
                dstH,
                dstW * 4,
                STBImageResize.STBIR_RGBA
            )
        } catch (_: Throwable) {
            null
        }
        if (resized != null) {
            out.position(0)
            out.limit(byteLen)
            return out
        }
        // Fallback: off-heap fixed-point bilinear downsample (zero JVM heap allocation).
        val scaleX = srcW.toDouble() / dstW.toDouble()
        val scaleY = srcH.toDouble() / dstH.toDouble()
        var dstIdx = 0
        for (dy in 0 until dstH) {
            val fy = ((dy + 0.5) * scaleY - 0.5).coerceIn(0.0, (srcH - 1).toDouble())
            val y0 = fy.toInt()
            val y1 = min(srcH - 1, y0 + 1)
            val wy = ((fy - y0) * 256.0).roundToInt().coerceIn(0, 256)
            val wy0 = 256 - wy
            val row0 = y0 * srcW * 4
            val row1 = y1 * srcW * 4
            for (dx in 0 until dstW) {
                val fx = ((dx + 0.5) * scaleX - 0.5).coerceIn(0.0, (srcW - 1).toDouble())
                val x0 = fx.toInt()
                val x1 = min(srcW - 1, x0 + 1)
                val wx = ((fx - x0) * 256.0).roundToInt().coerceIn(0, 256)
                val wx0 = 256 - wx

                val i00 = row0 + x0 * 4
                val i10 = row0 + x1 * 4
                val i01 = row1 + x0 * 4
                val i11 = row1 + x1 * 4

                val w00 = wx0 * wy0
                val w10 = wx * wy0
                val w01 = wx0 * wy
                val w11 = wx * wy

                for (c in 0 until 4) {
                    val v = (src.get(i00 + c).toInt() and 0xFF) * w00 +
                        (src.get(i10 + c).toInt() and 0xFF) * w10 +
                        (src.get(i01 + c).toInt() and 0xFF) * w01 +
                        (src.get(i11 + c).toInt() and 0xFF) * w11
                    out.put(dstIdx++, ((v + 32768) shr 16).coerceIn(0, 255).toByte())
                }
            }
        }
        out.position(0)
        out.limit(byteLen)
        return out
    }

    private fun decodeDiskImageFast(
        baseDir: File?,
        rawPath: String,
        dirCache: ConcurrentHashMap<File, Map<String, File>>,
        maxTextureEdge: Int = 0
    ): DecodedBitmap? {
        val file = resolveAssetFile(baseDir, rawPath, dirCache) ?: return null
        return decodeFileFast(file, maxTextureEdge)
    }

    private fun decodeFileFast(file: File, maxTextureEdge: Int = 0): DecodedBitmap? {
        val fileLen = file.length()
        if (fileLen <= 0L || fileLen > 256L * 1024L * 1024L) return null
        val size = fileLen.toInt()
        val nativeMem = MemoryUtil.memAlloc(size)
        var stbOk = false
        try {
            java.io.FileInputStream(file).channel.use { ch ->
                while (nativeMem.hasRemaining()) {
                    if (ch.read(nativeMem) < 0) break
                }
            }
            nativeMem.flip()
            MemoryStack.stackPush().use { stack ->
                val x = stack.mallocInt(1)
                val y = stack.mallocInt(1)
                val comp = stack.mallocInt(1)
                val pixels = STBImage.stbi_load_from_memory(nativeMem, x, y, comp, 4)
                if (pixels != null) {
                    stbOk = true
                    try {
                        val w = x[0]
                        val h = y[0]
                        val (dstW, dstH) = scaledDimensions(w, h, maxTextureEdge)
                        val outBuf = if (dstW != w || dstH != h) {
                            downsampleToNativeRgba(pixels, w, h, dstW, dstH)
                        } else {
                            val bytes = w * h * 4
                            MemoryUtil.memAlloc(bytes).also { dst ->
                                MemoryUtil.memCopy(MemoryUtil.memAddress(pixels), MemoryUtil.memAddress(dst), bytes.toLong())
                                dst.position(0)
                                dst.limit(bytes)
                            }
                        }
                        return DecodedBitmap(
                            width = dstW,
                            height = dstH,
                            linearFilter = true,
                            clampToEdge = false,
                            nativeRgba = outBuf,
                            logicalWidth = w,
                            logicalHeight = h
                        )
                    } finally {
                        pixels.clear()
                        STBImage.stbi_image_free(pixels)
                    }
                }
            }
            if (!stbOk) {
                // Fallback to ImageIO using exact bytes from native buffer if STB declined format.
                nativeMem.rewind()
                val fallbackBytes = ByteArray(nativeMem.remaining())
                nativeMem.get(fallbackBytes)
                val img = try {
                    ImageIO.read(ByteArrayInputStream(fallbackBytes))
                } catch (_: Exception) {
                    null
                } ?: return null
                val origW = img.width
                val origH = img.height
                val (dstW, dstH) = scaledDimensions(origW, origH, maxTextureEdge)
                val targetImg = if (dstW != origW || dstH != origH) {
                    val resized = BufferedImage(dstW, dstH, BufferedImage.TYPE_INT_ARGB)
                    val g = resized.createGraphics()
                    g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR)
                    g.drawImage(img, 0, 0, dstW, dstH, null)
                    g.dispose()
                    resized
                } else img
                val tw = targetImg.width
                val th = targetImg.height
                val outBuf = toNativeRgba(targetImg, flipY = true)
                return DecodedBitmap(
                    width = tw,
                    height = th,
                    linearFilter = true,
                    clampToEdge = false,
                    nativeRgba = outBuf,
                    logicalWidth = origW,
                    logicalHeight = origH
                )
            }
        } finally {
            MemoryUtil.memFree(nativeMem)
        }
        return null
    }

    private fun toNativeRgba(image: BufferedImage, flipY: Boolean = true): ByteBuffer {
        val w = image.width
        val h = image.height
        val argbImg = if (image.type == BufferedImage.TYPE_INT_ARGB) image else {
            BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB).also {
                val g = it.createGraphics()
                g.drawImage(image, 0, 0, null)
                g.dispose()
            }
        }
        val pixels = (argbImg.raster.dataBuffer as DataBufferInt).data
        val byteLen = w * h * 4
        val out = MemoryUtil.memAlloc(byteLen)
        var dst = 0
        for (y in 0 until h) {
            val srcY = if (flipY) h - 1 - y else y
            val row = srcY * w
            for (x in 0 until w) {
                val p = pixels[row + x]
                out.put(dst++, ((p ushr 16) and 0xFF).toByte())
                out.put(dst++, ((p ushr 8) and 0xFF).toByte())
                out.put(dst++, (p and 0xFF).toByte())
                out.put(dst++, ((p ushr 24) and 0xFF).toByte())
            }
        }
        out.position(0)
        out.limit(byteLen)
        return out
    }

    private fun resolveCaseInsensitiveCached(
        root: File,
        relativePath: String,
        dirCache: ConcurrentHashMap<File, Map<String, File>>
    ): File? {
        val parts = relativePath.split('/').filter { it.isNotEmpty() && it != "." }
        var current = root
        for (part in parts) {
            val exact = File(current, part)
            if (exact.exists()) {
                current = exact
                continue
            }
            val map = dirCache.computeIfAbsent(current) { dir ->
                val files = dir.listFiles() ?: emptyArray()
                val m = HashMap<String, File>(files.size * 2)
                for (f in files) m[f.name.lowercase()] = f
                m
            }
            current = map[part.lowercase()] ?: return null
        }
        return current
    }

    private fun decodeTextBitmap(rawText: String): DecodedBitmap {
        val text = RICH_TEXT_TAG_REGEX.replace(rawText, "")
        if (text.isBlank()) {
            return DecodedBitmap(1, 1, linearFilter = true, clampToEdge = true, rgba = ByteArray(4))
        }
        val maxW = 960
        val maxH = 540
        val lines = text.replace("\r\n", "\n").split('\n')

        // Measure tight text bounds first so short labels don't allocate 2MB full-canvas bitmaps.
        val probe = BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB)
        val pg = probe.createGraphics()
        var fontSize = 100
        var font = Font("SansSerif", Font.BOLD, fontSize)
        pg.font = font
        var fm = pg.fontMetrics
        var maxLineW = lines.maxOfOrNull { fm.stringWidth(it) } ?: 1
        var totalHeight = lines.size * fm.height
        val scaleW = if (maxLineW > maxW * 0.94f) (maxW * 0.94f) / maxLineW else 1f
        val scaleH = if (totalHeight > maxH * 0.94f) (maxH * 0.94f) / totalHeight else 1f
        val fit = minOf(scaleW, scaleH)
        if (fit < 1f) {
            fontSize = maxOf(14, (fontSize * fit).toInt())
            font = Font("SansSerif", Font.BOLD, fontSize)
            pg.font = font
            fm = pg.fontMetrics
            maxLineW = lines.maxOfOrNull { fm.stringWidth(it) } ?: 1
            totalHeight = lines.size * fm.height
        }
        pg.dispose()

        // Pad symmetrically around text center so quad world center matches 960x540 exactly.
        val w = (maxLineW + 24).coerceIn(16, maxW).let { if (it and 1 != 0) it + 1 else it }
        val h = (totalHeight + 24).coerceIn(16, maxH).let { if (it and 1 != 0) it + 1 else it }
        val img = BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB)
        val g = img.createGraphics()
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        g.color = Color.WHITE
        g.font = font
        val lineH = fm.height
        val startY = (h - lines.size * lineH) / 2 + fm.ascent
        for (i in lines.indices) {
            val line = lines[i]
            val lw = fm.stringWidth(line)
            g.drawString(line, (w - lw) / 2, startY + i * lineH)
        }
        g.dispose()
        return DecodedBitmap(
            width = w,
            height = h,
            linearFilter = true,
            clampToEdge = true,
            rgba = toRgba(img, flipY = true)
        )
    }

    private fun buildDefaultBgTileTexture(device: GfxDevice): com.adoktl.render.gfx.GfxTexture {
        val size = 48
        val img = BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB)
        val g = img.createGraphics()
        g.color = Color(255, 255, 255, 18)
        g.drawRect(0, 0, size - 1, size - 1)
        g.color = Color(255, 255, 255, 8)
        g.drawRect(1, 1, size - 3, size - 3)
        g.dispose()
        return device.createTexture(
            GfxTextureDesc(
                width = size,
                height = size,
                format = GfxTextureFormat.RGBA8,
                clampToEdge = false,
                linearFilter = false
            ),
            toRgba(img, flipY = true)
        )
    }

    private fun loadTrackEdgeTextures(device: GfxDevice): Map<String, com.adoktl.render.gfx.GfxTexture> {
        val text = readResourceText("assets/tile/track-edge.json") ?: return emptyMap()
        val result = LinkedHashMap<String, com.adoktl.render.gfx.GfxTexture>()
        val pattern = Regex("\"([^\"]+)\"\\s*:\\s*\"data:image/png;base64,([^\"]+)\"")
        for (match in pattern.findAll(text)) {
            val key = match.groupValues[1]
            val b64 = match.groupValues[2]
            val image = try {
                val bytes = Base64.getDecoder().decode(b64)
                ImageIO.read(ByteArrayInputStream(bytes))
            } catch (_: Exception) {
                null
            } ?: continue
            result[key] = device.createTexture(
                GfxTextureDesc(
                    image.width,
                    image.height,
                    GfxTextureFormat.RGBA8,
                    clampToEdge = true,
                    linearFilter = key != "basic"
                ),
                toRgba(image, flipY = false)
            )
        }
        return result
    }

    private data class IconAtlasBundle(
        val icons: com.adoktl.render.gfx.GfxTexture?,
        val outlines: com.adoktl.render.gfx.GfxTexture?,
        val cols: Int,
        val rows: Int,
        val iconSize: Float
    )

    private fun loadIconAtlases(device: GfxDevice): IconAtlasBundle {
        val iconsStrip = readPng("assets/tile/tile_icons.png")
            ?: return IconAtlasBundle(buildIconAtlas(device), null, 15, 1, 0.44f)
        val outlinesStrip = readPng("assets/tile/tile_icon_outlines.png")

        val cellW = iconsStrip.width.coerceAtLeast(1)
        val iconSlices = Array(23) { s ->
            val y = s * cellW
            if (y + cellW <= iconsStrip.height) iconsStrip.getSubimage(0, y, cellW, cellW) else null
        }
        val outlineSlices = Array(15) { s ->
            val img = outlinesStrip ?: return@Array null
            val y = s * cellW
            if (y + cellW <= img.height) img.getSubimage(0, y, cellW, cellW) else null
        }

        val cols = 5
        val rows = 5
        val atlasSize = cols * cellW

        fun buildGrid(picker: (slot: Int) -> BufferedImage?, flipCheck: (slot: Int) -> Boolean): com.adoktl.render.gfx.GfxTexture {
            val grid = BufferedImage(atlasSize, atlasSize, BufferedImage.TYPE_INT_ARGB)
            val g = grid.createGraphics()
            g.composite = java.awt.AlphaComposite.Src
            g.color = Color(0, 0, 0, 0)
            g.fillRect(0, 0, atlasSize, atlasSize)
            g.composite = java.awt.AlphaComposite.SrcOver
            for (slot in 0 until 25) {
                val src = picker(slot) ?: continue
                val col = slot % cols
                val row = slot / cols
                val dx = col * cellW
                val dy = row * cellW
                if (flipCheck(slot)) {
                    g.drawImage(src, dx + cellW, dy, dx, dy + cellW, 0, 0, src.width, src.height, null)
                } else {
                    g.drawImage(src, dx, dy, cellW, cellW, null)
                }
            }
            g.dispose()
            return device.createTexture(
                GfxTextureDesc(grid.width, grid.height, GfxTextureFormat.RGBA8, clampToEdge = true, linearFilter = true),
                toRgba(grid)
            )
        }

        // Maps 1-based icon IDs 1..25 (slots 0..24) to ADOUAC TileIcons slices 0..22.
        val iconTex = buildGrid(
            picker = { slot ->
                when (slot + 1) {
                    1 -> iconSlices[14] // End / Portal
                    2 -> iconSlices[0]  // Rabbit
                    3 -> iconSlices[2]  // Snail
                    4 -> iconSlices[3]  // DoubleSnail
                    5, 6 -> iconSlices[5] // TwirlB
                    7, 8 -> iconSlices[4] // TwirlR
                    9 -> iconSlices[7]  // HoldArrowShort
                    10 -> iconSlices[8] // HoldArrowLong
                    11 -> iconSlices[9] // HoldReleaseShort
                    12 -> iconSlices[10] // HoldReleaseLong
                    13 -> iconSlices[11] // MultiPlanetTwo
                    14 -> iconSlices[13] // MultiPlanetThreeLess
                    15 -> iconSlices[12] // MultiPlanetThreeMore
                    16 -> iconSlices[1] // DoubleRabbit
                    17 -> iconSlices[6] // Checkpoint
                    18 -> iconSlices[15] // Rabbit beat-2
                    19 -> iconSlices[16] // DoubleRabbit beat-2
                    20 -> iconSlices[17] // Snail beat-2
                    21 -> iconSlices[18] // DoubleSnail beat-2
                    22 -> iconSlices[19] // Rabbit gray
                    23 -> iconSlices[20] // DoubleRabbit gray
                    24 -> iconSlices[21] // Snail gray
                    25 -> iconSlices[22] // DoubleSnail gray
                    else -> null
                }
            },
            flipCheck = { slot -> (slot + 1) == 6 || (slot + 1) == 8 }
        )

        val outlineTex = outlinesStrip?.let {
            buildGrid(
                picker = { slot ->
                    when (slot + 1) {
                        2, 18 -> outlineSlices[0]
                        3, 20 -> outlineSlices[2]
                        4, 21 -> outlineSlices[3]
                        5, 6 -> outlineSlices[5]
                        7, 8 -> outlineSlices[4]
                        9 -> outlineSlices[7]
                        10 -> outlineSlices[8]
                        11 -> outlineSlices[9]
                        12 -> outlineSlices[10]
                        13 -> outlineSlices[11]
                        14 -> outlineSlices[13]
                        15 -> outlineSlices[12]
                        16, 19 -> outlineSlices[1]
                        17 -> outlineSlices[6]
                        else -> null
                    }
                },
                flipCheck = { slot -> (slot + 1) == 6 || (slot + 1) == 8 }
            )
        }
        return IconAtlasBundle(iconTex, outlineTex, cols, rows, 0.52f)
    }

    private fun buildIconAtlas(device: GfxDevice): com.adoktl.render.gfx.GfxTexture? {
        val images = ArrayList<BufferedImage?>()
        images.add(readPng("assets/events/End.png"))
        images.add(readPng("assets/events/Speed+.png"))
        images.add(readPng("assets/events/Speed-.png"))
        images.add(readPng("assets/events/DoubleSnail.png"))
        images.add(readPng("assets/events/TwirlB1.png"))
        images.add(readPng("assets/events/TwirlB1.png"))
        images.add(readPng("assets/events/TwirlR1.png"))
        images.add(readPng("assets/events/TwirlR1.png"))
        images.add(readJsonImage("assets/dlc/hold_short.json"))
        images.add(readJsonImage("assets/dlc/hold_long.json"))
        images.add(readJsonImage("assets/dlc/release_short.json"))
        images.add(readJsonImage("assets/dlc/release_long.json"))
        images.add(readJsonImage("assets/dlc/planets_2.json"))
        images.add(readJsonImage("assets/dlc/planets_3a.json"))
        images.add(readJsonImage("assets/dlc/planets_3b.json"))

        val size = 128
        val atlas = BufferedImage(size * images.size, size, BufferedImage.TYPE_INT_ARGB)
        val g = atlas.createGraphics()
        g.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION, java.awt.RenderingHints.VALUE_INTERPOLATION_BILINEAR)
        g.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING, java.awt.RenderingHints.VALUE_ANTIALIAS_ON)
        g.composite = java.awt.AlphaComposite.Src
        g.color = java.awt.Color(0, 0, 0, 0)
        g.fillRect(0, 0, atlas.width, atlas.height)
        g.composite = java.awt.AlphaComposite.SrcOver
        for (i in images.indices) {
            val img = images[i] ?: continue
            val scale = minOf(size.toDouble() / img.width, size.toDouble() / img.height) * 0.9
            val w = (img.width * scale).toInt()
            val h = (img.height * scale).toInt()
            val x = i * size + (size - w) / 2
            val y = (size - h) / 2
            if (i == 5 || i == 7) {
                val old = g.transform
                g.translate((x + w / 2).toDouble(), (y + h / 2).toDouble())
                g.scale(1.0, -1.0)
                g.rotate(Math.PI)
                g.drawImage(img, -w / 2, -h / 2, w, h, null)
                g.transform = old
            } else {
                g.drawImage(img, x, y, w, h, null)
            }
        }
        g.dispose()
        return device.createTexture(
            GfxTextureDesc(atlas.width, atlas.height, GfxTextureFormat.RGBA8),
            toRgba(atlas)
        )
    }

    private fun readJsonImage(path: String): BufferedImage? {
        val text = readResourceText(path) ?: return null
        val marker = "base64,"
        val start = text.indexOf(marker)
        if (start < 0) return null
        var end = start + marker.length
        while (end < text.length && text[end] != '"' && text[end] != '\'') end++
        val bytes = try {
            Base64.getDecoder().decode(text.substring(start + marker.length, end))
        } catch (_: Exception) {
            return null
        }
        return ImageIO.read(ByteArrayInputStream(bytes))
    }

    private fun loadPng(device: GfxDevice, path: String, repeat: Boolean = false): com.adoktl.render.gfx.GfxTexture? {
        val image = readPng(path) ?: return null
        return device.createTexture(
            GfxTextureDesc(
                image.width, image.height, GfxTextureFormat.RGBA8,
                clampToEdge = !repeat
            ),
            toRgba(image)
        )
    }

    private fun loadJsonPng(device: GfxDevice, path: String): com.adoktl.render.gfx.GfxTexture? {
        val text = readResourceText(path) ?: return null
        val marker = "base64,"
        val start = text.indexOf(marker)
        if (start < 0) return null
        var end = start + marker.length
        while (end < text.length && text[end] != '"' && text[end] != '\'') end++
        val b64 = text.substring(start + marker.length, end)
        val bytes = try {
            Base64.getDecoder().decode(b64)
        } catch (_: Exception) {
            return null
        }
        val image = ImageIO.read(ByteArrayInputStream(bytes)) ?: return null
        return device.createTexture(
            GfxTextureDesc(image.width, image.height, GfxTextureFormat.RGBA8),
            toRgba(image)
        )
    }

    private fun readPng(path: String): BufferedImage? {
        val extBytes = ResourcePackManager.openAssetBytes(path)
        if (extBytes != null) {
            return ByteArrayInputStream(extBytes).use { ImageIO.read(it) }
        }
        val stream = DesktopAssets::class.java.classLoader.getResourceAsStream(path) ?: return null
        return stream.use { ImageIO.read(it) }
    }

    private fun readResourceText(path: String): String? {
        ResourcePackManager.readTextAsset(path)?.let { return it }
        val stream = DesktopAssets::class.java.classLoader.getResourceAsStream(path) ?: return null
        return stream.use { it.readBytes().toString(Charsets.UTF_8) }
    }

    private fun toRgba(image: BufferedImage, flipY: Boolean = true): ByteArray {
        val width = image.width
        val height = image.height
        val out = ByteArray(width * height * 4)
        val fastBuf = if (image.type == BufferedImage.TYPE_INT_ARGB) {
            (image.raster.dataBuffer as? DataBufferInt)?.data
        } else null
        if (fastBuf != null && fastBuf.size >= width * height) {
            var o = 0
            val ys = if (flipY) (height - 1 downTo 0) else (0 until height)
            for (y in ys) {
                var src = y * width
                for (x in 0 until width) {
                    val argb = fastBuf[src++]
                    out[o++] = ((argb shr 16) and 0xFF).toByte()
                    out[o++] = ((argb shr 8) and 0xFF).toByte()
                    out[o++] = (argb and 0xFF).toByte()
                    out[o++] = ((argb ushr 24) and 0xFF).toByte()
                }
            }
            return out
        }
        val row = IntArray(width)
        var o = 0
        val ys = if (flipY) (height - 1 downTo 0) else (0 until height)
        for (y in ys) {
            image.getRGB(0, y, width, 1, row, 0, width)
            for (x in 0 until width) {
                val argb = row[x]
                out[o++] = ((argb shr 16) and 0xFF).toByte()
                out[o++] = ((argb shr 8) and 0xFF).toByte()
                out[o++] = (argb and 0xFF).toByte()
                out[o++] = ((argb ushr 24) and 0xFF).toByte()
            }
        }
        return out
    }

    private fun tint(source: BufferedImage, color: Int): BufferedImage {
        val width = source.width
        val height = source.height
        val image = BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB)
        val row = IntArray(width)
        var maxDetail = 1f
        for (y in 0 until height) {
            source.getRGB(0, y, width, 1, row, 0, width)
            for (argb in row) {
                val detail = (((argb shr 8) and 0xFF) + (argb and 0xFF)) * 0.5f
                if (detail > maxDetail) maxDetail = detail
            }
        }
        val cr = (color shr 16) and 0xFF
        val cg = (color shr 8) and 0xFF
        val cb = color and 0xFF
        for (y in 0 until height) {
            source.getRGB(0, y, width, 1, row, 0, width)
            for (x in 0 until width) {
                val argb = row[x]
                val detail = (((argb shr 8) and 0xFF) + (argb and 0xFF)) * 0.5f
                val lum = (detail / maxDetail).coerceIn(0f, 1f)
                val r = (cr * lum).toInt()
                val g = (cg * lum).toInt()
                val b = (cb * lum).toInt()
                row[x] = ((argb ushr 24) shl 24) or (r shl 16) or (g shl 8) or b
            }
            image.setRGB(0, y, width, 1, row, 0, width)
        }
        return image
    }
}
