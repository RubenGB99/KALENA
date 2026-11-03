package com.rubengb.kalena.desktop

import com.rubengb.kalena.desktop.data.UpdateException
import com.rubengb.kalena.desktop.data.UpdateInfo
import com.rubengb.kalena.desktop.data.Updater
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okio.Buffer
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.security.MessageDigest

/** Kalena for Windows' updater against a «windows» release of mentirijillas. */
class UpdaterTest {
    private val server = MockWebServer()
    private val dir: File = Files.createTempDirectory("kalena-update").toFile()
    private val msi = ByteArray(300_000) { (it % 251).toByte() }
    private val sha = MessageDigest.getInstance("SHA-256").digest(msi).joinToString("") { "%02x".format(it) }
    private var manifest = """{"version":"1.2.0","file":"Kalena-Windows-1.2.0.msi","sha256":"$sha","size":${msi.size}}"""

    private fun updater(): Updater {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest) = when (request.path) {
                "/windows/kalena-windows.json" -> MockResponse().setBody(manifest)
                "/windows/Kalena-Windows-1.2.0.msi" -> MockResponse().setBody(Buffer().write(msi))
                else -> MockResponse().setResponseCode(404)
            }
        }
        server.start()
        return Updater(OkHttpClient(), server.url("/windows").toString().trimEnd('/'), dir)
    }

    @After
    fun stop() {
        server.shutdown()
        dir.deleteRecursively()
    }

    @Test
    fun versions() {
        assertTrue(Updater.newer("1.10.0", "1.9.2"))
        assertTrue(Updater.newer("1.1.0", "1.0.1"))
        assertFalse(Updater.newer("1.0.1", "1.0.1"))
        assertFalse(Updater.newer("1.0.0", "1.0.1"))
    }

    @Test
    fun offersOnlyANewerOne() = runBlocking {
        val u = updater()
        assertEquals("1.2.0", u.check("1.1.0")?.version)
        assertNull(u.check("1.2.0"))
    }

    @Test
    fun downloadsAndChecksTheInstaller() = runBlocking {
        val u = updater()
        val info = u.check("1.1.0")!!
        var last = 0f
        val file = u.download(info) { last = it }
        assertArrayEquals(msi, file.readBytes())
        assertEquals(1f, last)
    }

    @Test
    fun aWrongInstallerIsThrownAway() = runBlocking {
        val u = updater()
        val info = u.check("1.1.0")!!.copy(sha256 = "0".repeat(64))
        try {
            u.download(info) {}
            fail("a wrong installer was kept")
        } catch (e: UpdateException) {
            assertTrue(dir.listFiles().orEmpty().none { it.name.endsWith(".msi") || it.name.endsWith(".part") })
        }
    }

    @Test
    fun onlyAnInstallerOfKalena() = runBlocking {
        manifest = """{"version":"9.0.0","file":"..\\evil.exe","sha256":"$sha"}"""
        val u = updater()
        try {
            u.check("1.0.0")
            fail("a strange file was offered")
        } catch (_: UpdateException) {
        }
    }

    /** Jorge, 27-oct: an installation that did not get applied is told when Kalena opens again. */
    @Test
    fun aFailedInstallationIsToldOnce() {
        val dir = Files.createTempDirectory("kalena-result").toFile()
        val u = Updater(OkHttpClient(), "https://example.invalid", dir)
        assertNull(u.lastResult("1.3.0")) // none
        File(dir, Updater.RESULT).writeText("1603 1.4.0\r\n")
        val said = u.lastResult("1.3.0")
        assertTrue(said!!.contains("1.4.0") && said.contains("1603"))
        assertNull(u.lastResult("1.3.0")) // only once
        dir.deleteRecursively()
    }

    @Test
    fun installMessages() {
        assertNull(Updater.installMessage("0 1.4.0", "1.4.0")) // went well
        assertNull(Updater.installMessage("1603 1.4.0", "1.4.0")) // it is there anyway
        assertTrue(Updater.installMessage("3010 1.4.0", "1.3.0")!!.contains("reiniciar"))
        assertTrue(Updater.installMessage("1602 1.4.0", "1.3.0")!!.contains("cancel"))
        // Ended «well» but this is still the old one: it is said too.
        assertTrue(Updater.installMessage("0 1.4.0", "1.3.0")!!.contains("1.4.0"))
        assertNull(Updater.installMessage("rubbish", "1.3.0"))
    }

    /** Jorge, 30-oct: error 1622. Each quoted path goes to msiexec as ONE argument, never `'"' + … + '"'` (the comma binds first). */
    @Test
    fun msiexecGetsEachPathAsOneArgument() {
        val script = Updater.installScript(
            pid = 42, exe = null,
            msi = "C:\\Users\\Jorge\\AppData\\Local\\Temp\\Kalena-update\\Kalena-Windows-1.5.0.msi",
            log = "C:\\Users\\Jorge\\AppData\\Local\\Temp\\Kalena-update\\install.log",
            result = "C:\\Users\\Jorge\\AppData\\Local\\Temp\\Kalena-update\\install-result.txt",
            version = "1.5.0",
        )
        assertTrue(script.contains("@('/i', '\"C:\\Users\\Jorge\\AppData\\Local\\Temp\\Kalena-update\\Kalena-Windows-1.5.0.msi\"', '/passive', '/norestart', '/l*v', '\"C:\\Users\\Jorge\\AppData\\Local\\Temp\\Kalena-update\\install.log\"')"))
        assertFalse(script.contains("'\"' +"))
    }

    @Test
    fun aQuoteInAPathIsDoubled() {
        val script = Updater.installScript(1, null, "C:\\O'Neil\\k.msi", "C:\\O'Neil\\install.log", "C:\\O'Neil\\r.txt", "1.5.1")
        assertTrue(script.contains("'\"C:\\O''Neil\\k.msi\"'"))
    }
}
