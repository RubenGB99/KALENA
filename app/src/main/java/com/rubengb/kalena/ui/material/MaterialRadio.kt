package com.rubengb.kalena.ui.material

import androidx.compose.ui.draw.drawWithContent
import dev.chrisbanes.haze.hazeSource
import com.rubengb.kalena.ui.theme.liquidGlass
import com.rubengb.kalena.ui.theme.drawAurora
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import kotlin.math.roundToInt
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rubengb.kalena.data.radio.Radio
import com.rubengb.kalena.data.radio.RadioLive
import com.rubengb.kalena.data.radio.RadioStation
import com.rubengb.kalena.ui.components.ArtSize
import com.rubengb.kalena.ui.components.Artwork
import com.rubengb.kalena.ui.navigation.LocalAppContainer
import com.rubengb.kalena.ui.navigation.LocalLayoutClass
import com.rubengb.kalena.ui.navigation.LocalMessenger
import com.rubengb.kalena.ui.navigation.LocalNavigator
import com.rubengb.kalena.ui.navigation.LayoutClass
import com.rubengb.kalena.ui.settings.SettingsCategory

/**
 * Radio in style Material (prototype, 2-nov), also Galaxy's since 3-nov (Jorge, with Rubén's OK:
 * Galaxy takes this screen, with its own title and the pencil to «Ajustes → Radio»): the station heard last in a big card
 * under its heading («Escuchada recientemente», «Ahora suena» or «En pausa») with what is on, its
 * logo and play; «Tus emisoras» as a grid of logos (hold one to take it away); «Descubre más»,
 * Kalena's other stations, with «+» to add them. The stations and the player are the app's.
 * Since 3.16.0 Material has its own page, [RadioDial]; the card and the rest here are Galaxy's.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MaterialRadioScreen(contentPadding: PaddingValues) {
    val container = LocalAppContainer.current
    val navigator = LocalNavigator.current
    val messenger = LocalMessenger.current
    val context = LocalContext.current
    val stations by container.radio.stations.collectAsStateWithLifecycle()
    val kalena by container.radio.kalena.collectAsStateWithLifecycle()
    val player by container.player.localState.collectAsStateWithLifecycle()
    val tablet = LocalLayoutClass.current != LayoutClass.COMPACT
    LaunchedEffect(Unit) { runCatching { container.radio.refresh() } }
    val scheme = MaterialTheme.colorScheme
    val expandPlayer = LocalExpandPlayer.current
    // Galaxy uses this screen too (Jorge, 3-nov, with Rubén's OK): its own title (the app's
    // header font) and the pencil to «Ajustes → Radio», as Galaxy's old screen had.
    val galaxy = com.rubengb.kalena.ui.theme.Sonora.visual.galaxy

    // The station sounding now, else the last one heard (kept on the device).
    val prefs = remember { context.getSharedPreferences("material_radio", android.content.Context.MODE_PRIVATE) }
    val playingUuid = player.current?.id?.takeIf { Radio.isRadio(it) }?.let(Radio::uuidOf)
    var lastUuid by remember { mutableStateOf(prefs.getString("last", null)) }
    LaunchedEffect(playingUuid) {
        if (playingUuid != null && playingUuid != lastUuid) {
            lastUuid = playingUuid
            prefs.edit().putString("last", playingUuid).apply()
        }
    }
    val heroStation = (stations + kalena).firstOrNull { it.uuid == (playingUuid ?: lastUuid) } ?: stations.firstOrNull()
    val heroPlaying = playingUuid != null && playingUuid == heroStation?.uuid
    val playStation: (RadioStation) -> Unit = { s ->
        val list = if (stations.any { it.uuid == s.uuid }) stations else listOf(s)
        container.player.playRadio(list, list.indexOfFirst { it.uuid == s.uuid }.coerceAtLeast(0))
    }
    val discover = kalena.filter { k -> stations.none { it.uuid == k.uuid } }

    // Galaxy too since 3.19.30 (Jorge, 29-dic: «la radio como en Material, pero la parte de color del fondo pon
    // una aurora y los botones como los del reproductor»): the same dial, Galaxy's aurora and buttons.
    if (!galaxy || com.rubengb.kalena.ui.theme.Sonora.visual.galaxyNew) {
        // Material's own page (3.16.0). Picked on the dial with the radio stopped or paused: at the front, ready.
        var picked by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<String?>(null) }
        // Tuned while it sounds: it is about to, till the player says so (or five seconds have gone).
        var tuning by remember { mutableStateOf<String?>(null) }
        val before = androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(playingUuid) }
        LaunchedEffect(playingUuid) { if (before.value != playingUuid) { before.value = playingUuid; picked = null; tuning = null } }
        LaunchedEffect(tuning) { if (tuning != null) { kotlinx.coroutines.delay(5_000); tuning = null; picked = null } }
        // (Also one just taken off your stations, while it sounds.)
        val front = container.radio.known(picked) ?: container.radio.known(playingUuid) ?: heroStation
        // Sounding, connecting or cut off and being tried again; one that could not be reached is none, and ▶ tries again.
        val again by container.playerState.radioReconnecting.collectAsStateWithLifecycle()
        val connecting = playingUuid != null && !player.isPlaying && player.playWhenReady && (player.isBuffering || again)
        val sounds = playingUuid != null && player.isPlaying || connecting
        // Set going from elsewhere (the notification) with another at the front: the one that sounds comes to it.
        LaunchedEffect(sounds) { if (sounds && tuning == null) picked = null }
        val live = if (playingUuid != null) player.liveTitle?.let(RadioLive::split) else null
        val cover by androidx.compose.runtime.produceState<com.rubengb.kalena.domain.model.ArtworkRef?>(null, live) {
            value = null
            value = live?.let { (artist, title) -> runCatching { container.liveCovers.find(artist, title) }.getOrNull() }
        }
        val play: (RadioStation) -> Unit = { s -> if (s.uuid != playingUuid) { picked = s.uuid; tuning = s.uuid }; playStation(s) }
        val onAir = tuning ?: playingUuid
        RadioDial(
            RadioDialData(
                stations, discover, front, onAir = onAir, sounding = tuning != null || sounds, buffering = tuning != null || connecting,
                failed = playingUuid != null && tuning == null && player.playWhenReady && !sounds,
                live = live.takeIf { tuning == null }, cover = cover.takeIf { tuning == null }, heard = lastUuid,
            ),
            tablet, contentPadding,
            onTune = { s -> if (sounds) play(s) else picked = s.uuid.takeIf { it != playingUuid } },
            onPlay = play,
            onToggle = { if (tuning != null || sounds) { tuning = null; container.player.pauseHere() } else front?.let(playStation) },
            onStep = { d ->
                // On air, the player's own next (its queue of stations); else the one beside it.
                if (sounds && tuning == null && front?.uuid == playingUuid && stations.any { it.uuid == playingUuid }) { if (d > 0) container.player.next() else container.player.previousSong() }
                else if (stations.isNotEmpty()) {
                    val i = stations.indexOfFirst { it.uuid == front?.uuid }
                    play(stations[if (i < 0) 0 else (i + d + stations.size) % stations.size])
                }
            },
            // Tablet (Jorge's list of 8-nov): no player here, the page has its controls.
            onOpen = if (tablet) null else expandPlayer,
            onAdd = { s -> container.radio.add(s); messenger.show("${s.shownName} añadida a tus emisoras") },
            onRemove = { s -> container.radio.remove(s.uuid); messenger.show("${s.shownName} quitada de tus emisoras") },
        )
        return
    }

    // Galaxy's, from here on.
    // Jorge, 11-nov: the title and «Ahora suena» stay; only «Tus emisoras» and «Descubre más» scroll.
    Column(Modifier.fillMaxSize().padding(top = contentPadding.calculateTopPadding())) {
        run {
            Row(Modifier.statusBarsPadding().fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 4.dp).heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                if (galaxy) {
                    Text(
                        "Radio",
                        style = com.rubengb.kalena.ui.theme.headerStyle(MaterialTheme.typography.headlineLarge, "Radio"),
                        color = com.rubengb.kalena.ui.theme.Sonora.colors.textPrimary,
                        modifier = Modifier.weight(1f),
                    )
                    // Jorge, 4-nov: no buttons at the top right (the stations are edited in Ajustes → Radio).
                } else {
                    Text("Radio", style = MaterialTitles.screen(tablet), color = scheme.onSurface, modifier = Modifier.weight(1f))
                    // No «Buscar emisoras» at the top right (Jorge, 4-nov): stations are still found in Buscar.
                }
            }
        }
        if (heroStation != null) {
            run {
                val heading = when {
                    heroPlaying && player.isPlaying -> "Ahora suena"
                    heroPlaying -> "En pausa"
                    else -> "Escuchada recientemente"
                }
                Column {
                    MaterialShelfHead(heading)
                    val live = if (heroPlaying) player.liveTitle?.let(RadioLive::split) else null
                    // The song's cover in the big square (Jorge, 3-nov), once it is found.
                    val cover by androidx.compose.runtime.produceState<com.rubengb.kalena.domain.model.ArtworkRef?>(null, live) {
                        value = null
                        value = live?.let { (artist, title) -> runCatching { container.liveCovers.find(artist, title) }.getOrNull() }
                    }
                    Hero(
                        station = heroStation,
                        cover = cover,
                        title = live?.second ?: heroStation.shownName,
                        // What is on: the song, then «artist · station»; else just the station's name.
                        subtitle = live?.let { listOfNotNull(it.first, heroStation.shownName).joinToString(" · ") },
                        playing = heroPlaying && player.isPlaying,
                        tablet = tablet,
                        onPlay = { if (heroPlaying) container.player.togglePlayPause() else playStation(heroStation) },
                        // Not on air (3.12.5: it changed the song that was playing): the station beside it.
                        onStep = { d ->
                            if (heroPlaying) { if (d > 0) container.player.next() else container.player.previousSong() }
                            else {
                                val at = stations.indexOfFirst { it.uuid == heroStation.uuid }
                                playStation(if (stations.isEmpty()) heroStation else stations[if (at < 0) 0 else (at + d + stations.size) % stations.size])
                            }
                        },
                        // `#rhero`: on air, the card opens the player; else it plays the station.
                        // Tablet (Jorge's list of 8-nov): no player here, the card has its controls.
                        onOpen = { if (tablet) { if (!heroPlaying) playStation(heroStation) } else if (heroPlaying) expandPlayer() else playStation(heroStation) },
                    )
                }
            }
        }
    LazyColumn(
        // The cut a little lower and faded (Jorge, 11-nov): what scrolls fades out under the card.
        Modifier.fillMaxWidth().weight(1f).padding(top = 4.dp).clipToBounds()
            .graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }
            .drawWithContent {
                drawContent()
                drawRect(
                    Brush.verticalGradient(0f to Color.Transparent, 1f to Color.Black, startY = 0f, endY = 28.dp.toPx()),
                    blendMode = androidx.compose.ui.graphics.BlendMode.DstIn,
                )
            },
        // Room for the fade, so «Tus emisoras» starts clear of it.
        contentPadding = PaddingValues(top = 20.dp, bottom = contentPadding.calculateBottomPadding()),
    ) {
        item(key = "mine_head") {
            MaterialShelfHead("Tus emisoras")
        }
        if (stations.isEmpty()) {
            item(key = "mine_empty") {
                Text("Añade emisoras de «Descubre más» con el +, o en Ajustes → Radio.", style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 16.dp))
            }
        } else {
            // `.rlogos`: 3 a row with 12 between on the phone (8 with 16 on a tablet), clean logos with
            // 24 corners; the one on air ringed (3 of the page's colour, 3 of primary) with its
            // equaliser in a dark chip. Pressing rounds it to 36 and shrinks it to 96 %.
            val perRow = if (tablet) 8 else 3
            val gap = if (tablet) 16.dp else 12.dp
            stations.chunked(perRow).forEachIndexed { r, row ->
                item(key = "mine_$r") {
                    Row(Modifier.fillMaxWidth().padding(horizontal = if (tablet) 24.dp else 16.dp).padding(top = if (r == 0) 0.dp else gap), horizontalArrangement = Arrangement.spacedBy(gap)) {
                        row.forEach { s ->
                            StationLogo(
                                s, on = s.uuid == playingUuid, playing = player.isPlaying,
                                onPlay = { playStation(s) },
                                onRemove = {
                                    container.radio.remove(s.uuid)
                                    messenger.show("${s.shownName} quitada de tus emisoras")
                                },
                                modifier = Modifier.weight(1f),
                            )
                        }
                        repeat(perRow - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
        if (discover.isNotEmpty()) {
            item(key = "more") {
                Column {
                    MaterialShelfHead("Descubre más")
                    FadingRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(discover, key = { it.uuid }) { s ->
                            // `.rmore`: 84 wide, the logo 76 with 22 corners, «+» 28 in primary at its top right.
                            Box(Modifier.width(84.dp).clickable(role = Role.Button, onClickLabel = "Escuchar") { playStation(s) }.padding(top = 4.dp)) {
                                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                                    Artwork(Radio.song(s).artwork, contentDescription = null, modifier = Modifier.size(76.dp), size = ArtSize.SMALL, shape = RoundedCornerShape(22.dp), placeholderIcon = Icons.Rounded.Radio, iconBehind = false)
                                    Text(s.shownName, style = MaterialTheme.typography.labelMedium.copy(fontWeight = androidx.compose.ui.text.font.FontWeight(500)), color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
                                }
                                Box(
                                    Modifier.align(Alignment.TopEnd).offset(y = (-4).dp).size(28.dp).graphicsLayer { shadowElevation = 3.dp.toPx(); shape = CircleShape; clip = true }.background(scheme.primary)
                                        .clickable(role = Role.Button) {
                                            container.radio.add(s)
                                            messenger.show("${s.shownName} añadida a tus emisoras")
                                        }
                                        .semantics { contentDescription = "Añadir ${s.shownName} a tus emisoras" },
                                    contentAlignment = Alignment.Center,
                                ) { MSym("add", size = 20.dp, tint = scheme.onPrimary) }
                            }
                        }
                    }
                }
            }
        }
        item(key = "end") { Spacer(Modifier.height(24.dp)) }
    }
    }
}

/**
 * The prototype's `.rhero`: 236 high (260 on a tablet) with 32 corners; behind, the picture blurred
 * (36) and darkened (62 %) under a dark gradient from the left; the logo 44 (12 corners) at the top
 * left with «EN DIRECTO» beside it (22 high, black 35 %, its dot pulsing); the picture 132 (22
 * corners, deep shadow) at the top right; at the bottom what is on (700 24/30) and who (body-m 85 %)
 * and the white play/pause 48 (64 on a tablet, centred on the picture), its corners tightening when
 * pressed. Kalena knows no cover of what a station plays, so the picture is the station's logo
 * (what the prototype shows until the cover is known).
 */
