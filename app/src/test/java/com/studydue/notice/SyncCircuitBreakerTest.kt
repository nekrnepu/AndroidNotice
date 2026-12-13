package com.studydue.notice

import com.studydue.notice.network.RateLimitException
import com.studydue.notice.network.SyncCircuitBreaker
import com.studydue.notice.network.SyncException
import com.studydue.notice.network.VerificationRequiredException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class SyncCircuitBreakerTest {
    @Test
    fun verificationPreventsEverySubsequentRequest() {
        val breaker = SyncCircuitBreaker()
        var enteredRequestBody = 0
        repeat(4) { index ->
            if (index == 1) breaker.trip(VerificationRequiredException())
            try {
                breaker.checkNotStopped()
                enteredRequestBody++
            } catch (_: VerificationRequiredException) {
                // Expected for the triggering request and all later requests.
            }
        }
        assertEquals(1, enteredRequestBody)
        assertTrue(breaker.isStopped)
        assertTrue(breaker.isVerificationRequired)
    }

    @Test
    fun rateLimitAlsoStopsTheRun() {
        val breaker = SyncCircuitBreaker()
        breaker.trip(RateLimitException())
        assertTrue(breaker.isStopped)
        assertFalse(breaker.isVerificationRequired)
        try {
            breaker.checkNotStopped()
            fail("Rate-limited run should not continue")
        } catch (_: RateLimitException) {
            // Expected.
        }
    }

    @Test
    fun ordinaryCourseFailureDoesNotStopOtherCourses() {
        val breaker = SyncCircuitBreaker()
        breaker.trip(SyncException("课程页面格式变化"))
        assertFalse(breaker.isStopped)
        breaker.checkNotStopped()
    }

    @Test
    fun firstStopReasonIsPreserved() {
        val breaker = SyncCircuitBreaker()
        breaker.trip(VerificationRequiredException())
        breaker.trip(RateLimitException())
        try {
            breaker.checkNotStopped()
            fail("Stopped run should not continue")
        } catch (_: VerificationRequiredException) {
            // The first signal remains the user-facing reason.
        }
    }
}
