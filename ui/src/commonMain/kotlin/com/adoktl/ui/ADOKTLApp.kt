package com.adoktl.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import com.adoktl.resources.ResourcePackManager
import com.adoktl.settings.AppSettings
import com.adoktl.settings.SettingsStore
import com.adoktl.ui.i18n.LocalStrings
import com.adoktl.ui.i18n.resolveStrings
import com.adoktl.ui.screens.ResourceSetupScreen
import com.adoktl.ui.screens.SettingsScreen
import com.adoktl.ui.theme.ADOKTLTheme
import com.adoktl.ui.theme.AdoktlMotion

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
    settingsOpen: Boolean? = null,
    onSettingsOpenChange: ((Boolean) -> Unit)? = null,
    onPickLevel: (((FilePickResult) -> Unit) -> Unit)? = null,
    onPickArchiveAwareLevel: ((onPicked: (FilePickResult) -> Unit, onZipChoice: (ZipArchiveSelection) -> Unit, onError: (String) -> Unit) -> Unit)? = null,
    onPickResourceFile: (((String) -> Unit) -> Unit)? = null,
    filePickerButton: @Composable (onResult: (FilePickResult) -> Unit) -> Unit = {},
    gameViewFactory: @Composable (
        levelJson: String,
        baseDir: String?,
        filePath: String?,
        archiveEntry: String?,
        controls: GameControls
    ) -> Unit = { _, _, _, _, _ -> }
) {
    LaunchedEffect(Unit) {
        ResourcePackManager.initializeIfNeeded()
    }
    val resourceState by ResourcePackManager.state.collectAsState()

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
    var appSettings by remember { mutableStateOf(SettingsStore.load()) }
    fun updateSettings(updated: AppSettings) {
        appSettings = updated
        SettingsStore.save(updated)
    }
    var internalShowSettings by remember { mutableStateOf(false) }
    val showSettings = settingsOpen ?: internalShowSettings
    fun setShowSettings(open: Boolean) {
        internalShowSettings = open
        onSettingsOpenChange?.invoke(open)
    }
    var pendingZipSelection by remember { mutableStateOf<ZipArchiveSelection?>(null) }
    var openErrorMessage by remember { mutableStateOf<String?>(null) }

    val gameControls = remember { GameControls() }
    gameControls.appSettings = appSettings
    gameControls.overlayDialogOpen = showSettings || pendingZipSelection != null || openErrorMessage != null || (currentScreen !is Screen.Game)
    gameControls.isFullscreen = isFullscreen
    gameControls.onToggleFullscreen = onToggleFullscreen
    gameControls.onOpenSettings = { setShowSettings(true) }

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

    val strings = remember(appSettings.language, resourceState) {
        resolveStrings(appSettings.language, resourceState.availableLanguages)
    }

    CompositionLocalProvider(LocalStrings provides strings) {
        ADOKTLTheme(
            colorMode = appSettings.colorMode,
            dynamicColor = appSettings.dynamicColor,
            themePreset = appSettings.themePreset,
            amoledDark = appSettings.amoledDark
        ) {
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = MaterialTheme.colorScheme.background
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    val settingsVisible = resourceState.isReady && showSettings
                    val mainContainerScale by animateFloatAsState(
                        targetValue = if (settingsVisible) 0.90f else 1f,
                        animationSpec = AdoktlMotion.defaultSpatialSpec()
                    )
                    val mainContainerAlpha by animateFloatAsState(
                        targetValue = if (settingsVisible) 0.55f else 1f,
                        animationSpec = AdoktlMotion.defaultEffectsSpec()
                    )
                    val mainContainerShiftFraction by animateFloatAsState(
                        targetValue = if (settingsVisible) -0.18f else 0f,
                        animationSpec = AdoktlMotion.defaultSpatialSpec()
                    )

                    AnimatedContent(
                        targetState = resourceState.isReady,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                scaleX = mainContainerScale
                                scaleY = mainContainerScale
                                alpha = mainContainerAlpha
                                translationX = size.width * mainContainerShiftFraction
                            },
                        transitionSpec = {
                            (fadeIn(AdoktlMotion.defaultEffectsSpec()) +
                                scaleIn(initialScale = 0.95f, animationSpec = AdoktlMotion.defaultSpatialSpec())) togetherWith
                                fadeOut(AdoktlMotion.fastEffectsSpec())
                        },
                        label = "ResourceGateTransition"
                    ) { isReady ->
                        if (!isReady) {
                            ResourceSetupScreen(
                                languageSetting = appSettings.language,
                                onLanguageChange = { updateSettings(appSettings.copy(language = it)) },
                                onRequestImportResource = { controller ->
                                    onPickResourceFile?.invoke { selectedPath ->
                                        controller.importLocalFile(selectedPath, strings.resourceInvalidError)
                                    }
                                }
                            )
                        } else {
                            AnimatedContent(
                                targetState = currentScreen,
                                contentKey = { screen ->
                                    when (screen) {
                                        is Screen.Welcome -> "welcome"
                                        is Screen.LevelSelect -> "level_select"
                                        is Screen.Game -> "game:${screen.filePath ?: ""}:${screen.archiveEntry ?: ""}:${screen.title}"
                                    }
                                },
                                transitionSpec = {
                                    val depth: (Screen) -> Int = {
                                        when (it) {
                                            is Screen.Welcome -> 0
                                            is Screen.LevelSelect -> 1
                                            is Screen.Game -> 2
                                        }
                                    }
                                    when {
                                        initialState is Screen.Game -> {
                                            // Heavyweight AWT/GL surfaces are not clipped by Compose layers; exit immediately to avoid edge residue.
                                            (fadeIn(AdoktlMotion.fastEffectsSpec()) + scaleIn(
                                                animationSpec = AdoktlMotion.fastSpatialSpec(),
                                                initialScale = 0.96f
                                            )) togetherWith ExitTransition.None
                                        }
                                        targetState is Screen.Game -> {
                                            fadeIn(AdoktlMotion.fastEffectsSpec()) togetherWith fadeOut(AdoktlMotion.fastEffectsSpec())
                                        }
                                        depth(targetState) >= depth(initialState) -> {
                                            slideInHorizontally(
                                                animationSpec = AdoktlMotion.defaultSpatialSpec(),
                                                initialOffsetX = { it }
                                            ) togetherWith (
                                                slideOutHorizontally(
                                                    animationSpec = AdoktlMotion.defaultSpatialSpec(),
                                                    targetOffsetX = { -it / 3 }
                                                ) + scaleOut(
                                                    animationSpec = AdoktlMotion.defaultSpatialSpec(),
                                                    targetScale = 0.86f
                                                ) + fadeOut(AdoktlMotion.defaultEffectsSpec())
                                            )
                                        }
                                        else -> {
                                            (slideInHorizontally(
                                                animationSpec = AdoktlMotion.defaultSpatialSpec(),
                                                initialOffsetX = { -it / 3 }
                                            ) + scaleIn(
                                                animationSpec = AdoktlMotion.defaultSpatialSpec(),
                                                initialScale = 0.86f
                                            ) + fadeIn(AdoktlMotion.defaultEffectsSpec())) togetherWith
                                                slideOutHorizontally(
                                                    animationSpec = AdoktlMotion.defaultSpatialSpec(),
                                                    targetOffsetX = { it }
                                                )
                                        }
                                    }
                                },
                                label = "MainScreenTransition"
                            ) { screen ->
                                when (screen) {
                                    is Screen.Welcome -> WelcomeScreen(
                                        onOpenLevel = openLevelAction,
                                        onOpenSettings = { setShowSettings(true) },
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
                            }
                        }
                    }

                    AnimatedVisibility(
                        visible = settingsVisible,
                        enter = slideInHorizontally(
                            animationSpec = AdoktlMotion.defaultSpatialSpec(),
                            initialOffsetX = { it }
                        ) + fadeIn(AdoktlMotion.fastEffectsSpec()),
                        exit = slideOutHorizontally(
                            animationSpec = AdoktlMotion.defaultSpatialSpec(),
                            targetOffsetX = { it }
                        ) + fadeOut(AdoktlMotion.fastEffectsSpec())
                    ) {
                        SettingsScreen(
                            settings = appSettings,
                            onUpdateSettings = ::updateSettings,
                            onRequestImportResource = { controller ->
                                onPickResourceFile?.invoke { selectedPath ->
                                    controller.importLocalFile(selectedPath, strings.resourceInvalidError)
                                }
                            },
                            onBack = { setShowSettings(false) }
                        )
                    }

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
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            icon = {
                                Icon(
                                    imageVector = Icons.Default.ErrorOutline,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error
                                )
                            },
                            title = { Text(strings.importErrorTitle) },
                            text = { Text(displayErr) },
                            confirmButton = {
                                FilledTonalButton(onClick = { openErrorMessage = null }) {
                                    Text(strings.close)
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}
