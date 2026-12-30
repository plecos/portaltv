package com.portal.tv.mymedia

import com.portal.tv.search.PhoneEntry
import com.portal.tv.text.TestStrings
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.Proxy
import java.net.Socket
import java.net.URL
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/** Sends files to the page the way a phone's browser does, over real connections on this computer. */
class PhoneUploadTest {

    init { TestStrings.use() }

    private val received = CopyOnWriteArrayList<ByteArray>()
    private val added = AtomicInteger()
    private val closed = CountDownLatch(1)
    private var answer: (ByteArray) -> MyMedia.Received = { MyMedia.Received.ADDED }
    private val upload = PhoneUpload(
        receive = { input, length ->
            val bytes = input.readBytes()
            received += bytes
            if (bytes.size.toLong() != length) MyMedia.Received.CUT_SHORT else answer(bytes)
        },
        onAdded = { added.incrementAndGet() },
        onClosed = { closed.countDown() }
    )
    private val url = upload.start(InetAddress.getLoopbackAddress())!!

    @After fun stop() = upload.stop()

    private fun open(address: String) = (URL(address).openConnection(Proxy.NO_PROXY) as HttpURLConnection).apply { readTimeout = 10_000 }

    private fun send(bytes: ByteArray, address: String = "$url/add"): HttpURLConnection = open(address).apply {
        requestMethod = "POST"
        doOutput = true
        setFixedLengthStreamingMode(bytes.size)
        outputStream.use { it.write(bytes) }
    }

    @Test
    fun filesArriveWholeOneAfterAnother() {
        val files = listOf(ByteArray(3_000_000) { (it % 251).toByte() }, byteArrayOf(1, 2, 3))
        for (file in files) assertTrue(JSONObject(send(file).inputStream.bufferedReader().readText()).getBoolean("ok"))
        assertEquals(2, added.get())
        files.forEachIndexed { i, file -> assertArrayEquals(file, received[i]) }
    }

    @Test
    fun aFileTheTvCantShowIsExplained() {
        answer = { MyMedia.Received.UNREADABLE }
        val reply = JSONObject(send(byteArrayOf(1)).inputStream.bufferedReader().readText())
        assertFalse(reply.getBoolean("ok"))
        assertEquals("not a photo or video this TV can show", reply.getString("why"))
        assertEquals(0, added.get())
    }

    @Test
    fun withoutTheCodeNothingIsShownOrTaken() {
        val root = url.substringBeforeLast('/')
        assertEquals(404, open("$root/").responseCode)
        assertEquals(404, send(byteArrayOf(1), "$root/guess/add").responseCode)
        assertEquals(404, open("$url/add").responseCode)
        assertTrue(received.isEmpty())
    }

    @Test
    fun guessingClosesThePage() {
        val root = url.substringBeforeLast('/')
        repeat(20) { runCatching { open("$root/$it").responseCode } }
        assertTrue(closed.await(5, TimeUnit.SECONDS))
        assertTrue(runCatching { open(url).responseCode }.isFailure)
    }

    @Test
    fun aSpareConnectionDoesntHoldUpTheRest() {
        val at = URL(url)
        Socket(at.host, at.port).use { assertEquals(200, open(url).responseCode) }
    }

    @Test
    fun closingItDropsWhatIsStillArriving() {
        val at = URL(url)
        Socket(at.host, at.port).use { phone ->
            phone.soTimeout = 5_000
            phone.getOutputStream().apply { write("POST ${at.path}/add HTTP/1.1\r\nContent-Length: 1000\r\n\r\nabc".toByteArray()); flush() }
            Thread.sleep(200)
            upload.stop()
            assertTrue(runCatching { phone.getInputStream().read() }.getOrDefault(-1) == -1)
        }
        assertEquals(0, added.get())
        assertFalse("closing it on purpose isn't reported", closed.await(1_500, TimeUnit.MILLISECONDS))
    }

    @Test
    fun onlyTheRightRequestsAreAnswered() {
        fun route(method: String, path: String, length: Long = 0) = PhoneUpload.route(PhoneEntry.Head(method, path, length), "abc")
        assertEquals(PhoneUpload.Route.PAGE, route("GET", "/abc"))
        assertEquals(PhoneUpload.Route.ADD, route("POST", "/abc/add", 5))
        assertEquals(PhoneUpload.Route.NONE, route("POST", "/abc/add", 0))
        assertEquals(PhoneUpload.Route.NONE, route("POST", "/abc/add", -5))
        assertEquals(PhoneUpload.Route.NONE, route("POST", "/abc", 5))
        assertEquals(PhoneUpload.Route.NONE, route("GET", "/abcd"))
    }

    @Test
    fun thePageCantBeBrokenByItsOwnWords() {
        val html = PhoneUpload.Page.html()
        assertTrue(html.contains("Choose photos and videos"))
        assertEquals(1, Regex("</script>").findAll(html).count())
        // Nothing is fetched from anywhere else.
        assertFalse(html.contains("http"))
    }
}
