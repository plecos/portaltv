package com.portal.tv.search

import com.portal.tv.text.TestStrings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AiProviderTest {

    init { TestStrings.use() }

    @Test
    fun everyHostedServiceHasAUsableAddressAndAKeyPage() {
        AiProvider.entries.filter { it != AiProvider.CUSTOM }.forEach {
            assertNull(it.name, Endpoint.problem(it.baseUrl!!))
            assertTrue(it.name, it.keyPage!!.startsWith("https://"))
            assertTrue(it.needsKey)
            assertFalse(it.reportsStatus)
        }
    }

    @Test
    fun theOwnServerNeedsNoKeyAndIsAskedForItsStatus() {
        assertNull(AiProvider.CUSTOM.baseUrl)
        assertFalse(AiProvider.CUSTOM.needsKey)
        assertTrue(AiProvider.CUSTOM.reportsStatus)
    }

    @Test
    fun anAddressIsMatchedToItsService() {
        assertEquals(AiProvider.OPENAI, AiProvider.forBase("https://api.openai.com/v1"))
        assertEquals(AiProvider.OPENAI, AiProvider.forBase(" https://API.openai.com/v1/chat/completions "))
        assertEquals(AiProvider.ANTHROPIC, AiProvider.forBase("https://api.anthropic.com/v1/"))
        assertEquals(AiProvider.GEMINI, AiProvider.forBase("https://generativelanguage.googleapis.com/v1beta/openai"))
        assertEquals(AiProvider.OPENROUTER, AiProvider.forBase("https://openrouter.ai/api/v1"))
    }

    @Test
    fun anyOtherAddressIsTheOwnServer() {
        assertEquals(AiProvider.CUSTOM, AiProvider.forBase("http://192.168.1.5:11434/v1"))
        assertEquals(AiProvider.CUSTOM, AiProvider.forBase("https://openai.example.com/v1"))
        assertEquals(AiProvider.CUSTOM, AiProvider.forBase(""))
        assertEquals(AiProvider.CUSTOM, AiProvider.forBase("not an address"))
    }

    @Test
    fun errorsNameTheService() {
        assertEquals("Anthropic rejected the API key", LlmClient.errorText(401, "", AiProvider.ANTHROPIC))
        assertEquals("The server rejected the API key", LlmClient.errorText(401, "", AiProvider.CUSTOM))
        assertEquals("OpenRouter rejected the API key: User not found.", LlmClient.errorText(401, "User not found.", AiProvider.OPENROUTER))
        assertTrue(LlmClient.errorText(429, "", AiProvider.GEMINI).startsWith("Google Gemini says to slow down"))
        assertEquals("OpenAI had a problem (503)", LlmClient.errorText(503, "", AiProvider.OPENAI))
        assertEquals("bad request detail", LlmClient.errorText(400, "bad request detail", AiProvider.OPENAI))
    }
}
