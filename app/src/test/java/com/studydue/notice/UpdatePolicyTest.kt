package com.studydue.notice

import com.studydue.notice.update.AppUpdate
import com.studydue.notice.update.UpdatePolicy
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdatePolicyTest {
    private val update = AppUpdate(
        versionCode = 5,
        versionName = "1.2.0",
        releaseNotes = listOf("新增应用更新"),
        apkUrl = "https://github.com/example/AndroidNotice/releases/download/v1.2.0/AndroidNotice.apk",
        releaseUrl = "https://github.com/example/AndroidNotice/releases/tag/v1.2.0",
        sha256 = "a".repeat(64)
    )

    @Test
    fun onlyHigherVersionCodeTriggersUpdate() {
        assertTrue(UpdatePolicy.isNewer(5, 4))
        assertFalse(UpdatePolicy.isNewer(4, 4))
        assertFalse(UpdatePolicy.isNewer(3, 4))
    }

    @Test
    fun acceptsSecureMetadataAndChecksum() {
        assertTrue(UpdatePolicy.isValidMetadata(update))
        assertTrue(UpdatePolicy.isValidMetadata(update.copy(sha256 = "A".repeat(64))))
    }

    @Test
    fun rejectsInsecureDownloadAndReleaseUrls() {
        assertFalse(UpdatePolicy.isValidMetadata(update.copy(apkUrl = "http://example.com/app.apk")))
        assertFalse(UpdatePolicy.isValidMetadata(update.copy(releaseUrl = "javascript:alert(1)")))
    }

    @Test
    fun rejectsMissingVersionAndMalformedChecksum() {
        assertFalse(UpdatePolicy.isValidMetadata(update.copy(versionName = "")))
        assertFalse(UpdatePolicy.isValidMetadata(update.copy(versionCode = 0)))
        assertFalse(UpdatePolicy.isValidMetadata(update.copy(sha256 = "not-a-checksum")))
    }
}
