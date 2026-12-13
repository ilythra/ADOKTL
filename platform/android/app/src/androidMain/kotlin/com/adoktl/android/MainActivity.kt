package com.adoktl.android

import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.net.Uri
import android.os.Bundle
import android.provider.DocumentsContract
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.adoktl.android.session.AndroidLevelArchive
import com.adoktl.android.session.AndroidLevelSession
import com.adoktl.android.ui.AndroidGameViewport
import com.adoktl.ui.ADOKTLApp
import com.adoktl.ui.FilePickResult
import com.adoktl.ui.LevelEntry
import com.adoktl.ui.ZipArchiveSelection
import com.adoktl.util.DebugLog

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        var initialFilePath: String? = null
        var initialTitle = ""
        intent?.data?.let { uri ->
            try {
                val copied = AndroidLevelArchive.copyUriToCache(this, uri)
                initialFilePath = copied.file.absolutePath
                initialTitle = copied.displayName
            } catch (e: Exception) {
                DebugLog.log("Failed to open intent URI: ${e.message}")
            }
        }

        setContent {
            var isFullscreen by remember { mutableStateOf(false) }

            BackHandler(enabled = isFullscreen) {
                isFullscreen = false
            }

            LaunchedEffect(isFullscreen) {
                applySystemBarsFullscreen(isFullscreen)
            }

            var pendingPickedCallback by remember { mutableStateOf<((FilePickResult) -> Unit)?>(null) }
            var pendingZipCallback by remember { mutableStateOf<((ZipArchiveSelection) -> Unit)?>(null) }
            var pendingErrCallback by remember { mutableStateOf<((String) -> Unit)?>(null) }

            val documentLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.OpenDocument()
            ) { uri: Uri? ->
                val onPicked = pendingPickedCallback
                val onZip = pendingZipCallback
                val onError = pendingErrCallback
                pendingPickedCallback = null
                pendingZipCallback = null
                pendingErrCallback = null
                if (uri == null) return@rememberLauncherForActivityResult

                Thread({
                    try {
                        val copied = AndroidLevelArchive.copyUriToCache(this@MainActivity, uri)
                        val file = copied.file
                        val displayName = copied.displayName
                        when {
                            AndroidLevelArchive.isZipFile(file) -> {
                                val entries = AndroidLevelArchive.inspectZipLevels(file)
                                runOnUiThread {
                                    when {
                                        entries.isEmpty() -> onError?.invoke("NO_LEVELS_IN_ZIP")
                                        entries.size == 1 -> {
                                            val only = entries[0]
                                            val entryName = only.entryPath.replace('\\', '/').substringAfterLast('/')
                                            onPicked?.invoke(
                                                FilePickResult(
                                                    json = "",
                                                    title = "$displayName · $entryName",
                                                    baseUri = null,
                                                    filePath = file.absolutePath,
                                                    archiveEntry = only.entryPath
                                                )
                                            )
                                        }
                                        else -> onZip?.invoke(
                                            ZipArchiveSelection(
                                                filePath = file.absolutePath,
                                                archiveName = displayName,
                                                entries = entries
                                            )
                                        )
                                    }
                                }
                            }
                            AndroidLevelArchive.isIlytxFile(file) -> {
                                runOnUiThread {
                                    onPicked?.invoke(
                                        FilePickResult(
                                            json = "",
                                            title = displayName,
                                            baseUri = null,
                                            filePath = file.absolutePath
                                        )
                                    )
                                }
                            }
                            else -> {
                                runOnUiThread {
                                    onPicked?.invoke(
                                        FilePickResult(
                                            json = "",
                                            title = displayName,
                                            baseUri = file.parentFile?.absolutePath,
                                            filePath = file.absolutePath
                                        )
                                    )
                                }
                            }
                        }
                    } catch (t: Throwable) {
                        DebugLog.log("Android file open error: ${t.message}")
                        runOnUiThread {
                            onError?.invoke(t.message ?: "Failed to open selected file")
                        }
                    }
                }, "ADOKTL-AndroidOpenFile").apply {
                    isDaemon = true
                    start()
                }
            }

            ADOKTLApp(
                initialLevelJson = null,
                initialTitle = initialTitle,
                initialBaseDir = null,
                initialFilePath = initialFilePath,
                isFullscreen = isFullscreen,
                onToggleFullscreen = { isFullscreen = !isFullscreen },
                onPickArchiveAwareLevel = { onPicked, onZipChoice, onError ->
                    pendingPickedCallback = onPicked
                    pendingZipCallback = onZipChoice
                    pendingErrCallback = onError
                    documentLauncher.launch(arrayOf("*/*"))
                },
                filePickerButton = { onResult ->
                    AndroidFolderPickerButton(onResult = onResult)
                },
                gameViewFactory = { levelJson, baseDir, filePath, archiveEntry, controls ->
                    val session = remember(levelJson, baseDir, filePath, archiveEntry) {
                        AndroidLevelSession(
                            context = this@MainActivity,
                            levelJson = levelJson,
                            baseDir = baseDir,
                            levelFilePath = filePath,
                            archiveEntry = archiveEntry
                        )
                    }
                    LaunchedEffect(session) {
                        controls.togglePause = { session.togglePlayPause() }
                        controls.restart = { session.restart() }
                        controls.seekTo = { t, scrubbing -> session.seekTo(t, scrubbing) }
                        controls.stepTile = { d -> session.stepTile(d) }
                        controls.setManual = { m -> session.setManualMode(m) }
                    }
                    DisposableEffect(session) {
                        onDispose {
                            isFullscreen = false
                            session.dispose()
                        }
                    }
                    AndroidGameViewport(
                        session = session,
                        appSettings = controls.appSettings,
                        showTimeline = controls.showTimeline,
                        timelineCollapsed = controls.timelineCollapsed,
                        overlayBlocking = controls.overlayDialogOpen,
                        isFullscreen = isFullscreen,
                        onToggleTimelineCollapse = {
                            controls.timelineCollapsed = !controls.timelineCollapsed
                        },
                        onToggleFullscreen = { isFullscreen = !isFullscreen },
                        onBack = {
                            isFullscreen = false
                            controls.onBack()
                        }
                    )
                }
            )
        }
    }

    private fun applySystemBarsFullscreen(fullscreen: Boolean) {
        requestedOrientation = if (fullscreen) {
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        } else {
            ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
        WindowCompat.setDecorFitsSystemWindows(window, !fullscreen)
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        if (fullscreen) {
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
    }
}

@Composable
fun AndroidFolderPickerButton(onResult: (FilePickResult) -> Unit) {
    val context = LocalContext.current
    var isPicking by remember { mutableStateOf(false) }

    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri: Uri? ->
        isPicking = false
        if (uri != null) {
            Thread({
                try {
                    context.contentResolver.takePersistableUriPermission(
                        uri, Intent.FLAG_GRANT_READ_URI_PERMISSION
                    )
                    val adofaiFiles = findAllAdofai(context, uri)
                    if (adofaiFiles.isEmpty()) return@Thread
                    val levels = adofaiFiles.mapNotNull { (fileUri, name) ->
                        val json = context.contentResolver.openInputStream(fileUri)?.use {
                            it.reader().readText()
                        } ?: return@mapNotNull null
                        LevelEntry(json, name)
                    }
                    if (levels.isNotEmpty()) {
                        android.os.Handler(context.mainLooper).post {
                            onResult(FilePickResult("", levels.first().title, uri.toString(), levels))
                        }
                    }
                } catch (e: Exception) {
                    DebugLog.log("Folder picker error: ${e.message}")
                }
            }, "ADOKTL-ScanTree").apply { isDaemon = true; start() }
        }
    }

    Button(
        onClick = {
            isPicking = true
            launcher.launch(null)
        },
        enabled = !isPicking,
        modifier = Modifier.width(220.dp).height(48.dp)
    ) {
        Text(if (isPicking) "Opening..." else "Browse Folder", fontSize = 16.sp)
    }
}

private fun findAllAdofai(
    context: Context,
    treeUri: Uri,
    parentDocId: String? = null
): List<Pair<Uri, String>> {
    val result = mutableListOf<Pair<Uri, String>>()
    val docId = parentDocId ?: DocumentsContract.getTreeDocumentId(treeUri)
    val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, docId)
    val cursor = context.contentResolver.query(childrenUri, null, null, null, null)
    cursor?.use {
        val idCol = it.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
        val mimeCol = it.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
        val nameCol = it.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
        while (it.moveToNext()) {
            val childId = if (idCol >= 0) it.getString(idCol) else continue
            val mime = if (mimeCol >= 0) it.getString(mimeCol) else null
            val name = if (nameCol >= 0) it.getString(nameCol) else continue
            if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                result.addAll(findAllAdofai(context, treeUri, childId))
            } else if (name.endsWith(".adofai", ignoreCase = true)) {
                result.add(DocumentsContract.buildDocumentUriUsingTree(treeUri, childId) to name)
            }
        }
    }
    return result
}
