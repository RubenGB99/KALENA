package com.rubengb.kalena

import android.Manifest
import android.os.Build
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import com.rubengb.kalena.data.session.SessionState
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.TestRule
import org.junit.runner.RunWith

/**
 * Only signs in to the test Jellyfin and waits for Inicio (e2e/startup-probe.sh): the app stays
 * installed and signed in, so the probe can then open it cold, again and again, and measure how
 * its opening animation runs.
 */
@RunWith(AndroidJUnit4::class)
class StartupLoginTest {
    private val permissions: TestRule = if (Build.VERSION.SDK_INT >= 33) {
        GrantPermissionRule.grant(Manifest.permission.POST_NOTIFICATIONS)
    } else {
        GrantPermissionRule.grant()
    }
    private val compose = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val rules: RuleChain = RuleChain.outerRule(permissions).around(compose)

    private val args = InstrumentationRegistry.getArguments()
    private val container get() = (compose.activity.application as KalenaApp).container

    @Test
    fun signIn() {
        compose.waitUntil(30_000) { compose.onAllNodes(hasTestTag("login_lan")).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("login_lan").performTextInput(args.getString("jellyfinLan") ?: "http://10.0.2.2:8098")
        compose.onNodeWithTag("login_wan").performTextInput(args.getString("jellyfinWan") ?: "http://10.0.2.2:8096")
        compose.onNodeWithTag("login_user").performTextInput("tester")
        compose.onNodeWithTag("login_password").performTextInput("sonora-e2e")
        compose.onNodeWithTag("login_submit").performSemanticsAction(SemanticsActions.OnClick)
        val end = System.currentTimeMillis() + 90_000
        while (container.sessionManager.state.value !is SessionState.Active && System.currentTimeMillis() < end) Thread.sleep(250)
        compose.waitUntil(60_000) { compose.onAllNodesWithText("Tus mezclas").fetchSemanticsNodes().isNotEmpty() }
        // Inicio read once, so it is kept on the device as on a real phone (shown first next time).
        Thread.sleep(5_000)
        // With «play»: an album is left in the queue, so the mini-player and the player can be opened.
        if (args.getString("play") == "true") {
            val songs = kotlinx.coroutines.runBlocking {
                val album = container.library.albumsPage(0, 1).first.first()
                container.library.albumSongs(album.id)
            }
            compose.runOnUiThread {
                container.player.play(songs, 0, com.rubengb.kalena.domain.model.PlaybackContext(com.rubengb.kalena.domain.model.ContextType.ALBUM, null, null))
            }
            Thread.sleep(4_000)
        }
    }
}
