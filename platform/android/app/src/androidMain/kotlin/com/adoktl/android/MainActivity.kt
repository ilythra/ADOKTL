package com.adoktl.android

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.DocumentsContract
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.core.app.ActivityCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.adoktl.android.session.AndroidLevelArchive
import com.adoktl.android.session.AndroidLevelSession
import com.adoktl.android.session.AndroidSafResolver
import com.adoktl.android.ui.AndroidGameViewport
import com.adoktl.resources.ResourcePackManager
import com.adoktl.settings.SettingsStore
import com.adoktl.ui.ADOKTLApp
import com.adoktl.ui.FilePickResult
import com.adoktl.ui.LevelEntry
import com.adoktl.ui.ZipArchiveSelection
import com.adoktl.ui.i18n.AndroidI18nBridge
import com.adoktl.ui.platform.PlatformPermissions
import com.adoktl.ui.theme.ADOKTLTheme
import com.adoktl.util.DebugLog
import java.util.Locale

private data class PendingFolderPermissionRequest(
    val resolution: AndroidSafResolver.OpenDocResolution.NeedsFolderPermission,
    val onPicked: ((FilePickResult) -> Unit)?
)

class MainActivity : ComponentActivity() {

    private val allFilesSettingsLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        PlatformPermissions.refresh()
    }

    private val storagePermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        PlatformPermissions.refresh()
    }

    private val notificationSettingsLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        PlatformPermissions.refresh()
    }

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        PlatformPermissions.refresh()
        if (!granted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (!ActivityCompat.shouldShowRequestPermissionRationale(this, Manifest.permission.POST_NOTIFICATIONS)) {
                openNotificationSettings()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        PlatformPermissions.refresh()
    }

    private fun openAllFilesSettings() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val appIntent = Intent(
                Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                Uri.parse("package:$packageName")
            )
            try {
                allFilesSettingsLauncher.launch(appIntent)
            } catch (_: Throwable) {
                try {
                    allFilesSettingsLauncher.launch(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
                } catch (t: Throwable) {
                    DebugLog.log("Failed to open all-files settings: ${t.message}")
                }
            }
        } else {
            storagePermissionLauncher.launch(Manifest.permission.READ_EXTERNAL_STORAGE)
        }
    }

    private fun requestNotificationAccess() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (!PlatformPermissions.hasNotificationAccess(this)) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                openNotificationSettings()
            }
        } else {
            openNotificationSettings()
        }
    }

    private fun openNotificationSettings() {
        try {
            val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                    putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
                }
            } else {
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))
            }
            notificationSettingsLauncher.launch(intent)
        } catch (t: Throwable) {
            DebugLog.log("Failed to open notification settings: ${t.message}")
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        AndroidI18nBridge.configure(this)
        ResourcePackManager.configure(this)
        SettingsStore.configure(this)
        PlatformPermissions.configure(
            context = this,
            onRequestAllFiles = ::openAllFilesSettings,
            onRequestNotification = ::requestNotificationAccess
        )

        var initialFilePath: String? = null
        var initialTitle = ""
        var initialBaseDir: String? = null
        intent?.data?.let { uri ->
            try {
                val direct = AndroidSafResolver.resolveDirectFile(this, uri)
                if (direct != null) {
                    initialFilePath = direct.absolutePath
                    initialTitle = direct.name
                    if (!AndroidLevelArchive.isZipFile(direct) && !AndroidLevelArchive.isIlytxFile(direct)) {
                        initialBaseDir = direct.parentFile?.absolutePath
                    }
                } else {
                    initialFilePath = uri.toString()
                    initialTitle = AndroidLevelArchive.queryDisplayName(this, uri)
                }
            } catch (e: Exception) {
                DebugLog.log("Failed to inspect intent URI: ${e.message}")
            }
        }

        setContent {
            var isFullscreen by remember { mutableStateOf(false) }
            var settingsOpen by remember { mutableStateOf(false) }

            BackHandler(enabled = isFullscreen) {
                isFullscreen = false
            }
            BackHandler(enabled = settingsOpen) {
                settingsOpen = false
            }

            LaunchedEffect(isFullscreen) {
                applySystemBarsFullscreen(isFullscreen)
            }

            var pendingPickedCallback by remember { mutableStateOf<((FilePickResult) -> Unit)?>(null) }
            var pendingZipCallback by remember { mutableStateOf<((ZipArchiveSelection) -> Unit)?>(null) }
            var pendingErrCallback by remember { mutableStateOf<((String) -> Unit)?>(null) }
            var pendingResourceCallback by remember { mutableStateOf<((String) -> Unit)?>(null) }
            var pendingFolderPrompt by remember { mutableStateOf<PendingFolderPermissionRequest?>(null) }

            val resourceFileLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.OpenDocument()
            ) { uri: Uri? ->
                val cb = pendingResourceCallback
                pendingResourceCallback = null
                if (uri == null || cb == null) return@rememberLauncherForActivityResult
                Thread({
                    try {
                        val direct = AndroidSafResolver.resolveDirectFile(this@MainActivity, uri)
                        val path = direct?.absolutePath ?: AndroidLevelArchive.copyUriToCache(this@MainActivity, uri).file.absolutePath
                        runOnUiThread { cb(path) }
                    } catch (t: Throwable) {
                        DebugLog.log("Resource file pick failed: ${t.message}")
                    }
                }, "ADOKTL-PickResource").apply {
                    isDaemon = true
                    start()
                }
            }

            val treePermissionLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.OpenDocumentTree()
            ) { treeUri: Uri? ->
                val req = pendingFolderPrompt
                pendingFolderPrompt = null
                if (req == null) return@rememberLauncherForActivityResult
                if (treeUri == null) {
                    req.onPicked?.invoke(
                        FilePickResult(
                            json = "",
                            title = req.resolution.displayName,
                            baseUri = null,
                            filePath = req.resolution.documentUri.toString()
                        )
                    )
                    return@rememberLauncherForActivityResult
                }
                Thread({
                    val safRef = AndroidSafResolver.resolveTreeForDocument(
                        context = this@MainActivity,
                        treeUri = treeUri,
                        originalDocUri = req.resolution.documentUri,
                        displayName = req.resolution.displayName
                    )
                    runOnUiThread {
                        req.onPicked?.invoke(
                            FilePickResult(
                                json = "",
                                title = req.resolution.displayName,
                                baseUri = safRef,
                                filePath = req.resolution.documentUri.toString()
                            )
                        )
                    }
                }, "ADOKTL-SafTreeGrant").apply {
                    isDaemon = true
                    start()
                }
            }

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
                        val displayName = AndroidLevelArchive.queryDisplayName(this@MainActivity, uri)
                        val directFile = AndroidSafResolver.resolveDirectFile(this@MainActivity, uri)
                        val sourcePathOrUri = directFile?.absolutePath ?: uri.toString()
                        val kind = AndroidLevelArchive.detectKind(this@MainActivity, uri, displayName)

                        when (kind) {
                            AndroidLevelArchive.InputKind.ZIP -> {
                                val entries = AndroidLevelArchive.inspectZipLevelsFromUri(this@MainActivity, uri)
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
                                                    filePath = sourcePathOrUri,
                                                    archiveEntry = only.entryPath
                                                )
                                            )
                                        }
                                        else -> onZip?.invoke(
                                            ZipArchiveSelection(
                                                filePath = sourcePathOrUri,
                                                archiveName = displayName,
                                                entries = entries
                                            )
                                        )
                                    }
                                }
                            }
                            AndroidLevelArchive.InputKind.ILYTX -> {
                                runOnUiThread {
                                    onPicked?.invoke(
                                        FilePickResult(
                                            json = "",
                                            title = displayName,
                                            baseUri = null,
                                            filePath = sourcePathOrUri
                                        )
                                    )
                                }
                            }
                            AndroidLevelArchive.InputKind.ADOFAI -> {
                                when (
                                    val resolved = AndroidSafResolver.prepareOpenedAdofai(
                                        context = this@MainActivity,
                                        uri = uri,
                                        displayName = displayName
                                    )
                                ) {
                                    is AndroidSafResolver.OpenDocResolution.DirectFile -> {
                                        runOnUiThread {
                                            onPicked?.invoke(
                                                FilePickResult(
                                                    json = "",
                                                    title = resolved.displayName,
                                                    baseUri = resolved.baseDir,
                                                    filePath = resolved.file.absolutePath
                                                )
                                            )
                                        }
                                    }
                                    is AndroidSafResolver.OpenDocResolution.DirectUri -> {
                                        runOnUiThread {
                                            onPicked?.invoke(
                                                FilePickResult(
                                                    json = "",
                                                    title = resolved.displayName,
                                                    baseUri = resolved.baseDir,
                                                    filePath = resolved.uri.toString()
                                                )
                                            )
                                        }
                                    }
                                    is AndroidSafResolver.OpenDocResolution.NeedsFolderPermission -> {
                                        runOnUiThread {
                                            pendingFolderPrompt = PendingFolderPermissionRequest(resolved, onPicked)
                                        }
                                    }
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
                initialBaseDir = initialBaseDir,
                initialFilePath = initialFilePath,
                isFullscreen = isFullscreen,
                onToggleFullscreen = { isFullscreen = !isFullscreen },
                settingsOpen = settingsOpen,
                onSettingsOpenChange = { settingsOpen = it },
                onPickArchiveAwareLevel = { onPicked, onZipChoice, onError ->
                    pendingPickedCallback = onPicked
                    pendingZipCallback = onZipChoice
                    pendingErrCallback = onError
                    documentLauncher.launch(arrayOf("*/*"))
                },
                onPickResourceFile = { onSelected ->
                    pendingResourceCallback = onSelected
                    resourceFileLauncher.launch(arrayOf("*/*"))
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

            val folderReq = pendingFolderPrompt
            if (folderReq != null) {
                val isZh = Locale.getDefault().language.startsWith("zh", ignoreCase = true)
                ADOKTLTheme(darkTheme = true) {
                    AlertDialog(
                        onDismissRequest = {
                            val req = pendingFolderPrompt
                            pendingFolderPrompt = null
                            req?.onPicked?.invoke(
                                FilePickResult(
                                    json = "",
                                    title = req.resolution.displayName,
                                    baseUri = null,
                                    filePath = req.resolution.documentUri.toString()
                                )
                            )
                        },
                        title = {
                            Text(if (isZh) "需要授权谱面目录" else "Folder Access Needed")
                        },
                        text = {
                            Text(
                                if (isZh) {
                                    "当前谱面引用了同目录下的音频或贴图资源。受 Android 安全限制，单个文件无法直接读取同目录资源。\n\n请选择一次该谱面所在文件夹（若在设置中开启“所有文件访问权限”，后续加载谱面无需再逐次授权）。"
                                } else {
                                    "This chart references companion audio or image files. Under Android Scoped Storage, opening a single document does not grant sibling file access.\n\nGrant folder access once (or enable All Files Access in Settings to skip folder prompts)."
                                }
                            )
                        },
                        confirmButton = {
                            Button(onClick = {
                                try {
                                    treePermissionLauncher.launch(folderReq.resolution.initialFolderUri)
                                } catch (_: Throwable) {
                                    treePermissionLauncher.launch(null)
                                }
                            }) {
                                Text(if (isZh) "授权文件夹" else "Grant Folder")
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = {
                                val req = pendingFolderPrompt
                                pendingFolderPrompt = null
                                req?.onPicked?.invoke(
                                    FilePickResult(
                                        json = "",
                                        title = req.resolution.displayName,
                                        baseUri = null,
                                        filePath = req.resolution.documentUri.toString()
                                    )
                                )
                            }) {
                                Text(if (isZh) "仅加载谱面" else "Chart Only")
                            }
                        }
                    )
                }
            }
        }
    }

    private fun applySystemBarsFullscreen(fullscreen: Boolean) {
        requestedOrientation = if (fullscreen) {
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        } else {
            ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
        WindowCompat.setDecorFitsSystemWindows(window, false)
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
                    val levels = adofaiFiles.map { (fileUri, displayTitle, parentDocId) ->
                        val direct = AndroidSafResolver.resolveDirectFile(context, fileUri)
                        LevelEntry(
                            json = "",
                            title = displayTitle,
                            baseUri = direct?.parentFile?.absolutePath ?: AndroidSafResolver.encodeSafRef(uri, parentDocId),
                            filePath = direct?.absolutePath ?: fileUri.toString()
                        )
                    }
                    if (levels.isNotEmpty()) {
                        android.os.Handler(context.mainLooper).post {
                            onResult(
                                FilePickResult(
                                    json = "",
                                    title = levels.first().title,
                                    baseUri = levels.first().baseUri ?: uri.toString(),
                                    levels = levels,
                                    filePath = if (levels.size == 1) levels.first().filePath else null
                                )
                            )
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
    parentDocId: String? = null,
    relPrefix: String = ""
): List<Triple<Uri, String, String>> {
    val result = mutableListOf<Triple<Uri, String, String>>()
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
                val nextPrefix = if (relPrefix.isEmpty()) name else "$relPrefix/$name"
                result.addAll(findAllAdofai(context, treeUri, childId, nextPrefix))
            } else if (name.endsWith(".adofai", ignoreCase = true)) {
                val title = if (relPrefix.isEmpty()) name else "$relPrefix/$name"
                result.add(Triple(DocumentsContract.buildDocumentUriUsingTree(treeUri, childId), title, docId))
            }
        }
    }
    return result
}
