package com.studydue.notice.update

object UpdateConfig {
    private const val OWNER_PENDING = "GITHUB_OWNER_PENDING"
    private const val OWNER = "nekrnepu"
    private const val REPOSITORY = "AndroidNotice"

    val isConfigured: Boolean get() = OWNER != OWNER_PENDING
    val repositoryUrl: String get() = "https://github.com/$OWNER/$REPOSITORY"
    val latestReleaseUrl: String get() = "$repositoryUrl/releases/latest"
    val metadataUrl: String get() = "$latestReleaseUrl/download/update.json"
}
