package com.adoktl.util

expect fun currentTimeMillis(): Long

expect fun httpGetText(url: String, headers: Map<String, String> = emptyMap()): String

expect fun availableParallelism(): Int

expect fun runParallelWorkers(workerCount: Int, block: (workerIndex: Int) -> Unit)

expect class AtomicCounter(initial: Int = 0) {
    fun get(): Int
    fun incrementAndGet(): Int
    fun addAndGet(delta: Int): Int
}

expect class MonotonicProgress(total: Int, callback: (done: Int, total: Int) -> Unit) {
    fun add(delta: Int)
    fun finish()
}
