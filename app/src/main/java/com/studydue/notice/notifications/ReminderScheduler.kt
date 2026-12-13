package com.studydue.notice.notifications

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import com.studydue.notice.data.TaskItem
import com.studydue.notice.data.TaskStore

object ReminderScheduler {
    // A fresh channel restores audible defaults if the legacy channel was muted in system settings.
    const val CHANNEL_ID = "deadline_reminders_sound_v2"
    const val EXTRA_TASK_ID = "task_id"
    const val EXTRA_OFFSET = "offset_minutes"
    private val offsets = longArrayOf(24 * 60, 2 * 60, 0)

    fun rescheduleAll(context: Context) {
        val store = TaskStore(context)
        val excluded = store.excludedCourseKeys
        store.all().forEach { task ->
            cancel(context, task)
            if (!task.completed && task.sourceKey !in excluded) schedule(context, task)
        }
    }

    fun canScheduleExact(context: Context): Boolean =
        Build.VERSION.SDK_INT < 31 || context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()

    fun schedule(context: Context, task: TaskItem) {
        if (!TaskStore(context).notificationsEnabled) return
        val deadline = task.deadline ?: return
        val alarms = context.getSystemService(AlarmManager::class.java)
        val now = System.currentTimeMillis()
        offsets.forEach { offset ->
            val trigger = deadline - offset * 60_000
            if (trigger <= now + 5_000) return@forEach
            val pending = pendingIntent(context, task, offset, PendingIntent.FLAG_UPDATE_CURRENT)
                ?: return@forEach
            if (canScheduleExact(context)) {
                try {
                    alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trigger, pending)
                } catch (_: SecurityException) {
                    alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trigger, pending)
                }
            } else {
                alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trigger, pending)
            }
        }
    }

    fun cancel(context: Context, task: TaskItem) {
        val alarms = context.getSystemService(AlarmManager::class.java)
        offsets.forEach { offset ->
            val pending = pendingIntent(context, task, offset, PendingIntent.FLAG_NO_CREATE)
            if (pending != null) alarms.cancel(pending)
        }
    }

    private fun pendingIntent(context: Context, task: TaskItem, offset: Long, flag: Int): PendingIntent? {
        val intent = Intent(context, ReminderReceiver::class.java)
            .setAction(ReminderReceiver.ACTION_REMIND)
            .setData(Uri.parse("studydue://reminder/${task.id}/$offset"))
            .putExtra(EXTRA_TASK_ID, task.id)
            .putExtra(EXTRA_OFFSET, offset)
        return PendingIntent.getBroadcast(
            context,
            (task.id.hashCode() * 31 + offset.toInt()),
            intent,
            flag or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
