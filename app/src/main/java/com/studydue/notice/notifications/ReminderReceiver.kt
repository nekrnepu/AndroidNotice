package com.studydue.notice.notifications

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.studydue.notice.R
import com.studydue.notice.data.TaskKind
import com.studydue.notice.data.TaskStore
import com.studydue.notice.ui.MainActivity

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_REMIND) return
        val store = TaskStore(context)
        if (!store.notificationsEnabled) return
        val id = intent.getStringExtra(ReminderScheduler.EXTRA_TASK_ID) ?: return
        val task = store.get(id)?.takeIf { !it.completed } ?: return
        if (task.sourceKey in store.excludedCourseKeys) return
        val offset = intent.getLongExtra(ReminderScheduler.EXTRA_OFFSET, 0L)
        val kind = when (task.kind) {
            TaskKind.HOMEWORK -> "作业"
            TaskKind.EXAM -> "考试"
            TaskKind.SCHEDULE -> "日程"
            TaskKind.MANUAL -> "待办"
        }
        val title = when (offset) {
            0L -> "${kind}已到截止时间"
            120L -> "${kind}还有 2 小时截止"
            else -> "${kind}还有 24 小时截止"
        }
        val open = Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val pending = PendingIntent.getActivity(
            context,
            task.id.hashCode(),
            open,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val content = buildString {
            append("${task.course} · ${task.title}")
            if (task.details.isNotBlank()) append("\n${task.details}")
        }
        val notification = NotificationCompat.Builder(context, ReminderScheduler.CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(content)
            .setStyle(NotificationCompat.BigTextStyle().bigText(content))
            .setContentIntent(pending)
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setDefaults(NotificationCompat.DEFAULT_SOUND or NotificationCompat.DEFAULT_VIBRATE)
            .setSound(android.media.RingtoneManager.getDefaultUri(android.media.RingtoneManager.TYPE_NOTIFICATION))
            .build()
        runCatching { NotificationManagerCompat.from(context).notify(task.id.hashCode() + offset.toInt(), notification) }
    }

    companion object {
        const val ACTION_REMIND = "com.studydue.notice.action.REMIND"
    }
}
