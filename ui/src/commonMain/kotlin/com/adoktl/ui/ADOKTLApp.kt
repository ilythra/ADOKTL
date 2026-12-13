package com.adoktl.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.adoktl.settings.AppSettings
import com.adoktl.ui.i18n.LocalStrings
import com.adoktl.ui.i18n.resolveStrings
import com.adoktl.ui.screens.SettingsDialog
import com.adoktl.ui.theme.ADOKTLTheme

sealed class Screen {
    data object Welcome : Screen()
    data object LevelSelect : Screen()
    data class Game(
        val levelJson: String,
        val title: String = "",
        val baseUri: String? = null,
        val filePath: String? = null,
        val archiveEntry: String? = null
    ) : Screen()
}

@Composable
fun ADOKTLApp(
    initialLevelJson: String? = null,
    initialTitle: String = "",
    initialBaseDir: String? = null,
    initialFilePath: String? = null,
    initialArchiveEntry: String? = null,
    isFullscreen: Boolean = false,
    onToggleFullscreen: () -> Unit = {},
    onPickLevel: (((FilePickResult) -> Unit) -> Unit)? = null,
    onPickArchiveAwareLevel: ((onPicked: (FilePickResult) -> Unit, onZipChoice: (ZipArchiveSelection) -> Unit, onError: (String) -> Unit) -> Unit)? = null,
    filePickerButton: @Composable (onResult: (FilePickResult) -> Unit) -> Unit = {},
    gameViewFactory: @Composable (
        levelJson: String,
        baseDir: String?,
        filePath: String?,
        archiveEntry: String?,
        controls: GameControls
    ) -> Unit = { _, _, _, _, _ -> }
) {
    var currentScreen by remember {
        mutableStateOf<Screen>(
            if (initialLevelJson != null || initialFilePath != null) {
                Screen.Game(
                    levelJson = initialLevelJson ?: "",
                    title = initialTitle,
                    baseUri = initialBaseDir,
                    filePath = initialFilePath,
                    archiveEntry = initialArchiveEntry
                )
            } else {
                Screen.Welcome
            }
        )
    }
    var recentResults by remember { mutableStateOf(listOf<FilePickResult>()) }
    var appSettings by remember { mutableStateOf(AppSettings()) }
    var showSettings by remember { mutableStateOf(false) }
    var pendingZipSelection by remember { mutableStateOf<ZipArchiveSelection?>(null) }
    var openErrorMessage by remember { mutableStateOf<String?>(null) }

    val gameControls = remember { GameControls() }
    gameControls.appSettings = appSettings
    gameControls.overlayDialogOpen = showSettings || pendingZipSelection != null || openErrorMessage != null
    gameControls.isFullscreen = isFullscreen
    gameControls.onToggleFullscreen = onToggleFullscreen
    gameControls.onOpenSettings = { showSettings = true }

    fun recentKey(r: FilePickResult): String = when {
        r.archiveEntry != null && r.filePath != null -> "${r.filePath}!/${r.archiveEntry}"
        else -> r.filePath ?: r.title
    }

    fun openPickedLevel(result: FilePickResult) {
        val key = recentKey(result)
        recentResults = (listOf(result) + recentResults.filter { recentKey(it) != key }).take(10)
        currentScreen = Screen.Game(
            levelJson = result.json,
            title = result.title,
            baseUri = result.baseUri,
            filePath = result.filePath,
            archiveEntry = result.archiveEntry
        )
    }

    val openLevelAction: () -> Unit = {
        when {
            onPickArchiveAwareLevel != null -> {
                onPickArchiveAwareLevel(
                    { result -> openPickedLevel(result) },
                    { selection -> pendingZipSelection = selection },
                    { err -> openErrorMessage = err }
                )
            }
            onPickLevel != null -> {
                onPickLevel { result -> openPickedLevel(result) }
            }
            else -> {
                currentScreen = Screen.LevelSelect
            }
        }
    }
    gameControls.onOpenLevel = openLevelAction

    val strings = remember(appSettings.language) { resolveStrings(appSettings.language) }

    CompositionLocalProvider(LocalStrings provides strings) {
        ADOKTLTheme(darkTheme = true) {
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = MaterialTheme.colorScheme.background
            ) {
                when (val screen = currentScreen) {
                    is Screen.Welcome -> WelcomeScreen(
                        onOpenLevel = openLevelAction,
                        onOpenSettings = { showSettings = true },
                        onRecentLevel = { key ->
                            val found = recentResults.firstOrNull { recentKey(it) == key }
                            if (found != null) {
                                openPickedLevel(found)
                            }
                        },
                        recentFiles = recentResults.map { recentKey(it) }
                    )

                    is Screen.LevelSelect -> LevelSelectScreen(
                        onBack = { currentScreen = Screen.Welcome },
                        onFileSelected = { result -> openPickedLevel(result) },
                        filePickerButton = filePickerButton
                    )

                    is Screen.Game -> {
                        gameControls.onBack = { currentScreen = Screen.Welcome }
                        GameScreen(
                            levelPath = screen.title.ifEmpty { strings.unknownLevel },
                            onBack = { currentScreen = Screen.Welcome },
                            controls = gameControls,
                            gameView = {
                                gameViewFactory(screen.levelJson, screen.baseUri, screen.filePath, screen.archiveEntry, gameControls)
                            }
                        )
                    }
                }

                SettingsDialog(
                    isOpen = showSettings,
                    settings = appSettings,
                    onUpdateSettings = { updated -> appSettings = updated },
                    onClose = { showSettings = false }
                )

                ZipLevelSelectDialog(
                    selection = pendingZipSelection,
                    onSelect = { chosen ->
                        val sel = pendingZipSelection
                        pendingZipSelection = null
                        if (sel != null) {
                            val entryName = chosen.entryPath.replace('\\', '/').substringAfterLast('/')
                            openPickedLevel(
                                FilePickResult(
                                    json = "",
                                    title = "${sel.archiveName} · $entryName",
                                    baseUri = null,
                                    filePath = sel.filePath,
                                    archiveEntry = chosen.entryPath
                                )
                            )
                        }
                    },
                    onCancel = { pendingZipSelection = null }
                )

                openErrorMessage?.let { rawErr ->
                    val displayErr = if (rawErr == "NO_LEVELS_IN_ZIP") strings.zipNoLevelsError else rawErr
                    AlertDialog(
                        onDismissRequest = { openErrorMessage = null },
                        title = { Text(strings.importErrorTitle) },
                        text = { Text(displayErr) },
                        confirmButton = {
                            TextButton(onClick = { openErrorMessage = null }) {
                                Text(strings.close)
                            }
                        }
                    )
                }
            }
        }
    }
}
