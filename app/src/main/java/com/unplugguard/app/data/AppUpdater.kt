package com.unplugguard.app.data

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.content.FileProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.security.MessageDigest

sealed interface UpdateCheckResult {
    data class UpToDate(val currentVersion: String) : UpdateCheckResult
    data class UpdateAvailable(val release: UpdateReleaseInfo, val currentVersion: String) : UpdateCheckResult
    data class Error(val message: String) : UpdateCheckResult
}

sealed interface DownloadInstallResult {
    data class ReadyToInstall(val apkFile: File) : DownloadInstallResult
    data object NeedsInstallPermission : DownloadInstallResult
    data class Error(val message: String) : DownloadInstallResult
}

/**
 * Strictly user-initiated GitHub Releases updater. Never runs automatically in the background
 * and never transmits user/device data.
 */
object AppUpdater {

    const val RELEASES_PAGE_URL = "https://github.com/Ishan-K9868/UnplugGuard/releases/latest"
    private const val LATEST_API_URL = "https://api.github.com/repos/Ishan-K9868/UnplugGuard/releases/latest"
    private const val MAX_JSON_BYTES = 1 * 1024 * 1024 // 1 MB safety cap
    private const val MAX_APK_BYTES = 80L * 1024L * 1024L // 80 MB safety cap
    private const val MAX_REDIRECTS = 5

    fun getCurrentVersionName(context: Context): String = try {
        getOwnPackageInfo(context, includeSigning = false)?.versionName ?: "unknown"
    } catch (_: Exception) {
        "unknown"
    }

