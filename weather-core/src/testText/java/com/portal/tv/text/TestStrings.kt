package com.portal.tv.text

import org.w3c.dom.Element
import java.io.File
import java.util.Locale
import javax.xml.parsers.DocumentBuilderFactory

/**
 * The words on screen for unit tests, which have no Android resources: read straight from the modules' strings.xml files, so a
 * test checks the real wording. A test of anything that shows text starts with `init { TestStrings.use() }`.
 */
object TestStrings {

    const val ENGLISH = "values"
    const val SPANISH = "values-b+es+419"

    /** Each module's folder and the class its resource ids are in. A module's tests see its own and those it depends on. */
    val modules = mapOf(
        "app" to "com.portal.tv.R",
        "weather-extension" to "net.getportaltv.weather.R",
        "weather-core" to "net.getportaltv.weather.core.R"
    )

    fun use(folder: String = ENGLISH) = Strings.use(object : Strings.Source {
        override fun text(id: Int, args: Array<out Any?>): String {
            val text = named(id, "string") { strings(it, folder) }
            return if (args.isEmpty()) text else String.format(Locale.US, text, *args)
        }

        override fun plural(id: Int, count: Int, args: Array<out Any?>): String {
            val forms = named(id, "plurals") { plurals(it, folder) }
            return String.format(Locale.US, forms.getValue(if (count == 1) "one" else "other"), *args)
        }
    })

    /** Runs [block] with Spanish words on a TV set to Spanish (Mexico), then puts English back. */
    fun <T> inSpanish(block: () -> T): T {
        val before = Locale.getDefault()
        Locale.setDefault(Locale.forLanguageTag("es-MX"))
        use(SPANISH)
        try { return block() } finally {
            Locale.setDefault(before)
            use()
        }
    }

    fun strings(module: String, folder: String): Map<String, String> =
        elements(module, folder, "string").associate { it.getAttribute("name") to unescape(it.textContent) }

    fun plurals(module: String, folder: String): Map<String, Map<String, String>> =
        elements(module, folder, "plurals").associate { plural ->
            val items = plural.getElementsByTagName("item")
            plural.getAttribute("name") to (0 until items.length).map { items.item(it) as Element }
                .associate { it.getAttribute("quantity") to unescape(it.textContent) }
        }

    /** The names a translation leaves out on purpose. */
    fun untranslatable(module: String): Set<String> =
        elements(module, ENGLISH, "string").filter { it.getAttribute("translatable") == "false" }.map { it.getAttribute("name") }.toSet()

    private fun <T> named(id: Int, type: String, table: (String) -> Map<String, T>): T {
        for ((module, r) in modules) {
            val ids = try { Class.forName("$r\$$type") } catch (e: ClassNotFoundException) { continue }
            val name = ids.fields.firstOrNull { it.getInt(null) == id }?.name ?: continue
            table(module)[name]?.let { return it }
        }
        error("No $type has the id $id")
    }

    // Gradle runs a module's unit tests in that module's folder.
    private fun elements(module: String, folder: String, tag: String): List<Element> {
        val file = File("../$module/src/main/res/$folder/strings.xml")
        val nodes = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file).getElementsByTagName(tag)
        return (0 until nodes.length).map { nodes.item(it) as Element }
    }

    /** Android's rules for text in a resource file: quotes keep the spaces inside them, and a backslash escapes what follows. */
    private fun unescape(raw: String): String {
        val out = StringBuilder()
        var quoted = false
        var i = 0
        while (i < raw.length) {
            val c = raw[i++]
            when {
                c == '"' -> quoted = !quoted
                c == '\\' -> when (val next = raw[i++]) {
                    'n' -> out.append('\n')
                    'u' -> { out.append(raw.substring(i, i + 4).toInt(16).toChar()); i += 4 }
                    else -> out.append(next)
                }
                c.isWhitespace() && c != '\u00A0' && !quoted -> if (out.isNotEmpty() && !out.last().isWhitespace()) out.append(' ')
                else -> out.append(c)
            }
        }
        return out.toString()
    }
}
