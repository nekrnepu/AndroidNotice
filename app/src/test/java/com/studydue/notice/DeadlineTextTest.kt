package com.studydue.notice

import com.studydue.notice.util.DeadlineText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class DeadlineTextTest {
    private val zone: ZoneId = ZoneId.of("Asia/Shanghai")
    private val now = ZonedDateTime.of(2026, 12, 13, 12, 0, 0, 0, zone).toInstant().toEpochMilli()

    @Test
    fun formatsTodayTomorrowAndOverdue() {
        val today = ZonedDateTime.of(2026, 12, 13, 18, 30, 0, 0, zone).toInstant().toEpochMilli()
        val tomorrow = ZonedDateTime.of(2026, 12, 14, 9, 0, 0, 0, zone).toInstant().toEpochMilli()
        assertEquals("今天 18:30 截止", DeadlineText.format(today, now, zone))
        assertEquals("明天 09:00 截止", DeadlineText.format(tomorrow, now, zone))
        assertTrue(DeadlineText.format(now - 1, now, zone).startsWith("已截止"))
        assertEquals("截止未识别", DeadlineText.format(null, now, zone))
    }

    @Test
    fun detectsTwentyFourHourUrgency() {
        assertTrue(DeadlineText.isUrgent(now + 60_000, now))
        assertFalse(DeadlineText.isUrgent(now + 25 * 3_600_000, now))
        assertFalse(DeadlineText.isUrgent(now - 1, now))
    }

    @Test
    fun compactsDeadlinesForNarrowWidget() {
        val today = ZonedDateTime.of(2026, 12, 13, 18, 30, 0, 0, zone).toInstant().toEpochMilli()
        val tomorrow = ZonedDateTime.of(2026, 12, 14, 9, 0, 0, 0, zone).toInstant().toEpochMilli()
        val nextYear = ZonedDateTime.of(2027, 1, 5, 18, 30, 0, 0, zone).toInstant().toEpochMilli()
        assertEquals("今天 18:30", DeadlineText.compact(today, now, zone))
        assertEquals("明天 09:00", DeadlineText.compact(tomorrow, now, zone))
        assertEquals("2027年1月5日", DeadlineText.compact(nextYear, now, zone))
        assertEquals("日期待确认", DeadlineText.compact(null, now, zone))
    }
}
