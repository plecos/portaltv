package com.portal.tv.search

import org.junit.Assert.assertEquals
import org.junit.Test

class ModelListTest {

    @Test
    fun theModelsAddressIsBuiltFromTheServerAddress() {
        assertEquals("http://192.168.1.5:8080/v1/models", ModelList.url("http://192.168.1.5:8080/v1"))
        assertEquals("http://192.168.1.5:8080/v1/models", ModelList.url("http://192.168.1.5:8080/v1/ "))
        assertEquals("https://api.openai.com/v1/models", ModelList.url("https://api.openai.com/v1"))
    }

    @Test
    fun anAddressThatEndsInTheChatPathStillFindsTheModels() {
        assertEquals("https://x.example/v1/models", ModelList.url("https://x.example/v1/chat/completions"))
    }

    @Test
    fun namesAreReadAndSorted() {
        val json = """{"object":"list","data":[{"id":"qwen2"},{"id":"Llama-3.1"},{"id":"gemma"}]}"""
        assertEquals(listOf("gemma", "Llama-3.1", "qwen2"), ModelList.parse(json))
    }

    @Test
    fun duplicatesAndBlankEntriesAreLeftOut() {
        val json = """{"data":[{"id":"a"},{"id":"a"},{"id":""},{"name":"no id"},5]}"""
        assertEquals(listOf("a"), ModelList.parse(json))
    }

    @Test
    fun unreadableResponsesGiveAnEmptyList() {
        assertEquals(emptyList<String>(), ModelList.parse(""))
        assertEquals(emptyList<String>(), ModelList.parse("not json"))
        assertEquals(emptyList<String>(), ModelList.parse("""{"data":"nope"}"""))
        assertEquals(emptyList<String>(), ModelList.parse("""{"models":[{"id":"x"}]}"""))
    }

    @Test
    fun anthropicIsAskedForAllItsModelsWithItsOwnKeyHeader() {
        assertEquals("https://api.anthropic.com/v1/models?limit=1000", ModelList.url("https://api.anthropic.com/v1", AiProvider.ANTHROPIC))
        assertEquals(
            mapOf("x-api-key" to "k", "anthropic-version" to "2023-06-01"),
            ModelList.headers(AiProvider.ANTHROPIC, "k")
        )
        assertEquals(mapOf("Authorization" to "Bearer k"), ModelList.headers(AiProvider.OPENAI, "k"))
        assertEquals(emptyMap<String, String>(), ModelList.headers(AiProvider.CUSTOM, null))
    }

    @Test
    fun hostedServicesListOnlyChatModels() {
        val json = """{"data":[{"id":"gpt-5"},{"id":"text-embedding-3-small"},{"id":"tts-1"},{"id":"whisper-1"},{"id":"dall-e-3"}]}"""
        assertEquals(listOf("gpt-5"), ModelList.parse(json, AiProvider.OPENAI))
        // A server of one's own lists only what it runs, so nothing is left out.
        assertEquals(5, ModelList.parse(json).size)
    }

    @Test
    fun geminiNamesLoseTheirPrefix() {
        val json = """{"data":[{"id":"models/gemini-2.5-flash"},{"id":"models/text-embedding-004"}]}"""
        assertEquals(listOf("gemini-2.5-flash"), ModelList.parse(json, AiProvider.GEMINI))
    }
}
