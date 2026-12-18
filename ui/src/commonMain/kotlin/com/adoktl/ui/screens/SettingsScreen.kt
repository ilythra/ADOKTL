package com.adoktl.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Animation
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.ColorLens
import androidx.compose.material.icons.filled.Contrast
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import com.adoktl.resources.ResourcePackManager
import com.adoktl.resources.ResourceSource
import com.adoktl.settings.AppSettings
import com.adoktl.ui.components.CardGroup
import com.adoktl.ui.components.CardGroupBadge
import com.adoktl.ui.components.CardGroupIcon
import com.adoktl.ui.components.MaterialChoiceChips
import com.adoktl.ui.components.switchItem
import com.adoktl.ui.i18n.LocalStrings
import com.adoktl.ui.theme.AdoktlColors
import com.adoktl.ui.theme.ThemePreset
import com.adoktl.ui.theme.supportsDynamicColor
import com.adoktl.version.BuildVersion
import com.adoktl.version.ReleaseChannel
import com.adoktl.version.UpdateCheckResult
import com.adoktl.version.UpdateChecker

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

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = AdoktlColors.pageContainerColor,
        topBar = {
            LargeTopAppBar(
                title = { Text(strings.settings) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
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
            LazyColumn(
                modifier = Modifier
                    .widthIn(max = 760.dp)
                    .fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                item("general_appearance") {
                    val badgeBg = MaterialTheme.colorScheme.primaryContainer
                    val badgeFg = MaterialTheme.colorScheme.onPrimaryContainer
                    CardGroup(title = { Text(strings.sectionGeneral) }) {
                        formItem(
                            leadingContent = { CardGroupIcon(Icons.Default.Language, containerColor = badgeBg, contentColor = badgeFg) },
                            headlineContent = { Text(strings.languageLabel) }
                        ) {
                            MaterialChoiceChips(
                                options = listOf(
                                    "auto" to strings.langAuto,
                                    "en" to strings.langEnglish,
                                    "zh-CN" to strings.langChinese
                                ),
                                selected = settings.language,
                                onSelect = { onUpdateSettings(settings.copy(language = it)) }
                            )
                        }
                        formItem(
                            leadingContent = { CardGroupIcon(Icons.Default.DarkMode, containerColor = badgeBg, contentColor = badgeFg) },
                            headlineContent = { Text(strings.colorModeLabel) }
                        ) {
                            MaterialChoiceChips(
                                options = listOf(
                                    "system" to strings.colorModeSystem,
                                    "light" to strings.colorModeLight,
                                    "dark" to strings.colorModeDark
                                ),
                                selected = settings.colorMode,
                                onSelect = { onUpdateSettings(settings.copy(colorMode = it)) }
                            )
                        }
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
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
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
                                        FilterChip(
                                            selected = selected,
                                            onClick = { onUpdateSettings(settings.copy(themePreset = preset.id)) },
                                            leadingIcon = {
                                                Box(
                                                    modifier = Modifier
                                                        .size(16.dp)
                                                        .clip(CircleShape)
                                                        .background(preset.seedColor)
                                                        .border(
                                                            width = if (selected) 1.5.dp else 0.dp,
                                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                            shape = CircleShape
                                                        ),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    if (selected) {
                                                        Icon(
                                                            imageVector = Icons.Default.Check,
                                                            contentDescription = null,
                                                            modifier = Modifier.size(11.dp),
                                                            tint = Color.White
                                                        )
                                                    }
                                                }
                                            },
                                            label = { Text(label) }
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

                item("rendering") {
                    val badgeBg = MaterialTheme.colorScheme.secondaryContainer
                    val badgeFg = MaterialTheme.colorScheme.onSecondaryContainer
                    CardGroup(title = { Text(strings.sectionRendering) }) {
                        formItem(
                            leadingContent = { CardGroupIcon(Icons.Default.Tune, containerColor = badgeBg, contentColor = badgeFg) },
                            headlineContent = { Text(strings.rendererBackend) }
                        ) {
                            MaterialChoiceChips(
                                options = listOf("auto" to strings.rendererAuto, "opengl" to strings.rendererOpenGl),
                                selected = settings.renderer,
                                onSelect = { onUpdateSettings(settings.copy(renderer = it)) }
                            )
                        }
                        formItem(
                            leadingContent = { CardGroupIcon(Icons.Default.Tune, containerColor = badgeBg, contentColor = badgeFg) },
                            headlineContent = { Text(strings.renderPipeline) }
                        ) {
                            MaterialChoiceChips(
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

                item("visual_trail") {
                    val badgeBg = MaterialTheme.colorScheme.tertiaryContainer
                    val badgeFg = MaterialTheme.colorScheme.onTertiaryContainer
                    CardGroup(title = { Text(strings.sectionVisualTrail) }) {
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
                                MaterialChoiceChips(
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

                item("audio_loading") {
                    val badgeBg = MaterialTheme.colorScheme.primaryContainer
                    val badgeFg = MaterialTheme.colorScheme.onPrimaryContainer
                    CardGroup(title = { Text(strings.sectionAudioLoading) }) {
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
                            MaterialChoiceChips(
                                options = listOf("sync" to strings.loaderSync, "async" to strings.loaderAsync),
                                selected = if (settings.loadMethod == "sync") "sync" else "async",
                                onSelect = { onUpdateSettings(settings.copy(loadMethod = it)) }
                            )
                        }
                    }
                }

                item("resources") {
                    val badgeBg = MaterialTheme.colorScheme.secondaryContainer
                    val badgeFg = MaterialTheme.colorScheme.onSecondaryContainer
                    CardGroup(title = { Text(strings.sectionResources) }) {
                        val sourceLabel = when (resourceState.source) {
                            ResourceSource.EXTERNAL -> strings.resourceStatusExternal
                            ResourceSource.BUNDLED -> strings.resourceStatusBundled
                            ResourceSource.TEST_DIR -> strings.resourceStatusBundled
                            ResourceSource.NONE -> strings.resourceStatusMissing
                        }
                        item(
                            leadingContent = { CardGroupIcon(Icons.Default.Inventory2, containerColor = badgeBg, contentColor = badgeFg) },
                            supportingContent = { Text(sourceLabel) },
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

                item("about_updates") {
                    val badgeBg = MaterialTheme.colorScheme.tertiaryContainer
                    val badgeFg = MaterialTheme.colorScheme.onTertiaryContainer
                    val channelLabel = when (BuildVersion.CHANNEL) {
                        ReleaseChannel.STABLE -> strings.channelStable
                        ReleaseChannel.BETA -> strings.channelBeta
                        ReleaseChannel.ALPHA -> strings.channelAlpha
                    }
                    val variantLabel = if (BuildVersion.CURRENT.isFullVariant) {
                        strings.variantFull
                    } else {
                        strings.variantBase
                    }
                    CardGroup(title = { Text(strings.sectionAbout) }) {
                        item(
                            leadingContent = { CardGroupIcon(Icons.Default.Info, containerColor = badgeBg, contentColor = badgeFg) },
                            headlineContent = { Text(strings.versionTitle) },
                            supportingContent = {
                                Text("${BuildVersion.DISPLAY_VERSION} · $channelLabel · $variantLabel")
                            },
                            trailingContent = {
                                CardGroupBadge(text = BuildVersion.DISPLAY_VERSION)
                            }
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

    ResourceTransferDialogs(controller = transferController)
}
