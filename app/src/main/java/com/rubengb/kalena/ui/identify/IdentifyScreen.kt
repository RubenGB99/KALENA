package com.rubengb.kalena.ui.identify

import android.Manifest
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Hearing
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.rubengb.kalena.data.recognition.IdentifyHistory
import com.rubengb.kalena.data.recognition.RecognitionError
import com.rubengb.kalena.data.recognition.RecognizedSong
import com.rubengb.kalena.data.recognition.SpotifyCheck
import com.rubengb.kalena.ui.components.ConfirmDialog
import com.rubengb.kalena.ui.navigation.LocalAppContainer
import com.rubengb.kalena.ui.navigation.LocalMessenger
import com.rubengb.kalena.ui.navigation.LocalNavigator
import com.rubengb.kalena.ui.settings.SettingsTopBar
import com.rubengb.kalena.ui.theme.KalenaMotion
import com.rubengb.kalena.ui.theme.KalenaShapes
import com.rubengb.kalena.ui.theme.Sonora
import com.rubengb.kalena.ui.theme.liquidGlass
import kotlinx.coroutines.launch
import androidx.lifecycle.repeatOnLifecycle

/**
 * "Identificar canción": on the user's request, listens about 10 seconds with the microphone
 * and shows the identified song, with its Spotify link when the provider returned a valid one
 * for that song. Built from Kalena's own pieces (top bar, frosted glass, theme colours,
 * motion). On a wide screen (Tablet) the listening area and the result sit side by side.
 * It never starts listening by itself (not even when Android restores the screen), and
 * leaving it stops the microphone and the request.
 */
@Composable
fun IdentifyScreen(contentPadding: PaddingValues) {
    val container = LocalAppContainer.current
    val navigator = LocalNavigator.current
    val vm: IdentifyViewModel = viewModel {
        IdentifyViewModel(
            container.songRecognition,
            container.auddTokens,
            container.recognitionTrialLog,
            container.identifyHistory,
            syncHistory = { container.appScope.launch { container.identifyHistorySync.sync() } },
        )
    }
    val rawState by vm.state.collectAsStateWithLifecycle()
    val configured by vm.configured.collectAsStateWithLifecycle()
    val trialCount by vm.trialCount.collectAsStateWithLifecycle()
    val history by vm.historyItems.collectAsStateWithLifecycle()
    val tokenSaveFailed by vm.tokenSaveFailed.collectAsStateWithLifecycle()
    val context = LocalContext.current
    // Without a token there is nothing to start: the screen asks for it.
    val state = if (configured == false && (rawState is IdentifyUiState.Idle || rawState is IdentifyUiState.NotConfigured)) {
        IdentifyUiState.NotConfigured
    } else {
        rawState
    }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val activity = context.findActivity()
        val permanentlyDenied = !granted && activity != null &&
            !activity.shouldShowRequestPermissionRationale(Manifest.permission.RECORD_AUDIO)
        vm.onPermissionResult(granted, permanentlyDenied)
    }
    // Leaving the screen stops listening at once (and any preview).
    DisposableEffect(Unit) { onDispose { vm.cancel() } }
    val screenMessenger = LocalMessenger.current
    val preview = remember { PreviewPlayer(context) { screenMessenger.show("No se pudo reproducir la vista previa") } }
    DisposableEffect(Unit) { onDispose { preview.release() } }
    // A preview never keeps sounding when Kalena goes to the background.
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_STOP) preview.stop()
            // Back on screen: bring in what the other devices identified meanwhile.
            if (event == androidx.lifecycle.Lifecycle.Event.ON_START) vm.refreshHistory()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    // While the screen is on view, a song identified on the other device shows up within half a minute.
    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.STARTED) {
            while (true) {
                kotlinx.coroutines.delay(HISTORY_REFRESH_MS)
                vm.refreshHistory()
            }
        }
    }

    /** The user's explicit action: asks for the microphone first if needed, then listens. */
    val startListening: () -> Unit = {
        // The microphone must not hear a preview.
        preview.stop()
        val s = state
        when {
            s is IdentifyUiState.NeedsPermission && s.permanentlyDenied -> context.startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED ->
                permission.launch(Manifest.permission.RECORD_AUDIO)
            else -> vm.start()
        }
    }
    val back: () -> Unit = {
        vm.cancel()
        navigator.back()
    }

    // The content scrolls under the floating bottom bar and mini-player, like every other screen:
    // the bottom space goes inside the scroll, not around it.
    val bottomSpace = contentPadding.calculateBottomPadding() + 12.dp
    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding(),
    ) {
        SettingsTopBar("Identificar canción", onBack = back)
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            val wide = maxWidth >= 700.dp && maxWidth > maxHeight
            val body: @Composable (Modifier) -> Unit = { m ->
                Column(m, horizontalAlignment = Alignment.CenterHorizontally) {
                    Body(state, onStart = startListening, onCancel = vm::cancel, onSaveToken = vm::saveToken, tokenSaveFailed = tokenSaveFailed, preview = preview)
                    if (history.isNotEmpty() && !state.isBusy()) {
                        Spacer(Modifier.height(28.dp))
                        HistorySection(history, preview, onRemove = vm::removeFromHistory, onClear = vm::clearHistory)
                    }
                    if (configured == true && !state.isBusy()) {
                        Spacer(Modifier.height(28.dp))
                        TrialSection(trialCount, export = vm::exportTrialLog, onClear = vm::clearTrialLog, onForgetToken = vm::forgetToken)
                    }
                }
            }
            if (wide) {
                // Tablet: listening area on the left, status / result on the right.
                Row(Modifier.fillMaxSize().padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f).fillMaxHeight().padding(bottom = bottomSpace), contentAlignment = Alignment.Center) {
                        ListeningOrb(state, onTap = startListening)
                    }
                    Box(
                        Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()).padding(top = 12.dp, bottom = bottomSpace),
                        contentAlignment = Alignment.Center,
                    ) {
                        body(Modifier.widthIn(max = 520.dp).fillMaxWidth())
                    }
                }
            } else {
                Column(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 24.dp, end = 24.dp, top = 12.dp, bottom = bottomSpace),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Spacer(Modifier.height(12.dp))
                    ListeningOrb(state, onTap = startListening)
                    Spacer(Modifier.height(28.dp))
                    body(Modifier.fillMaxWidth())
                }
            }
        }
    }
}

