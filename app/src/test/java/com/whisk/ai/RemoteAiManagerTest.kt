package com.whisk.ai

import com.whisk.domain.model.AiConfig
import com.whisk.domain.model.AiProviderType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RemoteAiManagerTest {

    @Test
    fun testGenerateStreamEmitsErrorWhenApiKeyMissing() = runTest {
        val manager = RemoteAiManager()
        val config = AiConfig(
            providerType = AiProviderType.OPENAI,
            apiKey = "",
        )

        val event = manager.generateStream("Hello", "", config).first()
        assertTrue("Event must be StreamEvent.Error when API key is missing", event is StreamEvent.Error)
        val errorEvent = event as StreamEvent.Error
        assertTrue(errorEvent.message.contains("API Key missing"))
    }

    @Test
    fun testCustomHttpsRequiresEndpointUrl() = runTest {
        val manager = RemoteAiManager()
        val config = AiConfig(
            providerType = AiProviderType.CUSTOM_HTTPS,
            apiKey = "test-key",
            customEndpoint = "",
        )

        val (success, message) = manager.testConnection(config)
        assertEquals(false, success)
        assertTrue(message.contains("Custom Endpoint URL is required"))

        val event = manager.generateStream("Hello", "", config).first()
        assertTrue("Event must be StreamEvent.Error when Custom Endpoint URL is missing", event is StreamEvent.Error)
    }
}
