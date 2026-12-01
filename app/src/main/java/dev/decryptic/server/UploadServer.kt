package dev.decryptic.server

import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketException
import java.security.SecureRandom
import kotlin.concurrent.thread

/**
 * A tiny web server for TVs, which have no gallery or camera: the TV shows an address (and QR code),
 * the phone opens it in its browser on the same network and uploads a picture of the puzzle, and
 * optionally the Anthropic API key so nobody has to type it with a remote. A random path token keeps
 * other devices on the network from posting to it by accident.
 */
class UploadServer(
    private val saveDir: File,
    private val onImage: (File) -> Unit,
    private val onApiKey: (String) -> Unit,
    private val pageHtml: (token: String) -> String = ::defaultPage,
    /** Who reached the server, so the TV can confirm the phone got through (or explain why not). */
    private val onVisit: (Visit) -> Unit = {},
    private val log: (String) -> Unit = {},
) {
    data class Visit(val address: String, val kind: Kind) {
        enum class Kind { PAGE_OPENED, HTTPS_ATTEMPT, WRONG_ADDRESS }
    }

    val token: String = randomToken()
    private var socket: ServerSocket? = null
    @Volatile private var running = false

    val port: Int get() = socket?.localPort ?: -1

    /** Starts listening on the first free port from [preferredPorts] (or any port) and returns it. */
    fun start(preferredPorts: IntRange = 8080..8090): Int {
        if (running) return port
        saveDir.mkdirs()
        val server = preferredPorts.firstNotNullOfOrNull { p ->
            runCatching { ServerSocket().apply { reuseAddress = true; bind(InetSocketAddress(p)) } }.getOrNull()
        } ?: ServerSocket(0)
        socket = server
        running = true
        thread(name = "upload-server", isDaemon = true) {
            while (running) {
                val client = try { server.accept() } catch (e: SocketException) { break } catch (e: IOException) { continue }
                thread(name = "upload-client", isDaemon = true) { handle(client) }
            }
        }
        return server.localPort
    }

    fun stop() {
        running = false
        runCatching { socket?.close() }
        socket = null
    }

    private fun handle(client: Socket) {
        client.use { s ->
            val who = s.inetAddress?.hostAddress.orEmpty().removePrefix("::ffff:")
            s.soTimeout = 15_000
            val input = BufferedInputStream(s.getInputStream())
            val out = s.getOutputStream()
            try {
                // A browser that insists on https:// opens with a TLS handshake (first byte 0x16). Close at
                // once so it fails fast instead of waiting, and tell the TV so it can explain.
                input.mark(1)
                val first = input.read()
                if (first < 0) return
                if (first == 0x16) {
                    log("$who tried https://, which isn't served")
                    onVisit(Visit(who, Visit.Kind.HTTPS_ATTEMPT))
                    return
                }
                input.reset()
                val request = readRequest(input) ?: run { log("$who sent an incomplete request"); return }
                log("$who ${request.method} ${request.path.replace(token, "<token>")}")
                route(request, who, input, out)
            } catch (e: Exception) {
                log("$who failed: $e")
                runCatching { respond(out, 500, "text/plain", "Error: ${e.message}".toByteArray()) }
            }
        }
    }

    private data class Request(val method: String, val path: String, val headers: Map<String, String>) {
        val contentLength: Long get() = headers["content-length"]?.toLongOrNull() ?: -1
    }

    private fun readRequest(input: InputStream): Request? {
        val head = ByteArrayOutputStream()
        var matched = 0
        val end = byteArrayOf('\r'.code.toByte(), '\n'.code.toByte(), '\r'.code.toByte(), '\n'.code.toByte())
        while (matched < 4) {
            val b = input.read()
            if (b < 0) return null
            head.write(b)
            matched = if (b.toByte() == end[matched]) matched + 1 else if (b.toByte() == end[0]) 1 else 0
            if (head.size() > MAX_HEADER) return null
        }
        val lines = head.toString(Charsets.ISO_8859_1.name()).split("\r\n")
        val parts = lines.first().split(" ")
        if (parts.size < 2) return null
        val headers = lines.drop(1).mapNotNull { line ->
            val i = line.indexOf(':')
            if (i <= 0) null else line.substring(0, i).trim().lowercase() to line.substring(i + 1).trim()
        }.toMap()
        return Request(parts[0].uppercase(), parts[1].substringBefore('?'), headers)
    }

    private fun route(req: Request, who: String, input: InputStream, out: OutputStream) {
        val base = "/$token"
        when {
            req.method == "GET" && (req.path == base || req.path == "$base/") -> {
                respond(out, 200, "text/html; charset=utf-8", pageHtml(token).toByteArray())
                onVisit(Visit(who, Visit.Kind.PAGE_OPENED))
            }

            req.method == "POST" && req.path == "$base/image" -> {
                val length = req.contentLength
                if (length <= 0 || length > MAX_IMAGE) return respond(out, 413, "text/plain", "Too large".toByteArray())
                val file = File(saveDir, "received-${System.currentTimeMillis()}.img")
                file.outputStream().use { copyExactly(input, it, length) }
                respond(out, 200, "application/json", """{"ok":true}""".toByteArray())
                onImage(file)
            }

            req.method == "POST" && req.path == "$base/key" -> {
                val length = req.contentLength
                if (length <= 0 || length > 4096) return respond(out, 400, "text/plain", "Bad key".toByteArray())
                val bytes = ByteArrayOutputStream().also { copyExactly(input, it, length) }.toByteArray()
                val key = bytes.toString(Charsets.UTF_8).trim()
                respond(out, 200, "application/json", """{"ok":true}""".toByteArray())
                onApiKey(key)
            }

            req.method == "GET" && req.path == "/favicon.ico" -> respond(out, 404, "text/plain", ByteArray(0))

            else -> {
                // Most likely an old address or a mistyped code: say so on the TV.
                if (req.method == "GET") onVisit(Visit(who, Visit.Kind.WRONG_ADDRESS))
                respond(out, 404, "text/plain; charset=utf-8", NOT_FOUND.toByteArray())
            }
        }
    }

    private fun copyExactly(input: InputStream, out: OutputStream, length: Long) {
        val buf = ByteArray(64 * 1024)
        var left = length
        while (left > 0) {
            val n = input.read(buf, 0, minOf(buf.size.toLong(), left).toInt())
            if (n < 0) throw IOException("Upload ended early")
            out.write(buf, 0, n)
            left -= n
        }
    }

    private fun respond(out: OutputStream, code: Int, type: String, body: ByteArray) {
        val status = when (code) { 200 -> "OK"; 400 -> "Bad Request"; 404 -> "Not Found"; 413 -> "Payload Too Large"; else -> "Error" }
        val head = "HTTP/1.1 $code $status\r\nContent-Type: $type\r\nContent-Length: ${body.size}\r\n" +
            "Cache-Control: no-store\r\nConnection: close\r\n\r\n"
        out.write(head.toByteArray(Charsets.ISO_8859_1))
        out.write(body)
        out.flush()
    }

    companion object {
        private const val NOT_FOUND = "לא נמצא. השתמשו בכתובת שמוצגת בטלוויזיה.\nNot found. Use the address shown on the TV."
        private const val MAX_HEADER = 16 * 1024
        private const val MAX_IMAGE = 40L * 1024 * 1024

        private fun randomToken(): String {
            val alphabet = "abcdefghijkmnpqrstuvwxyz23456789"
            val rnd = SecureRandom()
            return (1..6).map { alphabet[rnd.nextInt(alphabet.length)] }.joinToString("")
        }

        /** The device's addresses on the local network (Wi-Fi or Ethernet), best first. */
        fun localAddresses(): List<String> = runCatching {
            NetworkInterface.getNetworkInterfaces().toList()
                .filter { it.isUp && !it.isLoopback && !it.isVirtual }
                .sortedBy { i -> if (i.name.startsWith("wlan") || i.name.startsWith("eth")) 0 else 1 }
                .flatMap { i -> i.inetAddresses.toList().filterIsInstance<Inet4Address>().filter { it.isSiteLocalAddress } }
                .map { it.hostAddress.orEmpty() }
                .filter { it.isNotEmpty() }
                .distinct()
        }.getOrDefault(emptyList())

        fun defaultPage(token: String): String = uploadPage(hebrew = true)
    }
}

