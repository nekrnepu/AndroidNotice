package com.studydue.notice.network

import android.content.Context
import com.studydue.notice.data.Course
import com.studydue.notice.data.SessionStore
import com.studydue.notice.data.SyncResult
import com.studydue.notice.data.TaskItem
import com.studydue.notice.data.TaskKind
import com.studydue.notice.data.TaskStore
import com.studydue.notice.data.stableTaskId
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.concurrent.ConcurrentHashMap

class SyncRepository(context: Context) {
    private val appContext = context.applicationContext
    private val circuitBreaker = SyncCircuitBreaker()
    private val client = ChaoxingClient(SessionStore(appContext), circuitBreaker)
    private val store = TaskStore(appContext)

    fun sync(onProgress: (String) -> Unit = {}): SyncResult = synchronized(lock) {
        val allCourses = client.fetchCourses()
        if (allCourses.isEmpty()) throw SyncException("未读取到课程；请确认当前账号有“我学的课”")
        val excluded = store.excludedCourseKeys
        val courses = allCourses.filterNot { it.sourceKey in excluded }
        val skipped = allCourses.size - courses.size
        onProgress(
            "已读取 ${allCourses.size} 门课程" +
                (if (skipped > 0) "，跳过 $skipped 门" else "") +
                "，正在安全获取作业与考试…"
        )
        val today = LocalDate.now(CHINA_ZONE)
        val detailCache = ConcurrentHashMap<String, ParsedWorkDetail>()
        val tasks = mutableListOf<TaskItem>()
        val successfulSources = mutableSetOf<String>()
        val failures = mutableListOf<String>()

        val examResult = loadExams()
        tasks += examResult.tasks
        examResult.failure?.let(failures::add)

        // Keep the conservative request-start interval, but overlap at most two responses.
        val outcomes = mapOrderedParallel(courses, parallelism = COURSE_PARALLELISM) { course ->
            if (circuitBreaker.isStopped) {
                CourseOutcome(course = course, succeeded = false)
            } else {
                loadCourse(course, today, detailCache)
            }
        }
        outcomes.forEachIndexed { index, result ->
            tasks += result.tasks
            if (result.succeeded) successfulSources += result.course.sourceKey
            result.failure?.let(failures::add)
            onProgress("已完成 ${index + 1}/${courses.size} 门课程，正在整理截止事项…")
        }

        if (circuitBreaker.isStopped) {
            failures += if (circuitBreaker.isVerificationRequired) {
                VERIFICATION_WARNING
            } else {
                RATE_LIMIT_WARNING
            }
            onProgress("学习通要求暂停访问，已保留成功读取的内容")
        }

        SyncResult(
            tasks = tasks,
            successfulSources = successfulSources,
            examsSucceeded = examResult.succeeded,
            failures = failures.distinct(),
            availableCourses = allCourses
        )
    }

    private fun loadExams(): ExamOutcome = try {
        val tasks = client.fetchExams().mapNotNull { exam ->
            if (!ChaoxingParser.isPending(exam.answerStatus)) return@mapNotNull null
            TaskItem(
                id = stableTaskId("EXAM", exam.name, exam.start.toString(), exam.end.toString()),
                kind = TaskKind.EXAM,
                course = "学习通考试",
                title = exam.name,
                status = exam.answerStatus.ifEmpty { exam.status }.ifEmpty { "待完成" },
                deadline = exam.end.toEpochMillis(),
                startTime = exam.start.toEpochMillis(),
                url = exam.url.ifEmpty { ChaoxingClient.URL_BASE },
                sourceKey = TaskStore.EXAM_SOURCE
            )
        }
        ExamOutcome(tasks = tasks, succeeded = true)
    } catch (error: Exception) {
        if (error is AuthException) throw error
        circuitBreaker.tripIfNeeded(error)
        ExamOutcome(
            succeeded = false,
            failure = if (circuitBreaker.isStopped) null else failureMessage(error, "考试")
        )
    }

    private fun loadCourse(
        course: Course,
        today: LocalDate,
        detailCache: MutableMap<String, ParsedWorkDetail>
    ): CourseOutcome = try {
        val tasks = mutableListOf<TaskItem>()
        var detailWarning = false
        client.fetchHomework(course).forEach { entry ->
            if (!ChaoxingParser.isPending(entry.status)) return@forEach
            var deadline: LocalDateTime? = null
            var title = entry.title
            if (entry.url.startsWith("http")) {
                try {
                    val detail = detailCache[entry.url] ?: client.fetchWorkDetail(entry.url).also {
                        detailCache[entry.url] = it
                    }
                    title = detail.title?.takeIf { it.isNotBlank() } ?: title
                    deadline = detail.deadlineText?.let { ChaoxingParser.nearestDateTime(it, today) }
                    if (deadline == null) detailWarning = true
                } catch (error: Exception) {
                    if (error is AuthException || error is VerificationRequiredException ||
                        error is RateLimitException
                    ) throw error
                    detailWarning = true
                }
            }
            tasks += TaskItem(
                id = stableTaskId("HOMEWORK", course.sourceKey, entry.url, entry.title),
                kind = TaskKind.HOMEWORK,
                course = course.name,
                title = title,
                status = entry.status.ifEmpty { "待完成" },
                deadline = deadline?.toEpochMillis(),
                url = entry.url.ifEmpty { ChaoxingClient.URL_BASE },
                sourceKey = course.sourceKey
            )
        }
        CourseOutcome(
            course = course,
            tasks = tasks,
            succeeded = true,
            failure = if (detailWarning) "《${course.name}》部分截止日期未识别" else null
        )
    } catch (error: Exception) {
        if (error is AuthException) throw error
        circuitBreaker.tripIfNeeded(error)
        CourseOutcome(
            course = course,
            succeeded = false,
            failure = if (circuitBreaker.isStopped) null else failureMessage(error, "《${course.name}》")
        )
    }

    private fun SyncCircuitBreaker.tripIfNeeded(error: Exception) {
        if (error is SyncException) trip(error)
    }

    private fun failureMessage(error: Exception, scope: String): String =
        "$scope：${error.readableMessage()}"

    private fun LocalDateTime.toEpochMillis(): Long = atZone(CHINA_ZONE).toInstant().toEpochMilli()

    private fun Exception.readableMessage(): String = message?.replace(Regex("\\s+"), " ")
        ?.take(90) ?: javaClass.simpleName

    private data class ExamOutcome(
        val tasks: List<TaskItem> = emptyList(),
        val succeeded: Boolean,
        val failure: String? = null
    )

    private data class CourseOutcome(
        val course: Course,
        val tasks: List<TaskItem> = emptyList(),
        val succeeded: Boolean,
        val failure: String? = null
    )

    companion object {
        private val lock = Any()
        private val CHINA_ZONE: ZoneId = ZoneId.of("Asia/Shanghai")
        private const val COURSE_PARALLELISM = 2
        private const val VERIFICATION_WARNING =
            "学习通要求人机验证，已停止本次同步；成功读取的内容及未更新课程的原有待办均已保留。" +
                "请在学习通官方页面完成验证后再同步。"
        private const val RATE_LIMIT_WARNING =
            "学习通暂时限制了访问，已停止本次同步；成功读取的内容及未更新课程的原有待办均已保留。" +
                "请稍后再同步，避免连续重试。"
    }
}
