package com.portal.tv.support

import android.content.Context
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * The thank-you page: people who left the listed tip may give a name of their choosing, which Portal sends to a Google Form
 * that Portal's developer reads. The developer checks the order number in the Play Console, reads the name, and adds it to
 * `site/thanks.json`, which getportaltv.net/thanks shows and Portal shows in About. Nothing is sent unless the person types
 * a name and chooses to send it, and nothing else is sent with it but the order number and Portal's version.
 */
object Supporters {

    /**
     * The form ("Portal supporters", owned by Portal's Google account) and the `entry.<n>` name of each of its questions, read
     * from the public form. Placeholders here (FORM_ID) make Portal say names can't be sent yet.
     */
    internal const val FORM_URL = "https://docs.google.com/forms/d/e/1FAIpQLScltmdCPxJdQIKltuPYsNHUyh-QmqLhplNm48MHakZyCdJQdA/formResponse"
    internal const val FIELD_NAME = "entry.718531416"
    internal const val FIELD_ORDER = "entry.2076951087"
    internal const val FIELD_VERSION = "entry.944132085"

    /** The published list. */
    const val LIST_URL = "https://getportaltv.net/thanks.json"
    const val PAGE_URL = "https://getportaltv.net/thanks.html"

    /** The longest name shown. */
    const val MAX_NAME = 40

    private const val PREFS = "portal_support"
    private const val KEY_UNNAMED = "unnamed_orders"

    fun canSend(): Boolean = !FORM_URL.contains("FORM_ID")

    /** The name as it would be listed: one line, spaces tidied, at most [MAX_NAME] characters. Null when there is nothing left. */
    fun clean(name: String): String? =
        name.replace(Regex("\\s+"), " ").trim().take(MAX_NAME).trim().takeIf { it.isNotEmpty() }

    /** The form's body, each field URL-encoded. Pure, so it can be tested. */
    internal fun body(name: String, orderId: String, version: String): String = listOf(
        FIELD_NAME to name,
        FIELD_ORDER to orderId,
        FIELD_VERSION to version,
    ).joinToString("&") { (field, value) -> "$field=" + URLEncoder.encode(value, Charsets.UTF_8) }

    /** Sends a name for the listed tip with order number [orderId]. Blocks, so not on the main thread. True if the form took it. */
    fun send(name: String, orderId: String, version: String): Boolean {
        if (!canSend()) return false
        val bytes = body(name, orderId, version).toByteArray(Charsets.UTF_8)
        val connection = URL(FORM_URL).openConnection() as HttpURLConnection
        return try {
            connection.requestMethod = "POST"
            connection.connectTimeout = 10_000
            connection.readTimeout = 15_000
            connection.doOutput = true
            connection.instanceFollowRedirects = false
            connection.setRequestProperty("Content-Type", "application/x-www-form-urlencoded; charset=utf-8")
            connection.setFixedLengthStreamingMode(bytes.size)
            connection.outputStream.use { it.write(bytes) }
            connection.responseCode in 200..399
        } catch (e: Exception) {
            false
        } finally {
            connection.disconnect()
        }
    }

    // ---------- Listed tips still without a name ----------

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** Order numbers of listed tips whose giver hasn't sent a name or said no, so About can offer to add one later. */
    fun unnamed(context: Context): Set<String> = prefs(context).getStringSet(KEY_UNNAMED, emptySet()) ?: emptySet()

    fun rememberUnnamed(context: Context, orderId: String) =
        prefs(context).edit().putStringSet(KEY_UNNAMED, unnamed(context) + orderId).apply()

    fun forget(context: Context, orderId: String) =
        prefs(context).edit().putStringSet(KEY_UNNAMED, unnamed(context) - orderId).apply()

    // ---------- The published list ----------

    /** Reads the names from the published list. Pure, so it can be tested. Anything malformed is skipped. */
    internal fun parse(json: String): List<String> {
        val list = runCatching { JSONObject(json).optJSONArray("supporters") }.getOrNull() ?: return emptyList()
        return (0 until list.length()).mapNotNull { list.optString(it, "").let(::clean) }
    }

    /** The supporters listed on getportaltv.net/thanks. Blocks, so not on the main thread. Empty when it can't be read. */
    fun fetch(): List<String> {
        val connection = URL(LIST_URL).openConnection() as HttpURLConnection
        return try {
            connection.connectTimeout = 10_000
            connection.readTimeout = 15_000
            if (connection.responseCode != 200) emptyList()
            else parse(connection.inputStream.bufferedReader().use { it.readText().take(500_000) })
        } catch (e: Exception) {
            emptyList()
        } finally {
            connection.disconnect()
        }
    }
}
