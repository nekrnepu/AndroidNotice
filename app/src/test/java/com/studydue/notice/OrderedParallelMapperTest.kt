package com.studydue.notice

import com.studydue.notice.network.mapOrderedParallel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

class OrderedParallelMapperTest {
    @Test
    fun preservesCourseOrderWhenRequestsFinishOutOfOrder() {
        val result = mapOrderedParallel(listOf(50, 5, 25, 1), parallelism = 2) { delay ->
            Thread.sleep(delay.toLong())
            "course-$delay"
        }
        assertEquals(listOf("course-50", "course-5", "course-25", "course-1"), result)
    }

    @Test
    fun neverExercisesMoreThanTwoCoursesAtOnce() {
        val active = AtomicInteger()
        val maximum = AtomicInteger()
        val result = mapOrderedParallel(List(6) { it }, parallelism = 2) { item ->
            val current = active.incrementAndGet()
            maximum.updateAndGet { previous -> maxOf(previous, current) }
            Thread.sleep(25)
            active.decrementAndGet()
            item * 2
        }
        assertEquals(listOf(0, 2, 4, 6, 8, 10), result)
        assertTrue("Observed ${maximum.get()} concurrent requests", maximum.get() <= 2)
    }

    @Test
    fun emptyCourseListDoesNotCreateWork() {
        var calls = 0
        val result = mapOrderedParallel(emptyList<Int>(), parallelism = 2) {
            calls++
            it
        }
        assertEquals(emptyList<Int>(), result)
        assertEquals(0, calls)
    }
}
