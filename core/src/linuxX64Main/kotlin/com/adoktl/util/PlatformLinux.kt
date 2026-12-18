package com.adoktl.util

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import platform.posix.clock_gettime
import platform.posix.CLOCK_MONOTONIC
import platform.posix.timespec

@OptIn(ExperimentalForeignApi::class)
actual fun currentTimeMillis(): Long = memScoped {
    val ts = alloc<timespec>()
    clock_gettime(CLOCK_MONOTONIC, ts.ptr)
    ts.tv_sec * 1000L + ts.tv_nsec / 1_000_000L
}

actual fun httpGetText(url: String, headers: Map<String, String>): String =
    error("HTTP update check is only supported on JVM and Android builds")

actual fun availableParallelism(): Int = 1

actual fun runParallelWorkers(workerCount: Int, block: (workerIndex: Int) -> Unit) {
    for (i in 0 until workerCount.coerceAtLeast(1)) {
        block(i)
    }
}

actual class AtomicCounter actual constructor(initial: Int) {
    private var value: Int = initial
    actual fun get(): Int = value
    actual fun incrementAndGet(): Int = ++value
    actual fun addAndGet(delta: Int): Int {
        value += delta
        return value
    }
}

actual class MonotonicProgress actual constructor(
    private val total: Int,
    private val callback: (done: Int, total: Int) -> Unit
) {
    private var done: Int = 0

    actual fun add(delta: Int) {
        if (delta <= 0) return
        val next = (done + delta).coerceAtMost(total)
        if (next > done) {
            done = next
            callback(done, total)
        }
    }

    actual fun finish() {
        done = total
        callback(done, total)
    }
}
