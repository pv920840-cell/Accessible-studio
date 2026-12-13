package com.example.update

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.Settings
import androidx.core.content.FileProvider
import androidx.core.content.pm.PackageInfoCompat
import com.example.BuildConfig
import com.example.data.StudioPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class PublishConfig(
    val appId: String = "com.aistudio.accessiblestudio.qmztxp",
    val provider: String = "github",
    val owner: String = "",
    val repo: String = "",
    val fallbackMetadataUrl: String = AppUpdateChecker.DEFAULT_FALLBACK_METADATA_URL
)

data class InstalledAppInfo(
    val versionName: String,
    val versionCode: Long
)

sealed class ApkInstallCompatibility {
    data object Compatible : ApkInstallCompatibility()
    data class SignatureConflict(val message: String) : ApkInstallCompatibility()
    data class PackageIdMismatch(val message: String) : ApkInstallCompatibility()
    data class VersionDowngrade(val message: String) : ApkInstallCompatibility()
    data class UnreadableArchive(val message: String) : ApkInstallCompatibility()
}

sealed class ApkDownloadResult {
    data class Success(val apkFile: File, val url: String) : ApkDownloadResult()
    data class Error(val message: String) : ApkDownloadResult()
    data class OpenInBrowserFallback(val url: String) : ApkDownloadResult()
}

sealed class UpdateCheckState {
    data object Idle : UpdateCheckState()
    data class Checking(val isAutomatic: Boolean = false) : UpdateCheckState()
    data class UpToDate(
        val currentVersion: String,
        val latestVersion: String = currentVersion,
        val checkedAtMs: Long,
        val sourceLabel: String = ""
    ) : UpdateCheckState()

    data class UpdateAvailable(
        val currentVersion: String,
        val latestVersion: String,
        val latestCode: Int = 0,
        val downloadUrl: String,
        val releaseNotes: String,
        val checkedAtMs: Long,
        val sourceLabel: String = "",
        val apkUrl: String = downloadUrl
    ) : UpdateCheckState()

    data class Error(val message: String, val checkedAtMs: Long) : UpdateCheckState()
}

object AppUpdateChecker {
    const val BASE_HOST_URL = "https://ais-pre-3czeatab7cb5he5dvgdk6n-875513992455.asia-east1.run.app"
    const val DEFAULT_FALLBACK_METADATA_URL = "$BASE_HOST_URL/version.json"
    const val DEFAULT_OWNER = "pv920840-cell"
    const val DEFAULT_REPO = "Accessible-studio"
    const val DEFAULT_DOWNLOAD_PAGE_URL = "https://github.com/pv920840-cell/Accessible-studio/releases/latest"
    const val WHATSAPP_INVITE_URL = "https://chat.whatsapp.com/LfeFkHZxHY42oliUY2NRBe?s=cl&p=a&iam=2"

    private val PLACEHOLDER_VALUES = setOf(
        "your-github-username",
        "your-repo-name",
        "your-owner",
        "your-repo",
        "placeholder",
        "changeme"
    )

    private val VALID_GITHUB_SLUG_REGEX = Regex("^[A-Za-z0-9._-]+$")

    fun isValidGitHubRepo(owner: String?, repo: String?): Boolean {
        val cleanOwner = owner?.trim().orEmpty()
        val cleanRepo = repo?.trim().orEmpty()
        if (cleanOwner.isEmpty() || cleanRepo.isEmpty()) return false
        if (cleanOwner.lowercase(Locale.US) in PLACEHOLDER_VALUES ||
            cleanRepo.lowercase(Locale.US) in PLACEHOLDER_VALUES
        ) {
            return false
        }
        if (cleanOwner.contains('/') || cleanRepo.contains('/')) return false
        if (!VALID_GITHUB_SLUG_REGEX.matches(cleanOwner) || !VALID_GITHUB_SLUG_REGEX.matches(cleanRepo)) {
            return false
        }
        return true
    }

    fun parsePublishConfigJson(jsonBody: String): PublishConfig? {
        return try {
            val root = JSONObject(jsonBody)
            val build = root.optJSONObject("build") ?: root
            val appId = build.optString("appId", "com.aistudio.accessiblestudio.qmztxp")
                .ifBlank { "com.aistudio.accessiblestudio.qmztxp" }
            val publish = build.optJSONObject("publish") ?: JSONObject()
            val provider = publish.optString("provider", "github").trim().ifBlank { "github" }
            val rawOwner = publish.optString("owner", "").trim()
            val rawRepo = publish.optString("repo", "").trim()
            val validRepo = isValidGitHubRepo(rawOwner, rawRepo)
            val fallbackUrl = publish.optString("fallbackMetadataUrl", DEFAULT_FALLBACK_METADATA_URL)
                .trim()
                .ifBlank { DEFAULT_FALLBACK_METADATA_URL }

            PublishConfig(
                appId = appId,
                provider = provider,
                owner = if (validRepo) rawOwner else "",
                repo = if (validRepo) rawRepo else "",
                fallbackMetadataUrl = fallbackUrl
            )
        } catch (_: Throwable) {
            null
        }
    }

