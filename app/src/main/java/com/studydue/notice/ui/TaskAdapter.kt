package com.studydue.notice.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.studydue.notice.R
import com.studydue.notice.data.TaskItem
import com.studydue.notice.data.TaskKind
import com.studydue.notice.data.TaskListRow
import com.studydue.notice.databinding.ItemCourseHeaderBinding
import com.studydue.notice.databinding.ItemKindHeaderBinding
import com.studydue.notice.databinding.ItemTaskBinding
import com.studydue.notice.util.DeadlineText

class TaskAdapter(
    private val onOpen: (TaskItem) -> Unit,
    private val onComplete: (TaskItem) -> Unit
) : ListAdapter<TaskListRow, RecyclerView.ViewHolder>(Diff) {

    override fun getItemViewType(position: Int): Int = when (getItem(position)) {
        is TaskListRow.KindHeader -> TYPE_KIND
        is TaskListRow.CourseHeader -> TYPE_COURSE
        is TaskListRow.TaskEntry -> TYPE_TASK
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return when (viewType) {
            TYPE_KIND -> KindHolder(ItemKindHeaderBinding.inflate(inflater, parent, false))
            TYPE_COURSE -> CourseHolder(ItemCourseHeaderBinding.inflate(inflater, parent, false))
            else -> TaskHolder(ItemTaskBinding.inflate(inflater, parent, false))
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        when (val row = getItem(position)) {
            is TaskListRow.KindHeader -> (holder as KindHolder).bind(row)
            is TaskListRow.CourseHeader -> (holder as CourseHolder).bind(row)
            is TaskListRow.TaskEntry -> (holder as TaskHolder).bind(row)
        }
    }

    inner class KindHolder(
        private val kindBinding: ItemKindHeaderBinding
    ) : RecyclerView.ViewHolder(kindBinding.root) {
        fun bind(row: TaskListRow.KindHeader) {
            kindBinding.kindTitle.text = when (row.kind) {
                TaskKind.HOMEWORK -> "作业"
                TaskKind.EXAM -> "考试"
                TaskKind.MANUAL, TaskKind.SCHEDULE -> "个人待办"
            }
            kindBinding.kindCount.text = "${row.count} 项"
            kindBinding.kindAccent.setBackgroundResource(
                if (row.kind == TaskKind.EXAM) R.drawable.bg_badge_exam else R.drawable.bg_badge_homework
            )
        }
    }

    inner class CourseHolder(
        private val courseBinding: ItemCourseHeaderBinding
    ) : RecyclerView.ViewHolder(courseBinding.root) {
        fun bind(row: TaskListRow.CourseHeader) {
            courseBinding.courseTitle.text = row.course
            val nearest = row.nextDeadline?.let {
                DeadlineText.format(it, System.currentTimeMillis()).removeSuffix(" 截止")
            } ?: "截止日期待确认"
            courseBinding.courseMeta.text = "${row.count} 项 · 最近 $nearest"
        }
    }

    inner class TaskHolder(
        private val taskBinding: ItemTaskBinding
    ) : RecyclerView.ViewHolder(taskBinding.root) {
        fun bind(row: TaskListRow.TaskEntry) {
            val task = row.task
            val context = taskBinding.root.context
            val now = System.currentTimeMillis()
            taskBinding.taskKind.visibility = if (row.showContext) View.VISIBLE else View.GONE
            taskBinding.taskCourse.visibility = if (row.showContext) View.VISIBLE else View.GONE
            taskBinding.taskKind.text = when (task.kind) {
                TaskKind.EXAM -> "考试"
                TaskKind.HOMEWORK -> "作业"
                TaskKind.MANUAL -> "待办"
                TaskKind.SCHEDULE -> "日程"
            }
            taskBinding.taskKind.setBackgroundResource(
                if (task.kind == TaskKind.EXAM) R.drawable.bg_badge_exam else R.drawable.bg_badge_homework
            )
            taskBinding.taskCourse.text = task.course
            taskBinding.taskTitle.text = task.title
            taskBinding.taskStatus.text = task.status.ifEmpty { "待完成" }
            taskBinding.taskDeadline.text = DeadlineText.format(task.deadline, now)
            taskBinding.taskDeadline.setTextColor(
                ContextCompat.getColor(
                    context,
                    if (task.deadline != null && (task.deadline < now || DeadlineText.isUrgent(task.deadline, now))) {
                        R.color.danger
                    } else {
                        R.color.text_secondary
                    }
                )
            )
            taskBinding.taskComplete.contentDescription = "完成${task.title}"
            taskBinding.taskComplete.setOnClickListener { onComplete(task) }
            taskBinding.root.setOnClickListener { onOpen(task) }
        }
    }

    private object Diff : DiffUtil.ItemCallback<TaskListRow>() {
        override fun areItemsTheSame(oldItem: TaskListRow, newItem: TaskListRow): Boolean =
            oldItem.rowId == newItem.rowId

        override fun areContentsTheSame(oldItem: TaskListRow, newItem: TaskListRow): Boolean =
            oldItem == newItem
    }

    companion object {
        private const val TYPE_KIND = 0
        private const val TYPE_COURSE = 1
        private const val TYPE_TASK = 2
    }
}
