package com.portal.tv.search

import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.net.URLEncoder

/**
 * Reporting an AI answer someone found offensive or harmful, from the search itself (Google Play asks this of apps that show
 * generated content). The report goes to a Google Form that Portal's developer reads: the question, the answer, the model, the
 * server's host and Portal's version. Never the API key, the full server address or anything about the person or the TV.
 * Nothing is sent unless the person chooses Report and confirms.
 */
object AiReport {

    /**
     * The form ("Portal AI answer reports", owned by Portal's Google account) and the `entry.<n>` name of each of its questions,
     * read from the public form. The question and answer are paragraphs, the rest short answers; all but the version are
     * required, and [body] always fills them. Placeholders here (FORM_ID) make reporting say it isn't available.
     */
    internal const val FORM_URL = "https://docs.google.com/forms/d/e/1FAIpQLSf1wYanv30MjuBFGZO-V7lnfTKHftNPE9ypRKwlemCbLBvdiA/formResponse"
    internal const val FIELD_QUESTION = "entry.2012484681"
    internal const val FIELD_ANSWER = "entry.411554025"
    internal const val FIELD_MODEL = "entry.1387754515"
    internal const val FIELD_SERVER = "entry.772102959"
    internal const val FIELD_VERSION = "entry.1324117297"

    /** A form field holds at most this many characters; longer text is cut, and says so. */
    internal const val MAX_FIELD = 20_000

    /** Whether the form has been set up, so there is somewhere to send a report. */
    fun isAvailable(): Boolean = !FORM_URL.contains("FORM_ID")

    /**
     * Where the answer came from, as little as says it: the server's host for one on the internet, or just "a server on the
     * person's network" for one at home (its address says nothing useful and is theirs). Never a path, port or query.
     */
    internal fun serverLabel(base: String): String {
        val host = runCatching { URI(base.trim()).host }.getOrNull()?.lowercase()
        return when {
            host.isNullOrEmpty() -> "unknown"
            Endpoint.isPrivateHost(host) -> "a server on the person's own network"
            else -> host
        }
    }

    /** The form's body: each field URL-encoded. Pure, so it can be tested. */
    internal fun body(question: String, answer: String, model: String, base: String, version: String): String {
        fun cut(s: String) = if (s.length <= MAX_FIELD) s else s.take(MAX_FIELD) + " [cut]"
        return listOf(
            FIELD_QUESTION to cut(question),
            FIELD_ANSWER to cut(answer),
            FIELD_MODEL to Endpoint.modelFor(model),
            FIELD_SERVER to serverLabel(base),
            FIELD_VERSION to version
        ).joinToString("&") { (name, value) -> "$name=" + URLEncoder.encode(value, Charsets.UTF_8) }
    }

    /** Sends the report. Blocks, so not on the main thread. True if the form took it. */
    fun send(question: String, answer: String, model: String, base: String, version: String): Boolean {
        if (!isAvailable()) return false
        val bytes = body(question, answer, model, base, version).toByteArray(Charsets.UTF_8)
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
            // The form answers with its thank-you page, or a redirect to it.
            connection.responseCode in 200..399
        } catch (e: Exception) {
            false
        } finally {
            connection.disconnect()
        }
    }
}
