package com.studydue.notice.widget

import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import android.widget.RemoteViewsService
import androidx.core.content.ContextCompat
import com.studydue.notice.R
import com.studydue.notice.data.TaskItem
import com.studydue.notice.data.TaskKind
import com.studydue.notice.data.TaskStore
import com.studydue.notice.util.DeadlineText

class DeadlineWidgetService : RemoteViewsService() {
    override fun onGetViewFactory(intent: Intent): RemoteViewsFactory = Factory(applicationContext)
}

private class Factory(private val context: Context) : RemoteViewsService.RemoteViewsFactory {
    private var tasks: List<TaskItem> = emptyList()

    override fun onCreate() = Unit
    override fun onDestroy() = Unit
    override fun onDataSetChanged() {
        tasks = TaskStore(context).active().take(50)
    }

    override fun getCount(): Int = tasks.size
    override fun getLoadingView(): RemoteViews? = null
    override fun getViewTypeCount(): Int = 1
    override fun hasStableIds(): Boolean = true
    override fun getItemId(position: Int): Long = tasks[position].id.hashCode().toLong()

    override fun getViewAt(position: Int): RemoteViews {
        val task = tasks[position]
        val now = System.currentTimeMillis()
        return RemoteViews(context.packageName, R.layout.widget_item_task).apply {
            setTextViewText(
                R.id.widget_item_kind,
                when (task.kind) {
                    TaskKind.EXAM -> "考试"
                    TaskKind.HOMEWORK -> "作业"
                    TaskKind.MANUAL -> "待办"
                    TaskKind.SCHEDULE -> "日程"
                }
            )
            setTextViewText(R.id.widget_item_course, task.course.ifBlank { "其他事项" })
            setTextViewText(R.id.widget_item_title, task.title)
            setTextViewText(R.id.widget_item_deadline, DeadlineText.compact(task.deadline, now))
            setInt(
                R.id.widget_item_kind,
                "setBackgroundResource",
                if (task.kind == TaskKind.EXAM) R.drawable.bg_badge_exam else R.drawable.bg_badge_homework
            )
            val dueColor = when {
                task.deadline != null && task.deadline < now -> R.color.danger
                DeadlineText.isUrgent(task.deadline, now) -> R.color.danger
                else -> R.color.text_secondary
            }
            setTextColor(R.id.widget_item_deadline, ContextCompat.getColor(context, dueColor))
            /* Reminder-only: a widget row opens the app's overview, never an answer page. */
            setOnClickFillInIntent(R.id.widget_item_root, Intent())
        }
    }
}