@Composable
private fun Hero(station: RadioStation, cover: com.rubengb.kalena.domain.model.ArtworkRef?, title: String, subtitle: String?, playing: Boolean, tablet: Boolean, onPlay: () -> Unit, onStep: (Int) -> Unit, onOpen: () -> Unit) {
    val art = Radio.song(station).artwork
    // The song's cover, when known, fades in over the logo in 700 ms (prototype `.rhero .cv img`),
    // and is what is blurred behind; the logo stays in the small square.
    val coverIn by androidx.compose.animation.core.animateFloatAsState(if (cover != null) 1f else 0f, com.rubengb.kalena.ui.theme.Expressive.slowEffects(), label = "heroCover")
    var lastCover by remember { mutableStateOf(cover) }
    LaunchedEffect(cover) { if (cover != null) lastCover = cover }
    // Phone: a little bigger (Jorge, 11-nov).
    // Phone 140: with 150 it touched the controls under it (Jorge, 11-nov).
    val cv = if (tablet) 220.dp else 140.dp
    val galaxy = com.rubengb.kalena.ui.theme.Sonora.visual.galaxy
    Box(
        Modifier.fillMaxWidth().padding(horizontal = if (tablet) 24.dp else 16.dp).height(if (tablet) 260.dp else 236.dp).clip(RoundedCornerShape(32.dp))
            .background(Color(0xFF202020)).clickable(role = Role.Button, onClick = onOpen),
    ) {
        val behind = lastCover?.takeIf { coverIn > 0.5f } ?: art
        // Galaxy: the card's aurora is what its glass buttons and «EN DIRECTO» blur (Jorge, 11-nov).
        val haze = remember { dev.chrisbanes.haze.HazeState() }
        androidx.compose.runtime.CompositionLocalProvider(com.rubengb.kalena.ui.theme.LocalPlayerHaze provides haze.takeIf { galaxy }) { Box(Modifier.fillMaxSize()) {
        if (galaxy) Box(Modifier.fillMaxSize().hazeSource(haze)) {
            // Galaxy (Jorge, 4-nov): an aurora in motion with the colours of the picture (the song's
            // cover, else the logo), as Galaxy's own backgrounds.
            val c = com.rubengb.kalena.ui.theme.rememberArtworkColors(behind)
            // The same aurora as the player's and the opening's (Jorge, 11-nov): its five glows in
            // the picture's tones, at the player's pace.
            val tones = com.rubengb.kalena.ui.theme.playerTones(c.glows.firstOrNull() ?: c.vibrant)
            val still = com.rubengb.kalena.ui.theme.Sonora.visual.reduceMotion
            val clock by androidx.compose.runtime.produceState(0L, still) {
                if (still) return@produceState
                val start = androidx.compose.runtime.withFrameMillis { it }
                while (true) androidx.compose.runtime.withFrameMillis { value = it - start }
            }
            androidx.compose.foundation.Canvas(Modifier.fillMaxSize().background(Color(0xFF101014))) {
                drawAurora(tones, clock * com.rubengb.kalena.ui.theme.PLAYER_AURORA_PACE, 1f, 1f, 1.35f)
            }
            Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(0f to Color.Black.copy(alpha = 0.35f), 0.7f to Color.Transparent)))
        } else Box(Modifier.fillMaxSize()) {
            Artwork(
                behind, contentDescription = null,
                modifier = Modifier.fillMaxSize().graphicsLayer { scaleX = 1.45f; scaleY = 1.45f }.blur(36.dp),
                size = ArtSize.SMALL, shape = RoundedCornerShape(0.dp), placeholderIcon = Icons.Rounded.Radio, iconBehind = false,
            )
            // brightness(.62)
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.38f)))
            Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(0f to Color.Black.copy(alpha = 0.55f), 0.7f to Color.Black.copy(alpha = 0.08f), 1f to Color.Black.copy(alpha = 0.08f))))
        }
        // The small logo only with the song's cover (Jorge, 4-nov): without it the big square is
        // already the logo, so «EN DIRECTO» takes its place, sliding over with the cover's fade.
        if (coverIn > 0f) Artwork(art, contentDescription = null, modifier = Modifier.padding(start = 20.dp, top = 20.dp).size(44.dp).graphicsLayer { alpha = coverIn; shadowElevation = 6.dp.toPx() * coverIn; shape = RoundedCornerShape(12.dp); clip = true }, size = ArtSize.SMALL, shape = RoundedCornerShape(12.dp), placeholderIcon = Icons.Rounded.Radio, iconBehind = false)
        Row(
            Modifier.offset { androidx.compose.ui.unit.IntOffset((54.dp.toPx() * coverIn).roundToInt(), 0) }.padding(start = 20.dp, top = 31.dp).height(22.dp)
                .then(if (galaxy) Modifier.liquidGlass(RoundedCornerShape(11.dp), state = com.rubengb.kalena.ui.theme.LocalPlayerHaze.current) else Modifier.clip(RoundedCornerShape(11.dp)).background(Color.Black.copy(alpha = 0.35f)))
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            LiveDot()
            Text("EN DIRECTO", style = androidx.compose.ui.text.TextStyle(fontFamily = materialFamily, fontWeight = androidx.compose.ui.text.font.FontWeight(700), fontSize = 11.sp, lineHeight = 11.sp, letterSpacing = 1.sp), color = Color.White)
        }
        Box(
            // Tablet: bigger (Jorge, 11-nov), 20 from the card's top and right as on the phone.
            Modifier.align(Alignment.TopEnd).padding(end = if (tablet) 24.dp else 20.dp, top = 20.dp).size(cv)
                .graphicsLayer { shadowElevation = 14.dp.toPx(); shape = RoundedCornerShape(22.dp); clip = true },
        ) {
            Artwork(art, contentDescription = null, modifier = Modifier.fillMaxSize(), size = ArtSize.MEDIUM, shape = RoundedCornerShape(22.dp), placeholderIcon = Icons.Rounded.Radio, iconBehind = false)
            lastCover?.let { c ->
                Artwork(
                    c, contentDescription = null,
                    modifier = Modifier.fillMaxSize().graphicsLayer { alpha = coverIn },
                    size = ArtSize.MEDIUM, shape = RoundedCornerShape(22.dp), transparentPlaceholder = true,
                )
            }
        }
        Row(
            Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(start = 20.dp, end = if (tablet) cv + 48.dp else 20.dp, bottom = 20.dp),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(Modifier.weight(1f)) {
                // Too long: it moves, never «…» (Jorge, 11-nov); title and subtitle together.
                androidx.compose.runtime.CompositionLocalProvider(
                    com.rubengb.kalena.ui.components.LocalMarqueeSync provides com.rubengb.kalena.ui.components.rememberMarqueeSync(title + (subtitle ?: "")),
                ) {
                    Column {
                        com.rubengb.kalena.ui.components.MarqueeText(title, androidx.compose.ui.text.TextStyle(fontFamily = materialFamily, fontWeight = androidx.compose.ui.text.font.FontWeight(700), fontSize = if (tablet) 24.sp else 28.sp, lineHeight = if (tablet) 30.sp else 34.sp), Color.White)
                        if (subtitle != null) com.rubengb.kalena.ui.components.MarqueeText(subtitle, if (tablet) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.bodyLarge, Color.White.copy(alpha = 0.85f))
                    }
                }
            }
            // Phone: previous, play / pause and next (Jorge, 11-nov: there is no mini-player on Radio).
            HeroControls(playing, onPlay, onStep, full = tablet)
        }
        } }
    }
}

