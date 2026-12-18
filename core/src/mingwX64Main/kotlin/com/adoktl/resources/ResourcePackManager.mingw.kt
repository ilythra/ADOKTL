package com.adoktl.resources

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

actual object ResourcePackManager {
    private val _state = MutableStateFlow(ResourcePackState())
    actual val state: StateFlow<ResourcePackState> = _state.asStateFlow()

    actual fun initializeIfNeeded() {}
    actual fun refreshState(): ResourcePackState = _state.value
    actual fun openAssetBytes(relativePath: String): ByteArray? = null
    actual fun readTextAsset(relativePath: String): String? = null
    actual fun listRelativeFiles(prefix: String): List<String> = emptyList()
    actual fun loadI18nStrings(languageFolder: String): Map<String, String> = emptyMap()
    actual fun installFromLocalPath(path: String): ResourcePackState = error("Unsupported on native stub")
    actual fun downloadAndInstall(
        url: String,
        isCancelled: () -> Boolean,
        onProgress: (ResourceTransferProgress) -> Unit
    ): ResourcePackState = error("Unsupported on native stub")
    actual fun clearExternalOverride(): ResourcePackState = _state.value
}
