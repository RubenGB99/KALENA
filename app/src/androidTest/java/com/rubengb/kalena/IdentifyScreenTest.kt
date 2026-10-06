package com.rubengb.kalena

import android.util.Log
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.rubengb.kalena.ui.navigation.HomeRoute
import com.rubengb.kalena.ui.navigation.IdentifyRoute
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.rubengb.kalena.ui.identify.IdentifyScreen
import com.rubengb.kalena.ui.navigation.LocalAppContainer
import com.rubengb.kalena.ui.navigation.LocalNavigator
import com.rubengb.kalena.ui.navigation.Navigator
import com.rubengb.kalena.ui.theme.SonoraTheme
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * "Identificar canción" on its own (no Jellyfin login needed): opens without a token, saves a
 * dummy one and runs one attempt. AudD rejects the dummy token (no credit is used); the screen
 * must end in an error state and the app must never close.
 */
@RunWith(AndroidJUnit4::class)
class IdentifyScreenTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val container
        get() = (InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as KalenaApp).container

    private val navigator = object : Navigator {
        override fun openAlbum(id: String) = Unit
        override fun openArtist(id: String) = Unit
        override fun openPlaylist(id: String) = Unit
        override fun openGenre(id: String, name: String) = Unit
        override fun openSong(id: String) = Unit
        override fun openSettings(category: String?) = Unit
        override fun openEqualizer() = Unit
        override fun openPlayer() = Unit
        override fun openLibrary(search: String?) = Unit
        override fun openOffline() = Unit
        override fun back() = Unit
    }

    private fun shell(cmd: String) {
        val pfd = InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand(cmd)
        android.os.ParcelFileDescriptor.AutoCloseInputStream(pfd).use { it.readBytes() }
    }

    /** Like tapping the ear in the bar: navigates to the typed route that hosts the screen. */
    @Test
    fun navigatingToIdentifyOpensTheScreen() {
        runBlocking { container.auddTokens.clear() }
        Log.i("SonoraE2E", "STEP: identify navigate")
        compose.setContent {
            val nav = rememberNavController()
            SonoraTheme {
                CompositionLocalProvider(LocalAppContainer provides container, LocalNavigator provides navigator) {
                    NavHost(nav, startDestination = HomeRoute) {
                        composable<HomeRoute> { Text("Inicio") }
                        composable<IdentifyRoute> { IdentifyScreen(PaddingValues()) }
                    }
                }
            }
            LaunchedEffect(Unit) { nav.navigate(IdentifyRoute) }
        }
        compose.waitUntil(15_000) { compose.onAllNodesWithText("Identificador no configurado").fetchSemanticsNodes().isNotEmpty() }
        Log.i("SonoraE2E", "identify navigate ok")
    }

    @Test
    fun identifyFlowNeverCrashes() {
        runBlocking {
            container.auddTokens.clear()
            container.recognitionTrialLog.clear()
        }
        Log.i("SonoraE2E", "STEP: identify open")
        compose.setContent {
            SonoraTheme {
                CompositionLocalProvider(LocalAppContainer provides container, LocalNavigator provides navigator) {
                    IdentifyScreen(PaddingValues())
                }
            }
        }
        compose.waitUntil(15_000) { compose.onAllNodesWithText("Identificador no configurado").fetchSemanticsNodes().isNotEmpty() }

        Log.i("SonoraE2E", "STEP: identify token")
        compose.onAllNodes(hasSetTextAction())[0].performTextInput("e2e-invalid-token")
        compose.onNodeWithText("Guardar").performClick()
        compose.waitUntil(15_000) { compose.onAllNodesWithText("Kalena escuchará", substring = true).fetchSemanticsNodes().isNotEmpty() }

        Log.i("SonoraE2E", "STEP: identify start")
        shell("pm grant ${compose.activity.packageName} android.permission.RECORD_AUDIO")
        compose.onAllNodesWithContentDescription("Empezar a identificar")[0].performClick()
        val ends = listOf("Volver a intentar", "Token de AudD no válido", "No se ha encontrado la canción.", "Identificaciones agotadas")
        compose.waitUntil(60_000) { ends.any { compose.onAllNodesWithText(it).fetchSemanticsNodes().isNotEmpty() } }
        Log.i("SonoraE2E", "identify ended with: ${ends.filter { compose.onAllNodesWithText(it).fetchSemanticsNodes().isNotEmpty() }}")
        Log.i("SonoraE2E", "identify record: " + runBlocking { container.recognitionTrialLog.export() })
        runBlocking {
            container.auddTokens.clear()
            container.recognitionTrialLog.clear()
        }
    }
}
