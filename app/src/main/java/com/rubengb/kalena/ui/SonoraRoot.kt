package com.rubengb.kalena.ui

import com.rubengb.kalena.ui.material.MaterialToastHost
import kotlinx.coroutines.flow.first
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.tappableElement
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rubengb.kalena.di.AppContainer
import com.rubengb.kalena.data.session.SessionState
import com.rubengb.kalena.ui.login.LoginScreen
import com.rubengb.kalena.ui.navigation.LayoutClass
import com.rubengb.kalena.ui.navigation.LocalAppContainer
import com.rubengb.kalena.ui.navigation.LocalMessenger
import com.rubengb.kalena.ui.navigation.MainScaffold
import com.rubengb.kalena.ui.navigation.Messenger
import com.rubengb.kalena.ui.theme.Sonora
import com.rubengb.kalena.ui.theme.SonoraTheme
import com.rubengb.kalena.ui.theme.VisualPrefs
import com.rubengb.kalena.ui.theme.fontFamilyFor
import com.rubengb.kalena.ui.theme.rememberArtworkColors
import com.rubengb.kalena.data.settings.AccentPalette
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

@Composable
fun SonoraRoot(
    container: AppContainer,
    layout: LayoutClass,
    openPlayerRequests: StateFlow<Int>,
    onDarkTheme: (Boolean) -> Unit,
) {
    val settings by container.settings.settings.collectAsStateWithLifecycle()
    val session by container.sessionManager.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val systemReduceMotion = remember {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
    val importedFonts by container.fonts.fonts.collectAsStateWithLifecycle()
    val lyricsFonts by container.lyricsFonts.fonts.collectAsStateWithLifecycle()
    val lyricsFamilies = remember(lyricsFonts) { com.rubengb.kalena.ui.theme.lyricsFamiliesFor(lyricsFonts) }
    val carMode = settings.effectiveScreenMode(androidx.compose.ui.platform.LocalConfiguration.current.smallestScreenWidthDp >= 600) ==
        com.rubengb.kalena.data.settings.ScreenMode.CAR
    // Galaxy «Un solo tono» (2-ene): the accent from the song that sounds too, whatever the palette.
    val oneTone = settings.playerStyle == com.rubengb.kalena.data.settings.PlayerStyle.GALAXY && settings.galaxyColors == com.rubengb.kalena.data.settings.GalaxyColors.TONO && !carMode
    val accents: List<Color> = when (if (oneTone) AccentPalette.ARTWORK else settings.palette) {
        AccentPalette.ARTWORK -> {
            // Held while the opening animation moves: new colours would redraw the whole app under it.
            val playing = com.rubengb.kalena.ui.components.heldDuringIntro(container.player.state.collectAsStateWithLifecycle().value)
            val art = rememberArtworkColors(playing.current?.artwork)
            listOf(art.vibrant, lerp(art.vibrant, art.dominant, 0.45f).copy(alpha = 1f), lerp(art.dominant, Color.White, 0.35f))
        }
        AccentPalette.CUSTOM -> settings.customColors.map { Color(it) }
        AccentPalette.WALLPAPER -> if (android.os.Build.VERSION.SDK_INT >= 31) {
            val scheme = androidx.compose.material3.dynamicDarkColorScheme(context)
            listOf(scheme.primary, scheme.tertiary, scheme.secondary)
        } else AccentPalette.KALENA.colors.map { Color(it) }
        else -> settings.palette.colors.map { Color(it) }
    }
    // Animated covers never move in the car (Jorge, 10-oct): the road comes first.
    // The app's font everywhere; ZunekiKalena only in the screens' headers and on playlists'
    // covers (Jorge's note of 13-oct, which undoes «ZunekiKalena en toda la app»).
    val fontFamily = remember(settings.font, importedFonts) { fontFamilyFor(settings.font, importedFonts) }
    // Style Material (3.0.0): Móvil and Tablet take the cover's Material scheme; Coche keeps its look.
    val material = settings.playerStyle == com.rubengb.kalena.data.settings.PlayerStyle.IMMERSIVE && !carMode
    // 3.3.0 (Jorge, 18-nov: «tema claro y oscuro como Galaxy»): Material follows Ajustes → Tema too
    // (Negro is its dark one: the cover's colours need its tinted surfaces).
    val systemDark = androidx.compose.foundation.isSystemInDarkTheme()
    val materialDark = when (settings.theme) {
        com.rubengb.kalena.data.settings.ThemeMode.LIGHT -> false
        com.rubengb.kalena.data.settings.ThemeMode.SYSTEM -> systemDark
        else -> true
    }
    val schemeBeforeBlack = if (material) {
        // Its own palette (Jorge, 4-nov): «Según la portada» by default; any other one seeds
        // Material's scheme from its first colour (the wallpaper's is the system's own scheme).
        val palette = settings.materialPalette
        val wallpaper = palette == AccentPalette.WALLPAPER && android.os.Build.VERSION.SDK_INT >= 31
        // 3.6.90 (Rubén, 15-dic: «muy aleatorios y sin sentido», chose a fixed colour): the screens
        // with no picture of their own keep the palette's colour (Kalena's for «Según la portada»);
        // the player takes what plays (playingScheme, see WithoutBlack) and pages their own cover.
        val fixed = when {
            // (3.9.0: Kalena's calm greys round the wallpaper's colours too.)
            wallpaper -> remember(context, materialDark) { com.rubengb.kalena.ui.material.CoverScheme.calm(if (materialDark) androidx.compose.material3.dynamicDarkColorScheme(context) else androidx.compose.material3.dynamicLightColorScheme(context), materialDark) }
            else -> {
                // Rubén, 17-dic: «el cian no puede ser el color cuando no suena nada, quiero que sea verde
                // oscurillo» → «Verde musgo»: with «Según la portada» and nothing playing, moss green.
                val seed = if (palette == AccentPalette.ARTWORK) MATERIAL_IDLE_SEED
                    else (if (palette == AccentPalette.CUSTOM) settings.customColors else palette.colors).firstOrNull()?.toInt()
                    ?: AccentPalette.KALENA.colors.first().toInt()
                remember(seed, materialDark) { com.rubengb.kalena.ui.material.CoverScheme.colorScheme(seed, dark = materialDark) }
            }
        }
        // Changing the palette fades to it, as before (rememberCoverColorScheme with a fixed scheme).
        com.rubengb.kalena.ui.material.rememberCoverColorScheme(null, fixed, dark = materialDark)
    } else null
    // The player's colours: the cover that plays. Only the cover matters here (Jorge, 3-nov): read in
    // a small part of its own, so the player's other changes (buffering, queue, what a station says)
    // never rebuild the app; and handed down in a local only the player reads (LocalSchemeBeforeBlack).
    val playingScheme = if (material) {
        com.rubengb.kalena.ui.material.rememberCoverColorScheme(rememberPlayingCover(container), dark = materialDark, idle = schemeBeforeBlack)
    } else null
    // «Negro (AMOLED)» (Rubén, 14-dic) is gone from Material since 3.8.17 (Rubén, 21-dic: «el modo
    // amoled quítalo»): a theme saved as it is «Oscuro» there (see shownTheme); Galaxy keeps its black.
    // Remembered: a new object on every recomposition rebuilt the whole app (MaterialTheme's colours are static).
    // Rubén, 17-dic («¿por qué Material siempre está en color cian?» → «colores de la canción que
    // suena»): with «Según la portada», the screens with no picture of their own (Inicio, Biblioteca,
    // Buscar, Ajustes, Perfil) take the colours of what plays, as the mini-player and the bottom bar;
    // with nothing playing, the palette's. A palette chosen in Ajustes keeps its colour.
    val appScheme = if (material && settings.materialPalette == AccentPalette.ARTWORK) playingScheme else schemeBeforeBlack
    val materialScheme = appScheme
    val materialFamily = remember(settings.materialFont, importedFonts) {
        settings.materialFont?.let { fontFamilyFor(it, importedFonts) } ?: com.rubengb.kalena.ui.material.KalenaFamily
    }
    SonoraTheme(
        themeMode = settings.theme,
        visual = VisualPrefs(
            // The glass look is decided by the design and the theme (no user setting).
            glassIntensity = GLASS_INTENSITY,
            dynamicBackground = settings.dynamicBackground,
            animatedCovers = settings.animatedCovers && !carMode,
            favorites = settings.favorites,
            reduceMotion = settings.reduceMotion || systemReduceMotion,
            playlistNames = settings.playlistNames,
            galaxy = settings.playerStyle == com.rubengb.kalena.data.settings.PlayerStyle.GALAXY,
            material = material,
            car = carMode,
            galaxyColors = settings.galaxyColors,
        ),
        accents = accents,
        fontFamily = fontFamily,
        materialScheme = materialScheme,
        materialFamily = materialFamily,
    ) {
      androidx.compose.runtime.CompositionLocalProvider(com.rubengb.kalena.ui.material.LocalCoverFollows provides material, com.rubengb.kalena.ui.material.LocalMaterialDark provides (!material || materialDark), com.rubengb.kalena.ui.material.LocalSchemeBeforeBlack provides playingScheme) {
        val dark = Sonora.colors.isDark
        LaunchedEffect(dark) { onDarkTheme(dark) }
        val snackbar = remember { SnackbarHostState() }
        val scope = rememberCoroutineScope()
        val messenger = remember {
            Messenger { message ->
                scope.launch {
                    snackbar.currentSnackbarData?.dismiss()
                    snackbar.showSnackbar(message)
                }
            }
        }
        LaunchedEffect(Unit) {
            container.playerState.notices.collect { messenger.show(it.message) }
        }
        LaunchedEffect(Unit) {
            container.connect.notices.collect { messenger.show(it) }
        }
        // The artists' photos into the disk cache, once a run on Wi-Fi (Jorge's video of 9-nov).
        val warmContext = androidx.compose.ui.platform.LocalContext.current.applicationContext
        LaunchedEffect(Unit) {
            com.rubengb.kalena.data.artwork.ArtistPhotoWarmer.warm(warmContext, container.library, container.imageLoader)
        }
        CompositionLocalProvider(
            LocalAppContainer provides container,
            LocalMessenger provides messenger,
            com.rubengb.kalena.ui.theme.LocalLyricsFamilies provides lyricsFamilies,
        ) {
            Box(Modifier.fillMaxSize().background(Sonora.colors.background)) {
                // The opening animation also waits (still) for the player's first state, so the
                // mini-player and the colours of what plays are on screen before it moves.
                LaunchedEffect(Unit) {
                    container.player.state.first { it.connected }
                    com.rubengb.kalena.ui.components.StartIntroState.markPlayerReady()
                }
                // The login screen is ready at once (Inicio and Coche say so when they have content).
                LaunchedEffect(session) {
                    if (session != SessionState.Loading && session !is SessionState.Active) {
                        com.rubengb.kalena.ui.components.StartIntroState.markReady()
                    }
                }
                // Inicio comes in from a little bigger at the end of the opening animation.
                Box(
                    Modifier.fillMaxSize().graphicsLayer {
                        val s = com.rubengb.kalena.ui.components.StartIntroState.contentScale
                        scaleX = s
                        scaleY = s
                    },
                ) {
                when (val s = session) {
                    SessionState.Loading -> Splash()
                    SessionState.LoggedOut -> LoginScreen(expired = null)
                    is SessionState.Expired -> LoginScreen(expired = s.session)
                    is SessionState.Active -> {
                        // A new screen mode builds its own shell and navigation (playback is untouched).
                        val large = androidx.compose.ui.platform.LocalConfiguration.current.smallestScreenWidthDp >= 600
                        val mode = settings.effectiveScreenMode(large)
                        androidx.compose.runtime.key(mode) { MainScaffold(layout, openPlayerRequests, mode) }
                        // New versions are looked for once per start; the window appears over everything.
                        LaunchedEffect(Unit) {
                            // After the opening animation, so the update screen never covers it.
                            androidx.compose.runtime.snapshotFlow { com.rubengb.kalena.ui.components.StartIntroState.done }.first { it }
                            container.updates.checkOnStart()
                        }
                        // Móvil and Tablet: the full update screen with the history; Coche keeps the simple window.
                        if (mode == com.rubengb.kalena.data.settings.ScreenMode.CAR) {
                            com.rubengb.kalena.ui.update.UpdateDialog(container.updates)
                        } else {
                            com.rubengb.kalena.ui.update.UpdateScreen(container.updates)
                        }
                    }
                }
                }
                // Material: the prototype's toast instead of Android's snackbar.
                if (com.rubengb.kalena.ui.theme.Sonora.visual.material && session is SessionState.Active) {
                    MaterialToastHost(snackbar, bottom = 172.dp)
                } else SnackbarHost(
                    snackbar,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(bottom = if (session is SessionState.Active) 160.dp else 16.dp),
                )
                // Android's navigation buttons (back, home, recents) over a strip of Kalena's background,
                // so they never float over the songs (Jorge, 12 October). With gesture navigation
                // there is no strip; it follows a change of mode at once. Not in Coche.
                if (!carMode) ButtonNavigationStrip(Modifier.align(Alignment.BottomCenter))
                // Opening animation of Kalena, once per launch, over everything.
                com.rubengb.kalena.ui.components.StartIntro()
                // The next launches' logo in the colour in use (Jorge's list of 8-nov).
                // Material: the K's colour in the opening's cookie (on-primary-container), what it turns into.
                val launchTint = if (com.rubengb.kalena.ui.theme.Sonora.visual.material) androidx.compose.material3.MaterialTheme.colorScheme.onPrimaryContainer
                    else com.rubengb.kalena.ui.theme.Sonora.colors.accent
                val tintActivity = androidx.compose.ui.platform.LocalContext.current as? android.app.Activity
                androidx.compose.runtime.LaunchedEffect(launchTint, com.rubengb.kalena.ui.components.StartIntroState.done) {
                    if (com.rubengb.kalena.ui.components.StartIntroState.done && tintActivity != null) {
                        kotlinx.coroutines.delay(1_500)
                        com.rubengb.kalena.ui.components.SplashTint.follow(tintActivity, launchTint)
                    }
                }
            }
        }
      }
    }
}

@Composable
private fun Splash() {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        com.rubengb.kalena.ui.components.AuroraBackground(Modifier.fillMaxSize())
        com.rubengb.kalena.ui.components.SonoraWordmark(large = true)
    }
}

