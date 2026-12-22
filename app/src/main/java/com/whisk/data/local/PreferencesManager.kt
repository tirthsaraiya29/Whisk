package com.whisk.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.whisk.domain.model.AiConfig
import com.whisk.domain.model.AiProviderType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "whisk_preferences")

open class PreferencesManager(private val context: Context) {

    private val secureStorage by lazy { SecureStorageManager(context) }

    companion object {
        val KEY_THEME = stringPreferencesKey("theme_mode") // "SYSTEM", "LIGHT", "DARK"
        val KEY_HINT_LINKS_DISMISSED = booleanPreferencesKey("hint_links_dismissed")
        val KEY_HINT_GRAPH_DISMISSED = booleanPreferencesKey("hint_graph_dismissed")
        val KEY_HINT_AI_DISMISSED = booleanPreferencesKey("hint_ai_dismissed")
        val KEY_HINT_GITHUB_DISMISSED = booleanPreferencesKey("hint_github_dismissed")
        val KEY_HINT_CANVAS_DISMISSED = booleanPreferencesKey("hint_canvas_dismissed")
        val KEY_FIRST_LAUNCH_DONE = booleanPreferencesKey("first_launch_done")

        val KEY_AI_PROVIDER = stringPreferencesKey("ai_provider")
        val KEY_AI_CUSTOM_ENDPOINT = stringPreferencesKey("ai_custom_endpoint")
        val KEY_AI_MODEL = stringPreferencesKey("ai_model")
        val KEY_AI_HF_MODEL_URL = stringPreferencesKey("ai_hf_model_url")
        val KEY_AI_USE_GPU = booleanPreferencesKey("ai_use_gpu")
        val KEY_SAVED_AI_SESSIONS = stringPreferencesKey("saved_ai_sessions")
        val KEY_SAVED_VAULTS_JSON = stringPreferencesKey("saved_vaults_json")
        val KEY_ACTIVE_VAULT_ID = stringPreferencesKey("active_vault_id")

        val KEY_GITHUB_DEFAULT_REPO = stringPreferencesKey("github_default_repo")
        val KEY_MCP_ENDPOINT = stringPreferencesKey("mcp_endpoint")
        val KEY_MCP_SERVER_CONFIGS = stringPreferencesKey("mcp_server_configs")
        val KEY_TRUSTED_SERVERS = stringPreferencesKey("trusted_servers")
        val KEY_TRUSTED_TOOLS = stringPreferencesKey("trusted_tools")

        val KEY_AUTO_CHECK_UPDATES = booleanPreferencesKey("auto_check_updates")
        val KEY_SKIPPED_UPDATE_VERSION = stringPreferencesKey("skipped_update_version")
        val KEY_LAST_UPDATE_CHECK_TIME = androidx.datastore.preferences.core.longPreferencesKey("last_update_check_time")

        private const val SECRET_AI_API_KEY = "secret_ai_api_key"
        private const val SECRET_HF_API_TOKEN = "secret_hf_api_token"
        private const val SECRET_GITHUB_TOKEN = "secret_github_token"
    }

    val themeMode: Flow<String> by lazy {
        context.dataStore.data.map { prefs ->
            prefs[KEY_THEME] ?: "SYSTEM"
        }
    }

    suspend fun setThemeMode(mode: String) {
        context.dataStore.edit { prefs ->
            prefs[KEY_THEME] = mode
        }
    }

    val isFirstLaunch: Flow<Boolean> by lazy {
        context.dataStore.data.map { prefs ->
            !(prefs[KEY_FIRST_LAUNCH_DONE] ?: false)
        }
    }

    suspend fun setFirstLaunchCompleted() {
        context.dataStore.edit { prefs ->
            prefs[KEY_FIRST_LAUNCH_DONE] = true
        }
    }

    val hintsDismissed: Flow<Map<String, Boolean>> by lazy {
        context.dataStore.data.map { prefs ->
            mapOf(
                "links" to (prefs[KEY_HINT_LINKS_DISMISSED] ?: false),
                "graph" to (prefs[KEY_HINT_GRAPH_DISMISSED] ?: false),
                "ai" to (prefs[KEY_HINT_AI_DISMISSED] ?: false),
                "github" to (prefs[KEY_HINT_GITHUB_DISMISSED] ?: false),
                "canvas" to (prefs[KEY_HINT_CANVAS_DISMISSED] ?: false),
            )
        }
    }

    suspend fun dismissHint(hintKey: String) {
        context.dataStore.edit { prefs ->
            when (hintKey) {
                "links" -> prefs[KEY_HINT_LINKS_DISMISSED] = true
                "graph" -> prefs[KEY_HINT_GRAPH_DISMISSED] = true
                "ai" -> prefs[KEY_HINT_AI_DISMISSED] = true
                "github" -> prefs[KEY_HINT_GITHUB_DISMISSED] = true
                "canvas" -> prefs[KEY_HINT_CANVAS_DISMISSED] = true
            }
        }
    }

    suspend fun resetOnboarding() {
        context.dataStore.edit { prefs ->
            prefs[KEY_FIRST_LAUNCH_DONE] = false
            prefs[KEY_HINT_LINKS_DISMISSED] = false
            prefs[KEY_HINT_GRAPH_DISMISSED] = false
            prefs[KEY_HINT_AI_DISMISSED] = false
            prefs[KEY_HINT_GITHUB_DISMISSED] = false
            prefs[KEY_HINT_CANVAS_DISMISSED] = false
        }
    }

