package com.studydue.notice.network

import com.studydue.notice.data.Course
import com.studydue.notice.data.SessionStore
import com.studydue.notice.data.WorkEntry
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.Semaphore
import java.util.concurrent.TimeUnit
import kotlin.math.max

open class SyncException(message: String) : IOException(message)
class AuthException(message: String = "登录态已失效，请重新登录学习通") : SyncException(message)
class RateLimitException(
    message: String = "学习通暂时限制了访问，请稍后重试"
) : SyncException(message)
class VerificationRequiredException : SyncException(
    "学习通要求人机验证，请在官方页面完成验证后再同步"
)

class ChaoxingClient(
    private val sessionStore: SessionStore,
    private val circuitBreaker: SyncCircuitBreaker = SyncCircuitBreaker()
) {
    private val requestPermits = Semaphore(MAX_PARALLEL_REQUESTS)
    private val paceLock = Any()
    private var nextRequestAt = 0L

    private val http = sharedHttp.newBuilder()
        .cookieJar(object : CookieJar {
            override fun loadForRequest(url: HttpUrl): List<Cookie> = sessionStore.cookiesFor(url.host)
            override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
                sessionStore.saveNetworkCookies(url.host, cookies)
            }
        })
        .build()

    fun fetchCourses(): List<Course> {
        val base = get(URL_BASE)
        val fid = ChaoxingParser.parseFid(base)
            ?: throw SyncException("无法识别学习通账号信息，请重新登录后再试")
        return ChaoxingParser.parseCourses(
            get(
                URL_COURSELIST,
                mapOf(
                    "courseType" to "1",
                    "courseFid" to fid,
                    "courseTeacherid" to "0",
                    "courseOrderBy" to "0"
                )
            )
        )
    }

    fun fetchHomework(course: Course): List<WorkEntry> {
        val page = get(
            URL_STUMIDDLE,
            mapOf(
                "courseid" to course.id,
                "clazzid" to course.classId,
                "cpi" to course.cpi,
                "ismooc2" to "1",
                "v" to "2"
            )
        )
        val hidden = ChaoxingParser.hiddenValues(page, setOf("workEnc", "openc", "enc"))
        val workEnc = hidden["workEnc"].orEmpty()
        if (workEnc.isEmpty()) throw SyncException("课程未开放作业页或页面格式已变化")
        val html = get(
            URL_WORKLIST,
            mapOf(
                "courseId" to course.id,
                "classId" to course.classId,
                "cpi" to course.cpi,
                "ut" to "s",
                "openc" to hidden["openc"].orEmpty(),
                "enc" to workEnc,
                "t" to System.currentTimeMillis().toString(),
                "stuenc" to hidden["enc"].orEmpty(),
                "isdisplaytable" to "2"
            )
        )
        if (html.contains("没有此页面访问权限")) throw SyncException("作业页签名校验失败")
        return ChaoxingParser.parseWorkList(html)
    }

    fun fetchWorkDetail(url: String): ParsedWorkDetail = ChaoxingParser.parseHomeworkDetail(get(url))

    fun fetchExams(): List<ParsedExam> = ChaoxingParser.parseExams(get(URL_EXAMLIST))

    private fun get(url: String, params: Map<String, String> = emptyMap()): String {
        circuitBreaker.checkNotStopped()
        requestPermits.acquire()
        return try {
            circuitBreaker.checkNotStopped()
            paceRequest()
            // A waiting request must not start after another response tripped the guard.
            circuitBreaker.checkNotStopped()
            val httpUrl = url.toHttpUrl().newBuilder().apply {
                params.forEach { (key, value) -> addQueryParameter(key, value) }
            }.build()
            val request = Request.Builder().url(httpUrl)
                .header("User-Agent", USER_AGENT)
                .header("Accept", "text/html,application/xhtml+xml")
                .header("Accept-Language", "zh-CN,zh;q=0.9")
                .build()
            http.newCall(request).execute().use { response ->
                if (response.code == 429) throw RateLimitException()
                if (!response.isSuccessful) throw SyncException("学习通返回 HTTP ${response.code}")
                val body = response.body?.string().orEmpty()
                val finalUrl = response.request.url.toString()
                if (ChaoxingParser.isLoginPage(finalUrl, body)) throw AuthException()
                if (ChaoxingParser.isVerificationPage(finalUrl, body)) {
                    throw VerificationRequiredException()
                }
                body
            }
        } catch (error: SyncException) {
            circuitBreaker.trip(error)
            throw error
        } finally {
            requestPermits.release()
        }
    }

    private fun paceRequest() {
        val delay = synchronized(paceLock) {
            val now = System.currentTimeMillis()
            val scheduled = max(now, nextRequestAt)
            nextRequestAt = scheduled + REQUEST_GAP_MS
            scheduled - now
        }
        if (delay > 0) Thread.sleep(delay)
    }

    companion object {
        const val URL_BASE = "https://i.chaoxing.com/base"
        private const val URL_COURSELIST = "https://mooc2-ans.chaoxing.com/mooc2-ans/visit/courselistdata"
        private const val URL_STUMIDDLE = "https://mooc1.chaoxing.com/visit/stucoursemiddle"
        private const val URL_WORKLIST = "https://mooc1.chaoxing.com/mooc2/work/list"
        private const val URL_EXAMLIST = "https://mooc1-api.chaoxing.com/exam-ans/exam/test/examcode/examlist"
        private const val USER_AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) " +
            "AppleWebKit/537.36 (KHTML, like Gecko) Chrome/118.0.0.0 Safari/537.36"
        private const val MAX_PARALLEL_REQUESTS = 1
        /* Conservative engineering choice, not an official Chaoxing rate limit. */
        private const val REQUEST_GAP_MS = 900L

        /* newBuilder() keeps this connection pool while using the current encrypted session. */
        private val sharedHttp = OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }
}
