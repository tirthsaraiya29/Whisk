package com.whisk.ai

import android.content.Context
import android.os.Environment
import android.os.StatFs
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.Conversation
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.whisk.domain.model.AiConfig
import com.whisk.domain.model.LocalModelStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.File
import java.util.concurrent.TimeUnit

object ModelFileValidator {
    val VALID_MODEL_FILENAMES = setOf(
        "gemma-4-E2B-it-gpu.litertlm",
        "gemma-4-E2B-it.litertlm",
        "gemma-4-E2B-it-web.task",
    )
    const val MIN_MODEL_SIZE_BYTES = 50_000_000L

    fun isValidModelFile(file: File?): Boolean {
        if (file == null || !file.exists()) return false
        return file.name in VALID_MODEL_FILENAMES && file.length() >= MIN_MODEL_SIZE_BYTES
    }

    fun findModelFileInDirectory(dir: File?): File? {
        if (dir == null || !dir.exists() || !dir.isDirectory) return null
        return dir.listFiles()?.firstOrNull { isValidModelFile(it) }
    }
}

open class LocalGemmaManager(private val context: Context) : AutoCloseable {

    private val _modelStatus = MutableStateFlow(LocalModelStatus())
    val modelStatus: StateFlow<LocalModelStatus> = _modelStatus.asStateFlow()

    private var engine: Engine? = null
    private var conversation: Conversation? = null
    private var currentSessionId: String? = null
    private val generationMutex = Mutex()

    private val modelFileName = "gemma-4-E2B-it-gpu.litertlm"

    fun getModelFile(): File {
        val extDir = context.getExternalFilesDir(null)
        val extFile = File(extDir, modelFileName)
        if (ModelFileValidator.isValidModelFile(extFile)) return extFile

        val intFile = File(context.filesDir, modelFileName)
        if (ModelFileValidator.isValidModelFile(intFile)) return intFile

        val candidateInExt = ModelFileValidator.findModelFileInDirectory(extDir)
        if (candidateInExt != null) return candidateInExt

        val candidateInInt = ModelFileValidator.findModelFileInDirectory(context.filesDir)
        if (candidateInInt != null) return candidateInInt

        return extFile
    }

    // Disable automatic redirects so we can handle CDN redirects without sending HF Auth headers to S3/R2
    private val certificatePinner = okhttp3.CertificatePinner.Builder()
        .add("huggingface.co", "sha256/2MqLa/44pZTt+hMDJgp71yGHBqOjWTnulG4H5xsmyQk=")
        .build()

    private val okHttpClient = OkHttpClient.Builder()
        .certificatePinner(certificatePinner)
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(false)
        .followSslRedirects(false)
        .build()

    init {
        checkModelFile()
    }

    open fun checkModelFile() {
        val file = getModelFile()
        if (ModelFileValidator.isValidModelFile(file)) {
            val sizeMb = file.length() / (1024 * 1024)
            _modelStatus.value = LocalModelStatus(
                isDownloaded = true,
                downloadProgress = 1.0f,
                statusText = "Gemma 4 E2B LiteRT ready ($sizeMb MB)",
                modelSizeBytes = file.length(),
                downloadedBytes = file.length(),
                totalBytes = file.length(),
                isLoaded = engine != null,
            )
        } else {
            _modelStatus.value = LocalModelStatus(
                isDownloaded = false,
                downloadProgress = 0f,
                statusText = "Gemma 4 E2B model not downloaded",
                isLoaded = false,
            )
        }
    }

    fun checkStorageAvailable(): Long {
        val stat = StatFs(Environment.getDataDirectory().path)
        return stat.availableBlocksLong * stat.blockSizeLong
    }

