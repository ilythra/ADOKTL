package com.adoktl.android.gfx

import android.app.ActivityManager
import android.content.Context
import android.content.res.AssetManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.net.Uri
import android.util.Base64
import com.adoktl.render.gfx.GfxDevice
import com.adoktl.render.gfx.GfxTexture
import com.adoktl.render.gfx.GfxTextureDesc
import com.adoktl.render.gfx.GfxTextureFormat
import com.adoktl.render.gfx.GlesDevice
import com.adoktl.render.gfx.SceneAssets
import com.adoktl.resources.ResourcePackManager
import java.io.File
import java.io.FileInputStream
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Loads bundled ADOKTL assets from Android APK [AssetManager] and per-level
 * decoration / background textures via [BitmapFactory] into straight RGBA8 buffers
 * matching Desktop OpenGL orientation (`flipY = true`, except `track-edge.json`).
 */
object AndroidAssets {

    private val PLANET_COLORS = intArrayOf(
        0xFF0000, 0x0000FF, 0x4DB300, 0xFFCC00,
        0xB31AFF, 0xFF1AB3, 0xFF661A, 0x1ACCE6
    )

    private val RICH_TEXT_TAG_REGEX = Regex("</?(?:color|size|b|i|material|quad)[^>]*>", RegexOption.IGNORE_CASE)

