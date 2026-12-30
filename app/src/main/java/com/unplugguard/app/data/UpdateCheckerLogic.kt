package com.unplugguard.app.data

import java.net.URI

data class ReleaseAsset(
    val name: String,
    val downloadUrl: String,
    val sizeBytes: Long
)

data class UpdateReleaseInfo(
    val versionName: String,
    val htmlUrl: String,
    val releaseNotes: String,
    val apkAsset: ReleaseAsset?
)

/**
 * Pure-Kotlin version comparison, strict HTTPS + repo/path allowlisting, and APK asset selection
 * for the user-initiated GitHub Releases updater.
 */
object UpdateCheckerLogic {

    private const val REPO_OWNER_AND_NAME = "Ishan-K9868/UnplugGuard"
    private val SEMVER_REGEX = Regex("""^\d+\.\d+\.\d+$""")
    private val CDN_HOSTS = setOf(
        "objects.githubusercontent.com",
        "release-assets.githubusercontent.com"
    )

    fun normalizeVersion(raw: String): String =
        raw.trim().removePrefix("v").removePrefix("V")

    fun isValidStrictSemver(raw: String): Boolean =
        SEMVER_REGEX.matches(normalizeVersion(raw))

    /**
     * Returns > 0 if latest > current, 0 if equal, < 0 if latest < current.
     * Treats prerelease versions (e.g. "1.3.0-beta1") as older than final "1.3.0".
     */
    fun compareVersions(current: String, latest: String): Int {
        val (curCore, curPre) = splitCoreAndPrerelease(normalizeVersion(current))
        val (latCore, latPre) = splitCoreAndPrerelease(normalizeVersion(latest))
        val maxLen = maxOf(curCore.size, latCore.size)
        for (i in 0 until maxLen) {
            val c = curCore.getOrElse(i) { 0 }
            val l = latCore.getOrElse(i) { 0 }
            if (l != c) return l.compareTo(c)
        }
        return when {
            curPre == null && latPre == null -> 0
            curPre != null && latPre == null -> 1  // final beats prerelease
            curPre == null && latPre != null -> -1 // prerelease is older than final
            else -> latPre!!.compareTo(curPre!!)
        }
    }

    private fun splitCoreAndPrerelease(normalized: String): Pair<List<Int>, String?> {
        val dashIdx = normalized.indexOf('-')
        val coreStr = if (dashIdx >= 0) normalized.substring(0, dashIdx) else normalized
        val preStr = if (dashIdx >= 0) normalized.substring(dashIdx + 1).ifBlank { null } else null
        val coreParts = coreStr.split(".").mapNotNull { it.toIntOrNull() }
        return coreParts to preStr
    }

    fun isUpdateAvailable(currentVersion: String, latestTag: String): Boolean =
        compareVersions(currentVersion, latestTag) > 0

    fun parseAllowedUri(url: String): URI? {
        return try {
            val uri = URI(url)
            if (!uri.scheme.equals("https", ignoreCase = true)) return null
            if (uri.userInfo != null) return null
            if (uri.port != -1 && uri.port != 443) return null
            val host = uri.host?.lowercase() ?: return null
            val path = uri.rawPath.orEmpty()
            val allowed = when (host) {
                "github.com" -> path.startsWith("/$REPO_OWNER_AND_NAME/")
                "api.github.com" -> path.startsWith("/repos/$REPO_OWNER_AND_NAME/")
                "raw.githubusercontent.com" -> path.startsWith("/$REPO_OWNER_AND_NAME/main/releases/")
                in CDN_HOSTS -> path.isNotBlank()
                else -> false
            }
            if (allowed) uri else null
        } catch (_: Exception) {
            null
        }
    }

    fun isAllowedUrl(url: String): Boolean = parseAllowedUri(url) != null

    fun pickBestApkAsset(assets: List<ReleaseAsset>): ReleaseAsset? {
        val validApks = assets.filter {
            it.name.endsWith(".apk", ignoreCase = true) && isAllowedUrl(it.downloadUrl)
        }
        return validApks.firstOrNull { it.name.contains("release", ignoreCase = true) }
            ?: validApks.firstOrNull { !it.name.contains("debug", ignoreCase = true) }
            ?: validApks.firstOrNull()
    }
}
