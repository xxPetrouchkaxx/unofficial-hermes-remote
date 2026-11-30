package com.hermes.webui

import java.io.File
import java.net.ServerSocket
import java.security.MessageDigest
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

/** Downloads against a throwaway local HTTP server: checksum, progress, cancel, error handling. */
class UpdaterDownloadTest {
    private val CRLF = String(charArrayOf(13.toChar(), 10.toChar()))
    private lateinit var server: ServerSocket
    private lateinit var dir: File
    private val apkBytes = ByteArray(300_000) { (it * 31).toByte() }
    private var shaBody = ""
    private var apkStatus = 200

    private fun sha(b: ByteArray) = MessageDigest.getInstance("SHA-256").digest(b).joinToString("") { "%02x".format(it) }
    private fun url(path: String) = "http://127.0.0.1:${server.localPort}$path"
    private fun release() = Updater.Release("9.9.9", url("/a.apk"), url("/a.sha256"))

    @Before fun start() {
        dir = createTempDir("updates")
        shaBody = sha(apkBytes) + "  hermes-remote-9.9.9.apk\n"
        apkStatus = 200
        server = ServerSocket(0, 5, java.net.InetAddress.getByName("127.0.0.1"))
        Thread {
            while (!server.isClosed) {
                val c = try { server.accept() } catch (e: Exception) { return@Thread }
                Thread { serve(c) }.start()
            }
        }.apply { isDaemon = true }.start()
    }

    /** Just enough HTTP/1.1 for HttpURLConnection: read the request line, answer, close. */
    private fun serve(c: java.net.Socket) = c.use {
        val reader = c.getInputStream().bufferedReader()
        val path = reader.readLine().split(' ')[1]
        while (reader.readLine().orEmpty().isNotEmpty()) { /* skip headers */ }
        val body: ByteArray? = when {
            path == "/a.apk" && apkStatus == 200 -> apkBytes
            path == "/a.sha256" -> shaBody.toByteArray()
            else -> null
        }
        val out = c.getOutputStream()
        val n = CRLF
        if (body == null) {
            val code = if (path == "/a.apk") apkStatus else 404
            out.write("HTTP/1.1 $code X${n}Content-Length: 0${n}Connection: close$n$n".toByteArray())
        } else {
            out.write("HTTP/1.1 200 OK${n}Content-Length: ${body.size}${n}Connection: close$n$n".toByteArray())
            out.write(body)
        }
        out.flush()
    }

    @After fun stop() { server.close(); dir.deleteRecursively() }

    @Test fun matchingChecksumGivesTheApkAndReportsProgress() {
        val seen = mutableListOf<Int>()
        val apk = Updater.download(release(), dir, "test", restrictHosts = false) { seen += it }
        assertEquals("hermes-remote-9.9.9.apk", apk.name)
        assertArrayEquals(apkBytes, apk.readBytes())
        assertEquals(100, seen.last())
        assertEquals(seen.sorted(), seen)                       // never goes backwards
        assertEquals(listOf("hermes-remote-9.9.9.apk"), dir.list()!!.toList())   // no .part left behind
    }

    @Test fun wrongChecksumDiscardsTheDownload() {
        shaBody = "0".repeat(64)
        try { Updater.download(release(), dir, "test", false); fail("expected VerifyException") }
        catch (e: Updater.VerifyException) { /* expected */ }
        assertEquals(0, dir.list()!!.size)
    }

    @Test fun unreadableChecksumFileIsRefused() {
        shaBody = "not a hash"
        try { Updater.download(release(), dir, "test", false); fail("expected VerifyException") }
        catch (e: Updater.VerifyException) { /* expected */ }
    }

    @Test fun serverErrorSurfacesAsIoException() {
        apkStatus = 404
        try { Updater.download(release(), dir, "test", false); fail("expected IOException") }
        catch (e: java.io.IOException) { /* expected */ }
        assertEquals(0, dir.list()!!.size)
    }

    @Test fun cancellingStopsAndCleansUp() {
        try { Updater.download(release(), dir, "test", false, isCancelled = { true }); fail("expected IOException") }
        catch (e: java.io.IOException) { assertEquals("cancelled", e.message) }
        assertEquals(0, dir.list()!!.size)
    }

    @Test fun oldFilesInTheDownloadFolderAreRemoved() {
        File(dir, "hermes-remote-1.0.0.apk").writeText("old")
        Updater.download(release(), dir, "test", false)
        assertFalse(File(dir, "hermes-remote-1.0.0.apk").exists())
    }

    @Test fun plainHttpIsRefusedWhenHostsAreRestricted() {
        // With restrictHosts (every release build) a download that does not end on https must fail.
        try { Updater.download(release(), dir, "test", restrictHosts = true); fail("expected IOException") }
        catch (e: java.io.IOException) { assertEquals("not https", e.message) }
    }
}