/**
 * A strip of Kalena's background behind the system's navigation buttons. With buttons the
 * navigation bar can be tapped ([WindowInsets.Companion.tappableElement] has a bottom); with
 * gestures only its thin handle remains and nothing is drawn.
 */
@Composable
private fun ButtonNavigationStrip(modifier: Modifier) {
    val density = androidx.compose.ui.platform.LocalDensity.current
    val buttons = WindowInsets.tappableElement.getBottom(density) > 0
    if (!buttons) return
    Box(
        modifier
            .fillMaxWidth()
            .windowInsetsBottomHeight(WindowInsets.navigationBars)
            .background(Sonora.colors.background.copy(alpha = 0.88f)),
    )
}

/** Fixed glass see-through level (the old "Transparencia del cristal" default). */
private const val GLASS_INTENSITY = 0.6f

/** The cover of what plays (held during the opening animation), changing only when it does. */
@Composable
private fun rememberPlayingCover(container: com.rubengb.kalena.di.AppContainer): com.rubengb.kalena.domain.model.ArtworkRef? {
    val cover = remember { androidx.compose.runtime.mutableStateOf<com.rubengb.kalena.domain.model.ArtworkRef?>(null) }
    // Its own scope: the player's state is read here, and only the cover goes out.
    CoverReader(container) { cover.value = it }
    return cover.value
}

@Composable
private fun CoverReader(container: com.rubengb.kalena.di.AppContainer, onCover: (com.rubengb.kalena.domain.model.ArtworkRef?) -> Unit) {
    val playing = com.rubengb.kalena.ui.components.heldDuringIntro(container.player.state.collectAsStateWithLifecycle().value)
    val art = playing.current?.artwork
    androidx.compose.runtime.SideEffect { onCover(art) }
}

/** Material with «Según la portada» and nothing playing: moss green (Rubén, 17-dic, «Verde musgo»). */
internal const val MATERIAL_IDLE_SEED: Int = 0xFF4A6B2A.toInt()
