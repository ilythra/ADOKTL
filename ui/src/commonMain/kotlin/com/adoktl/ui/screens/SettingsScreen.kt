package com.adoktl.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import com.adoktl.ui.icons.Icons
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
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
import com.adoktl.ui.components.ConnectedChoiceButtons
import com.adoktl.ui.components.ConnectedSegmentedButtons
import com.adoktl.ui.components.ExpressiveBackButton
import com.adoktl.ui.components.ExpressiveMorphShape
import com.adoktl.ui.components.MaterialChoiceChips
import com.adoktl.ui.components.PresetThemeGrid
import com.adoktl.ui.components.switchItem
import com.adoktl.ui.i18n.LocalStrings
import com.adoktl.ui.i18n.languageDisplayName
import com.adoktl.ui.i18n.matchAvailableLanguage
import com.adoktl.ui.platform.PlatformPermissions
import com.adoktl.ui.theme.AdoktlColors
import com.adoktl.ui.theme.AdoktlMotion
import com.adoktl.ui.theme.ThemePreset
import com.adoktl.ui.theme.rememberAppIconPainter
import com.adoktl.ui.theme.supportsDirectX
import com.adoktl.ui.theme.supportsDynamicColor
import com.adoktl.ui.theme.supportsVulkan
import com.adoktl.version.BuildVersion
import com.adoktl.version.ReleaseChannel
import com.adoktl.version.UpdateCheckResult
import com.adoktl.version.UpdateChecker

enum class SettingsPage {
    HOME,
    APPEARANCE,
    RENDERING,
    VISUAL,
    AUDIO,
    RESOURCES,
    PERMISSIONS,
    ABOUT
}