private fun IdentifyUiState.isBusy() =
    this is IdentifyUiState.Preparing || this is IdentifyUiState.Listening || this is IdentifyUiState.Identifying

/** The round frosted-glass button (tap to listen); soft rings ripple out only while recording. */
@Composable
private fun ListeningOrb(state: IdentifyUiState, onTap: () -> Unit) {
    val colors = Sonora.colors
    val recording = state is IdentifyUiState.Listening
    val canStart = state is IdentifyUiState.Idle || state is IdentifyUiState.NoMatch ||
        state is IdentifyUiState.Failed || state is IdentifyUiState.Found || state is IdentifyUiState.NeedsPermission
    val reduceMotion = Sonora.visual.reduceMotion
    Box(Modifier.size(200.dp), contentAlignment = Alignment.Center) {
        if (recording && !reduceMotion) {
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
                // No live blur here: the screen is drawn inside the content that is itself the blur
                // source (Haze does not allow one inside the other), so it uses the solid frosted tint.
                .liquidGlass(CircleShape, state = null, elevation = 12.dp)
                .clickable(enabled = canStart, role = Role.Button, onClickLabel = "Identificar canción", onClick = onTap),
            contentAlignment = Alignment.Center,
        ) {
            if (state is IdentifyUiState.Identifying || state is IdentifyUiState.Preparing) {
                CircularProgressIndicator(color = colors.accent, strokeWidth = 3.dp, modifier = Modifier.size(52.dp))
            } else {
                Icon(Icons.Rounded.Hearing, contentDescription = null, tint = colors.accent, modifier = Modifier.size(52.dp))
            }
        }
    }
}

