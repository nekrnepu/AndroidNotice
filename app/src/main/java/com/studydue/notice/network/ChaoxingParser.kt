package com.studydue.notice.network

import com.studydue.notice.data.Course
import com.studydue.notice.data.WorkEntry
import org.jsoup.Jsoup
import java.net.URLDecoder
import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.math.abs

data class ParsedWorkDetail(
    val title: String?,
    val deadlineText: String?
)

data class ParsedExam(
    val name: String,
    val start: LocalDateTime,
    val end: LocalDateTime,
    val status: String,
    val answerStatus: String,
    val url: String
)

/** Pure JVM parsers kept separate from networking so page fixtures can be unit-tested. */
object ChaoxingParser {
    private val doneMarks = listOf("已完成", "已提交", "待批阅", "已批阅", "已批改", "已交卷")
    private val courseLink = Regex("stucoursemiddle\\?([^\\\"'\\s>]+)")
    private val monthDayTime = Regex("(\\d{1,2})-(\\d{1,2})\\s+(\\d{1,2}):(\\d{2})")
    private val fullDateTime = Regex("(\\d{4})-(\\d{1,2})-(\\d{1,2})\\s+(\\d{1,2}):(\\d{2})")

    fun isPending(status: String): Boolean = doneMarks.none { status.contains(it) }

    fun isLoginPage(url: String, html: String): Boolean =
        url.contains("passport2.chaoxing.com/login") ||
            (html.contains("用户登录") && html.contains("passport2.chaoxing.com"))

    /* Script names alone are not evidence of a challenge; visible challenge text or redirect is. */
    fun isVerificationUrl(url: String): Boolean = url.contains("/antispiderShowVerify.ac")

    fun isVerificationPage(url: String, html: String): Boolean {
        if (isVerificationUrl(url)) return true
        val visibleText = Jsoup.parse(html).body()?.text().orEmpty()
        if (visibleText.length > 1200) return false
        return listOf(
            "人机验证",
            "安全验证",
            "请完成验证",
            "拖动滑块",
            "操作异常，请输入图片中的验证码"
        ).any(visibleText::contains)
    }

    fun parseFid(baseHtml: String): String? {
        val patterns = listOf(
            Regex("[\\\"']fid[\\\"']\\s*:\\s*[\\\"']?(\\d+)[\\\"']?"),
            Regex("var\\s+fid\\s*=\\s*['\\\"](\\d+)['\\\"]")
        )
        return patterns.firstNotNullOfOrNull { it.find(baseHtml)?.groupValues?.get(1) }
    }

    fun hiddenValue(html: String, id: String): String = hiddenValues(html, setOf(id))[id].orEmpty()

    fun hiddenValues(html: String, ids: Set<String>): Map<String, String> {
        val document = Jsoup.parse(html)
        return ids.associateWith { id -> document.selectFirst("#$id")?.attr("value").orEmpty() }
    }

    fun parseCourses(html: String): List<Course> {
        val courses = mutableListOf<Course>()
        val seen = mutableSetOf<Triple<String, String, String>>()
        courseLink.findAll(html).forEach { match ->
            val params = parseQuery(match.groupValues[1].replace("&amp;", "&"))
            val id = params["courseid"] ?: return@forEach
            val classId = params["clazzid"] ?: return@forEach
            val cpi = params["cpi"] ?: return@forEach
            val key = Triple(id, classId, cpi)
            if (!seen.add(key)) return@forEach
            val end = minOf(html.length, match.range.last + 2501)
            val fragment = Jsoup.parseBodyFragment(html.substring(match.range.last + 1, end))
            val name = fragment.selectFirst(".course-name[title]")?.attr("title")
                ?.trim().orEmpty().ifEmpty { "未命名课程" }
            val teacher = fragment.selectFirst("p.line2.color3[title]")?.attr("title")
                ?.trim().orEmpty()
            courses += Course(id, classId, cpi, name, teacher)
        }
        return courses
    }

