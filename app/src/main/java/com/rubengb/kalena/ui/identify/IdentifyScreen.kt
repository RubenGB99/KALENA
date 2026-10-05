package com.rubengb.kalena.ui.identify

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Hearing
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.rubengb.kalena.data.recognition.RecognitionError
import com.rubengb.kalena.data.recognition.RecognizedSong
import com.rubengb.kalena.ui.navigation.LocalAppContainer
import com.rubengb.kalena.ui.navigation.LocalMessenger
import com.rubengb.kalena.ui.navigation.LocalNavigator
import com.rubengb.kalena.ui.settings.SettingsTopBar
import com.rubengb.kalena.ui.theme.KalenaMotion
import com.rubengb.kalena.ui.theme.KalenaShapes
import com.rubengb.kalena.ui.theme.Sonora
import com.rubengb.kalena.ui.theme.liquidGlass

/**
 * "Identificar canción": listens with the microphone and shows the identified song, with its
 * Spotify link when a reliable one exists. Built from Kalena's own pieces (top bar, frosted
 * glass, theme colours, motion). On a wide screen (Tablet) the listening area and the result
 * sit side by side. Leaving the screen stops listening and frees the microphone.
 */
@Composable
fun IdentifyScreen(contentPadding: PaddingValues) {
    val container = LocalAppContainer.current
    val navigator = LocalNavigator.current
    val vm: IdentifyViewModel = viewModel { IdentifyViewModel(container.songRecognition, container.spotifyLinks) }
    val state by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val activity = context.findActivity()
        val permanentlyDenied = !granted && activity != null &&
            !activity.shouldShowRequestPermissionRationale(Manifest.permission.RECORD_AUDIO)
        vm.onPermissionResult(granted, permanentlyDenied)
    }
    // TODO(ShazamKit): when the real engine is added, listening must start ONLY after an explicit
    // user action (tapping «Identificar canción» or a button on this screen), never because the
    // screen was composed. If Android restores the app with this screen in the back stack, it must
    // show an idle state and wait for the user. Today the engine is not configured, so this call
    // only shows «Identificador no configurado» and never opens the microphone.
    LaunchedEffect(Unit) { vm.start() }
    // Leaving the screen stops listening at once.
    DisposableEffect(Unit) { onDispose { vm.cancel() } }

    val askPermission: () -> Unit = {
        val s = state
        if (s is IdentifyUiState.NeedsPermission && s.permanentlyDenied) {
            context.startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        } else {
            permission.launch(Manifest.permission.RECORD_AUDIO)
        }
    }
    val cancel: () -> Unit = {
        vm.cancel()
        navigator.back()
    }

    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(bottom = contentPadding.calculateBottomPadding()),
    ) {
        SettingsTopBar("Identificar canción", onBack = cancel)
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            val wide = maxWidth >= 700.dp && maxWidth > maxHeight
            if (wide) {
                // Tablet: listening area on the left, status / result on the right.
                Row(Modifier.fillMaxSize().padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                        ListeningOrb(state, onTap = vm::start)
                    }
                    Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                        Body(state, onRetry = vm::start, onCancel = cancel, onAskPermission = askPermission, modifier = Modifier.widthIn(max = 520.dp))
                    }
                }
            } else {
                Column(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Spacer(Modifier.height(12.dp))
                    ListeningOrb(state, onTap = vm::start)
                    Spacer(Modifier.height(28.dp))
                    Body(state, onRetry = vm::start, onCancel = cancel, onAskPermission = askPermission)
                }
            }
        }
    }
}

/** The round frosted-glass button; soft rings ripple out while listening. */
@Composable
private fun ListeningOrb(state: IdentifyUiState, onTap: () -> Unit) {
    val colors = Sonora.colors
    val listening = state is IdentifyUiState.Listening || state is IdentifyUiState.Searching || state is IdentifyUiState.Preparing
    val canRetry = state is IdentifyUiState.NoMatch || state is IdentifyUiState.Failed || state is IdentifyUiState.Found
    val reduceMotion = Sonora.visual.reduceMotion
    Box(Modifier.size(200.dp), contentAlignment = Alignment.Center) {
        if (listening && !reduceMotion) {
            val rings = rememberInfiniteTransition(label = "listenRings")
            val phase by rings.animateFloat(
                initialValue = 0f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(tween(2200, easing = LinearEasing), RepeatMode.Restart),
                label = "listenPhase",
            )
            val accent = colors.accent
            Canvas(Modifier.fillMaxSize()) {
                val base = size.minDimension * 0.28f
                for (i in 0 until 3) {
                    val t = (phase + i / 3f) % 1f
                    drawCircle(
                        color = accent.copy(alpha = 0.35f * (1f - t)),
                        radius = base + (size.minDimension / 2f - base) * t,
                        style = Stroke(width = 2.dp.toPx()),
                    )
                }
            }
        }
        Box(
            Modifier
                .size(116.dp)
                .liquidGlass(CircleShape, elevation = 12.dp)
                .clickable(enabled = canRetry, role = Role.Button, onClickLabel = "Volver a identificar", onClick = onTap),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Rounded.Hearing, contentDescription = null, tint = colors.accent, modifier = Modifier.size(52.dp))
        }
    }
}

