package com.adoktl.ui.platform

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

actual object PlatformPermissions {
    actual val isSupported: Boolean = false
    private val _status = MutableStateFlow(AndroidPermissionStatus())
    actual val status: StateFlow<AndroidPermissionStatus> = _status.asStateFlow()
    actual fun refresh() {}
    actual fun requestAllFilesAccess() {}
    actual fun requestNotificationPermission() {}
}
