package com.adoktl.platform.desktop.gfx

import java.awt.Color
import java.awt.image.BufferedImage
import java.io.File
import java.nio.file.Files
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class DesktopAssetsStbTest {
    @Test
    fun decodeDiskImageFreesNativeStbBufferSafely() {
        val tempDir = Files.createTempDirectory("adoktl-stb-test").toFile()
        try {
            val img = BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB)
            val g = img.createGraphics()
            g.color = Color(255, 128, 64, 255)
            g.fillRect(0, 0, 64, 64)
            g.dispose()
            val names = (0 until 8).map { "sprite_$it.png" }
            for (name in names) {
                ImageIO.write(img, "png", File(tempDir, name))
            }

            val decoded = DesktopAssets.decodeLevelAssets(
                baseDir = tempDir.absolutePath,
                imagePaths = names,
                texts = listOf("Hello <color=#FF0000>World</color>")
            )
            assertEquals(8, decoded.images.size)
            for (bmp in decoded.images) {
                assertNotNull(bmp)
                assertEquals(64, bmp.width)
                assertEquals(64, bmp.height)
            }
            assertEquals(1, decoded.texts.size)
            assertNotNull(decoded.texts[0])
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun probeAndAssessTriggerCompressionOnTightMemoryOrHardwareCap() {
        val tempDir = Files.createTempDirectory("adoktl-probe-test").toFile()
        try {
            val img = BufferedImage(128, 64, BufferedImage.TYPE_INT_ARGB)
            ImageIO.write(img, "png", File(tempDir, "wide.png"))

            val probe = DesktopAssets.probeLevelTextures(
                baseDir = tempDir.absolutePath,
                imagePaths = listOf("wide.png"),
                texts = emptyList()
            )
            assertEquals(1, probe.imageCount)
            assertEquals(128, probe.maxWidth)
            assertEquals(64, probe.maxHeight)
            assertEquals(128L * 64L * 4L, probe.totalRawBytes)

            val generous = DesktopAssets.assessTextureMemory(
                probe = probe,
                gpuMem = GlDevice.GpuMemorySnapshot(
                    maxTextureSize = 8192,
                    dedicatedVramBytes = 8L * 1024L * 1024L * 1024L,
                    availableVramBytes = 4L * 1024L * 1024L * 1024L
                ),
                freeHeapBytes = 2L * 1024L * 1024L * 1024L,
                freeSystemRamBytes = 8L * 1024L * 1024L * 1024L
            )
            assertFalse(generous.needsCompressionPrompt)
            assertFalse(generous.exceedsHardwareMaxTextureSize)

            val overHwCap = DesktopAssets.assessTextureMemory(
                probe = DesktopAssets.TextureProbeResult(
                    imageCount = 1,
                    textCount = 0,
                    items = listOf(DesktopAssets.TextureProbeItem(2048, 1024)),
                    totalRawBytes = 2048L * 1024L * 4L,
                    maxSingleBytes = 2048L * 1024L * 4L,
                    maxWidth = 2048,
                    maxHeight = 1024
                ),
                gpuMem = GlDevice.GpuMemorySnapshot(
                    maxTextureSize = 1024,
                    dedicatedVramBytes = 8L * 1024L * 1024L * 1024L,
                    availableVramBytes = 4L * 1024L * 1024L * 1024L
                ),
                freeHeapBytes = 2L * 1024L * 1024L * 1024L,
                freeSystemRamBytes = 8L * 1024L * 1024L * 1024L
            )
            assertTrue(overHwCap.needsCompressionPrompt)
            assertTrue(overHwCap.exceedsHardwareMaxTextureSize)
            assertEquals(1024, overHwCap.targetMaxEdge)

            val hugeSynthetic = DesktopAssets.TextureProbeResult(
                imageCount = 4,
                textCount = 0,
                items = listOf(
                    DesktopAssets.TextureProbeItem(11809, 11431),
                    DesktopAssets.TextureProbeItem(7386, 7387)
                ),
                totalRawBytes = 758_000_000L,
                maxSingleBytes = 540_000_000L,
                maxWidth = 11809,
                maxHeight = 11431
            )
            val tightVram = DesktopAssets.assessTextureMemory(
                probe = hugeSynthetic,
                gpuMem = GlDevice.GpuMemorySnapshot(
                    maxTextureSize = 8192,
                    dedicatedVramBytes = 2L * 1024L * 1024L * 1024L,
                    availableVramBytes = 256L * 1024L * 1024L
                ),
                freeHeapBytes = 1024L * 1024L * 1024L,
                freeSystemRamBytes = 4L * 1024L * 1024L * 1024L
            )
            assertTrue(tightVram.needsCompressionPrompt)
            assertTrue(tightVram.exceedsHardwareMaxTextureSize)
            assertTrue(tightVram.compressedVramBytes < tightVram.estimatedVramBytes)
            assertTrue(tightVram.targetMaxEdge in 512..2048)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun decodeDiskImageDownsamplesWhilePreservingLogicalDimensions() {
        val tempDir = Files.createTempDirectory("adoktl-downsample-test").toFile()
        try {
            val img = BufferedImage(128, 64, BufferedImage.TYPE_INT_ARGB)
            val g = img.createGraphics()
            g.color = Color(80, 180, 240, 255)
            g.fillRect(0, 0, 128, 64)
            g.dispose()
            ImageIO.write(img, "png", File(tempDir, "bg.png"))

            val decoded = DesktopAssets.decodeLevelAssets(
                baseDir = tempDir.absolutePath,
                imagePaths = listOf("bg.png"),
                texts = emptyList(),
                maxTextureEdge = 64
            )
            val bmp = decoded.images.single()
            assertNotNull(bmp)
            assertEquals(64, bmp.width)
            assertEquals(32, bmp.height)
            assertEquals(128, bmp.logicalWidth)
            assertEquals(64, bmp.logicalHeight)
            assertEquals(64 * 32 * 4, bmp.rgba.size)
        } finally {
            tempDir.deleteRecursively()
        }
    }
}
