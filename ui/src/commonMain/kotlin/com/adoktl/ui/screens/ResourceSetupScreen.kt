package com.adoktl.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Language
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.adoktl.resources.ResourcePackManager
import com.adoktl.resources.ResourceTransferProgress
import com.adoktl.ui.components.CardGroupBadge
import com.adoktl.ui.components.MaterialChoiceChips
import com.adoktl.ui.i18n.LocalStrings
import com.adoktl.ui.theme.AdoktlColors
import com.adoktl.version.AppVersionInfo
import com.adoktl.version.BuildVersion
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.roundToInt

/**
 * Shared state holder for resource pack import / download dialogs across Setup & Settings.
 */
class ResourceTransferController {
    var showUrlDialog by mutableStateOf(false)
    var urlInput by mutableStateOf(AppVersionInfo.defaultResourcePackUrl())
    var isWorking by mutableStateOf(false)
    var progress by mutableStateOf<ResourceTransferProgress?>(null)
    var errorMessage by mutableStateOf<String?>(null)
    private var cancelFlag = AtomicBoolean(false)

    fun openDownloadPrompt() {
        urlInput = AppVersionInfo.defaultResourcePackUrl()
        errorMessage = null
        showUrlDialog = true
    }

    fun startDownload(url: String, invalidMsg: String, failedFmt: (String) -> String) {
        showUrlDialog = false
        errorMessage = null
        isWorking = true
        val flag = AtomicBoolean(false)
        cancelFlag = flag
        progress = ResourceTransferProgress("downloading", 0L, -1L)
        Thread({
            try {
                ResourcePackManager.downloadAndInstall(
                    url = url,
                    isCancelled = { flag.get() },
                    onProgress = { p -> progress = p }
                )
            } catch (_: InterruptedException) {
                // Cancelled cleanly
            } catch (t: Throwable) {
                val msg = if (t.message?.contains("Invalid", ignoreCase = true) == true) {
                    invalidMsg
                } else {
                    failedFmt(t.message ?: "Error")
                }
                errorMessage = msg
            } finally {
                isWorking = false
                progress = null
            }
        }, "ADOKTL-ResourceDownload").apply {
            isDaemon = true
            start()
        }
    }

    fun importLocalFile(path: String, invalidMsg: String) {
        errorMessage = null
        isWorking = true
        progress = ResourceTransferProgress("installing", 0L, -1L)
        Thread({
            try {
                ResourcePackManager.installFromLocalPath(path)
            } catch (t: Throwable) {
                errorMessage = t.message?.takeIf { it.isNotBlank() } ?: invalidMsg
            } finally {
                isWorking = false
                progress = null
            }
        }, "ADOKTL-ResourceImport").apply {
            isDaemon = true
            start()
        }
    }

    fun cancelDownload() {
        cancelFlag.set(true)
        isWorking = false
        progress = null
    }
}

@Composable
fun ResourceSetupScreen(
    languageSetting: String,
    onLanguageChange: (String) -> Unit,
    onRequestImportResource: (ResourceTransferController) -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalStrings.current
    val uriHandler = LocalUriHandler.current
    val controller = remember { ResourceTransferController() }

    Scaffold(
        modifier = modifier,
        containerColor = AdoktlColors.pageContainerColor
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 24.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                modifier = Modifier
                    .widthIn(min = 320.dp, max = 520.dp)
                    .fillMaxWidth(),
                shape = RoundedCornerShape(28.dp),
                color = AdoktlColors.cardItemColor,
                tonalElevation = 2.dp
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(64.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.Inventory2,
                                contentDescription = null,
                                modifier = Modifier.size(30.dp)
                            )
                        }
                    }

                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = strings.appTitle,
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center
                        )
                        CardGroupBadge(text = BuildVersion.DISPLAY_VERSION)
                    }

                    Text(
                        text = strings.resourceMissingMessage,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )

                    AssistChip(
                        onClick = {
                            runCatching {
                                uriHandler.openUri(AppVersionInfo.resourceDocsUrl(strings.languageCode))
                            }
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.HelpOutline,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        label = { Text(strings.resourceWhatIsThis) }
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        FilledTonalButton(
                            onClick = { onRequestImportResource(controller) },
                            enabled = !controller.isWorking,
                            shape = CircleShape,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.FolderOpen,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(strings.resourceImport, maxLines = 1)
                        }

                        Button(
                            onClick = { controller.openDownloadPrompt() },
                            enabled = !controller.isWorking,
                            shape = CircleShape,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.CloudDownload,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(strings.resourceDownload, maxLines = 1)
                        }
                    }

                    Spacer(Modifier.height(4.dp))

                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Language,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = strings.languageLabel,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            MaterialChoiceChips(
                                options = listOf(
                                    "auto" to strings.langAuto,
                                    "en" to strings.langEnglish,
                                    "zh-CN" to strings.langChinese
                                ),
                                selected = languageSetting,
                                onSelect = onLanguageChange
                            )
                        }
                    }
                }
            }
        }
    }

    ResourceTransferDialogs(controller = controller)
}

