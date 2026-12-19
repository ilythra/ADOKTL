package com.adoktl.platform.desktop.gfx

import com.adoktl.render.gfx.GfxTexture
import com.adoktl.render.gfx.GfxTextureDesc
import java.nio.ByteBuffer

/**
 * Optional JVM desktop capability for uploading decoded straight-RGBA8 pixels
 * directly from an off-heap [ByteBuffer] without allocating or copying a heap `ByteArray`.
 */
interface DesktopNativeTextureDevice {
    fun createTextureDirect(desc: GfxTextureDesc, rgbaBuffer: ByteBuffer): GfxTexture
}
