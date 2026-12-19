package com.adoktl.platform.desktop

import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.adoktl.platform.desktop.gfx.D3D11Device
import com.adoktl.platform.desktop.gfx.VulkanDevice
import com.adoktl.platform.desktop.session.DesktopLevelArchive
import com.adoktl.platform.desktop.session.LevelSession
import com.adoktl.platform.desktop.ui.BorderlessFullscreenController
import com.adoktl.platform.desktop.ui.GameViewport
import com.adoktl.platform.desktop.ui.NativeFilePicker
import com.adoktl.resources.ResourcePackManager
import com.adoktl.ui.ADOKTLApp
import com.adoktl.ui.FilePickResult
import com.adoktl.ui.ZipArchiveSelection
import com.adoktl.ui.i18n.LocalStrings
import com.adoktl.ui.theme.PlatformRendererCaps
import com.adoktl.util.DebugLog
import java.awt.Frame
import java.io.File
import javax.swing.SwingUtilities

fun main() = application {
    ResourcePackManager.initializeIfNeeded()
    PlatformRendererCaps.configure(
        directX = D3D11Device.isSupportedOnCurrentHost(),
        vulkan = VulkanDevice.isSupportedOnCurrentHost()
    )
    val autoLevel = System.getenv("ADOKTL_LEVEL")?.let { File(it) }?.takeIf { it.isFile }
    val envTopmost = System.getenv("ADOKTL_TOPMOST") == "1"
    val windowState = rememberWindowState(size = DpSize(440.dp, 860.dp))
    var hostFrame by remember { mutableStateOf<java.awt.Window?>(null) }
    var isFullscreen by remember { mutableStateOf(false) }
    var lastToggleNanos by remember { mutableStateOf(0L) }
    var activeSession by remember { mutableStateOf<LevelSession?>(null) }

    lateinit var exitFullscreenRef: () -> Unit
    val fullscreenController = remember {
        BorderlessFullscreenController(onExitClicked = { exitFullscreenRef() })
    }
    LaunchedEffect(Unit) {
        val s = com.adoktl.ui.i18n.resolveStrings(
            com.adoktl.settings.SettingsStore.load().language,
            ResourcePackManager.state.value.availableLanguages
        )
        NativeFilePicker.labels = NativeFilePicker.PickerLabels(
            selectLevelTitle = s.filePickerSelectLevelTitle,
            filterAll = s.filePickerFilterAll,
            filterAdofai = s.filePickerFilterAdofai,
            filterZip = s.filePickerFilterZip,
            filterIlytx = s.filePickerFilterIlytx,
            selectResourceTitle = s.resourceFilePickerTitle,
            filterResource = s.filePickerFilterResource
        )
        fullscreenController.exitTooltip = s.exitFullscreen
    }

    fun applyBorderlessFullscreen(enter: Boolean) {
        val frame = hostFrame as? Frame
        if (frame == null) {
            windowState.placement = if (enter) WindowPlacement.Maximized else WindowPlacement.Floating
            isFullscreen = enter
            return
        }
        if (enter == isFullscreen) return
        if (enter) {
            isFullscreen = true
            fullscreenController.enter(frame, envTopmost) {
                activeSession?.focusViewport()
            }
        } else {
            isFullscreen = false
            fullscreenController.exit(frame, envTopmost) {
                activeSession?.focusViewport()
            }
        }
    }

    fun toggleFullscreen() {
        val now = System.nanoTime()
        if (now - lastToggleNanos < 180_000_000L) return
        lastToggleNanos = now
        val target = !isFullscreen
        SwingUtilities.invokeLater { applyBorderlessFullscreen(target) }
    }

    fun exitFullscreen() {
        if (!isFullscreen) return
        val now = System.nanoTime()
        if (now - lastToggleNanos < 180_000_000L) return
        lastToggleNanos = now
        SwingUtilities.invokeLater { applyBorderlessFullscreen(false) }
    }
    exitFullscreenRef = ::exitFullscreen

    DisposableEffect(Unit) {
        onDispose { fullscreenController.dispose() }
    }

    val windowIcon = remember {
        runCatching {
            val bytes = LevelSession::class.java.classLoader
                ?.getResourceAsStream("icon/adoktl_icon.png")
                ?.use { it.readBytes() }
            bytes?.let { BitmapPainter(org.jetbrains.skia.Image.makeFromEncoded(it).toComposeImageBitmap()) }
        }.getOrNull()
    }

    Window(
        onCloseRequest = {
            fullscreenController.dispose()
            exitApplication()
        },
        title = "ADOKTL",
        icon = windowIcon,
        state = windowState,
        alwaysOnTop = envTopmost,
        onPreviewKeyEvent = { event ->
            if (event.type != KeyEventType.KeyDown) {
                false
            } else {
                when {
                    event.key == Key.F11 || (event.key == Key.Enter && event.isAltPressed) -> {
                        toggleFullscreen()
                        true
                    }
                    event.key == Key.Escape && isFullscreen -> {
                        exitFullscreen()
                        true
                    }
                    else -> false
                }
            }
        }
    ) {
        hostFrame = window
        LaunchedEffect(window) {
            val bg = java.awt.Color(14, 19, 27)
            window.background = bg
            window.contentPane.background = bg
        }
        LaunchedEffect(isFullscreen) {
            fullscreenController.updateOverlayVisibility(hostFrame as? Frame, isFullscreen)
        }
        LaunchedEffect(activeSession) {
            if (activeSession == null) {
                SwingUtilities.invokeLater {
                    (hostFrame as? java.awt.Window)?.let { win ->
                        (win as? javax.swing.RootPaneContainer)?.contentPane?.repaint()
                        win.repaint()
                    }
                }
            }
        }
        ADOKTLApp(
            initialLevelJson = null,
            initialTitle = autoLevel?.name ?: "",
            initialBaseDir = if (autoLevel != null && !DesktopLevelArchive.isZipFile(autoLevel) && !DesktopLevelArchive.isIlytxFile(autoLevel)) {
                autoLevel.parentFile?.absolutePath
            } else null,
            initialFilePath = autoLevel?.absolutePath,
            initialArchiveEntry = System.getenv("ADOKTL_ZIP_ENTRY")?.takeIf { it.isNotBlank() },
            isFullscreen = isFullscreen,
            onToggleFullscreen = ::toggleFullscreen,
            onPickArchiveAwareLevel = { onPicked, onZipChoice, onError ->
                NativeFilePicker.pickAdofaiFile(
                    onSelected = { file ->
                        DebugLog.log("Selected level: ${file.absolutePath}")
                        when {
                            DesktopLevelArchive.isZipFile(file) -> {
                                Thread({
                                    try {
                                        val entries = DesktopLevelArchive.inspectZipLevels(file)
                                        SwingUtilities.invokeLater {
                                            when {
                                                entries.isEmpty() -> onError("NO_LEVELS_IN_ZIP")
                                                entries.size == 1 -> {
                                                    val only = entries[0]
                                                    val entryName = only.entryPath.replace('\\', '/').substringAfterLast('/')
                                                    onPicked(
                                                        FilePickResult(
                                                            json = "",
                                                            title = "${file.name} · $entryName",
                                                            baseUri = null,
                                                            filePath = file.absolutePath,
                                                            archiveEntry = only.entryPath
                                                        )
                                                    )
                                                }
                                                else -> onZipChoice(
                                                    ZipArchiveSelection(
                                                        filePath = file.absolutePath,
                                                        archiveName = file.name,
                                                        entries = entries
                                                    )
                                                )
                                            }
                                        }
                                    } catch (t: Throwable) {
                                        DebugLog.log("Failed to inspect ZIP ${file.name}: ${t.message}")
                                        SwingUtilities.invokeLater {
                                            onError(t.message ?: "FAILED_READ_ZIP")
                                        }
                                    }
                                }, "ADOKTL-InspectZip").apply {
                                    isDaemon = true
                                    start()
                                }
                            }
                            DesktopLevelArchive.isIlytxFile(file) -> {
                                onPicked(
                                    FilePickResult(
                                        json = "",
                                        title = file.name,
                                        baseUri = null,
                                        filePath = file.absolutePath
                                    )
                                )
                            }
                            else -> {
                                onPicked(
                                    FilePickResult(
                                        json = "",
                                        title = file.name,
                                        baseUri = file.parentFile?.absolutePath,
                                        filePath = file.absolutePath
                                    )
                                )
                            }
                        }
                    }
                )
            },
            filePickerButton = { onResult ->
                DesktopFilePickerButton(onResult = onResult)
            },
            onPickResourceFile = { onSelected ->
                NativeFilePicker.pickResourcePackFile(onSelected = { f -> onSelected(f.absolutePath) })
            },
            gameViewFactory = { levelJson, baseDir, filePath, archiveEntry, controls ->
                val strings = LocalStrings.current
                LaunchedEffect(strings) {
                    NativeFilePicker.labels = NativeFilePicker.PickerLabels(
                        selectLevelTitle = strings.filePickerSelectLevelTitle,
                        filterAll = strings.filePickerFilterAll,
                        filterAdofai = strings.filePickerFilterAdofai,
                        filterZip = strings.filePickerFilterZip,
                        filterIlytx = strings.filePickerFilterIlytx,
                        selectResourceTitle = strings.resourceFilePickerTitle,
                        filterResource = strings.filePickerFilterResource
                    )
                    fullscreenController.exitTooltip = strings.exitFullscreen
                }
                val session = remember(levelJson, baseDir, filePath, archiveEntry) {
                    LevelSession(
                        levelJson = levelJson,
                        baseDir = baseDir,
                        levelFilePath = filePath,
                        archiveEntry = archiveEntry
                    ).apply {
                        appSettings = controls.appSettings
                    }
                }
                LaunchedEffect(session) {
                    activeSession = session
                    controls.togglePause = { session.togglePlayPause() }
                    controls.restart = { session.restart() }
                    controls.seekTo = { t, scrubbing -> session.seekTo(t, scrubbing) }
                    controls.stepTile = { d -> session.stepTile(d) }
                    controls.setManual = { m -> session.setManualMode(m) }
                    session.onToggleFullscreen = ::toggleFullscreen
                    session.onExitFullscreen = ::exitFullscreen
                }
                DisposableEffect(session) {
                    onDispose {
                        if (activeSession === session) activeSession = null
                        session.dispose()
                    }
                }
                LaunchedEffect(isFullscreen, controls.overlayDialogOpen) {
                    fullscreenController.updateOverlayVisibility(
                        hostFrame as? Frame,
                        isFullscreen && !controls.overlayDialogOpen
                    )
                }
                GameViewport(
                    session = session,
                    appSettings = controls.appSettings,
                    showTimeline = controls.showTimeline,
                    timelineCollapsed = controls.timelineCollapsed,
                    overlayBlocking = controls.overlayDialogOpen,
                    isFullscreen = isFullscreen,
                    onToggleTimelineCollapse = {
                        controls.timelineCollapsed = !controls.timelineCollapsed
                    },
                    onToggleFullscreen = ::toggleFullscreen,
                    onBack = { controls.onBack() }
                )
            }
        )
    }
}

@Composable
fun DesktopFilePickerButton(onResult: (FilePickResult) -> Unit) {
    val strings = LocalStrings.current
    Button(
        onClick = {
            NativeFilePicker.pickAdofaiFile(
                onSelected = { selectedFile ->
                    Thread({
                        try {
                            DebugLog.log("Selected level: ${selectedFile.absolutePath}")
                            val json = selectedFile.readText()
                            val picked = com.adoktl.ui.LevelEntry(json, selectedFile.name)
                            val result = FilePickResult(
                                json = json,
                                title = selectedFile.name,
                                baseUri = selectedFile.parentFile?.absolutePath,
                                levels = listOf(picked),
                                filePath = selectedFile.absolutePath
                            )
                            javax.swing.SwingUtilities.invokeLater { onResult(result) }
                        } catch (e: Exception) {
                            DebugLog.log("Failed to load level: ${e.message}")
                        }
                    }, "ADOKTL-ReadLevel").apply { isDaemon = true }.start()
                }
            )
        },
        modifier = Modifier.width(220.dp).height(48.dp)
    ) {
        Text(strings.selectAdofaiFile, fontSize = 16.sp)
    }
}
