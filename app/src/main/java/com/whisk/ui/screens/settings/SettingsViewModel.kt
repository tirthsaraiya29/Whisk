package com.whisk.ui.screens.settings

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.whisk.BuildConfig
import com.whisk.data.local.PreferencesManager
import com.whisk.data.model.GitHubReleaseInfo
import com.whisk.data.rag.embedding.EmbeddingModelManager
import com.whisk.data.rag.embedding.EmbeddingModelStatus
import com.whisk.data.rag.indexer.DocumentIndexer
import com.whisk.data.rag.indexer.IndexingProgress
import com.whisk.data.repository.ExportImportRepository
import com.whisk.data.update.AppUpdateManager
import com.whisk.data.update.UpdateStatus
import com.whisk.domain.model.AiConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File
import java.io.OutputStream

data class SettingsUiState(
    val themeMode: String = "SYSTEM",
    val aiConfig: AiConfig = AiConfig(),
    val githubToken: String = "",
    val isExporting: Boolean = false,
    val importResultText: String? = null,
    val indexingProgress: IndexingProgress = IndexingProgress(),
    val embeddingStatus: EmbeddingModelStatus = EmbeddingModelStatus(),
    val autoCheckUpdates: Boolean = true,
    val updateStatus: UpdateStatus = UpdateStatus.Idle,
    val currentVersion: String = BuildConfig.VERSION_NAME,
)

class SettingsViewModel(
    private val preferencesManager: PreferencesManager,
    private val exportImportRepository: ExportImportRepository,
    private val documentIndexer: DocumentIndexer? = null,
    private val embeddingModelManager: EmbeddingModelManager? = null,
    private val appUpdateManager: AppUpdateManager? = null,
) : ViewModel() {

    private val dummyProgress = MutableStateFlow(IndexingProgress())
    private val dummyEmbedding = MutableStateFlow(EmbeddingModelStatus())
    private val dummyUpdateStatus = MutableStateFlow<UpdateStatus>(UpdateStatus.Idle)

    val uiState: StateFlow<SettingsUiState> = combine(
        combine(
            preferencesManager.themeMode,
            preferencesManager.aiConfig,
            preferencesManager.githubToken,
            preferencesManager.autoCheckUpdates,
        ) { theme, aiConfig, ghToken, autoCheck ->
            Quadruple(theme, aiConfig, ghToken, autoCheck)
        },
        combine(
            documentIndexer?.progress ?: dummyProgress,
            embeddingModelManager?.status ?: dummyEmbedding,
            appUpdateManager?.updateStatus ?: dummyUpdateStatus,
        ) { progress, embeddingStatus, updateStatus ->
            Triple(progress, embeddingStatus, updateStatus)
        },
    ) { (theme, aiConfig, ghToken, autoCheck), (progress, embeddingStatus, updateStatus) ->
        SettingsUiState(
            themeMode = theme,
            aiConfig = aiConfig,
            githubToken = ghToken,
            indexingProgress = progress,
            embeddingStatus = embeddingStatus,
            autoCheckUpdates = autoCheck,
            updateStatus = updateStatus,
            currentVersion = BuildConfig.VERSION_NAME,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), SettingsUiState())

    fun indexWorkspace(forceReindex: Boolean = false) {
        viewModelScope.launch {
            documentIndexer?.indexWorkspace(forceReindex = forceReindex)
        }
    }

    fun clearRagIndex() {
        viewModelScope.launch {
            documentIndexer?.clearIndex()
        }
    }

    fun setThemeMode(mode: String) {
        viewModelScope.launch {
            preferencesManager.setThemeMode(mode)
        }
    }

    fun saveAiConfig(config: AiConfig) {
        viewModelScope.launch {
            preferencesManager.saveAiConfig(config)
        }
    }

    fun saveGitHubToken(token: String) {
        viewModelScope.launch {
            preferencesManager.saveGitHubConfig(token, "")
        }
    }

    fun resetOnboarding() {
        viewModelScope.launch {
            preferencesManager.resetOnboarding()
        }
    }

    fun exportVault(outputStream: OutputStream) {
        viewModelScope.launch {
            exportImportRepository.exportVaultToZip(outputStream)
        }
    }

    fun importVault(uri: Uri, onComplete: (Int) -> Unit) {
        viewModelScope.launch {
            val count = exportImportRepository.importVaultFromZip(uri)
            onComplete(count)
        }
    }

    fun checkForUpdates() {
        viewModelScope.launch {
            appUpdateManager?.checkForUpdates(isManualCheck = true)
        }
    }

    fun setAutoCheckUpdates(enabled: Boolean) {
        viewModelScope.launch {
            preferencesManager.setAutoCheckUpdates(enabled)
        }
    }

    fun startDownload(releaseInfo: GitHubReleaseInfo) {
        appUpdateManager?.startDownload(viewModelScope, releaseInfo)
    }

    fun cancelDownload() {
        appUpdateManager?.cancelDownload()
    }

    fun skipVersion(tagName: String) {
        appUpdateManager?.skipVersion(viewModelScope, tagName)
    }

    fun dismissUpdate() {
        appUpdateManager?.dismissUpdate()
    }

    fun openUnknownAppsSettings() {
        appUpdateManager?.openUnknownAppsSettings()
    }

    fun launchInstaller(apkFile: File) {
        appUpdateManager?.launchInstaller(apkFile)
    }

    fun onResumeCheckPermission() {
        appUpdateManager?.onResumeCheckPermission()
    }
}

private data class Quadruple<A, B, C, D>(
    val first: A,
    val second: B,
    val third: C,
    val fourth: D,
)