    fun loadPublishConfig(context: Context): PublishConfig {
        val assetParsed = runCatching {
            context.assets.open("update_config.json").bufferedReader().use { reader ->
                parsePublishConfigJson(reader.readText())
            }
        }.getOrNull()
        if (assetParsed != null && isValidGitHubRepo(assetParsed.owner, assetParsed.repo)) {
            return assetParsed
        }
        return PublishConfig(
            appId = assetParsed?.appId ?: "com.aistudio.accessiblestudio.qmztxp",
            provider = assetParsed?.provider ?: "github",
            owner = DEFAULT_OWNER,
            repo = DEFAULT_REPO,
            fallbackMetadataUrl = assetParsed?.fallbackMetadataUrl ?: DEFAULT_FALLBACK_METADATA_URL
        )
    }

    fun getInstalledAppInfo(context: Context): InstalledAppInfo {
        return try {
            val pkgInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(
                    context.packageName,
                    PackageManager.PackageInfoFlags.of(0L)
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(context.packageName, 0)
            }
            val code = PackageInfoCompat.getLongVersionCode(pkgInfo).takeIf { it > 0L }
                ?: BuildConfig.VERSION_CODE.toLong()
            val name = pkgInfo.versionName?.takeIf { it.isNotBlank() } ?: BuildConfig.VERSION_NAME
            InstalledAppInfo(versionName = name, versionCode = code)
        } catch (_: Throwable) {
            InstalledAppInfo(
                versionName = BuildConfig.VERSION_NAME,
                versionCode = BuildConfig.VERSION_CODE.toLong()
            )
        }
    }

    fun buildGitHubLatestReleaseUrl(owner: String, repo: String): String =
        "https://api.github.com/repos/${owner.trim()}/${repo.trim()}/releases/latest"

    fun buildGitHubRawVersionUrl(
        owner: String,
        repo: String,
        branch: String = "main"
    ): String = "https://raw.githubusercontent.com/${owner.trim()}/${repo.trim()}/$branch/version.json"

    fun appendCacheBuster(url: String, timestampMs: Long = System.currentTimeMillis()): String {
        val separator = if ('?' in url) "&" else "?"
        return "$url${separator}t=$timestampMs"
    }

    fun buildDirectApkDownloadUrl(
        owner: String = DEFAULT_OWNER,
        repo: String = DEFAULT_REPO,
        versionName: String
    ): String {
        val cleanOwner = owner.trim().ifBlank { DEFAULT_OWNER }
        val cleanRepo = repo.trim().ifBlank { DEFAULT_REPO }
        val cleanVersion = normalizeVersionTag(versionName).ifBlank { BuildConfig.VERSION_NAME }
        return "https://github.com/$cleanOwner/$cleanRepo/releases/download/v$cleanVersion/AccessibleStudio_V$cleanVersion.apk"
    }

    fun resolveDownloadUrl(rawUrl: String?): String {
        val trimmed = rawUrl?.trim().orEmpty()
        if (trimmed.isEmpty()) return DEFAULT_DOWNLOAD_PAGE_URL
        if (trimmed.startsWith("/")) {
            return "$BASE_HOST_URL$trimmed"
        }
        val lower = trimmed.lowercase(Locale.US)
        return when {
            lower.startsWith("https://") -> trimmed
            lower.startsWith("http://") -> "https://" + trimmed.substring(7)
            else -> DEFAULT_DOWNLOAD_PAGE_URL
        }
    }

    fun isDirectApkUrl(url: String?): Boolean {
        val clean = url?.trim().orEmpty()
        if (clean.isEmpty()) return false
        val lower = clean.lowercase(Locale.US)
        if (!lower.startsWith("https://") && !lower.startsWith("http://")) return false
        val pathOnly = lower.substringBefore('?').substringBefore('#')
        return pathOnly.endsWith(".apk")
    }

    fun extractGitHubOwnerRepoFromUrl(url: String?): Pair<String, String>? {
        val clean = url?.trim().orEmpty()
        val match = Regex("^https?://github\\.com/([^/]+)/([^/]+)(?:/.*)?$", RegexOption.IGNORE_CASE)
            .find(clean) ?: return null
        val owner = match.groupValues[1]
        val repo = match.groupValues[2]
        return if (isValidGitHubRepo(owner, repo)) owner to repo else null
    }

    fun isRemoteVersionNewer(
        currentVersionName: String,
        currentVersionCode: Int,
        remoteVersionName: String,
        remoteVersionCode: Int
    ): Boolean = isRemoteVersionNewer(
        currentVersionName = currentVersionName,
        currentVersionCode = currentVersionCode.toLong(),
        remoteVersionName = remoteVersionName,
        remoteVersionCode = remoteVersionCode.toLong()
    )

    fun isRemoteVersionNewer(
        currentVersionName: String,
        currentVersionCode: Long,
        remoteVersionName: String,
        remoteVersionCode: Long
    ): Boolean {
        if (remoteVersionCode > 0L && currentVersionCode > 0L) {
            if (remoteVersionCode > currentVersionCode) return true
            if (remoteVersionCode < currentVersionCode) return false
        }
        return compareVersionNames(remoteVersionName, currentVersionName) > 0
    }

    private fun normalizeVersionTag(version: String?): String =
        version?.trim()?.removePrefix("v")?.removePrefix("V").orEmpty()

