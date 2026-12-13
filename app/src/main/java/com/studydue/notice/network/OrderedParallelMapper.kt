package com.studydue.notice.network

import java.util.concurrent.Callable
import java.util.concurrent.ExecutionException
import java.util.concurrent.Executors
import java.util.concurrent.Future

/** Bounds in-flight work, preserves input order, and never leaves worker threads running. */
internal fun <T, R> mapOrderedParallel(
    items: List<T>,
    parallelism: Int,
    transform: (T) -> R
): List<R> {
    require(parallelism > 0) { "parallelism must be positive" }
    if (items.isEmpty()) return emptyList()
    val workerCount = minOf(parallelism, items.size)
    val executor = Executors.newFixedThreadPool(workerCount)
    val pending = ArrayDeque<Future<R>>(workerCount)
    var nextIndex = 0

    fun submitNext() {
        val index = nextIndex++
        pending.addLast(executor.submit(Callable { transform(items[index]) }))
    }

    return try {
        repeat(workerCount) { submitNext() }
        buildList {
            items.indices.forEach { _ ->
                val value = try {
                    pending.removeFirst().get()
                } catch (error: ExecutionException) {
                    when (val cause = error.cause) {
                        is Exception -> throw cause
                        is Error -> throw cause
                        else -> throw error
                    }
                } catch (error: InterruptedException) {
                    Thread.currentThread().interrupt()
                    throw error
                }
                add(value)
                if (nextIndex < items.size) submitNext()
            }
        }
    } finally {
        executor.shutdownNow()
    }
}