/**
 * The tablet's «Ahora suena» (Jorge's list of 8-nov): the player's controls in the card itself —
 * the station before, play / pause, the next one, the sleep timer and the devices —, since on
 * Radio the tablet shows no player nor mini-player.
 */
@Composable
private fun HeroControls(playing: Boolean, onPlay: () -> Unit, onStep: (Int) -> Unit, full: Boolean = true) {
    var timer by remember { mutableStateOf(false) }
    var devices by remember { mutableStateOf(false) }
    if (timer) com.rubengb.kalena.ui.player.SleepTimerDialog(onDismiss = { timer = false })
    if (devices) OutputCardDialog(onDismiss = { devices = false })
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(if (full) 8.dp else 2.dp)) {
        if (full) HeroRound("bedtime", "Temporizador") { timer = true }
        // Phone: smaller, so the name keeps its room beside them.
        HeroRound("skip_previous", "Emisora anterior", big = true, small = !full) { onStep(-1) }
        HeroPlay(playing, if (full) 64.dp else 48.dp, onPlay)
        HeroRound("skip_next", "Emisora siguiente", big = true, small = !full) { onStep(1) }
        if (full) HeroRound("speaker_group", "Dispositivos") { devices = true }
    }
}

@Composable
private fun HeroRound(icon: String, label: String, big: Boolean = false, small: Boolean = false, onClick: () -> Unit) {
    // 3.8.5: in Material, Material 3 Expressive's icon button (squares up while pressed); Galaxy as it was.
    if (!com.rubengb.kalena.ui.theme.Sonora.visual.galaxy) {
        val press = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
        androidx.compose.material3.FilledIconButton(
            onClick = onClick,
            shapes = androidx.compose.material3.IconButtonDefaults.shapes(),
            colors = androidx.compose.material3.IconButtonDefaults.filledIconButtonColors(
                containerColor = if (big) Color.Transparent else Color.White.copy(alpha = 0.14f), contentColor = Color.White,
            ),
            interactionSource = press,
            modifier = with(com.rubengb.kalena.ui.components.KalenaPressScope) { Modifier.size(if (small) 40.dp else 48.dp).pressOf(press) }.semantics { contentDescription = label },
        ) { MSym(icon, size = if (small) 30.dp else if (big) 36.dp else 24.dp, fill = big, tint = Color.White) }
        return
    }
    Box(
        Modifier.size(if (small) 40.dp else 48.dp)
            .then(
                if (big) Modifier.clip(CircleShape)
                else if (com.rubengb.kalena.ui.theme.Sonora.visual.galaxy) Modifier.liquidGlass(CircleShape, state = com.rubengb.kalena.ui.theme.LocalPlayerHaze.current)
                else Modifier.clip(CircleShape).background(Color.White.copy(alpha = 0.14f)),
            )
            .clickable(role = Role.Button, onClickLabel = label, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { MSym(icon, size = if (small) 30.dp else if (big) 36.dp else 24.dp, fill = big, tint = Color.White) }
}

@Composable
private fun HeroPlay(playing: Boolean, size: androidx.compose.ui.unit.Dp, onPlay: () -> Unit) {
    val galaxy = com.rubengb.kalena.ui.theme.Sonora.visual.galaxy
    val press = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val pressed by press.collectIsPressedAsState()
    val corner by androidx.compose.animation.core.animateDpAsState(if (pressed) size * 0.29f else size / 2, com.rubengb.kalena.ui.theme.Expressive.fastSpatial(), label = "ppCorner")
    Box(
        // Galaxy: its translucent circle with a light icon, as the mini-player's (Jorge, 4-nov).
        Modifier.size(size).clip(RoundedCornerShape(corner))
            // Galaxy: frosted glass, as the player's (Jorge, 11-nov).
            .then(if (galaxy) Modifier.liquidGlass(RoundedCornerShape(corner), state = com.rubengb.kalena.ui.theme.LocalPlayerHaze.current) else Modifier.background(Color.White))
            .clickable(interactionSource = press, indication = androidx.compose.material3.ripple(), role = Role.Button, onClick = onPlay)
            .semantics { contentDescription = if (playing) "Pausar" else "Escuchar" },
        contentAlignment = Alignment.Center,
    ) {
        if (galaxy) com.rubengb.kalena.ui.components.PlayPauseIcon(isPlaying = playing, tint = Color.White, modifier = Modifier.size(if (size > 50.dp) 32.dp else 26.dp))
        else MSym(if (playing) "pause" else "play_arrow", size = if (size > 50.dp) 34.dp else 28.dp, tint = Color(0xFF111111), fill = true)
    }
}

/** `.rlogo`: a station's clean logo (24 corners); pressing rounds it to 36 and shrinks it to 96 %. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun StationLogo(s: RadioStation, on: Boolean, playing: Boolean, onPlay: () -> Unit, onRemove: () -> Unit, modifier: Modifier) {
    val scheme = MaterialTheme.colorScheme
    val press = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val pressed by press.collectIsPressedAsState()
    val ease = androidx.compose.animation.core.tween<androidx.compose.ui.unit.Dp>(300, easing = androidx.compose.animation.core.CubicBezierEasing(0.2f, 0f, 0f, 1f))
    val corner by androidx.compose.animation.core.animateDpAsState(if (pressed) 36.dp else 24.dp, ease, label = "logoCorner")
    val scale by androidx.compose.animation.core.animateFloatAsState(if (pressed) 0.96f else 1f, com.rubengb.kalena.ui.theme.Expressive.fastSpatial(), label = "logoScale")
    Box(
        modifier.aspectRatio(1f).graphicsLayer { scaleX = scale; scaleY = scale }
            .then(if (on) Modifier.border(3.dp, scheme.primary, RoundedCornerShape(corner + 6.dp)).padding(6.dp) else Modifier)
            .clip(RoundedCornerShape(corner))
            .combinedClickable(
                interactionSource = press, indication = androidx.compose.material3.ripple(),
                role = Role.Button, onClickLabel = "Escuchar", onClick = onPlay,
                onLongClickLabel = "Quitar de tus emisoras", onLongClick = onRemove,
            )
            .semantics { contentDescription = s.shownName },
    ) {
        Artwork(Radio.song(s).artwork, contentDescription = null, modifier = Modifier.fillMaxSize(), size = ArtSize.MEDIUM, shape = RoundedCornerShape(0.dp), placeholderIcon = Icons.Rounded.Radio, iconBehind = false)
        if (on) Row(
            Modifier.align(Alignment.BottomEnd).padding(8.dp).clip(RoundedCornerShape(10.dp)).background(Color.Black.copy(alpha = 0.65f)).padding(horizontal = 6.dp, vertical = 5.dp).height(14.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.Bottom,
        ) { EqBars(playing) }
    }
}

/** `.eq`: three 3-wide bars rising 3 → 12 and back (0.9 s, out of step); flat at 3 when paused. */
@Composable
private fun EqBars(playing: Boolean) {
    val t = androidx.compose.animation.core.rememberInfiniteTransition(label = "eq")
    listOf(0, 300, 600).forEach { lag ->
        val h by t.animateFloat(
            3f, 12f,
            androidx.compose.animation.core.infiniteRepeatable(androidx.compose.animation.core.tween(900, easing = androidx.compose.animation.core.FastOutSlowInEasing), androidx.compose.animation.core.RepeatMode.Reverse, androidx.compose.animation.core.StartOffset(lag)),
            label = "eqBar",
        )
        Box(Modifier.width(3.dp).height(if (playing) h.dp else 3.dp).clip(RoundedCornerShape(2.dp)).background(Color.White))
    }
}

/**
 * The cover of what [live] says a station plays (LiveCover: your library, else iTunes), or null while it is not known or
 * when there is none.
 */
@Composable
fun rememberRadioCover(live: String?): com.rubengb.kalena.domain.model.ArtworkRef? {
    val container = LocalAppContainer.current
    return androidx.compose.runtime.produceState<com.rubengb.kalena.domain.model.ArtworkRef?>(null, live) {
        value = live?.takeIf { it.isNotBlank() }?.let(RadioLive::split)?.let { (artist, title) -> runCatching { container.liveCovers.find(artist, title) }.getOrNull() }
    }.value
}
