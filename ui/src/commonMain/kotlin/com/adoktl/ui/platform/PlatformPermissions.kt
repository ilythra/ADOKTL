package com.adoktl.ui.platform

import kotlinx.coroutines.flow.StateFlow

data class AndroidPermissionStatus(
    val allFilesGranted: Boolean = false,
    val notificationGranted: Boolean = false
)

expect object PlatformPermissions {
    val isSupported: Boolean
    val status: StateFlow<AndroidPermissionStatus>
    fun refresh()
    fun requestAllFilesAccess()
    fun requestNotificationPermission()
}
