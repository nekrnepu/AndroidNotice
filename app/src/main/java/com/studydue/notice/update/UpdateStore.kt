package com.studydue.notice.update

import android.content.Context

class UpdateStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("app_updates", Context.MODE_PRIVATE)

    var pendingUpdate: AppUpdate?
        get() = prefs.getString(KEY_UPDATE, null)?.let { raw ->
            runCatching { AppUpdate.fromJson(raw) }.getOrNull()
        }
        set(value) = prefs.edit().apply {
            if (value == null) remove(KEY_UPDATE) else putString(KEY_UPDATE, value.toJson())
        }.apply()

    var lastCheckedAt: Long
        get() = prefs.getLong(KEY_LAST_CHECKED, 0L)
        set(value) = prefs.edit().putLong(KEY_LAST_CHECKED, value).apply()

    var lastNotifiedVersion: Int
        get() = prefs.getInt(KEY_NOTIFIED, 0)
        set(value) = prefs.edit().putInt(KEY_NOTIFIED, value).apply()

    var downloadId: Long
        get() = prefs.getLong(KEY_DOWNLOAD_ID, -1L)
        set(value) = prefs.edit().putLong(KEY_DOWNLOAD_ID, value).apply()

    var downloadVersion: Int
        get() = prefs.getInt(KEY_DOWNLOAD_VERSION, 0)
        set(value) = prefs.edit().putInt(KEY_DOWNLOAD_VERSION, value).apply()

    fun recordDownload(id: Long, versionCode: Int) {
        prefs.edit().putLong(KEY_DOWNLOAD_ID, id).putInt(KEY_DOWNLOAD_VERSION, versionCode).apply()
    }

    fun clearDownload() {
        prefs.edit().putLong(KEY_DOWNLOAD_ID, -1L).putInt(KEY_DOWNLOAD_VERSION, 0).apply()
    }

    companion object {
        private const val KEY_UPDATE = "pending_update"
        private const val KEY_LAST_CHECKED = "last_checked_at"
        private const val KEY_NOTIFIED = "last_notified_version"
        private const val KEY_DOWNLOAD_ID = "download_id"
        private const val KEY_DOWNLOAD_VERSION = "download_version"
    }
}