    suspend fun downloadModel(config: AiConfig, onProgress: (Float) -> Unit): Boolean = withContext(Dispatchers.IO) {
        val available = checkStorageAvailable()
        if (available < 1_500_000_000L) {
            _modelStatus.value = _modelStatus.value.copy(
                statusText = "Error: Insufficient storage (Requires 1.5 GB free)",
                loadError = "Insufficient storage",
            )
            return@withContext false
        }

        _modelStatus.value = _modelStatus.value.copy(
            statusText = "Connecting to Hugging Face...",
            downloadProgress = 0f,
        )

        val targetFile = getModelFile()
        val tempFile = File(targetFile.parentFile, "${targetFile.name}.tmp")

        val urlsToTry = sequenceOf(
            config.hfModelUrl,
            "https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm/resolve/main/gemma-4-E2B-it-gpu.litertlm",
            "https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm/resolve/main/gemma-4-E2B-it.litertlm",
            "https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm/resolve/main/gemma-4-E2B-it-web.task",
        ).filter { it.isNotBlank() }.distinct().toList()

        var lastError = ""

        for (attemptUrl in urlsToTry) {
            try {
                var currentUrl = attemptUrl
                var redirectCount = 0
                var response: Response? = null

                while (redirectCount < 5) {
                    val requestBuilder = Request.Builder().url(currentUrl).get()
                    val currentHost = try { java.net.URI(currentUrl).host?.lowercase() } catch (_: Exception) { null }
                    val isHfHost = currentHost != null && (currentHost == "huggingface.co" || currentHost == "cdn-lfs.huggingface.co" || currentHost.endsWith(".huggingface.co"))

                    if (config.hfApiToken.isNotBlank() && isHfHost) {
                        requestBuilder.header("Authorization", "Bearer ${config.hfApiToken}")
                    }

                    val resp = okHttpClient.newCall(requestBuilder.build()).execute()
                    if ((resp.code in 300..399)) {
                        val location = resp.header("Location")
                        resp.close()
                        if (location != null) {
                            currentUrl = location
                            redirectCount++
                            continue
                        }
                    }
                    response = resp
                    break
                }

                val finalResponse = response
                if (finalResponse == null || !finalResponse.isSuccessful) {
                    val code = finalResponse?.code ?: 0
                    finalResponse?.close()
                    if (code == 404) {
                        lastError = "HTTP 404: File not found at $attemptUrl. Verify Hugging Face repository & filename in Settings."
                        continue
                    } else if (code == 401 || code == 403) {
                        lastError = "HTTP $code: Access denied. Hugging Face Gemma repos are gated — please enter a valid HF User Access Token in Settings."
                        break
                    } else {
                        lastError = "Hugging Face download failed (HTTP $code)"
                        continue
                    }
                }

                val body = finalResponse.body
                if (body == null) {
                    finalResponse.close()
                    lastError = "Response body from Hugging Face was empty"
                    continue
                }

                val totalBytes = body.contentLength()
                var bytesDownloaded = 0L
                val buffer = ByteArray(64 * 1024)
                var lastTime = System.currentTimeMillis()
                var bytesSinceLastTime = 0L

                body.byteStream().use { input ->
                    tempFile.outputStream().use { output ->
                        var read: Int
                        while (input.read(buffer).also { read = it } != -1) {
                            output.write(buffer, 0, read)
                            bytesDownloaded += read
                            bytesSinceLastTime += read

                            val now = System.currentTimeMillis()
                            val duration = now - lastTime
                            var speedKbps = 0f
                            if (duration >= 500) {
                                speedKbps = (bytesSinceLastTime / 1024f) / (duration / 1000f)
                                lastTime = now
                                bytesSinceLastTime = 0
                            }

                            val progress = if (totalBytes > 0) bytesDownloaded.toFloat() / totalBytes else 0f
                            onProgress(progress)

                            val downloadedMb = bytesDownloaded / (1024 * 1024)
                            val totalMb = if (totalBytes > 0) totalBytes / (1024 * 1024) else 0
                            val statusText = if (totalBytes > 0) {
                                "Downloading Gemma 4 E2B: $downloadedMb / $totalMb MB (${(progress * 100).toInt()}%) • ${speedKbps.toInt()} KB/s"
                            } else {
                                "Downloading Gemma 4 E2B: $downloadedMb MB • ${speedKbps.toInt()} KB/s"
                            }

                            _modelStatus.value = _modelStatus.value.copy(
                                downloadProgress = progress,
                                statusText = statusText,
                                downloadedBytes = bytesDownloaded,
                                totalBytes = totalBytes,
                                downloadSpeedKbps = speedKbps,
                            )
                        }
                    }
                }
                finalResponse.close()

                if (tempFile.exists() && (tempFile.length() > 50_000_000L)) {
                    if (targetFile.exists()) targetFile.delete()
                    val renamed = tempFile.renameTo(targetFile)
                    if (!renamed || !targetFile.exists()) {
                        tempFile.copyTo(targetFile, overwrite = true)
                        tempFile.delete()
                    }

                    _modelStatus.value = LocalModelStatus(
                        isDownloaded = true,
                        downloadProgress = 1.0f,
                        statusText = "Gemma 4 E2B downloaded (${targetFile.length() / (1024 * 1024)} MB). Initializing...",
                        modelSizeBytes = targetFile.length(),
                        downloadedBytes = targetFile.length(),
                        totalBytes = targetFile.length(),
                        isLoaded = false,
                    )
                    val initSuccess = initializeEngine(config)
                    if (initSuccess) {
                        return@withContext true
                    } else {
                        lastError = "Model download completed but LiteRT initialization failed."
                    }
                } else {
                    tempFile.delete()
                    lastError = "Downloaded file incomplete (received ${tempFile.length() / (1024 * 1024)} MB)"
                }
            } catch (e: Exception) {
                if (tempFile.exists()) tempFile.delete()
                lastError = "Download error: ${e.message}"
            }
        }

        if (tempFile.exists()) tempFile.delete()
        _modelStatus.value = _modelStatus.value.copy(
            statusText = lastError.ifBlank { "Download failed" },
            loadError = lastError,
        )
        false
    }

