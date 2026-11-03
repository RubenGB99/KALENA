package com.rubengb.kalena.data.lyrics

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.rubengb.kalena.di.AppContainer
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 3.0.0: the translation streamed from Gemini, line by line, starting at the line being sung
 * (prototype, 2-nov). Its reader takes lines cut anywhere between pieces of the answer.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34])
class StreamedTranslationTest {
    @Test fun readsLinesCutAcrossPieces() {
        val r = LyricsTranslator.StreamedLines(4)
        assertTrue(!r.add("IDIOMA\ten\n3\tAguan"))
        assertEquals(emptyMap<Int, String>(), r.lines)
        assertTrue(r.add("ta\n4\tNo te vayas\n1"))
        assertEquals(mapOf(2 to "Aguanta", 3 to "No te vayas"), r.lines)
        assertTrue(r.add("\tLas luces\n"))
        assertTrue(r.finish().not())
        assertEquals("en", r.language)
        assertEquals(listOf(2, 3, 0), r.lines.keys.toList())   // in the order they came
    }

    @Test fun ignoresNoiseRepeatsAndNumbersOutside() {
        val r = LyricsTranslator.StreamedLines(2)
        r.add("```\nAquí va la traducción:\n9\tfuera\n1\tuno\n1\tuno otra vez\n2. dos")
        r.finish()
        assertEquals(mapOf(0 to "uno", 1 to "dos"), r.lines)
    }

    @Test fun streamsFromGeminiStartingAtTheSungLine() {
        val server = MockWebServer()
        // An SSE answer in three pieces, lines cut between them, starting at line 3.
        fun piece(text: String) = "data: {\"candidates\":[{\"content\":{\"parts\":[{\"text\":${kotlinx.serialization.json.JsonPrimitive(text)}}]}}]}\r\n\r\n"
        server.enqueue(MockResponse().setHeader("Content-Type", "text/event-stream").setBody(
            piece("IDIOMA\ten\n3\tCada camino") + piece(" que tomo\n4\tMe lleva a ti\n1\tLas luces se apagan\n") + piece("2\tPero aún oigo tu voz"),
        ))
        server.start()
        val app = ApplicationProvider.getApplicationContext<Application>()
        val c = AppContainer(app)
        val t = LyricsTranslator(c.bareClient, c.json, c.geminiKey, c.api, c.sessionManager, app.filesDir, c.appScope, baseUrl = server.url("/").toString(), translateUrl = server.url("/nogoogle/").toString())
        val stream = LyricsTranslator::class.java.declaredMethods.first { it.name == "stream" }.apply { isAccessible = true }
        val seen = mutableListOf<Map<Int, String>>()
        val lines = listOf("City lights are fading out", "But I still hear your voice", "Every road I take tonight", "Leads me back to you")
        val answer = stream.invoke(t, "gemini-flash-latest", "test-key", lines, 2, { m: Map<Int, String> -> seen += m; Unit })
        val req = server.takeRequest()
        assertTrue(req.path!!.contains(":streamGenerateContent?alt=sse"))
        assertEquals("test-key", req.getHeader("x-goog-api-key"))
        assertTrue("asks to start at line 3", req.body.readUtf8().contains("Empieza por la línea 3"))
        // The sung line came first, before the rest of the answer (each piece hands what it finished).
        assertEquals(2, seen.first().keys.first())
        assertEquals("Cada camino que tomo", seen.first()[2])
        assertTrue("it came in pieces, not all at the end", seen.size >= 2)
        assertEquals(4, seen.last().size)
        val got = answer!!.javaClass.getDeclaredField("lines").apply { isAccessible = true }.get(answer) as List<*>
        assertEquals(listOf("Las luces se apagan", "Pero aún oigo tu voz", "Cada camino que tomo", "Me lleva a ti"), got)
        server.shutdown()
    }
}