    private fun compareVersionNames(remoteRaw: String?, currentRaw: String?): Int {
        val remote = normalizeVersionTag(remoteRaw)
        val current = normalizeVersionTag(currentRaw)
        if (remote.isEmpty() && current.isEmpty()) return 0
        if (remote.isEmpty()) return -1
        if (current.isEmpty()) return 1

        val rParts = remote.split('.').map { part ->
            part.takeWhile { it.isDigit() }.toLongOrNull() ?: 0L
        }
        val cParts = current.split('.').map { part ->
            part.takeWhile { it.isDigit() }.toLongOrNull() ?: 0L
        }
        val maxLen = maxOf(rParts.size, cParts.size)
        for (i in 0 until maxLen) {
            val r = rParts.getOrElse(i) { 0L }
            val c = cParts.getOrElse(i) { 0L }
            if (r != c) return r.compareTo(c)
        }
        return 0
    }

    fun parseUpdateResponseJson(
        jsonBody: String,
        currentVersionName: String,
        currentVersionCode: Int,
        checkedAtMs: Long = System.currentTimeMillis(),
        sourceLabel: String = "",
        context: Context? = null
    ): UpdateCheckState = parseUpdateResponseJson(
        jsonBody = jsonBody,
        currentVersionName = currentVersionName,
        currentVersionCode = currentVersionCode.toLong(),
        checkedAtMs = checkedAtMs,
        sourceLabel = sourceLabel,
        context = context
    )

    fun parseUpdateResponseJson(
        jsonBody: String,
        currentVersionName: String,
        currentVersionCode: Long,
        checkedAtMs: Long = System.currentTimeMillis(),
        sourceLabel: String = "",
        context: Context? = null
    ): UpdateCheckState {
        return try {
            val json = JSONObject(jsonBody)
            val remoteCode = json.optLong("versionCode", 0L)
            val remoteName = normalizeVersionTag(json.optString("versionName", ""))
            if (remoteName.isEmpty() && remoteCode <= 0L) {
                return UpdateCheckState.Error("Invalid update metadata.", checkedAtMs)
            }
            val effectiveRemoteName = remoteName.ifBlank { currentVersionName }

            val rawShareArticle = json.optString("shareArticle", "").trim()
            if (context != null && rawShareArticle.isNotEmpty()) {
                val templateVer = if (remoteCode > 0L) remoteCode.toInt() else BuildConfig.VERSION_CODE
                StudioPreferences.saveCachedShareArticleTemplate(context, rawShareArticle, templateVer)
            }

            val rawApkUrl = json.optString("apkUrl", "").trim()
            val rawPageUrl = json.optString("pageUrl", "").trim()
            val rawDownloadUrl = json.optString("downloadUrl", "").trim()
            val resolvedDownloadUrl = resolveDownloadUrl(
                rawApkUrl.ifBlank { rawDownloadUrl }.ifBlank { rawPageUrl }
            )
            val resolvedApkUrl = if (rawApkUrl.isNotBlank()) {
                resolveDownloadUrl(rawApkUrl)
            } else if (isDirectApkUrl(resolvedDownloadUrl)) {
                resolvedDownloadUrl
            } else {
                ""
            }
            val notes = json.optString("changelog", "").trim()
                .ifBlank { json.optString("releaseNotes", "").trim() }
                .ifBlank { "Bug fixes and accessibility improvements." }

            if (isRemoteVersionNewer(currentVersionName, currentVersionCode, effectiveRemoteName, remoteCode)) {
                UpdateCheckState.UpdateAvailable(
                    currentVersion = currentVersionName,
                    latestVersion = effectiveRemoteName,
                    latestCode = remoteCode.toInt(),
                    downloadUrl = resolvedDownloadUrl,
                    releaseNotes = notes,
                    checkedAtMs = checkedAtMs,
                    sourceLabel = sourceLabel,
                    apkUrl = resolvedApkUrl.ifBlank { resolvedDownloadUrl }
                )
            } else {
                UpdateCheckState.UpToDate(
                    currentVersion = currentVersionName,
                    latestVersion = effectiveRemoteName,
                    checkedAtMs = checkedAtMs,
                    sourceLabel = sourceLabel
                )
            }
        } catch (t: Throwable) {
            UpdateCheckState.Error(t.localizedMessage ?: "Failed to parse update metadata.", checkedAtMs)
        }
    }

    fun extractGitHubVersionJsonAssetUrl(releaseJson: String): String? {
        return try {
            val root = JSONObject(releaseJson)
            val assets = root.optJSONArray("assets") ?: return null
            for (i in 0 until assets.length()) {
                val asset = assets.optJSONObject(i) ?: continue
                val name = asset.optString("name", "")
                if (name.equals("version.json", ignoreCase = true)) {
                    val url = asset.optString("browser_download_url", "").trim()
                    if (url.isNotEmpty()) return resolveDownloadUrl(url)
                }
            }
            null
        } catch (_: Throwable) {
            null
        }
    }

    fun extractGitHubReleaseApkUrl(releaseJson: String): String? {
        return try {
            val root = JSONObject(releaseJson)
            val assets = root.optJSONArray("assets") ?: return null
            for (i in 0 until assets.length()) {
                val asset = assets.optJSONObject(i) ?: continue
                val name = asset.optString("name", "")
                val url = asset.optString("browser_download_url", "").trim()
                if ((name.endsWith(".apk", ignoreCase = true) || url.endsWith(".apk", ignoreCase = true)) &&
                    url.isNotEmpty()
                ) {
                    return resolveDownloadUrl(url)
                }
            }
            null
        } catch (_: Throwable) {
            null
        }
    }

