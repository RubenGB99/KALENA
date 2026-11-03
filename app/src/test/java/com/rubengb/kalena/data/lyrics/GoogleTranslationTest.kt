package com.rubengb.kalena.data.lyrics

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.rubengb.kalena.di.AppContainer
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** 3.0.1: the lyrics go to Google Translate in one request and come back one per line. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34])
class GoogleTranslationTest {
    private fun translator(server: MockWebServer): LyricsTranslator {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val c = AppContainer(app)
        return LyricsTranslator(c.bareClient, c.json, c.geminiKey, c.api, c.sessionManager, java.io.File(app.filesDir, "tr-" + System.nanoTime()), c.appScope,
            baseUrl = server.url("/gemini/").toString(), translateUrl = server.url("/").toString())
    }

    @Test fun wholeLyricsInOneRequestBackByLine() = runBlocking {
        val server = MockWebServer()
        // Two sentences per segment, as Google cuts them; the line breaks kept inside.
        server.enqueue(MockResponse().setBody("""[[["Las luces de la ciudad se apagan\n","City lights are fading out\n",null,null,10],["Pero aún oigo tu voz","But I still hear your voice",null,null,10]],null,"en"]"""))
        server.start()
        val t = translator(server)
        val lyrics = com.rubengb.kalena.domain.model.Lyrics(
            listOf("City lights are fading out", "", "But I still hear your voice").mapIndexed { i, s -> com.rubengb.kalena.domain.model.LyricLine(s, i * 1000L, emptyList()) },
            com.rubengb.kalena.domain.model.LyricsSync.LINE, "test",
        )
        val r = t.translate("song-g1", lyrics)
        assertTrue(r is LyricsTranslator.Result.Done)
        val lines = (r as LyricsTranslator.Result.Done).translation.lines
        assertEquals(listOf("Las luces de la ciudad se apagan", null, "Pero aún oigo tu voz"), lines)
        val req = server.takeRequest()
        assertEquals("/translate_a/single", req.path)
        assertTrue(req.body.readUtf8().contains("tl=es"))
        server.shutdown()
    }

    @Test fun spanishLyricsAreNotTranslated() = runBlocking {
        val server = MockWebServer()
        server.enqueue(MockResponse().setBody("""[[["Hola","Hola",null,null,10]],null,"es"]"""))
        server.start()
        val lyrics = com.rubengb.kalena.domain.model.Lyrics(listOf(com.rubengb.kalena.domain.model.LyricLine("Hola", 0L, emptyList())), com.rubengb.kalena.domain.model.LyricsSync.LINE, "test")
        val r = translator(server).translate("song-g2", lyrics) as LyricsTranslator.Result.Done
        assertTrue(r.translation.alreadySpanish)
        server.shutdown()
    }
}
