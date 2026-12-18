package com.adoktl.util

import platform.windows.GetTickCount64

actual fun currentTimeMillis(): Long = GetTickCount64().toLong()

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
