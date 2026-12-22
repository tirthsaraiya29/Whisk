package com.whisk.data.update

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.whisk.BuildConfig
import com.whisk.data.local.PreferencesManager
import com.whisk.data.model.GitHubReleaseInfo
import com.whisk.util.SemVerUtils
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.CertificatePinner
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

sealed interface UpdateStatus {
    object Idle : UpdateStatus
    object Checking : UpdateStatus
    object UpToDate : UpdateStatus
    data class UpdateAvailable(val releaseInfo: GitHubReleaseInfo) : UpdateStatus
    data class Downloading(
        val releaseInfo: GitHubReleaseInfo,
        val progress: Float,
        val bytesDownloaded: Long,
        val totalBytes: Long,
    ) : UpdateStatus
    data class NeedsInstallPermission(
        val releaseInfo: GitHubReleaseInfo,
        val apkFile: File,
    ) : UpdateStatus
    data class ReadyToInstall(
        val releaseInfo: GitHubReleaseInfo,
        val apkFile: File,
    ) : UpdateStatus
    data class Error(val message: String) : UpdateStatus
}

class AppUpdateManager(
    private val context: Context,
    private val preferencesManager: PreferencesManager,
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .certificatePinner(
            CertificatePinner.Builder()
                .add(
                    "api.github.com",
                    "sha256/P5437A6f5e2OnunPOzNhRV2iWeOE1XGTN9xskQ53yTk=",
                    "sha256/ZSagvDzjltLkewXEBuDxIzpW/dpVw1Juvvmd0hhkzdY=",
                    "sha256/sLVjNUaFYfW7n6EtgBeEpjOlcnBdNPMrZDRF36iwBdE="
                )
                .build()
        )
        .build(),
) {

    private val _updateStatus = MutableStateFlow<UpdateStatus>(UpdateStatus.Idle)
    val updateStatus: StateFlow<UpdateStatus> = _updateStatus.asStateFlow()

    private var downloadJob: Job? = null

    suspend fun checkForUpdates(isManualCheck: Boolean = false) {
        withContext(Dispatchers.IO) {
            if (_updateStatus.value is UpdateStatus.Checking || _updateStatus.value is UpdateStatus.Downloading) {
                return@withContext
            }

            _updateStatus.value = UpdateStatus.Checking

            try {
                val token = preferencesManager.githubToken.first().takeIf { it.isNotBlank() }
                val skippedVersion = preferencesManager.skippedUpdateVersion.first()

                val requestBuilder = Request.Builder()
                    .url("https://api.github.com/repos/tirthsaraiya29/Whisk/releases/latest")
                    .header("Accept", "application/vnd.github+json")

                if (!token.isNullOrBlank()) {
                    requestBuilder.header("Authorization", "Bearer $token")
                }

                val response = client.newCall(requestBuilder.build()).execute()
                if (!response.isSuccessful) {
                    val errMsg = "GitHub API error (${response.code})"
                    _updateStatus.value = if (isManualCheck) UpdateStatus.Error(errMsg) else UpdateStatus.Idle
                    return@withContext
                }

                val bodyStr = response.body.string()
                val releaseInfo = GitHubReleaseInfo.parseFromJson(bodyStr)

                preferencesManager.setLastUpdateCheckTime(System.currentTimeMillis())

                val currentVersion = BuildConfig.VERSION_NAME
                val isAvailable = SemVerUtils.isUpdateAvailable(releaseInfo.versionName, currentVersion)

                if (isAvailable) {
                    if (!isManualCheck && releaseInfo.tagName == skippedVersion) {
                        _updateStatus.value = UpdateStatus.Idle
                    } else {
                        _updateStatus.value = UpdateStatus.UpdateAvailable(releaseInfo)
                    }
                } else {
                    _updateStatus.value = if (isManualCheck) UpdateStatus.UpToDate else UpdateStatus.Idle
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _updateStatus.value = if (isManualCheck) UpdateStatus.Error(e.message ?: "Failed to check for updates") else UpdateStatus.Idle
            }
        }
    }

    fun startDownload(scope: CoroutineScope, releaseInfo: GitHubReleaseInfo) {
        val downloadUrl = releaseInfo.apkDownloadUrl
        if (downloadUrl.isNullOrBlank()) {
            _updateStatus.value = UpdateStatus.Error("No APK asset found in latest release")
            return
        }

        downloadJob?.cancel()
        downloadJob = scope.launch(Dispatchers.IO) {
            _updateStatus.value = UpdateStatus.Downloading(
                releaseInfo = releaseInfo,
                progress = 0f,
                bytesDownloaded = 0L,
                totalBytes = releaseInfo.apkSize,
            )

            val updatesDir = File(context.cacheDir, "updates")
            if (!updatesDir.exists()) {
                updatesDir.mkdirs()
            }

            // Clear old update files
            updatesDir.listFiles()?.forEach { it.delete() }

            if (releaseInfo.apkSize > 0 && updatesDir.usableSpace < releaseInfo.apkSize + 10 * 1024 * 1024) {
                _updateStatus.value = UpdateStatus.Error("Insufficient storage space for download")
                return@launch
            }

            val partFile = File(updatesDir, "${releaseInfo.apkFileName}.part")
            val targetApkFile = File(updatesDir, releaseInfo.apkFileName)

            try {
                // Request to CDN download URL (no auth header needed for public release asset)
                val request = Request.Builder().url(downloadUrl).build()
                val response = client.newCall(request).execute()

                if (!response.isSuccessful) {
                    _updateStatus.value = UpdateStatus.Error("Failed to download update (${response.code})")
                    return@launch
                }

                val responseBody = response.body
                val totalBytes = if (responseBody.contentLength() > 0) responseBody.contentLength() else releaseInfo.apkSize

                val digest = MessageDigest.getInstance("SHA-256")
                val inputStream = responseBody.byteStream()
                val outputStream = FileOutputStream(partFile)

                val buffer = ByteArray(8192)
                var bytesDownloaded = 0L
                var read: Int

                while (inputStream.read(buffer).also { read = it } != -1) {
                    ensureActive()
                    outputStream.write(buffer, 0, read)
                    digest.update(buffer, 0, read)
                    bytesDownloaded += read

                    val progress = if (totalBytes > 0) (bytesDownloaded.toFloat() / totalBytes.toFloat()) else 0f
                    _updateStatus.value = UpdateStatus.Downloading(
                        releaseInfo = releaseInfo,
                        progress = progress.coerceIn(0f, 1f),
                        bytesDownloaded = bytesDownloaded,
                        totalBytes = totalBytes,
                    )
                }

                outputStream.flush()
                outputStream.close()
                inputStream.close()

                // 1. Verify SHA-256 Checksum if available
                val calculatedHash = digest.digest().joinToString("") { "%02x".format(it) }
                if (!releaseInfo.sha256Hash.isNullOrBlank()) {
                    if (!calculatedHash.equals(releaseInfo.sha256Hash, ignoreCase = true)) {
                        partFile.delete()
                        _updateStatus.value = UpdateStatus.Error("Checksum verification failed! Corrupted or tampered APK.")
                        return@launch
                    }
                }

                // 2. Validate downloaded APK using PackageManager
                val archiveInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    context.packageManager.getPackageArchiveInfo(
                        partFile.absolutePath,
                        PackageManager.PackageInfoFlags.of(0)
                    )
                } else {
                    @Suppress("DEPRECATION")
                    context.packageManager.getPackageArchiveInfo(partFile.absolutePath, 0)
                }

                if (archiveInfo == null || archiveInfo.packageName != context.packageName) {
                    partFile.delete()
                    _updateStatus.value = UpdateStatus.Error("Downloaded file is not a valid APK for ${context.packageName}")
                    return@launch
                }

                // Rename .part -> .apk
                if (partFile.exists()) {
                    partFile.renameTo(targetApkFile)
                }

                if (!targetApkFile.exists()) {
                    _updateStatus.value = UpdateStatus.Error("Failed to save APK file")
                    return@launch
                }

                checkPermissionAndPromptInstall(releaseInfo, targetApkFile)
            } catch (e: Exception) {
                if (partFile.exists()) partFile.delete()
                if (targetApkFile.exists()) targetApkFile.delete()
                if (e is CancellationException) {
                    _updateStatus.value = UpdateStatus.Idle
                    throw e
                }
                _updateStatus.value = UpdateStatus.Error(e.message ?: "Download failed")
            }
        }
    }

    fun checkPermissionAndPromptInstall(releaseInfo: GitHubReleaseInfo, apkFile: File) {
        if (!context.packageManager.canRequestPackageInstalls()) {
            _updateStatus.value = UpdateStatus.NeedsInstallPermission(releaseInfo, apkFile)
        } else {
            _updateStatus.value = UpdateStatus.ReadyToInstall(releaseInfo, apkFile)
            launchInstaller(apkFile)
        }
    }

    fun launchInstaller(apkFile: File) {
        try {
            val authority = "${context.packageName}.fileprovider"
            val apkUri = FileProvider.getUriForFile(context, authority, apkFile)

            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(apkUri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (e: Exception) {
            _updateStatus.value = UpdateStatus.Error("Failed to launch system installer: ${e.message}")
        }
    }

    fun openUnknownAppsSettings() {
        try {
            val intent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (e: Exception) {
            _updateStatus.value = UpdateStatus.Error("Could not open Settings: ${e.message}")
        }
    }

    fun onResumeCheckPermission() {
        val current = _updateStatus.value
        if (current is UpdateStatus.NeedsInstallPermission) {
            if (context.packageManager.canRequestPackageInstalls()) {
                _updateStatus.value = UpdateStatus.ReadyToInstall(current.releaseInfo, current.apkFile)
                launchInstaller(current.apkFile)
            }
        }
    }

    fun skipVersion(scope: CoroutineScope, tagName: String) {
        scope.launch {
            preferencesManager.setSkippedUpdateVersion(tagName)
            _updateStatus.value = UpdateStatus.Idle
        }
    }

    fun cancelDownload() {
        downloadJob?.cancel()
        downloadJob = null
        _updateStatus.value = UpdateStatus.Idle
    }

    fun dismissUpdate() {
        _updateStatus.value = UpdateStatus.Idle
    }
}