@Composable
fun ResourceTransferDialogs(controller: ResourceTransferController) {
    val strings = LocalStrings.current

    if (controller.showUrlDialog) {
        AlertDialog(
            onDismissRequest = { controller.showUrlDialog = false },
            icon = { Icon(Icons.Default.CloudDownload, contentDescription = null) },
            title = { Text(strings.resourceDownloadTitle) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (strings.resourceDownloadUrlHint.isNotBlank()) {
                        Text(
                            text = strings.resourceDownloadUrlHint,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    OutlinedTextField(
                        value = controller.urlInput,
                        onValueChange = { controller.urlInput = it },
                        label = { Text(strings.resourceDownloadUrlLabel) },
                        singleLine = false,
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        controller.startDownload(
                            url = controller.urlInput,
                            invalidMsg = strings.resourceInvalidError,
                            failedFmt = strings.resourceDownloadFailed
                        )
                    },
                    enabled = controller.urlInput.isNotBlank()
                ) {
                    Text(strings.confirm)
                }
            },
            dismissButton = {
                TextButton(onClick = { controller.showUrlDialog = false }) {
                    Text(strings.cancel)
                }
            }
        )
    }

    val prog = controller.progress
    if (controller.isWorking && prog != null) {
        AlertDialog(
            onDismissRequest = {},
            icon = { Icon(Icons.Default.Inventory2, contentDescription = null) },
            title = {
                Text(
                    if (prog.stage == "installing") strings.resourceInstalling
                    else strings.resourceDownloading
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    val hasTotal = prog.totalBytes > 0L && prog.stage == "downloading"
                    if (hasTotal) {
                        val frac = (prog.downloadedBytes.toFloat() / prog.totalBytes.toFloat()).coerceIn(0f, 1f)
                        LinearProgressIndicator(
                            progress = { frac },
                            modifier = Modifier.fillMaxWidth()
                        )
                        val curMb = formatOneDecimalMb(prog.downloadedBytes)
                        val totMb = formatOneDecimalMb(prog.totalBytes)
                        Text(
                            text = strings.resourceDownloadProgress(curMb, totMb),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { controller.cancelDownload() }) {
                    Text(strings.cancel)
                }
            }
        )
    }

    val err = controller.errorMessage
    if (err != null) {
        AlertDialog(
            onDismissRequest = { controller.errorMessage = null },
            title = { Text(strings.resourceMissingTitle) },
            text = { Text(err) },
            confirmButton = {
                Button(
                    onClick = { controller.errorMessage = null },
                    colors = ButtonDefaults.buttonColors()
                ) {
                    Text(strings.dismiss)
                }
            }
        )
    }
}

private fun formatOneDecimalMb(bytes: Long): String {
    val tenths = ((bytes.toDouble() / (1024.0 * 1024.0)) * 10.0).roundToInt()
    val whole = tenths / 10
    val dec = tenths % 10
    return "$whole.$dec"
}
