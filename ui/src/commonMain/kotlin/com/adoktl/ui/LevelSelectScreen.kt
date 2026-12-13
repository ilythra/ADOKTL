package com.adoktl.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.adoktl.settings.AppSettings
import com.adoktl.ui.i18n.LocalStrings

data class LevelEntry(
    val json: String,
    val title: String,
    val baseUri: String? = null
)

data class FilePickResult(
    val json: String,
    val title: String,
    val baseUri: String? = null,
    val levels: List<LevelEntry> = emptyList(),
    val filePath: String? = null,
    val archiveEntry: String? = null
)

/** Cross-platform hooks for the unified player/editor transport & workspace. */
class GameControls {
    var togglePause: () -> Unit = {}
    var restart: () -> Unit = {}
    var seekTo: (Double, Boolean) -> Unit = { _, _ -> }
    var stepTile: (Int) -> Unit = {}
    var setManual: (Boolean) -> Unit = {}
    var onBack: () -> Unit = {}
    var onOpenLevel: () -> Unit = {}
    var onOpenSettings: () -> Unit = {}
    var showTimeline by mutableStateOf(true)
    var timelineCollapsed by mutableStateOf(false)
    var overlayDialogOpen by mutableStateOf(false)
    var isFullscreen by mutableStateOf(false)
    var onToggleFullscreen: () -> Unit = {}
    var appSettings by mutableStateOf(AppSettings())
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LevelSelectScreen(
    onFileSelected: (FilePickResult) -> Unit,
    onBack: () -> Unit,
    filePickerButton: @Composable (onResult: (FilePickResult) -> Unit) -> Unit
) {
    var pickResult by remember { mutableStateOf<FilePickResult?>(null) }
    val strings = LocalStrings.current

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        strings.selectLevelTitle,
                        fontWeight = FontWeight.SemiBold
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = strings.back)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            val levels = pickResult?.levels
            if (levels.isNullOrEmpty()) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.FolderOpen,
                        contentDescription = null,
                        modifier = Modifier.size(64.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )

                    Spacer(modifier = Modifier.height(24.dp))

                    Text(
                        text = strings.chooseAdofaiPrompt,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    Text(
                        text = strings.pickAdofaiHint,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                        textAlign = TextAlign.Center
                    )

                    Spacer(modifier = Modifier.height(32.dp))

                    filePickerButton { result ->
                        when {
                            result.json.isNotBlank() || !result.filePath.isNullOrBlank() -> {
                                onFileSelected(result)
                            }
                            result.levels.size == 1 -> {
                                val only = result.levels[0]
                                onFileSelected(FilePickResult(only.json, only.title, only.baseUri ?: result.baseUri))
                            }
                            else -> {
                                pickResult = result
                            }
                        }
                    }
                }
            } else {
                Text(
                    text = strings.levelsFoundCount(levels.size),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(modifier = Modifier.height(12.dp))

                Column(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    levels.forEach { entry ->
                        Card(
                            onClick = { onFileSelected(FilePickResult(entry.json, entry.title, entry.baseUri ?: pickResult?.baseUri)) },
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                            )
                        ) {
                            Text(
                                text = entry.title,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                OutlinedButton(
                    onClick = { pickResult = null },
                    modifier = Modifier.width(220.dp).height(48.dp)
                ) {
                    Text(strings.chooseAnotherFile, fontSize = 14.sp)
                }
            }
        }
    }
}