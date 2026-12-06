package com.adoktl.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.adoktl.settings.AppSettings
import com.adoktl.ui.i18n.LocalStrings

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsDialog(
    isOpen: Boolean,
    settings: AppSettings,
    onUpdateSettings: (AppSettings) -> Unit,
    onClose: () -> Unit
) {
    if (!isOpen) return

    val strings = LocalStrings.current
    var language by remember(settings, isOpen) { mutableStateOf(settings.language) }
    var renderer by remember(settings, isOpen) { mutableStateOf(settings.renderer) }
    var renderMethod by remember(settings, isOpen) { mutableStateOf(settings.renderMethod) }
    var showTrail by remember(settings, isOpen) { mutableStateOf(settings.showTrail) }
    var trailSampleMode by remember(settings, isOpen) { mutableStateOf(settings.trailSampleMode) }
    var hitsoundEnabled by remember(settings, isOpen) { mutableStateOf(settings.hitsoundEnabled) }
    var showStats by remember(settings, isOpen) { mutableStateOf(settings.showStats) }
    var targetFramerate by remember(settings, isOpen) { mutableStateOf(settings.targetFramerate) }
    var loadMethod by remember(settings, isOpen) {
        mutableStateOf(if (settings.loadMethod == "sync") "sync" else "async")
    }
    var useOGGCompression by remember(settings, isOpen) { mutableStateOf(settings.useOGGCompression) }

    fun applyAndClose() {
        onUpdateSettings(
            settings.copy(
                language = language,
                renderer = renderer,
                renderMethod = renderMethod,
                showTrail = showTrail,
                trailSampleMode = trailSampleMode,
                targetFramerate = targetFramerate,
                loadMethod = loadMethod,
                hitsoundEnabled = hitsoundEnabled,
                showStats = showStats,
                useOGGCompression = useOGGCompression
            )
        )
        onClose()
    }

    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .widthIn(min = 380.dp, max = 560.dp)
                .fillMaxWidth(0.92f)
                .heightIn(max = 680.dp),
            shape = AlertDialogDefaults.shape,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 6.dp,
            shadowElevation = 12.dp
        ) {
            Column(modifier = Modifier.padding(24.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Tune,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = strings.settings,
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    IconButton(onClick = onClose) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = strings.close
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .padding(vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    SettingsSectionTitle(strings.sectionGeneral)
                    SettingsChipGroup(
                        label = strings.languageLabel,
                        options = listOf(
                            "auto" to strings.langAuto,
                            "en" to strings.langEnglish,
                            "zh-CN" to strings.langChinese
                        ),
                        selected = language,
                        onSelect = { language = it }
                    )

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    SettingsSectionTitle(strings.sectionRendering)
                    SettingsChipGroup(
                        label = strings.rendererBackend,
                        options = listOf("auto" to strings.rendererAuto, "opengl" to strings.rendererOpenGl),
                        selected = renderer,
                        onSelect = { renderer = it }
                    )
                    SettingsChipGroup(
                        label = strings.renderPipeline,
                        options = listOf("sync" to strings.pipelineSync, "async" to strings.pipelineAsync),
                        selected = renderMethod,
                        onSelect = { renderMethod = it }
                    )
                    SettingsChipGroup(
                        label = strings.targetFramerate,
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
                        selected = targetFramerate,
                        onSelect = { targetFramerate = it }
                    )

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    SettingsSectionTitle(strings.sectionVisualTrail)
                    SettingsSwitchRow(
                        title = strings.planetTrailTitle,
                        subtitle = strings.planetTrailSubtitle,
                        checked = showTrail,
                        onCheckedChange = { showTrail = it }
                    )
                    if (showTrail) {
                        SettingsChipGroup(
                            label = strings.trailSampling,
                            options = listOf(
                                "bpm" to strings.trailSamplingBpm,
                                "fixed" to strings.trailSamplingFixed
                            ),
                            selected = trailSampleMode,
                            onSelect = { trailSampleMode = it }
                        )
                    }
                    SettingsSwitchRow(
                        title = strings.fpsHudTitle,
                        subtitle = strings.fpsHudSubtitle,
                        checked = showStats,
                        onCheckedChange = { showStats = it }
                    )

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    SettingsSectionTitle(strings.sectionAudioLoading)
                    SettingsSwitchRow(
                        title = strings.hitsoundsTitle,
                        subtitle = strings.hitsoundsSubtitle,
                        checked = hitsoundEnabled,
                        onCheckedChange = { hitsoundEnabled = it }
                    )
                    SettingsSwitchRow(
                        title = strings.oggCompressionTitle,
                        subtitle = strings.oggCompressionSubtitle,
                        checked = useOGGCompression,
                        onCheckedChange = { useOGGCompression = it }
                    )
                    SettingsChipGroup(
                        label = strings.chartLoader,
                        options = listOf(
                            "sync" to strings.loaderSync,
                            "async" to strings.loaderAsync
                        ),
                        selected = loadMethod,
                        onSelect = { loadMethod = it }
                    )
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Spacer(Modifier.height(16.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onClose) {
                        Text(strings.cancel)
                    }
                    FilledTonalButton(onClick = ::applyAndClose) {
                        Text(strings.apply)
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsSectionTitle(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.primary
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SettingsChipGroup(
    label: String,
    options: List<Pair<String, String>>,
    selected: String,
    onSelect: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            options.forEach { (value, title) ->
                FilterChip(
                    selected = selected == value,
                    onClick = { onSelect(value) },
                    label = { Text(title, style = MaterialTheme.typography.labelMedium) }
                )
            }
        }
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange
        )
    }
}