    fun parseGitHubReleaseJson(
        jsonBody: String,
        currentVersionName: String,
        currentVersionCode: Int,
        checkedAtMs: Long = System.currentTimeMillis()
    ): UpdateCheckState = parseGitHubReleaseJson(
        jsonBody = jsonBody,
        currentVersionName = currentVersionName,
        currentVersionCode = currentVersionCode.toLong(),
        checkedAtMs = checkedAtMs
    )

    fun parseGitHubReleaseJson(
        jsonBody: String,
        currentVersionName: String,
        currentVersionCode: Long,
        checkedAtMs: Long = System.currentTimeMillis()
    ): UpdateCheckState {
        return try {
            val root = JSONObject(jsonBody)
            val tagRaw = root.optString("tag_name", "").trim()
            val nameRaw = root.optString("name", "").trim()
            val remoteVersion = normalizeVersionTag(tagRaw.ifBlank { nameRaw })
            if (remoteVersion.isEmpty()) {
                return UpdateCheckState.Error("Release tag missing in GitHub response.", checkedAtMs)
            }
            val body = root.optString("body", "").trim()
                .ifBlank { "New GitHub release available (v$remoteVersion)." }
            val htmlUrl = root.optString("html_url", "").trim()
            val apkAssetUrl = extractGitHubReleaseApkUrl(jsonBody)
            val downloadUrl = if (htmlUrl.isNotEmpty()) {
                resolveDownloadUrl(htmlUrl)
            } else {
                apkAssetUrl ?: DEFAULT_DOWNLOAD_PAGE_URL
            }

            if (isRemoteVersionNewer(currentVersionName, currentVersionCode, remoteVersion, 0L)) {
                UpdateCheckState.UpdateAvailable(
                    currentVersion = currentVersionName,
                    latestVersion = remoteVersion,
                    latestCode = 0,
                    downloadUrl = downloadUrl,
                    releaseNotes = body,
                    checkedAtMs = checkedAtMs,
                    sourceLabel = "GitHub Releases",
                    apkUrl = apkAssetUrl ?: downloadUrl
                )
            } else {
                UpdateCheckState.UpToDate(
                    currentVersion = currentVersionName,
                    latestVersion = remoteVersion,
                    checkedAtMs = checkedAtMs,
                    sourceLabel = "GitHub Releases"
                )
            }
        } catch (t: Throwable) {
            UpdateCheckState.Error(t.localizedMessage ?: "Failed to parse GitHub release.", checkedAtMs)
        }
    }

    fun selectBestGitHubUpdateCandidate(
        rawMainState: UpdateCheckState?,
        releaseState: UpdateCheckState?
    ): UpdateCheckState {
        val rawUpdate = rawMainState as? UpdateCheckState.UpdateAvailable
        val relUpdate = releaseState as? UpdateCheckState.UpdateAvailable

        if (rawUpdate != null && relUpdate != null) {
            val releaseIsNewer = isRemoteVersionNewer(
                currentVersionName = rawUpdate.latestVersion,
                currentVersionCode = rawUpdate.latestCode.toLong(),
                remoteVersionName = relUpdate.latestVersion,
                remoteVersionCode = relUpdate.latestCode.toLong()
            )
            return if (releaseIsNewer) {
                relUpdate.copy(
                    apkUrl = relUpdate.apkUrl.ifBlank { rawUpdate.apkUrl },
                    releaseNotes = relUpdate.releaseNotes.ifBlank { rawUpdate.releaseNotes }
                )
            } else {
                rawUpdate.copy(
                    apkUrl = rawUpdate.apkUrl.ifBlank { relUpdate.apkUrl },
                    releaseNotes = rawUpdate.releaseNotes.ifBlank { relUpdate.releaseNotes }
                )
            }
        }
        if (relUpdate != null) return relUpdate
        if (rawUpdate != null) return rawUpdate
        if (releaseState is UpdateCheckState.UpToDate) return releaseState
        if (rawMainState is UpdateCheckState.UpToDate) return rawMainState
        return releaseState ?: rawMainState
            ?: UpdateCheckState.Error("Unable to reach update server.", System.currentTimeMillis())
    }

