package com.portal.tv.text

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Every language must have every phrase, with the same places for names and numbers: a missing one would crash or read wrong. */
class TranslationsTest {

    private val places = Regex("%(\\d+\\$)?[,.\\d]*[a-z]")
    private fun places(text: String) = places.findAll(text.replace("%%", "")).map { it.value }.toSortedSet()

    @Test
    fun spanishHasEveryPhraseAndNoOthers() {
        for (module in TestStrings.modules.keys) {
            val english = TestStrings.strings(module, TestStrings.ENGLISH).keys - TestStrings.untranslatable(module)
            assertEquals(module, english, TestStrings.strings(module, TestStrings.SPANISH).keys)
            assertEquals(module, TestStrings.plurals(module, TestStrings.ENGLISH).keys, TestStrings.plurals(module, TestStrings.SPANISH).keys)
        }
    }

    @Test
    fun spanishPutsTheSameThingsInEachPhrase() {
        for (module in TestStrings.modules.keys) {
            val english = TestStrings.strings(module, TestStrings.ENGLISH)
            for ((name, text) in TestStrings.strings(module, TestStrings.SPANISH)) {
                assertEquals("$module $name", places(english.getValue(name)), places(text))
            }
            val plurals = TestStrings.plurals(module, TestStrings.ENGLISH)
            for ((name, forms) in TestStrings.plurals(module, TestStrings.SPANISH)) {
                assertEquals("$module $name", setOf("one", "many", "other"), forms.keys)
                forms.forEach { (form, text) -> assertEquals("$module $name $form", places(plurals.getValue(name).getValue("other")), places(text)) }
            }
        }
    }

    /** Phrases are joined to what comes before and after them, so the spaces and line breaks at their ends matter. */
    @Test
    fun spanishKeepsTheSpacesAtTheEnds() {
        for (module in TestStrings.modules.keys) {
            val english = TestStrings.strings(module, TestStrings.ENGLISH)
            for ((name, text) in TestStrings.strings(module, TestStrings.SPANISH)) {
                val original = english.getValue(name)
                assertEquals("$module $name", original.takeWhile { it.isWhitespace() }, text.takeWhile { it.isWhitespace() })
                assertEquals("$module $name", original.takeLastWhile { it.isWhitespace() }, text.takeLastWhile { it.isWhitespace() })
            }
        }
    }

    /** Portal refuses an extension whose description is too long, in whatever language it is read. */
    @Test
    fun theWeatherExtensionsDescriptionFitsInEveryLanguage() {
        for (folder in listOf(TestStrings.ENGLISH, TestStrings.SPANISH)) {
            val text = TestStrings.strings("weather-extension", folder).getValue("ext_description")
            assertTrue("$folder: ${text.length}", text.length <= com.portal.tv.extensions.ManifestParser.MAX_DESCRIPTION)
        }
    }
}