/** Words on the phone's page, in the app's language. */
private class PageText(
    val lang: String,
    val dir: String,
    val title: String,
    val heading: String,
    val pick: String,
    val send: String,
    val sending: String,
    val sent: String,
    val failed: String,
    val keySummary: String,
    val keyExplain: String,
    val saveKey: String,
    val keySaved: String,
    val close: String,
    /** When the browser won't let the page close itself (it only allows that for pages a script opened). */
    val closeBlocked: String,
)

private val HEBREW_PAGE = PageText(
    lang = "he",
    dir = "rtl",
    title = "Decryptic – שליחת תשבץ",
    heading = "שליחת תשבץ לטלוויזיה",
    pick = "📷 בחרו צילום או צילום מסך של התשבץ",
    send = "שליחה לטלוויזיה",
    sending = "שולח…",
    sent = "✓ נשלח! הסתכלו בטלוויזיה.",
    failed = "השליחה נכשלה: ",
    keySummary = "מפתח API של Anthropic (לא חובה)",
    keyExplain = "הטלוויזיה יכולה להיעזר ב-Claude כדי לקרוא את ההגדרות. הדביקו כאן את המפתח במקום להקליד אותו בשלט.",
    saveKey = "שמירת המפתח בטלוויזיה",
    keySaved = "✓ המפתח נשמר בטלוויזיה",
    close = "סגירת הדף",
    closeBlocked = "הדפדפן לא מאפשר לדף לסגור את עצמו. אפשר לסגור אותו בכפתור החזרה של הטלפון.",
)

