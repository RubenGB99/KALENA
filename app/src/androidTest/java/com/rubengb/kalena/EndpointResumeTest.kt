package com.rubengb.kalena

import android.Manifest
import android.os.Build
import androidx.lifecycle.Lifecycle
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.semantics.SemanticsActions
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import com.rubengb.kalena.data.network.ConnectionState
import com.rubengb.kalena.data.network.EndpointKind
import com.rubengb.kalena.data.session.SessionState
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.TestRule
import org.junit.runner.RunWith

/**
 * Regression test for endpoint revalidation after a long Android background interval.
 * Runs against the disposable Jellyfin server created by e2e/setup-jellyfin.sh.
 */
@RunWith(AndroidJUnit4::class)
class EndpointResumeTest {
    private val permissions: TestRule = if (Build.VERSION.SDK_INT >= 33) {
        GrantPermissionRule.grant(Manifest.permission.POST_NOTIFICATIONS)
    } else {
        GrantPermissionRule.grant()
    }
    private val compose = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val rules: RuleChain = RuleChain.outerRule(permissions).around(compose)

    private val args = InstrumentationRegistry.getArguments()
    private val lan = args.getString("jellyfinLan") ?: "http://10.0.2.2:8098"
    private val wan = args.getString("jellyfinWan") ?: "http://10.0.2.2:8096"
    private val container get() = (compose.activity.application as KalenaApp).container

    private fun waitFor(what: String, timeoutMs: Long = 60_000, condition: () -> Boolean) {
        val end = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < end) {
            if (condition()) return
            Thread.sleep(200)
        }
        throw AssertionError("Timed out waiting for: $what")
    }

    private fun shell(command: String) {
        val fd = InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand(command)
        android.os.ParcelFileDescriptor.AutoCloseInputStream(fd).use { it.readBytes() }
    }

    @Test
    fun returningFromBackgroundReprobesTheCurrentEndpoint() {
        compose.waitUntil(30_000) {
            compose.onAllNodes(hasTestTag("login_lan")).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("login_lan").performTextInput(lan)
        compose.onNodeWithTag("login_wan").performTextInput(wan)
        compose.onNodeWithTag("login_user").performTextInput("tester")
        compose.onNodeWithTag("login_password").performTextInput("sonora-e2e")
        compose.onNodeWithTag("login_submit").performSemanticsAction(SemanticsActions.OnClick)

        waitFor("active Jellyfin session") { container.sessionManager.state.value is SessionState.Active }
        waitFor("LAN endpoint selected") {
            (container.endpoints.state.value as? ConnectionState.Connected)?.endpoint?.kind == EndpointKind.LAN
        }
        val generationBeforeBackground = container.endpoints.currentGeneration()
        assertTrue("a connected endpoint must have a generation", generationBeforeBackground > 0L)

        // HOME drives the real Activity lifecycle instead of invoking onStop/onStart directly.
        shell("input keyevent KEYCODE_HOME")
        waitFor("activity stopped") {
            compose.activity.lifecycle.currentState == Lifecycle.State.CREATED
        }

        // The production threshold is 30 seconds. Add margin for emulator scheduling.
        Thread.sleep(32_000)
        shell("monkey -p com.rubengb.sonora.debug 1")

        waitFor("new endpoint resolution after resume", timeoutMs = 45_000) {
            container.endpoints.currentGeneration() > generationBeforeBackground
        }
        assertTrue(
            "the app should reconnect to the LAN endpoint when it remains healthy",
            (container.endpoints.state.value as? ConnectionState.Connected)?.endpoint?.kind == EndpointKind.LAN,
        )
    }
}
