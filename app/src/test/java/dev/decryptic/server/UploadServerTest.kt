package dev.decryptic.server

import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.net.Socket
import java.nio.file.Files
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class UploadServerTest {
    private lateinit var dir: File
    private lateinit var server: UploadServer
    private val visits = CopyOnWriteArrayList<UploadServer.Visit>()
    private val images = CopyOnWriteArrayList<File>()
    private val imageArrived = CountDownLatch(1)
    private var port = 0

    @Before
    fun start() {
        dir = Files.createTempDirectory("upload").toFile()
        server = UploadServer(dir, onImage = { images += it; imageArrived.countDown() }, onApiKey = {}, onVisit = { visits += it })
        port = server.start(18480..18490)
    }

    @After
    fun stop() {
        server.stop()
        dir.deleteRecursively()
    }

    /** Sends raw bytes and returns everything the server answers before closing. */
    private fun exchange(request: ByteArray): String = Socket("127.0.0.1", port).use { s ->
        s.soTimeout = 5_000
        s.getOutputStream().apply { write(request); flush() }
        s.getInputStream().readBytes().toString(Charsets.UTF_8)
    }

    private fun waitFor(condition: () -> Boolean) {
        val until = System.currentTimeMillis() + 3_000
        while (!condition() && System.currentTimeMillis() < until) Thread.sleep(20)
    }

    @Test
    fun `serves the page and reports the visit`() {
        val reply = exchange("GET /${server.token} HTTP/1.1\r\nHost: tv\r\n\r\n".toByteArray())
        assertTrue(reply, reply.startsWith("HTTP/1.1 200"))
        assertTrue(reply.contains("שליחת תשבץ לטלוויזיה")) // the page is in Hebrew unless the app is set to English
        waitFor { visits.isNotEmpty() }
        assertEquals(UploadServer.Visit.Kind.PAGE_OPENED, visits.single().kind)
        assertEquals("127.0.0.1", visits.single().address)
    }

    @Test
    fun `an https handshake is closed at once and reported`() {
        val clientHello = byteArrayOf(0x16, 0x03, 0x01, 0x00, 0x05, 0x01, 0x00, 0x00, 0x01, 0x00)
        val started = System.currentTimeMillis()
        val reply = exchange(clientHello)
        assertEquals("", reply)
        assertTrue("took ${System.currentTimeMillis() - started} ms", System.currentTimeMillis() - started < 2_000)
        waitFor { visits.isNotEmpty() }
        assertEquals(UploadServer.Visit.Kind.HTTPS_ATTEMPT, visits.single().kind)
    }

    @Test
    fun `an old token is reported as a wrong address`() {
        val reply = exchange("GET /oldtok HTTP/1.1\r\nHost: tv\r\n\r\n".toByteArray())
        assertTrue(reply.startsWith("HTTP/1.1 404"))
        waitFor { visits.isNotEmpty() }
        assertEquals(UploadServer.Visit.Kind.WRONG_ADDRESS, visits.single().kind)
    }

    @Test
    fun `receives an uploaded picture`() {
        val body = ByteArray(200_000) { (it % 251).toByte() }
        val head = "POST /${server.token}/image HTTP/1.1\r\nHost: tv\r\nContent-Type: image/jpeg\r\nContent-Length: ${body.size}\r\n\r\n"
        val reply = exchange(head.toByteArray() + body)
        assertTrue(reply, reply.startsWith("HTTP/1.1 200"))
        assertTrue(imageArrived.await(3, TimeUnit.SECONDS))
        assertArrayEquals(body, images.single().readBytes())
    }

    @Test
    fun `after sending, the page offers to close itself`() {
        for ((hebrew, close) in listOf(true to "סגירת הדף", false to "Close this page")) {
            val page = uploadPage(hebrew)
            assertTrue(page.contains("<button id=\"close\" class=\"secondary\">$close</button>"))
            // Shown only once the picture is sent; the hint covers browsers that won't let a page close itself.
            assertTrue(page.contains("if (sent) document.getElementById('done').style.display = 'block'"))
            assertTrue(page.contains("window.close()"))
            assertTrue(page.contains("if (!window.closed)"))
        }
        // Every text sits in a single-quoted script string: none may contain a plain apostrophe.
        assertTrue(Regex("textContent = '[^']*'[^;+ ]").find(uploadPage(false)) == null)
    }
}
