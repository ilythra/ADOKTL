package com.adoktl.platform.desktop.gfx

import com.adoktl.play.CameraRenderInfo
import com.adoktl.play.DecorationBlend
import com.adoktl.play.DecorationKind
import com.adoktl.play.DecorationMasking
import com.adoktl.play.DecorationRenderItem
import com.adoktl.play.FilterPlane
import com.adoktl.play.FilterRenderSlot
import com.adoktl.play.FilterSlotKind
import com.adoktl.play.FrameSnapshot
import com.adoktl.play.PlanetState
import com.adoktl.play.PlayState
import com.adoktl.play.TileRenderInfo
import com.adoktl.render.gfx.GfxPipelineKey
import com.adoktl.render.gfx.GfxTextureDesc
import com.adoktl.render.gfx.GfxTextureFormat
import com.adoktl.render.gfx.GfxViewport
import com.adoktl.render.gfx.GlFilterShaders
import com.adoktl.render.gfx.HlslFilterShaders
import com.adoktl.render.gfx.HlslShaders
import com.adoktl.render.gfx.SceneAssets
import com.adoktl.render.scene.HudOverlayLine
import com.adoktl.render.scene.HudOverlayState
import com.adoktl.render.scene.SceneRenderer
import kotlin.test.Test
import kotlin.test.assertTrue

class D3D11DeviceTest {

    @Test
    fun allCoreAndFilterHlslShadersCompileViaD3DCompiler() {
        if (!D3D11Device.isSupportedOnCurrentHost()) return

        for (key in GfxPipelineKey.entries) {
            val (vs, ps) = HlslShaders.shaderSources(key)
            val vsBc = D3D11Native.compileHlsl(vs, "VSMain", "vs_5_0")
            val psBc = D3D11Native.compileHlsl(ps, "PSMain", "ps_5_0")
            assertTrue(vsBc.isNotEmpty(), "Empty VS bytecode for $key")
            assertTrue(psBc.isNotEmpty(), "Empty PS bytecode for $key")
        }

        val filterVsBc = D3D11Native.compileHlsl(HlslShaders.filterVertexSource(), "VSMain", "vs_5_0")
        assertTrue(filterVsBc.isNotEmpty(), "Empty filter VS bytecode")

        for (filterKey in GlFilterShaders.ALL_FILTER_KEYS) {
            val ps = HlslFilterShaders.fragmentSource(filterKey)
            val psBc = D3D11Native.compileHlsl(ps, "PSMain", "ps_5_0")
            assertTrue(psBc.isNotEmpty(), "Empty filter PS bytecode for $filterKey")
        }
    }

    @Test
    fun sceneRendererRendersTilesDecosPlanetsTrailHudAndFilterOnHeadlessD3D11() {
        if (!D3D11Device.isSupportedOnCurrentHost()) return

        val device = D3D11Device()
        try {
            device.initHeadless()
            val renderer = SceneRenderer(device)

            val white4x4 = ByteArray(4 * 4 * 4) { 0xFF.toByte() }
            val srgbTex = device.createTexture(
                GfxTextureDesc(4, 4, GfxTextureFormat.RGBA8_SRGB, generateMipmaps = false, clampToEdge = true, linearFilter = true),
                white4x4
            )
            val mipTex = device.createTexture(
                GfxTextureDesc(4, 4, GfxTextureFormat.RGBA8, generateMipmaps = true, clampToEdge = true, linearFilter = true),
                white4x4
            )
            renderer.setAssets(
                SceneAssets(
                    tileTexture = srgbTex,
                    decorationTextures = listOf(srgbTex),
                    hudFontTexture = mipTex,
                    hudFontCols = 16,
                    hudFontRows = 6,
                    hudCharAspect = 0.6f
                )
            )
            renderer.warmUpFilters(listOf("Grayscale", "LED", "Scanline", "Arcade", "HexagonBlack"))

            val target = device.createRenderTarget(320, 180, withDepth = true, linearFilter = true)
            val resized = device.resizeRenderTarget(target, 640, 360)
            device.bindRenderTarget(resized, GfxViewport(0, 0, 640, 360), null)

            val snap = FrameSnapshot(
                state = PlayState.PLAYING,
                timeInLevel = 1.0,
                currentTile = 0,
                totalTiles = 2,
                completedTiles = 0,
                combo = 0,
                maxCombo = 0,
                score = 0,
                judgement = null,
                camera = CameraRenderInfo(x = 0.0, y = 0.0, rotationDeg = 0.0, zoom = 100.0, baseFrustumSize = 6.0, pulse = 1.0),
                planets = listOf(
                    PlanetState(id = 0, x = 0.0, y = 0.0, moving = false),
                    PlanetState(id = 1, x = 1.0, y = 0.0, moving = true)
                ),
                trails = mapOf(
                    1 to doubleArrayOf(0.0, 0.5, 0.3, 0.4, 0.6, 0.2, 1.0, 0.0)
                ),
                tiles = listOf(
                    TileRenderInfo(
                        index = 0, x = 0.0, y = 0.0, rotationRad = 0.0, scaleX = 1.0, scaleY = 1.0,
                        opacity = 1.0, color = 0xFFDDDDDD.toInt(), bgColor = 0xFF444444.toInt(),
                        prevAngle = -180.0, angle = 0.0, midspin = false, trackStyle = "Standard"
                    ),
                    TileRenderInfo(
                        index = 1, x = 1.0, y = 0.0, rotationRad = 0.0, scaleX = 1.0, scaleY = 1.0,
                        opacity = 1.0, color = 0xFFDDDDDD.toInt(), bgColor = 0xFF444444.toInt(),
                        prevAngle = -180.0, angle = 0.0, midspin = false, trackStyle = "Standard"
                    )
                ),
                background = 0xFF101820.toInt(),
                hits = emptyList(),
                backDecorations = listOf(
                    DecorationRenderItem(
                        id = 1,
                        order = 0,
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
                        r = 1f, g = 0.5f, b = 0.5f, a = 0.8f,
                        depth = 0,
                        blend = DecorationBlend.None,
                        masking = DecorationMasking.None,
                        maskRange = false,
                        maskFront = -1,
                        maskBack = -1,
                        smoothing = true,
                        visible = true
                    )
                ),
                foregroundFilters = listOf(
                    FilterRenderSlot(
                        name = "Scanline",
                        kind = FilterSlotKind.Filter,
                        plane = FilterPlane.Foreground,
                        intensity = 0.5f,
                        timeX = 1.0f
                    )
                ),
                progress = 0.0
            )

            renderer.beginFrame(640, 360, 0xFF101820.toInt())
            renderer.render(snap)
            renderer.renderHudOverlay(
                HudOverlayState(visible = true, lines = listOf(HudOverlayLine("60 FPS")))
            )
            renderer.endFrame()

            assertTrue(device.stats.drawCalls >= 4, "Expected multiple D3D11 draw calls, got ${device.stats.drawCalls}")
            assertTrue(device.stats.triangles > 0, "Expected rendered triangles on D3D11")
        } finally {
            device.dispose()
        }
    }
}
