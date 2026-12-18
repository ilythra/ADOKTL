package com.adoktl.util

expect fun currentTimeMillis(): Long

expect fun httpGetText(url: String, headers: Map<String, String> = emptyMap()): String
