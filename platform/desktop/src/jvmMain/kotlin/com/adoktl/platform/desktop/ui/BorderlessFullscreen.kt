package com.adoktl.platform.desktop.ui

import org.lwjgl.system.MemoryStack
import org.lwjgl.system.jawt.JAWT
import org.lwjgl.system.jawt.JAWTFunctions
import org.lwjgl.system.jawt.JAWTWin32DrawingSurfaceInfo
import org.lwjgl.system.windows.MONITORINFOEX
import org.lwjgl.system.windows.RECT
import org.lwjgl.system.windows.User32
import java.awt.BasicStroke
import java.awt.Color
import java.awt.Cursor
import java.awt.Frame
import java.awt.Graphics
import java.awt.Graphics2D
import java.awt.GraphicsDevice
import java.awt.Rectangle
import java.awt.RenderingHints
import java.awt.event.MouseAdapter
import java.awt.event.MouseEvent
import java.awt.geom.RoundRectangle2D
import javax.swing.JPanel
import javax.swing.JWindow
import javax.swing.SwingUtilities
import javax.swing.Timer

/**
 * Non-exclusive borderless fullscreen helper for Desktop AWT/Compose windows.
 *
 * On Windows, strips window chrome temporarily via Win32 `GWL_STYLE`, covers the exact
 * physical monitor bounds (including taskbar), pulses `HWND_TOPMOST` once so the window rises
 * to the top layer (`置于顶层（仅一次）`), then reverts to `HWND_NOTOPMOST` so Alt-Tab works.
 * Renders a lightweight owned [JWindow] exit-fullscreen button at the top-right corner so it
 * floats reliably above heavyweight AWT/OpenGL surfaces.
 */
