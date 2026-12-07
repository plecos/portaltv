package com.portal.tv.search

import com.portal.tv.search.Sse.text
import org.json.JSONObject

/** Reads the list of models an OpenAI-compatible server offers. Free of Android types so it can be unit tested. */
object ModelList {

    /** The address that lists models, for a server address such as "http://192.168.1.5:11434/v1". */
    fun url(base: String): String {
        val trimmed = base.trim().trimEnd('/').removeSuffix("/chat/completions").trimEnd('/')
        return "$trimmed/models"
    }

    /**
     * The headers for asking [provider] for its models. Anthropic's OpenAI-compatible layer covers chat only, so its
     * models come from its own API, which takes the key as `x-api-key` with a version; it answers in the same
     * `{"data": [{"id": ...}]}` shape.
     */
    fun headers(provider: AiProvider, apiKey: String?): Map<String, String> = when {
        apiKey.isNullOrEmpty() -> emptyMap()
        provider == AiProvider.ANTHROPIC -> mapOf("x-api-key" to apiKey, "anthropic-version" to "2023-06-01")
        else -> mapOf("Authorization" to "Bearer $apiKey")
    }

    /**
     * The address to ask [provider] for its models. Anthropic's own list comes in pages of 20 unless asked for more.
     */
    fun url(base: String, provider: AiProvider): String =
        if (provider == AiProvider.ANTHROPIC) url(base) + "?limit=1000" else url(base)

    /**
     * Models a hosted service lists that can't chat: speech, pictures, embeddings and the like. Local servers list only
     * what they run, so nothing is left out for them.
     */
    private val notChat = listOf(
        "embed", "tts", "whisper", "transcribe", "dall-e", "image", "moderation", "realtime", "audio", "aqa", "imagen", "veo", "sora"
    )

    /** The model names in a `/models` response, sorted, or an empty list if it can't be read. */
    fun parse(json: String, provider: AiProvider = AiProvider.CUSTOM): List<String> = try {
        val data = JSONObject(json).optJSONArray("data")
        (0 until (data?.length() ?: 0))
            .mapNotNull { data!!.optJSONObject(it)?.text("id")?.takeIf { id -> id.isNotEmpty() } }
            // Gemini lists "models/gemini-…"; its chat takes the bare name too, which is easier to read.
            .map { it.removePrefix("models/") }
            .filter { id -> provider == AiProvider.CUSTOM || notChat.none { id.lowercase().contains(it) } }
            .distinct()
            .sortedBy { it.lowercase() }
    } catch (e: Exception) {
        emptyList()
    }
}
