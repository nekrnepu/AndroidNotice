package com.studydue.notice.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.RemoteViews
import android.widget.Toast
import com.studydue.notice.R
import com.studydue.notice.data.TaskStore
import com.studydue.notice.ui.MainActivity
import com.studydue.notice.work.SyncScheduler
import java.text.DateFormat
import java.util.Date

class DeadlineWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        ids.forEach { updateWidget(context, manager, it) }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_WIDGET_SYNC) {
            SyncScheduler.syncNow(context)
            Toast.makeText(context, "已开始后台同步", Toast.LENGTH_SHORT).show()
        }
    }

    companion object {
        const val ACTION_WIDGET_SYNC = "com.studydue.notice.action.WIDGET_SYNC"

        fun updateAll(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, DeadlineWidgetProvider::class.java))
            ids.forEach { updateWidget(context, manager, it) }
            if (ids.isNotEmpty()) manager.notifyAppWidgetViewDataChanged(ids, R.id.widget_list)
        }

        private fun updateWidget(context: Context, manager: AppWidgetManager, widgetId: Int) {
            val store = TaskStore(context)
            val tasks = store.active()
            val views = RemoteViews(context.packageName, R.layout.widget_deadline)
            views.setTextViewText(R.id.widget_count, "${tasks.size} 项待办")
            val syncText = if (store.lastSync == 0L) "尚未同步" else
                "${DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(store.lastSync))} 更新"
            views.setTextViewText(R.id.widget_sync_time, syncText)

            val adapter = Intent(context, DeadlineWidgetService::class.java)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
                .setData(Uri.parse("studydue://widget/$widgetId"))
            views.setRemoteAdapter(R.id.widget_list, adapter)
            views.setEmptyView(R.id.widget_list, R.id.widget_empty)

            val openApp = Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            val openPending = PendingIntent.getActivity(
                context, 4100, openApp,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_brand, openPending)
            views.setOnClickPendingIntent(R.id.widget_empty, openPending)
            views.setPendingIntentTemplate(R.id.widget_list, openPending)

            val sync = Intent(context, DeadlineWidgetProvider::class.java).setAction(ACTION_WIDGET_SYNC)
            views.setOnClickPendingIntent(
                R.id.widget_sync,
                PendingIntent.getBroadcast(
                    context, 4101, sync,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            )
            manager.updateAppWidget(widgetId, views)
        }
    }
}
