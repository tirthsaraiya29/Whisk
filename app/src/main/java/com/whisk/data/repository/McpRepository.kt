package com.whisk.data.repository

import com.whisk.data.local.PreferencesManager
import com.whisk.domain.model.McpTool
import com.whisk.domain.model.McpToolLog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.URI
import java.security.MessageDigest
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

enum class McpConnectionState {
    DISCONNECTED,
    CONNECTING,
    CONNECTED,
    ERROR,
}

data class McpServerConfig(
    val id: String = UUID.randomUUID().toString(),
    val displayName: String,
    val endpointUrl: String,
    val isEnabled: Boolean = true,
    val connectionState: McpConnectionState = McpConnectionState.DISCONNECTED,
    val lastErrorText: String? = null,
)

enum class ApprovalStatus {
    PENDING,
    APPROVED,
    REJECTED,
    EXPIRED,
    CANCELLED,
}

data class McpApprovalRequest(
    val id: String = UUID.randomUUID().toString(),
    val serverId: String = "",
    val endpointUrl: String,
    val toolName: String,
    val argumentsJson: String,
    val createdAt: Long = System.currentTimeMillis(),
    val expiresAt: Long = System.currentTimeMillis() + 60_000L,
    val status: ApprovalStatus = ApprovalStatus.PENDING,
) {
    val logId: String get() = id
}

sealed class EndpointValidationResult {
    data class Valid(val uri: URI) : EndpointValidationResult()
    data class Invalid(val reason: String) : EndpointValidationResult()
}