    fun parseWorkList(html: String): List<WorkEntry> {
        val document = Jsoup.parse(html)
        return document.select("li[data]").mapNotNull { item ->
            if (!item.attr("onclick").contains("goTask")) return@mapNotNull null
            val title = item.selectFirst("p.overHidden2.fl")?.text()
                ?: item.selectFirst("p.overHidden2")?.text()
                ?: return@mapNotNull null
            val status = item.selectFirst("p.status.fl")?.text()
                ?: item.selectFirst("p.status")?.text().orEmpty()
            WorkEntry(title.trim(), status.trim(), resolveUrl(item.attr("data")))
        }
    }

    fun parseHomeworkDetail(html: String): ParsedWorkDetail {
        val text = Jsoup.parse(html).text().replace(Regex("\\s+"), " ")
        val amountMarker = Regex("题量[:：]").find(text)
        val title = amountMarker?.let { marker ->
            val head = text.substring(0, marker.range.first)
            val start = head.lastIndexOf("作业详情")
            if (start >= 0) head.substring(start + 4).trim().ifEmpty { null } else null
        }
        val deadline = Regex(
            "作答时间[:：]\\s*\\d{1,2}-\\d{1,2}\\s+\\d{1,2}:\\d{2}\\s*至\\s*" +
                "(\\d{1,2}-\\d{1,2}\\s+\\d{1,2}:\\d{2})"
        ).find(text)?.groupValues?.get(1)
        return ParsedWorkDetail(title, deadline)
    }

    /** Homework pages omit the year; choose the closest year, including across New Year. */
    fun nearestDateTime(monthDay: String, today: LocalDate): LocalDateTime? {
        val match = monthDayTime.matchEntire(monthDay.trim()) ?: return null
        val (month, day, hour, minute) = match.destructured
        return listOf(today.year - 1, today.year, today.year + 1).mapNotNull { year ->
            runCatching {
                LocalDateTime.of(year, month.toInt(), day.toInt(), hour.toInt(), minute.toInt())
            }.getOrNull()
        }.minByOrNull { abs(it.toLocalDate().toEpochDay() - today.toEpochDay()) }
    }

    fun parseExams(html: String): List<ParsedExam> {
        val document = Jsoup.parse(html)
        return document.select("tr.dataTr").mapNotNull { row ->
            val cells = row.select("td")
            if (cells.size < 8) return@mapNotNull null
            val name = cells[1].text().trim()
            val timeText = cells[2].text().replace(Regex("\\s+"), " ").trim()
            val startMatch = fullDateTime.find(timeText) ?: return@mapNotNull null
            val endMatch = fullDateTime.findAll(timeText).lastOrNull() ?: startMatch
            val start = localDateTime(startMatch) ?: return@mapNotNull null
            val end = localDateTime(endMatch) ?: start
            if (name.isEmpty()) return@mapNotNull null
            val href = cells[1].selectFirst("a[href]")?.attr("href").orEmpty()
            ParsedExam(
                name = name,
                start = start,
                end = end,
                status = cells[4].text().trim(),
                answerStatus = cells[5].text().trim(),
                url = resolveUrl(href)
            )
        }
    }

    private fun localDateTime(match: MatchResult): LocalDateTime? = runCatching {
        val values = match.groupValues.drop(1).map(String::toInt)
        LocalDateTime.of(values[0], values[1], values[2], values[3], values[4])
    }.getOrNull()

    private fun parseQuery(raw: String): Map<String, String> = raw.split('&').mapNotNull { part ->
        val pieces = part.split('=', limit = 2)
        if (pieces.size != 2) return@mapNotNull null
        val key = URLDecoder.decode(pieces[0], "UTF-8")
        val value = URLDecoder.decode(pieces[1], "UTF-8")
        key to value
    }.toMap()

    private fun resolveUrl(raw: String): String = when {
        raw.startsWith("https://") || raw.startsWith("http://") -> raw
        raw.startsWith("//") -> "https:$raw"
        raw.startsWith("/") -> "https://mooc1.chaoxing.com$raw"
        else -> raw
    }
}