@Composable
private fun Body(
    state: IdentifyUiState,
    onStart: () -> Unit,
    onCancel: () -> Unit,
    onSaveToken: (String) -> Unit,
    tokenSaveFailed: Boolean = false,
    preview: PreviewPlayer? = null,
) {
    AnimatedContent(
        targetState = state,
        contentKey = { it::class },
        transitionSpec = { fadeIn(KalenaMotion.enter()) togetherWith fadeOut(KalenaMotion.exit()) },
        modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
        label = "identifyBody",
    ) { s ->
        when (s) {
            IdentifyUiState.Idle -> Status(
                "Identificar canción",
                "Kalena escuchará unos 10 segundos con el micrófono. El audio no se guarda.",
                action = "Identificar canción",
                onAction = onStart,
            )
            IdentifyUiState.Preparing -> Status("Preparando…", "Un momento", action = "Cancelar", onAction = onCancel, outlined = true)
            is IdentifyUiState.Listening -> Status(
                "Escuchando…",
                "Acerca el dispositivo a la música · ${(s.remainingMs + 999) / 1000} s",
                action = "Cancelar",
                onAction = onCancel,
                outlined = true,
            )
            IdentifyUiState.Identifying -> Status("Identificando…", "Un momento", action = "Cancelar", onAction = onCancel, outlined = true)
            IdentifyUiState.NoMatch -> Status(
                "No se ha encontrado la canción.",
                "Prueba con la música más cerca o con menos ruido de fondo.",
                icon = Icons.Rounded.SearchOff,
                action = "Volver a intentar",
                onAction = onStart,
            )
            IdentifyUiState.NotConfigured -> TokenSetup(onSaveToken, tokenSaveFailed)
            is IdentifyUiState.NeedsPermission -> Status(
                "Kalena necesita el micrófono",
                "Para identificar una canción, Kalena escucha unos segundos con el micrófono. El audio no se guarda ni se graba.",
                icon = Icons.Rounded.MicOff,
                action = if (s.permanentlyDenied) "Abrir ajustes" else "Permitir micrófono",
                onAction = onStart,
            )
            is IdentifyUiState.Failed -> Status(
                errorTitle(s.error),
                errorMessage(s.error),
                icon = if (s.error == RecognitionError.NO_INTERNET) Icons.Rounded.CloudOff else Icons.Rounded.ErrorOutline,
                // With no requests left nothing more is sent: no retry button.
                action = if (s.error == RecognitionError.QUOTA_EXHAUSTED) null else "Volver a intentar",
                onAction = onStart,
            )
            is IdentifyUiState.Found -> Result(s.song, s.spotify, onStart, preview)
        }
    }
}

private fun errorTitle(error: RecognitionError): String = when (error) {
    RecognitionError.NO_INTERNET -> "Sin conexión"
    RecognitionError.TIMEOUT -> "El servicio tarda demasiado"
    RecognitionError.MICROPHONE_UNAVAILABLE -> "Micrófono no disponible"
    RecognitionError.AUTHENTICATION -> "Token de AudD no válido"
    RecognitionError.QUOTA_EXHAUSTED -> "Identificaciones agotadas"
    RecognitionError.RATE_LIMITED -> "Demasiadas identificaciones seguidas"
    RecognitionError.AUDIO_REJECTED -> "No se pudo usar la grabación"
    RecognitionError.INVALID_RESPONSE, RecognitionError.SERVICE -> "No se pudo identificar"
    RecognitionError.NOT_CONFIGURED -> "Identificador no configurado"
    RecognitionError.PERMISSION_DENIED -> "Kalena necesita el micrófono"
}

private fun errorMessage(error: RecognitionError): String = when (error) {
    RecognitionError.NO_INTERNET -> "Para identificar canciones necesitas conexión a Internet."
    RecognitionError.TIMEOUT -> "No ha llegado la respuesta a tiempo. Inténtalo de nuevo."
    RecognitionError.MICROPHONE_UNAVAILABLE -> "Otra app puede estar usando el micrófono. Ciérrala e inténtalo de nuevo."
    RecognitionError.AUTHENTICATION -> "AudD no acepta el token guardado. Revísalo en «Cambiar token»."
    RecognitionError.QUOTA_EXHAUSTED -> "Se han gastado las identificaciones disponibles en AudD. No se enviarán más hasta que cambies el token."
    RecognitionError.RATE_LIMITED -> "Espera un momento antes de volver a intentarlo."
    RecognitionError.AUDIO_REJECTED -> "El servicio no ha podido analizar el audio. Inténtalo de nuevo con la música más cerca."
    RecognitionError.INVALID_RESPONSE, RecognitionError.SERVICE -> "Ha habido un problema con el servicio de reconocimiento. Inténtalo de nuevo más tarde."
    RecognitionError.NOT_CONFIGURED -> "Falta el token de AudD."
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

/** Test phase: the AudD token is typed here once and kept encrypted on this device only. */
@Composable
private fun TokenSetup(onSave: (String) -> Unit, saveFailed: Boolean) {
    val colors = Sonora.colors
    var token by remember { mutableStateOf("") }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(Icons.Rounded.Key, contentDescription = null, tint = colors.textTertiary, modifier = Modifier.size(32.dp))
        Spacer(Modifier.height(12.dp))
        Text("Identificador no configurado", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold), color = colors.textPrimary, textAlign = TextAlign.Center)
        Spacer(Modifier.height(6.dp))
        Text(
            "Fase de prueba: escribe el token de tu cuenta de AudD (dashboard.audd.io). Se guarda cifrado solo en este dispositivo.",
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textSecondary,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(16.dp))
        OutlinedTextField(
            value = token,
            onValueChange = { token = it.trim() },
            singleLine = true,
            label = { Text("Token de AudD") },
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
            modifier = Modifier.fillMaxWidth(),
        )
        if (saveFailed) {
            Spacer(Modifier.height(8.dp))
            Text("No se pudo guardar el token. Inténtalo de nuevo.", style = MaterialTheme.typography.bodySmall, color = colors.danger, textAlign = TextAlign.Center)
        }
        Spacer(Modifier.height(16.dp))
        Button(
            onClick = { onSave(token); token = "" },
            enabled = token.isNotBlank(),
            shape = KalenaShapes.pill,
            colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = Color.White),
        ) { Text("Guardar") }
    }
}

