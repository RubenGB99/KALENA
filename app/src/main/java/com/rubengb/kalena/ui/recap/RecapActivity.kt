package com.rubengb.kalena.ui.recap

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.content.ClipData
import android.graphics.Bitmap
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.core.content.FileProvider
import androidx.lifecycle.lifecycleScope
import com.rubengb.kalena.core.Outcome
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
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

    private var music: RecapMusic? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        val container = (application as KalenaApp).container
        val year = intent.getIntExtra(EXTRA_YEAR, java.time.LocalDate.now().year)
        val music = RecapMusic(this, container.playerFactory, container.streamResolver).also { it.start() }
        this.music = music
        setContent {
            val settings by container.settings.settings.collectAsStateWithLifecycle()
            CompositionLocalProvider(LocalAppContainer provides container) {
                SonoraTheme(
                    visual = VisualPrefs(reduceMotion = settings.reduceMotion),
                    // Kalena's font around the stories too (they keep their own design).
                    fontFamily = if (settings.font == com.rubengb.kalena.data.settings.FontChoice.ZUNEKI) {
                        com.rubengb.kalena.ui.theme.ZunekiFamily
                    } else androidx.compose.ui.text.font.FontFamily.Default,
                ) {
                    RecapScreen(year, music, onShare = ::share, onClose = ::finish)
                }
            }
        }
    }

    override fun onStop() {
        super.onStop()
        music?.setInBackground(true)
    }

    override fun onStart() {
        super.onStart()
        music?.setInBackground(false)
    }

    override fun onDestroy() {
        music?.release()
        music = null
        super.onDestroy()
    }

    /** For the end-to-end test (main thread): a fragment is sounding / Kalena was paused for it. */
    internal fun musicSounding(): Boolean = music?.isSounding == true
    internal fun kalenaPaused(): Boolean = music?.pausedKalena == true

    /** Shares the picture of a story (PNG in the app's cache, read-only for the app chosen). */
    private fun share(picture: ImageBitmap) {
        lifecycleScope.launch {
            val uri = withContext(Dispatchers.IO) {
                runCatching {
                    val dir = File(cacheDir, "recap-share").apply { mkdirs() }
                    val file = File(dir, "kalena-recap.png")
                    file.outputStream().use { picture.asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }
                    FileProvider.getUriForFile(this@RecapActivity, "$packageName.recapshare", file)
                }.getOrNull()
            } ?: return@launch
            val send = Intent(Intent.ACTION_SEND)
                .setType("image/png")
                .putExtra(Intent.EXTRA_STREAM, uri)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            send.clipData = ClipData.newRawUri(null, uri)
            runCatching { startActivity(Intent.createChooser(send, "Compartir esta historia")) }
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
private fun RecapScreen(year: Int, music: RecapMusic, onShare: (ImageBitmap) -> Unit, onClose: () -> Unit) {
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
    val scope = rememberCoroutineScope()
    val s = stats
    when {
        s != null && !s.isEmpty -> Recap2026(
            s,
            name,
            onClose,
            music = music,
            onShare = onShare,
            onCreatePlaylist = {
                when (val made = container.playlists.create("Kalena Recap $year", s.yearSongs)) {
                    is Outcome.Success -> {
                        container.settings.update { it.copy(recapPlaylists = it.recapPlaylists + (year to made.value)) }
                        true
                    }
                    is Outcome.Failure -> false
                }
            },
            playlistMade = year in settings.recapPlaylists,
            onSeenAll = { scope.launch { container.settings.update { if (year in it.recapSeen) it else it.copy(recapSeen = it.recapSeen + year) } } },
        )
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
