package com.studydue.notice.update

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import androidx.core.content.FileProvider
import java.io.File
import java.security.MessageDigest

data class UpdateDownloadState(val status: Int, val downloaded: Long, val total: Long)

object UpdateDownloadManager {
    fun start(context: Context, update: AppUpdate): Long {
        downloadedFile(context, update).delete()
        val request = DownloadManager.Request(Uri.parse(update.apkUrl))
            .setTitle("学业提醒 ${update.versionName}")
            .setDescription("正在下载应用更新")
            .setMimeType("application/vnd.android.package-archive")
            .setAllowedOverMetered(true)
            .setAllowedOverRoaming(false)
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setDestinationInExternalFilesDir(
                context, Environment.DIRECTORY_DOWNLOADS, fileName(update)
            )
        val manager = context.getSystemService(DownloadManager::class.java)
        val id = manager.enqueue(request)
        UpdateStore(context).recordDownload(id, update.versionCode)
        return id
    }

    fun state(context: Context, id: Long): UpdateDownloadState? {
        if (id < 0) return null
        val manager = context.getSystemService(DownloadManager::class.java)
        return manager.query(DownloadManager.Query().setFilterById(id))?.use { cursor ->
            if (!cursor.moveToFirst()) return@use null
            UpdateDownloadState(
                status = cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS)),
                downloaded = cursor.getLong(
                    cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR)
                ),
                total = cursor.getLong(
                    cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES)
                )
            )
        }
    }

    fun downloadedFile(context: Context, update: AppUpdate): File =
        File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), fileName(update))

    fun hasValidChecksum(context: Context, update: AppUpdate): Boolean {
        val file = downloadedFile(context, update)
        if (!file.isFile) return false
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().buffered().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                if (count > 0) digest.update(buffer, 0, count)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) } == update.sha256
    }

    fun installIntent(context: Context, update: AppUpdate): Intent {
        val uri = FileProvider.getUriForFile(
            context, "${context.packageName}.fileprovider", downloadedFile(context, update)
        )
        return Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    private fun fileName(update: AppUpdate): String = "AndroidNotice-${update.versionCode}.apk"
}