@Composable
private fun Body(
    state: IdentifyUiState,
    onRetry: () -> Unit,
    onCancel: () -> Unit,
    onAskPermission: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AnimatedContent(
        targetState = state,
        contentKey = { it::class },
        transitionSpec = { fadeIn(KalenaMotion.enter()) togetherWith fadeOut(KalenaMotion.exit()) },
        modifier = modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
        label = "identifyBody",
    ) { s ->
        when (s) {
            IdentifyUiState.Preparing -> Status("Preparando…", "Un momento", action = "Cancelar", onAction = onCancel, outlined = true)
            IdentifyUiState.Listening -> Status("Escuchando…", "Acerca el dispositivo a la música", action = "Cancelar", onAction = onCancel, outlined = true)
            IdentifyUiState.Searching -> Status("Buscando coincidencia…", "Sigue sonando la canción un momento", action = "Cancelar", onAction = onCancel, outlined = true)
            IdentifyUiState.NoMatch -> Status(
                "No se ha encontrado una coincidencia fiable",
                "Prueba con la música más cerca o con menos ruido de fondo.",
                icon = Icons.Rounded.SearchOff,
                action = "Volver a intentar",
                onAction = onRetry,
            )
            IdentifyUiState.NotConfigured -> Status(
                "Identificador no configurado",
                "El reconocimiento de canciones todavía no está activado en Kalena.",
                icon = Icons.Rounded.Settings,
            )
            is IdentifyUiState.NeedsPermission -> Status(
                "Kalena necesita el micrófono",
                "Para identificar una canción, Kalena escucha unos segundos con el micrófono. El audio no se guarda ni se graba.",
                icon = Icons.Rounded.MicOff,
                action = if (s.permanentlyDenied) "Abrir ajustes" else "Permitir micrófono",
                onAction = onAskPermission,
            )
            is IdentifyUiState.Failed -> Status(
                errorTitle(s.error),
                errorMessage(s.error),
                icon = if (s.error == RecognitionError.NO_INTERNET) Icons.Rounded.CloudOff else Icons.Rounded.ErrorOutline,
                action = "Volver a intentar",
                onAction = onRetry,
            )
            is IdentifyUiState.Found -> Result(s.song, s.spotify, onRetry)
        }
    }
}

private fun errorTitle(error: RecognitionError): String = when (error) {
    RecognitionError.NO_INTERNET -> "Sin conexión"
    RecognitionError.MICROPHONE_UNAVAILABLE -> "Micrófono no disponible"
    RecognitionError.ENGINE_UNAVAILABLE -> "Identificador no disponible"
    RecognitionError.AUTHENTICATION, RecognitionError.TOKEN_INVALID -> "No se pudo conectar con el servicio"
    RecognitionError.SERVICE -> "El servicio no responde"
    RecognitionError.RECOGNITION -> "No se pudo identificar"
    RecognitionError.NOT_CONFIGURED -> "Identificador no configurado"
    RecognitionError.PERMISSION_DENIED -> "Kalena necesita el micrófono"
}

private fun errorMessage(error: RecognitionError): String = when (error) {
    RecognitionError.NO_INTERNET -> "Para identificar canciones necesitas conexión a Internet."
    RecognitionError.MICROPHONE_UNAVAILABLE -> "Otra app puede estar usando el micrófono. Ciérrala e inténtalo de nuevo."
    RecognitionError.ENGINE_UNAVAILABLE -> "El reconocimiento de canciones no se puede usar en este dispositivo ahora mismo."
    RecognitionError.AUTHENTICATION, RecognitionError.TOKEN_INVALID -> "Hay un problema con el acceso al servicio de reconocimiento. Inténtalo más tarde."
    RecognitionError.SERVICE -> "No se pudo contactar con el servicio de reconocimiento. Inténtalo más tarde."
    RecognitionError.RECOGNITION -> "Ha ocurrido un problema mientras escuchaba. Inténtalo de nuevo."
    RecognitionError.NOT_CONFIGURED -> "El reconocimiento de canciones todavía no está activado en Kalena."
    RecognitionError.PERMISSION_DENIED -> "Permite el acceso al micrófono para identificar canciones."
}

