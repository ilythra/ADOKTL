package com.adoktl.render.scene

import com.adoktl.play.CameraRenderInfo
import com.adoktl.play.FilterPlane
import com.adoktl.play.FilterRenderSlot
import com.adoktl.play.FilterSlotKind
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
import kotlin.math.roundToInt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SceneRendererTileOrderTest {

    private class RecordingGfxDevice : GfxDevice {
        class FakeBuffer(override val sizeBytes: Int) : GfxBuffer {
            var lastFloats: FloatArray = FloatArray(0)
        }

        class FakeTexture(override val width: Int, override val height: Int) : GfxTexture

        class FakePipeline(override val desc: GfxPipelineDesc) : GfxPipeline

        class FakeRenderTarget(
            override val width: Int,
            override val height: Int,
            val withDepth: Boolean
        ) : GfxRenderTarget {
            override val colorTexture: GfxTexture = FakeTexture(width, height)
        }

        data class TileDrawCall(
            val instanceXs: List<Float>,
            val boundTargetWithDepth: Boolean?
        )

        override val backend: GfxBackendType = GfxBackendType.OPENGL
        override val backendInfo: String = "FakeRecording"
        override val stats: GfxStats = GfxStats()

        val createdPipelines = ArrayList<GfxPipelineDesc>()
        val tileDraws = ArrayList<TileDrawCall>()

        private var currentPipeline: GfxPipeline? = null
        private var currentInstanceBuffer: FakeBuffer? = null
        private var currentRenderTarget: FakeRenderTarget? = null

        override fun createBuffer(desc: GfxBufferDesc, floatData: FloatArray?, intData: IntArray?): GfxBuffer =
            FakeBuffer(desc.sizeBytes).apply {
                if (floatData != null) lastFloats = floatData.copyOf()
            }

        override fun updateBuffer(buffer: GfxBuffer, floatData: FloatArray, count: Int) {
            (buffer as FakeBuffer).lastFloats = floatData.copyOf(count)
        }

        override fun updateIndexBuffer(buffer: GfxBuffer, intData: IntArray, count: Int) {}

        override fun createTexture(desc: GfxTextureDesc, rgbaPixels: ByteArray): GfxTexture =
            FakeTexture(desc.width, desc.height)

        override fun createPipeline(desc: GfxPipelineDesc): GfxPipeline {
            createdPipelines.add(desc)
            return FakePipeline(desc)
        }

        override fun createFilterPipeline(filterName: String, desc: GfxPipelineDesc): GfxPipeline {
            createdPipelines.add(desc)
            return FakePipeline(desc)
        }

        override fun createRenderTarget(
            width: Int,
            height: Int,
            withDepth: Boolean,
            linearFilter: Boolean
        ): GfxRenderTarget = FakeRenderTarget(width, height, withDepth)

        override fun bindRenderTarget(target: GfxRenderTarget?, viewport: GfxViewport?, clear: GfxClearColor?) {
            currentRenderTarget = target as? FakeRenderTarget
        }

        override fun beginFrame(viewport: GfxViewport, clear: GfxClearColor) {}
        override fun endFrame() {}
        override fun setCamera(viewProjection: FloatArray) {}

        override fun bindPipeline(pipeline: GfxPipeline) {
            currentPipeline = pipeline
        }

        override fun bindVertexBuffer(buffer: GfxBuffer) {}
        override fun bindIndexBuffer(buffer: GfxBuffer) {}

        override fun bindInstanceBuffer(buffer: GfxBuffer) {
            currentInstanceBuffer = buffer as FakeBuffer
        }

        override fun setUniform1f(name: String, value: Float) {}
        override fun setUniform2f(name: String, x: Float, y: Float) {}
        override fun setUniform3f(name: String, x: Float, y: Float, z: Float) {}
        override fun setUniform4f(name: String, x: Float, y: Float, z: Float, w: Float) {}
        override fun setUniformMat4(name: String, value: FloatArray) {}
        override fun setUniformTexture(name: String, texture: GfxTexture, unit: Int) {}

        override fun drawIndexed(indexCount: Int, instanceCount: Int) {
            if (currentPipeline?.desc?.key != GfxPipelineKey.TILE) return
            val buf = currentInstanceBuffer ?: return
            val xs = ArrayList<Float>(instanceCount)
            for (i in 0 until instanceCount) {
                xs.add(buf.lastFloats[i * 27 + 12])
            }
            tileDraws.add(TileDrawCall(xs, currentRenderTarget?.withDepth))
        }

        override fun dispose() {}
    }

    private fun tile(
        index: Int,
        prevAngle: Double,
        angle: Double,
        opacity: Double = 1.0,
        style: String = "Standard"
    ): TileRenderInfo = TileRenderInfo(
        index = index,
        x = index * 0.1,
        y = 0.0,
        rotationRad = 0.0,
        scaleX = 1.0,
        scaleY = 1.0,
        opacity = opacity,
        color = 0xDEBB7B,
        bgColor = 0x000000,
        prevAngle = prevAngle,
        angle = angle,
        midspin = false,
        trackStyle = style,
        layerZ = 0.9f - index * 1e-3f
    )

    private fun snapshotOf(
        tiles: List<TileRenderInfo>,
        bgFilters: List<FilterRenderSlot> = emptyList()
    ): FrameSnapshot = FrameSnapshot(
        state = PlayState.IDLE,
        timeInLevel = 0.0,
        currentTile = 0,
        totalTiles = tiles.size,
        completedTiles = 0,
        combo = 0,
        maxCombo = 0,
        score = 0,
        judgement = null,
        camera = CameraRenderInfo(
            x = 0.0,
            y = 0.0,
            rotationDeg = 0.0,
            zoom = 100.0,
            baseFrustumSize = 10.0,
            pulse = 1.0
        ),
        planets = emptyList(),
        trails = emptyMap(),
        tiles = tiles,
        background = 0xFF000000.toInt(),
        hits = emptyList(),
        backgroundFilters = bgFilters,
        progress = 0.0
    )

    @Test
    fun tilePipelineUsesPaintersOrderWithoutDepthWrites() {
        val device = RecordingGfxDevice()
        SceneRenderer(device)
        val tilePipelines = device.createdPipelines.filter { it.key == GfxPipelineKey.TILE }
        assertTrue(tilePipelines.isNotEmpty())
        for (p in tilePipelines) {
            assertFalse(p.depthTest, "Tiles must rely on descending painter's order, not depthTest")
            assertFalse(p.depthWrite, "Translucent tiles must not depth-write and cull tiles behind them")
        }
    }

    @Test
    fun interleavedShapesPreserveStrictDescendingTileIndexAcrossDraws() {
        val device = RecordingGfxDevice()
        val renderer = SceneRenderer(device)
        val tiles = listOf(
            tile(0, prevAngle = -180.0, angle = 0.0),
            tile(1, prevAngle = 0.0, angle = 0.0, opacity = 0.45),
            tile(2, prevAngle = 0.0, angle = 0.0, opacity = 0.45),
            tile(3, prevAngle = 0.0, angle = 90.0),
            tile(4, prevAngle = 0.0, angle = 0.0)
        )

        renderer.beginFrame(1280, 720, 0xFF000000.toInt())
        renderer.render(snapshotOf(tiles))
        renderer.endFrame()

        // Must emit 4 draws in descending order: [4], [3], [2, 1], [0] (never merging 4 with 2..1).
        assertEquals(4, device.tileDraws.size)
        val drawnOrder = device.tileDraws.flatMap { draw -> draw.instanceXs.map { (it * 10f).roundToInt() } }
        assertEquals(listOf(4, 3, 2, 1, 0), drawnOrder)
        assertEquals(listOf(2, 1), device.tileDraws[2].instanceXs.map { (it * 10f).roundToInt() })
    }

    @Test
    fun unsortedTilesAndBackgroundFilterRenderStillDrawStrictlyBackToFront() {
        val device = RecordingGfxDevice()
        val renderer = SceneRenderer(device)
        val unsorted = listOf(
            tile(2, prevAngle = 0.0, angle = 90.0),
            tile(5, prevAngle = 0.0, angle = 0.0),
            tile(0, prevAngle = -180.0, angle = 0.0),
            tile(4, prevAngle = 0.0, angle = 0.0),
            tile(1, prevAngle = 0.0, angle = 0.0)
        )
        val bgFilter = listOf(
            FilterRenderSlot(
                name = "Grayscale",
                kind = FilterSlotKind.Filter,
                plane = FilterPlane.Background,
                intensity = 1f,
                timeX = 0f
            )
        )

        renderer.beginFrame(1280, 720, 0xFF000000.toInt())
        renderer.render(snapshotOf(unsorted, bgFilters = bgFilter))
        renderer.endFrame()

        // Renders cleanly onto depthless pingTarget in strict descending order [5, 4, 2, 1, 0].
        assertTrue(device.tileDraws.all { it.boundTargetWithDepth == false })
        val drawnOrder = device.tileDraws.flatMap { draw -> draw.instanceXs.map { (it * 10f).roundToInt() } }
        assertEquals(listOf(5, 4, 2, 1, 0), drawnOrder)
    }
}