    open val aiConfig: Flow<AiConfig> by lazy {
        context.dataStore.data.map { prefs ->
            val providerStr = prefs[KEY_AI_PROVIDER] ?: AiProviderType.LOCAL_GEMMA.name
            val providerType = try {
                AiProviderType.valueOf(providerStr)
            } catch (_: Exception) {
                AiProviderType.LOCAL_GEMMA
            }
            val secretApiKey = secureStorage.getSecret(SECRET_AI_API_KEY)
            val secretHfToken = secureStorage.getSecret(SECRET_HF_API_TOKEN)

            AiConfig(
                providerType = providerType,
                apiKey = secretApiKey,
                customEndpoint = prefs[KEY_AI_CUSTOM_ENDPOINT] ?: "",
                selectedModel = prefs[KEY_AI_MODEL] ?: "gemma-4-E2B-it-gpu.litertlm",
                hfModelUrl = prefs[KEY_AI_HF_MODEL_URL] ?: "https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm/resolve/main/gemma-4-E2B-it-gpu.litertlm",
                hfApiToken = secretHfToken,
                useGpuAccelerator = prefs[KEY_AI_USE_GPU] ?: true,
            )
        }
    }

    open suspend fun saveAiConfig(config: AiConfig) {
        secureStorage.saveSecret(SECRET_AI_API_KEY, config.apiKey)
        secureStorage.saveSecret(SECRET_HF_API_TOKEN, config.hfApiToken)

        context.dataStore.edit { prefs ->
            prefs[KEY_AI_PROVIDER] = config.providerType.name
            prefs[KEY_AI_CUSTOM_ENDPOINT] = config.customEndpoint
            prefs[KEY_AI_MODEL] = config.selectedModel
            prefs[KEY_AI_HF_MODEL_URL] = config.hfModelUrl
            prefs[KEY_AI_USE_GPU] = config.useGpuAccelerator
        }
    }

    val githubToken: Flow<String> by lazy {
        context.dataStore.data.map { _ ->
            secureStorage.getSecret(SECRET_GITHUB_TOKEN)
        }
    }

    val githubDefaultRepo: Flow<String> by lazy {
        context.dataStore.data.map { prefs ->
            prefs[KEY_GITHUB_DEFAULT_REPO] ?: ""
        }
    }

    suspend fun saveGitHubConfig(token: String, defaultRepo: String) {
        secureStorage.saveSecret(SECRET_GITHUB_TOKEN, token)
        context.dataStore.edit { prefs ->
            prefs[KEY_GITHUB_DEFAULT_REPO] = defaultRepo
        }
    }

    val mcpEndpoint: Flow<String> by lazy {
        context.dataStore.data.map { prefs ->
            prefs[KEY_MCP_ENDPOINT] ?: "http://localhost:8080/mcp"
        }
    }

    suspend fun saveMcpEndpoint(endpoint: String) {
        context.dataStore.edit { prefs ->
            prefs[KEY_MCP_ENDPOINT] = endpoint
        }
    }

    open val savedAiSessionsJson: Flow<String> by lazy {
        context.dataStore.data.map { prefs ->
            prefs[KEY_SAVED_AI_SESSIONS] ?: "[]"
        }
    }

    open suspend fun saveAiSessionsJson(jsonStr: String) {
        context.dataStore.edit { prefs ->
            prefs[KEY_SAVED_AI_SESSIONS] = jsonStr
        }
    }
    
    val savedVaultsJson: Flow<String> by lazy {
        context.dataStore.data.map { prefs ->
            prefs[KEY_SAVED_VAULTS_JSON] ?: "[]"
        }
    }
    
    suspend fun saveVaultsJson(jsonStr: String) {
        context.dataStore.edit { prefs ->
            prefs[KEY_SAVED_VAULTS_JSON] = jsonStr
        }
    }
    
    val activeVaultId: Flow<String> by lazy {
        context.dataStore.data.map { prefs ->
            prefs[KEY_ACTIVE_VAULT_ID] ?: "vault_personal"
        }
    }
    
    suspend fun saveActiveVaultId(vaultId: String) {
        context.dataStore.edit { prefs ->
            prefs[KEY_ACTIVE_VAULT_ID] = vaultId
        }
    }

    val autoCheckUpdates: Flow<Boolean> by lazy {
        context.dataStore.data.map { prefs ->
            prefs[KEY_AUTO_CHECK_UPDATES] ?: true
        }
    }

    suspend fun setAutoCheckUpdates(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[KEY_AUTO_CHECK_UPDATES] = enabled
        }
    }

    val skippedUpdateVersion: Flow<String?> by lazy {
        context.dataStore.data.map { prefs ->
            prefs[KEY_SKIPPED_UPDATE_VERSION]
        }
    }

    suspend fun setSkippedUpdateVersion(version: String) {
        context.dataStore.edit { prefs ->
            prefs[KEY_SKIPPED_UPDATE_VERSION] = version
        }
    }

    val lastUpdateCheckTime: Flow<Long> by lazy {
        context.dataStore.data.map { prefs ->
            prefs[KEY_LAST_UPDATE_CHECK_TIME] ?: 0L
        }
    }

    suspend fun setLastUpdateCheckTime(timestamp: Long) {
        context.dataStore.edit { prefs ->
            prefs[KEY_LAST_UPDATE_CHECK_TIME] = timestamp
        }
    }
}
