package com.adoktl.platform.desktop

import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.adoktl.platform.desktop.session.LevelSession
import com.adoktl.platform.desktop.ui.GameViewport
import com.adoktl.platform.desktop.ui.NativeFilePicker
import com.adoktl.ui.ADOKTLApp
import com.adoktl.ui.FilePickResult
import com.adoktl.util.DebugLog
import java.io.File

fun main() = application {
    val autoLevel = System.getenv("ADOKTL_LEVEL")?.let { File(it) }?.takeIf { it.isFile }
    Window(
        onCloseRequest = ::exitApplication,
        title = "Alone Dance of Kotlin",
        state = rememberWindowState(size = DpSize(1120.dp, 760.dp)),
        alwaysOnTop = System.getenv("ADOKTL_TOPMOST") == "1"
    ) {
        ADOKTLApp(
            initialLevelJson = null,
            initialTitle = autoLevel?.name ?: "",
            initialBaseDir = autoLevel?.parentFile?.absolutePath,
            initialFilePath = autoLevel?.absolutePath,
            onPickLevel = { onResult ->
                NativeFilePicker.pickAdofaiFile(
                    onSelected = { file ->
                        DebugLog.log("Selected level: ${file.absolutePath}")
                        onResult(
                            FilePickResult(
                                json = "",
                                title = file.name,
                                baseUri = file.parentFile?.absolutePath,
                                filePath = file.absolutePath
                            )
                        )
                    }
                )
            },
            filePickerButton = { onResult ->
                DesktopFilePickerButton(onResult = onResult)
            },
            gameViewFactory = { levelJson, baseDir, filePath, controls ->
                val session = remember(levelJson, baseDir, filePath) {
                    LevelSession(levelJson, baseDir, levelFilePath = filePath)
                }
                LaunchedEffect(session) {
                    controls.togglePause = { session.togglePlayPause() }
                    controls.restart = { session.restart() }
                    controls.seekTo = { t, scrubbing -> session.seekTo(t, scrubbing) }
                    controls.stepTile = { d -> session.stepTile(d) }
                    controls.setManual = { m -> session.setManualMode(m) }
                }
                DisposableEffect(session) {
                    onDispose { session.dispose() }
                }
                GameViewport(
                    session = session,
                    appSettings = controls.appSettings,
                    showTimeline = controls.showTimeline,
                    timelineCollapsed = controls.timelineCollapsed,
                    overlayBlocking = controls.overlayDialogOpen,
                    onToggleTimelineCollapse = {
                        controls.timelineCollapsed = !controls.timelineCollapsed
                    },
                    onBack = { controls.onBack() }
                )
            }
        )
    }
}

@Composable
fun DesktopFilePickerButton(onResult: (FilePickResult) -> Unit) {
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
        Text("Select .adofai File", fontSize = 16.sp)
    }
}