@Composable
private fun Status(
    title: String,
    message: String,
    icon: ImageVector? = null,
    action: String? = null,
    onAction: (() -> Unit)? = null,
    outlined: Boolean = false,
) {
    val colors = Sonora.colors
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = colors.textTertiary, modifier = Modifier.size(32.dp))
            Spacer(Modifier.height(12.dp))
        }
        Text(title, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold), color = colors.textPrimary, textAlign = TextAlign.Center)
        Spacer(Modifier.height(6.dp))
        Text(message, style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary, textAlign = TextAlign.Center)
        if (action != null && onAction != null) {
            Spacer(Modifier.height(20.dp))
            if (outlined) {
                OutlinedButton(
                    onClick = onAction,
                    shape = KalenaShapes.pill,
                    border = BorderStroke(1.dp, colors.textSecondary.copy(alpha = 0.4f)),
                ) { Text(action, color = colors.textPrimary) }
            } else {
                Button(
                    onClick = onAction,
                    shape = KalenaShapes.pill,
                    colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = Color.White),
                ) { Text(action) }
            }
        }
    }
}

/** The identified song: only the data the recogniser gave, plus its Spotify link if reliable. */
@Composable
private fun Result(song: RecognizedSong, spotify: SpotifyLinkState, onRetry: () -> Unit) {
    val colors = Sonora.colors
    val context = LocalContext.current
    val messenger = LocalMessenger.current
    Column(
        Modifier
            .fillMaxWidth()
            .clip(KalenaShapes.container)
            .background(colors.backgroundElevated)
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        ResultArtwork(song.artworkUrl)
        Spacer(Modifier.height(16.dp))
        Text(song.title, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold), color = colors.textPrimary, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(song.artist, style = MaterialTheme.typography.bodyLarge, color = colors.textSecondary, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
        val extra = listOfNotNull(song.album?.takeIf { it.isNotBlank() }, song.releaseDate?.takeIf { it.isNotBlank() })
        if (extra.isNotEmpty()) {
            Spacer(Modifier.height(4.dp))
            Text(extra.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = colors.textTertiary, textAlign = TextAlign.Center)
        }
        when (spotify) {
            SpotifyLinkState.NotConfigured -> Unit
            SpotifyLinkState.Resolving -> {
                Spacer(Modifier.height(18.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(color = colors.accent, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(10.dp))
                    Text("Buscando el enlace de Spotify…", style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
                }
            }
            is SpotifyLinkState.Available -> {
                Spacer(Modifier.height(18.dp))
                Button(
                    onClick = {
                        SongLinkActions.copy(context, spotify.url)
                        messenger.show("Enlace de Spotify copiado")
                    },
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    shape = KalenaShapes.pill,
                    colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = Color.White),
                ) {
                    Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Copiar enlace de Spotify")
                }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = { SongLinkActions.open(context, spotify.url) },
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    shape = KalenaShapes.pill,
                    border = BorderStroke(1.dp, colors.textSecondary.copy(alpha = 0.4f)),
                ) {
                    Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, tint = colors.textPrimary, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Abrir en Spotify", color = colors.textPrimary)
                }
            }
            SpotifyLinkState.NotFound -> {
                Spacer(Modifier.height(14.dp))
                Text("No se ha encontrado un enlace de Spotify fiable para esta canción.", style = MaterialTheme.typography.bodySmall, color = colors.textSecondary, textAlign = TextAlign.Center)
            }
            SpotifyLinkState.Failed -> {
                Spacer(Modifier.height(14.dp))
                Text("No se pudo obtener el enlace de Spotify. Inténtalo más tarde.", style = MaterialTheme.typography.bodySmall, color = colors.textSecondary, textAlign = TextAlign.Center)
            }
        }
        Spacer(Modifier.height(10.dp))
        androidx.compose.material3.TextButton(onClick = onRetry) { Text("Identificar otra", color = colors.accent) }
    }
}

/** Cover given by the recogniser (shown whole, never cropped), or Kalena's usual placeholder. */
@Composable
private fun ResultArtwork(url: String?) {
    val colors = Sonora.colors
    Box(
        Modifier.size(180.dp).clip(KalenaShapes.art).background(colors.divider),
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = colors.textTertiary, modifier = Modifier.size(56.dp))
        if (url != null) {
            coil.compose.AsyncImage(
                model = url,
                contentDescription = "Portada",
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

private fun Context.findActivity(): Activity? {
    var c: Context? = this
    while (c is ContextWrapper) {
        if (c is Activity) return c
        c = c.baseContext
    }
    return null
}