private val ENGLISH_PAGE = PageText(
    lang = "en",
    dir = "ltr",
    title = "Decryptic – send a puzzle",
    heading = "Send a puzzle to the TV",
    pick = "📷 Choose a photo or screenshot of the puzzle",
    send = "Send to TV",
    sending = "Sending…",
    sent = "✓ Sent! Look at the TV.",
    failed = "Failed: ",
    keySummary = "Anthropic API key (optional)",
    keyExplain = "The TV can use Claude to read the clue text. Paste your key here instead of typing it with the remote.",
    saveKey = "Save key on TV",
    keySaved = "✓ Saved on the TV",
    close = "Close this page",
    closeBlocked = "This browser doesn’t let the page close itself. Use the phone’s Back button to close it.",
)

/** The page the phone sees. Plain HTML + fetch(), sending the raw file as the request body. */
fun uploadPage(hebrew: Boolean): String {
    val t = if (hebrew) HEBREW_PAGE else ENGLISH_PAGE
    return """
<!doctype html>
<html lang="${t.lang}" dir="${t.dir}">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>${t.title}</title>
<style>
  :root { color-scheme: light dark; --accent: #e0a92e; }
  body { font-family: system-ui, -apple-system, "Segoe UI", Arial, sans-serif; margin: 0; padding: 20px 16px 40px; max-width: 560px; margin-inline: auto; line-height: 1.45; }
  h1 { font-size: 1.4rem; margin: 0 0 4px; }
  .card { border: 1px solid #8884; border-radius: 14px; padding: 16px; margin: 16px 0; }
  label.pick { display: block; text-align: center; padding: 28px 12px; border: 2px dashed #8888; border-radius: 12px; cursor: pointer; }
  input[type=file] { display: none; }
  img#preview { display: none; max-width: 100%; margin-top: 12px; border-radius: 8px; }
  button { font: inherit; font-weight: 600; width: 100%; padding: 14px; margin-top: 12px; border: 0; border-radius: 10px; background: var(--accent); color: #1f2a44; }
  button:disabled { opacity: .5; }
  button.secondary { background: transparent; color: inherit; border: 1px solid #8888; }
  #done { display: none; }
  #closeHint { margin-top: 8px; opacity: .8; }
  input[type=password] { font: inherit; width: 100%; box-sizing: border-box; padding: 12px; border-radius: 8px; border: 1px solid #8886; direction: ltr; }
  #status, #keyStatus { margin-top: 10px; font-weight: 600; }
  summary { cursor: pointer; font-weight: 600; }
</style>
</head>
<body>
<h1>${t.heading}</h1>
<div class="card">
  <label class="pick" for="file">${t.pick}</label>
  <input id="file" type="file" accept="image/*">
  <img id="preview" alt="">
  <button id="send" disabled>${t.send}</button>
  <div id="status"></div>
  <div id="done">
    <button id="close" class="secondary">${t.close}</button>
    <div id="closeHint"></div>
  </div>
</div>
<div class="card">
  <details>
    <summary>${t.keySummary}</summary>
    <p>${t.keyExplain}</p>
    <input id="key" type="password" placeholder="sk-ant-..." autocomplete="off">
    <button id="sendKey">${t.saveKey}</button>
    <div id="keyStatus"></div>
  </details>
</div>
<script>
  const file = document.getElementById('file');
  const send = document.getElementById('send');
  const status = document.getElementById('status');
  const preview = document.getElementById('preview');
  file.addEventListener('change', () => {
    const f = file.files[0];
    send.disabled = !f;
    status.textContent = '';
    if (f) { preview.src = URL.createObjectURL(f); preview.style.display = 'block'; }
  });
  send.addEventListener('click', async () => {
    const f = file.files[0];
    if (!f) return;
    send.disabled = true;
    status.textContent = '${t.sending}';
    let sent = false;
    try {
      const r = await fetch(location.pathname.replace(/\/$/, '') + '/image', { method: 'POST', body: f, headers: { 'Content-Type': f.type || 'application/octet-stream' } });
      sent = r.ok;
      status.textContent = r.ok ? '${t.sent}' : '${t.failed}' + r.status;
    } catch (e) {
      status.textContent = '${t.failed}' + e;
    }
    // Once sent, the TV stops listening: this page's job is done, and it can be closed.
    send.disabled = sent;
    if (sent) document.getElementById('done').style.display = 'block';
  });
  document.getElementById('close').addEventListener('click', () => {
    window.close();
    // Browsers let a page close itself only in some cases (e.g. in-app viewers); otherwise say how.
    setTimeout(() => {
      if (!window.closed) document.getElementById('closeHint').textContent = '${t.closeBlocked}';
    }, 400);
  });
  document.getElementById('sendKey').addEventListener('click', async () => {
    const key = document.getElementById('key').value.trim();
    const s = document.getElementById('keyStatus');
    if (!key) return;
    try {
      const r = await fetch(location.pathname.replace(/\/$/, '') + '/key', { method: 'POST', body: key, headers: { 'Content-Type': 'text/plain; charset=utf-8' } });
      s.textContent = r.ok ? '${t.keySaved}' : '${t.failed}' + r.status;
      if (r.ok) document.getElementById('key').value = '';
    } catch (e) {
      s.textContent = '${t.failed}' + e;
    }
  });
</script>
</body>
</html>
""".trimIndent()
}
