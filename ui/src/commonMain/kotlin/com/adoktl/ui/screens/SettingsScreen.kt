package com.adoktl.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Animation
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.ColorLens
import androidx.compose.material.icons.filled.Contrast
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.adoktl.resources.ResourcePackManager
import com.adoktl.resources.ResourceSource
import com.adoktl.settings.AppSettings
import com.adoktl.ui.components.CardGroup
import com.adoktl.ui.components.CardGroupBadge
import com.adoktl.ui.components.CardGroupIcon
import com.adoktl.ui.components.ConnectedSegmentedButtons
import com.adoktl.ui.components.MaterialChoiceChips
import com.adoktl.ui.components.PresetThemeSwatch
import com.adoktl.ui.components.switchItem
import com.adoktl.ui.i18n.LocalStrings
import com.adoktl.ui.i18n.languageDisplayName
import com.adoktl.ui.i18n.matchAvailableLanguage
import com.adoktl.ui.theme.AdoktlColors
import com.adoktl.ui.theme.ThemePreset
import com.adoktl.ui.theme.supportsDynamicColor
import com.adoktl.version.BuildVersion
import com.adoktl.version.ReleaseChannel
import com.adoktl.version.UpdateCheckResult
import com.adoktl.version.UpdateChecker

private enum class SettingsPage {
    HOME,
    APPEARANCE,
    RENDERING,
    VISUAL,
    AUDIO,
    RESOURCES,
    ABOUT
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    settings: AppSettings,
    onUpdateSettings: (AppSettings) -> Unit,
    onRequestImportResource: (ResourceTransferController) -> Unit,
    onBack: () -> Unit
) {
    val strings = LocalStrings.current
    val uriHandler = LocalUriHandler.current
    val resourceState by ResourcePackManager.state.collectAsState()
    val transferController = remember { ResourceTransferController() }
    var updateState by remember { mutableStateOf<UpdateCheckResult>(UpdateCheckResult.Idle) }
    var subPage by remember { mutableStateOf(SettingsPage.HOME) }
    var aboutEmblemToggled by remember { mutableStateOf(false) }
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    fun triggerUpdateCheck() {
        if (updateState is UpdateCheckResult.Checking) return
        updateState = UpdateCheckResult.Checking
        Thread({
            updateState = UpdateChecker.checkSync(BuildVersion.CURRENT)
        }, "ADOKTL-UpdateCheck").apply {
            isDaemon = true
            start()
        }
    }

    val currentTitle = when (subPage) {
        SettingsPage.HOME -> strings.settings
        SettingsPage.APPEARANCE -> strings.sectionGeneral
        SettingsPage.RENDERING -> strings.sectionRendering
        SettingsPage.VISUAL -> strings.sectionVisualTrail
        SettingsPage.AUDIO -> strings.sectionAudioLoading
        SettingsPage.RESOURCES -> strings.sectionResources
        SettingsPage.ABOUT -> strings.sectionAbout
    }

    val availableLanguages = remember(resourceState) {
        if (resourceState.isReady) resourceState.availableLanguages else listOf("en", "zh-CN")
    }
    val selectedLanguageOption = if (settings.language.equals("auto", ignoreCase = true)) {
        "auto"
    } else {
        matchAvailableLanguage(settings.language, availableLanguages)
    }
    val languageOptions = remember(availableLanguages, strings) {
        buildList {
            add("auto" to strings.langAuto)
            availableLanguages.forEach { code ->
                add(code to strings.languageDisplayName(code))
            }
        }
    }
    val languageSummary = if (selectedLanguageOption == "auto") {
        strings.langAuto
    } else {
        strings.languageDisplayName(selectedLanguageOption)
    }
    val colorModeSummary = when (settings.colorMode.lowercase()) {
        "light" -> strings.colorModeLight
        "dark" -> strings.colorModeDark
        else -> strings.colorModeSystem
    }
    val rendererSummary = when (settings.renderer.lowercase()) {
        "opengl" -> strings.rendererOpenGl
        else -> strings.rendererAuto
    }
    val pipelineSummary = when (settings.renderMethod.lowercase()) {
        "sync" -> strings.pipelineSync
        else -> strings.pipelineAsync
    }
    val framerateSummary = when (settings.targetFramerate.lowercase()) {
        "auto" -> strings.framerateAuto
        "unlimited" -> strings.framerateUnlimited
        else -> "${settings.targetFramerate} FPS"
    }
    val sourceSummary = when (resourceState.source) {
        ResourceSource.EXTERNAL -> strings.resourceStatusExternal
        ResourceSource.BUNDLED -> strings.resourceStatusBundled
        ResourceSource.TEST_DIR -> strings.resourceStatusBundled
        ResourceSource.NONE -> strings.resourceStatusMissing
    }
    val channelSummary = when (BuildVersion.CHANNEL) {
        ReleaseChannel.STABLE -> strings.channelStable
        ReleaseChannel.BETA -> strings.channelBeta
        ReleaseChannel.ALPHA -> strings.channelAlpha
    }
    val variantSummary = if (BuildVersion.CURRENT.isFullVariant) {
        strings.variantFull
    } else {
        strings.variantBase
    }

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = AdoktlColors.pageContainerColor,
        topBar = {
            LargeTopAppBar(
                title = {
                    AnimatedContent(
                        targetState = currentTitle,
                        transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(140)) },
                        label = "SettingsTitleTransition"
                    ) { titleText ->
                        Text(
                            text = titleText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = {
                            if (subPage != SettingsPage.HOME) {
                                subPage = SettingsPage.HOME
                            } else {
                                onBack()
                            }
                        }
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = strings.back
                        )
                    }
                },
                scrollBehavior = scrollBehavior,
                colors = AdoktlColors.topBarColors
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            AnimatedContent(
                targetState = subPage,
                modifier = Modifier
                    .widthIn(max = 760.dp)
                    .fillMaxSize(),
                transitionSpec = {
                    val toSubPage = targetState != SettingsPage.HOME && initialState == SettingsPage.HOME
                    if (toSubPage) {
                        (slideInHorizontally(
                            animationSpec = spring(dampingRatio = 0.88f, stiffness = 430f),
                            initialOffsetX = { (it * 0.25f).toInt() }
                        ) + fadeIn(tween(220)) + scaleIn(initialScale = 0.97f, animationSpec = tween(220))) togetherWith
                            (slideOutHorizontally(
                                animationSpec = tween(190),
                                targetOffsetX = { -(it * 0.14f).toInt() }
                            ) + fadeOut(tween(170)))
                    } else {
                        (slideInHorizontally(
                            animationSpec = spring(dampingRatio = 0.88f, stiffness = 430f),
                            initialOffsetX = { -(it * 0.20f).toInt() }
                        ) + fadeIn(tween(220))) togetherWith
                            (slideOutHorizontally(
                                animationSpec = tween(210),
                                targetOffsetX = { (it * 0.25f).toInt() }
                            ) + fadeOut(tween(170)) + scaleOut(targetScale = 0.97f, animationSpec = tween(170)))
                    }
                },
                label = "SettingsSubPageTransition"
            ) { page ->
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(20.dp)
                ) {
                    when (page) {
                        SettingsPage.HOME -> {
                            item("categories_core") {
                                val primaryBg = MaterialTheme.colorScheme.primaryContainer
                                val primaryFg = MaterialTheme.colorScheme.onPrimaryContainer
                                val secondaryBg = MaterialTheme.colorScheme.secondaryContainer
                                val secondaryFg = MaterialTheme.colorScheme.onSecondaryContainer
                                val tertiaryBg = MaterialTheme.colorScheme.tertiaryContainer
                                val tertiaryFg = MaterialTheme.colorScheme.onTertiaryContainer

                                CardGroup {
                                    item(
                                        onClick = { subPage = SettingsPage.APPEARANCE },
                                        leadingContent = {
                                            CardGroupIcon(Icons.Default.Palette, containerColor = primaryBg, contentColor = primaryFg)
                                        },
                                        supportingContent = { Text("$languageSummary · $colorModeSummary") },
                                        trailingContent = {
                                            Icon(Icons.Default.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    ) {
                                        Text(strings.sectionGeneral)
                                    }

                                    item(
                                        onClick = { subPage = SettingsPage.RENDERING },
                                        leadingContent = {
                                            CardGroupIcon(Icons.Default.Tune, containerColor = secondaryBg, contentColor = secondaryFg)
                                        },
                                        supportingContent = { Text("$rendererSummary · $pipelineSummary · $framerateSummary") },
                                        trailingContent = {
                                            Icon(Icons.Default.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    ) {
                                        Text(strings.sectionRendering)
                                    }

                                    item(
                                        onClick = { subPage = SettingsPage.VISUAL },
                                        leadingContent = {
                                            CardGroupIcon(Icons.Default.Animation, containerColor = tertiaryBg, contentColor = tertiaryFg)
                                        },
                                        supportingContent = {
                                            val trailSummary = if (settings.showTrail) {
                                                if (settings.trailSampleMode == "fixed") strings.trailSamplingFixed else strings.trailSamplingBpm
                                            } else {
                                                strings.cancel
                                            }
                                            val parts = buildList {
                                                if (settings.showTrail) add("${strings.planetTrailTitle} ($trailSummary)")
                                                if (settings.showStats) add(strings.fpsHudTitle)
                                            }
                                            if (parts.isNotEmpty()) Text(parts.joinToString(" · "))
                                        },
                                        trailingContent = {
                                            Icon(Icons.Default.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    ) {
                                        Text(strings.sectionVisualTrail)
                                    }

                                    item(
                                        onClick = { subPage = SettingsPage.AUDIO },
                                        leadingContent = {
                                            CardGroupIcon(Icons.Default.GraphicEq, containerColor = primaryBg, contentColor = primaryFg)
                                        },
                                        supportingContent = {
                                            val loaderLabel = if (settings.loadMethod == "sync") strings.loaderSync else strings.loaderAsync
                                            Text("${strings.chartLoader}: $loaderLabel")
                                        },
                                        trailingContent = {
                                            Icon(Icons.Default.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    ) {
                                        Text(strings.sectionAudioLoading)
                                    }
                                }
                            }

                            item("categories_system") {
                                val secondaryBg = MaterialTheme.colorScheme.secondaryContainer
                                val secondaryFg = MaterialTheme.colorScheme.onSecondaryContainer
                                val tertiaryBg = MaterialTheme.colorScheme.tertiaryContainer
                                val tertiaryFg = MaterialTheme.colorScheme.onTertiaryContainer

                                CardGroup {
                                    item(
                                        onClick = { subPage = SettingsPage.RESOURCES },
                                        leadingContent = {
                                            CardGroupIcon(Icons.Default.Inventory2, containerColor = secondaryBg, contentColor = secondaryFg)
                                        },
                                        supportingContent = { Text(sourceSummary) },
                                        trailingContent = {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                if (resourceState.versionTag.isNotBlank()) {
                                                    CardGroupBadge(text = resourceState.versionTag)
                                                }
                                                Icon(Icons.Default.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                        }
                                    ) {
                                        Text(strings.sectionResources)
                                    }

                                    item(
                                        onClick = { subPage = SettingsPage.ABOUT },
                                        leadingContent = {
                                            CardGroupIcon(Icons.Default.Info, containerColor = tertiaryBg, contentColor = tertiaryFg)
                                        },
                                        supportingContent = {
                                            Text("${BuildVersion.DISPLAY_VERSION} · $channelSummary · $variantSummary")
                                        },
                                        trailingContent = {
                                            Icon(Icons.Default.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    ) {
                                        Text(strings.sectionAbout)
                                    }
                                }
                            }
                        }

                        SettingsPage.APPEARANCE -> {
                            item("appearance_lang_mode") {
                                val badgeBg = MaterialTheme.colorScheme.primaryContainer
                                val badgeFg = MaterialTheme.colorScheme.onPrimaryContainer
                                CardGroup {
                                    formItem(
                                        leadingContent = { CardGroupIcon(Icons.Default.Language, containerColor = badgeBg, contentColor = badgeFg) },
                                        headlineContent = { Text(strings.languageLabel) }
                                    ) {
                                        if (languageOptions.size <= 3) {
                                            ConnectedSegmentedButtons(
                                                options = languageOptions,
                                                selected = selectedLanguageOption,
                                                onSelect = { onUpdateSettings(settings.copy(language = it)) }
                                            )
                                        } else {
                                            MaterialChoiceChips(
                                                options = languageOptions,
                                                selected = selectedLanguageOption,
                                                onSelect = { onUpdateSettings(settings.copy(language = it)) }
                                            )
                                        }
                                    }
                                    formItem(
                                        leadingContent = { CardGroupIcon(Icons.Default.DarkMode, containerColor = badgeBg, contentColor = badgeFg) },
                                        headlineContent = { Text(strings.colorModeLabel) }
                                    ) {
                                        ConnectedSegmentedButtons(
                                            options = listOf(
                                                "system" to strings.colorModeSystem,
                                                "light" to strings.colorModeLight,
                                                "dark" to strings.colorModeDark
                                            ),
                                            selected = settings.colorMode,
                                            onSelect = { onUpdateSettings(settings.copy(colorMode = it)) }
                                        )
                                    }
                                }
                            }

                            item("appearance_palette") {
                                val badgeBg = MaterialTheme.colorScheme.primaryContainer
                                val badgeFg = MaterialTheme.colorScheme.onPrimaryContainer
                                CardGroup(title = { Text(strings.themePresetLabel) }) {
                                    if (supportsDynamicColor()) {
                                        switchItem(
                                            checked = settings.dynamicColor,
                                            onCheckedChange = { onUpdateSettings(settings.copy(dynamicColor = it)) },
                                            leadingContent = { CardGroupIcon(Icons.Default.ColorLens, containerColor = badgeBg, contentColor = badgeFg) },
                                            headlineContent = { Text(strings.dynamicColorTitle) },
                                            supportingContent = {
                                                Text(strings.dynamicColorSubtitle.ifBlank { "Material You" })
                                            }
                                        )
                                    }
                                    if (!supportsDynamicColor() || !settings.dynamicColor) {
                                        formItem(
                                            leadingContent = { CardGroupIcon(Icons.Default.Palette, containerColor = badgeBg, contentColor = badgeFg) },
                                            headlineContent = { Text(strings.themePresetLabel) }
                                        ) {
                                            FlowRow(
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                verticalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                ThemePreset.entries.forEach { preset ->
                                                    val selected = preset.id.equals(settings.themePreset, ignoreCase = true)
                                                    val label = when (preset) {
                                                        ThemePreset.OCEAN -> strings.themePresetOcean
                                                        ThemePreset.SAKURA -> strings.themePresetSakura
                                                        ThemePreset.FOREST -> strings.themePresetForest
                                                        ThemePreset.AMBER -> strings.themePresetAmber
                                                        ThemePreset.SLATE -> strings.themePresetSlate
                                                    }
                                                    PresetThemeSwatch(
                                                        preset = preset,
                                                        label = label,
                                                        selected = selected,
                                                        onClick = { onUpdateSettings(settings.copy(themePreset = preset.id)) }
                                                    )
                                                }
                                            }
                                        }
                                    }
                                    switchItem(
                                        checked = settings.amoledDark,
                                        onCheckedChange = { onUpdateSettings(settings.copy(amoledDark = it)) },
                                        leadingContent = { CardGroupIcon(Icons.Default.Contrast, containerColor = badgeBg, contentColor = badgeFg) },
                                        headlineContent = { Text(strings.amoledDarkTitle) },
                                        supportingContent = strings.amoledDarkSubtitle.takeIf { it.isNotBlank() }?.let { { Text(it) } }
                                    )
                                }
                            }
                        }

                        SettingsPage.RENDERING -> {
                            item("rendering_settings") {
                                val badgeBg = MaterialTheme.colorScheme.secondaryContainer
                                val badgeFg = MaterialTheme.colorScheme.onSecondaryContainer
                                CardGroup {
                                    formItem(
                                        leadingContent = { CardGroupIcon(Icons.Default.Tune, containerColor = badgeBg, contentColor = badgeFg) },
                                        headlineContent = { Text(strings.rendererBackend) }
                                    ) {
                                        ConnectedSegmentedButtons(
                                            options = listOf("auto" to strings.rendererAuto, "opengl" to strings.rendererOpenGl),
                                            selected = settings.renderer,
                                            onSelect = { onUpdateSettings(settings.copy(renderer = it)) }
                                        )
                                    }
                                    formItem(
                                        leadingContent = { CardGroupIcon(Icons.Default.Tune, containerColor = badgeBg, contentColor = badgeFg) },
                                        headlineContent = { Text(strings.renderPipeline) }
                                    ) {
                                        ConnectedSegmentedButtons(
                                            options = listOf("sync" to strings.pipelineSync, "async" to strings.pipelineAsync),
                                            selected = settings.renderMethod,
                                            onSelect = { onUpdateSettings(settings.copy(renderMethod = it)) }
                                        )
                                    }
                                    formItem(
                                        leadingContent = { CardGroupIcon(Icons.Default.Speed, containerColor = badgeBg, contentColor = badgeFg) },
                                        headlineContent = { Text(strings.targetFramerate) }
                                    ) {
                                        MaterialChoiceChips(
                                            options = listOf(
                                                "auto" to strings.framerateAuto,
                                                "30" to "30",
                                                "60" to "60",
                                                "120" to "120",
                                                "144" to "144",
                                                "165" to "165",
                                                "240" to "240",
                                                "unlimited" to strings.framerateUnlimited
                                            ),
                                            selected = settings.targetFramerate,
                                            onSelect = { onUpdateSettings(settings.copy(targetFramerate = it)) }
                                        )
                                    }
                                }
                            }
                        }

                        SettingsPage.VISUAL -> {
                            item("visual_settings") {
                                val badgeBg = MaterialTheme.colorScheme.tertiaryContainer
                                val badgeFg = MaterialTheme.colorScheme.onTertiaryContainer
                                CardGroup {
                                    switchItem(
                                        checked = settings.showTrail,
                                        onCheckedChange = { onUpdateSettings(settings.copy(showTrail = it)) },
                                        leadingContent = { CardGroupIcon(Icons.Default.Animation, containerColor = badgeBg, contentColor = badgeFg) },
                                        headlineContent = { Text(strings.planetTrailTitle) },
                                        supportingContent = strings.planetTrailSubtitle.takeIf { it.isNotBlank() }?.let { { Text(it) } }
                                    )
                                    if (settings.showTrail) {
                                        formItem(
                                            leadingContent = { CardGroupIcon(Icons.Default.Animation, containerColor = badgeBg, contentColor = badgeFg) },
                                            headlineContent = { Text(strings.trailSampling) }
                                        ) {
                                            ConnectedSegmentedButtons(
                                                options = listOf(
                                                    "bpm" to strings.trailSamplingBpm,
                                                    "fixed" to strings.trailSamplingFixed
                                                ),
                                                selected = settings.trailSampleMode,
                                                onSelect = { onUpdateSettings(settings.copy(trailSampleMode = it)) }
                                            )
                                        }
                                    }
                                    switchItem(
                                        checked = settings.showStats,
                                        onCheckedChange = { onUpdateSettings(settings.copy(showStats = it)) },
                                        leadingContent = { CardGroupIcon(Icons.Default.Speed, containerColor = badgeBg, contentColor = badgeFg) },
                                        headlineContent = { Text(strings.fpsHudTitle) },
                                        supportingContent = strings.fpsHudSubtitle.takeIf { it.isNotBlank() }?.let { { Text(it) } }
                                    )
                                }
                            }
                        }

                        SettingsPage.AUDIO -> {
                            item("audio_settings") {
                                val badgeBg = MaterialTheme.colorScheme.primaryContainer
                                val badgeFg = MaterialTheme.colorScheme.onPrimaryContainer
                                CardGroup {
                                    switchItem(
                                        checked = settings.hitsoundEnabled,
                                        onCheckedChange = { onUpdateSettings(settings.copy(hitsoundEnabled = it)) },
                                        leadingContent = { CardGroupIcon(Icons.Default.GraphicEq, containerColor = badgeBg, contentColor = badgeFg) },
                                        headlineContent = { Text(strings.hitsoundsTitle) },
                                        supportingContent = strings.hitsoundsSubtitle.takeIf { it.isNotBlank() }?.let { { Text(it) } }
                                    )
                                    switchItem(
                                        checked = settings.useOGGCompression,
                                        onCheckedChange = { onUpdateSettings(settings.copy(useOGGCompression = it)) },
                                        leadingContent = { CardGroupIcon(Icons.Default.Storage, containerColor = badgeBg, contentColor = badgeFg) },
                                        headlineContent = { Text(strings.oggCompressionTitle) },
                                        supportingContent = strings.oggCompressionSubtitle.takeIf { it.isNotBlank() }?.let { { Text(it) } }
                                    )
                                    formItem(
                                        leadingContent = { CardGroupIcon(Icons.Default.Storage, containerColor = badgeBg, contentColor = badgeFg) },
                                        headlineContent = { Text(strings.chartLoader) }
                                    ) {
                                        ConnectedSegmentedButtons(
                                            options = listOf("sync" to strings.loaderSync, "async" to strings.loaderAsync),
                                            selected = if (settings.loadMethod == "sync") "sync" else "async",
                                            onSelect = { onUpdateSettings(settings.copy(loadMethod = it)) }
                                        )
                                    }
                                }
                            }
                        }

                        SettingsPage.RESOURCES -> {
                            item("resource_settings") {
                                val badgeBg = MaterialTheme.colorScheme.secondaryContainer
                                val badgeFg = MaterialTheme.colorScheme.onSecondaryContainer
                                CardGroup {
                                    item(
                                        leadingContent = { CardGroupIcon(Icons.Default.Inventory2, containerColor = badgeBg, contentColor = badgeFg) },
                                        supportingContent = { Text(sourceSummary) },
                                        trailingContent = if (resourceState.versionTag.isNotBlank()) {
                                            { CardGroupBadge(text = resourceState.versionTag) }
                                        } else null,
                                        headlineContent = { Text(strings.resourceStatusTitle) }
                                    )
                                    item(
                                        onClick = { onRequestImportResource(transferController) },
                                        leadingContent = { CardGroupIcon(Icons.Default.FolderOpen, containerColor = badgeBg, contentColor = badgeFg) },
                                        headlineContent = { Text(strings.resourceImport) },
                                        supportingContent = { Text(strings.resourceFilePickerTitle) }
                                    )
                                    item(
                                        onClick = { transferController.openDownloadPrompt() },
                                        leadingContent = { CardGroupIcon(Icons.Default.CloudDownload, containerColor = badgeBg, contentColor = badgeFg) },
                                        headlineContent = { Text(strings.resourceDownload) },
                                        supportingContent = { Text(strings.resourceDownloadTitle) }
                                    )
                                    if (resourceState.hasExternalOverride) {
                                        item(
                                            onClick = { ResourcePackManager.clearExternalOverride() },
                                            leadingContent = {
                                                CardGroupIcon(
                                                    Icons.Default.DeleteOutline,
                                                    containerColor = MaterialTheme.colorScheme.errorContainer,
                                                    contentColor = MaterialTheme.colorScheme.onErrorContainer
                                                )
                                            },
                                            headlineContent = { Text(strings.resourceClearOverride) },
                                            supportingContent = strings.resourceClearOverrideDesc.takeIf { it.isNotBlank() }?.let { { Text(it) } }
                                        )
                                    }
                                }
                            }
                        }

                        SettingsPage.ABOUT -> {
                            item("about_hero") {
                                val emblemInteraction = remember { MutableInteractionSource() }
                                val emblemPressed by emblemInteraction.collectIsPressedAsState()
                                val emblemScale by animateFloatAsState(
                                    targetValue = if (emblemPressed) 0.92f else 1f,
                                    animationSpec = spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMedium)
                                )
                                val emblemCorner by animateDpAsState(
                                    targetValue = if (aboutEmblemToggled) 20.dp else 36.dp,
                                    animationSpec = spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMediumLow)
                                )
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 8.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Surface(
                                        onClick = { aboutEmblemToggled = !aboutEmblemToggled },
                                        interactionSource = emblemInteraction,
                                        shape = RoundedCornerShape(emblemCorner),
                                        color = MaterialTheme.colorScheme.primaryContainer,
                                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier
                                            .size(72.dp)
                                            .graphicsLayer {
                                                scaleX = emblemScale
                                                scaleY = emblemScale
                                            }
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Default.MusicNote,
                                                contentDescription = null,
                                                modifier = Modifier.size(34.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = strings.appTitle,
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = strings.welcomeSubtitle,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    CardGroupBadge(text = "${BuildVersion.DISPLAY_VERSION} · $channelSummary")
                                }
                            }

                            item("about_details") {
                                val badgeBg = MaterialTheme.colorScheme.tertiaryContainer
                                val badgeFg = MaterialTheme.colorScheme.onTertiaryContainer
                                CardGroup {
                                    item(
                                        leadingContent = { CardGroupIcon(Icons.Default.Info, containerColor = badgeBg, contentColor = badgeFg) },
                                        headlineContent = { Text(strings.versionTitle) },
                                        supportingContent = {
                                            Text("${BuildVersion.DISPLAY_VERSION} · $channelSummary · $variantSummary")
                                        },
                                        trailingContent = {
                                            CardGroupBadge(text = BuildVersion.DISPLAY_VERSION)
                                        }
                                    )
                                    item(
                                        leadingContent = { CardGroupIcon(Icons.Default.Description, containerColor = badgeBg, contentColor = badgeFg) },
                                        headlineContent = { Text("BSD 3-Clause") },
                                        supportingContent = { Text(strings.appName) }
                                    )

                                    val updateDesc = when (val st = updateState) {
                                        is UpdateCheckResult.Idle -> {
                                            if (BuildVersion.CHANNEL == ReleaseChannel.STABLE) {
                                                strings.checkUpdatesIdleStable
                                            } else {
                                                strings.checkUpdatesIdleBeta
                                            }
                                        }
                                        is UpdateCheckResult.Checking -> strings.checkUpdatesChecking
                                        is UpdateCheckResult.UpToDate -> strings.checkUpdatesUptodate
                                        is UpdateCheckResult.UpdateAvailable -> strings.checkUpdatesAvailable(st.latest.displayVersion)
                                        is UpdateCheckResult.Error -> strings.checkUpdatesFailed(st.message)
                                    }
                                    item(
                                        onClick = ::triggerUpdateCheck,
                                        leadingContent = { CardGroupIcon(Icons.Default.Refresh, containerColor = badgeBg, contentColor = badgeFg) },
                                        headlineContent = { Text(strings.checkUpdatesTitle) },
                                        supportingContent = updateDesc.takeIf { it.isNotBlank() }?.let { { Text(it) } },
                                        trailingContent = {
                                            val st = updateState
                                            if (st is UpdateCheckResult.UpdateAvailable) {
                                                TextButton(
                                                    onClick = { runCatching { uriHandler.openUri(st.releaseUrl) } }
                                                ) {
                                                    Text(strings.checkUpdatesOpenRelease)
                                                }
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    ResourceTransferDialogs(controller = transferController)
}
