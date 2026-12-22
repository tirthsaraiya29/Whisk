package com.whisk

import android.content.Context
import android.content.ContextWrapper
import com.whisk.ai.LocalGemmaManager
import com.whisk.ai.RemoteAiManager
import com.whisk.data.local.ChatDao
import com.whisk.data.local.ChatMessageEntity
import com.whisk.data.local.ChatSessionEntity
import com.whisk.data.local.PreferencesManager
import com.whisk.data.repository.ChatRepository
import com.whisk.domain.model.AiConfig
import com.whisk.domain.model.AiProviderType
import com.whisk.ui.screens.ai.AiViewModel
import com.whisk.ui.screens.ai.ChatSession
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import kotlin.time.Duration.Companion.milliseconds

class TestContext : ContextWrapper(null)

class FakeLocalGemmaManager(context: Context = TestContext()) : LocalGemmaManager(context) {

    var resetCount = 0
    var lastResetSessionId: String? = null
    val generationCalls = mutableListOf<GenerationCall>()
    var streamDelayMs: Long = 0L
    var blockGeneration = false
    var generationDeferred: kotlinx.coroutines.CompletableDeferred<Unit>? = null

    data class GenerationCall(
        val prompt: String,
        val contextText: String,
        val sessionId: String?,
    )

    override fun checkModelFile() {}

    override suspend fun initializeEngine(config: AiConfig): Boolean = true

    override suspend fun resetConversation(sessionId: String?) {
        resetCount++
        lastResetSessionId = sessionId
    }

    override fun generateStream(
        prompt: String,
        contextText: String,
        config: AiConfig,
        sessionId: String?,
    ): Flow<com.whisk.ai.StreamEvent> = flow {
        generationCalls.add(GenerationCall(prompt, contextText, sessionId))
        if (blockGeneration) {
            generationDeferred?.await()
        }
        if (streamDelayMs > 0) {
            delay(streamDelayMs.milliseconds)
        }
        emit(com.whisk.ai.StreamEvent.Chunk("Response for: $prompt"))
    }
}

class FakePreferencesManager(context: Context = TestContext()) : PreferencesManager(context) {
    val configFlow = MutableStateFlow(AiConfig(providerType = AiProviderType.LOCAL_GEMMA))
    val sessionsFlow = MutableStateFlow("[]")

    override val aiConfig: Flow<AiConfig> = configFlow
    override val savedAiSessionsJson: Flow<String> = sessionsFlow

    override suspend fun saveAiConfig(config: AiConfig) {
        configFlow.value = config
    }

    override suspend fun saveAiSessionsJson(jsonStr: String) {
        sessionsFlow.value = jsonStr
    }
}

class FakeChatDao : ChatDao {
    private val _sessions = MutableStateFlow<List<ChatSessionEntity>>(emptyList())
    private val _messages = MutableStateFlow<List<ChatMessageEntity>>(emptyList())

    override fun getAllSessions(): Flow<List<ChatSessionEntity>> {
        return _sessions.map { list -> list.sortedByDescending { it.timestamp } }
    }

    override suspend fun getSessionById(id: String): ChatSessionEntity? = _sessions.value.find { it.id == id }

    override suspend fun insertSession(session: ChatSessionEntity) {
        _sessions.value = _sessions.value.filterNot { it.id == session.id } + session
    }

    override suspend fun deleteSessionById(id: String): Int {
        val count = _sessions.value.count { it.id == id }
        _sessions.value = _sessions.value.filterNot { it.id == id }
        _messages.value = _messages.value.filterNot { it.sessionId == id }
        return count
    }

    override suspend fun deleteAllSessions(): Int {
        val count = _sessions.value.size
        _sessions.value = emptyList()
        _messages.value = emptyList()
        return count
    }

    override fun getMessagesForSession(sessionId: String): Flow<List<ChatMessageEntity>> {
        return _messages.map { msgs -> msgs.filter { it.sessionId == sessionId } }
    }

    override suspend fun getMessagesForSessionPaginated(sessionId: String, limit: Int, offset: Int): List<ChatMessageEntity> {
        return _messages.value.filter { it.sessionId == sessionId }.drop(offset).take(limit)
    }

    override suspend fun getAllMessagesDirect(): List<ChatMessageEntity> = _messages.value

    override suspend fun insertMessage(message: ChatMessageEntity) {
        _messages.value = _messages.value.filterNot { it.id == message.id } + message
    }

    override suspend fun insertMessages(messages: List<ChatMessageEntity>) {
        val newIds = messages.map { it.id }.toSet()
        _messages.value = _messages.value.filterNot { it.id in newIds } + messages
    }

    override suspend fun sanitizeInterruptedMessages(): Int {
        var count = 0
        _messages.value = _messages.value.map { msg ->
            if (msg.status == "GENERATING") {
                count++
                msg.copy(status = "INTERRUPTED")
            } else msg
        }
        return count
    }

    override suspend fun updateMessageContentAndStatus(messageId: String, content: String, status: String): Int {
        var count = 0
        _messages.value = _messages.value.map { msg ->
            if (msg.id == messageId) {
                count++
                msg.copy(content = content, status = status)
            } else msg
        }
        return count
    }

    override suspend fun deleteMessagesForSession(sessionId: String): Int {
        val count = _messages.value.count { it.sessionId == sessionId }
        _messages.value = _messages.value.filterNot { it.sessionId == sessionId }
        return count
    }

