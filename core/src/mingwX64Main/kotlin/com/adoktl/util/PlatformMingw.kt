package com.adoktl.util

import platform.windows.GetTickCount64

actual fun currentTimeMillis(): Long = GetTickCount64().toLong()

actual fun httpGetText(url: String, headers: Map<String, String>): String =
    error("HTTP update check is only supported on JVM and Android builds")
