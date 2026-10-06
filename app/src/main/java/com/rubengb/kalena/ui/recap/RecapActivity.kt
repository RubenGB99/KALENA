package com.rubengb.kalena.ui.recap

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rubengb.kalena.KalenaApp
import com.rubengb.kalena.data.recap.RecapStats
import com.rubengb.kalena.ui.navigation.LocalAppContainer
import com.rubengb.kalena.ui.theme.SonoraTheme
import com.rubengb.kalena.ui.theme.VisualPrefs

/**
 * Kalena Recap, on a screen of its own that is always upright (Móvil, and Tablet turns to
 * portrait just for it; the car mode has no way in). Opening it never touches the main screen.
 */
class RecapActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        val container = (application as KalenaApp).container
        val year = intent.getIntExtra(EXTRA_YEAR, java.time.LocalDate.now().year)
        setContent {
            val settings by container.settings.settings.collectAsStateWithLifecycle()
            CompositionLocalProvider(LocalAppContainer provides container) {
                SonoraTheme(visual = VisualPrefs(reduceMotion = settings.reduceMotion)) {
                    RecapScreen(year, onClose = ::finish)
                }
            }
        }
    }

    companion object {
        private const val EXTRA_YEAR = "year"

        fun intent(context: Context, year: Int): Intent =
            Intent(context, RecapActivity::class.java).putExtra(EXTRA_YEAR, year)
    }
}

/** Works out the year's Recap from the listening history of all devices, then shows it. */
@Composable
private fun RecapScreen(year: Int, onClose: () -> Unit) {
    val container = LocalAppContainer.current
    var stats by remember { mutableStateOf<RecapStats?>(null) }
    var loaded by remember { mutableStateOf(false) }
    LaunchedEffect(year) {
        stats = RecapStats.compute(year, container.listeningLogSync.year(year))
        loaded = true
    }
    val profile by container.users.profile.collectAsStateWithLifecycle()
    val settings by container.settings.settings.collectAsStateWithLifecycle()
    val name = (settings.localDisplayName ?: profile?.name ?: container.sessionManager.activeSession()?.userName).orEmpty()
    val s = stats
    when {
        s != null && !s.isEmpty -> Recap2026(s, name, onClose)
        else -> Box(Modifier.fillMaxSize().background(Recap2026Palette.ink), contentAlignment = Alignment.Center) {
            if (!loaded) {
                CircularProgressIndicator(color = Recap2026Palette.teal)
            } else {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(32.dp)) {
                    Text(
                        "Todavía no hay escuchas registradas en $year.",
                        color = Recap2026Palette.cream,
                        textAlign = TextAlign.Center,
                    )
                    TextButton(onClick = onClose) { Text("Cerrar", color = Recap2026Palette.teal) }
                }
            }
        }
    }
}
