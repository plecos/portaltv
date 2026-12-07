package com.portal.tv.search

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.URLDecoder

class AiReportTest {

    private fun fields(body: String): Map<String, String> = body.split("&").associate { pair ->
        val (name, value) = pair.split("=", limit = 2)
        name to URLDecoder.decode(value, Charsets.UTF_8)
    }

    @Test
    fun sendsTheExchangeTheModelTheHostAndTheVersion() {
        val f = fields(AiReport.body("Is it raining?", "Yes & no: *maybe*", "gpt-x", "https://api.example.com/v1?key=abc", "2.1.300"))
        assertEquals("Is it raining?", f[AiReport.FIELD_QUESTION])
        assertEquals("Yes & no: *maybe*", f[AiReport.FIELD_ANSWER])
        assertEquals("gpt-x", f[AiReport.FIELD_MODEL])
        assertEquals("api.example.com", f[AiReport.FIELD_SERVER])
        assertEquals("2.1.300", f[AiReport.FIELD_VERSION])
        assertEquals(5, f.size)
    }

    @Test
    fun neverSendsTheServerAddressBeyondItsHost() {
        val body = AiReport.body("q", "a", "m", "https://user:sk-secret@api.example.com:8443/v1/path?api_key=sk-secret2", "1")
        assertFalse(body.contains("sk-secret"))
        assertFalse(body.contains("8443"))
        assertFalse(body.contains("path"))
        assertEquals("api.example.com", fields(body)[AiReport.FIELD_SERVER])
    }

    @Test
    fun aServerAtHomeIsNotNamed() {
        assertEquals("a server on the person's own network", AiReport.serverLabel("http://192.168.1.5:11434/v1"))
        assertEquals("a server on the person's own network", AiReport.serverLabel("http://ollama.local:11434/v1"))
        assertEquals("unknown", AiReport.serverLabel("not a url"))
    }

    @Test
    fun aBlankModelIsSentAsTheDefault() {
        assertEquals(Endpoint.DEFAULT_MODEL, fields(AiReport.body("q", "a", " ", "https://x.example/v1", "1"))[AiReport.FIELD_MODEL])
    }

    @Test
    fun longTextIsCut() {
        val long = "x".repeat(AiReport.MAX_FIELD + 50)
        val answer = fields(AiReport.body("q", long, "m", "https://x.example/v1", "1"))[AiReport.FIELD_ANSWER]!!
        assertTrue(answer.endsWith(" [cut]"))
        assertEquals(AiReport.MAX_FIELD + " [cut]".length, answer.length)
    }
}
