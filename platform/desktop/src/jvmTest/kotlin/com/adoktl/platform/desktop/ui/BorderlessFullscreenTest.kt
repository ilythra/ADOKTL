package com.adoktl.platform.desktop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.SwingPanel
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import org.lwjgl.opengl.GL
import org.lwjgl.opengl.GL11
import org.lwjgl.opengl.GLCapabilities
import org.lwjgl.opengl.awt.AWTGLCanvas
import org.lwjgl.opengl.awt.GLData
import java.awt.BorderLayout
import java.awt.Color
import java.awt.Frame
import java.awt.GraphicsEnvironment
import java.awt.Insets
import java.awt.Rectangle
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import javax.swing.JFrame
import javax.swing.JPanel
import javax.swing.SwingUtilities
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class BorderlessFullscreenTest {
    @Test
    fun win32HwndAndMonitorRectResolveOnDisplayableFrame() {
        val isWindows = System.getProperty("os.name")?.contains("Windows", ignoreCase = true) == true
        if (!isWindows || GraphicsEnvironment.isHeadless()) return
        val frame = JFrame("ADOKTL-Fullscreen-Probe")
        val content = JPanel().apply { background = Color.BLUE }
        frame.contentPane.layout = BorderLayout()
        frame.contentPane.add(content, BorderLayout.CENTER)
        try {
            frame.setSize(640, 480)
            frame.isVisible = true
            val controller = BorderlessFullscreenController {}
            val hwnd = controller.resolveHwndForTest(frame)
            assertTrue(hwnd != 0L, "Expected valid Win32 HWND via JAWT for JFrame")
            val mon = controller.readMonitorRectForTest(hwnd)
            assertTrue(mon != null && mon.width > 0 && mon.height > 0, "Expected valid Win32 monitor bounds")
            controller.dispose()
        } finally {
            frame.dispose()
        }
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Test
    fun borderlessFullscreenFillsEntireMonitorAndEdtGlDisposalSucceeds() {
        val isWindows = System.getProperty("os.name")?.contains("Windows", ignoreCase = true) == true
        if (!isWindows || GraphicsEnvironment.isHeadless()) return
        val controller = BorderlessFullscreenController {}
        application(exitProcessOnExit = false) {
            val state = rememberWindowState(size = DpSize(1120.dp, 760.dp))
            var isFullscreen by remember { mutableStateOf(false) }
            var panelRef: JPanel? = null
            var canvasRef: AWTGLCanvas? = null
            var capsRef: GLCapabilities? = null
            var texId = 0
            Window(onCloseRequest = ::exitApplication, state = state, title = "FullscreenVerify") {
                Scaffold(
                    topBar = {
                        if (!isFullscreen) {
                            TopAppBar(title = { Text("Top") })
                        }
                    }
                ) { padding ->
                    Column(Modifier.fillMaxSize().padding(padding)) {
                        if (!isFullscreen) {
                            Box(Modifier.fillMaxWidth().height(36.dp).background(ComposeColor.DarkGray))
                        }
                        Box(Modifier.weight(1f).fillMaxWidth().background(ComposeColor.Black)) {
                            SwingPanel(
                                factory = {
                                    JPanel(BorderLayout()).apply {
                                        background = Color.BLACK
                                        val glc = object : AWTGLCanvas(
                                            GLData().apply {
                                                majorVersion = 3
                                                minorVersion = 3
                                                profile = GLData.Profile.CORE
                                            }
                                        ) {
                                            override fun initGL() {
                                                capsRef = GL.createCapabilities()
                                                texId = GL11.glGenTextures()
                                            }

                                            override fun paintGL() {
                                                GL11.glViewport(0, 0, framebufferWidth, framebufferHeight)
                                                GL11.glClearColor(0f, 0f, 0f, 1f)
                                                GL11.glClear(GL11.GL_COLOR_BUFFER_BIT)
                                                swapBuffers()
                                            }
                                        }
                                        add(glc, BorderLayout.CENTER)
                                        panelRef = this
                                        canvasRef = glc
                                    }
                                },
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        if (!isFullscreen) {
                            Box(Modifier.fillMaxWidth().height(160.dp).background(ComposeColor.DarkGray))
                        }
                    }
                }
                LaunchedEffect(Unit) {
                    kotlinx.coroutines.delay(200)
                    // Initialize GL context on a worker thread just like ADOKTL-Render, then verify EDT disposal with caps bound.
                    val worker = Thread { canvasRef?.render() }
                    worker.start()
                    worker.join()
                    assertTrue(texId != 0, "Expected GL texture allocated on render thread")

                    state.placement = WindowPlacement.Maximized
                    kotlinx.coroutines.delay(250)
                    isFullscreen = true
                    controller.enter(window, envTopmost = false) {}
                    kotlinx.coroutines.delay(250)

                    val mon = controller.readMonitorRectForTest(controller.resolveHwndForTest(window))!!
                    assertEquals(Insets(0, 0, 0, 0), window.insets)
                    assertEquals(Rectangle(0, 0, mon.width, mon.height), window.rootPane.bounds)
                    assertEquals(Rectangle(0, 0, mon.width, mon.height), panelRef?.bounds)
                    assertEquals(Rectangle(0, 0, mon.width, mon.height), canvasRef?.bounds)

                    canvasRef?.runInContext {
                        val prev = try { GL.getCapabilities() } catch (_: Throwable) { null }
                        try {
                            GL.setCapabilities(capsRef)
                            GL11.glDeleteTextures(texId)
                        } finally {
                            GL.setCapabilities(prev)
                        }
                    }
                    controller.exit(window, envTopmost = false) {}
                    controller.dispose()
                    exitApplication()
                }
            }
        }
    }

    @Test
    fun unmaximizeAfterMaximizedBorderlessFullscreenRestoresOriginalSize() {
        val isWindows = System.getProperty("os.name")?.contains("Windows", ignoreCase = true) == true
        if (!isWindows || GraphicsEnvironment.isHeadless()) return

        val frame = JFrame("ADOKTL-Fullscreen-Restore-Test")
        frame.contentPane.layout = BorderLayout()
        frame.contentPane.add(JPanel().apply { background = Color.BLACK }, BorderLayout.CENTER)
        val controller = BorderlessFullscreenController {}
        try {
            val initialW = 640
            val initialH = 480
            var beforeBounds = Rectangle()
            var monRect = Rectangle()
            SwingUtilities.invokeAndWait {
                frame.setBounds(120, 100, initialW, initialH)
                frame.isVisible = true
                beforeBounds = frame.bounds
                val hwnd = controller.resolveHwndForTest(frame)
                monRect = controller.readMonitorRectForTest(hwnd)!!
            }
            Thread.sleep(150)

            SwingUtilities.invokeAndWait {
                frame.extendedState = Frame.MAXIMIZED_BOTH
            }
            Thread.sleep(250)

            val entered = CountDownLatch(1)
            SwingUtilities.invokeAndWait {
                controller.enter(frame, envTopmost = false) {
                    entered.countDown()
                }
            }
            assertTrue(entered.await(2, TimeUnit.SECONDS), "Expected fullscreen enter to complete")
            Thread.sleep(250)

            val exited = CountDownLatch(1)
            SwingUtilities.invokeAndWait {
                controller.exit(frame, envTopmost = false) {
                    exited.countDown()
                }
            }
            assertTrue(exited.await(2, TimeUnit.SECONDS), "Expected fullscreen exit to complete")
            Thread.sleep(200)

            var restoredBounds = Rectangle()
            SwingUtilities.invokeAndWait {
                frame.extendedState = Frame.NORMAL
            }
            Thread.sleep(250)
            SwingUtilities.invokeAndWait {
                restoredBounds = frame.bounds
            }

            assertTrue(
                restoredBounds.width < monRect.width - 50 && restoredBounds.height < monRect.height - 50,
                "Expected unmaximized window ($restoredBounds) to be smaller than monitor ($monRect)"
            )
            assertTrue(
                abs(restoredBounds.width - beforeBounds.width) <= 24 &&
                    abs(restoredBounds.height - beforeBounds.height) <= 24,
                "Expected restored bounds $restoredBounds to match initial bounds $beforeBounds"
            )
        } finally {
            SwingUtilities.invokeAndWait {
                controller.dispose()
                frame.dispose()
            }
        }
    }
}
