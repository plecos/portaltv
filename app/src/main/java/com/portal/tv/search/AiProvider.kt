package com.portal.tv.search

import com.portal.tv.R
import com.portal.tv.text.str
import java.net.URI

/**
 * Where the AI runs: one of the hosted services Portal knows, each through its OpenAI-compatible chat address, or the
 * person's own server. Free of Android types so it can be unit tested.
 */
enum class AiProvider(
    private val brand: String,
    /** The service's OpenAI-compatible address; null for [CUSTOM], where the person types their own. */
    val baseUrl: String?,
    /** Where to make a key, shown as a QR code since the TV can't open it. */
    val keyPage: String?,
    /** The context size to start with when this service is picked. */
    val defaultContextTokens: Int,
) {
    OPENAI("OpenAI", "https://api.openai.com/v1", "https://platform.openai.com/api-keys", 128_000),
    ANTHROPIC("Anthropic (Claude)", "https://api.anthropic.com/v1", "https://platform.claude.com/keys/api-keys", 128_000),
    GEMINI("Google Gemini", "https://generativelanguage.googleapis.com/v1beta/openai", "https://aistudio.google.com/apikey", 128_000),
    OPENROUTER("OpenRouter", "https://openrouter.ai/api/v1", "https://openrouter.ai/settings/keys", 128_000),
    CUSTOM("", null, null, 8_000);

    /** What it is called in Settings: the service's own name, or "Your own server". */
    val label: String get() = if (this == CUSTOM) str(R.string.your_own_server) else brand

    /** Hosted services always need a key; many servers on a home network need none. */
    val needsKey: Boolean get() = this != CUSTOM

    /** A hosted service ends its answers properly, so there's no point asking it whether it is still busy. */
    val reportsStatus: Boolean get() = this == CUSTOM

    /** The name to use in messages: "OpenAI", or "The server" for the person's own. */
    val speaker: String get() = if (this == CUSTOM) str(R.string.server) else brand.substringBefore(" (")

    companion object {
        /** The service an address belongs to, so a typed-in "https://api.openai.com/v1" is treated as OpenAI. */
        fun forBase(base: String): AiProvider {
            val host = try { URI(base.trim()).host?.lowercase() } catch (e: Exception) { null } ?: return CUSTOM
            return entries.firstOrNull { p -> p.baseUrl != null && URI(p.baseUrl).host == host } ?: CUSTOM
        }
    }
}
