package com.studydue.notice

import com.studydue.notice.data.TaskItem
import com.studydue.notice.data.TaskKind
import com.studydue.notice.data.TaskLayoutMode
import com.studydue.notice.data.TaskListRow
import com.studydue.notice.data.TaskOrganizer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TaskOrganizerTest {
    private val tasks = listOf(
        task("late-b", TaskKind.HOMEWORK, "课程 B", 400),
        task("exam", TaskKind.EXAM, "课程 A", 250),
        task("unknown", TaskKind.HOMEWORK, "课程 A", null),
        task("early-a", TaskKind.HOMEWORK, "课程 A", 100),
        task("late-a", TaskKind.HOMEWORK, "课程 A", 300),
        task("early-b", TaskKind.HOMEWORK, "课程 B", 200)
    )

    @Test
    fun courseModeKeepsMajorKindsAndSortsCoursesAndTasks() {
        val rows = TaskOrganizer.organize(tasks, null, TaskLayoutMode.COURSE)
        val headers = rows.filterIsInstance<TaskListRow.KindHeader>()
        assertEquals(listOf(TaskKind.HOMEWORK, TaskKind.EXAM), headers.map { it.kind })

        val courseHeaders = rows.filterIsInstance<TaskListRow.CourseHeader>()
        assertEquals(listOf("课程 A", "课程 B", "课程 A"), courseHeaders.map { it.course })
        assertEquals(listOf(TaskKind.HOMEWORK, TaskKind.HOMEWORK, TaskKind.EXAM), courseHeaders.map { it.kind })

        val homeworkA = rows.dropWhile { it !is TaskListRow.CourseHeader }
            .drop(1)
            .takeWhile { it !is TaskListRow.CourseHeader }
            .filterIsInstance<TaskListRow.TaskEntry>()
        assertEquals(listOf("early-a", "late-a", "unknown"), homeworkA.map { it.task.id })
        assertTrue(homeworkA.none { it.showContext })
    }

    @Test
    fun timelineModeIsFlatAndChronological() {
        val rows = TaskOrganizer.organize(tasks, null, TaskLayoutMode.TIMELINE)
        assertTrue(rows.all { it is TaskListRow.TaskEntry })
        val entries = rows.filterIsInstance<TaskListRow.TaskEntry>()
        assertEquals(
            listOf("early-a", "early-b", "exam", "late-a", "late-b", "unknown"),
            entries.map { it.task.id }
        )
        assertTrue(entries.all { it.showContext })
    }

    @Test
    fun filterWorksInBothModes() {
        val courseRows = TaskOrganizer.organize(tasks, TaskKind.EXAM, TaskLayoutMode.COURSE)
        assertEquals(1, courseRows.filterIsInstance<TaskListRow.KindHeader>().size)
        assertEquals(1, courseRows.filterIsInstance<TaskListRow.TaskEntry>().size)

        val timelineRows = TaskOrganizer.organize(tasks, TaskKind.HOMEWORK, TaskLayoutMode.TIMELINE)
        assertEquals(5, timelineRows.size)
        assertFalse(timelineRows.any { it is TaskListRow.TaskEntry && it.task.kind == TaskKind.EXAM })
    }

    @Test
    fun manualTasksRemainVisibleAsTheirOwnMajorKind() {
        val manual = task("manual", TaskKind.MANUAL, "个人", 50)
        val rows = TaskOrganizer.organize(tasks + manual, null, TaskLayoutMode.COURSE)
        assertEquals(TaskKind.MANUAL, rows.filterIsInstance<TaskListRow.KindHeader>().last().kind)
    }

    @Test
    fun scheduleKeepsItsOwnLabelInsidePersonalTasks() {
        val schedule = task("schedule", TaskKind.SCHEDULE, "个人日程", 150)
            .copy(sourceKey = "manual", details = "图书馆三层")
        val rows = TaskOrganizer.organize(tasks + schedule, null, TaskLayoutMode.COURSE)
        val personalHeader = rows.filterIsInstance<TaskListRow.KindHeader>().last()
        assertEquals(TaskKind.MANUAL, personalHeader.kind)
        val entry = rows.filterIsInstance<TaskListRow.TaskEntry>().single { it.task.id == "schedule" }
        assertEquals(TaskKind.SCHEDULE, entry.task.kind)
        assertEquals("图书馆三层", entry.task.details)
        assertEquals(TaskKind.MANUAL, TaskOrganizer.majorKind(entry.task))
    }

    @Test
    fun personalFilterIncludesPreviouslyAddedHomeworkAndExams() {
        val manualHomework = task("custom-homework", TaskKind.HOMEWORK, "个人", 150)
            .copy(sourceKey = "manual")
        val manualExam = task("custom-exam", TaskKind.EXAM, "个人", 350)
            .copy(sourceKey = "manual")
        val personalTasks = listOf(manualHomework, manualExam)

        val courseRows = TaskOrganizer.organize(tasks + personalTasks, TaskKind.MANUAL, TaskLayoutMode.COURSE)
        assertEquals(
            personalTasks.map { it.id },
            courseRows.filterIsInstance<TaskListRow.TaskEntry>().map { it.task.id }
        )
        val timelineRows = TaskOrganizer.organize(tasks + personalTasks, TaskKind.MANUAL, TaskLayoutMode.TIMELINE)
        assertEquals(
            personalTasks.map { it.id },
            timelineRows.filterIsInstance<TaskListRow.TaskEntry>().map { it.task.id }
        )
        assertEquals(emptyList<TaskListRow>(), TaskOrganizer.organize(personalTasks, TaskKind.HOMEWORK, TaskLayoutMode.COURSE))
    }

    private fun task(id: String, kind: TaskKind, course: String, deadline: Long?) = TaskItem(
        id = id,
        kind = kind,
        course = course,
        title = id,
        status = "待完成",
        deadline = deadline
    )
}