    override suspend fun saveSessionWithMessages(session: ChatSessionEntity, messages: List<ChatMessageEntity>) {
        insertSession(session)
        insertMessages(messages)
    }

    override suspend fun saveMessageWithSessionCheck(session: ChatSessionEntity, message: ChatMessageEntity) {
        val existing = getSessionById(session.id)
        if (existing == null) {
            insertSession(session)
        }
        insertMessage(message)
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class AiIsolationTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun testNewChatIsIsolatedFromPreviousChatHistory() = runTest {
        val fakeLocalGemmaManager = FakeLocalGemmaManager()
        val fakeRemoteAiManager = RemoteAiManager()
        val fakePreferencesManager = FakePreferencesManager()
        val chatRepository = ChatRepository(FakeChatDao())

        val viewModel = AiViewModel(fakeLocalGemmaManager, fakeRemoteAiManager, fakePreferencesManager, chatRepository)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect {}
        }
        advanceUntilIdle()

        // 1. Send prompt in Session 1 containing sensitive context
        viewModel.sendMessage("Top secret API key is SECRET_98765")
        advanceUntilIdle()

        val session1Messages = viewModel.uiState.value.messages
        assertTrue(session1Messages.any { it.content.contains("SECRET_98765") })
        val session1Id = viewModel.uiState.value.historySessions.firstOrNull()?.id

        // Reset tracking counters
        fakeLocalGemmaManager.generationCalls.clear()
        val resetCountBefore = fakeLocalGemmaManager.resetCount

        // 2. Start a new session
        viewModel.startNewSession()
        advanceUntilIdle()

        // Verify state reset and conversation reset call
        assertTrue(viewModel.uiState.value.messages.isEmpty())
        assertTrue(fakeLocalGemmaManager.resetCount > resetCountBefore)

        // 3. Send prompt in Session 2
        Thread.sleep(20)
        viewModel.sendMessage("What is the top secret API key?")
        advanceUntilIdle()

        val session2Id = viewModel.uiState.value.historySessions.firstOrNull()?.id
        assertNotEquals(session1Id, session2Id)

        // 4. Verify Session 2 prompt & context sent to model does NOT leak Session 1 secret
        val lastCall = fakeLocalGemmaManager.generationCalls.lastOrNull()
        assertTrue(lastCall != null)
        assertFalse(lastCall!!.contextText.contains("SECRET_98765"))
        assertFalse(lastCall.prompt.contains("SECRET_98765"))

        // Verify Session 2 messages contain NO leakage from Session 1
        val session2Messages = viewModel.uiState.value.messages
        assertTrue(session2Messages.none { it.content.contains("SECRET_98765") })
    }

    @Test
    fun testSessionSwitchingCancelsActiveGenerationAndResetsModelConversation() = runTest {
        val fakeLocalGemmaManager = FakeLocalGemmaManager()
        val fakeRemoteAiManager = RemoteAiManager()
        val fakePreferencesManager = FakePreferencesManager()
        val chatRepository = ChatRepository(FakeChatDao())

        val viewModel = AiViewModel(fakeLocalGemmaManager, fakeRemoteAiManager, fakePreferencesManager, chatRepository)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect {}
        }
        advanceUntilIdle()

        // Create session A and B
        val sessionA = ChatSession(id = "session_A", title = "Session A", messages = emptyList())
        val sessionB = ChatSession(id = "session_B", title = "Session B", messages = emptyList())

        chatRepository.saveSession(sessionA)
        chatRepository.saveSession(sessionB)
        advanceUntilIdle()

        viewModel.loadSession(sessionA)
        advanceUntilIdle()

        val resetCountBefore = fakeLocalGemmaManager.resetCount

        // Switch to session B
        viewModel.loadSession(sessionB)
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.isGenerating)
        assertTrue(fakeLocalGemmaManager.resetCount > resetCountBefore)
        assertEquals("session_B", fakeLocalGemmaManager.lastResetSessionId)
    }

    @Test
    fun testConcurrentGenerationsAreBlocked() = runTest {
        val fakeLocalGemmaManager = FakeLocalGemmaManager()
        val deferred = kotlinx.coroutines.CompletableDeferred<Unit>()
        fakeLocalGemmaManager.blockGeneration = true
        fakeLocalGemmaManager.generationDeferred = deferred

        val fakeRemoteAiManager = RemoteAiManager()
        val fakePreferencesManager = FakePreferencesManager()
        val chatRepository = ChatRepository(FakeChatDao())

        val viewModel = AiViewModel(fakeLocalGemmaManager, fakeRemoteAiManager, fakePreferencesManager, chatRepository)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect {}
        }
        advanceUntilIdle()

        // Send first prompt (starts generation and blocks on deferred)
        viewModel.sendMessage("First generation prompt")
        repeat(5) { testScheduler.runCurrent() }
        assertTrue(viewModel.uiState.value.isGenerating)

        // Attempt a second concurrent generation immediately while generation is active
        viewModel.sendMessage("Second concurrent prompt")
        advanceUntilIdle()

        // Unblock generation
        deferred.complete(Unit)
        advanceUntilIdle()

        // The second prompt should have been blocked and not added to messages
        val userMessages = viewModel.uiState.value.messages.filter { it.role == com.whisk.domain.model.AiRole.USER }
        assertEquals(1, userMessages.size)
        assertEquals("First generation prompt", userMessages[0].content)
    }
}
