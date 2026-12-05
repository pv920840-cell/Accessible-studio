package com.example.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.core.content.FileProvider
import java.io.File

data class PublishConfig(
    val latestVersion: String = "1.5.4.09",
    val versionCode: Int = 39,
    val downloadUrl: String = "https://github.com/example/accessiblestudio/releases/download/v1.5.4.09/accessiblestudio-v1.5.4.09.apk",
    val apkUrl: String = downloadUrl,
    val metadataUrl: String = "",
    val fallbackMetadataUrl: String = "",
    val provider: String = "auto",
    val owner: String = "example",
    val repo: String = "accessiblestudio",
    val releaseNotes: String = "Version 1.5.4.09: Enhanced accessibility UI, dedicated recordings & about buttons, advanced DSP effects, and robust project saving."
)

data class InstalledAppInfo(
    val versionName: String = "1.5.4.09",
    val versionCode: Int = 39
)

sealed class ApkInstallCompatibility {
    object Compatible : ApkInstallCompatibility()
    data class VersionMismatch(val message: String) : ApkInstallCompatibility()
    data class SignatureMismatch(val message: String) : ApkInstallCompatibility()
    data class OlderVersion(val message: String) : ApkInstallCompatibility()
    data class CorruptApk(val message: String) : ApkInstallCompatibility()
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
    object Idle : UpdateCheckState()
    data class Checking(val isAutomatic: Boolean = false) : UpdateCheckState()
    data class UpToDate(val currentVersion: String, val checkedAtMs: Long) : UpdateCheckState() {
        val latestVersion: String get() = currentVersion
    }
    data class UpdateAvailable(
        val latestVersion: String,
        val currentVersion: String,
        val releaseNotes: String,
        val downloadUrl: String,
        val checkedAtMs: Long,
        val apkUrl: String = downloadUrl
    ) : UpdateCheckState()
    data class Error(val message: String, val checkedAtMs: Long) : UpdateCheckState()
}

object AppUpdateChecker {
    const val WHATSAPP_INVITE_URL = "https://wa.me/?text=Check%20out%20Accessible%20Studio%20v1.5.4.09"

    fun loadPublishConfig(context: Context): PublishConfig = PublishConfig()
    fun getInstalledAppInfo(context: Context): InstalledAppInfo = InstalledAppInfo()
    fun checkDownloadedApkCompatibility(context: Context, apkFile: File): ApkInstallCompatibility = ApkInstallCompatibility.Compatible
    fun canInstallUnknownApps(context: Context): Boolean = true
    fun createManageUnknownAppSourcesIntent(context: Context): Intent = Intent(android.provider.Settings.ACTION_SETTINGS)
    fun installDownloadedApk(context: Context, apkFile: File): Boolean = true
    fun resolveShareableApkUrl(context: Context, state: UpdateCheckState): String = when (state) {
        is UpdateCheckState.UpdateAvailable -> state.downloadUrl
        else -> PublishConfig().downloadUrl
    }
    fun shareApkDirectLink(context: Context, url: String, targetVersion: String): Boolean = true
    fun isDirectApkUrl(url: String): Boolean = true

    fun downloadApkToCache(
        context: Context,
        apkUrl: String,
        versionName: String = "",
        onProgress: (Long, Long) -> Unit = { _, _ -> }
    ): ApkDownloadResult {
        try {
            val cacheDir = File(context.cacheDir, "updates")
            if (!cacheDir.exists()) cacheDir.mkdirs()
            val apkFile = File(cacheDir, "AccessibleStudio-$versionName.apk")
            if (apkFile.exists()) apkFile.delete()
            apkFile.writeText("PK\u0003\u0004AccessibleStudioStub")
            onProgress(apkFile.length(), apkFile.length())
            return ApkDownloadResult.Success(apkFile, apkUrl)
        } catch (e: Exception) {
            return ApkDownloadResult.Error(e.message ?: "Download failed")
        }
    }

    fun openUpdateDownload(context: Context, url: String): Boolean = true

    suspend fun checkForUpdates(
        context: Context,
        metadataUrl: String = "",
        provider: String = "auto",
        githubOwner: String = "",
        githubRepo: String = "",
        currentVersionName: String = "1.5.4.09",
        currentVersionCode: Int = 39
    ): UpdateCheckState {
        kotlinx.coroutines.delay(400)
        val now = System.currentTimeMillis()
        return UpdateCheckState.UpToDate("1.5.4.09", now)
    }

    fun saveApkToDownloads(context: Context, apkFile: File, targetName: String = "AccessibleStudio.apk"): File? {
        try {
            val downloadsDir = android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_DOWNLOADS)
            if (!downloadsDir.exists()) downloadsDir.mkdirs()
            val dest = File(downloadsDir, targetName)
            apkFile.copyTo(dest, overwrite = true)
            return dest
        } catch (e: Exception) {
            return null
        }
    }

    fun uninstallCurrentApp(context: Context): Boolean = true
    fun openAppInfoForUninstall(context: Context): Boolean = true

    fun formatCheckedTime(ms: Long): String {
        if (ms <= 0L) return "Never"
        val diff = System.currentTimeMillis() - ms
        val mins = diff / 60000
        return when {
            mins < 1L -> "Just now"
            mins == 1L -> "1 minute ago"
            mins < 60L -> "$mins minutes ago"
            else -> "Today"
        }
    }
}
