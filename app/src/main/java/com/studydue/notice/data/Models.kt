package com.studydue.notice.data

import java.security.MessageDigest

enum class TaskKind {
    HOMEWORK, EXAM, MANUAL, SCHEDULE
}

data class Course(
    val id: String,
    val classId: String,
    val cpi: String,
    val name: String,
    val teacher: String = ""
) {
    val sourceKey: String get() = "course:$id:$classId"
}

data class TaskItem(
    val id: String,
    val kind: TaskKind,
    val course: String,
    val title: String,
    val status: String,
    val deadline: Long?,
    val startTime: Long? = null,
    val url: String = "",
    val sourceKey: String = "",
    val completed: Boolean = false,
    val details: String = ""
)

data class WorkEntry(
    val title: String,
    val status: String,
    val url: String
)

data class SyncResult(
    val tasks: List<TaskItem>,
    val successfulSources: Set<String>,
    val examsSucceeded: Boolean,
    val failures: List<String>,
    val availableCourses: List<Course> = emptyList()
)

fun stableTaskId(vararg parts: String): String {
    val digest = MessageDigest.getInstance("SHA-256")
        .digest(parts.joinToString("\u0000").toByteArray(Charsets.UTF_8))
    return digest.take(16).joinToString("") { "%02x".format(it) }
}
