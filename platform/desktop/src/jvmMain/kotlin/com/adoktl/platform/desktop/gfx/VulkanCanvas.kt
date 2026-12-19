package com.adoktl.platform.desktop.gfx

import org.lwjgl.system.jawt.JAWT
import org.lwjgl.system.jawt.JAWTFunctions
import org.lwjgl.system.jawt.JAWTWin32DrawingSurfaceInfo
import org.lwjgl.system.jawt.JAWTX11DrawingSurfaceInfo
import java.awt.Canvas
import kotlin.math.roundToInt

/**
 * Lightweight AWT [Canvas] acquiring its native window handle through LWJGL JAWT
 * (Win32 `HWND` on Windows, X11 `Display`/`Drawable` on Linux) and hosting a
 * single-threaded [VulkanDevice] rendered from `ADOKTL-Render`.
 */
class VulkanCanvas(
    private val onInit: (device: VulkanDevice) -> Unit,
    private val onPaint: (widthPx: Int, heightPx: Int) -> Unit,
    private val onDispose: () -> Unit,
    private val onInitFailed: (Throwable) -> Unit = {}
) : Canvas() {

    private var vkDevice: VulkanDevice? = null
    private var initFailed = false

    val framebufferWidth: Int
        get() {
            val sx = graphicsConfiguration?.defaultTransform?.scaleX ?: 1.0
            return (width * sx).roundToInt().coerceAtLeast(1)
        }

    val framebufferHeight: Int
        get() {
            val sy = graphicsConfiguration?.defaultTransform?.scaleY ?: 1.0
            return (height * sy).roundToInt().coerceAtLeast(1)
        }

    fun renderFrame() {
        if (!isDisplayable || initFailed) return
        val w = framebufferWidth
        val h = framebufferHeight
        if (w <= 0 || h <= 0) return

        var dev = vkDevice
        if (dev == null) {
            val isWin = System.getProperty("os.name", "").contains("Windows", ignoreCase = true)
            val isLinux = System.getProperty("os.name", "").contains("Linux", ignoreCase = true)
            if (!isWin && !isLinux) {
                val err = UnsupportedOperationException("Vulkan AWT surface is supported on Windows/X11")
                initFailed = true
                onInitFailed(err)
                return
            }
            try {
                dev = if (isWin) {
                    val hwnd = acquireWin32Hwnd()
                    if (hwnd == 0L) return
                    VulkanDevice().apply { initForWin32Window(hwnd, w, h) }
                } else {
                    val (dpy, drawable) = acquireX11Surface() ?: return
                    VulkanDevice().apply { initForXlibWindow(dpy, drawable, w, h) }
                }
                vkDevice = dev
                onInit(dev)
            } catch (t: Throwable) {
                initFailed = true
                vkDevice?.dispose()
                vkDevice = null
                onInitFailed(t)
                return
            }
        }
        onPaint(w, h)
    }

    fun disposeVulkan() {
        val dev = vkDevice
        vkDevice = null
        if (dev != null) {
            onDispose()
            dev.dispose()
        }
    }

    private fun acquireWin32Hwnd(): Long {
        val awt = JAWT.calloc()
        awt.version(JAWTFunctions.JAWT_VERSION_1_4)
        if (!JAWTFunctions.JAWT_GetAWT(awt)) {
            awt.free()
            return 0L
        }
        val ds = JAWTFunctions.JAWT_GetDrawingSurface(this, awt.GetDrawingSurface())
        if (ds == null) {
            awt.free()
            return 0L
        }
        return try {
            val lock = JAWTFunctions.JAWT_DrawingSurface_Lock(ds, ds.Lock())
            if ((lock and JAWTFunctions.JAWT_LOCK_ERROR) != 0) return 0L
            try {
                val dsi = JAWTFunctions.JAWT_DrawingSurface_GetDrawingSurfaceInfo(ds, ds.GetDrawingSurfaceInfo())
                    ?: return 0L
                try {
                    val win32 = JAWTWin32DrawingSurfaceInfo.create(dsi.platformInfo())
                    win32.hwnd()
                } finally {
                    JAWTFunctions.JAWT_DrawingSurface_FreeDrawingSurfaceInfo(dsi, ds.FreeDrawingSurfaceInfo())
                }
            } finally {
                JAWTFunctions.JAWT_DrawingSurface_Unlock(ds, ds.Unlock())
            }
        } finally {
            JAWTFunctions.JAWT_FreeDrawingSurface(ds, awt.FreeDrawingSurface())
            awt.free()
        }
    }

    private fun acquireX11Surface(): Pair<Long, Long>? {
        val awt = JAWT.calloc()
        awt.version(JAWTFunctions.JAWT_VERSION_1_4)
        if (!JAWTFunctions.JAWT_GetAWT(awt)) {
            awt.free()
            return null
        }
        val ds = JAWTFunctions.JAWT_GetDrawingSurface(this, awt.GetDrawingSurface())
        if (ds == null) {
            awt.free()
            return null
        }
        return try {
            val lock = JAWTFunctions.JAWT_DrawingSurface_Lock(ds, ds.Lock())
            if ((lock and JAWTFunctions.JAWT_LOCK_ERROR) != 0) return null
            try {
                val dsi = JAWTFunctions.JAWT_DrawingSurface_GetDrawingSurfaceInfo(ds, ds.GetDrawingSurfaceInfo())
                    ?: return null
                try {
                    val x11 = JAWTX11DrawingSurfaceInfo.create(dsi.platformInfo())
                    val dpy = x11.display()
                    val drawable = x11.drawable()
                    if (dpy == 0L || drawable == 0L) null else dpy to drawable
                } finally {
                    JAWTFunctions.JAWT_DrawingSurface_FreeDrawingSurfaceInfo(dsi, ds.FreeDrawingSurfaceInfo())
                }
            } finally {
                JAWTFunctions.JAWT_DrawingSurface_Unlock(ds, ds.Unlock())
            }
        } finally {
            JAWTFunctions.JAWT_FreeDrawingSurface(ds, awt.FreeDrawingSurface())
            awt.free()
        }
    }
}
