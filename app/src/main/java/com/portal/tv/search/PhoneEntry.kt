package com.portal.tv.search

import com.portal.tv.R
import com.portal.tv.text.str
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketTimeoutException
import java.net.URLDecoder
import java.security.SecureRandom
import java.util.Base64

/**
 * Lets a phone fill in one setting, such as an API key, so nobody has to type it with a remote. Portal serves a single
 * page on the TV's own network address; its QR code carries a random one-time path, so only someone who can see the
 * TV's screen can open it. The first value sent ends it, and so does [stop] (when the dialog closes) or [LIFETIME_MS].
 *
 * The page is plain HTTP on the home network: a browser won't run encryption code on it, so the value crosses the
 * network as sent. The single use and the short life keep that window small.
 */
class PhoneEntry(
    /** What the page asks for, such as "Your OpenAI API key". */
    private val title: String,
    /** Called once, off the main thread, with what was sent. */
    private val onValue: (String) -> Unit,
) {
    private val token = newToken()
    @Volatile private var server: ServerSocket? = null

    /**
     * Starts listening and returns the address to show as a QR code, or null when the TV has no address on a local
     * network (no Wi-Fi or Ethernet).
     */
    fun start(): String? {
        val address = localAddress() ?: return null
        val socket = ServerSocket()
        socket.bind(InetSocketAddress(address, 0))
        socket.soTimeout = 1_000
        server = socket
        val started = System.currentTimeMillis()
        Thread {
            var bad = 0
            try {
                while (!socket.isClosed && System.currentTimeMillis() - started < LIFETIME_MS && bad < MAX_BAD) {
                    val client = try { socket.accept() } catch (e: SocketTimeoutException) { continue }
                    val outcome = client.use { serve(it) }
                    when (outcome) {
                        Outcome.DONE -> break
                        Outcome.BAD -> bad++
                        Outcome.SHOWN -> {}
                    }
                }
            } catch (e: Exception) {
                // closed by stop(), or the network went away
            } finally {
                stop()
            }
        }.apply { isDaemon = true; name = "PhoneEntry"; start() }
        return "http://${address.hostAddress}:${socket.localPort}/$token"
    }

    fun stop() {
        try { server?.close() } catch (e: Exception) {}
        server = null
    }

    private enum class Outcome { SHOWN, DONE, BAD }

    private fun serve(client: Socket): Outcome {
        client.soTimeout = 10_000
        val request = try { readRequest(BufferedInputStream(client.getInputStream())) } catch (e: Exception) { null }
        val response = Page.respond(request, token, title)
        try {
            client.getOutputStream().apply { write(response.bytes()); flush() }
        } catch (e: Exception) {
            return Outcome.BAD
        }
        response.value?.let { onValue(it); return Outcome.DONE }
        return if (response.status == 200) Outcome.SHOWN else Outcome.BAD
    }

    /** One HTTP request, as much of it as the page needs. */
    data class Request(val method: String, val path: String, val body: String)

    /** A request before its body: [length] is the body's size as the request states it, 0 if it doesn't. */
    internal data class Head(val method: String, val path: String, val length: Long)

    /** What to send back, and the value the phone sent if this request carried one. */
    data class Response(val status: Int, val html: String, val value: String? = null) {
        fun bytes(): ByteArray {
            val body = html.toByteArray()
            val reason = when (status) { 200 -> "OK"; 400 -> "Bad Request"; 405 -> "Method Not Allowed"; else -> "Not Found" }
            val head = "HTTP/1.1 $status $reason\r\n" +
                "Content-Type: text/html; charset=utf-8\r\n" +
                "Content-Length: ${body.size}\r\n" +
                "Cache-Control: no-store\r\n" +
                "Referrer-Policy: no-referrer\r\n" +
                "Connection: close\r\n\r\n"
            return head.toByteArray() + body
        }
    }

    /** The page and its rules. Free of sockets so it can be unit tested. */
    object Page {

        /** Answers [request]: the form for the right path, its value once sent, and "not found" for anything else. */
        fun respond(request: Request?, token: String, title: String): Response {
            if (request == null) return Response(400, message(str(R.string.something_went_wrong_scan_code_again)))
            if (request.path.substringBefore('?') != "/$token") return Response(404, message(str(R.string.not_found)))
            return when (request.method) {
                "GET" -> Response(200, form(title))
                "POST" -> {
                    val value = formValue(request.body)
                    if (value.isNullOrEmpty()) Response(200, form(title, str(R.string.paste_key_first)))
                    else Response(200, message(str(R.string.saved_you_can_close_page_and_go_back_tv)), value)
                }
                else -> Response(405, message(str(R.string.not_allowed)))
            }
        }

        /** The `value` field of a form post, trimmed, or null if there isn't one. */
        fun formValue(body: String): String? = body.split('&')
            .firstOrNull { it.substringBefore('=') == "value" }
            ?.substringAfter('=', "")
            ?.let { try { URLDecoder.decode(it, "UTF-8") } catch (e: Exception) { null } }
            ?.trim()

        fun escape(text: String): String =
            text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")

        internal const val STYLE = "<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">" +
            "<style>body{font-family:system-ui,sans-serif;background:#111;color:#eee;margin:0;padding:24px;max-width:560px}" +
            "h1{font-size:22px;font-weight:600}p{color:#bbb;line-height:1.4}" +
            "textarea{width:100%;box-sizing:border-box;font:16px monospace;padding:12px;border-radius:8px;border:1px solid #555;background:#1c1c1c;color:#eee}" +
            "button{margin-top:16px;width:100%;padding:14px;font-size:18px;border:0;border-radius:8px;background:#7fe0bd;color:#111}</style>"

        private fun form(title: String, problem: String? = null): String =
            "<!DOCTYPE html><html><head><title>Portal</title>$STYLE</head><body>" +
                "<h1>${escape(title)}</h1>" +
                (if (problem != null) "<p>${escape(problem)}</p>" else "<p>${escape(str(R.string.paste_below_and_press_save_goes_straight))}</p>") +
                "<form method=\"post\"><textarea name=\"value\" rows=\"4\" autocomplete=\"off\" autocorrect=\"off\" " +
                "autocapitalize=\"off\" spellcheck=\"false\" required></textarea><button type=\"submit\">${escape(str(R.string.save))}</button></form>" +
                "</body></html>"

        private fun message(text: String): String =
            "<!DOCTYPE html><html><head><title>Portal</title>$STYLE</head><body><h1>${escape(text)}</h1></body></html>"
    }

    companion object {
        const val LIFETIME_MS = 5 * 60_000L
        /** Wrong paths and broken requests allowed before the page closes. */
        private const val MAX_BAD = 20
        private const val MAX_BODY = 16_384

        internal fun newToken(): String {
            val bytes = ByteArray(16).also { SecureRandom().nextBytes(it) }
            return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
        }

        /** The TV's IPv4 address on its home network, or null if it has none. */
        fun localAddress(): InetAddress? = try {
            NetworkInterface.getNetworkInterfaces().toList()
                .filter { it.isUp && !it.isLoopback && !it.isVirtual }
                .flatMap { it.inetAddresses.toList() }
                .firstOrNull { it is Inet4Address && it.isSiteLocalAddress }
        } catch (e: Exception) {
            null
        }

        /** Reads the request line and the headers, or null if that isn't what arrives. */
        internal fun readHead(input: InputStream): Head? {
            val head = ByteArrayOutputStream()
            var last4 = 0
            while (true) {
                val b = input.read()
                if (b < 0) return null
                head.write(b)
                last4 = (last4 shl 8) or b
                if (last4 == 0x0D0A0D0A) break
                if (head.size() > 8_192) return null
            }
            val lines = head.toString("UTF-8").split("\r\n")
            val parts = lines.first().split(' ')
            if (parts.size < 2) return null
            val length = lines.drop(1)
                .firstOrNull { it.substringBefore(':').trim().equals("Content-Length", ignoreCase = true) }
                ?.substringAfter(':')?.trim()?.toLongOrNull() ?: 0
            return Head(parts[0], parts[1], length)
        }

        /** Reads the request line, the headers and a body of at most [MAX_BODY] bytes. */
        internal fun readRequest(input: InputStream): Request? {
            val head = readHead(input) ?: return null
            if (head.length < 0 || head.length > MAX_BODY) return null
            val length = head.length.toInt()
            val body = ByteArray(length)
            var read = 0
            while (read < length) {
                val n = input.read(body, read, length - read)
                if (n < 0) return null
                read += n
            }
            return Request(head.method, head.path, String(body, Charsets.UTF_8))
        }
    }
}
