package com.adoktl.render.scene

import com.adoktl.play.CameraRenderInfo
import com.adoktl.play.DecorationBlend
import com.adoktl.play.DecorationKind
import com.adoktl.play.DecorationMasking
import com.adoktl.play.DecorationRenderItem
import com.adoktl.play.FloorObjectRender
import com.adoktl.play.FrameSnapshot
import com.adoktl.play.PlayState
import com.adoktl.play.TileRenderInfo
import com.adoktl.render.gfx.GfxBackendType
import com.adoktl.render.gfx.GfxBuffer
import com.adoktl.render.gfx.GfxBufferDesc
import com.adoktl.render.gfx.GfxClearColor
import com.adoktl.render.gfx.GfxDevice
import com.adoktl.render.gfx.GfxPipeline
import com.adoktl.render.gfx.GfxPipelineDesc
import com.adoktl.render.gfx.GfxPipelineKey
import com.adoktl.render.gfx.GfxRenderTarget
import com.adoktl.render.gfx.GfxStats
import com.adoktl.render.gfx.GfxTexture
import com.adoktl.render.gfx.GfxTextureDesc
import com.adoktl.render.gfx.GfxViewport
import com.adoktl.render.gfx.GlFilterShaders
import com.adoktl.render.gfx.GlShaderProfile
import com.adoktl.render.gfx.SceneAssets
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class FilterAndDecorationRenderTest {

    private class ParityRecordingDevice : GfxDevice {
        class Buf(override val sizeBytes: Int) : GfxBuffer
        class Tex(override val width: Int, override val height: Int) : GfxTexture
        class Pipe(override val desc: GfxPipelineDesc, val id: Int) : GfxPipeline
        class Rt(override val width: Int, override val height: Int) : GfxRenderTarget {
            override val colorTexture: GfxTexture = Tex(width, height)
        }

        override val backend: GfxBackendType = GfxBackendType.OPENGL
        override val backendInfo: String = "ParityFake"
        override val stats: GfxStats = GfxStats()

        data class DecoDrawRecord(
            val maskMode: Float,
            val maskCount: Float,
            val maskTextures: Map<Int, GfxTexture>
        )

        val tilePipelines = ArrayList<Pipe>()
        val drawEvents = ArrayList<String>()
        val decoDraws = ArrayList<DecoDrawRecord>()
        private var currentPipe: Pipe? = null
        private var lastInstanceCount = 0
        private var lastMaskMode = 0f
        private var lastMaskCount = 0f
        private val boundMaskTextures = HashMap<Int, GfxTexture>()

        override fun createBuffer(desc: GfxBufferDesc, floatData: FloatArray?, intData: IntArray?): GfxBuffer =
            Buf(desc.sizeBytes)

        override fun updateBuffer(buffer: GfxBuffer, floatData: FloatArray, count: Int) {}
        override fun updateIndexBuffer(buffer: GfxBuffer, intData: IntArray, count: Int) {}
        override fun createTexture(desc: GfxTextureDesc, rgbaPixels: ByteArray): GfxTexture =
            Tex(desc.width, desc.height)

        override fun createPipeline(desc: GfxPipelineDesc): GfxPipeline {
            val pipe = Pipe(desc, tilePipelines.size)
            if (desc.key == GfxPipelineKey.TILE) tilePipelines.add(pipe)
            return pipe
        }

        override fun createFilterPipeline(filterName: String, desc: GfxPipelineDesc): GfxPipeline =
            Pipe(desc, -1)

        override fun createRenderTarget(
            width: Int,
            height: Int,
            withDepth: Boolean,
            linearFilter: Boolean
        ): GfxRenderTarget = Rt(width, height)

        override fun bindRenderTarget(target: GfxRenderTarget?, viewport: GfxViewport?, clear: GfxClearColor?) {}
        override fun beginFrame(viewport: GfxViewport, clear: GfxClearColor) {}
        override fun endFrame() {}
        override fun setCamera(viewProjection: FloatArray) {}
        override fun bindPipeline(pipeline: GfxPipeline) {
            currentPipe = pipeline as Pipe
        }
        override fun bindVertexBuffer(buffer: GfxBuffer) {}
        override fun bindIndexBuffer(buffer: GfxBuffer) {}
        override fun bindInstanceBuffer(buffer: GfxBuffer) {}
        override fun setUniform1f(name: String, value: Float) {
            when (name) {
                "uMaskMode" -> lastMaskMode = value
                "uMaskCount" -> lastMaskCount = value
            }
        }
        override fun setUniform2f(name: String, x: Float, y: Float) {}
        override fun setUniform3f(name: String, x: Float, y: Float, z: Float) {}
        override fun setUniform4f(name: String, x: Float, y: Float, z: Float, w: Float) {}
        override fun setUniformMat4(name: String, value: FloatArray) {}
        override fun setUniformTexture(name: String, texture: GfxTexture, unit: Int) {
            when (name) {
                "uMaskTex0" -> boundMaskTextures[0] = texture
                "uMaskTex1" -> boundMaskTextures[1] = texture
                "uMaskTex2" -> boundMaskTextures[2] = texture
                "uMaskTex3" -> boundMaskTextures[3] = texture
            }
        }
        override fun drawIndexed(indexCount: Int, instanceCount: Int) {
            val pipe = currentPipe ?: return
            lastInstanceCount = instanceCount
            when (pipe.desc.key) {
                GfxPipelineKey.TILE -> {
                    val tag = if (pipe == tilePipelines.firstOrNull()) "TILE" else "OBJ_FLOOR"
                    drawEvents.add("$tag:$instanceCount")
                }
                GfxPipelineKey.DECO -> {
                    drawEvents.add("DECO:$instanceCount")
                    decoDraws.add(DecoDrawRecord(lastMaskMode, lastMaskCount, boundMaskTextures.toMap()))
                }
                else -> Unit
            }
        }
        override fun dispose() {}
    }

    @Test
    fun allFilterShadersCompileForDesktopAndMobileProfilesAndResolveAdvancedNames() {
        for (key in GlFilterShaders.ALL_FILTER_KEYS) {
            val gl330 = GlFilterShaders.fragmentSource(key, GlShaderProfile.GL_330_CORE)
            val gles300 = GlFilterShaders.fragmentSource(key, GlShaderProfile.GLES_300)
            assertTrue(gl330.startsWith("#version 330 core"), "Missing 330 header for $key")
            assertTrue(gles300.startsWith("#version 300 es"), "Missing 300 es header for $key")
            assertTrue(gl330.contains("fragColor"), "Missing fragColor in $key")
            assertTrue(gles300.contains("precision highp float;"), "Missing ES precision in $key")
        }

        val expectedMapped = listOf(
            "CameraFilterPack_TV_Vignetting" to "Vignetting",
            "CameraFilterPack_Colors_Adjust_ColorRGB" to "AdjustColorRGB",
            "CameraFilterPack_Colors_HSV" to "ColorsHSV",
            "CameraFilterPack_Blur_BlurArea" to "BlurArea",
            "CameraFilterPack_Glow_Glow" to "Glow",
            "CameraFilterPack_Distortion_Dream" to "DistortionDream",
            "CameraFilterPack_TV_VcrDistortion" to "VcrDistortion",
            "CameraFilterPack_Oculus_ThermaVision" to "ThermaVision",
            "CameraFilterPack_Edge_Sigmoid" to "EdgeSigmoid"
        )
        for ((filterName, expectedKey) in expectedMapped) {
            val resolved = GlFilterShaders.resolveKey(filterName)
            assertNotEquals("Passthrough", resolved, "$filterName should not fall back to Passthrough")
            assertEquals(expectedKey, resolved)
        }

        val contrastSrc = GlFilterShaders.fragmentSource("Contrast")
        val bcsSrc = GlFilterShaders.fragmentSource("BrightContrastSat")
        assertTrue(!contrastSrc.contains("clamp(uParam0.x, 0.0"), "Contrast must allow negative values for inversion")
        assertTrue(!bcsSrc.contains("clamp(uParam0.z, 0.0"), "BrightContrastSat must allow negative contrast")
    }

    @Test
    fun syncFloorDepthInterleavesAtOwningFloorAndUnmatchedInsideMaskIsSkipped() {
        val device = ParityRecordingDevice()
        val renderer = SceneRenderer(device)
        val dummyTex = ParityRecordingDevice.Tex(64, 64)
        renderer.setAssets(SceneAssets(decorationTextures = listOf(dummyTex)))

        val tiles = (0..2).map { idx ->
            TileRenderInfo(
                index = idx,
                x = idx.toDouble(),
                y = 0.0,
                rotationRad = 0.0,
                scaleX = 1.0,
                scaleY = 1.0,
                opacity = 1.0,
                color = 0xDEBB7B,
                bgColor = 0x000000,
                prevAngle = -180.0,
                angle = 0.0,
                midspin = false,
                trackStyle = "Standard",
                layerZ = 0.9f - idx * 1e-3f
            )
        }

        val syncedFloor1 = DecorationRenderItem(
            id = 0,
            order = 0,
            kind = DecorationKind.Floor,
            imageIndex = -1,
            origImageIndex = -1,
            origWidth = 0f,
            origHeight = 0f,
            textIndex = -1,
            fontName = "Default",
            x = 1.0,
            y = 0.5,
            angleDeg = 0.0,
            scaleX = 1.0,
            scaleY = 1.0,
            tileRepeatX = 1f,
            tileRepeatY = 1f,
            r = 1f, g = 1f, b = 1f, a = 1f,
            depth = 0,
            blend = DecorationBlend.None,
            masking = DecorationMasking.None,
            maskRange = false,
            maskFront = -1,
            maskBack = -1,
            smoothing = true,
            visible = true,
            floorRender = FloorObjectRender(
                angle = 0.0,
                midspin = false,
                style = "Standard",
                color = 0xFFFF0000.toInt(),
                bgColor = 0xFF000000.toInt(),
                iconType = 0,
                iconAngle = 0f,
                iconScale = 1f
            ),
            syncFloorDepth = true,
            rawOpacity = 1f,
            floor = 1
        )

        val unmatchedMaskedFloor = syncedFloor1.copy(
            id = 1,
            order = 1,
            syncFloorDepth = false,
            depth = -1,
            masking = DecorationMasking.VisibleInsideMask
        )
        val unmatchedMaskedImage = DecorationRenderItem(
            id = 2,
            order = 2,
            kind = DecorationKind.Image,
            imageIndex = 0,
            origImageIndex = -1,
            origWidth = 0f,
            origHeight = 0f,
            textIndex = -1,
            fontName = "Default",
            x = 0.0,
            y = 0.0,
            angleDeg = 0.0,
            scaleX = 1.0,
            scaleY = 1.0,
            tileRepeatX = 1f,
            tileRepeatY = 1f,
            r = 1f, g = 1f, b = 1f, a = 1f,
            depth = -2,
            blend = DecorationBlend.None,
            masking = DecorationMasking.VisibleInsideMask,
            maskRange = false,
            maskFront = -1,
            maskBack = -1,
            smoothing = true,
            visible = true
        )

        val snapshot = FrameSnapshot(
            state = PlayState.IDLE,
            timeInLevel = 0.0,
            currentTile = 0,
            totalTiles = tiles.size,
            completedTiles = 0,
            combo = 0,
            maxCombo = 0,
            score = 0,
            judgement = null,
            camera = CameraRenderInfo(0.0, 0.0, 0.0, 100.0, 10.0, 1.0),
            planets = emptyList(),
            trails = emptyMap(),
            tiles = tiles,
            background = 0xFF000000.toInt(),
            hits = emptyList(),
            frontDecorations = listOf(syncedFloor1, unmatchedMaskedFloor, unmatchedMaskedImage),
            decorationMasks = emptyList(),
            progress = 0.0
        )

        renderer.beginFrame(1280, 720, 0xFF000000.toInt())
        renderer.render(snapshot)
        renderer.endFrame()

        // Tiles [2, 1] flush -> synced OBJ_FLOOR on floor 1 draws -> tile [0] draws; unmatched masked decorations draw 0 times.
        assertEquals(listOf("TILE:2", "OBJ_FLOOR:1", "TILE:1"), device.drawEvents)
    }

    @Test
    fun hudFontScalesInsideNarrowLetterboxedViewportWidth() {
        val text = "60 FPS (16.7ms)\nPLAY / AUTO"
        val hud = HudOverlayState(
            visible = true,
            lines = listOf(
                HudOverlayLine(text),
                HudOverlayLine("680.0 BPM", scale = 0.90f),
                HudOverlayLine("Tile 2760/3674", scale = 0.90f)
            )
        )
        val charAspect = 48f / 72f
        val fontH1080 = computeHudFontHeightPx(1920, 1080, hud, charAspect)
        assertTrue(fontH1080 <= 18f, "1080p HUD font should stay compact (<=18px), got $fontH1080")

        val width = 440
        val height = 248
        val fontH = computeHudFontHeightPx(width, height, hud, charAspect)
        val marginX = (fontH * 0.55f).coerceIn(6f, 12f)
        val maxSublineWidth = text.split('\n').maxOf { it.length } * fontH * charAspect * 0.72f
        assertTrue(marginX * 2f + maxSublineWidth <= width.toFloat(), "HUD width ${marginX * 2f + maxSublineWidth} exceeded $width")
    }

    private fun imageDeco(
        id: Int,
        imageIndex: Int,
        x: Double,
        y: Double,
        scaleX: Double,
        scaleY: Double,
        depth: Int = -1,
        masking: DecorationMasking = DecorationMasking.None,
        maskRange: Boolean = false,
        maskFront: Int = -1,
        maskBack: Int = -1,
        a: Float = 1f
    ) = DecorationRenderItem(
        id = id,
        order = id,
        kind = DecorationKind.Image,
        imageIndex = imageIndex,
        origImageIndex = -1,
        origWidth = 0f,
        origHeight = 0f,
        textIndex = -1,
        fontName = "Default",
        x = x,
        y = y,
        angleDeg = 0.0,
        scaleX = scaleX,
        scaleY = scaleY,
        tileRepeatX = 1f,
        tileRepeatY = 1f,
        r = 0f, g = 0f, b = 0f, a = a,
        depth = depth,
        blend = DecorationBlend.None,
        masking = masking,
        maskRange = maskRange,
        maskFront = maskFront,
        maskBack = maskBack,
        smoothing = true,
        visible = true
    )

    @Test
    fun offscreenMasksDoNotEvictVisibleLetterboxMask() {
        val device = ParityRecordingDevice()
        val renderer = SceneRenderer(device)
        val offscreenTex = ParityRecordingDevice.Tex(200, 200)
        val visibleMaskTex = ParityRecordingDevice.Tex(200, 200)
        val coverTex = ParityRecordingDevice.Tex(200, 200)
        renderer.setAssets(SceneAssets(decorationTextures = listOf(offscreenTex, visibleMaskTex, coverTex)))

        val masks = ArrayList<DecorationRenderItem>()
        for (i in 0 until 8) {
            masks.add(imageDeco(id = i, imageIndex = 0, x = 1.22e7, y = 1.22e7, scaleX = 2.77, scaleY = 2.77, masking = DecorationMasking.Mask))
        }
        // Camera-centered mask with opacity 0 and swapped depth bounds (maskFront > maskBack)
        masks.add(
            imageDeco(
                id = 3130,
                imageIndex = 1,
                x = 0.0,
                y = 0.0,
                scaleX = 1000.0,
                scaleY = 15.0,
                masking = DecorationMasking.Mask,
                maskRange = true,
                maskFront = -9990,
                maskBack = -9999,
                a = 0f
            )
        )
        val cover = imageDeco(
            id = 3129,
            imageIndex = 2,
            x = 0.0,
            y = 0.0,
            scaleX = 1000.0,
            scaleY = 1000.0,
            depth = -9999,
            masking = DecorationMasking.VisibleOutsideMask
        )
        val snapshot = FrameSnapshot(
            state = PlayState.PLAYING,
            timeInLevel = 242.0,
            currentTile = 0,
            totalTiles = 1,
            completedTiles = 0,
            combo = 0,
            maxCombo = 0,
            score = 0,
            judgement = null,
            camera = CameraRenderInfo(0.0, 0.0, 0.0, 150.0, 10.0, 1.0),
            planets = emptyList(),
            trails = emptyMap(),
            tiles = emptyList(),
            background = 0xFF000000.toInt(),
            hits = emptyList(),
            frontDecorations = listOf(cover),
            decorationMasks = masks,
            progress = 0.0
        )

        renderer.beginFrame(1280, 720, 0xFF000000.toInt())
        renderer.render(snapshot)
        renderer.endFrame()

        assertEquals(1, device.decoDraws.size)
        val draw = device.decoDraws[0]
        assertEquals(2f, draw.maskMode)
        assertEquals(1f, draw.maskCount)
        assertTrue(draw.maskTextures[0] === visibleMaskTex, "Expected visibleMaskTex in slot 0, got ${draw.maskTextures[0]}")
    }

    @Test
    fun customRangeMaskPrioritizedOverGlobalMasksAndOffscreenInsideMaskSkipped() {
        val device = ParityRecordingDevice()
        val renderer = SceneRenderer(device)
        val globalTex = ParityRecordingDevice.Tex(200, 200)
        val customTex = ParityRecordingDevice.Tex(200, 200)
        val itemTex = ParityRecordingDevice.Tex(200, 200)
        val offscreenTex = ParityRecordingDevice.Tex(200, 200)
        renderer.setAssets(SceneAssets(decorationTextures = listOf(globalTex, customTex, itemTex, offscreenTex)))

        val masks = ArrayList<DecorationRenderItem>()
        for (i in 0 until 4) {
            masks.add(imageDeco(id = i, imageIndex = 0, x = 0.0, y = 0.0, scaleX = 20.0, scaleY = 20.0, masking = DecorationMasking.Mask))
        }
        masks.add(
            imageDeco(
                id = 10,
                imageIndex = 1,
                x = 0.0,
                y = 0.0,
                scaleX = 20.0,
                scaleY = 20.0,
                masking = DecorationMasking.Mask,
                maskRange = true,
                maskFront = -10,
                maskBack = -5
            )
        )
        val targetedItem = imageDeco(
            id = 20,
            imageIndex = 2,
            x = 0.0,
            y = 0.0,
            scaleX = 5.0,
            scaleY = 5.0,
            depth = -8,
            masking = DecorationMasking.VisibleOutsideMask
        )
        val snapshot1 = FrameSnapshot(
            state = PlayState.PLAYING,
            timeInLevel = 10.0,
            currentTile = 0,
            totalTiles = 1,
            completedTiles = 0,
            combo = 0,
            maxCombo = 0,
            score = 0,
            judgement = null,
            camera = CameraRenderInfo(0.0, 0.0, 0.0, 100.0, 10.0, 1.0),
            planets = emptyList(),
            trails = emptyMap(),
            tiles = emptyList(),
            background = 0xFF000000.toInt(),
            hits = emptyList(),
            frontDecorations = listOf(targetedItem),
            decorationMasks = masks,
            progress = 0.0
        )

        renderer.beginFrame(1280, 720, 0xFF000000.toInt())
        renderer.render(snapshot1)
        renderer.endFrame()

        assertEquals(1, device.decoDraws.size)
        val draw = device.decoDraws[0]
        assertEquals(4f, draw.maskCount)
        assertTrue(draw.maskTextures.values.any { it === customTex }, "Expected custom-range mask to be prioritized among the 4 bound masks")

        // Second check: VisibleInsideMask whose only mask is off-screen must be skipped completely.
        device.decoDraws.clear()
        val offscreenOnlyMask = imageDeco(
            id = 30,
            imageIndex = 3,
            x = 1.22e7,
            y = 1.22e7,
            scaleX = 5.0,
            scaleY = 5.0,
            masking = DecorationMasking.Mask
        )
        val insideItem = imageDeco(
            id = 31,
            imageIndex = 2,
            x = 0.0,
            y = 0.0,
            scaleX = 5.0,
            scaleY = 5.0,
            depth = -1,
            masking = DecorationMasking.VisibleInsideMask
        )
        val snapshot2 = snapshot1.copy(
            frontDecorations = listOf(insideItem),
            decorationMasks = listOf(offscreenOnlyMask)
        )
        renderer.beginFrame(1280, 720, 0xFF000000.toInt())
        renderer.render(snapshot2)
        renderer.endFrame()

        assertEquals(0, device.decoDraws.size)
    }
}
