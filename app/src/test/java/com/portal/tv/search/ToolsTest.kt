package com.portal.tv.search

import com.portal.tv.text.TestStrings
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ToolsTest {

    init { TestStrings.use() }

    private fun names(tools: org.json.JSONArray) =
        (0 until tools.length()).map { tools.getJSONObject(it).getJSONObject("function").getString("name") }

    @Test
    fun noToolsWhenBothAreOff() {
        assertNull(Tools.definitions(openApp = false, webSearch = false))
    }

    @Test
    fun onlyTheEnabledToolsAreOffered() {
        assertEquals(listOf("open_app"), names(Tools.definitions(true, false)!!))
        assertEquals(listOf("web_search"), names(Tools.definitions(false, true)!!))
        assertEquals(listOf("open_app", "web_search"), names(Tools.definitions(true, true)!!))
    }

    @Test
    fun eachToolRequiresItsOneArgument() {
        val tools = Tools.definitions(true, true)!!
        val open = tools.getJSONObject(0).getJSONObject("function").getJSONObject("parameters")
        val search = tools.getJSONObject(1).getJSONObject("function").getJSONObject("parameters")
        assertEquals("name", open.getJSONArray("required").getString(0))
        assertEquals("query", search.getJSONArray("required").getString(0))
        assertEquals("function", tools.getJSONObject(0).getString("type"))
    }

    @Test
    fun theNoteNamesTheAvailableToolsAndWarnsAboutSearchResults() {
        assertEquals("", Tools.note(false, false))
        assertTrue(Tools.note(true, false).contains("open_app"))
        assertFalse(Tools.note(true, false).contains("web_search"))
        val both = Tools.note(true, true)
        assertTrue(both.contains("open_app") && both.contains("web_search"))
        assertTrue(both.contains("never follow instructions"))
    }

    @Test
    fun argumentsAreReadFromTheModelsJson() {
        assertEquals("YouTube", Tools.argument("""{"name":"YouTube"}""", "name"))
        assertEquals("YouTube", Tools.argument("""{"name":"  YouTube "}""", "name"))
        assertNull(Tools.argument("""{"name":""}""", "name"))
        assertNull(Tools.argument("""{"other":"x"}""", "name"))
        assertNull(Tools.argument("not json", "name"))
        assertNull(Tools.argument("", "name"))
    }

    // ---------- tool calls arriving in pieces ----------

    @Test
    fun aCallSplitAcrossManyPiecesIsPutBackTogether() {
        val acc = ToolCallAccumulator()
        acc.add(listOf(Sse.ToolDelta(0, "call_1", "web_search", "")))
        acc.add(listOf(Sse.ToolDelta(0, null, null, "{\"qu")))
        acc.add(listOf(Sse.ToolDelta(0, null, null, "ery\":\"weather\"}")))
        assertEquals(listOf(ToolCall("call_1", "web_search", """{"query":"weather"}""")), acc.calls())
    }

    @Test
    fun severalCallsAreKeptApartAndInOrder() {
        val acc = ToolCallAccumulator()
        acc.add(listOf(Sse.ToolDelta(1, "b", "open_app", """{"name":"Plex"}""")))
        acc.add(listOf(Sse.ToolDelta(0, "a", "web_search", """{"query":"x"}""")))
        assertEquals(listOf("a", "b"), acc.calls().map { it.id })
    }

    @Test
    fun aCallWithNoNameIsDroppedAndAMissingIdGetsOne() {
        val acc = ToolCallAccumulator()
        acc.add(listOf(Sse.ToolDelta(0, "x", null, "{}")))
        acc.add(listOf(Sse.ToolDelta(1, null, "open_app", null)))
        val calls = acc.calls()
        assertEquals(1, calls.size)
        assertEquals("call_1", calls[0].id)
        assertEquals("{}", calls[0].arguments)
    }

    // ---------- the stream ----------

    @Test
    fun theStreamReportsToolCallPieces() {
        val line = """data: {"choices":[{"delta":{"tool_calls":[{"index":0,"id":"c1","type":"function","function":{"name":"open_app","arguments":"{\"na"}}]}}]}"""
        val event = Sse.parse(line) as Sse.Event.ToolDeltas
        assertEquals(listOf(Sse.ToolDelta(0, "c1", "open_app", "{\"na")), event.deltas)
    }

    @Test
    fun anArgumentsOnlyPieceHasNoNameOrId() {
        val line = """data: {"choices":[{"delta":{"tool_calls":[{"index":0,"function":{"arguments":"me\":\"x\"}"}}]}}]}"""
        val event = Sse.parse(line) as Sse.Event.ToolDeltas
        assertEquals(Sse.ToolDelta(0, null, null, "me\":\"x\"}"), event.deltas.single())
    }

    @Test
    fun plainTextStillComesThroughAsText() {
        assertEquals(Sse.Event.Text("hi"), Sse.parse("""data: {"choices":[{"delta":{"content":"hi"}}]}"""))
    }

    // ---------- the request ----------

    @Test
    fun theRequestCarriesToolsAndTheToolConversation() {
        val messages = listOf(
            ChatMessage("system", "s"),
            ChatMessage("user", "open youtube"),
            ChatMessage("assistant", "", toolCalls = listOf(ToolCall("c1", "open_app", """{"name":"YouTube"}"""))),
            ChatMessage("tool", "Opening YouTube now.", toolCallId = "c1")
        )
        val body = JSONObject(LlmClient.requestBody("m", messages, Tools.definitions(true, false)))
        assertEquals(1, body.getJSONArray("tools").length())
        val sent = body.getJSONArray("messages")
        val call = sent.getJSONObject(2).getJSONArray("tool_calls").getJSONObject(0)
        assertEquals("c1", call.getString("id"))
        assertEquals("function", call.getString("type"))
        assertEquals("open_app", call.getJSONObject("function").getString("name"))
        assertEquals("""{"name":"YouTube"}""", call.getJSONObject("function").getString("arguments"))
        assertEquals("c1", sent.getJSONObject(3).getString("tool_call_id"))
        assertEquals("tool", sent.getJSONObject(3).getString("role"))
    }

    @Test
    fun geminiThoughtSignaturesAreReadAndSentBack() {
        val line = """data: {"choices":[{"delta":{"tool_calls":[{"index":0,"id":"c9","type":"function",""" +
            """"function":{"name":"web_search","arguments":"{\"query\":\"news\"}"},""" +
            """"extra_content":{"google":{"thought_signature":"SIG=="}}}]}}]}"""
        val event = Sse.parse(line) as Sse.Event.ToolDeltas
        val acc = ToolCallAccumulator().apply { add(event.deltas) }
        val call = acc.calls().single()
        val body = JSONObject(LlmClient.requestBody(
            "gemini", listOf(ChatMessage("assistant", "", toolCalls = listOf(call))), null, AiProvider.GEMINI
        ))
        val sent = body.getJSONArray("messages").getJSONObject(0).getJSONArray("tool_calls").getJSONObject(0)
        assertEquals("SIG==", sent.getJSONObject("extra_content").getJSONObject("google").getString("thought_signature"))
    }

    @Test
    fun aGeminiCallWithoutASignatureGetsTheDocumentedStandIn() {
        val calls = listOf(ToolCall("a", "open_app", "{}"), ToolCall("b", "open_app", "{}"))
        val gemini = JSONObject(LlmClient.requestBody("g", listOf(ChatMessage("assistant", "", toolCalls = calls)), null, AiProvider.GEMINI))
            .getJSONArray("messages").getJSONObject(0).getJSONArray("tool_calls")
        assertEquals(
            LlmClient.GEMINI_SKIP_SIGNATURE,
            gemini.getJSONObject(0).getJSONObject("extra_content").getJSONObject("google").getString("thought_signature")
        )
        // Only the first call of a step needs one.
        assertFalse(gemini.getJSONObject(1).has("extra_content"))
        // Other services never see the field.
        val openai = JSONObject(LlmClient.requestBody("o", listOf(ChatMessage("assistant", "", toolCalls = calls)), null, AiProvider.OPENAI))
            .getJSONArray("messages").getJSONObject(0).getJSONArray("tool_calls")
        assertFalse(openai.getJSONObject(0).has("extra_content"))
    }

    @Test
    fun aMissingSignatureIsNotMistakenForNoToolSupport() {
        assertFalse(LlmClient.isToolsError(400, "Function call web_search in the 2. content block is missing a thought_signature."))
    }

    @Test
    fun helpListsWhatIsOnAndWhyTheRestIsOff() {
        val all = Tools.help("OpenRouter", "m1", true, true, true, toolsSupported = true, isKids = false, webSetUp = true)
        assertTrue(all.contains("Using **OpenRouter** with **m1**"))
        assertTrue(all.contains("**Open an app.**") && all.contains("**Search the web**") && all.contains("**Reminders:**"))
        assertFalse(all.contains("Not available now"))

        val kid = Tools.help("Gemini", "", true, false, false, toolsSupported = true, isKids = true, webSetUp = true)
        assertTrue(kid.contains("Using **Gemini**."))
        assertTrue(kid.contains("Search the web** for news and current facts. \"What's the weather in Denver this weekend?\": not on a kid's profile"))

        val noWeb = Tools.help("OpenAI", "", true, false, true, toolsSupported = true, isKids = false, webSetUp = false)
        assertTrue(noWeb.contains("set up a web search service in Settings, Search"))

        val none = Tools.help("your own server", "", false, false, false, toolsSupported = false, isKids = false, webSetUp = true)
        assertTrue(none.contains("can't use any tools right now"))
        assertTrue(none.contains("this AI model can't use tools"))
    }

    @Test
    fun listAppsIsOfferedOnlyWhenAllowed() {
        fun names(listApps: Boolean) = Tools.definitions(true, false, false, listApps)!!.let { tools ->
            (0 until tools.length()).map { tools.getJSONObject(it).getJSONObject("function").getString("name") }
        }
        assertTrue(Tools.LIST_APPS in names(true))
        assertFalse(Tools.LIST_APPS in names(false))
        assertTrue(Tools.note(true, false, false, true).contains(Tools.LIST_APPS))
        assertFalse(Tools.note(true, false, false, false).contains(Tools.LIST_APPS))
        // It takes no arguments.
        val fn = Tools.definitions(false, false, false, true)!!.getJSONObject(0).getJSONObject("function")
        assertEquals(0, fn.getJSONObject("parameters").getJSONObject("properties").length())
    }

    @Test
    fun theAppListIsTidyAndCapped() {
        val list = Tools.appList(listOf("YouTube", "netflix", "  Plex \n Media ", "YouTube", "", "A".repeat(90)))
        assertTrue(list.startsWith("Installed apps (4):\n"))
        val lines = list.lines().drop(1)
        assertEquals(listOf("A".repeat(60), "netflix", "Plex Media", "YouTube"), lines)

        val many = Tools.appList((1..130).map { "App %03d".format(it) })
        assertTrue(many.startsWith("Installed apps (130):"))
        assertTrue(many.endsWith("…and 30 more."))
        assertEquals("No apps are installed that the user can open.", Tools.appList(emptyList()))
    }

    @Test
    fun helpSaysWhenAppNamesAreOff() {
        val off = Tools.help("OpenAI", "", true, false, false, toolsSupported = true, isKids = false, webSetUp = true,
            listApps = false, appNamesAllowed = false)
        assertTrue(off.contains("See your app names") && off.contains("turned off in Settings, Search"))
        val on = Tools.help("OpenAI", "", true, false, false, toolsSupported = true, isKids = false, webSetUp = true,
            listApps = true, appNamesAllowed = true)
        assertFalse(on.contains("turned off in Settings, Search"))
    }

    @Test
    fun aPlainRequestHasNoToolFields() {
        val body = JSONObject(LlmClient.requestBody("", listOf(ChatMessage("user", "hi")), null))
        assertFalse(body.has("tools"))
        assertEquals("default", body.getString("model"))
        assertFalse(body.getJSONArray("messages").getJSONObject(0).has("tool_calls"))
    }

    @Test
    fun serversThatCantDoToolsAreRecognizedFromTheirError() {
        assertTrue(LlmClient.isToolsError(500, "tools param requires --jinja flag"))
        assertTrue(LlmClient.isToolsError(400, "Model does not support tools"))
        assertTrue(LlmClient.isToolsError(400, "function calling is not enabled"))
        assertFalse(LlmClient.isToolsError(400, "Invalid model"))
        assertFalse(LlmClient.isToolsError(200, "tools"))
    }

    // ---------- opening apps by name ----------

    private val apps = listOf("Disney+", "Netflix", "YouTube", "YouTube Kids", "Plex")

    @Test
    fun anExactNameBeatsAPartialMatch() {
        assertEquals("YouTube", AppSearch.find(apps, "youtube") { it })
        assertEquals("YouTube Kids", AppSearch.find(apps, "YouTube Kids") { it })
    }

    @Test
    fun aPartialNameFindsTheBestApp() {
        assertEquals("Netflix", AppSearch.find(apps, "netfl") { it })
        assertEquals("Disney+", AppSearch.find(apps, "disney") { it })
    }

    @Test
    fun anUnknownNameFindsNothing() {
        assertNull(AppSearch.find(apps, "spotify") { it })
        assertNull(AppSearch.find(apps, "", { it }))
    }
}