    private fun signingFlags(): Int = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        PackageManager.GET_SIGNING_CERTIFICATES
    } else {
        @Suppress("DEPRECATION")
        PackageManager.GET_SIGNATURES
    }

    private fun getOwnPackageInfo(context: Context, includeSigning: Boolean): PackageInfo? = try {
        val flags = if (includeSigning) signingFlags() else 0
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.packageManager.getPackageInfo(
                context.packageName,
                PackageManager.PackageInfoFlags.of(flags.toLong())
            )
        } else {
            @Suppress("DEPRECATION")
            context.packageManager.getPackageInfo(context.packageName, flags)
        }
    } catch (_: Exception) {
        null
    }

    private fun getArchivePackageInfo(context: Context, apkFile: File): PackageInfo? = try {
        val flags = signingFlags()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.packageManager.getPackageArchiveInfo(
                apkFile.absolutePath,
                PackageManager.PackageInfoFlags.of(flags.toLong())
            )
        } else {
            @Suppress("DEPRECATION")
            context.packageManager.getPackageArchiveInfo(apkFile.absolutePath, flags)
        }
    } catch (_: Exception) {
        null
    }

    private fun extractSignerDigests(info: PackageInfo): Set<String>? {
        val sigs = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val signingInfo = info.signingInfo ?: return null
            if (signingInfo.hasMultipleSigners()) signingInfo.apkContentsSigners
            else signingInfo.signingCertificateHistory
        } else {
            @Suppress("DEPRECATION")
            info.signatures
        } ?: return null
        if (sigs.isEmpty()) return null
        val digest = MessageDigest.getInstance("SHA-256")
        return sigs.map { sig ->
            digest.reset()
            digest.digest(sig.toByteArray()).joinToString("") { "%02x".format(it) }
        }.toSet()
    }

    private fun verifyApkFile(context: Context, apkFile: File): String? {
        val archiveInfo = getArchivePackageInfo(context, apkFile)
            ?: return "Verification failed: could not read downloaded APK."
        if (archiveInfo.packageName != context.packageName) {
            return "Verification failed: downloaded APK does not match UnplugGuard."
        }
        val ownInfo = getOwnPackageInfo(context, includeSigning = true)
            ?: return "Verification failed: could not inspect installed UnplugGuard package."

        val currentCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            ownInfo.longVersionCode
        } else {
            @Suppress("DEPRECATION") ownInfo.versionCode.toLong()
        }
        val newCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            archiveInfo.longVersionCode
        } else {
            @Suppress("DEPRECATION") archiveInfo.versionCode.toLong()
        }
        if (newCode <= currentCode) {
            return "Downloaded APK is not newer than your installed version."
        }

        val ownSigners = extractSignerDigests(ownInfo)
            ?: return "Verification failed: installed app signing certificate unavailable."
        val apkSigners = extractSignerDigests(archiveInfo)
            ?: return "Verification failed: downloaded APK signing certificate unavailable."
        val matches = ownSigners.size == apkSigners.size && ownSigners.all { expected ->
            val expectedBytes = expected.toByteArray()
            apkSigners.any { actual -> MessageDigest.isEqual(expectedBytes, actual.toByteArray()) }
        }
        if (!matches) {
            return "Signing certificate mismatch! This update was signed with a different key — uninstall the old version only if you trust the new release key."
        }
        return null
    }

    suspend fun checkForUpdate(context: Context): UpdateCheckResult = withContext(Dispatchers.IO) {
        val currentVersion = getCurrentVersionName(context)
        var connection: HttpURLConnection? = null
        try {
            connection = openAllowedConnection(LATEST_API_URL, accept = "application/vnd.github+json")
            val code = connection.responseCode
            if (code !in 200..299) {
                return@withContext UpdateCheckResult.Error("GitHub returned HTTP $code. Try again later.")
            }
            val body = readBoundedUtf8(connection, MAX_JSON_BYTES)
            val json = JSONObject(body)
            val tagName = json.optString("tag_name").orEmpty()
            if (tagName.isBlank()) {
                return@withContext UpdateCheckResult.Error("No release tag found on GitHub.")
            }
            val htmlUrl = json.optString("html_url").takeIf { UpdateCheckerLogic.isAllowedUrl(it) }
                ?: RELEASES_PAGE_URL
            val releaseNotes = json.optString("body").orEmpty().trim()
            val assetsJson = json.optJSONArray("assets")
            val assets = mutableListOf<ReleaseAsset>()
            if (assetsJson != null) {
                for (i in 0 until assetsJson.length()) {
                    val item = assetsJson.optJSONObject(i) ?: continue
                    val name = item.optString("name")
                    val downloadUrl = item.optString("browser_download_url")
                    val size = item.optLong("size", 0L)
                    if (name.isNotBlank() && downloadUrl.isNotBlank()) {
                        assets += ReleaseAsset(name = name, downloadUrl = downloadUrl, sizeBytes = size)
                    }
                }
            }
            val bestAsset = UpdateCheckerLogic.pickBestApkAsset(assets)
            val cleanTag = UpdateCheckerLogic.normalizeVersion(tagName)
            // Fallback to committed release APK on raw GitHub URL only when tag is strict semver.
            val fallbackRawAsset = if (
                bestAsset == null &&
                UpdateCheckerLogic.isUpdateAvailable(currentVersion, tagName) &&
                UpdateCheckerLogic.isValidStrictSemver(cleanTag)
            ) {
                ReleaseAsset(
                    name = "UnplugGuard-v$cleanTag-release.apk",
                    downloadUrl = "https://github.com/Ishan-K9868/UnplugGuard/raw/main/releases/UnplugGuard-v$cleanTag-release.apk",
                    sizeBytes = 0L
                )
            } else {
                bestAsset
            }

            if (UpdateCheckerLogic.isUpdateAvailable(currentVersion, tagName)) {
                UpdateCheckResult.UpdateAvailable(
                    release = UpdateReleaseInfo(
                        versionName = cleanTag,
                        htmlUrl = htmlUrl,
                        releaseNotes = releaseNotes,
                        apkAsset = fallbackRawAsset
                    ),
                    currentVersion = currentVersion
                )
            } else {
                UpdateCheckResult.UpToDate(currentVersion)
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            UpdateCheckResult.Error(e.message ?: "Couldn't reach GitHub. Check your internet connection.")
        } finally {
            connection?.disconnect()
        }
    }

    suspend fun downloadAndVerifyApk(
        context: Context,
        asset: ReleaseAsset,
        onProgress: (Int) -> Unit
    ): DownloadInstallResult = withContext(Dispatchers.IO) {
        if (!UpdateCheckerLogic.isAllowedUrl(asset.downloadUrl)) {
            return@withContext DownloadInstallResult.Error("Blocked untrusted download host.")
        }
        val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
        val targetFile = File(updatesDir, "UnplugGuard-update.apk")
        val tempFile = File(updatesDir, "UnplugGuard-update.apk.part")
        if (tempFile.exists()) tempFile.delete()

        var connection: HttpURLConnection? = null
        try {
            connection = openAllowedConnection(asset.downloadUrl, accept = "application/vnd.android.package-archive,*/*")
            val code = connection.responseCode
            if (code !in 200..299) {
                return@withContext DownloadInstallResult.Error("Download failed (HTTP $code).")
            }
            val totalBytes = connection.contentLengthLong.takeIf { it > 0L } ?: asset.sizeBytes
            if (totalBytes > MAX_APK_BYTES) {
                return@withContext DownloadInstallResult.Error("Downloaded file exceeds size safety limit.")
            }

            var downloaded = 0L
            var lastReportedPct = -1
            connection.inputStream.use { input ->
                FileOutputStream(tempFile).use { output ->
                    val buffer = ByteArray(16 * 1024)
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val read = input.read(buffer)
                        if (read == -1) break
                        downloaded += read
                        if (downloaded > MAX_APK_BYTES) {
                            throw IllegalStateException("APK exceeded safety limit.")
                        }
                        output.write(buffer, 0, read)
                        if (totalBytes > 0L) {
                            val pct = ((downloaded * 100L) / totalBytes).toInt().coerceIn(0, 100)
                            if (pct != lastReportedPct) {
                                lastReportedPct = pct
                                onProgress(pct)
                            }
                        }
                    }
                }
            }

            val verifyError = verifyApkFile(context, tempFile)
            if (verifyError != null) {
                tempFile.delete()
                return@withContext DownloadInstallResult.Error(verifyError)
            }

            if (targetFile.exists()) targetFile.delete()
            if (!tempFile.renameTo(targetFile)) {
                tempFile.copyTo(targetFile, overwrite = true)
                tempFile.delete()
            }

            onProgress(100)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !context.packageManager.canRequestPackageInstalls()) {
                DownloadInstallResult.NeedsInstallPermission
            } else {
                DownloadInstallResult.ReadyToInstall(targetFile)
            }
        } catch (ce: CancellationException) {
            tempFile.delete()
            throw ce
        } catch (e: Exception) {
            tempFile.delete()
            DownloadInstallResult.Error(e.message ?: "Download failed.")
        } finally {
            connection?.disconnect()
        }
    }

    fun getVerifiedDownloadedApk(context: Context): File? {
        val file = File(File(context.cacheDir, "updates"), "UnplugGuard-update.apk")
        if (!file.exists() || file.length() <= 0L) return null
        if (verifyApkFile(context, file) != null) {
            file.delete()
            return null
        }
        return file
    }

    fun cleanupDownloadedApk(context: Context) {
        try {
            val updatesDir = File(context.cacheDir, "updates")
            File(updatesDir, "UnplugGuard-update.apk").delete()
            File(updatesDir, "UnplugGuard-update.apk.part").delete()
        } catch (_: Exception) {
        }
    }

    fun launchInstaller(context: Context, apkFile: File): Boolean {
        return try {
            val uri: Uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                apkFile
            )
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun readBoundedUtf8(conn: HttpURLConnection, maxBytes: Int): String {
        val out = ByteArrayOutputStream()
        conn.inputStream.use { input ->
            val buf = ByteArray(8 * 1024)
            while (true) {
                val read = input.read(buf)
                if (read == -1) break
                if (out.size() + read > maxBytes) {
                    throw IllegalStateException("GitHub API response exceeded safety limit.")
                }
                out.write(buf, 0, read)
            }
        }
        return out.toString(Charsets.UTF_8.name())
    }

    private fun openAllowedConnection(startUrl: String, accept: String): HttpURLConnection {
        var currentUrl = startUrl
        repeat(MAX_REDIRECTS) {
            val uri = UpdateCheckerLogic.parseAllowedUri(currentUrl)
                ?: throw SecurityException("Blocked redirect or URL to untrusted host.")
            val conn = (uri.toURL().openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = 10_000
                readTimeout = 15_000
                requestMethod = "GET"
                setRequestProperty("Accept", accept)
                setRequestProperty("User-Agent", "UnplugGuard-Android")
            }
            val code = try {
                conn.responseCode
            } catch (e: Exception) {
                conn.disconnect()
                throw e
            }
            if (code in listOf(301, 302, 303, 307, 308)) {
                val location = conn.getHeaderField("Location")
                conn.disconnect()
                if (location.isNullOrBlank()) {
                    throw IllegalStateException("Redirect missing Location header.")
                }
                currentUrl = uri.resolve(location).toString()
            } else {
                return conn
            }
        }
        throw IllegalStateException("Too many redirects while contacting GitHub.")
    }
}
