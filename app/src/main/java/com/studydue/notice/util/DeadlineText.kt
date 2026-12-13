package com.studydue.notice.util

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

object DeadlineText {
    private val time = DateTimeFormatter.ofPattern("HH:mm", Locale.CHINA)
    private val date = DateTimeFormatter.ofPattern("M月d日 HH:mm", Locale.CHINA)
    private val dateWithYear = DateTimeFormatter.ofPattern("yyyy年M月d日 HH:mm", Locale.CHINA)

    @JvmStatic
    fun format(deadline: Long?, now: Long, zone: ZoneId = ZoneId.systemDefault()): String {
        if (deadline == null) return "截止未识别"
        val target = Instant.ofEpochMilli(deadline).atZone(zone)
        val current = Instant.ofEpochMilli(now).atZone(zone)
        if (deadline < now) return "已截止 · ${date.format(target)}"
        return when (target.toLocalDate()) {
            current.toLocalDate() -> "今天 ${time.format(target)} 截止"
            current.toLocalDate().plusDays(1) -> "明天 ${time.format(target)} 截止"
            else -> {
                val formatter = if (target.year == current.year) date else dateWithYear
                "${formatter.format(target)} 截止"
            }
        }
    }

    @JvmStatic
    fun compact(deadline: Long?, now: Long, zone: ZoneId = ZoneId.systemDefault()): String {
        if (deadline == null) return "日期待确认"
        val target = Instant.ofEpochMilli(deadline).atZone(zone)
        val current = Instant.ofEpochMilli(now).atZone(zone)
        if (deadline < now) return "已截止 ${target.monthValue}月${target.dayOfMonth}日"
        return when (target.toLocalDate()) {
            current.toLocalDate() -> "今天 ${time.format(target)}"
            current.toLocalDate().plusDays(1) -> "明天 ${time.format(target)}"
            else -> if (target.year == current.year) {
                date.format(target)
            } else {
                "${target.year}年${target.monthValue}月${target.dayOfMonth}日"
            }
        }
    }

    @JvmStatic
    fun isUrgent(deadline: Long?, now: Long): Boolean =
        deadline != null && deadline >= now && deadline - now <= Duration.ofHours(24).toMillis()

    @JvmStatic
    fun relativeSummary(deadline: Long?, now: Long): String {
        if (deadline == null) return "日期待确认"
        val hours = (deadline - now) / 3_600_000
        return when {
            deadline < now -> "需要尽快处理"
            hours < 1 -> "不到 1 小时"
            hours < 24 -> "还剩 $hours 小时"
            else -> "还剩 ${hours / 24} 天"
        }
    }
}
