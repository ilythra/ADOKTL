package com.adoktl.platform.desktop.gfx

import org.lwjgl.system.JNI
import org.lwjgl.system.windows.WindowsLibrary
import java.util.concurrent.atomic.AtomicInteger

/**
 * Reference-counted wrapper around Windows `winmm.dll` `timeBeginPeriod(1)` /
 * `timeEndPeriod(1)` so frame pacing isn't quantized to Windows' default 15.6 ms tick.
 * No-op on non-Windows platforms.
 */
object WinTimerPeriod {
    private val refCount = AtomicInteger(0)

    private val winmmLib: WindowsLibrary? by lazy {
        val os = System.getProperty("os.name", "").lowercase()
        if (!os.contains("win")) return@lazy null
        runCatching { WindowsLibrary("winmm.dll") }.getOrNull()
    }

    private val fnBegin: Long by lazy {
        winmmLib?.getFunctionAddress("timeBeginPeriod") ?: 0L
    }

    private val fnEnd: Long by lazy {
        winmmLib?.getFunctionAddress("timeEndPeriod") ?: 0L
    }

    fun acquire() {
        val b = fnBegin
        if (b == 0L) return
        if (refCount.getAndIncrement() == 0) {
            runCatching { JNI.callI(1, b) }
        }
    }

    fun release() {
        val e = fnEnd
        if (e == 0L) return
        while (true) {
            val cur = refCount.get()
            if (cur <= 0) return
            if (refCount.compareAndSet(cur, cur - 1)) {
                if (cur == 1) {
                    runCatching { JNI.callI(1, e) }
                }
                return
            }
        }
    }
}