class BorderlessFullscreenController(
    private val onExitClicked: () -> Unit
) {
    private val isWindows = System.getProperty("os.name")
        ?.contains("Windows", ignoreCase = true) == true

    private var savedExtendedState: Int = Frame.NORMAL
    private var savedFloatingBounds: Rectangle? = null
    private var savedWinRect: Rectangle? = null
    private var savedNormalWinRect: Rectangle? = null
    private var savedWinStyle: Long = 0L
    private var savedFrameBackground: Color? = null
    private var activeHwnd: Long = 0L
    private var topmostResetTimer: Timer? = null
    private var delayedEnterTimer: Timer? = null
    @Volatile var exitTooltip: String = "F11 / Esc"
    private var exitOverlay: JWindow? = null
    private var exitPanel: JPanel? = null
    private var overlayHovered: Boolean = false

    fun enter(frame: Frame, envTopmost: Boolean, onApplied: () -> Unit) {
        topmostResetTimer?.stop()
        topmostResetTimer = null
        delayedEnterTimer?.stop()
        delayedEnterTimer = null

        savedExtendedState = frame.extendedState
        if (savedExtendedState == Frame.NORMAL) {
            savedFloatingBounds = frame.bounds
        } else {
            savedFloatingBounds = null
        }
        savedFrameBackground = frame.background
        frame.background = Color.BLACK
        (frame as? javax.swing.JFrame)?.contentPane?.background = Color.BLACK

        val hwnd = if (isWindows) resolveHwnd(frame) else 0L
        if (isWindows && hwnd != 0L) {
            activeHwnd = hwnd
            savedWinRect = readWin32Rect(hwnd)
            savedNormalWinRect = null
            savedWinStyle = User32.GetWindowLongPtr(hwnd, User32.GWL_STYLE)

            val applyWin32Fullscreen = {
                applyWin32Borderless(frame, hwnd, envTopmost, onApplied)
                showExitOverlay(frame)
                forceFrameRelayout(frame)
                onApplied()
            }

            if ((savedExtendedState and Frame.MAXIMIZED_BOTH) != 0) {
                // Exit Swing/Windows maximized state first so Compose WindowState doesn't overwrite bounds afterwards.
                // Capture the restored floating bounds before applyWin32Borderless overwrites rcNormalPosition.
                frame.extendedState = Frame.NORMAL
                delayedEnterTimer = Timer(40) {
                    savedFloatingBounds = frame.bounds
                    savedNormalWinRect = readWin32Rect(hwnd)
                    applyWin32Fullscreen()
                }.apply {
                    isRepeats = false
                    start()
                }
            } else {
                savedNormalWinRect = savedWinRect
                applyWin32Fullscreen()
            }
            return
        }

        // Cross-platform non-exclusive borderless fallback.
        if (frame.extendedState != Frame.NORMAL) {
            frame.extendedState = Frame.NORMAL
            savedFloatingBounds = frame.bounds
        }
        val gcBounds = frame.graphicsConfiguration.bounds
        val ins = frame.insets
        frame.bounds = Rectangle(
            gcBounds.x - ins.left,
            gcBounds.y - ins.top,
            gcBounds.width + ins.left + ins.right,
            gcBounds.height + ins.top + ins.bottom
        )
        frame.isAlwaysOnTop = true
        frame.toFront()
        frame.requestFocus()
        if (!envTopmost) {
            topmostResetTimer = Timer(150) {
                frame.isAlwaysOnTop = false
            }.apply {
                isRepeats = false
                start()
            }
        }
        showExitOverlay(frame)
        onApplied()
    }

    fun exit(frame: Frame, envTopmost: Boolean, onApplied: () -> Unit) {
        topmostResetTimer?.stop()
        topmostResetTimer = null
        delayedEnterTimer?.stop()
        delayedEnterTimer = null
        hideExitOverlay()

        val hwnd = if (isWindows) (activeHwnd.takeIf { it != 0L } ?: resolveHwnd(frame)) else 0L
        if (isWindows && hwnd != 0L && savedWinStyle != 0L) {
            MemoryStack.stackPush().use { stack ->
                val err = stack.callocInt(1)
                // Strip WS_MAXIMIZE so SetWindowPos restores the normal floating rect (and rcNormalPosition).
                val restoredStyle = savedWinStyle and 0x01000000L.inv()
                User32.SetWindowLongPtr(err, hwnd, User32.GWL_STYLE, restoredStyle)
                val insertAfter = if (envTopmost) User32.HWND_TOPMOST else User32.HWND_NOTOPMOST
                val normalRect = savedNormalWinRect ?: savedWinRect
                if (normalRect != null) {
                    User32.SetWindowPos(
                        err,
                        hwnd,
                        insertAfter,
                        normalRect.x,
                        normalRect.y,
                        normalRect.width,
                        normalRect.height,
                        User32.SWP_FRAMECHANGED or User32.SWP_SHOWWINDOW
                    )
                } else {
                    User32.SetWindowPos(
                        err,
                        hwnd,
                        insertAfter,
                        0,
                        0,
                        0,
                        0,
                        User32.SWP_NOMOVE or User32.SWP_NOSIZE or User32.SWP_FRAMECHANGED or User32.SWP_SHOWWINDOW
                    )
                }
            }
            if ((savedExtendedState and Frame.MAXIMIZED_BOTH) != 0) {
                savedFloatingBounds?.let { frame.bounds = it }
                frame.extendedState = Frame.MAXIMIZED_BOTH
            } else {
                frame.extendedState = Frame.NORMAL
                savedFloatingBounds?.let { frame.bounds = it }
            }
            savedWinStyle = 0L
            savedWinRect = null
            savedNormalWinRect = null
            activeHwnd = 0L
            savedFrameBackground?.let { frame.background = it }
            savedFrameBackground = null
            forceFrameRelayout(frame)
            onApplied()
            return
        }

        if (!envTopmost) {
            frame.isAlwaysOnTop = false
        }
        if ((savedExtendedState and Frame.MAXIMIZED_BOTH) != 0) {
            savedFloatingBounds?.let { frame.bounds = it }
            frame.extendedState = Frame.MAXIMIZED_BOTH
        } else {
            frame.extendedState = Frame.NORMAL
            savedFloatingBounds?.let { frame.bounds = it }
        }
        savedFrameBackground?.let { frame.background = it }
        savedFrameBackground = null
        forceFrameRelayout(frame)
        onApplied()
    }

    fun updateOverlayVisibility(frame: Frame?, shouldShow: Boolean) {
        if (frame == null || !shouldShow) {
            hideExitOverlay()
        } else {
            showExitOverlay(frame)
        }
    }

    fun dispose() {
        topmostResetTimer?.stop()
        topmostResetTimer = null
        delayedEnterTimer?.stop()
        delayedEnterTimer = null
        exitOverlay?.isVisible = false
        exitOverlay?.dispose()
        exitOverlay = null
    }

    private fun applyWin32Borderless(frame: Frame, hwnd: Long, envTopmost: Boolean, onFocusRestore: () -> Unit) {
        val chromeMask = (
            User32.WS_CAPTION or
                User32.WS_THICKFRAME or
                User32.WS_MINIMIZEBOX or
                User32.WS_MAXIMIZEBOX or
                User32.WS_SYSMENU or
                0x01000000 // WS_MAXIMIZE
            ).toLong().inv()
        val borderlessStyle = savedWinStyle and chromeMask

        val monRect = readMonitorRect(hwnd) ?: run {
            val gc = frame.graphicsConfiguration.bounds
            val sx = frame.graphicsConfiguration.defaultTransform.scaleX
            val sy = frame.graphicsConfiguration.defaultTransform.scaleY
            Rectangle(
                (gc.x * sx).toInt(),
                (gc.y * sy).toInt(),
                (gc.width * sx).toInt(),
                (gc.height * sy).toInt()
            )
        }

        MemoryStack.stackPush().use { stack ->
            val err = stack.callocInt(1)
            User32.SetWindowLongPtr(err, hwnd, User32.GWL_STYLE, borderlessStyle)
            // Raise to HWND_TOPMOST once so the fullscreen window sits above taskbar and other windows.
            User32.SetWindowPos(
                err,
                hwnd,
                User32.HWND_TOPMOST,
                monRect.x,
                monRect.y,
                monRect.width,
                monRect.height,
                User32.SWP_FRAMECHANGED or User32.SWP_SHOWWINDOW
            )
            User32.BringWindowToTop(hwnd)
        }
        frame.toFront()
        frame.requestFocus()
        forceFrameRelayout(frame)

        // Re-assert exact monitor bounds & non-client recalculation after Windows finishes any maximize/restore transition.
        topmostResetTimer = Timer(120) {
            if ((frame.extendedState and Frame.MAXIMIZED_BOTH) != 0) {
                frame.extendedState = Frame.NORMAL
            }
            MemoryStack.stackPush().use { stack ->
                val err = stack.callocInt(1)
                User32.SetWindowLongPtr(err, hwnd, User32.GWL_STYLE, borderlessStyle)
                User32.SetWindowPos(
                    err,
                    hwnd,
                    if (envTopmost) User32.HWND_TOPMOST else User32.HWND_NOTOPMOST,
                    monRect.x,
                    monRect.y,
                    monRect.width,
                    monRect.height,
                    User32.SWP_FRAMECHANGED or User32.SWP_NOACTIVATE or User32.SWP_SHOWWINDOW
                )
            }
            SwingUtilities.invokeLater {
                forceFrameRelayout(frame)
                exitOverlay?.takeIf { it.isVisible }?.toFront()
                onFocusRestore()
            }
        }.apply {
            isRepeats = false
            start()
        }
    }

    private fun forceFrameRelayout(frame: Frame) {
        if (!frame.isDisplayable) return
        frame.invalidate()
        frame.validate()
        (frame as? javax.swing.JFrame)?.rootPane?.let { rp ->
            rp.invalidate()
            rp.revalidate()
            rp.repaint()
        }
        frame.repaint()
    }

    private fun showExitOverlay(frame: Frame) {
        val overlay = exitOverlay ?: createExitOverlay(frame).also { exitOverlay = it }
        exitPanel?.toolTipText = exitTooltip
        val gcBounds = frame.graphicsConfiguration.bounds
        val size = 40
        val margin = 14
        val x = gcBounds.x + gcBounds.width - size - margin
        val y = gcBounds.y + margin
        overlay.setBounds(x, y, size, size)
        if (!overlay.isVisible) {
            overlay.isVisible = true
        }
        overlay.toFront()
    }

    private fun hideExitOverlay() {
        exitOverlay?.let { if (it.isVisible) it.isVisible = false }
    }

    private fun createExitOverlay(owner: Frame): JWindow {
        val win = JWindow(owner)
        win.focusableWindowState = false
        val translucent = try {
            owner.graphicsConfiguration.device.isWindowTranslucencySupported(
                GraphicsDevice.WindowTranslucency.PERPIXEL_TRANSLUCENT
            )
        } catch (_: Exception) {
            false
        }
        if (translucent) {
            win.background = Color(0, 0, 0, 0)
        } else {
            win.background = Color(24, 29, 38)
        }
        val panel = object : JPanel() {
            init {
                isOpaque = false
                cursor = Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)
                toolTipText = exitTooltip
                addMouseListener(object : MouseAdapter() {
                    override fun mouseEntered(e: MouseEvent) {
                        overlayHovered = true
                        repaint()
                    }

                    override fun mouseExited(e: MouseEvent) {
                        overlayHovered = false
                        repaint()
                    }

                    override fun mouseReleased(e: MouseEvent) {
                        if (e.button == MouseEvent.BUTTON1 && contains(e.point)) {
                            onExitClicked()
                        }
                    }
                })
            }

            override fun paintComponent(g: Graphics) {
                super.paintComponent(g)
                val g2 = g.create() as Graphics2D
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
                val w = width.toFloat()
                val h = height.toFloat()
                val arc = 12f
                val bg = if (overlayHovered) Color(44, 54, 70, 235) else Color(24, 29, 38, 200)
                val border = if (overlayHovered) Color(130, 212, 245, 210) else Color(180, 200, 220, 95)

                g2.color = bg
                g2.fill(RoundRectangle2D.Float(1f, 1f, w - 2f, h - 2f, arc, arc))
                g2.color = border
                g2.stroke = BasicStroke(1.25f)
                g2.draw(RoundRectangle2D.Float(1f, 1f, w - 2f, h - 2f, arc, arc))

                // Draw crisp Material FullscreenExit (inward corners) glyph.
                g2.color = Color(235, 242, 250, 245)
                g2.stroke = BasicStroke(2.0f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
                val cx = w / 2f
                val cy = h / 2f
                val off = 2.6f
                val arm = 5.5f
                // Top-left inward corner
                g2.drawLine((cx - off - arm).toInt(), (cy - off).toInt(), (cx - off).toInt(), (cy - off).toInt())
                g2.drawLine((cx - off).toInt(), (cy - off - arm).toInt(), (cx - off).toInt(), (cy - off).toInt())
                // Top-right inward corner
                g2.drawLine((cx + off).toInt(), (cy - off).toInt(), (cx + off + arm).toInt(), (cy - off).toInt())
                g2.drawLine((cx + off).toInt(), (cy - off - arm).toInt(), (cx + off).toInt(), (cy - off).toInt())
                // Bottom-left inward corner
                g2.drawLine((cx - off - arm).toInt(), (cy + off).toInt(), (cx - off).toInt(), (cy + off).toInt())
                g2.drawLine((cx - off).toInt(), (cy + off).toInt(), (cx - off).toInt(), (cy + off + arm).toInt())
                // Bottom-right inward corner
                g2.drawLine((cx + off).toInt(), (cy + off).toInt(), (cx + off + arm).toInt(), (cy + off).toInt())
                g2.drawLine((cx + off).toInt(), (cy + off).toInt(), (cx + off).toInt(), (cy + off + arm).toInt())
                g2.dispose()
            }
        }
        exitPanel = panel
        win.contentPane = panel
        return win
    }

    internal fun resolveHwndForTest(frame: Frame): Long = resolveHwnd(frame)
    internal fun readMonitorRectForTest(hwnd: Long): Rectangle? = readMonitorRect(hwnd)

    private fun resolveHwnd(frame: Frame): Long {
        if (!frame.isDisplayable) return 0L
        return try {
            MemoryStack.stackPush().use { stack ->
                val jawt = JAWT.calloc(stack).version(JAWTFunctions.JAWT_VERSION_1_4)
                if (!JAWTFunctions.JAWT_GetAWT(jawt)) return@use 0L
                val ds = JAWTFunctions.JAWT_GetDrawingSurface(frame, jawt.GetDrawingSurface())
                    ?: return@use 0L
                try {
                    val lock = JAWTFunctions.JAWT_DrawingSurface_Lock(ds, ds.Lock())
                    if ((lock and JAWTFunctions.JAWT_LOCK_ERROR) != 0) return@use 0L
                    try {
                        val dsi = JAWTFunctions.JAWT_DrawingSurface_GetDrawingSurfaceInfo(
                            ds,
                            ds.GetDrawingSurfaceInfo()
                        ) ?: return@use 0L
                        try {
                            val winInfo = JAWTWin32DrawingSurfaceInfo.create(dsi.platformInfo())
                            winInfo.hwnd()
                        } finally {
                            JAWTFunctions.JAWT_DrawingSurface_FreeDrawingSurfaceInfo(
                                dsi,
                                ds.FreeDrawingSurfaceInfo()
                            )
                        }
                    } finally {
                        JAWTFunctions.JAWT_DrawingSurface_Unlock(ds, ds.Unlock())
                    }
                } finally {
                    JAWTFunctions.JAWT_FreeDrawingSurface(ds, jawt.FreeDrawingSurface())
                }
            }
        } catch (_: Throwable) {
            0L
        }
    }

    private fun readWin32Rect(hwnd: Long): Rectangle? = try {
        MemoryStack.stackPush().use { stack ->
            val err = stack.callocInt(1)
            val rect = RECT.calloc(stack)
            if (User32.GetWindowRect(err, hwnd, rect)) {
                Rectangle(
                    rect.left(),
                    rect.top(),
                    rect.right() - rect.left(),
                    rect.bottom() - rect.top()
                )
            } else null
        }
    } catch (_: Throwable) {
        null
    }

    private fun readMonitorRect(hwnd: Long): Rectangle? {
        return try {
            val hMon = User32.MonitorFromWindow(hwnd, User32.MONITOR_DEFAULTTONEAREST)
            if (hMon == 0L) return null
            MemoryStack.stackPush().use { stack ->
                val mi = MONITORINFOEX.calloc(stack).cbSize(MONITORINFOEX.SIZEOF)
                if (User32.GetMonitorInfo(hMon, mi)) {
                    val r = mi.rcMonitor()
                    Rectangle(r.left(), r.top(), r.right() - r.left(), r.bottom() - r.top())
                } else null
            }
        } catch (_: Throwable) {
            null
        }
    }
}
