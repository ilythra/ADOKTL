package com.adoktl.ui.platform

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Environment
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

actual object PlatformPermissions {
    actual val isSupported: Boolean = true

    private val _status = MutableStateFlow(AndroidPermissionStatus())
    actual val status: StateFlow<AndroidPermissionStatus> = _status.asStateFlow()

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var allFilesRequester: (() -> Unit)? = null

    @Volatile
    private var notificationRequester: (() -> Unit)? = null

    fun configure(
        context: Context,
        onRequestAllFiles: () -> Unit,
        onRequestNotification: () -> Unit
    ) {
        appContext = context.applicationContext
        allFilesRequester = onRequestAllFiles
        notificationRequester = onRequestNotification
        refresh()
    }

    actual fun refresh() {
        val ctx = appContext ?: return
        _status.value = AndroidPermissionStatus(
            allFilesGranted = hasAllFilesAccess(ctx),
            notificationGranted = hasNotificationAccess(ctx)
        )
    }

    actual fun requestAllFilesAccess() {
        allFilesRequester?.invoke()
    }

    actual fun requestNotificationPermission() {
        notificationRequester?.invoke()
    }

    fun hasAllFilesAccess(ctx: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            ContextCompat.checkSelfPermission(
                ctx,
                Manifest.permission.READ_EXTERNAL_STORAGE
            ) == PackageManager.PERMISSION_GRANTED
        }
    }

    fun hasNotificationAccess(ctx: Context): Boolean {
        val postOk = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                ctx,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
        return postOk && NotificationManagerCompat.from(ctx).areNotificationsEnabled()
    }
}
