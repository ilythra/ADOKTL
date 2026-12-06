package com.adoktl.platform.desktop.gfx

import com.adoktl.render.gfx.GfxDevice
import com.adoktl.render.gfx.GfxTextureDesc
import com.adoktl.render.gfx.GfxTextureFormat
import com.adoktl.render.gfx.SceneAssets
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.util.Base64
import javax.imageio.ImageIO

/** Loads the original ADOJAS PNG assets bundled into desktop resources. */
object DesktopAssets {

    private val PLANET_COLORS = intArrayOf(
        0xFF0000, 0x0000FF, 0x4DB300, 0xFFCC00,
        0xB31AFF, 0xFF1AB3, 0xFF661A, 0x1ACCE6
    )

    fun load(device: GfxDevice): SceneAssets {
        val tile = loadPng(device, "assets/texture.png", repeat = true)
        val hold = loadJsonPng(device, "assets/hold/hold_texture.json")
        val red = loadPng(device, "assets/planets/planet_red.png")
        val blue = loadPng(device, "assets/planets/planet_blue.png")

        val planets = LinkedHashMap<Int, com.adoktl.render.gfx.GfxTexture>()
        if (red != null) planets[0] = red
        if (blue != null) planets[1] = blue
        if (red != null) {
            val redImage = readPng("assets/planets/planet_red.png")
            if (redImage != null) {
                for (id in 2 until PLANET_COLORS.size) {
                    val tinted = tint(redImage, PLANET_COLORS[id])
                    planets[id] = device.createTexture(
                        GfxTextureDesc(tinted.width, tinted.height, GfxTextureFormat.RGBA8),
                        toRgba(tinted)
                    )
                }
            }
        }
        return SceneAssets(
            tileTexture = tile,
            iconAtlas = buildIconAtlas(device),
            iconAtlasCols = 15,
            iconSize = 0.44f,
            planetTextures = planets,
            holdTexture = hold,
            trackEdgeTextures = loadTrackEdgeTextures(device)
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
                GfxTextureDesc(image.width, image.height, GfxTextureFormat.RGBA8, clampToEdge = true),
                toRgba(image, flipY = false)
            )
        }
        return result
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
        val stream = DesktopAssets::class.java.classLoader.getResourceAsStream(path) ?: return null
        return stream.use { ImageIO.read(it) }
    }

    private fun readResourceText(path: String): String? {
        val stream = DesktopAssets::class.java.classLoader.getResourceAsStream(path) ?: return null
        return stream.use { it.readBytes().toString(Charsets.UTF_8) }
    }

    private fun toRgba(image: BufferedImage, flipY: Boolean = true): ByteArray {
        val width = image.width
        val height = image.height
        val out = ByteArray(width * height * 4)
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
