package com.studydue.notice.update

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object UpdateCheckCoordinator {
    suspend fun check(context: Context, showNotification: Boolean): AppUpdate? = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        val store = UpdateStore(appContext)
        val update = UpdateRepository().fetchUpdate()
        store.lastCheckedAt = System.currentTimeMillis()
        store.pendingUpdate = update
        if (update != null && showNotification && update.versionCode != store.lastNotifiedVersion) {
            if (UpdateNotifier.notifyAvailable(appContext, update)) {
                store.lastNotifiedVersion = update.versionCode
            }
        }
        update
    }
}
