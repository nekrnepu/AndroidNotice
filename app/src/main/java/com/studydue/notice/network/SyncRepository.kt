package com.studydue.notice.network

import android.content.Context
import com.studydue.notice.data.Course
import com.studydue.notice.data.SessionStore
import com.studydue.notice.data.SyncResult
import com.studydue.notice.data.TaskItem
import com.studydue.notice.data.TaskKind
import com.studydue.notice.data.TaskStore
import com.studydue.notice.data.stableTaskId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.concurrent.atomic.AtomicInteger

class SyncRepository(context: Context) {
    private val appContext = context.applicationContext
    private val client = ChaoxingClient(SessionStore(appContext))
    private val store = TaskStore(appContext)

    fun sync(onProgress: (String) -> Unit = {}): SyncResult = synchronized(lock) {
        runBlocking {
            val allCourses = client.fetchCourses()
            if (allCourses.isEmpty()) throw SyncException("未读取到课程；请确认当前账号有“我学的课”")
            val excluded = store.excludedCourseKeys
            val courses = allCourses.filterNot { it.sourceKey in excluded }
            val skipped = allCourses.size - courses.size
            onProgress(
                "已读取 ${allCourses.size} 门课程" +
                    (if (skipped > 0) "，跳过 $skipped 门" else "") +
                    "，正在获取作业与考试…"
            )
            val today = LocalDate.now(CHINA_ZONE)

            coroutineScope {
                val examDeferred = async(Dispatchers.IO) { loadExams() }
                val coursePermits = Semaphore(MAX_COURSE_WORKERS)
                val completedCourses = AtomicInteger(0)
                val courseResults = courses.map { course ->
                    async(Dispatchers.IO) {
                        coursePermits.withPermit { loadCourse(course, today) }.also {
                            val completed = completedCourses.incrementAndGet()
                            onProgress("已完成 $completed/${courses.size} 门课程，正在整理截止事项…")
                        }
                    }
                }.awaitAll()
                val examResult = examDeferred.await()

                val tasks = mutableListOf<TaskItem>()
                val successfulSources = mutableSetOf<String>()
                val failures = mutableListOf<String>()
                tasks += examResult.tasks
                examResult.failure?.let(failures::add)
                courseResults.forEach { result ->
                    tasks += result.tasks
                    if (result.succeeded) successfulSources += result.course.sourceKey
                    result.failure?.let(failures::add)
                }
                SyncResult(
                    tasks = tasks,
                    successfulSources = successfulSources,
                    examsSucceeded = examResult.succeeded,
                    failures = failures.distinct(),
                    availableCourses = allCourses
                )
            }
        }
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
        if (error is AuthException || error is RateLimitException) throw error
        ExamOutcome(succeeded = false, failure = failureMessage(error, "考试"))
    }

    private fun loadCourse(course: Course, today: LocalDate): CourseOutcome = try {
        val tasks = mutableListOf<TaskItem>()
        var detailWarning = false
        var verificationWarning = false
        client.fetchHomework(course).forEach { entry ->
            if (!ChaoxingParser.isPending(entry.status)) return@forEach
            var deadline: LocalDateTime? = null
            var title = entry.title
            if (entry.url.startsWith("http")) {
                try {
                    val detail = client.fetchWorkDetail(entry.url)
                    title = detail.title?.takeIf { it.isNotBlank() } ?: title
                    deadline = detail.deadlineText?.let { ChaoxingParser.nearestDateTime(it, today) }
                    if (deadline == null) detailWarning = true
                } catch (error: Exception) {
                    if (error is AuthException || error is RateLimitException) throw error
                    if (error is VerificationRequiredException) verificationWarning = true
                    else detailWarning = true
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
            failure = when {
                verificationWarning -> VERIFICATION_WARNING
                detailWarning -> "《${course.name}》部分截止日期未识别"
                else -> null
            }
        )
    } catch (error: Exception) {
        if (error is AuthException || error is RateLimitException) throw error
        CourseOutcome(
            course = course,
            succeeded = false,
            failure = failureMessage(error, "《${course.name}》")
        )
    }

    private fun failureMessage(error: Exception, scope: String): String =
        if (error is VerificationRequiredException) VERIFICATION_WARNING
        else "$scope：${error.readableMessage()}"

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
        private const val MAX_COURSE_WORKERS = 2
        private const val VERIFICATION_WARNING = "部分页面要求人机验证；其他可读取内容已正常同步"
    }
}
