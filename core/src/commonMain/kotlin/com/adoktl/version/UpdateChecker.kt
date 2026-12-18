package com.adoktl.version

import com.adoktl.util.httpGetText
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class GitHubReleaseDto(
    @SerialName("tag_name") val tagName: String,
    val name: String = "",
    val prerelease: Boolean = false,
    val draft: Boolean = false,
    @SerialName("html_url") val htmlUrl: String = "",
    @SerialName("published_at") val publishedAt: String = ""
)

sealed interface UpdateCheckResult {
    data object Idle : UpdateCheckResult
    data object Checking : UpdateCheckResult
    data object UpToDate : UpdateCheckResult
    data class UpdateAvailable(
        val latest: AppVersionInfo,
        val releaseUrl: String,
        val publishedAt: String
    ) : UpdateCheckResult

    data class Error(val message: String) : UpdateCheckResult
}

/**
 * Queries GitHub Releases without intrusive popups.
 * - Beta / Alpha builds track both pre-releases and stable releases.
 * - Stable builds only surface non-prerelease stable releases (beta releases stay hidden).
 */
object UpdateChecker {

    private const val RELEASES_API_URL = "https://api.github.com/repos/ilythra/ADOKTL/releases?per_page=15"
    private val json = Json { ignoreUnknownKeys = true }

    fun evaluateReleases(
        releases: List<GitHubReleaseDto>,
        current: AppVersionInfo
    ): UpdateCheckResult {
        val eligible = releases.mapNotNull { rel ->
            if (rel.draft) return@mapNotNull null
            val parsed = AppVersionInfo.parseTag(rel.tagName, isPrereleaseHint = rel.prerelease)
            val isBetaOrAlphaRelease = rel.prerelease || parsed.channel != ReleaseChannel.STABLE
            if (current.channel == ReleaseChannel.STABLE && isBetaOrAlphaRelease) {
                return@mapNotNull null
            }
            Triple(parsed, rel.htmlUrl, rel.publishedAt)
        }
        val best = eligible.maxByOrNull { it.first } ?: return UpdateCheckResult.UpToDate
        return if (best.first > current) {
            UpdateCheckResult.UpdateAvailable(
                latest = best.first,
                releaseUrl = best.second.ifBlank {
                    "https://github.com/ilythra/ADOKTL/releases/tag/${best.first.rawTag}"
                },
                publishedAt = best.third
            )
        } else {
            UpdateCheckResult.UpToDate
        }
    }

    fun checkSync(current: AppVersionInfo = BuildVersion.CURRENT): UpdateCheckResult = try {
        val raw = httpGetText(
            RELEASES_API_URL,
            mapOf(
                "Accept" to "application/vnd.github+json",
                "User-Agent" to "ADOKTL/${current.rawTag}"
            )
        )
        val releases = json.decodeFromString<List<GitHubReleaseDto>>(raw)
        evaluateReleases(releases, current)
    } catch (t: Throwable) {
        UpdateCheckResult.Error(t.message ?: "Network error")
    }
}
