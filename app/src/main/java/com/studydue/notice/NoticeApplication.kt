package com.studydue.notice

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.media.RingtoneManager
import com.studydue.notice.notifications.ReminderScheduler
import com.studydue.notice.update.UpdateNotifier
import com.studydue.notice.work.SyncScheduler
import com.studydue.notice.work.UpdateScheduler

class NoticeApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(
                ReminderScheduler.CHANNEL_ID,
                "作业、考试与日程截止",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "在学习通作业、考试和个人日程截止前进行有声提醒"
                setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION), null)
                enableVibration(true)
            }
        )
        manager.createNotificationChannel(
            NotificationChannel(
                UpdateNotifier.CHANNEL_ID,
                "应用更新",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply { description = "发现新版本和更新下载完成时提醒" }
        )
        ReminderScheduler.rescheduleAll(this)
        SyncScheduler.schedule(this)
        UpdateScheduler.schedule(this)
    }
}
