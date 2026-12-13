package com.studydue.notice.update

import com.studydue.notice.BuildConfig
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.TimeUnit

class UpdateRepository {
    private val http = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    fun fetchUpdate(): AppUpdate? {
        if (!UpdateConfig.isConfigured) return null
        val request = Request.Builder()
            .url(UpdateConfig.metadataUrl)
            .header("Accept", "application/json")
            .header("Cache-Control", "no-cache")
            .build()
        val raw = http.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("检查更新失败（HTTP ${response.code}）")
            response.body?.string() ?: throw IOException("更新信息为空")
        }
        val latest = try {
            AppUpdate.fromJson(raw)
        } catch (error: Exception) {
            throw IOException("更新信息格式无法识别", error)
        }
        if (!UpdatePolicy.isValidMetadata(latest)) throw IOException("更新信息不完整或下载地址不安全")
        return latest.takeIf { UpdatePolicy.isNewer(it.versionCode, BuildConfig.VERSION_CODE) }
    }
}
