package com.adoktl.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ViewTimeline
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.adoktl.ui.components.ExpressiveBackButton
import com.adoktl.ui.components.ExpressiveIconButton
import com.adoktl.ui.i18n.LocalStrings
import com.adoktl.ui.theme.AdoktlColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GameScreen(
    levelPath: String,
    onBack: () -> Unit,
    controls: GameControls = GameControls(),
    gameView: @Composable () -> Unit
) {
    val strings = LocalStrings.current
    val displayTitle = levelPath
        .split("/")
        .lastOrNull()
        ?.split("\\")
        ?.lastOrNull()
        ?.ifEmpty { levelPath }
        ?: levelPath

    Scaffold(
        containerColor = AdoktlColors.pageContainerColor,
        topBar = {
            if (!controls.isFullscreen) {
                TopAppBar(
                    title = {
                        Text(
                            text = displayTitle,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    navigationIcon = {
                        ExpressiveBackButton(
                            onClick = onBack,
                            contentDescription = strings.back,
                            modifier = Modifier.padding(start = 6.dp)
                        )
                    },
                    colors = AdoktlColors.topBarColors,
                    actions = {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(end = 6.dp)
                        ) {
                            ExpressiveIconButton(
                                onClick = { controls.onOpenLevel() },
                                icon = Icons.Default.FolderOpen,
                                contentDescription = strings.openAnotherLevel
                            )
                            ExpressiveIconButton(
                                onClick = { controls.showTimeline = !controls.showTimeline },
                                icon = Icons.Default.ViewTimeline,
                                contentDescription = if (controls.showTimeline) strings.hideTimeline else strings.showTimeline,
                                selected = controls.showTimeline
                            )
                            ExpressiveIconButton(
                                onClick = { controls.onToggleFullscreen() },
                                icon = if (controls.isFullscreen) Icons.Default.FullscreenExit else Icons.Default.Fullscreen,
                                contentDescription = if (controls.isFullscreen) strings.exitFullscreen else strings.fullscreen
                            )
                            ExpressiveIconButton(
                                onClick = { controls.onOpenSettings() },
                                icon = Icons.Default.Settings,
                                contentDescription = strings.settings
                            )
                        }
                    }
                )
            }
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(MaterialTheme.colorScheme.surfaceContainerLowest),
            contentAlignment = Alignment.Center
        ) {
            gameView()
        }
    }
}
