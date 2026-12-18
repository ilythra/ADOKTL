package com.adoktl.resources

import kotlinx.coroutines.flow.StateFlow

/**
 * Unified runtime manager for `.adoktl.xz` resource files.
 * Priority: installed external `.adoktl.xz` > bundled resource files (`full` / XAPK) > missing.
 */
expect object ResourcePackManager {
    val state: StateFlow<ResourcePackState>

    fun initializeIfNeeded()

    fun refreshState(): ResourcePackState

    fun openAssetBytes(relativePath: String): ByteArray?

    fun readTextAsset(relativePath: String): String?

    fun listRelativeFiles(prefix: String): List<String>

    fun loadI18nStrings(languageFolder: String): Map<String, String>

    fun installFromLocalPath(path: String): ResourcePackState

    fun downloadAndInstall(
        url: String,
        isCancelled: () -> Boolean = { false },
        onProgress: (ResourceTransferProgress) -> Unit = {}
    ): ResourcePackState

    fun clearExternalOverride(): ResourcePackState
}
