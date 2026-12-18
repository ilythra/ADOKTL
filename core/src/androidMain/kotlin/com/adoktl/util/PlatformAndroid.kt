package com.adoktl.util

import java.net.HttpURLConnection
import java.net.URL

actual fun currentTimeMillis(): Long = (System.nanoTime() / 1_000_000)

actual fun httpGetText(url: String, headers: Map<String, String>): String {
    var currentUrl = url
    repeat(6) {
        val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            instanceFollowRedirects = false
            connectTimeout = 12_000
            readTimeout = 15_000
            for ((k, v) in headers) setRequestProperty(k, v)
        }
        try {
            val code = conn.responseCode
            if (code in listOf(301, 302, 303, 307, 308)) {
                val loc = conn.getHeaderField("Location") ?: error("Redirect missing Location")
                currentUrl = URL(URL(currentUrl), loc).toString()
            } else if (code in 200..299) {
                return conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            } else {
                val errBody = conn.errorStream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }?.take(200)
                error("HTTP $code${if (errBody.isNullOrBlank()) "" else ": $errBody"}")
            }
        } finally {
            conn.disconnect()
        }
    }
    error("Too many redirects")
}