    fun load(device: GfxDevice, assets: AssetManager): SceneAssets {
        val tile = loadPng(device, assets, "assets/tile/tile_cracks.png", repeat = true)
            ?: loadPng(device, assets, "assets/texture.png", repeat = true)
        val perlin = loadPng(device, assets, "assets/tile/perlin.png", repeat = true)
        val gem = loadPng(device, assets, "assets/tile/gem_floorMesh.png", repeat = false)
        val hold = loadJsonPng(device, assets, "assets/hold/hold_texture.json")
        val floorGlow = loadPng(device, assets, "assets/tile/floor-top-glow.png")
        val red = loadPng(device, assets, "assets/planets/planet_red.png")
        val blue = loadPng(device, assets, "assets/planets/planet_blue.png")

        val planets = LinkedHashMap<Int, GfxTexture>()
        if (red != null) planets[0] = red
        if (blue != null) planets[1] = blue
        val redBitmap = readAssetBitmap(assets, "assets/planets/planet_red.png")
        if (redBitmap != null) {
            try {
                val redW = redBitmap.width
                val redH = redBitmap.height
                val redArgb = IntArray(redW * redH)
                redBitmap.getPixels(redArgb, 0, redW, 0, 0, redW, redH)
                planets[-1] = device.createTexture(
                    GfxTextureDesc(redW, redH, GfxTextureFormat.RGBA8),
                    argbToRgba(tintArgb(redArgb, 0xFFFFFF), redW, redH, flipY = true)
                )
                for (id in 2 until PLANET_COLORS.size) {
                    planets[id] = device.createTexture(
                        GfxTextureDesc(redW, redH, GfxTextureFormat.RGBA8),
                        argbToRgba(tintArgb(redArgb, PLANET_COLORS[id]), redW, redH, flipY = true)
                    )
                }
            } finally {
                redBitmap.recycle()
            }
        }

        val (iconAtlas, iconOutlineAtlas, iconCols, iconRows, iconSize) = loadIconAtlases(device, assets)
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
            trackEdgeTextures = loadTrackEdgeTextures(device, assets),
            defaultBgTileTexture = buildDefaultBgTileTexture(device),
            floorGlowTexture = floorGlow,
            hudFontTexture = buildHudFontAtlas(device),
            hudFontCols = 16,
            hudFontRows = 6,
            hudCharAspect = 48f / 72f
        )
    }

    private fun buildHudFontAtlas(device: GfxDevice): GfxTexture {
        val cols = 16
        val rows = 6
        val cellW = 48
        val cellH = 72
        val w = cols * cellW
        val h = rows * cellH
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFFFFFFF.toInt()
            textSize = 46f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val fm = paint.fontMetrics
        val baselineInCell = (cellH - (fm.descent + fm.ascent)) * 0.5f
        for (idx in 1 until 95) {
            val code = idx + 32
            val ch = code.toChar().toString()
            val col = idx % cols
            val row = idx / cols
            val cx = col * cellW + cellW * 0.5f
            val cy = row * cellH + baselineInCell
            canvas.drawText(ch, cx, cy, paint)
        }
        val rgba = bitmapToRgba(bmp, flipY = false)
        bmp.recycle()
        return device.createTexture(
            GfxTextureDesc(
                width = w,
                height = h,
                format = GfxTextureFormat.RGBA8,
                generateMipmaps = true,
                clampToEdge = true,
                linearFilter = true
            ),
            rgba
        )
    }

    class DecodedBitmap(
        val width: Int,
        val height: Int,
        val linearFilter: Boolean,
        val clampToEdge: Boolean,
        val rgba: ByteArray,
        val logicalWidth: Int = width,
        val logicalHeight: Int = height
    )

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

    fun probeLevelTextures(
        baseDir: String?,
        imagePaths: List<String>,
        texts: List<String>,
        context: Context? = null,
        safImageUris: Map<String, Uri> = emptyMap()
    ): TextureProbeResult {
        val rootDir = baseDir?.takeIf { it.isNotBlank() }?.let { File(it) }
        val dirCache = ConcurrentHashMap<File, Map<String, File>>()
        val probed = arrayOfNulls<TextureProbeItem>(imagePaths.size)
        val probeOne: (Int) -> Unit = { idx ->
            val path = imagePaths[idx]
            val safUri = resolveSafUri(safImageUris, path)
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            if (safUri != null && context != null) {
                try {
                    context.contentResolver.openInputStream(safUri)?.use { input ->
                        BitmapFactory.decodeStream(input, null, opts)
                    }
                } catch (_: Throwable) {}
            } else {
                val file = resolveAssetFile(rootDir, path, dirCache)
                if (file != null) {
                    BitmapFactory.decodeFile(file.absolutePath, opts)
                }
            }
            val w = opts.outWidth
            val h = opts.outHeight
            if (w > 0 && h > 0) {
                probed[idx] = TextureProbeItem(w, h)
            }
        }

        if (imagePaths.size >= 8) {
            val workers = Runtime.getRuntime().availableProcessors().coerceIn(2, 4).coerceAtMost(imagePaths.size)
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
        context: Context,
        probe: TextureProbeResult,
        gpuLimits: GlesDevice.GpuLimitsSnapshot? = GlesDevice.lastKnownGpuLimits
    ): TextureMemoryAssessment {
        val rt = Runtime.getRuntime()
        val usedHeap = (rt.totalMemory() - rt.freeMemory()).coerceAtLeast(0L)
        val freeHeap = (rt.maxMemory() - usedHeap).coerceAtLeast(1L)
        val freeSysRam = queryFreeSystemRamBytes(context)
        val effectiveRam = min(freeHeap, freeSysRam ?: Long.MAX_VALUE).coerceAtLeast(1L)

        if (probe.totalRawBytes <= 0L) {
            return TextureMemoryAssessment(
                needsCompressionPrompt = false,
                estimatedVramBytes = 0L,
                compressedVramBytes = 0L,
                availableVramBytes = null,
                availableRamBytes = effectiveRam,
                targetMaxEdge = 2048,
                exceedsHardwareMaxTextureSize = false
            )
        }
        val glMaxTex = (gpuLimits?.maxTextureSize ?: 4096).coerceAtLeast(1024)
        val exceedsMaxTex = max(probe.maxWidth, probe.maxHeight) > glMaxTex
        val ramTight = (probe.totalRawBytes + probe.maxSingleBytes) > (effectiveRam * 50L) / 100L
        val largeHeuristic = probe.totalRawBytes > 192L * 1024L * 1024L || max(probe.maxWidth, probe.maxHeight) > 4096
        val needsPrompt = exceedsMaxTex || ramTight || largeHeuristic

        var targetEdge = min(2048, glMaxTex)
        var compressedBytes = estimateCompressedBytes(probe, targetEdge)
        for (candidate in intArrayOf(1536, 1024, 768, 512, 384, 256, 192, 128)) {
            val capped = min(candidate, glMaxTex)
            if (compressedBytes <= (effectiveRam * 45L) / 100L) break
            targetEdge = capped
            compressedBytes = estimateCompressedBytes(probe, targetEdge)
        }

        return TextureMemoryAssessment(
            needsCompressionPrompt = needsPrompt,
            estimatedVramBytes = probe.totalRawBytes,
            compressedVramBytes = compressedBytes,
            availableVramBytes = null,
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

    private fun queryFreeSystemRamBytes(context: Context): Long? = try {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val mi = ActivityManager.MemoryInfo()
        am?.getMemoryInfo(mi)
        mi.availMem.takeIf { it > 0L }
    } catch (_: Throwable) {
        null
    }

    fun decodeLevelAssets(
        baseDir: String?,
        imagePaths: List<String>,
        texts: List<String>,
        maxTextureEdge: Int = 0,
        sequentialThresholdBytes: Long = 256L * 1024L * 1024L,
        estimatedRawBytes: Long = 0L,
        context: Context? = null,
        safImageUris: Map<String, Uri> = emptyMap(),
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

        val cores = Runtime.getRuntime().availableProcessors().coerceAtLeast(2)
        val workerCount = if (estimatedRawBytes >= sequentialThresholdBytes && maxTextureEdge <= 0) {
            2.coerceAtMost(total)
        } else {
            cores.coerceIn(2, 4).coerceAtMost(total)
        }
        val worker = {
            while (!isCancelled()) {
                val idx = nextTask.getAndIncrement()
                if (idx >= total) break
                if (idx < imgCount) {
                    decodedImages[idx] = decodeImageFast(
                        baseDir = rootDir,
                        rawPath = imagePaths[idx],
                        dirCache = dirCache,
                        maxTextureEdge = maxTextureEdge,
                        context = context,
                        safImageUris = safImageUris
                    )
                } else {
                    decodedTexts[idx - imgCount] = decodeTextBitmap(texts[idx - imgCount])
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
                try { t.join() } catch (_: InterruptedException) { break }
            }
        }
        onProgress(doneCount.get().coerceAtMost(total), total)
        return DecodedLevelAssets(decodedImages.toMutableList(), decodedTexts.toMutableList())
    }

    class GpuUploadSession(
        private val baseAssets: SceneAssets,
        private val decoded: DecodedLevelAssets
    ) {
        private val decoTex = ArrayList<GfxTexture?>(decoded.images.size)
        private val textTex = ArrayList<GfxTexture?>(decoded.texts.size)
        private var imageCursor = 0
        private var textCursor = 0
        val total: Int get() = decoded.totalCount
        val uploaded: Int get() = imageCursor + textCursor
        val isDone: Boolean get() = imageCursor >= decoded.images.size && textCursor >= decoded.texts.size

        fun uploadStep(device: GfxDevice, maxNanos: Long = 16_000_000L): SceneAssets? {
            val start = System.nanoTime()
            while (imageCursor < decoded.images.size) {
                val idx = imageCursor++
                val bmp = decoded.images[idx]
                decoded.images[idx] = null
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

    private fun uploadBitmap(device: GfxDevice, bmp: DecodedBitmap): GfxTexture =
        device.createTexture(
            GfxTextureDesc(
                width = bmp.width,
                height = bmp.height,
                format = GfxTextureFormat.RGBA8,
                clampToEdge = bmp.clampToEdge,
                linearFilter = bmp.linearFilter,
                logicalWidth = bmp.logicalWidth,
                logicalHeight = bmp.logicalHeight
            ),
            bmp.rgba
        )

    private fun resolveSafUri(safImageUris: Map<String, Uri>, rawPath: String): Uri? {
        if (safImageUris.isEmpty() || rawPath.isBlank()) return null
        safImageUris[rawPath]?.let { return it }
        val norm = rawPath.replace('\\', '/').trim().removePrefix("./")
        return safImageUris[norm]
    }

    private fun decodeImageFast(
        baseDir: File?,
        rawPath: String,
        dirCache: ConcurrentHashMap<File, Map<String, File>>,
        maxTextureEdge: Int,
        context: Context?,
        safImageUris: Map<String, Uri>
    ): DecodedBitmap? {
        val safUri = resolveSafUri(safImageUris, rawPath)
        val file = if (safUri == null) resolveAssetFile(baseDir, rawPath, dirCache) else null
        if (safUri == null && file == null) return null
        if (file != null) {
            val len = file.length()
            if (len <= 0L || len > 256L * 1024L * 1024L) return null
        }

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        if (safUri != null && context != null) {
            try {
                context.contentResolver.openInputStream(safUri)?.use {
                    BitmapFactory.decodeStream(it, null, bounds)
                }
            } catch (_: Throwable) {
                return null
            }
        } else if (file != null) {
            BitmapFactory.decodeFile(file.absolutePath, bounds)
        }
        val origW = bounds.outWidth
        val origH = bounds.outHeight
        if (origW <= 0 || origH <= 0) return null

        var sample = 1
        if (maxTextureEdge > 0) {
            val maxDim = max(origW, origH)
            while ((maxDim / (sample * 2)) >= maxTextureEdge) {
                sample *= 2
            }
        }

        val decodeOpts = BitmapFactory.Options().apply {
            inScaled = false
            inPreferredConfig = Bitmap.Config.ARGB_8888
            inPremultiplied = false
            inSampleSize = sample
        }
        val bmp = try {
            if (safUri != null && context != null) {
                context.contentResolver.openInputStream(safUri)?.use { BitmapFactory.decodeStream(it, null, decodeOpts) }
            } else if (file != null) {
                FileInputStream(file).use { BitmapFactory.decodeStream(it, null, decodeOpts) }
            } else null
        } catch (_: OutOfMemoryError) {
            null
        } catch (_: Exception) {
            null
        } ?: return null

        return try {
            val w = bmp.width
            val h = bmp.height
            val rawRgba = bitmapToRgba(bmp, flipY = true)
            val (dstW, dstH) = scaledDimensions(origW, origH, maxTextureEdge)
            val finalRgba = if (dstW != w || dstH != h) {
                downsampleRgba(rawRgba, w, h, dstW, dstH)
            } else {
                rawRgba
            }
            DecodedBitmap(
                width = if (dstW != w || dstH != h) dstW else w,
                height = if (dstW != w || dstH != h) dstH else h,
                linearFilter = true,
                clampToEdge = false,
                rgba = finalRgba,
                logicalWidth = origW,
                logicalHeight = origH
            )
        } finally {
            bmp.recycle()
        }
    }

    private fun decodeTextBitmap(rawText: String): DecodedBitmap {
        val text = RICH_TEXT_TAG_REGEX.replace(rawText, "")
        if (text.isBlank()) {
            return DecodedBitmap(1, 1, linearFilter = true, clampToEdge = true, rgba = ByteArray(4))
        }
        val maxW = 960
        val maxH = 540
        val lines = text.replace("\r\n", "\n").split('\n')

        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            typeface = Typeface.DEFAULT_BOLD
            textSize = 100f
        }
        var fm = paint.fontMetrics
        var lineH = fm.descent - fm.ascent
        var maxLineW = lines.maxOfOrNull { paint.measureText(it) } ?: 1f
        var totalH = lines.size * lineH
        val scaleW = if (maxLineW > maxW * 0.94f) (maxW * 0.94f) / maxLineW else 1f
        val scaleH = if (totalH > maxH * 0.94f) (maxH * 0.94f) / totalH else 1f
        val fit = min(scaleW, scaleH)
        if (fit < 1f) {
            paint.textSize = max(14f, paint.textSize * fit)
            fm = paint.fontMetrics
            lineH = fm.descent - fm.ascent
            maxLineW = lines.maxOfOrNull { paint.measureText(it) } ?: 1f
            totalH = lines.size * lineH
        }

        val w = (maxLineW.roundToInt() + 24).coerceIn(16, maxW).let { if (it and 1 != 0) it + 1 else it }
        val h = (totalH.roundToInt() + 24).coerceIn(16, maxH).let { if (it and 1 != 0) it + 1 else it }
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        var y = (h - lines.size * lineH) * 0.5f - fm.ascent
        for (line in lines) {
            val lw = paint.measureText(line)
            canvas.drawText(line, (w - lw) * 0.5f, y, paint)
            y += lineH
        }
        val rgba = bitmapToRgba(bmp, flipY = true)
        bmp.recycle()
        return DecodedBitmap(w, h, linearFilter = true, clampToEdge = true, rgba = rgba)
    }

    private fun buildDefaultBgTileTexture(device: GfxDevice): GfxTexture {
        val size = 48
        val rgba = ByteArray(size * size * 4)
        for (y in 0 until size) {
            for (x in 0 until size) {
                val outer = x == 0 || y == 0 || x == size - 1 || y == size - 1
                val inner = !outer && (x == 1 || y == 1 || x == size - 2 || y == size - 2)
                val alpha = when {
                    outer -> 18
                    inner -> 8
                    else -> 0
                }
                if (alpha > 0) {
                    val off = (y * size + x) * 4
                    rgba[off] = 255.toByte()
                    rgba[off + 1] = 255.toByte()
                    rgba[off + 2] = 255.toByte()
                    rgba[off + 3] = alpha.toByte()
                }
            }
        }
        return device.createTexture(
            GfxTextureDesc(
                width = size,
                height = size,
                format = GfxTextureFormat.RGBA8,
                clampToEdge = false,
                linearFilter = false
            ),
            rgba
        )
    }

    private fun loadTrackEdgeTextures(device: GfxDevice, assets: AssetManager): Map<String, GfxTexture> {
        val text = readAssetText(assets, "assets/tile/track-edge.json") ?: return emptyMap()
        val result = LinkedHashMap<String, GfxTexture>()
        val pattern = Regex("\"([^\"]+)\"\\s*:\\s*\"data:image/png;base64,([^\"]+)\"")
        for (match in pattern.findAll(text)) {
            val key = match.groupValues[1]
            val b64 = match.groupValues[2]
            val bmp = try {
                val bytes = Base64.decode(b64, Base64.DEFAULT)
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, straightBitmapOptions())
            } catch (_: Exception) {
                null
            } ?: continue
            try {
                result[key] = device.createTexture(
                    GfxTextureDesc(
                        width = bmp.width,
                        height = bmp.height,
                        format = GfxTextureFormat.RGBA8,
                        clampToEdge = true,
                        linearFilter = key != "basic"
                    ),
                    bitmapToRgba(bmp, flipY = false)
                )
            } finally {
                bmp.recycle()
            }
        }
        return result
    }

    private data class IconAtlasBundle(
        val icons: GfxTexture?,
        val outlines: GfxTexture?,
        val cols: Int,
        val rows: Int,
        val iconSize: Float
    )

    private fun loadIconAtlases(device: GfxDevice, assets: AssetManager): IconAtlasBundle {
        val iconsBmp = readAssetBitmap(assets, "assets/tile/tile_icons.png")
            ?: return IconAtlasBundle(null, null, 5, 5, 0.52f)
        val outlinesBmp = readAssetBitmap(assets, "assets/tile/tile_icon_outlines.png")

        try {
            val cellW = iconsBmp.width.coerceAtLeast(1)
            val iconPx = IntArray(iconsBmp.width * iconsBmp.height)
            iconsBmp.getPixels(iconPx, 0, iconsBmp.width, 0, 0, iconsBmp.width, iconsBmp.height)

            val outlinePx = outlinesBmp?.let { ob ->
                IntArray(ob.width * ob.height).also { arr ->
                    ob.getPixels(arr, 0, ob.width, 0, 0, ob.width, ob.height)
                }
            }
            val outlineW = outlinesBmp?.width ?: 0
            val outlineH = outlinesBmp?.height ?: 0

            val cols = 5
            val rows = 5
            val atlasSize = cols * cellW

            fun buildGrid(
                srcPx: IntArray,
                srcW: Int,
                srcH: Int,
                slicePicker: (slot: Int) -> Int?,
                flipCheck: (slot: Int) -> Boolean
            ): GfxTexture {
                val gridArgb = IntArray(atlasSize * atlasSize)
                for (slot in 0 until 25) {
                    val sliceIdx = slicePicker(slot) ?: continue
                    val syBase = sliceIdx * cellW
                    if (syBase < 0 || syBase + cellW > srcH || cellW > srcW) continue
                    val col = slot % cols
                    val row = slot / cols
                    val dxBase = col * cellW
                    val dyBase = row * cellW
                    val flipX = flipCheck(slot)
                    for (py in 0 until cellW) {
                        val srcRow = (syBase + py) * srcW
                        val dstRow = (dyBase + py) * atlasSize + dxBase
                        if (flipX) {
                            for (px in 0 until cellW) {
                                gridArgb[dstRow + (cellW - 1 - px)] = srcPx[srcRow + px]
                            }
                        } else {
                            System.arraycopy(srcPx, srcRow, gridArgb, dstRow, cellW)
                        }
                    }
                }
                return device.createTexture(
                    GfxTextureDesc(atlasSize, atlasSize, GfxTextureFormat.RGBA8, clampToEdge = true, linearFilter = true),
                    argbToRgba(gridArgb, atlasSize, atlasSize, flipY = true)
                )
            }

            val iconTex = buildGrid(
                srcPx = iconPx,
                srcW = iconsBmp.width,
                srcH = iconsBmp.height,
                slicePicker = { slot ->
                    when (slot + 1) {
                        1 -> 14
                        2 -> 0
                        3 -> 2
                        4 -> 3
                        5, 6 -> 5
                        7, 8 -> 4
                        9 -> 7
                        10 -> 8
                        11 -> 9
                        12 -> 10
                        13 -> 11
                        14 -> 13
                        15 -> 12
                        16 -> 1
                        17 -> 6
                        18 -> 15
                        19 -> 16
                        20 -> 17
                        21 -> 18
                        22 -> 19
                        23 -> 20
                        24 -> 21
                        25 -> 22
                        else -> null
                    }
                },
                flipCheck = { slot -> (slot + 1) == 6 || (slot + 1) == 8 }
            )

            val outlineTex = outlinePx?.let { op ->
                buildGrid(
                    srcPx = op,
                    srcW = outlineW,
                    srcH = outlineH,
                    slicePicker = { slot ->
                        when (slot + 1) {
                            2, 18 -> 0
                            3, 20 -> 2
                            4, 21 -> 3
                            5, 6 -> 5
                            7, 8 -> 4
                            9 -> 7
                            10 -> 8
                            11 -> 9
                            12 -> 10
                            13 -> 11
                            14 -> 13
                            15 -> 12
                            16, 19 -> 1
                            17 -> 6
                            else -> null
                        }
                    },
                    flipCheck = { slot -> (slot + 1) == 6 || (slot + 1) == 8 }
                )
            }
            return IconAtlasBundle(iconTex, outlineTex, cols, rows, 0.52f)
        } finally {
            iconsBmp.recycle()
            outlinesBmp?.recycle()
        }
    }

    private fun loadPng(
        device: GfxDevice,
        assets: AssetManager,
        path: String,
        repeat: Boolean = false
    ): GfxTexture? {
        val bmp = readAssetBitmap(assets, path) ?: return null
        return try {
            device.createTexture(
                GfxTextureDesc(
                    width = bmp.width,
                    height = bmp.height,
                    format = GfxTextureFormat.RGBA8,
                    clampToEdge = !repeat
                ),
                bitmapToRgba(bmp, flipY = true)
            )
        } finally {
            bmp.recycle()
        }
    }

    private fun loadJsonPng(device: GfxDevice, assets: AssetManager, path: String): GfxTexture? {
        val text = readAssetText(assets, path) ?: return null
        val marker = "base64,"
        val start = text.indexOf(marker)
        if (start < 0) return null
        var end = start + marker.length
        while (end < text.length && text[end] != '"' && text[end] != '\'') end++
        val bytes = try {
            Base64.decode(text.substring(start + marker.length, end), Base64.DEFAULT)
        } catch (_: Exception) {
            return null
        }
        val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, straightBitmapOptions()) ?: return null
        return try {
            device.createTexture(
                GfxTextureDesc(bmp.width, bmp.height, GfxTextureFormat.RGBA8),
                bitmapToRgba(bmp, flipY = true)
            )
        } finally {
            bmp.recycle()
        }
    }

    private fun readAssetBitmap(assets: AssetManager, path: String): Bitmap? {
        ResourcePackManager.openAssetBytes(path)?.let { bytes ->
            return try {
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, straightBitmapOptions())
            } catch (_: Exception) {
                null
            }
        }
        return try {
            assets.open(path).use { BitmapFactory.decodeStream(it, null, straightBitmapOptions()) }
        } catch (_: Exception) {
            null
        }
    }

    private fun readAssetText(assets: AssetManager, path: String): String? {
        ResourcePackManager.readTextAsset(path)?.let { return it }
        return try {
            assets.open(path).use { it.readBytes().toString(Charsets.UTF_8) }
        } catch (_: Exception) {
            null
        }
    }

    private fun straightBitmapOptions(): BitmapFactory.Options = BitmapFactory.Options().apply {
        inScaled = false
        inPreferredConfig = Bitmap.Config.ARGB_8888
        inPremultiplied = false
    }

    private fun bitmapToRgba(bmp: Bitmap, flipY: Boolean): ByteArray {
        val w = bmp.width
        val h = bmp.height
        val argb = IntArray(w * h)
        bmp.getPixels(argb, 0, w, 0, 0, w, h)
        return argbToRgba(argb, w, h, flipY)
    }

    private fun argbToRgba(argb: IntArray, width: Int, height: Int, flipY: Boolean): ByteArray {
        val out = ByteArray(width * height * 4)
        var o = 0
        val ys = if (flipY) (height - 1 downTo 0) else (0 until height)
        for (y in ys) {
            var src = y * width
            for (x in 0 until width) {
                val px = argb[src++]
                out[o++] = ((px shr 16) and 0xFF).toByte()
                out[o++] = ((px shr 8) and 0xFF).toByte()
                out[o++] = (px and 0xFF).toByte()
                out[o++] = ((px ushr 24) and 0xFF).toByte()
            }
        }
        return out
    }

    private fun tintArgb(source: IntArray, color: Int): IntArray {
        var maxDetail = 1f
        for (px in source) {
            val detail = (((px shr 8) and 0xFF) + (px and 0xFF)) * 0.5f
            if (detail > maxDetail) maxDetail = detail
        }
        val cr = (color shr 16) and 0xFF
        val cg = (color shr 8) and 0xFF
        val cb = color and 0xFF
        val out = IntArray(source.size)
        for (i in source.indices) {
            val px = source[i]
            val detail = (((px shr 8) and 0xFF) + (px and 0xFF)) * 0.5f
            val lum = (detail / maxDetail).coerceIn(0f, 1f)
            val r = (cr * lum).toInt()
            val g = (cg * lum).toInt()
            val b = (cb * lum).toInt()
            out[i] = ((px ushr 24) shl 24) or (r shl 16) or (g shl 8) or b
        }
        return out
    }

    private fun downsampleRgba(src: ByteArray, srcW: Int, srcH: Int, dstW: Int, dstH: Int): ByteArray {
        val out = ByteArray(dstW * dstH * 4)
        val scaleX = srcW.toDouble() / dstW.toDouble()
        val scaleY = srcH.toDouble() / dstH.toDouble()
        var dstIdx = 0
        for (dy in 0 until dstH) {
            val fy = ((dy + 0.5) * scaleY - 0.5).coerceIn(0.0, (srcH - 1).toDouble())
            val y0 = fy.toInt()
            val y1 = min(srcH - 1, y0 + 1)
            val wy = (fy - y0).toFloat()
            val wy0 = 1f - wy
            val row0 = y0 * srcW * 4
            val row1 = y1 * srcW * 4
            for (dx in 0 until dstW) {
                val fx = ((dx + 0.5) * scaleX - 0.5).coerceIn(0.0, (srcW - 1).toDouble())
                val x0 = fx.toInt()
                val x1 = min(srcW - 1, x0 + 1)
                val wx = (fx - x0).toFloat()
                val wx0 = 1f - wx

                val i00 = row0 + x0 * 4
                val i10 = row0 + x1 * 4
                val i01 = row1 + x0 * 4
                val i11 = row1 + x1 * 4

                val w00 = wx0 * wy0
                val w10 = wx * wy0
                val w01 = wx0 * wy
                val w11 = wx * wy

                for (c in 0 until 4) {
                    val v = (src[i00 + c].toInt() and 0xFF) * w00 +
                        (src[i10 + c].toInt() and 0xFF) * w10 +
                        (src[i01 + c].toInt() and 0xFF) * w01 +
                        (src[i11 + c].toInt() and 0xFF) * w11
                    out[dstIdx++] = v.roundToInt().coerceIn(0, 255).toByte()
                }
            }
        }
        return out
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
            file = if (direct.isAbsolute && direct.exists()) {
                direct
            } else {
                resolveCaseInsensitiveCached(baseDir, norm, dirCache) ?: return null
            }
        }
        return if (file.isFile) file else null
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
}