/** The identified song: only the data the provider gave, plus its Spotify link if it checks out. */
@Composable
private fun Result(song: RecognizedSong, spotify: SpotifyCheck, onRetry: () -> Unit, preview: PreviewPlayer?) {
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
        // Test phase: the ISRC helps to check the exact version.
        song.isrc?.let {
            Text("ISRC $it", style = MaterialTheme.typography.bodySmall, color = colors.textTertiary, textAlign = TextAlign.Center)
        }
        val previewUrl = song.previewUrl
        if (previewUrl != null && preview != null) {
            Spacer(Modifier.height(14.dp))
            val playing = preview.playingUrl == previewUrl
            OutlinedButton(
                onClick = { preview.toggle(previewUrl) },
                shape = KalenaShapes.pill,
                border = BorderStroke(1.dp, colors.textSecondary.copy(alpha = 0.4f)),
            ) {
                PreviewIcon(playing, playing && preview.loading)
                Spacer(Modifier.width(8.dp))
                Text(if (playing) "Detener vista previa" else "Escuchar vista previa", color = colors.textPrimary)
            }
        }
        val url = spotify.offeredUrl
        if (url != null) {
            Spacer(Modifier.height(18.dp))
            Button(
                onClick = {
                    SongLinkActions.copy(context, url)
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
                onClick = { SongLinkActions.open(context, url) },
                modifier = Modifier.fillMaxWidth().height(52.dp),
                shape = KalenaShapes.pill,
                border = BorderStroke(1.dp, colors.textSecondary.copy(alpha = 0.4f)),
            ) {
                Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, tint = colors.textPrimary, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Abrir en Spotify", color = colors.textPrimary)
            }
        } else {
            val note = when (spotify) {
                is SpotifyCheck.Mismatch, SpotifyCheck.InvalidUrl -> "El enlace de Spotify recibido no corresponde a esta canción, así que no se muestra."
                else -> "No disponible en Spotify."
            }
            Spacer(Modifier.height(14.dp))
            Text(note, style = MaterialTheme.typography.bodySmall, color = colors.textSecondary, textAlign = TextAlign.Center)
        }
        Spacer(Modifier.height(10.dp))
        TextButton(onClick = onRetry) { Text("Identificar otra", color = colors.accent) }
    }
}

/** Play / stop for a preview; a small spinner while it loads. */
@Composable
private fun PreviewIcon(playing: Boolean, loading: Boolean) {
    val colors = Sonora.colors
    when {
        loading -> CircularProgressIndicator(color = colors.accent, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
        playing -> Icon(Icons.Rounded.Stop, contentDescription = "Detener vista previa", tint = colors.accent)
        else -> Icon(Icons.Rounded.PlayArrow, contentDescription = "Escuchar vista previa", tint = colors.accent)
    }
}

/** Cover given by the provider (shown whole, never cropped), or Kalena's usual placeholder. */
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

/** Songs already identified: seen again without sending anything to the service. */
@Composable
private fun HistorySection(items: List<IdentifyHistory.Item>, preview: PreviewPlayer, onRemove: (IdentifyHistory.Item) -> Unit, onClear: () -> Unit) {
    val colors = Sonora.colors
    var confirmClear by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Canciones identificadas",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = colors.textPrimary,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = { confirmClear = true }) { Text("Borrar", color = colors.textSecondary) }
        }
        Spacer(Modifier.height(4.dp))
        Column(
            Modifier
                .fillMaxWidth()
                .clip(KalenaShapes.container)
                .background(colors.backgroundElevated)
                .padding(vertical = 4.dp),
        ) {
            items.forEach { item -> HistoryRow(item, preview, onRemove) }
        }
    }
    if (confirmClear) {
        ConfirmDialog(
            title = "Borrar historial",
            message = "Se borrarán todas las canciones identificadas de este dispositivo.",
            confirmLabel = "Borrar",
            onConfirm = onClear,
            onDismiss = { confirmClear = false },
        )
    }
}

