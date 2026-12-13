package com.studydue.notice.data

enum class TaskLayoutMode {
    COURSE, TIMELINE
}

sealed class TaskListRow {
    abstract val rowId: String

    data class KindHeader(
        val kind: TaskKind,
        val count: Int
    ) : TaskListRow() {
        override val rowId: String = "kind:${kind.name}"
    }

    data class CourseHeader(
        val kind: TaskKind,
        val course: String,
        val count: Int,
        val nextDeadline: Long?
    ) : TaskListRow() {
        override val rowId: String = "course:${kind.name}:$course"
    }

    data class TaskEntry(
        val task: TaskItem,
        val showContext: Boolean
    ) : TaskListRow() {
        override val rowId: String = "task:${task.id}"
    }
}

/** Pure presentation ordering: easy to test and shared by every app list state. */
object TaskOrganizer {
    private val taskOrder = compareBy<TaskItem>(
        { it.deadline == null },
        { it.deadline ?: Long.MAX_VALUE },
        { it.title },
        { it.id }
    )

    fun majorKind(task: TaskItem): TaskKind =
        if (task.sourceKey == "manual" || task.kind == TaskKind.MANUAL) TaskKind.MANUAL else task.kind

    fun organize(
        tasks: List<TaskItem>,
        filter: TaskKind?,
        mode: TaskLayoutMode
    ): List<TaskListRow> {
        val filtered = tasks.filter { filter == null || majorKind(it) == filter }
        if (mode == TaskLayoutMode.TIMELINE) {
            return filtered.sortedWith(taskOrder).map { TaskListRow.TaskEntry(it, showContext = true) }
        }

        val kindOrder = listOf(TaskKind.HOMEWORK, TaskKind.EXAM, TaskKind.MANUAL)
        return kindOrder.flatMap { kind ->
            val kindTasks = filtered.filter { majorKind(it) == kind }
            if (kindTasks.isEmpty()) return@flatMap emptyList()

            val courseGroups = kindTasks.groupBy { it.course.ifBlank { "其他事项" } }
                .map { (course, entries) -> course to entries.sortedWith(taskOrder) }
                .sortedWith(
                    compareBy<Pair<String, List<TaskItem>>>(
                        { (_, entries) -> entries.firstOrNull()?.deadline == null },
                        { (_, entries) -> entries.firstOrNull()?.deadline ?: Long.MAX_VALUE },
                        { (course, _) -> course }
                    )
                )

            buildList {
                add(TaskListRow.KindHeader(kind, kindTasks.size))
                courseGroups.forEach { (course, entries) ->
                    add(
                        TaskListRow.CourseHeader(
                            kind = kind,
                            course = course,
                            count = entries.size,
                            nextDeadline = entries.firstOrNull { it.deadline != null }?.deadline
                        )
                    )
                    entries.forEach { add(TaskListRow.TaskEntry(it, showContext = false)) }
                }
            }
        }
    }
}