@Composable
private fun NavigationChevron() {
    Icon(
        imageVector = Icons.Default.ChevronRight,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.size(20.dp)
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    settings: AppSettings,
    onUpdateSettings: (AppSettings) -> Unit,
    onRequestImportResource: (ResourceTransferController) -> Unit,
    onBack: () -> Unit,
    initialPage: SettingsPage = SettingsPage.HOME
) {
    val strings = LocalStrings.current
    val uriHandler = LocalUriHandler.current
    val resourceState by ResourcePackManager.state.collectAsState()
    val permissionStatus by PlatformPermissions.status.collectAsState()
    val transferController = remember { ResourceTransferController() }
    var updateState by remember { mutableStateOf<UpdateCheckResult>(UpdateCheckResult.Idle) }
    var subPage by remember(initialPage) { mutableStateOf(initialPage) }
    var aboutEmblemStep by remember { mutableIntStateOf(0) }
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    LaunchedEffect(subPage) {
        if (PlatformPermissions.isSupported) {
            PlatformPermissions.refresh()
        }
    }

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
        SettingsPage.PERMISSIONS -> strings.sectionPermissions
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
        "directx", "d3d11" -> strings.rendererDirectX
        "vulkan", "vk" -> strings.rendererVulkan
        else -> strings.rendererAuto
    }
    val pipelineSummary = when (settings.renderMethod.lowercase()) {
        "sync" -> strings.pipelineSync
        else -> strings.pipelineAsync
    }
    val framerateSummary = when (settings.targetFramerate.lowercase()) {
        "auto" -> strings.framerateAuto
        "unlimited" -> strings.framerateUnlimited
        else -> "${settings.targetFramerate} ${strings.fpsUnit}"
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

    fun colorModeIcon(mode: String) = when (mode.lowercase()) {
        "light" -> Icons.Default.LightMode
        "dark" -> Icons.Default.DarkMode
        else -> Icons.Default.BrightnessAuto
    }

    fun colorModeLabel(mode: String) = when (mode.lowercase()) {
        "light" -> strings.colorModeLight
        "dark" -> strings.colorModeDark
        else -> strings.colorModeSystem
    }

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = AdoktlColors.pageContainerColor,
        topBar = {
            LargeTopAppBar(
                title = {
                    AnimatedContent(
                        targetState = currentTitle,
                        transitionSpec = {
                            fadeIn(AdoktlMotion.fastEffectsSpec()) togetherWith fadeOut(AdoktlMotion.fastEffectsSpec())
                        },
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
                    ExpressiveBackButton(
                        onClick = {
                            if (subPage != SettingsPage.HOME) {
                                subPage = SettingsPage.HOME
                            } else {
                                onBack()
                            }
                        },
                        contentDescription = strings.back,
                        modifier = Modifier.padding(start = 6.dp)
                    )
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
                    } else {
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
                },
                label = "SettingsSubPageTransition"
            ) { page ->
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    when (page) {
                        SettingsPage.HOME -> {
                            item("home_general") {
                                val primaryBg = MaterialTheme.colorScheme.primaryContainer
                                val primaryFg = MaterialTheme.colorScheme.onPrimaryContainer
                                CardGroup(title = { Text(strings.sectionGeneral) }) {
                                    formItem(
                                        leadingContent = {
                                            CardGroupIcon(
                                                colorModeIcon(settings.colorMode),
                                                containerColor = primaryBg,
                                                contentColor = primaryFg
                                            )
                                        },
                                        headlineContent = { Text(strings.colorModeLabel) }
                                    ) {
                                        ConnectedChoiceButtons(
                                            options = listOf("system", "light", "dark"),
                                            selected = settings.colorMode.lowercase().let {
                                                if (it == "light" || it == "dark") it else "system"
                                            },
                                            onSelect = { onUpdateSettings(settings.copy(colorMode = it)) },
                                            labelProvider = ::colorModeLabel,
                                            iconProvider = ::colorModeIcon,
                                            alwaysShowIcon = true
                                        )
                                    }

                                    item(
                                        onClick = { subPage = SettingsPage.APPEARANCE },
                                        leadingContent = {
                                            CardGroupIcon(Icons.Default.Palette, containerColor = primaryBg, contentColor = primaryFg)
                                        },
                                        trailingContent = { NavigationChevron() },
                                        supportingContent = { Text("$languageSummary · $colorModeSummary") }
                                    ) {
                                        Text(strings.sectionGeneral)
                                    }
                                }
                            }

                            item("home_engine") {
                                val secondaryBg = MaterialTheme.colorScheme.secondaryContainer
                                val secondaryFg = MaterialTheme.colorScheme.onSecondaryContainer
                                CardGroup(title = { Text(strings.sectionRendering) }) {
                                    item(
                                        onClick = { subPage = SettingsPage.RENDERING },
                                        leadingContent = {
                                            CardGroupIcon(Icons.Default.Memory, containerColor = secondaryBg, contentColor = secondaryFg)
                                        },
                                        trailingContent = { NavigationChevron() },
                                        supportingContent = { Text("$rendererSummary · $pipelineSummary · $framerateSummary") }
                                    ) {
                                        Text(strings.sectionRendering)
                                    }

                                    item(
                                        onClick = { subPage = SettingsPage.VISUAL },
                                        leadingContent = {
                                            CardGroupIcon(Icons.Default.AutoAwesome, containerColor = secondaryBg, contentColor = secondaryFg)
                                        },
                                        trailingContent = { NavigationChevron() },
                                        supportingContent = {
                                            val parts = buildList {
                                                if (settings.showTrail) {
                                                    val trailSummary = if (settings.trailSampleMode == "fixed") {
                                                        strings.trailSamplingFixed
                                                    } else {
                                                        strings.trailSamplingBpm
                                                    }
                                                    add("${strings.planetTrailTitle} ($trailSummary)")
                                                }
                                                if (settings.showStats) add(strings.fpsHudTitle)
                                            }
                                            if (parts.isNotEmpty()) Text(parts.joinToString(" · "))
                                        }
                                    ) {
                                        Text(strings.sectionVisualTrail)
                                    }

                                    item(
                                        onClick = { subPage = SettingsPage.AUDIO },
                                        leadingContent = {
                                            CardGroupIcon(Icons.Default.GraphicEq, containerColor = secondaryBg, contentColor = secondaryFg)
                                        },
                                        trailingContent = { NavigationChevron() },
                                        supportingContent = {
                                            val loaderLabel = if (settings.loadMethod == "sync") strings.loaderSync else strings.loaderAsync
                                            Text("${strings.chartLoader}: $loaderLabel")
                                        }
                                    ) {
                                        Text(strings.sectionAudioLoading)
                                    }
                                }
                            }

                            item("home_system") {
                                val tertiaryBg = MaterialTheme.colorScheme.tertiaryContainer
                                val tertiaryFg = MaterialTheme.colorScheme.onTertiaryContainer
                                CardGroup(title = { Text(strings.sectionAbout) }) {
                                    item(
                                        onClick = { subPage = SettingsPage.RESOURCES },
                                        leadingContent = {
                                            CardGroupIcon(Icons.Default.Inventory2, containerColor = tertiaryBg, contentColor = tertiaryFg)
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
                                                NavigationChevron()
                                            }
                                        }
                                    ) {
                                        Text(strings.sectionResources)
                                    }

                                    if (PlatformPermissions.isSupported) {
                                        val grantedCount = (if (permissionStatus.allFilesGranted) 1 else 0) +
                                            (if (permissionStatus.notificationGranted) 1 else 0)
                                        item(
                                            onClick = { subPage = SettingsPage.PERMISSIONS },
                                            leadingContent = {
                                                CardGroupIcon(Icons.Default.Security, containerColor = tertiaryBg, contentColor = tertiaryFg)
                                            },
                                            supportingContent = { Text(strings.permissionsSummary) },
                                            trailingContent = {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                ) {
                                                    CardGroupBadge(text = "$grantedCount/2")
                                                    NavigationChevron()
                                                }
                                            }
                                        ) {
                                            Text(strings.sectionPermissions)
                                        }
                                    }

                                    item(
                                        onClick = { subPage = SettingsPage.ABOUT },
                                        leadingContent = {
                                            CardGroupIcon(Icons.Default.Info, containerColor = tertiaryBg, contentColor = tertiaryFg)
                                        },
                                        trailingContent = { NavigationChevron() },
                                        supportingContent = {
                                            Text("${BuildVersion.DISPLAY_VERSION} · $channelSummary · $variantSummary")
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
                                        leadingContent = { CardGroupIcon(Icons.Default.Translate, containerColor = badgeBg, contentColor = badgeFg) },
                                        headlineContent = { Text(strings.languageLabel) },
                                        trailingContent = { CardGroupBadge(text = languageSummary) }
                                    ) {
                                        val langIcon: (String) -> androidx.compose.ui.graphics.vector.ImageVector = { code ->
                                            if (code == "auto") Icons.Default.Public else Icons.Default.Language
                                        }
                                        if (languageOptions.size <= 3) {
                                            ConnectedSegmentedButtons(
                                                options = languageOptions,
                                                selected = selectedLanguageOption,
                                                onSelect = { onUpdateSettings(settings.copy(language = it)) },
                                                iconProvider = langIcon,
                                                alwaysShowIcon = true
                                            )
                                        } else {
                                            MaterialChoiceChips(
                                                options = languageOptions,
                                                selected = selectedLanguageOption,
                                                onSelect = { onUpdateSettings(settings.copy(language = it)) },
                                                iconProvider = langIcon
                                            )
                                        }
                                    }
                                    formItem(
                                        leadingContent = {
                                            CardGroupIcon(
                                                colorModeIcon(settings.colorMode),
                                                containerColor = badgeBg,
                                                contentColor = badgeFg
                                            )
                                        },
                                        headlineContent = { Text(strings.colorModeLabel) }
                                    ) {
                                        ConnectedChoiceButtons(
                                            options = listOf("system", "light", "dark"),
                                            selected = settings.colorMode.lowercase().let {
                                                if (it == "light" || it == "dark") it else "system"
                                            },
                                            onSelect = { onUpdateSettings(settings.copy(colorMode = it)) },
                                            labelProvider = ::colorModeLabel,
                                            iconProvider = ::colorModeIcon,
                                            alwaysShowIcon = true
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
                                            PresetThemeGrid(
                                                selectedPresetId = settings.themePreset,
                                                labelProvider = { preset ->
                                                    when (preset) {
                                                        ThemePreset.OCEAN -> strings.themePresetOcean
                                                        ThemePreset.SAKURA -> strings.themePresetSakura
                                                        ThemePreset.FOREST -> strings.themePresetForest
                                                        ThemePreset.AMBER -> strings.themePresetAmber
                                                        ThemePreset.SLATE -> strings.themePresetSlate
                                                    }
                                                },
                                                onSelectPreset = { preset ->
                                                    onUpdateSettings(settings.copy(themePreset = preset.id))
                                                },
                                                columns = 5
                                            )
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
                                        leadingContent = { CardGroupIcon(Icons.Default.Memory, containerColor = badgeBg, contentColor = badgeFg) },
                                        headlineContent = { Text(strings.rendererBackend) }
                                    ) {
                                        val rendererOptions = buildList {
                                            add("auto" to strings.rendererAuto)
                                            add("opengl" to strings.rendererOpenGl)
                                            if (supportsDirectX()) add("directx" to strings.rendererDirectX)
                                            if (supportsVulkan()) add("vulkan" to strings.rendererVulkan)
                                        }
                                        val rendererIcon: (String) -> androidx.compose.ui.graphics.vector.ImageVector = { mode ->
                                            when (mode) {
                                                "opengl" -> Icons.Default.DeveloperBoard
                                                "directx" -> Icons.Default.Bolt
                                                "vulkan" -> Icons.Default.Layers
                                                else -> Icons.Default.AutoAwesome
                                            }
                                        }
                                        if (rendererOptions.size <= 3) {
                                            ConnectedSegmentedButtons(
                                                options = rendererOptions,
                                                selected = settings.renderer,
                                                onSelect = { onUpdateSettings(settings.copy(renderer = it)) },
                                                iconProvider = rendererIcon,
                                                alwaysShowIcon = true
                                            )
                                        } else {
                                            MaterialChoiceChips(
                                                options = rendererOptions,
                                                selected = settings.renderer,
                                                onSelect = { onUpdateSettings(settings.copy(renderer = it)) },
                                                iconProvider = rendererIcon
                                            )
                                        }
                                    }
                                    formItem(
                                        leadingContent = { CardGroupIcon(Icons.Default.Layers, containerColor = badgeBg, contentColor = badgeFg) },
                                        headlineContent = { Text(strings.renderPipeline) }
                                    ) {
                                        ConnectedSegmentedButtons(
                                            options = listOf("sync" to strings.pipelineSync, "async" to strings.pipelineAsync),
                                            selected = settings.renderMethod,
                                            onSelect = { onUpdateSettings(settings.copy(renderMethod = it)) },
                                            iconProvider = { mode ->
                                                if (mode == "sync") Icons.Default.Sync else Icons.Default.Bolt
                                            },
                                            alwaysShowIcon = true
                                        )
                                    }
                                    formItem(
                                        leadingContent = { CardGroupIcon(Icons.Default.Speed, containerColor = badgeBg, contentColor = badgeFg) },
                                        headlineContent = { Text(strings.targetFramerate) },
                                        trailingContent = { CardGroupBadge(text = framerateSummary) }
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
                                            onSelect = { onUpdateSettings(settings.copy(targetFramerate = it)) },
                                            iconProvider = { fps ->
                                                when (fps) {
                                                    "auto" -> Icons.Default.AutoMode
                                                    "unlimited" -> Icons.Default.AllInclusive
                                                    else -> Icons.Default.ShutterSpeed
                                                }
                                            }
                                        )
                                    }
                                }
                            }
                        }

                        SettingsPage.VISUAL -> {
                            item("visual_settings") {
                                val badgeBg = MaterialTheme.colorScheme.secondaryContainer
                                val badgeFg = MaterialTheme.colorScheme.onSecondaryContainer
                                CardGroup {
                                    switchItem(
                                        checked = settings.showTrail,
                                        onCheckedChange = { onUpdateSettings(settings.copy(showTrail = it)) },
                                        leadingContent = { CardGroupIcon(Icons.Default.AutoAwesome, containerColor = badgeBg, contentColor = badgeFg) },
                                        headlineContent = { Text(strings.planetTrailTitle) },
                                        supportingContent = strings.planetTrailSubtitle.takeIf { it.isNotBlank() }?.let { { Text(it) } }
                                    )
                                    if (settings.showTrail) {
                                        formItem(
                                            leadingContent = { CardGroupIcon(Icons.Default.Timeline, containerColor = badgeBg, contentColor = badgeFg) },
                                            headlineContent = { Text(strings.trailSampling) }
                                        ) {
                                            ConnectedSegmentedButtons(
                                                options = listOf(
                                                    "bpm" to strings.trailSamplingBpm,
                                                    "fixed" to strings.trailSamplingFixed
                                                ),
                                                selected = settings.trailSampleMode,
                                                onSelect = { onUpdateSettings(settings.copy(trailSampleMode = it)) },
                                                iconProvider = { mode ->
                                                    if (mode == "bpm") Icons.Default.MusicNote else Icons.Default.Straighten
                                                },
                                                alwaysShowIcon = true
                                            )
                                        }
                                    }
                                    switchItem(
                                        checked = settings.showStats,
                                        onCheckedChange = { onUpdateSettings(settings.copy(showStats = it)) },
                                        leadingContent = { CardGroupIcon(Icons.Default.MonitorHeart, containerColor = badgeBg, contentColor = badgeFg) },
                                        headlineContent = { Text(strings.fpsHudTitle) },
                                        supportingContent = strings.fpsHudSubtitle.takeIf { it.isNotBlank() }?.let { { Text(it) } }
                                    )
                                }
                            }
                        }

                        SettingsPage.AUDIO -> {
                            item("audio_settings") {
                                val badgeBg = MaterialTheme.colorScheme.secondaryContainer
                                val badgeFg = MaterialTheme.colorScheme.onSecondaryContainer
                                CardGroup {
                                    switchItem(
                                        checked = settings.hitsoundEnabled,
                                        onCheckedChange = { onUpdateSettings(settings.copy(hitsoundEnabled = it)) },
                                        leadingContent = { CardGroupIcon(Icons.AutoMirrored.Filled.VolumeUp, containerColor = badgeBg, contentColor = badgeFg) },
                                        headlineContent = { Text(strings.hitsoundsTitle) },
                                        supportingContent = strings.hitsoundsSubtitle.takeIf { it.isNotBlank() }?.let { { Text(it) } }
                                    )
                                    switchItem(
                                        checked = settings.useOGGCompression,
                                        onCheckedChange = { onUpdateSettings(settings.copy(useOGGCompression = it)) },
                                        leadingContent = { CardGroupIcon(Icons.Default.Compress, containerColor = badgeBg, contentColor = badgeFg) },
                                        headlineContent = { Text(strings.oggCompressionTitle) },
                                        supportingContent = strings.oggCompressionSubtitle.takeIf { it.isNotBlank() }?.let { { Text(it) } }
                                    )
                                    formItem(
                                        leadingContent = { CardGroupIcon(Icons.Default.Downloading, containerColor = badgeBg, contentColor = badgeFg) },
                                        headlineContent = { Text(strings.chartLoader) }
                                    ) {
                                        ConnectedSegmentedButtons(
                                            options = listOf("sync" to strings.loaderSync, "async" to strings.loaderAsync),
                                            selected = if (settings.loadMethod == "sync") "sync" else "async",
                                            onSelect = { onUpdateSettings(settings.copy(loadMethod = it)) },
                                            iconProvider = { mode ->
                                                if (mode == "sync") Icons.Default.Sync else Icons.Default.Bolt
                                            },
                                            alwaysShowIcon = true
                                        )
                                    }
                                }
                            }
                        }

                        SettingsPage.RESOURCES -> {
                            item("resource_settings") {
                                val badgeBg = MaterialTheme.colorScheme.tertiaryContainer
                                val badgeFg = MaterialTheme.colorScheme.onTertiaryContainer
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
                                        trailingContent = { NavigationChevron() },
                                        headlineContent = { Text(strings.resourceImport) },
                                        supportingContent = { Text(strings.resourceFilePickerTitle) }
                                    )
                                    item(
                                        onClick = { transferController.openDownloadPrompt() },
                                        leadingContent = { CardGroupIcon(Icons.Default.CloudDownload, containerColor = badgeBg, contentColor = badgeFg) },
                                        trailingContent = { NavigationChevron() },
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

                        SettingsPage.PERMISSIONS -> {
                            item("permissions_cards") {
                                val badgeBg = MaterialTheme.colorScheme.tertiaryContainer
                                val badgeFg = MaterialTheme.colorScheme.onTertiaryContainer
                                val okBg = MaterialTheme.colorScheme.primaryContainer
                                val okFg = MaterialTheme.colorScheme.onPrimaryContainer
                                val warnBg = MaterialTheme.colorScheme.errorContainer
                                val warnFg = MaterialTheme.colorScheme.onErrorContainer

                                CardGroup(title = { Text(strings.sectionPermissions) }) {
                                    formItem(
                                        leadingContent = {
                                            CardGroupIcon(
                                                Icons.Default.FolderOpen,
                                                containerColor = badgeBg,
                                                contentColor = badgeFg
                                            )
                                        },
                                        headlineContent = { Text(strings.permissionAllFilesTitle) },
                                        supportingContent = { Text(strings.permissionAllFilesDesc) },
                                        trailingContent = {
                                            CardGroupBadge(
                                                text = if (permissionStatus.allFilesGranted) strings.permissionGranted else strings.permissionNotGranted,
                                                containerColor = if (permissionStatus.allFilesGranted) okBg else warnBg,
                                                contentColor = if (permissionStatus.allFilesGranted) okFg else warnFg
                                            )
                                        }
                                    ) {
                                        if (permissionStatus.allFilesGranted) {
                                            FilledTonalButton(onClick = { PlatformPermissions.requestAllFilesAccess() }) {
                                                Text(strings.permissionOpenSettings)
                                            }
                                        } else {
                                            Button(onClick = { PlatformPermissions.requestAllFilesAccess() }) {
                                                Text(strings.permissionRequest)
                                            }
                                        }
                                    }

                                    formItem(
                                        leadingContent = {
                                            CardGroupIcon(
                                                Icons.Default.Notifications,
                                                containerColor = badgeBg,
                                                contentColor = badgeFg
                                            )
                                        },
                                        headlineContent = { Text(strings.permissionNotificationsTitle) },
                                        supportingContent = { Text(strings.permissionNotificationsDesc) },
                                        trailingContent = {
                                            CardGroupBadge(
                                                text = if (permissionStatus.notificationGranted) strings.permissionGranted else strings.permissionNotGranted,
                                                containerColor = if (permissionStatus.notificationGranted) okBg else warnBg,
                                                contentColor = if (permissionStatus.notificationGranted) okFg else warnFg
                                            )
                                        }
                                    ) {
                                        if (permissionStatus.notificationGranted) {
                                            FilledTonalButton(onClick = { PlatformPermissions.requestNotificationPermission() }) {
                                                Text(strings.permissionOpenSettings)
                                            }
                                        } else {
                                            Button(onClick = { PlatformPermissions.requestNotificationPermission() }) {
                                                Text(strings.permissionRequest)
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        SettingsPage.ABOUT -> {
                            item("about_hero") {
                                val emblemInteraction = remember { MutableInteractionSource() }
                                val emblemPressed by emblemInteraction.collectIsPressedAsState()
                                val emblemScale by animateFloatAsState(
                                    targetValue = if (emblemPressed) 0.88f else 1f,
                                    animationSpec = AdoktlMotion.fastSpatialSpec()
                                )
                                val shapePos by animateFloatAsState(
                                    targetValue = aboutEmblemStep.toFloat(),
                                    animationSpec = AdoktlMotion.slowSpatialSpec()
                                )
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 12.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Surface(
                                        shape = ExpressiveMorphShape(shapePos),
                                        color = MaterialTheme.colorScheme.primaryContainer,
                                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier
                                            .size(112.dp)
                                            .graphicsLayer {
                                                scaleX = emblemScale
                                                scaleY = emblemScale
                                            }
                                            .clip(ExpressiveMorphShape(shapePos))
                                            .clickable(
                                                interactionSource = emblemInteraction,
                                                indication = null
                                            ) { aboutEmblemStep++ }
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            val appIconPainter = rememberAppIconPainter()
                                            if (appIconPainter != null) {
                                                Image(
                                                    painter = appIconPainter,
                                                    contentDescription = strings.appName,
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier.fillMaxSize()
                                                )
                                            } else {
                                                Icon(
                                                    imageVector = Icons.Default.MusicNote,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(48.dp)
                                                )
                                            }
                                        }
                                    }
                                    Text(
                                        text = strings.appName,
                                        style = MaterialTheme.typography.headlineMedium,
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
                                        leadingContent = { CardGroupIcon(Icons.Default.NewReleases, containerColor = badgeBg, contentColor = badgeFg) },
                                        headlineContent = { Text(strings.versionTitle) },
                                        supportingContent = {
                                            Text("${BuildVersion.DISPLAY_VERSION} · $channelSummary · $variantSummary")
                                        },
                                        trailingContent = {
                                            CardGroupBadge(text = BuildVersion.DISPLAY_VERSION)
                                        }
                                    )
                                    item(
                                        leadingContent = { CardGroupIcon(Icons.Default.Gavel, containerColor = badgeBg, contentColor = badgeFg) },
                                        headlineContent = { Text(strings.licenseTitle) },
                                        supportingContent = { Text("BSD 3-Clause") }
                                    )

                                    val (updateIcon, updateDesc) = when (val st = updateState) {
                                        is UpdateCheckResult.Idle -> Icons.Default.SystemUpdate to if (BuildVersion.CHANNEL == ReleaseChannel.STABLE) {
                                            strings.checkUpdatesIdleStable
                                        } else {
                                            strings.checkUpdatesIdleBeta
                                        }
                                        is UpdateCheckResult.Checking -> Icons.Default.Sync to strings.checkUpdatesChecking
                                        is UpdateCheckResult.UpToDate -> Icons.Default.CheckCircle to strings.checkUpdatesUptodate
                                        is UpdateCheckResult.UpdateAvailable -> Icons.Default.SystemUpdate to strings.checkUpdatesAvailable(st.latest.displayVersion)
                                        is UpdateCheckResult.Error -> Icons.Default.ErrorOutline to strings.checkUpdatesFailed(st.message)
                                    }
                                    item(
                                        onClick = ::triggerUpdateCheck,
                                        leadingContent = { CardGroupIcon(updateIcon, containerColor = badgeBg, contentColor = badgeFg) },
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
