package com.adoktl.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.adoktl.ui.components.CardGroup
import com.adoktl.ui.components.CardGroupIcon
import com.adoktl.ui.components.ExpressiveIconButton
import com.adoktl.ui.components.ExpressiveMorphShape
import com.adoktl.ui.components.ExpressivePillButton
import com.adoktl.ui.i18n.LocalStrings
import com.adoktl.ui.theme.AdoktlColors
import com.adoktl.ui.theme.AdoktlMotion
import com.adoktl.version.BuildVersion

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun WelcomeScreen(
    onOpenLevel: () -> Unit,
    onOpenSettings: () -> Unit = {},
    onRecentLevel: (String) -> Unit,
    recentFiles: List<String>
) {
    val strings = LocalStrings.current
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    var heroEmblemStep by remember { mutableIntStateOf(0) }
    val heroEmblemInteraction = remember { MutableInteractionSource() }
    val heroEmblemPressed by heroEmblemInteraction.collectIsPressedAsState()
    val heroEmblemScale by animateFloatAsState(
        targetValue = if (heroEmblemPressed) 0.88f else 1f,
        animationSpec = AdoktlMotion.fastSpatialSpec()
    )
    val heroShapePos by animateFloatAsState(
        targetValue = heroEmblemStep.toFloat(),
        animationSpec = AdoktlMotion.slowSpatialSpec()
    )

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = AdoktlColors.pageContainerColor,
        topBar = {
            LargeTopAppBar(
                title = {
                    Text(
                        text = strings.appTitle,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                actions = {
                    val badgeInteraction = remember { MutableInteractionSource() }
                    val badgePressed by badgeInteraction.collectIsPressedAsState()
                    val badgeScale by animateFloatAsState(
                        targetValue = if (badgePressed) 0.94f else 1f,
                        animationSpec = AdoktlMotion.fastSpatialSpec()
                    )
                    Surface(
                        onClick = onOpenSettings,
                        interactionSource = badgeInteraction,
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier
                            .padding(end = 4.dp)
                            .graphicsLayer {
                                scaleX = badgeScale
                                scaleY = badgeScale
                            }
                    ) {
                        Text(
                            text = BuildVersion.DISPLAY_VERSION,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                    ExpressiveIconButton(
                        onClick = onOpenSettings,
                        icon = Icons.Default.Settings,
                        contentDescription = strings.settings,
                        containerColor = AdoktlColors.cardItemColor,
                        contentColor = MaterialTheme.colorScheme.onSurface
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
            LazyColumn(
                modifier = Modifier
                    .widthIn(max = 720.dp)
                    .fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                item("hero") {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(24.dp),
                        color = AdoktlColors.cardItemColor
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                Surface(
                                    shape = ExpressiveMorphShape(heroShapePos),
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier
                                        .size(56.dp)
                                        .graphicsLayer {
                                            scaleX = heroEmblemScale
                                            scaleY = heroEmblemScale
                                        }
                                        .clip(ExpressiveMorphShape(heroShapePos))
                                        .clickable(
                                            interactionSource = heroEmblemInteraction,
                                            indication = null
                                        ) { heroEmblemStep++ }
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Default.MusicNote,
                                            contentDescription = null,
                                            modifier = Modifier.size(26.dp)
                                        )
                                    }
                                }
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = strings.welcomeSubtitle,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = strings.openLevelSubtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FormatSupportPill(icon = Icons.Default.AudioFile, label = ".adofai")
                                FormatSupportPill(icon = Icons.Default.FolderZip, label = ".zip")
                                FormatSupportPill(icon = Icons.Default.Archive, label = ".ilytx")
                            }

                            ExpressivePillButton(
                                onClick = onOpenLevel,
                                text = strings.openLevel,
                                icon = Icons.Default.FolderOpen,
                                modifier = Modifier.fillMaxWidth(),
                                minHeight = 52.dp
                            )
                        }
                    }
                }

                item("recent") {
                    CardGroup(title = { Text(strings.recentCharts) }) {
                        if (recentFiles.isEmpty()) {
                            item(
                                leadingContent = {
                                    CardGroupIcon(
                                        icon = Icons.Default.History,
                                        containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                },
                                headlineContent = {
                                    Text(
                                        text = strings.recentChartsEmpty.ifBlank { strings.pickAdofaiHint },
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            )
                        } else {
                            recentFiles.forEach { path ->
                                val cleanTitle = path.replace('\\', '/').substringAfterLast('/')
                                val lowerPath = path.lowercase()
                                val recentIcon = when {
                                    ".zip" in lowerPath -> Icons.Default.FolderZip
                                    lowerPath.endsWith(".ilytx") -> Icons.Default.Archive
                                    else -> Icons.Default.MusicNote
                                }
                                item(
                                    onClick = { onRecentLevel(path) },
                                    leadingContent = {
                                        CardGroupIcon(
                                            icon = recentIcon,
                                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                                        )
                                    },
                                    trailingContent = {
                                        Icon(
                                            imageVector = Icons.Default.PlayArrow,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    },
                                    supportingContent = if (cleanTitle != path) {
                                        {
                                            Text(
                                                text = path,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    } else null
                                ) {
                                    Text(
                                        text = cleanTitle,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FormatSupportPill(
    icon: ImageVector,
    label: String
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurfaceVariant
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(14.dp)
            )
            Spacer(Modifier.width(5.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Medium
            )
        }
    }
}
