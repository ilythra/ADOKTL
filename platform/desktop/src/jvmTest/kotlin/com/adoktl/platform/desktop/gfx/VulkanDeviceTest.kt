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
import com.adoktl.render.gfx.GfxTextureDesc
import com.adoktl.render.gfx.GfxTextureFormat
import com.adoktl.render.gfx.GfxViewport
import com.adoktl.render.gfx.SceneAssets
import com.adoktl.render.scene.HudOverlayLine
import com.adoktl.render.scene.HudOverlayState
import com.adoktl.render.scene.SceneRenderer
import org.lwjgl.system.MemoryUtil
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class VulkanDeviceTest {

    @Test
    fun headlessVulkanRendersSceneWithFiltersAndDirectTextureUpload() {
        if (!VulkanDevice.isSupportedOnCurrentHost()) return

        val device = VulkanDevice()
        try {
            device.initHeadless()
            assertTrue(device.backendInfo.startsWith("Vulkan"), "Unexpected backendInfo: ${device.backendInfo}")

            val directBuf = MemoryUtil.memAlloc(4 * 4 * 4)
            val directTex = try {
                repeat(16) {
                    directBuf.put(0xFF.toByte()).put(0x80.toByte()).put(0x40.toByte()).put(0xFF.toByte())
                }
                directBuf.flip()
                device.createTextureDirect(
                    GfxTextureDesc(4, 4, GfxTextureFormat.RGBA8_SRGB, generateMipmaps = false, clampToEdge = true, linearFilter = true),
                    directBuf
                )
            } finally {
                MemoryUtil.memFree(directBuf)
            }
            assertEquals(4, directTex.width)
            assertEquals(4, directTex.height)

            val white4x4 = ByteArray(4 * 4 * 4) { 0xFF.toByte() }
            val mipTex = device.createTexture(
                GfxTextureDesc(4, 4, GfxTextureFormat.RGBA8, generateMipmaps = true, clampToEdge = true, linearFilter = true),
                white4x4
            )

            val renderer = SceneRenderer(device)
            renderer.setAssets(
                SceneAssets(
                    tileTexture = directTex,
                    decorationTextures = listOf(directTex),
                    hudFontTexture = mipTex,
                    hudFontCols = 16,
                    hudFontRows = 6,
                    hudCharAspect = 0.6f
                )
            )
            renderer.warmUpFilters(listOf("Grayscale", "LED", "Scanline", "Arcade", "HexagonBlack"))

            val target = device.createRenderTarget(1, 1, withDepth = true, linearFilter = true)
            // First render at 1x1 and leave the RT color texture bound, mirroring the loading-to-play resize transition.
            device.beginFrame(GfxViewport(0, 0, 1, 1), com.adoktl.render.gfx.GfxClearColor(0f, 0f, 0f, 1f))
            device.bindRenderTarget(target, GfxViewport(0, 0, 1, 1), com.adoktl.render.gfx.GfxClearColor(0f, 0f, 0f, 1f))
            device.setUniformTexture("uSourceTex", target.colorTexture, 0)
            device.endFrame()

            // Resize RT (destroys old VkImageView) and immediately render a full frame including FLASH without manually clearing unit 0.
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
                HudOverlayState(visible = true, lines = listOf(HudOverlayLine("120 FPS")))
            )
            renderer.endFrame()

            assertTrue(device.stats.drawCalls >= 4, "Expected multiple Vulkan draw calls, got ${device.stats.drawCalls}")
            assertTrue(device.stats.triangles > 0, "Expected rendered triangles on Vulkan")
            device.releaseUploadScratch()
        } finally {
            device.dispose()
        }
    }
}