    private fun fetchUrlString(urlStr: String): String? {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                connectTimeout = 9000
                readTimeout = 9000
                requestMethod = "GET"
                setRequestProperty("Accept", "application/json, application/vnd.github+json")
                setRequestProperty("User-Agent", "AccessibleStudio-Android/${BuildConfig.VERSION_NAME}")
            }
            if (conn.responseCode in 200..299) {
                conn.inputStream.bufferedReader().use { it.readText() }
            } else {
                null
            }
        } catch (_: Throwable) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    suspend fun checkForUpdates(
        context: Context,
        metadataUrl: String = DEFAULT_FALLBACK_METADATA_URL,
        provider: String = StudioPreferences.UPDATE_PROVIDER_AUTO,
        githubOwner: String = "",
        githubRepo: String = "",
        currentVersionName: String = BuildConfig.VERSION_NAME,
        currentVersionCode: Long = BuildConfig.VERSION_CODE.toLong()
    ): UpdateCheckState = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val cfg = loadPublishConfig(context)
        val owner = githubOwner.trim().takeIf { isValidGitHubRepo(it, githubRepo) } ?: cfg.owner.ifBlank { DEFAULT_OWNER }
        val repo = githubRepo.trim().takeIf { isValidGitHubRepo(githubOwner, it) } ?: cfg.repo.ifBlank { DEFAULT_REPO }

        var rawMainState: UpdateCheckState? = null
        var releaseState: UpdateCheckState? = null

        if (isValidGitHubRepo(owner, repo)) {
            val rawUrl = appendCacheBuster(buildGitHubRawVersionUrl(owner, repo), now)
            fetchUrlString(rawUrl)?.let { body ->
                rawMainState = parseUpdateResponseJson(
                    jsonBody = body,
                    currentVersionName = currentVersionName,
                    currentVersionCode = currentVersionCode,
                    checkedAtMs = now,
                    sourceLabel = "GitHub (main)",
                    context = context
                )
            }

            val latestReleaseUrl = buildGitHubLatestReleaseUrl(owner, repo)
            fetchUrlString(latestReleaseUrl)?.let { relBody ->
                val assetVersionUrl = extractGitHubVersionJsonAssetUrl(relBody)
                val assetState = assetVersionUrl?.let { vUrl ->
                    fetchUrlString(appendCacheBuster(vUrl, now))?.let { vBody ->
                        parseUpdateResponseJson(
                            jsonBody = vBody,
                            currentVersionName = currentVersionName,
                            currentVersionCode = currentVersionCode,
                            checkedAtMs = now,
                            sourceLabel = "GitHub Releases",
                            context = context
                        )
                    }
                }
                releaseState = assetState ?: parseGitHubReleaseJson(
                    jsonBody = relBody,
                    currentVersionName = currentVersionName,
                    currentVersionCode = currentVersionCode,
                    checkedAtMs = now
                )
            }
        }

        val githubBest = selectBestGitHubUpdateCandidate(rawMainState, releaseState)
        if (githubBest is UpdateCheckState.UpdateAvailable || githubBest is UpdateCheckState.UpToDate) {
            return@withContext githubBest
        }

        if (provider != StudioPreferences.UPDATE_PROVIDER_GITHUB) {
            val fallback = metadataUrl.trim().ifBlank { cfg.fallbackMetadataUrl }
            if (fallback.isNotEmpty()) {
                fetchUrlString(appendCacheBuster(fallback, now))?.let { body ->
                    val parsed = parseUpdateResponseJson(
                        jsonBody = body,
                        currentVersionName = currentVersionName,
                        currentVersionCode = currentVersionCode,
                        checkedAtMs = now,
                        sourceLabel = "Mirror",
                        context = context
                    )
                    if (parsed !is UpdateCheckState.Error) return@withContext parsed
                }
            }
        }

        UpdateCheckState.Error("Could not check for updates. Check your internet connection and try again.", now)
    }

    suspend fun downloadApkToCache(
        context: Context,
        apkUrl: String,
        versionName: String = "",
        onProgress: (Long, Long) -> Unit = { _, _ -> }
    ): ApkDownloadResult = withContext(Dispatchers.IO) {
        val resolved = resolveDownloadUrl(apkUrl)
        if (!isDirectApkUrl(resolved)) {
            return@withContext ApkDownloadResult.OpenInBrowserFallback(resolved)
        }
        var conn: HttpURLConnection? = null
        try {
            val updatesDir = File(context.cacheDir, "updates").apply { if (!exists()) mkdirs() }
            val safeVer = normalizeVersionTag(versionName).ifBlank { "latest" }
            val targetFile = File(updatesDir, "AccessibleStudio_V$safeVer.apk")
            if (targetFile.exists()) targetFile.delete()

            conn = (URL(resolved).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15000
                readTimeout = 30000
                instanceFollowRedirects = true
                requestMethod = "GET"
                setRequestProperty("User-Agent", "AccessibleStudio-Android/${BuildConfig.VERSION_NAME}")
            }
            val code = conn.responseCode
            if (code == HttpURLConnection.HTTP_NOT_FOUND) {
                return@withContext ApkDownloadResult.Error(
                    "Download failed (HTTP 404): Release APK was not found on GitHub Releases yet. Wait for the release build to finish or tap Open Releases Page."
                )
            }
            if (code !in 200..299) {
                return@withContext ApkDownloadResult.Error("Download failed (HTTP $code). Tap Open Releases Page to download manually.")
            }

            val total = conn.contentLengthLong
            var downloaded = 0L
            conn.inputStream.use { input ->
                FileOutputStream(targetFile).use { output ->
                    val buf = ByteArray(16 * 1024)
                    while (true) {
                        val read = input.read(buf)
                        if (read <= 0) break
                        output.write(buf, 0, read)
                        downloaded += read
                        onProgress(downloaded, total)
                    }
                    output.flush()
                }
            }

            if (!targetFile.exists() || targetFile.length() < 4L) {
                return@withContext ApkDownloadResult.Error("Downloaded APK file is empty or corrupted.")
            }
            val magic = targetFile.inputStream().use { ins ->
                ByteArray(4).also { ins.read(it) }
            }
            if (magic[0] != 0x50.toByte() || magic[1] != 0x4B.toByte()) {
                targetFile.delete()
                return@withContext ApkDownloadResult.OpenInBrowserFallback(resolved)
            }
            ApkDownloadResult.Success(targetFile, resolved)
        } catch (t: Throwable) {
            ApkDownloadResult.Error(t.localizedMessage ?: "Failed to download APK update.")
        } finally {
            conn?.disconnect()
        }
    }

    fun checkPackageInfoCompatibility(
        expectedPackageName: String,
        installedVersionCode: Long,
        installedCertSha256Set: Set<String>,
        downloadedPackageName: String?,
        downloadedVersionCode: Long,
        downloadedCertSha256Set: Set<String>
    ): ApkInstallCompatibility {
        if (downloadedPackageName.isNullOrBlank()) {
            return ApkInstallCompatibility.UnreadableArchive("Could not read APK package details.")
        }
        if (downloadedPackageName != expectedPackageName) {
            return ApkInstallCompatibility.PackageIdMismatch(
                "APK package ID ($downloadedPackageName) does not match installed app ($expectedPackageName)."
            )
        }
        if (installedCertSha256Set.isNotEmpty() &&
            downloadedCertSha256Set.isNotEmpty() &&
            installedCertSha256Set.intersect(downloadedCertSha256Set).isEmpty()
        ) {
            return ApkInstallCompatibility.SignatureConflict(
                "Installed build uses a different signing key. Save this APK to Downloads, uninstall the old build, and then install the new APK."
            )
        }
        if (downloadedVersionCode > 0L && installedVersionCode > 0L && downloadedVersionCode < installedVersionCode) {
            return ApkInstallCompatibility.VersionDowngrade(
                "Downloaded APK version code ($downloadedVersionCode) is older than installed ($installedVersionCode)."
            )
        }
        return ApkInstallCompatibility.Compatible
    }

    internal fun extractCertSha256Set(pkgInfo: PackageInfo?): Set<String> {
        if (pkgInfo == null) return emptySet()
        val collected = mutableListOf<Signature>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            pkgInfo.signingInfo?.let { signingInfo ->
                signingInfo.apkContentsSigners?.let { collected.addAll(it) }
                signingInfo.signingCertificateHistory?.let { collected.addAll(it) }
            }
        }
        @Suppress("DEPRECATION")
        pkgInfo.signatures?.let { collected.addAll(it) }
        if (collected.isEmpty()) return emptySet()
        val md = MessageDigest.getInstance("SHA-256")
        return collected.mapNotNull { sig ->
            runCatching {
                md.digest(sig.toByteArray()).joinToString("") { "%02X".format(it) }
            }.getOrNull()
        }.toSet()
    }

    fun checkDownloadedApkCompatibility(context: Context, apkFile: File): ApkInstallCompatibility {
        if (!apkFile.exists() || apkFile.length() < 4L) {
            return ApkInstallCompatibility.UnreadableArchive("Downloaded APK archive could not be found.")
        }
        return try {
            val pm = context.packageManager
            @Suppress("DEPRECATION")
            val archiveFlags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                PackageManager.GET_SIGNING_CERTIFICATES or PackageManager.GET_SIGNATURES
            } else {
                PackageManager.GET_SIGNATURES
            }
            val archiveInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageArchiveInfo(
                    apkFile.absolutePath,
                    PackageManager.PackageInfoFlags.of(archiveFlags.toLong())
                )
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageArchiveInfo(apkFile.absolutePath, archiveFlags)
            } ?: return ApkInstallCompatibility.UnreadableArchive("Could not parse downloaded APK archive.")

            val installedInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(
                    context.packageName,
                    PackageManager.PackageInfoFlags.of(archiveFlags.toLong())
                )
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(context.packageName, archiveFlags)
            }

            checkPackageInfoCompatibility(
                expectedPackageName = context.packageName,
                installedVersionCode = PackageInfoCompat.getLongVersionCode(installedInfo),
                installedCertSha256Set = extractCertSha256Set(installedInfo),
                downloadedPackageName = archiveInfo.packageName,
                downloadedVersionCode = PackageInfoCompat.getLongVersionCode(archiveInfo),
                downloadedCertSha256Set = extractCertSha256Set(archiveInfo)
            )
        } catch (_: Throwable) {
            ApkInstallCompatibility.Compatible
        }
    }

    fun canInstallUnknownApps(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else {
            true
        }
    }

    fun createManageUnknownAppSourcesIntent(context: Context): Intent {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            )
        } else {
            Intent(Settings.ACTION_SECURITY_SETTINGS)
        }
    }

    fun createInstallApkIntent(context: Context, apkFile: File): Intent {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile
        )
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun installDownloadedApk(context: Context, apkFile: File): Boolean {
        return runCatching {
            context.startActivity(createInstallApkIntent(context, apkFile))
            true
        }.getOrDefault(false)
    }

    fun saveApkToDownloads(
        context: Context,
        apkFile: File,
        targetName: String = apkFile.name.ifBlank { "AccessibleStudio_V${BuildConfig.VERSION_NAME}.apk" }
    ): String? {
        if (!apkFile.exists()) return null
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, targetName)
                    put(MediaStore.Downloads.MIME_TYPE, "application/vnd.android.package-archive")
                    put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                if (uri != null) {
                    try {
                        resolver.openOutputStream(uri)?.use { out ->
                            apkFile.inputStream().use { inp -> inp.copyTo(out) }
                        }
                        values.clear()
                        values.put(MediaStore.Downloads.IS_PENDING, 0)
                        resolver.update(uri, values, null, null)
                        return "Downloads/$targetName"
                    } catch (t: Throwable) {
                        resolver.delete(uri, null, null)
                        throw t
                    }
                }
            }
            @Suppress("DEPRECATION")
            val downloadsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            if (!downloadsDir.exists()) downloadsDir.mkdirs()
            val dest = File(downloadsDir, targetName)
            apkFile.copyTo(dest, overwrite = true)
            dest.absolutePath
        } catch (_: Throwable) {
            null
        }
    }

    fun createUninstallCurrentAppIntent(context: Context): Intent {
        return Intent(Intent.ACTION_DELETE, Uri.parse("package:${context.packageName}")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun uninstallCurrentApp(context: Context): Boolean {
        return runCatching {
            context.startActivity(createUninstallCurrentAppIntent(context))
            true
        }.getOrElse {
            openAppInfoForUninstall(context)
        }
    }

    fun createAppDetailsSettingsIntent(context: Context): Intent {
        return Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.parse("package:${context.packageName}")
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun openAppInfoForUninstall(context: Context): Boolean {
        return runCatching {
            context.startActivity(createAppDetailsSettingsIntent(context))
            true
        }.getOrDefault(false)
    }

    fun openUpdateDownload(context: Context, url: String): Boolean {
        val safeUrl = resolveDownloadUrl(url)
        return runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(safeUrl)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    fun resolveShareableApkUrl(context: Context, state: UpdateCheckState): String {
        if (state is UpdateCheckState.UpdateAvailable) {
            val candidate = state.apkUrl.ifBlank { state.downloadUrl }
            if (isDirectApkUrl(candidate)) return resolveDownloadUrl(candidate)
        }
        val cfg = loadPublishConfig(context)
        val installed = getInstalledAppInfo(context)
        val targetVersion = (state as? UpdateCheckState.UpdateAvailable)?.latestVersion
            ?.takeIf { it.isNotBlank() }
            ?: installed.versionName
        return buildDirectApkDownloadUrl(
            owner = cfg.owner.ifBlank { DEFAULT_OWNER },
            repo = cfg.repo.ifBlank { DEFAULT_REPO },
            versionName = targetVersion
        )
    }

    private fun buildWhatsNewSection(cleanVersion: String): String = buildString {
        appendLine("What's New in Accessible Studio (v$cleanVersion) / नया क्या है:")
        appendLine("• Unified Multi-Track Timeline Hub: Edit Video, Original Audio, Narration Voice, Background Music (with Repeat Loop & Auto-Ducking), and Sound Effects directly on the visual 5-track hub with grouped tool shortcuts and automatic hub return after Queue Edits -> Apply to All -> Quality Export.")
        appendLine("• Smart Zoom, Cue Play/Pause & Direct Entry: Zoom In/Out announces zoom level, window span, active step size, and cursor time via TalkBack without auto-playing; Cue Points includes Play/Pause with Previous/Next Cue and Drop Marker; direct entry opens Trim, Mix, Voiceover, Splitter, Silence Trimmer, and Effects cleanly.")
        append("• Per-Effect Target Range, Bounded Memory & 20 Pro DSP Buttons: Effects process the marked Start–End range or full track with Noise Profile learning and 20 Pro Mastering/Vocal DSP tools, alongside bounded-memory media mixing, responsive TalkBack buttons, and Share APK with a direct GitHub APK download link.")
    }

    private fun buildBottomLinksSection(cleanVersion: String, apkUrl: String): String = buildString {
        appendLine("📥 Download Link (Accessible Studio v$cleanVersion):")
        append("• Download Accessible Studio v$cleanVersion (GitHub APK): $apkUrl")
    }

    fun buildShareApkArticleText(
        apkUrl: String,
        versionName: String,
        customArticleTemplate: String? = null
    ): String {
        val cleanVersion = normalizeVersionTag(versionName).ifBlank { BuildConfig.VERSION_NAME }
        val resolvedInputUrl = resolveDownloadUrl(apkUrl)
        val cleanApkUrl = if (isDirectApkUrl(resolvedInputUrl) && !resolvedInputUrl.contains("releases/latest", ignoreCase = true)) {
            resolvedInputUrl
        } else {
            buildDirectApkDownloadUrl(versionName = cleanVersion)
        }

        if (!customArticleTemplate.isNullOrBlank()) {
            val strippedLines = customArticleTemplate
                .replace("{{VERSION}}", cleanVersion)
                .lines()
                .filterNot { line ->
                    line.contains("{{APK_URL}}") ||
                        line.contains("{{RELEASES_URL}}") ||
                        line.contains("{{WHATSAPP_URL}}") ||
                        line.contains("releases/latest", ignoreCase = true) ||
                        line.contains("/releases/download/", ignoreCase = true) ||
                        line.contains(WHATSAPP_INVITE_URL) ||
                        line.contains("chat.whatsapp.com", ignoreCase = true) ||
                        line.contains("whatsapp", ignoreCase = true) ||
                        line.contains("Download & Community Links", ignoreCase = true) ||
                        line.contains("Download Link (Accessible Studio", ignoreCase = true) ||
                        line.contains("Direct Android APK Download", ignoreCase = true) ||
                        line.contains("Download Accessible Studio", ignoreCase = true) ||
                        line.contains("Join Our WhatsApp Group", ignoreCase = true)
                }
            val cleanedBody = strippedLines.joinToString("\n").trim()
            val hasWhatsNew = cleanedBody.contains("What's New in Accessible Studio (v$cleanVersion)")
            val sb = StringBuilder()
            if (cleanedBody.isNotEmpty()) {
                sb.appendLine(cleanedBody)
            }
            if (!hasWhatsNew) {
                if (sb.isNotEmpty()) sb.appendLine()
                sb.appendLine(buildWhatsNewSection(cleanVersion))
            }
            if (sb.isNotEmpty()) sb.appendLine()
            sb.append(buildBottomLinksSection(cleanVersion, cleanApkUrl))
            return sb.toString().trim()
        }

        return buildString {
            appendLine("Bridging the Accessibility Gap in Mobile Media Production: Inside Accessible Studio (v$cleanVersion)")
            appendLine("A completely free, 100% offline audio and video workstation engineered for blind, low-vision, and sighted creators alike.")
            appendLine()
            appendLine("Most mainstream media editors rely on complex visual timelines, tiny touch targets, ads, and cloud paywalls. Accessible Studio (v$cleanVersion) changes that paradigm natively for Android—putting TalkBack, low-vision, and tactile navigation first without sacrificing speed or studio power.")
            appendLine()
            appendLine("Designed for Every Creator: Accessibility Without Compromise")
            appendLine("• TalkBack & Screen-Reader First: Descriptive announcements, zoom & step feedback, and dedicated Preview controls around your cursor.")
            appendLine("• High-Contrast OLED Visuals: High-contrast black-and-neon theme with oversized 48dp+ touch targets.")
            appendLine("• Tactile Haptic Feedback: Subtle vibration cues confirm markers, zoom steps, and edits.")
            appendLine()
            appendLine("A Complete Multi-Track Audio Workstation in Your Pocket")
            appendLine("• Clean Capture & Multi-Tab Workflow: Anti-crackle voice recording with Recording Settings and multi-project tabs.")
            appendLine("• Precision Editing & Mixing: Non-destructive Trim, Multi Trim, Delete Part, Splitter, Auto Splitter, Join/Merge, Silence Trimmer, Cut/Copy/Mute/Paste, Audio Mixer, Format Converter, and Voice Over with Repeat Loop & Auto-Ducking.")
            appendLine("• Custom Scrubbing & Playback: Configure Rewind/Forward Speed (0.25x–8.0x) and Playback Speed inside Settings while keeping Play Selection, Loop Selection, Start, and End outside.")
            appendLine("• 20 Pro Mastering & Vocal DSP Effects: Individual buttons for Parametric EQ, Multiband EQ, Dynamic EQ, De-Esser, Compressor, Noise Gate, Spectral Noise Reduction (with separate Noise Profile capture), Multiband Compressor, Mastering Limiter, Maximizer, Transient Shaper, Delay, Convolution Reverb, Pitch Correction, Pitch Shifter, Vocal Harmonizer, Vocal Doubler, Stereo Imager, Analog Saturation, and Harmonic Exciter, plus presets and effect chains.")
            appendLine()
            appendLine("Full-Featured Video Editing Made Accessible")
            appendLine("Beyond audio, version $cleanVersion houses a unified Multi-Track Timeline Hub with visual 5-track lanes, single-purpose tools for Video Trimmer, Non-Destructive Cutter, Video Merger, Slideshow Creator, Color Filters & VFX, Snapshot & Glimpse, Repeat Loop music + Auto-Ducking narration layering, queue edits, and single-file MP4 export.")
            appendLine()
            appendLine("100% Offline, Private, and Friction-Free")
            appendLine("100% free, ad-free, and tracker-free. All processing and exporting run locally on your Android device cleanly into Music/Audio Studio/ (WAV, MP3, FLAC, M4A) and Movies/Accessible Studio/ (MP4).")
            appendLine()
            appendLine("खास बात (Hindi Summary)")
            appendLine("Accessible Studio बिना इंटरनेट 100% ऑफ़लाइन काम करता है और TalkBack व टच दोनों के लिए बना है — इसमें ऑडियो रिकॉर्डिंग, बिना auto-play के Zoom व Preview, Multi Trim/Split/Merge, 20 प्रो मास्टरिंग व वोकल DSP इफ़ेक्ट्स (Start–End या Full Track), Settings स्पीड बटन और पूरा Unified Multi-Track Video Studio एक ही ऐप में मिलता है।")
            appendLine()
            appendLine(buildWhatsNewSection(cleanVersion))
            appendLine()
            append(buildBottomLinksSection(cleanVersion, cleanApkUrl))
        }
    }

    fun createShareApkLinkIntent(
        apkUrl: String,
        versionName: String,
        customArticleTemplate: String? = null
    ): Intent {
        val cleanVersion = normalizeVersionTag(versionName).ifBlank { BuildConfig.VERSION_NAME }
        val articleText = buildShareApkArticleText(apkUrl, cleanVersion, customArticleTemplate)
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "Accessible Studio v$cleanVersion (Android APK)")
            putExtra(Intent.EXTRA_TEXT, articleText)
        }
        return Intent.createChooser(sendIntent, "Share Accessible Studio v$cleanVersion")
    }

    fun shareApkDirectLink(context: Context, url: String, targetVersion: String): Boolean {
        return runCatching {
            val cachedTemplate = StudioPreferences.getCachedShareArticleTemplate(context)
            val chooser = createShareApkLinkIntent(url, targetVersion, cachedTemplate).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
            true
        }.getOrDefault(false)
    }

    fun formatCheckedTime(checkedAtMs: Long): String {
        if (checkedAtMs <= 0L) return ""
        val diffMs = (System.currentTimeMillis() - checkedAtMs).coerceAtLeast(0L)
        val mins = diffMs / 60_000L
        return when {
            mins < 1L -> "Just now"
            mins == 1L -> "1 minute ago"
            mins < 60L -> "$mins minutes ago"
            else -> SimpleDateFormat("MMM d, h:mm a", Locale.getDefault()).format(Date(checkedAtMs))
        }
    }
}
