package com.studydue.notice.work

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.studydue.notice.update.UpdateCheckCoordinator
import java.io.IOException

class UpdateCheckWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = try {
        UpdateCheckCoordinator.check(applicationContext, showNotification = true)
        Result.success()
    } catch (error: IOException) {
        if (runAttemptCount < 3) Result.retry() else Result.failure()
    } catch (error: Exception) {
        Result.failure()
    }
}