class McpRepository(
    private val scope: CoroutineScope = CoroutineScope(Dispatchers.Default),
    private val mcpToolServerHub: com.whisk.data.mcp.McpToolServerHub? = null,
    private val secureStorageManager: com.whisk.data.local.SecureStorageManager? = null,
    private val preferencesManager: PreferencesManager? = null,
) {

    companion object {
        const val BUILTIN_HUB_ID = "builtin"
        const val BUILTIN_HUB_URL = "whisk://builtin"
    }

    private val jsonParser = Json { ignoreUnknownKeys = true }
    private val serverSessionIds = ConcurrentHashMap<String, String>()

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .followRedirects(false)
        .followSslRedirects(false)
        .build()

    private val _serverConfigs = MutableStateFlow<List<McpServerConfig>>(
        listOf(
            McpServerConfig(
                id = BUILTIN_HUB_ID,
                displayName = "Built-in Local Vault Hub",
                endpointUrl = BUILTIN_HUB_URL,
            ),
        ),
    )
    val serverConfigs: StateFlow<List<McpServerConfig>> = _serverConfigs.asStateFlow()

    private val _activeServer = MutableStateFlow<McpServerConfig?>(_serverConfigs.value.firstOrNull())
    val activeServer: StateFlow<McpServerConfig?> = _activeServer.asStateFlow()

    private val _isConnected = MutableStateFlow(value = false)
    val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

    private val _discoveredTools = MutableStateFlow<List<McpTool>>(emptyList())
    val discoveredTools: StateFlow<List<McpTool>> = _discoveredTools.asStateFlow()

    private val _executionLogs = MutableStateFlow<List<McpToolLog>>(emptyList())
    val executionLogs: StateFlow<List<McpToolLog>> = _executionLogs.asStateFlow()

    private val _pendingApprovalRequests = MutableStateFlow<List<McpApprovalRequest>>(emptyList())
    val pendingApprovalRequests: StateFlow<List<McpApprovalRequest>> = _pendingApprovalRequests.asStateFlow()

    private val pendingDeferreds = ConcurrentHashMap<String, CompletableDeferred<Boolean>>()
    private val pendingTimeoutJobs = ConcurrentHashMap<String, Job>()

    private val trustedServers = ConcurrentHashMap<String, Boolean>()
    private val explicitlyTrustedTools = ConcurrentHashMap<String, MutableSet<String>>()

    fun validateEndpoint(endpointUrl: String): EndpointValidationResult {
        val cleanUrl = endpointUrl.trim()
        if (cleanUrl.isBlank()) {
            return EndpointValidationResult.Invalid("Endpoint URL cannot be empty")
        }

        if (cleanUrl == BUILTIN_HUB_URL) {
            return EndpointValidationResult.Valid(URI(cleanUrl))
        }

        val uri = try {
            URI(cleanUrl)
        } catch (e: Exception) {
            return EndpointValidationResult.Invalid("Malformed URI syntax: ${e.message}")
        }

        if (uri.rawUserInfo != null || uri.rawFragment != null || uri.rawQuery != null) {
            return EndpointValidationResult.Invalid("Credentials, query strings and fragments are not allowed in MCP endpoint URLs")
        }

        val scheme = uri.scheme?.lowercase()
            ?: return EndpointValidationResult.Invalid("Missing URI scheme (must be https or http for local development)")

        if (scheme != "http" && scheme != "https") {
            return EndpointValidationResult.Invalid("Unsupported scheme '$scheme'. Only http and https are supported.")
        }

        val host = uri.host?.lowercase()
            ?: return EndpointValidationResult.Invalid("Missing host in URI")

        if (scheme == "http") {
            val isAllowedLocalHost = host == "localhost" || host == "127.0.0.1" || host == "10.0.2.2"
            if (!isAllowedLocalHost) {
                return EndpointValidationResult.Invalid(
                    "Insecure HTTP transport is disabled for remote host '$host'. Use HTTPS for remote connections.",
                )
            }
        }

        return EndpointValidationResult.Valid(uri)
    }

    fun addServerConfig(displayName: String, endpointUrl: String): McpServerConfig? {
        val validation = validateEndpoint(endpointUrl)
        if (validation is EndpointValidationResult.Invalid) return null

        val newConfig = McpServerConfig(
            displayName = displayName,
            endpointUrl = endpointUrl,
        )
        _serverConfigs.value = _serverConfigs.value + newConfig
        return newConfig
    }

    fun setActiveServer(serverId: String) {
        val config = _serverConfigs.value.firstOrNull { it.id == serverId }
        _activeServer.value = config
    }

    /**
     * Server trust is a connection-level acknowledgement only. It never grants permission
     * to execute write-capable tools; those require an explicit per-tool grant.
     */
    fun setServerTrust(endpointUrl: String, trusted: Boolean) {
        trustedServers[endpointUrl] = trusted
        secureStorageManager?.let {
            if (trusted) it.saveSecret(trustStorageKey("server", endpointUrl), "true")
            else it.removeSecret(trustStorageKey("server", endpointUrl))
        }
    }

    fun trustTool(endpointUrl: String, toolName: String) {
        explicitlyTrustedTools.getOrPut(endpointUrl) { ConcurrentHashMap.newKeySet() }.add(toolName)
        secureStorageManager?.saveSecret(trustStorageKey("tool", "$endpointUrl|$toolName"), "true")
    }

    fun revokeToolTrust(endpointUrl: String, toolName: String) {
        explicitlyTrustedTools[endpointUrl]?.remove(toolName)
        secureStorageManager?.removeSecret(trustStorageKey("tool", "$endpointUrl|$toolName"))
    }

    private fun trustStorageKey(kind: String, value: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(value.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
        return "mcp_trust_${kind}_$digest"
    }

    private fun hasExplicitToolTrust(endpointUrl: String, toolName: String): Boolean {
        return explicitlyTrustedTools[endpointUrl]?.contains(toolName) == true ||
            secureStorageManager?.getSecret(trustStorageKey("tool", "$endpointUrl|$toolName")) == "true"
    }

    fun requiresApproval(endpointUrl: String, toolName: String): Boolean {
        if (hasExplicitToolTrust(endpointUrl, toolName)) return false
        // Server-level trust never bypasses per-tool authorization.
        return !isReadOnlyToolName(toolName)
    }

    private fun isReadOnlyToolName(toolName: String): Boolean {
        // Normalize case and separators (._- / spaces) so "Get_File", "read-file", "LIST__items" can't bypass.
        val tokens = toolName.lowercase().split(Regex("[^a-z0-9]+")).filter { it.isNotBlank() }
        if (tokens.isEmpty()) return false
        val writeVerbs = setOf(
            "create", "add", "insert", "post", "put", "update", "edit", "modify", "rename", "move",
            "copy", "duplicate", "delete", "remove", "destroy", "drop", "clear", "purge", "truncate",
            "push", "write", "save", "store", "set", "upload", "import", "export", "transfer", "merge",
            "rebase", "revert", "restore", "replace", "apply", "patch", "exec", "execute", "run", "invoke",
            "call", "send", "submit", "commit", "approve", "close", "reopen", "assign", "archive",
            "unarchive", "toggle", "enable", "disable", "grant", "revoke", "reset", "regenerate", "cancel",
            "alter", "change", "swap", "shift", "convert", "transform", "wipe", "flush", "kill", "terminate",
            "stop", "start", "restart", "boot", "reboot", "shutdown", "upgrade", "downgrade", "install",
            "uninstall", "overwrite", "prune", "detach", "unbind", "unlink", "lock", "unlock", "sync",
            "format", "clean", "dispatch", "publish", "deploy", "erase",
        )
        val readOnlyVerbs = setOf(
            "get", "read", "list", "search", "fetch", "find", "query", "view", "show",
            "describe", "check", "lookup", "browse", "select", "count", "ping", "status", "health",
        )
        val safeTokens = setOf(
            "github", "mcp", "system", "local", "remote", "api", "file", "files", "note", "notes",
            "vault", "user", "users", "data", "issue", "issues", "repo", "repository", "repositories",
            "commit", "commits", "branch", "branches", "pr", "pull", "request", "requests", "info",
            "item", "items", "all", "by", "id", "name", "tag", "tags", "and", "or", "with", "for",
            "in", "on", "at", "to", "from", "detail", "details", "metadata", "history", "log", "logs",
            "metric", "metrics", "summary",
        )

        // Any write verb means approval, even mixed with read verbs ("create_and_get").
        if (tokens.any { it in writeVerbs }) return false

        // Strict validation: every token in a read-only tool must be a known read verb or safe token,
        // and at least one read verb must be present. Unrecognized tokens default to requiring approval.
        val hasReadOnlyVerb = tokens.any { it in readOnlyVerbs }
        val allTokensSafe = tokens.all { it in readOnlyVerbs || it in safeTokens }

        return hasReadOnlyVerb && allTokensSafe
    }

    fun resolveApproval(requestId: String, approved: Boolean) {
        pendingTimeoutJobs.remove(requestId)?.cancel()

        _pendingApprovalRequests.value = _pendingApprovalRequests.value.map { req ->
            if (req.id == requestId) {
                req.copy(status = if (approved) ApprovalStatus.APPROVED else ApprovalStatus.REJECTED)
            } else req
        }.filter { it.status == ApprovalStatus.PENDING }

        pendingDeferreds.remove(requestId)?.complete(approved)
    }

    suspend fun connectAndDiscoverTools(endpointUrl: String): Boolean = withContext(Dispatchers.IO) {
        val serverConfig = _serverConfigs.value.firstOrNull { it.endpointUrl == endpointUrl }
            ?: McpServerConfig(displayName = "MCP Server", endpointUrl = endpointUrl)

        val isBuiltIn = endpointUrl == BUILTIN_HUB_URL || serverConfig.id == BUILTIN_HUB_ID
        if (mcpToolServerHub != null && isBuiltIn) {
            val localTools = mcpToolServerHub.getDeclaredTools().map {
                McpTool(
                    name = it.name,
                    description = it.description,
                    inputSchemaJson = it.inputSchemaJson,
                    requiresApproval = requiresApproval(endpointUrl, it.name),
                    serverId = serverConfig.id,
                    serverEndpoint = endpointUrl,
                )
            }
            _discoveredTools.value = localTools
            _isConnected.value = true
            updateServerState(serverConfig.id, McpConnectionState.CONNECTED, null)
            return@withContext true
        }

        val validation = validateEndpoint(endpointUrl)
        if (validation is EndpointValidationResult.Invalid) {
            _isConnected.value = false
            return@withContext false
        }

        try {
            val initRequestId = UUID.randomUUID().toString()
            val initPayload = buildJsonObject {
                put("jsonrpc", JsonPrimitive("2.0"))
                put("id", JsonPrimitive(initRequestId))
                put("method", JsonPrimitive("initialize"))
                put("params", buildJsonObject {
                    put("protocolVersion", JsonPrimitive("2024-11-05"))
                    put("capabilities", buildJsonObject { put("roots", buildJsonObject { put("listChanged", JsonPrimitive(true)) }) })
                    put("clientInfo", buildJsonObject {
                        put("name", JsonPrimitive("Whisk"))
                        put("version", JsonPrimitive("1.0.0"))
                    })
                })
            }.toString()

            val initBody = initPayload.toRequestBody("application/json".toMediaType())
            val initReqBuilder = Request.Builder().url(endpointUrl).post(initBody)
            val authToken = secureStorageManager?.getSecret("mcp_auth_$endpointUrl", "")
            if (!authToken.isNullOrBlank()) {
                initReqBuilder.header("Authorization", "Bearer $authToken")
            }

            val initCall = client.newCall(initReqBuilder.build())
            val initResponse = try {
                initCall.execute()
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _isConnected.value = false
                updateServerState(serverConfig.id, McpConnectionState.ERROR, e.message)
                return@withContext false
            }

            if (!initResponse.isSuccessful) {
                val code = initResponse.code
                initResponse.close()
                _isConnected.value = false
                updateServerState(serverConfig.id, McpConnectionState.ERROR, "HTTP $code: Initialise failed")
                return@withContext false
            }

            val sessionIdHeader = initResponse.header("Mcp-Session-Id")
            if (!sessionIdHeader.isNullOrBlank()) {
                serverSessionIds[endpointUrl] = sessionIdHeader
            }
            initResponse.close()

            val initializedPayload = """{"jsonrpc":"2.0","method":"notifications/initialized"}"""
            val initializedBody = initializedPayload.toRequestBody("application/json".toMediaType())
            val initializedReqBuilder = Request.Builder().url(endpointUrl).post(initializedBody)
            serverSessionIds[endpointUrl]?.let { initializedReqBuilder.header("Mcp-Session-Id", it) }
            if (!authToken.isNullOrBlank()) {
                initializedReqBuilder.header("Authorization", "Bearer $authToken")
            }
            client.newCall(initializedReqBuilder.build()).execute().close()

            val toolsList = mutableListOf<McpTool>()
            var nextCursor: String? = null

            var pageCount = 0
            do {
                pageCount++
                require(pageCount <= 100) { "MCP server returned too many tool-list pages" }
                val listRequestId = UUID.randomUUID().toString()
                val params = if (nextCursor.isNullOrBlank()) JsonObject(emptyMap()) else buildJsonObject {
                    put("cursor", JsonPrimitive(nextCursor))
                }
                val listPayload = buildJsonObject {
                    put("jsonrpc", JsonPrimitive("2.0"))
                    put("id", JsonPrimitive(listRequestId))
                    put("method", JsonPrimitive("tools/list"))
                    put("params", params)
                }.toString()

                val listBody = listPayload.toRequestBody("application/json".toMediaType())
                val listReqBuilder = Request.Builder().url(endpointUrl).post(listBody)
                serverSessionIds[endpointUrl]?.let { listReqBuilder.header("Mcp-Session-Id", it) }
                if (!authToken.isNullOrBlank()) {
                    listReqBuilder.header("Authorization", "Bearer $authToken")
                }

                val listCall = client.newCall(listReqBuilder.build())
                val listResponse = try {
                    listCall.execute()
                } catch (e: Exception) {
                    if (e is CancellationException) throw e
                    _isConnected.value = false
                    updateServerState(serverConfig.id, McpConnectionState.ERROR, e.message)
                    return@withContext false
                }

                listResponse.use { response ->
                    if (response.isSuccessful) {
                        val respStr = response.body.string()
                        val parsedJson = jsonParser.parseToJsonElement(respStr).jsonObject
                        val resultObj = parsedJson["result"]?.jsonObject
                        val toolsArray = resultObj?.get("tools")?.jsonArray ?: JsonArray(emptyList())

                        for (item in toolsArray) {
                            val toolObj = item.jsonObject
                            val name = toolObj["name"]?.jsonPrimitive?.content ?: ""
                            if (name.isBlank() || toolsList.any { it.name == name }) continue
                            require(toolsList.size < 500) { "MCP server exposed too many tools" }
                            val desc = toolObj["description"]?.jsonPrimitive?.content ?: ""
                            val schemaElement = toolObj["inputSchema"]
                            val schema = schemaElement?.toString() ?: "{}"
                            require(schemaElement is JsonObject) { "MCP tool '$name' has an invalid input schema" }

                            toolsList.add(
                                McpTool(
                                    name = name,
                                    description = desc,
                                    inputSchemaJson = schema,
                                    requiresApproval = requiresApproval(endpointUrl, name),
                                    serverId = serverConfig.id,
                                    serverEndpoint = endpointUrl,
                                ),
                            )
                        }

                        nextCursor = try { resultObj?.get("nextCursor")?.jsonPrimitive?.content } catch (_: Exception) { null }
                    } else {
                        _discoveredTools.value = emptyList()
                        _isConnected.value = false
                        updateServerState(serverConfig.id, McpConnectionState.ERROR, "Tools list HTTP ${response.code}")
                        return@withContext false
                    }
                }
            } while (!nextCursor.isNullOrBlank())

            _discoveredTools.value = toolsList
            _isConnected.value = true
            updateServerState(serverConfig.id, McpConnectionState.CONNECTED, null)
            true
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            _discoveredTools.value = emptyList()
            _isConnected.value = false
            updateServerState(serverConfig.id, McpConnectionState.ERROR, e.message)
            false
        }
    }

    suspend fun invokeTool(
        endpointUrl: String,
        toolName: String,
        argumentsJson: String,
        timeoutMs: Long = 60_000L,
    ): String = withContext(Dispatchers.IO) {
        if (endpointUrl != BUILTIN_HUB_URL) {
            val validation = validateEndpoint(endpointUrl)
            if (validation is EndpointValidationResult.Invalid) {
                val errorMsg = "Invalid MCP endpoint: ${validation.reason}"
                logExecution(toolName, argumentsJson, "FAILED", errorMsg, endpointUrl)
                return@withContext errorMsg
            }
        }

        val discoveredTool = _discoveredTools.value.firstOrNull {
            it.name == toolName && it.serverEndpoint == endpointUrl
        }
        if (discoveredTool == null) {
            val error = "Tool '$toolName' has not been discovered from this MCP endpoint"
            logExecution(toolName, argumentsJson, "FAILED", error, endpointUrl)
            return@withContext error
        }

        val requestId = UUID.randomUUID().toString()
        val serverConfig = _serverConfigs.value.firstOrNull { it.endpointUrl == endpointUrl }
        val serverId = serverConfig?.id ?: ""

        val initialLog = McpToolLog(
            id = requestId,
            toolName = toolName,
            arguments = sanitizeLogArguments(argumentsJson),
            status = "PENDING",
            result = null,
            serverId = serverId,
            serverEndpoint = endpointUrl,
        )
        _executionLogs.value = listOf(initialLog) + _executionLogs.value

        try {
            if (requiresApproval(endpointUrl, toolName)) {
                val deferred = CompletableDeferred<Boolean>()
                pendingDeferreds[requestId] = deferred

                val approvalReq = McpApprovalRequest(
                    id = requestId,
                    serverId = serverId,
                    endpointUrl = endpointUrl,
                    toolName = toolName,
                    argumentsJson = argumentsJson,
                    expiresAt = System.currentTimeMillis() + timeoutMs,
                )

                _pendingApprovalRequests.value = _pendingApprovalRequests.value + approvalReq

                val timeoutJob = scope.launch {
                    delay(timeoutMs)
                    if (pendingDeferreds.containsKey(requestId)) {
                        _pendingApprovalRequests.value = _pendingApprovalRequests.value.map {
                            if (it.id == requestId) it.copy(status = ApprovalStatus.EXPIRED) else it
                        }.filter { it.status == ApprovalStatus.PENDING }
                        pendingDeferreds.remove(requestId)?.complete(false)
                    }
                }
                pendingTimeoutJobs[requestId] = timeoutJob

                val isApproved = try {
                    deferred.await()
                } finally {
                    pendingTimeoutJobs.remove(requestId)?.cancel()
                    pendingDeferreds.remove(requestId)
                    _pendingApprovalRequests.value = _pendingApprovalRequests.value.filter { it.id != requestId }
                }

                if (!isApproved) {
                    val updatedLog = initialLog.copy(
                        status = "FAILED",
                        result = "Execution denied or timed out after ${timeoutMs / 1000}s.",
                    )
                    _executionLogs.value = _executionLogs.value.map { if (it.id == requestId) updatedLog else it }
                    return@withContext "Execution denied or timed out after ${timeoutMs / 1000}s."
                }
            }

            val isBuiltIn = endpointUrl == BUILTIN_HUB_URL || serverConfig?.id == BUILTIN_HUB_ID
            if (mcpToolServerHub != null && isBuiltIn) {
                val res = mcpToolServerHub.executeTool(toolName, argumentsJson)
                val status = if (res.isError) "FAILED" else "SUCCESS"
                val updatedLog = initialLog.copy(status = status, result = res.content)
                _executionLogs.value = _executionLogs.value.map { if (it.id == requestId) updatedLog else it }
                return@withContext res.content
            }

            val jsonRpcId = UUID.randomUUID().toString()
            val cleanArgs = argumentsJson.ifBlank { "{}" }
            val parsedArguments = try {
                jsonParser.parseToJsonElement(cleanArgs) as? JsonObject
                    ?: throw IllegalArgumentException("Tool arguments must be a JSON object")
            } catch (e: Exception) {
                val error = "Invalid MCP tool arguments: ${e.message}"
                val updatedLog = initialLog.copy(status = "FAILED", result = error)
                _executionLogs.value = _executionLogs.value.map { if (it.id == requestId) updatedLog else it }
                return@withContext error
            }
            val payload = buildJsonObject {
                put("jsonrpc", JsonPrimitive("2.0"))
                put("id", JsonPrimitive(jsonRpcId))
                put("method", JsonPrimitive("tools/call"))
                put("params", buildJsonObject {
                    put("name", JsonPrimitive(toolName))
                    put("arguments", parsedArguments)
                })
            }.toString()

            val body = payload.toRequestBody("application/json".toMediaType())
            val requestBuilder = Request.Builder().url(endpointUrl).post(body)
            serverSessionIds[endpointUrl]?.let { requestBuilder.header("Mcp-Session-Id", it) }
            val authToken = secureStorageManager?.getSecret("mcp_auth_$endpointUrl", "")
            if (!authToken.isNullOrBlank()) requestBuilder.header("Authorization", "Bearer $authToken")
            val request = requestBuilder.build()
            val call = client.newCall(request)

            val response = try {
                call.execute()
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                val errorResult = "Execution error: ${e.message}"
                val updatedLog = initialLog.copy(
                    status = "FAILED",
                    result = errorResult,
                )
                _executionLogs.value = _executionLogs.value.map { if (it.id == requestId) updatedLog else it }
                return@withContext errorResult
            }

            response.use { resp ->
                val respStr = resp.body.string()

                if (resp.isSuccessful) {
                    val resultText = respStr.ifBlank { "Tool executed successfully." }
                    val updatedLog = initialLog.copy(
                        status = "SUCCESS",
                        result = resultText,
                    )
                    _executionLogs.value = _executionLogs.value.map { if (it.id == requestId) updatedLog else it }
                    resultText
                } else {
                    val errorResult = "Tool call failed [HTTP ${resp.code}]: $respStr"
                    val updatedLog = initialLog.copy(
                        status = "FAILED",
                        result = errorResult,
                    )
                    _executionLogs.value = _executionLogs.value.map { if (it.id == requestId) updatedLog else it }
                    errorResult
                }
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            val errorResult = "Execution error: ${e.message}"
            val updatedLog = initialLog.copy(
                status = "FAILED",
                result = errorResult,
            )
            _executionLogs.value = _executionLogs.value.map { if (it.id == requestId) updatedLog else it }
            errorResult
        }
    }

    private fun logExecution(
        toolName: String,
        arguments: String,
        status: String,
        result: String,
        endpointUrl: String,
    ) {
        val log = McpToolLog(
            toolName = toolName,
            arguments = sanitizeLogArguments(arguments),
            status = status,
            result = result,
            serverEndpoint = endpointUrl,
        )
        _executionLogs.value = listOf(log) + _executionLogs.value
    }

    private fun sanitizeLogArguments(argumentsJson: String): String {
        return try {
            val parsed = jsonParser.parseToJsonElement(argumentsJson)
            sanitizeJsonElement(parsed).toString()
        } catch (_: Exception) {
            argumentsJson
        }
    }

    private fun sanitizeJsonElement(element: kotlinx.serialization.json.JsonElement): kotlinx.serialization.json.JsonElement {
        val secretKeys = listOf("token", "secret", "password", "key", "authorization", "auth", "credential", "private_key", "bearer")
        return when (element) {
            is JsonObject -> {
                val sanitizedMap = mutableMapOf<String, kotlinx.serialization.json.JsonElement>()
                for ((key, value) in element) {
                    if (secretKeys.any { key.lowercase().contains(it) }) {
                        sanitizedMap[key] = kotlinx.serialization.json.JsonPrimitive("******")
                    } else {
                        sanitizedMap[key] = sanitizeJsonElement(value)
                    }
                }
                JsonObject(sanitizedMap)
            }
            is JsonArray -> {
                JsonArray(element.map { sanitizeJsonElement(it) })
            }
            else -> element
        }
    }

    private fun updateServerState(serverId: String, state: McpConnectionState, errorText: String?) {
        _serverConfigs.value = _serverConfigs.value.map { config ->
            if (config.id == serverId) {
                config.copy(connectionState = state, lastErrorText = errorText)
            } else config
        }
        if (_activeServer.value?.id == serverId) {
            _activeServer.value = _activeServer.value?.copy(connectionState = state, lastErrorText = errorText)
        }
    }
}
