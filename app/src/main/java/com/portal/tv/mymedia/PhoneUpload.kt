package com.portal.tv.mymedia

import com.portal.tv.R
import com.portal.tv.search.PhoneEntry
import com.portal.tv.text.str
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.InputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketTimeoutException
import java.util.Collections
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger

/**
 * Lets a phone send photos and videos to the TV. Like [PhoneEntry], Portal serves one page on the TV's own network address,
 * and its QR code carries a random path, so only someone who can see the TV's screen can open it. The page sends the files
 * one after another, straight to the TV. It works until [stop] (when the dialog closes) or [IDLE_MS] without use.
 *
 * The page is plain HTTP on the home network, for the reason given in [PhoneEntry].
 */
class PhoneUpload(
    /** Takes one file: its bytes and how many there are. Called off the main thread. */
    private val receive: (InputStream, Long) -> MyMedia.Received,
    /** Called off the main thread as each file has been kept. */
    private val onAdded: () -> Unit,
    /** Called off the main thread when the page closes by itself. */
    private val onClosed: () -> Unit,
) {
    private val token = PhoneEntry.newToken()
    private val workers = Executors.newFixedThreadPool(WORKERS) { Thread(it, "PhoneUpload").apply { isDaemon = true } }
    private val clients = Collections.synchronizedSet(HashSet<Socket>())
    private val bad = AtomicInteger()
    @Volatile private var server: ServerSocket? = null
    @Volatile private var lastUse = 0L

    /** Starts listening and returns the address to show as a QR code, or null when the TV isn't on a home network. */
    fun start(address: InetAddress? = PhoneEntry.localAddress()): String? {
        if (address == null) return null
        val socket = ServerSocket()
        socket.bind(InetSocketAddress(address, 0))
        socket.soTimeout = 1_000
        server = socket
        lastUse = System.nanoTime()
        Thread({
            try {
                while (System.nanoTime() - lastUse < IDLE_MS * 1_000_000 && bad.get() < MAX_BAD) {
                    val client = try { socket.accept() } catch (e: SocketTimeoutException) { continue }
                    clients += client
                    // Each connection has its own thread: a browser opens spare ones that would hold up the rest.
                    workers.execute { client.use { runCatching { serve(it) } }; clients -= client }
                }
            } catch (e: Exception) {
                // closed by stop(), or the network went away
            }
            if (server != null) { stop(); onClosed() }
        }, "PhoneUpload").apply { isDaemon = true; start() }
        return "http://${address.hostAddress}:${socket.localPort}/$token"
    }

    /** Closes the page and drops anything still arriving. */
    fun stop() {
        val socket = server
        server = null
        runCatching { socket?.close() }
        synchronized(clients) { clients.toList() }.forEach { runCatching { it.close() } }
        workers.shutdown()
    }

    private fun serve(client: Socket) {
        client.soTimeout = READ_TIMEOUT_MS
        val input = BufferedInputStream(client.getInputStream(), 64 * 1024)
        // A spare connection that a browser opened and never used ends here, and isn't held against it.
        val head = runCatching { PhoneEntry.readHead(input) }.getOrNull() ?: return
        val (status, type, body) = when (route(head, token)) {
            Route.PAGE -> { lastUse = System.nanoTime(); Triple(200, "text/html", Page.html()) }
            Route.ADD -> {
                val outcome = receive(Body(input, head.length), head.length)
                lastUse = System.nanoTime()
                if (outcome == MyMedia.Received.ADDED) onAdded()
                Triple(200, "application/json", Page.answer(outcome))
            }
            Route.NONE -> { bad.incrementAndGet(); Triple(404, "text/plain", str(R.string.not_found)) }
        }
        val bytes = body.toByteArray()
        client.getOutputStream().apply {
            write(("HTTP/1.1 $status ${if (status == 200) "OK" else "Not Found"}\r\nContent-Type: $type; charset=utf-8\r\n" +
                "Content-Length: ${bytes.size}\r\nCache-Control: no-store\r\nReferrer-Policy: no-referrer\r\n" +
                "X-Content-Type-Options: nosniff\r\nContent-Security-Policy: ${Page.POLICY}\r\nConnection: close\r\n\r\n").toByteArray())
            write(bytes)
            flush()
        }
        // Closing with part of a refused file unread would reset the connection before the phone reads the answer.
        client.shutdownOutput()
        client.soTimeout = 2_000
        val until = System.nanoTime() + 5_000_000_000
        val rest = ByteArray(64 * 1024)
        while (System.nanoTime() < until && input.read(rest) >= 0) { /* thrown away */ }
    }

    /** The next [left] bytes of [input] and no more. Each read counts as use, so a long video doesn't close the page. */
    private inner class Body(private val input: InputStream, private var left: Long) : InputStream() {
        override fun read(): Int = ByteArray(1).let { if (read(it, 0, 1) < 0) -1 else it[0].toInt() and 0xFF }
        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (left <= 0) return -1
            val n = input.read(b, off, minOf(len.toLong(), left).toInt())
            if (n > 0) left -= n
            lastUse = System.nanoTime()
            return n
        }
    }

    internal enum class Route { PAGE, ADD, NONE }

    /** The page as sent to the phone. Free of sockets so it can be unit tested. */
    internal object Page {

        /** The page may run its own script and talk to the TV, and nothing else. */
        const val POLICY = "default-src 'none'; style-src 'unsafe-inline'; script-src 'unsafe-inline'; connect-src 'self'; img-src data:; base-uri 'none'; form-action 'none'"

        fun answer(outcome: MyMedia.Received): String =
            JSONObject().put("ok", outcome == MyMedia.Received.ADDED).put("why", why(outcome)).toString()

        private fun why(outcome: MyMedia.Received): String = when (outcome) {
            MyMedia.Received.ADDED -> ""
            MyMedia.Received.TOO_BIG -> str(R.string.upload_too_big)
            MyMedia.Received.NO_ROOM -> str(R.string.upload_no_room)
            MyMedia.Received.FULL -> str(R.string.upload_full)
            MyMedia.Received.UNREADABLE -> str(R.string.upload_unreadable)
            MyMedia.Received.CUT_SHORT -> str(R.string.upload_cut_short)
        }

        /** Safe inside a script element: a "<" could otherwise end it. */
        private fun js(text: String) = JSONObject.quote(text).replace("<", "\\u003c")

        fun html(): String {
            val e = PhoneEntry.Page::escape
            return "<!DOCTYPE html><html><head><meta charset=\"utf-8\"><title>Portal</title><link rel=\"icon\" href=\"data:,\">" +
                PhoneEntry.Page.STYLE +
                "<style>label{display:block;margin-top:20px;padding:16px;font-size:18px;text-align:center;border-radius:8px;background:#7fe0bd;color:#111}" +
                "label.busy{opacity:.4}input{position:absolute;opacity:0;width:1px;height:1px}input:focus-visible+label{outline:3px solid #fff}" +
                "progress{width:100%;margin-top:20px;accent-color:#7fe0bd}li{color:#bbb;margin:6px 0;overflow-wrap:anywhere}</style></head><body>" +
                "<h1>${e(str(R.string.upload_title))}</h1><p>${e(str(R.string.upload_intro))}</p>" +
                "<input type=\"file\" id=\"pick\" multiple accept=\"image/*,video/*\"><label for=\"pick\" id=\"button\">${e(str(R.string.upload_choose))}</label>" +
                "<progress id=\"bar\" max=\"1\" value=\"0\" hidden></progress><p id=\"status\" role=\"status\"></p><ul id=\"problems\"></ul>" +
                "<script>const T={sending:${js(str(R.string.upload_sending, "{n}", "{total}"))},done:${js(str(R.string.upload_done, "{n}"))}," +
                "lost:${js(str(R.string.upload_lost))},big:${js(why(MyMedia.Received.TOO_BIG))},max:${MyMedia.MAX_BYTES}};$SCRIPT</script></body></html>"
        }

        /** Sends the chosen files one by one, and lists any that the TV couldn't take. */
        private val SCRIPT = """
const el=id=>document.getElementById(id),pick=el('pick'),button=el('button'),bar=el('bar'),status=el('status'),problems=el('problems');
let added=0;
function send(file,progress){return new Promise(done=>{
  if(file.size>T.max)return done({ok:false,why:T.big});
  const x=new XMLHttpRequest();
  x.open('POST',location.pathname+'/add');
  x.setRequestHeader('Content-Type','application/octet-stream');
  x.upload.onprogress=e=>progress(file.size?e.loaded/file.size:0);
  x.onload=()=>{try{done(JSON.parse(x.responseText))}catch(e){done({ok:false,why:T.lost,lost:true})}};
  x.onerror=()=>done({ok:false,why:T.lost,lost:true});
  x.send(file);
})}
function problem(name,why){const li=document.createElement('li');li.textContent=(name?name+': ':'')+why;problems.append(li)}
pick.onchange=async()=>{
  const files=[...pick.files];
  if(!files.length)return;
  problems.textContent='';added=0;pick.disabled=true;button.className='busy';bar.hidden=false;
  for(let i=0;i<files.length;i++){
    status.textContent=T.sending.replace('{n}',i+1).replace('{total}',files.length);
    const step=p=>{bar.value=(i+p)/files.length};
    step(0);
    const r=await send(files[i],step);
    if(r.ok)added++;
    else if(r.lost){problem('',r.why);break}
    else problem(files[i].name,r.why);
  }
  status.textContent=T.done.replace('{n}',added);
  bar.hidden=true;pick.value='';pick.disabled=false;button.className='';
};
"""
    }

    internal companion object {
        /** How long the page stays open with nothing happening. */
        const val IDLE_MS = 10 * 60_000L
        private const val READ_TIMEOUT_MS = 30_000
        private const val WORKERS = 6
        /** Requests for the wrong path allowed before the page closes. */
        private const val MAX_BAD = 20

        fun route(head: PhoneEntry.Head, token: String): Route = when {
            head.method == "GET" && head.path == "/$token" -> Route.PAGE
            head.method == "POST" && head.path == "/$token/add" && head.length > 0 -> Route.ADD
            else -> Route.NONE
        }
    }
}
