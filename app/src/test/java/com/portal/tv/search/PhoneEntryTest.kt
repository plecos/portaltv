package com.portal.tv.search

import com.portal.tv.text.TestStrings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream

class PhoneEntryTest {

    init { TestStrings.use() }

    private val token = "abc123"
    private fun respond(method: String, path: String, body: String = "") =
        PhoneEntry.Page.respond(PhoneEntry.Request(method, path, body), token, "Your <OpenAI> API key")

    @Test
    fun theRightPathShowsTheForm() {
        val r = respond("GET", "/abc123")
        assertEquals(200, r.status)
        assertNull(r.value)
        assertTrue(r.html.contains("<form method=\"post\">"))
        // The title is escaped.
        assertTrue(r.html.contains("Your &lt;OpenAI&gt; API key"))
    }

    @Test
    fun anyOtherPathIsNotFound() {
        assertEquals(404, respond("GET", "/").status)
        assertEquals(404, respond("GET", "/abc12").status)
        assertEquals(404, respond("POST", "/wrong", "value=sk-1").status)
        assertNull(respond("POST", "/wrong", "value=sk-1").value)
    }

    @Test
    fun aPostedValueIsDecodedAndTrimmed() {
        val r = respond("POST", "/abc123", "value=+sk-ant-%2Fx%3D1%0A")
        assertEquals("sk-ant-/x=1", r.value)
    }

    @Test
    fun anEmptyPostShowsTheFormAgain() {
        val r = respond("POST", "/abc123", "value=")
        assertNull(r.value)
        assertTrue(r.html.contains("Paste the key first"))
    }

    @Test
    fun otherMethodsAndBrokenRequestsAreRefused() {
        assertEquals(405, respond("PUT", "/abc123").status)
        assertEquals(400, PhoneEntry.Page.respond(null, token, "t").status)
    }

    @Test
    fun formValueFindsTheField() {
        assertEquals("x", PhoneEntry.Page.formValue("a=1&value=x&b=2"))
        assertNull(PhoneEntry.Page.formValue("a=1"))
    }

    @Test
    fun requestsAreReadWithTheirBody() {
        val raw = "POST /abc123 HTTP/1.1\r\nHost: tv\r\ncontent-length: 7\r\n\r\nvalue=kEXTRA"
        val r = PhoneEntry.readRequest(ByteArrayInputStream(raw.toByteArray()))!!
        assertEquals("POST", r.method)
        assertEquals("/abc123", r.path)
        assertEquals("value=k", r.body)
    }

    @Test
    fun oversizedOrCutOffRequestsAreDropped() {
        assertNull(PhoneEntry.readRequest(ByteArrayInputStream("POST / HTTP/1.1\r\nContent-Length: 999999\r\n\r\n".toByteArray())))
        assertNull(PhoneEntry.readRequest(ByteArrayInputStream("GET / HTTP/1.1\r\n".toByteArray())))
        assertFalse(PhoneEntry.readRequest(ByteArrayInputStream("GET /x HTTP/1.1\r\n\r\n".toByteArray())) == null)
    }
}
