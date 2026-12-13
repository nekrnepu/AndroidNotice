package com.studydue.notice.update

import android.app.DownloadManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class UpdateDownloadReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != DownloadManager.ACTION_DOWNLOAD_COMPLETE) return
        val id = intent.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1L)
        val store = UpdateStore(context)
        val update = store.pendingUpdate ?: return
        if (id != store.downloadId || update.versionCode != store.downloadVersion) return
        if (UpdateDownloadManager.state(context, id)?.status == DownloadManager.STATUS_SUCCESSFUL) {
            UpdateNotifier.notifyDownloaded(context, update)
        }
    }
}
