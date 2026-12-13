package com.studydue.notice.update

import android.Manifest
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.studydue.notice.R
import com.studydue.notice.ui.UpdateActivity

object UpdateNotifier {
    const val CHANNEL_ID = "app_updates"
    private const val UPDATE_NOTIFICATION_ID = 3101
    private const val DOWNLOAD_NOTIFICATION_ID = 3102

    fun canNotify(context: Context): Boolean {
        val manager = context.getSystemService(NotificationManager::class.java)
        return manager.areNotificationsEnabled() &&
            (Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(
                context, Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED)
    }

    fun notifyAvailable(context: Context, update: AppUpdate): Boolean {
        if (!canNotify(context)) return false
        val intent = Intent(context, UpdateActivity::class.java)
        val pending = PendingIntent.getActivity(
            context, UPDATE_NOTIFICATION_ID, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("学业提醒 ${update.versionName} 已发布")
            .setContentText("点击查看更新说明并下载安装")
            .setStyle(NotificationCompat.BigTextStyle().bigText(update.releaseNotes.joinToString("\n")))
            .setContentIntent(pending)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()
        context.getSystemService(NotificationManager::class.java).notify(UPDATE_NOTIFICATION_ID, notification)
        return true
    }

    fun notifyDownloaded(context: Context, update: AppUpdate) {
        if (!canNotify(context)) return
        val intent = Intent(context, UpdateActivity::class.java).setAction(UpdateActivity.ACTION_INSTALL)
        val pending = PendingIntent.getActivity(
            context, DOWNLOAD_NOTIFICATION_ID, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("学业提醒 ${update.versionName} 已下载")
            .setContentText("点击校验并安装更新")
            .setContentIntent(pending)
            .setAutoCancel(true)
            .build()
        context.getSystemService(NotificationManager::class.java).notify(DOWNLOAD_NOTIFICATION_ID, notification)
    }
}
