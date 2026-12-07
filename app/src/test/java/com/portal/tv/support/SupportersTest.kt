package com.portal.tv.support

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SupportersTest {

    @Test fun `a name is one tidy line`() {
        assertEquals("Ken S.", Supporters.clean("  Ken \n  S.  "))
        assertNull(Supporters.clean(" \t\n "))
    }

    @Test fun `a long name is cut to the most that is shown`() {
        val cut = Supporters.clean("x".repeat(100))!!
        assertEquals(Supporters.MAX_NAME, cut.length)
    }

    @Test fun `the form gets the name, the order number and the version, and nothing else`() {
        val body = Supporters.body("Ken & co", "GPA.1234-5678", "2.1.300")
        val fields = body.split("&").map { it.substringBefore("=") }
        assertEquals(listOf(Supporters.FIELD_NAME, Supporters.FIELD_ORDER, Supporters.FIELD_VERSION), fields)
        assertTrue(body.contains("Ken+%26+co"))
        assertTrue(body.contains("GPA.1234-5678"))
    }

    @Test fun `the published list is read, skipping anything that isn't a name`() {
        val names = Supporters.parse("""{"supporters": ["Ana", "  ", 7, "The  Salters"]}""")
        assertEquals(listOf("Ana", "7", "The Salters"), names)
        assertTrue(Supporters.parse("not json").isEmpty())
        assertTrue(Supporters.parse("""{"other": []}""").isEmpty())
    }

    @Test fun `tips map to their Play products`() {
        assertEquals(Tip.LISTED, Tip.forProduct("tip_listed"))
        assertNull(Tip.forProduct("tip_unknown"))
        assertFalse(Tip.SMALL.listed)
    }
}
