package com.studydue.notice.data

import android.content.Context
import android.content.SharedPreferences
import com.studydue.notice.notifications.ReminderScheduler
import com.studydue.notice.widget.DeadlineWidgetProvider
import org.json.JSONArray
import org.json.JSONObject

class TaskStore(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences("tasks", Context.MODE_PRIVATE)

    @Synchronized
    fun all(): List<TaskItem> = readArray().mapNotNull { itemFromJson(it) }

    fun active(now: Long = System.currentTimeMillis()): List<TaskItem> {
        val excluded = excludedCourseKeys
        return all()
            .filter {
                it.sourceKey !in excluded && !it.completed &&
                    (it.deadline == null || it.deadline > now - THIRTY_DAYS)
            }
            .sortedWith(
                compareBy<TaskItem> { it.deadline == null }
                    .thenBy { it.deadline ?: Long.MAX_VALUE }
                    .thenBy { it.course }
            )
    }

    fun get(id: String): TaskItem? = all().firstOrNull { it.id == id }

    @Synchronized
    fun setCompleted(id: String, completed: Boolean) {
        save(all().map { if (it.id == id) it.copy(completed = completed) else it })
    }

    @Synchronized
    fun upsertManual(task: TaskItem) {
        save(all().filterNot { it.id == task.id } + task)
    }

    @Synchronized
    fun remove(id: String) {
        save(all().filterNot { it.id == id })
    }

    @Synchronized
    fun applySync(result: SyncResult) {
        if (result.availableCourses.isNotEmpty()) saveCourseCatalog(result.availableCourses)
        val replacedSources = buildSet {
            addAll(result.successfulSources)
            if (result.examsSucceeded) add(EXAM_SOURCE)
        }
        val previous = all()
        val oldById = previous.associateBy { it.id }
        val retained = previous.filter { it.sourceKey !in replacedSources }
        val updated = result.tasks.map { task ->
            oldById[task.id]?.let { task.copy(completed = it.completed) } ?: task
        }
        save((retained + updated).distinctBy { it.id })
    }

    fun recordSync(success: Boolean, message: String) {
        prefs.edit()
            .putLong(KEY_LAST_SYNC, if (success) System.currentTimeMillis() else lastSync)
            .putString(KEY_LAST_MESSAGE, message)
            .apply()
        DeadlineWidgetProvider.updateAll(appContext)
    }

    val lastSync: Long get() = prefs.getLong(KEY_LAST_SYNC, 0L)
    val lastMessage: String get() = prefs.getString(KEY_LAST_MESSAGE, "尚未同步").orEmpty()
    var notificationsEnabled: Boolean
        get() = prefs.getBoolean(KEY_NOTIFICATIONS, true)
        set(value) = prefs.edit().putBoolean(KEY_NOTIFICATIONS, value).apply()
    var syncHours: Int
        get() = prefs.getInt(KEY_SYNC_HOURS, 6)
        set(value) = prefs.edit().putInt(KEY_SYNC_HOURS, value.coerceIn(3, 12)).apply()
    var layoutMode: TaskLayoutMode
        get() = runCatching {
            TaskLayoutMode.valueOf(prefs.getString(KEY_LAYOUT_MODE, TaskLayoutMode.COURSE.name).orEmpty())
        }.getOrDefault(TaskLayoutMode.COURSE)
        set(value) = prefs.edit().putString(KEY_LAYOUT_MODE, value.name).apply()

    val excludedCourseKeys: Set<String>
        get() = prefs.getStringSet(KEY_EXCLUDED_COURSES, emptySet())?.toSet().orEmpty()

    fun courseCatalog(): List<Course> {
        val raw = prefs.getString(KEY_COURSE_CATALOG, "[]") ?: "[]"
        val array = runCatching { JSONArray(raw) }.getOrElse { JSONArray() }
        return buildList {
            for (index in 0 until array.length()) {
                val json = array.optJSONObject(index) ?: continue
                runCatching {
                    Course(
                        id = json.getString("id"),
                        classId = json.getString("classId"),
                        cpi = json.optString("cpi"),
                        name = json.getString("name"),
                        teacher = json.optString("teacher")
                    )
                }.getOrNull()?.let(::add)
            }
        }.distinctBy { it.sourceKey }.sortedBy { it.name }
    }

    @Synchronized
    fun setCourseExcluded(sourceKey: String, excluded: Boolean) {
        require(sourceKey.startsWith("course:")) { "Invalid course source" }
        val updated = excludedCourseKeys.toMutableSet().apply {
            if (excluded) add(sourceKey) else remove(sourceKey)
        }
        prefs.edit().putStringSet(KEY_EXCLUDED_COURSES, updated.toSet()).apply()
        onExclusionsChanged()
    }

    @Synchronized
    fun restoreAllCourses() {
        if (excludedCourseKeys.isEmpty()) return
        prefs.edit().remove(KEY_EXCLUDED_COURSES).apply()
        onExclusionsChanged()
    }

    private fun onExclusionsChanged() {
        ReminderScheduler.rescheduleAll(appContext)
        DeadlineWidgetProvider.updateAll(appContext)
    }

    private fun saveCourseCatalog(courses: List<Course>) {
        val array = JSONArray()
        courses.distinctBy { it.sourceKey }.forEach { course ->
            array.put(
                JSONObject().apply {
                    put("id", course.id)
                    put("classId", course.classId)
                    put("cpi", course.cpi)
                    put("name", course.name)
                    put("teacher", course.teacher)
                }
            )
        }
        prefs.edit().putString(KEY_COURSE_CATALOG, array.toString()).apply()
    }

    fun registerListener(listener: SharedPreferences.OnSharedPreferenceChangeListener) {
        prefs.registerOnSharedPreferenceChangeListener(listener)
    }

    fun unregisterListener(listener: SharedPreferences.OnSharedPreferenceChangeListener) {
        prefs.unregisterOnSharedPreferenceChangeListener(listener)
    }

    private fun save(tasks: List<TaskItem>) {
        val array = JSONArray()
        tasks.forEach { array.put(itemToJson(it)) }
        prefs.edit().putString(KEY_TASKS, array.toString()).apply()
        ReminderScheduler.rescheduleAll(appContext)
        DeadlineWidgetProvider.updateAll(appContext)
    }

    private fun readArray(): List<JSONObject> {
        val raw = prefs.getString(KEY_TASKS, "[]") ?: "[]"
        val array = runCatching { JSONArray(raw) }.getOrElse { JSONArray() }
        return buildList {
            for (index in 0 until array.length()) array.optJSONObject(index)?.let(::add)
        }
    }

    private fun itemToJson(item: TaskItem) = JSONObject().apply {
        put("id", item.id)
        put("kind", item.kind.name)
        put("course", item.course)
        put("title", item.title)
        put("status", item.status)
        put("deadline", item.deadline ?: JSONObject.NULL)
        put("startTime", item.startTime ?: JSONObject.NULL)
        put("url", item.url)
        put("sourceKey", item.sourceKey)
        put("completed", item.completed)
        put("details", item.details)
    }

    private fun itemFromJson(json: JSONObject): TaskItem? = runCatching {
        TaskItem(
            id = json.getString("id"),
            kind = TaskKind.valueOf(json.getString("kind")),
            course = json.optString("course"),
            title = json.getString("title"),
            status = json.optString("status"),
            deadline = if (json.isNull("deadline")) null else json.getLong("deadline"),
            startTime = if (json.isNull("startTime")) null else json.getLong("startTime"),
            url = json.optString("url"),
            sourceKey = json.optString("sourceKey"),
            completed = json.optBoolean("completed"),
            details = json.optString("details")
        )
    }.getOrNull()

    companion object {
        const val EXAM_SOURCE = "all-exams"
        private const val KEY_TASKS = "task_json"
        private const val KEY_LAST_SYNC = "last_sync"
        private const val KEY_LAST_MESSAGE = "last_message"
        private const val KEY_NOTIFICATIONS = "notifications"
        private const val KEY_SYNC_HOURS = "sync_hours"
        private const val KEY_LAYOUT_MODE = "layout_mode"
        private const val KEY_COURSE_CATALOG = "course_catalog_json"
        private const val KEY_EXCLUDED_COURSES = "excluded_course_keys"
        private const val THIRTY_DAYS = 30L * 24 * 60 * 60 * 1000
    }
}
