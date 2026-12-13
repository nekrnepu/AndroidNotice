package com.studydue.notice

import com.studydue.notice.network.ChaoxingParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

class ChaoxingParserTest {
    @Test
    fun verificationDetectionUsesActualRedirectOnly() {
        val verificationUrl = "https://mooc1.chaoxing.com/antispiderShowVerify.ac?uuid=abc"
        val workUrl = "https://mooc1.chaoxing.com/mooc-ans/mooc2/work/task?workId=9"
        assertTrue(ChaoxingParser.isVerificationUrl(verificationUrl))
        assertFalse(ChaoxingParser.isVerificationUrl(workUrl))
        assertFalse(
            ChaoxingParser.isVerificationPage(
                workUrl,
                "<html><body><script>const url = 'antispiderShowVerify.ac';</script>" +
                    "<h1>作业详情</h1><p>作答时间: 12-01 08:00 至 12-05 18:30</p></body></html>"
            )
        )
        assertTrue(
            ChaoxingParser.isVerificationPage(
                workUrl,
                "<html><body><h1>安全验证</h1><p>请完成验证后继续</p></body></html>"
            )
        )
    }

    @Test
    fun detectsReal9010VerificationHtml() {
        val realPage = """
            <!doctype html>
            <html><head><title>提示页面</title></head><body>
            <form action="/html/processVerify.ac">
                <div class="yzmTips">
                    <p>【9010】操作异常，请输入图片中的验证码</p>
                    <input type="text" id="ucode" name="ucode" maxlength="4">
                    <img id="ccc" src="/processVerifyPng.ac?t=1" width="104" height="44">
                </div>
            </form>
            </body></html>
        """.trimIndent()
        assertTrue(
            ChaoxingParser.isVerificationPage(
                "https://mooc1.chaoxing.com/mooc2/work/list",
                realPage
            )
        )
    }

    @Test
    fun parsesCoursesAndDeduplicatesClasses() {
        val link = "https://mooc1.chaoxing.com/visit/stucoursemiddle?courseid=123&clazzid=456&cpi=789"
        val html = """
            <a href="$link">进入课程</a><span class="course-name" title="高等数学">高等数学</span>
            <p class="line2 color3" title="张老师"></p>
            <a href="$link">重复入口</a><span class="course-name" title="高等数学">高等数学</span>
        """.trimIndent()
        val courses = ChaoxingParser.parseCourses(html)
        assertEquals(1, courses.size)
        assertEquals("123", courses[0].id)
        assertEquals("456", courses[0].classId)
        assertEquals("789", courses[0].cpi)
        assertEquals("高等数学", courses[0].name)
        assertEquals("张老师", courses[0].teacher)
    }

    @Test
    fun readsDynamicWorkSignature() {
        val html = """<input type="hidden" id="workEnc" value="abc123"><input id="enc" value="stu456">"""
        assertEquals("abc123", ChaoxingParser.hiddenValue(html, "workEnc"))
        assertEquals("stu456", ChaoxingParser.hiddenValue(html, "enc"))
        val values = ChaoxingParser.hiddenValues(html, setOf("workEnc", "openc", "enc"))
        assertEquals(mapOf("workEnc" to "abc123", "openc" to "", "enc" to "stu456"), values)
    }

    @Test
    fun parsesPendingWorkWithoutDecodingSignedUrl() {
        val html = """
            <ul><li onclick="goTask(this);" data="https://mooc1.chaoxing.com/mooc-ans/mooc2/work/task?workId=9&amp;enc=a%2Bb">
            <p class="overHidden2 fl">第一章练习</p><p class="status fl">未提交</p></li></ul>
        """.trimIndent()
        val items = ChaoxingParser.parseWorkList(html)
        assertEquals(1, items.size)
        assertEquals("第一章练习", items[0].title)
        assertTrue(items[0].url.contains("enc=a%2Bb"))
        assertTrue(ChaoxingParser.isPending(items[0].status))
        assertFalse(ChaoxingParser.isPending("待批阅"))
    }

    @Test
    fun parsesHomeworkDeadline() {
        val detail = ChaoxingParser.parseHomeworkDetail(
            "<html><title>作业详情</title><body><h1>作业详情 实验四</h1><p>题量: 3 满分: 100</p>" +
                "<p>作答时间: 12-01 08:00 至 01-05 18:30</p></body></html>"
        )
        assertEquals("实验四", detail.title)
        assertEquals("01-05 18:30", detail.deadlineText)
        assertEquals(
            LocalDateTime.of(2027, 1, 5, 18, 30),
            ChaoxingParser.nearestDateTime(detail.deadlineText!!, LocalDate.of(2026, 12, 13))
        )
        assertNull(ChaoxingParser.nearestDateTime("02-30 10:00", LocalDate.of(2026, 2, 1)))
    }

    @Test
    fun parsesExamRows() {
        val html = """
            <table><tr class="dataTr"><td>1</td><td><a href="/exam/1">期末考试</a></td>
            <td>2026-12-20 09:00 至 2026-12-20 11:00</td><td>120分钟</td>
            <td>未开始</td><td>未参加</td><td></td><td>线上</td><td>操作</td></tr></table>
        """.trimIndent()
        val exams = ChaoxingParser.parseExams(html)
        assertEquals(1, exams.size)
        assertEquals("期末考试", exams[0].name)
        assertEquals(LocalDateTime.of(2026, 12, 20, 11, 0), exams[0].end)
        assertEquals("https://mooc1.chaoxing.com/exam/1", exams[0].url)
    }
}