@Composable
private fun HistoryRow(item: IdentifyHistory.Item, preview: PreviewPlayer, onRemove: (IdentifyHistory.Item) -> Unit) {
    val colors = Sonora.colors
    val context = LocalContext.current
    val messenger = LocalMessenger.current
    var menu by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(48.dp).clip(KalenaShapes.art).background(colors.divider), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = colors.textTertiary, modifier = Modifier.size(22.dp))
            if (item.artworkUrl != null) {
                coil.compose.AsyncImage(model = item.artworkUrl, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(item.title, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold), color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                listOfNotNull(item.artist, item.album?.takeIf { it.isNotBlank() }).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        val previewUrl = item.previewUrl
        if (previewUrl != null) {
            val playing = preview.playingUrl == previewUrl
            IconButton(onClick = { preview.toggle(previewUrl) }) {
                PreviewIcon(playing, playing && preview.loading)
            }
        }
        val url = item.spotifyUrl
        if (url != null) {
            IconButton(onClick = { SongLinkActions.open(context, url) }) {
                Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = "Abrir en Spotify", tint = colors.accent)
            }
        }
        Box {
            IconButton(onClick = { menu = true }) {
                Icon(Icons.Rounded.MoreVert, contentDescription = "Más opciones", tint = colors.textSecondary)
            }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                if (url != null) {
                    DropdownMenuItem(
                        text = { Text("Copiar enlace de Spotify") },
                        leadingIcon = { Icon(Icons.Rounded.ContentCopy, contentDescription = null) },
                        onClick = {
                            menu = false
                            SongLinkActions.copy(context, url)
                            messenger.show("Enlace de Spotify copiado")
                        },
                    )
                }
                DropdownMenuItem(
                    text = { Text("Quitar del historial") },
                    leadingIcon = { Icon(Icons.Rounded.Delete, contentDescription = null) },
                    onClick = {
                        menu = false
                        onRemove(item)
                    },
                )
            }
        }
    }
}

/** Test phase: the record of attempts (to copy and analyse) and the token. */
@Composable
private fun TrialSection(count: Int, export: suspend () -> String?, onClear: () -> Unit, onForgetToken: () -> Unit) {
    val colors = Sonora.colors
    val context = LocalContext.current
    val messenger = LocalMessenger.current
    val scope = rememberCoroutineScope()
    var confirmClear by remember { mutableStateOf(false) }
    var confirmToken by remember { mutableStateOf(false) }
    Column(
        Modifier
            .fillMaxWidth()
            .clip(KalenaShapes.container)
            .background(colors.backgroundElevated)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("Fase de prueba · AudD", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = colors.textPrimary)
        Text(
            if (count == 1) "1 identificación registrada" else "$count identificaciones registradas",
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary,
        )
        Row(horizontalArrangement = Arrangement.Center, modifier = Modifier.fillMaxWidth()) {
            TextButton(
                enabled = count > 0,
                onClick = {
                    scope.launch {
                        val text = export()
                        if (text == null) {
                            messenger.show("No se pudo leer el registro")
                        } else {
                            context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("Registro de identificaciones", text))
                            messenger.show("Registro copiado")
                        }
                    }
                },
            ) { Text("Copiar registro", color = colors.accent) }
            TextButton(enabled = count > 0, onClick = { confirmClear = true }) { Text("Borrar registro", color = colors.textSecondary) }
        }
        TextButton(onClick = { confirmToken = true }) { Text("Cambiar token", color = colors.textSecondary) }
    }
    if (confirmClear) {
        ConfirmDialog(
            title = "Borrar registro",
            message = "Se borrarán los datos de todas las identificaciones de prueba.",
            confirmLabel = "Borrar",
            onConfirm = onClear,
            onDismiss = { confirmClear = false },
        )
    }
    if (confirmToken) {
        ConfirmDialog(
            title = "Cambiar token",
            message = "Se borrará el token guardado y podrás escribir otro.",
            confirmLabel = "Borrar token",
            onConfirm = onForgetToken,
            onDismiss = { confirmToken = false },
        )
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

/** How often the history is brought up to date with the other devices while the screen is shown. */
private const val HISTORY_REFRESH_MS = 30_000L
