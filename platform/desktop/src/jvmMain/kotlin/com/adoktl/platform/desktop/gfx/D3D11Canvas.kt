package com.adoktl.platform.desktop.gfx

import org.lwjgl.system.jawt.JAWT
import org.lwjgl.system.jawt.JAWTFunctions
import org.lwjgl.system.jawt.JAWTWin32DrawingSurfaceInfo
import java.awt.Canvas
import kotlin.math.roundToInt

/**
 * Lightweight AWT [Canvas] that acquires its native Win32 `HWND` through LWJGL JAWT
 * and hosts a single-threaded [D3D11Device] swapchain rendered from `ADOKTL-Render`.
 */
class D3D11Canvas(
    private val onInit: (device: D3D11Device) -> Unit,
    private val onPaint: (widthPx: Int, heightPx: Int) -> Unit,
    private val onDispose: () -> Unit,
    private val onInitFailed: (Throwable) -> Unit = {}
) : Canvas() {

    private var d3dDevice: D3D11Device? = null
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

        var dev = d3dDevice
        if (dev == null) {
            val hwnd = acquireHwnd()
            if (hwnd == 0L) return
            try {
                dev = D3D11Device().apply { initForWindow(hwnd, w, h) }
                d3dDevice = dev
                onInit(dev)
            } catch (t: Throwable) {
                initFailed = true
                d3dDevice?.dispose()
                d3dDevice = null
                onInitFailed(t)
                return
            }
        }
        onPaint(w, h)
    }

    fun disposeD3D11() {
        val dev = d3dDevice
        d3dDevice = null
        if (dev != null) {
            onDispose()
            dev.dispose()
        }
    }

    private fun acquireHwnd(): Long {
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
}
