package com.rubengb.kalena.connect

import com.rubengb.kalena.data.jellyfin.JellyfinApi
import com.rubengb.kalena.data.jellyfin.dto.BaseItemDto
import com.rubengb.kalena.data.jellyfin.dto.SessionInfoDto
import com.rubengb.kalena.data.jellyfin.dto.SessionPlayStateDto
import com.rubengb.kalena.data.session.SessionState
import com.rubengb.kalena.data.session.StoredSession
import com.rubengb.kalena.ui.material.MaterialShots
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.*
import org.junit.Test

/** 3.16.15: the music sent to another device and asked back before that one has said it plays. */
class ChangeOfMindTest : MaterialShots() {
    private val asked = java.util.Collections.synchronizedList(ArrayList<String>())
    private fun field(o: Any, name: String) = o.javaClass.getDeclaredField(name).apply { isAccessible = true }

    private fun backAtOnce(loaded: BaseItemDto?) {
        val tablet = SessionInfoDto(id = "st", client = "Kalena", deviceId = "dt", deviceName = "Tablet", supportsRemoteControl = true, playableMediaTypes = listOf("Audio"), nowPlayingItem = loaded, playState = SessionPlayStateDto(isPaused = true))
        val api = java.lang.reflect.Proxy.newProxyInstance(javaClass.classLoader, arrayOf(JellyfinApi::class.java)) { _, m, a ->
            when (m.name) {
                "sessions" -> listOf(tablet)
                "playOnSession" -> { asked += "suena ${a[2]}"; retrofit2.Response.success(Unit) }
                "sessionPlaystate" -> { asked += a[1] as String; retrofit2.Response.success(Unit) }
                else -> { if (m.name.contains("item", true)) asked += m.name; throw java.io.IOException("sin red") }
            }
        } as JellyfinApi
        // (No player's service here.)
        val app = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.app.Application>()
        org.robolectric.Shadows.shadowOf(app).declareComponentUnbindable(android.content.ComponentName(app, com.rubengb.kalena.player.PlaybackService::class.java))
        val connect = container.connect
        field(connect, "api").set(connect, api)
        val sessions = field(connect, "session").get(connect)!!
        @Suppress("UNCHECKED_CAST") val session = field(sessions, "_state").get(sessions) as MutableStateFlow<SessionState>
        session.value = SessionState.Active(StoredSession("s", "s", "u", "u", null, "http://127.0.0.1:1", "x"))
        val mine = song("The Fate of Ophelia", "Taylor Swift")
        queue(listOf(mine, song("Enemy", "Imagine Dragons")), 0)
        val queueContext = com.rubengb.kalena.domain.model.PlaybackContext(com.rubengb.kalena.domain.model.ContextType.PLAYLIST, "p", "Favoritas")
        @Suppress("UNCHECKED_CAST") val state = field(container.player, "_state").get(container.player) as MutableStateFlow<com.rubengb.kalena.player.PlayerUiState>
        state.value = state.value.copy(currentContext = queueContext)
        fun settle(ms: Long) { val end = System.currentTimeMillis() + ms; while (System.currentTimeMillis() < end) { org.robolectric.shadows.ShadowLooper.idleMainLooper(); Thread.sleep(5) } }
        var played: com.rubengb.kalena.domain.model.PlaybackContext? = null; container.player.onPlayContext = { played = it }
        settle(100); asked.clear()
        compose.runOnUiThread { connect.moveTo(ConnectDevice("st", "dt", "Tablet", "Kalena", null, null, null, 0, 0, true, emptyList(), null, 0)); connect.bringHere(null) }
        settle(800)
        assertEquals("sent, and stopped there to come back", listOf("suena ${mine.id},${song("Enemy", "").id}", "Pause"), asked.toList())
        assertEquals("still from its playlist", queueContext, played)
        assertNull("nobody followed", connect.controlling.value); assertEquals(0, connect.moving.value)
        assertEquals("it is still shown", mine.id, container.player.state.value.current?.id)
    }

    @Test fun nothingLoadedThere() = backAtOnce(null)
    @Test fun anOldSongThere() = backAtOnce(BaseItemDto(id = "vieja", name = "Vieja"))
}
