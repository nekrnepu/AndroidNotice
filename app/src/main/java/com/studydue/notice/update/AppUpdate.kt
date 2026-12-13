package com.studydue.notice.update

import org.json.JSONArray
import org.json.JSONObject

data class AppUpdate(
    val versionCode: Int,
    val versionName: String,
    val releaseNotes: List<String>,
    val apkUrl: String,
    val releaseUrl: String,
    val sha256: String
) {
    fun toJson(): String = JSONObject().apply {
        put("versionCode", versionCode)
        put("versionName", versionName)
        put("releaseNotes", JSONArray(releaseNotes))
        put("apkUrl", apkUrl)
        put("releaseUrl", releaseUrl)
        put("sha256", sha256)
    }.toString()

    companion object {
        fun fromJson(raw: String): AppUpdate {
            val json = JSONObject(raw)
            val notesJson = json.optJSONArray("releaseNotes")
            val notes = buildList {
                for (index in 0 until (notesJson?.length() ?: 0)) {
                    notesJson?.optString(index)?.trim()?.takeIf(String::isNotEmpty)?.let(::add)
                }
            }
            return AppUpdate(
                versionCode = json.getInt("versionCode"),
                versionName = json.getString("versionName").trim(),
                releaseNotes = notes,
                apkUrl = json.getString("apkUrl").trim(),
                releaseUrl = json.getString("releaseUrl").trim(),
                sha256 = json.getString("sha256").trim().lowercase()
            )
        }
    }
}

object UpdatePolicy {
    fun isNewer(candidateVersionCode: Int, installedVersionCode: Int): Boolean =
        candidateVersionCode > installedVersionCode

    fun isValidMetadata(update: AppUpdate): Boolean =
        update.versionCode > 0 && update.versionName.isNotEmpty() &&
            update.apkUrl.startsWith("https://") && update.releaseUrl.startsWith("https://") &&
            SHA256.matches(update.sha256)

    private val SHA256 = Regex("[0-9a-f]{64}", RegexOption.IGNORE_CASE)
}