    open suspend fun initializeEngine(config: AiConfig): Boolean = generationMutex.withLock {
        withContext(Dispatchers.IO) {
            val file = getModelFile()
            if (!ModelFileValidator.isValidModelFile(file)) {
                _modelStatus.value = _modelStatus.value.copy(
                    isLoaded = false,
                    statusText = "Model file missing or incomplete",
                )
                return@withContext false
            }

            try {
                _modelStatus.value = _modelStatus.value.copy(statusText = "Loading LiteRT-LM engine into memory...")
                conversation?.close()
                conversation = null
                engine?.close()
                engine = null
                currentSessionId = null

                var initializedEngine: Engine? = null
                var usedGpu = false

                if (config.useGpuAccelerator) {
                    try {
                        val engineConfig = EngineConfig(
                            modelPath = file.absolutePath,
                            backend = Backend.GPU(),
                            cacheDir = context.cacheDir.path,
                        )
                        val eng = Engine(engineConfig)
                        eng.initialize()
                        initializedEngine = eng
                        usedGpu = true
                    } catch (_: Throwable) {
                        // Fallback to CPU if GPU initialization fails
                        initializedEngine?.close()
                        initializedEngine = null
                    }
                }

                if (initializedEngine == null) {
                    val engineConfig = EngineConfig(
                        modelPath = file.absolutePath,
                        backend = Backend.CPU(),
                        cacheDir = context.cacheDir.path,
                    )
                    val eng = Engine(engineConfig)
                    eng.initialize()
                    initializedEngine = eng
                    usedGpu = false
                }

                engine = initializedEngine

                conversation = initializedEngine.createConversation(
                    ConversationConfig(
                        systemInstruction = Contents.of("You are Whisk AI, a senior developer knowledge workspace assistant."),
                    ),
                )

                _modelStatus.value = _modelStatus.value.copy(
                    isLoaded = true,
                    statusText = if (usedGpu) "LiteRT-LM Gemma Engine active (GPU)" else "LiteRT-LM Gemma Engine active (CPU Fallback)",
                    loadError = null,
                )
                true
            } catch (e: Throwable) {
                _modelStatus.value = _modelStatus.value.copy(
                    isLoaded = false,
                    statusText = "Initialization failed: ${e.message}",
                    loadError = e.message,
                )
                false
            }
        }
    }

    open suspend fun resetConversation(sessionId: String? = null) = generationMutex.withLock {
        withContext(Dispatchers.IO) {
            try {
                conversation?.close()
            } catch (_: Exception) {}
            conversation = null
            currentSessionId = sessionId
            val activeEngine = engine
            if (activeEngine != null) {
                try {
                    conversation = activeEngine.createConversation(
                        ConversationConfig(
                            systemInstruction = Contents.of("You are Whisk AI, a senior developer knowledge workspace assistant."),
                        ),
                    )
                } catch (_: Exception) {}
            }
        }
    }

    open fun generateStream(
        prompt: String,
        contextText: String = "",
        config: AiConfig = AiConfig(),
        sessionId: String? = null,
    ): Flow<StreamEvent> = callbackFlow {
        val acquired = generationMutex.tryLock()
        if (!acquired) {
            trySend(StreamEvent.Error("Another generation is currently in progress."))
            close()
            return@callbackFlow
        }

        try {
            if (sessionId != null && sessionId != currentSessionId) {
                try {
                    conversation?.close()
                } catch (_: Exception) {}
                conversation = null
                currentSessionId = sessionId
                val activeEngine = engine
                if (activeEngine != null) {
                    try {
                        conversation = activeEngine.createConversation(
                            ConversationConfig(
                                systemInstruction = Contents.of("You are Whisk AI, a senior developer knowledge workspace assistant."),
                            ),
                        )
                    } catch (_: Exception) {}
                }
            }

            val activeConv = conversation
            if (activeConv == null) {
                trySend(StreamEvent.Error("LiteRT-LM conversation engine is not initialized. Config provider: ${config.providerType}"))
                close()
                return@callbackFlow
            }

            val fullText = if (contextText.isNotBlank()) "Context:\n$contextText\n\nPrompt:\n$prompt" else prompt

            val asyncReply = activeConv.sendMessageAsync(fullText)
            asyncReply.collect { messageChunk ->
                trySend(StreamEvent.Chunk(messageChunk.toString()))
            }
            close()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            trySend(StreamEvent.Error("Inference Exception: ${e.message}"))
            close()
        } finally {
            if (generationMutex.isLocked) {
                generationMutex.unlock()
            }
        }

        awaitClose { }
    }.flowOn(Dispatchers.IO)

    suspend fun deleteModel(): Boolean = generationMutex.withLock {
        withContext(Dispatchers.IO) {
            try {
                conversation?.close()
            } catch (_: Exception) {}
            try {
                engine?.close()
            } catch (_: Exception) {}
            conversation = null
            engine = null
            currentSessionId = null

            val file = getModelFile()
            if (file.exists()) {
                file.delete()
            }
            _modelStatus.value = LocalModelStatus(
                isDownloaded = false,
                downloadProgress = 0f,
                statusText = "Model deleted",
                isLoaded = false,
            )
            true
        }
    }

    override fun close() {
        try {
            conversation?.close()
        } catch (_: Exception) {}
        try {
            engine?.close()
        } catch (_: Exception) {}
        conversation = null
        engine = null
        currentSessionId = null
    }
}
