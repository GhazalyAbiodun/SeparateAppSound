package io.github.ghazalyabiodun.separatesound.update

enum class UpdateChannel {
    STABLE,
    BETA
}

data class AvailableUpdate(
    val versionName: String,
    val tagName: String,
    val isPrerelease: Boolean,
    val releaseNotes: String,
    val htmlUrl: String
)

sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data class UpToDate(val checkedAtMs: Long) : UpdateState
    data class Available(val update: AvailableUpdate) : UpdateState
    data class Error(
        val message: String,
        val releasePageUrl: String = UpdateConfig.RELEASES_PAGE_URL
    ) : UpdateState
}

internal object UpdateConfig {
    const val GITHUB_OWNER = "GhazalyAbiodun"
    const val GITHUB_REPO = "SeparateAppSound"
    const val RELEASES_PAGE_URL = "https://github.com/GhazalyAbiodun/SeparateAppSound/releases"
    const val LATEST_RELEASE_API = "https://api.github.com/repos/GhazalyAbiodun/SeparateAppSound/releases/latest"
    const val ALL_RELEASES_API = "https://api.github.com/repos/GhazalyAbiodun/SeparateAppSound/releases?per_page=10"
}
