package com.adoktl.util

actual fun availableParallelism(): Int =
    Runtime.getRuntime().availableProcessors().coerceAtLeast(1)

actual fun runParallelWorkers(workerCount: Int, block: (workerIndex: Int) -> Unit) {
    if (workerCount <= 1) {
        block(0)
        return
    }
    var firstError: Throwable? = null
    val threads = Array(workerCount - 1) { i ->
        val idx = i + 1
        Thread({
            try {
                block(idx)
            } catch (t: Throwable) {
                if (firstError == null) firstError = t
            }
        }, "ADOKTL-Worker-$idx").apply {
            isDaemon = true
            start()
        }
    }
    try {
        block(0)
    } catch (t: Throwable) {
        if (firstError == null) firstError = t
    }
    for (t in threads) {
        while (true) {
            try {
                t.join()
                break
            } catch (_: InterruptedException) {
                // Ensure all workers finish touching shared buffers before returning
            }
        }
    }
    firstError?.let { throw it }
}

actual class AtomicCounter actual constructor(initial: Int) {
    private val ref = java.util.concurrent.atomic.AtomicInteger(initial)
    actual fun get(): Int = ref.get()
    actual fun incrementAndGet(): Int = ref.incrementAndGet()
    actual fun addAndGet(delta: Int): Int = ref.addAndGet(delta)
}

actual class MonotonicProgress actual constructor(
    private val total: Int,
    private val callback: (done: Int, total: Int) -> Unit
) {
    private var done: Int = 0

    @Synchronized
    actual fun add(delta: Int) {
        if (delta <= 0) return
        val next = (done + delta).coerceAtMost(total)
        if (next > done) {
            done = next
            callback(done, total)
        }
    }

    @Synchronized
    actual fun finish() {
        if (done < total) {
            done = total
        }
        callback(done, total)
    }
}
