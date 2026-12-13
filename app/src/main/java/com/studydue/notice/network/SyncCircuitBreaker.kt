package com.studydue.notice.network

/**
 * Shared stop state for one synchronization run.
 *
 * Verification and rate limiting are account/session-wide signals, not ordinary
 * per-course failures. Ordinary parsing errors deliberately do not trip this guard.
 */
class SyncCircuitBreaker {
    @Volatile
    private var stopReason: SyncException? = null

    val isStopped: Boolean get() = stopReason != null
    val isVerificationRequired: Boolean get() = stopReason is VerificationRequiredException

    fun checkNotStopped() {
        stopReason?.let { throw it }
    }

    fun trip(reason: SyncException) {
        if (reason !is VerificationRequiredException && reason !is RateLimitException) return
        synchronized(this) {
            if (stopReason == null) stopReason = reason
        }
    }
}
