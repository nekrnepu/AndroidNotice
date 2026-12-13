package com.studydue.notice.work

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.studydue.notice.data.SessionStore
import com.studydue.notice.data.TaskStore
import com.studydue.notice.network.AuthException
import com.studydue.notice.network.SyncException
import com.studydue.notice.network.SyncRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException

class SyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val store = TaskStore(applicationContext)
        if (!SessionStore(applicationContext).hasSession) {
            store.recordSync(false, "请先登录学习通")
            return@withContext Result.failure()
        }
        try {
            val result = SyncRepository(applicationContext).sync()
            store.applySync(result)
            val succeeded = result.examsSucceeded || result.successfulSources.isNotEmpty()
            val message = if (result.failures.isEmpty()) {
                "已同步 ${result.tasks.size} 项待办"
            } else {
                "已同步 ${result.tasks.size} 项 · ${result.failures.size} 条提示"
            }
            store.recordSync(succeeded, message)
            Result.success()
        } catch (error: AuthException) {
            store.recordSync(false, error.message ?: "请重新登录")
            Result.failure()
        } catch (error: SyncException) {
            store.recordSync(false, error.message ?: "学习通暂时无法访问，请稍后重试")
            Result.failure()
        } catch (error: IOException) {
            SyncScheduler.retryWhenOnline(applicationContext)
            store.recordSync(false, "网络连接失败，将在网络恢复后自动重试")
            Result.failure()
        } catch (error: Exception) {
            store.recordSync(false, error.message?.take(90) ?: "同步失败")
            Result.failure()
        }
    }
}
