package com.adoktl.ui

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.adoktl.ui.components.CardGroupBadge
import com.adoktl.ui.components.CardGroupIcon
import com.adoktl.ui.components.ExpressiveIconButton
import com.adoktl.ui.i18n.LocalStrings
import com.adoktl.ui.theme.AdoktlColors
import com.adoktl.ui.theme.AdoktlMotion
import kotlin.math.roundToInt

data class ZipLevelChoice(
    val entryPath: String,
    val sizeBytes: Long
)

data class ZipArchiveSelection(
    val filePath: String,
    val archiveName: String,
    val entries: List<ZipLevelChoice>
)

@Composable
fun ZipLevelSelectDialog(
    selection: ZipArchiveSelection?,
    onSelect: (ZipLevelChoice) -> Unit,
    onCancel: () -> Unit
) {
    if (selection == null) return
    val strings = LocalStrings.current

    Dialog(
        onDismissRequest = onCancel,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .widthIn(min = 380.dp, max = 560.dp)
                .fillMaxWidth(0.92f)
                .heightIn(max = 600.dp),
            shape = AlertDialogDefaults.shape,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 6.dp,
            shadowElevation = 12.dp
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 24.dp, end = 14.dp, top = 18.dp, bottom = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.FolderZip,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = strings.zipDialogTitle,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = selection.archiveName,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    ExpressiveIconButton(
                        onClick = onCancel,
                        icon = Icons.Default.Close,
                        contentDescription = strings.cancel
                    )
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                Text(
                    text = strings.zipDialogHint,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 14.dp)
                )

                val total = selection.entries.size
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .heightIn(max = 360.dp)
                        .padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    itemsIndexed(selection.entries) { idx, opt ->
                        val normalized = opt.entryPath.replace('\\', '/')
                        val fileName = normalized.substringAfterLast('/')
                        val parentDir = normalized.substringBeforeLast('/', "")
                        val interaction = remember { MutableInteractionSource() }
                        val pressed by interaction.collectIsPressedAsState()
                        val topCorner by animateDpAsState(
                            targetValue = if (pressed || total == 1 || idx == 0) 20.dp else 4.dp,
                            animationSpec = AdoktlMotion.fastSpatialSpec()
                        )
                        val bottomCorner by animateDpAsState(
                            targetValue = if (pressed || total == 1 || idx == total - 1) 20.dp else 4.dp,
                            animationSpec = AdoktlMotion.fastSpatialSpec()
                        )
                        Surface(
                            shape = RoundedCornerShape(
                                topStart = topCorner,
                                topEnd = topCorner,
                                bottomStart = bottomCorner,
                                bottomEnd = bottomCorner
                            ),
                            color = AdoktlColors.cardItemColor,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(
                                    RoundedCornerShape(
                                        topStart = topCorner,
                                        topEnd = topCorner,
                                        bottomStart = bottomCorner,
                                        bottomEnd = bottomCorner
                                    )
                                )
                                .clickable(
                                    interactionSource = interaction,
                                    indication = LocalIndication.current
                                ) { onSelect(opt) }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                CardGroupIcon(
                                    icon = Icons.Default.Description,
                                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = fileName,
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (parentDir.isNotEmpty()) {
                                        Text(
                                            text = opt.entryPath,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                val sizeLabel = formatArchiveSize(opt.sizeBytes)
                                if (sizeLabel.isNotEmpty()) {
                                    CardGroupBadge(
                                        text = sizeLabel,
                                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant,
                    modifier = Modifier.padding(top = 12.dp)
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onCancel, shape = CircleShape) {
                        Text(strings.cancel)
                    }
                }
            }
        }
    }
}

internal fun formatArchiveSize(bytes: Long): String {
    if (bytes <= 0L) return ""
    val kb = bytes / 1024.0
    if (kb < 1024.0) return "${((kb * 10.0).roundToInt() / 10.0)} KB"
    val mb = kb / 1024.0
    if (mb < 1024.0) return "${((mb * 100.0).roundToInt() / 100.0)} MB"
    val gb = mb / 1024.0
    return "${((gb * 100.0).roundToInt() / 100.0)} GB"
}
