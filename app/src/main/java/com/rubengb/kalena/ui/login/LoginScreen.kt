package com.rubengb.kalena.ui.login

import kotlinx.coroutines.flow.first
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import com.rubengb.kalena.ui.components.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import com.rubengb.kalena.ui.components.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import com.rubengb.kalena.ui.components.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.unit.sp
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.rubengb.kalena.data.session.StoredSession
import com.rubengb.kalena.ui.navigation.LocalAppContainer
import com.rubengb.kalena.ui.navigation.LocalMessenger
import com.rubengb.kalena.ui.theme.Sonora
import com.rubengb.kalena.ui.theme.glass

@Composable
fun LoginScreen(expired: StoredSession?) {
    val container = LocalAppContainer.current
    val messenger = LocalMessenger.current
    val vm: LoginViewModel = viewModel(key = "login_${expired?.userId}") { LoginViewModel(container.sessionManager, expired) }
    val state by vm.state.collectAsStateWithLifecycle()
    var showPassword by remember { mutableStateOf(false) }
    val colors = Sonora.colors

    Box(Modifier.fillMaxSize().background(colors.background)) {
        com.rubengb.kalena.ui.components.AuroraBackground(Modifier.fillMaxSize())
        // The brand stays out of the scrolling part, so it is never cut by it (Jorge's note of
        // 12-oct, evening): with little room (short screen, landscape, keyboard open) the logo
        // gets smaller instead, always whole and away from the status bar.
        androidx.compose.foundation.layout.BoxWithConstraints(
            Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .imePadding()
                .padding(horizontal = 24.dp),
        ) {
            val logoSize = (maxHeight * LOGO_SHARE).coerceIn(LOGO_MIN, LOGO_MAX)
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                val intro = rememberLoginIntro()
                Spacer(Modifier.height(BRAND_MARGIN))
                LoginBrand(intro, logoSize)
                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .padding(top = 12.dp, bottom = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        "Tu música de Jellyfin, a tu manera",
                        style = MaterialTheme.typography.bodyLarge,
                        color = colors.textSecondary,
                        fontWeight = Sonora.lightWeight,
                        modifier = Modifier.introStep(intro, 0.45f),
                    )
                    Spacer(Modifier.height(28.dp))
                    Column(
                        modifier = Modifier
                            .introStep(intro, 0.6f)
                            .widthIn(max = 460.dp)
                            .fillMaxWidth()
                            .glass(RoundedCornerShape(28.dp), strength = 1.6f)
                            .padding(22.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        if (state.expiredSession != null) {
                            val s = state.expiredSession!!
                            Text("Sesión caducada", style = MaterialTheme.typography.titleLarge, color = colors.textPrimary)
                            Text(
                                "Introduce la contraseña de ${s.userName} en ${s.serverName ?: "tu servidor"} para continuar.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.textSecondary,
                                fontWeight = Sonora.lightWeight,
                            )
                        } else {
                            Text("Conecta tu servidor", style = MaterialTheme.typography.titleLarge, color = colors.textPrimary)
                            Field(
                                value = state.lanUrl,
                                onChange = vm::onLan,
                                label = "Dirección en casa (Wi-Fi / LAN)",
                                placeholder = "http://192.168.1.100:8096",
                                icon = Icons.Rounded.Home,
                                keyboardType = KeyboardType.Uri,
                                tag = "login_lan",
                            )
                            Field(
                                value = state.wanUrl,
                                onChange = vm::onWan,
                                label = "Dirección exterior (datos / WAN) · opcional",
                                placeholder = "https://midominio.example/jellyfin",
                                icon = Icons.Rounded.Cloud,
                                keyboardType = KeyboardType.Uri,
                                tag = "login_wan",
                            )
                            Field(
                                value = state.username,
                                onChange = vm::onUser,
                                label = "Usuario de Jellyfin",
                                placeholder = "",
                                icon = Icons.Rounded.Person,
                                keyboardType = KeyboardType.Text,
                                tag = "login_user",
                            )
                        }
                        OutlinedTextField(
                            value = state.password,
                            onValueChange = vm::onPassword,
                            label = { Text("Contraseña") },
                            leadingIcon = { Icon(Icons.Rounded.Lock, contentDescription = null) },
                            trailingIcon = {
                                IconButton(onClick = { showPassword = !showPassword }) {
                                    Icon(
                                        if (showPassword) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                        contentDescription = if (showPassword) "Ocultar contraseña" else "Mostrar contraseña",
                                    )
                                }
                            },
                            singleLine = true,
                            visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done, autoCorrectEnabled = false),
                            keyboardActions = KeyboardActions(onDone = { vm.submit(messenger::show) }),
                            colors = fieldColors(),
                            modifier = Modifier.fillMaxWidth().testTag("login_password"),
                        )
                        state.error?.let {
                            Text(it, color = colors.danger, style = MaterialTheme.typography.bodyMedium)
                        }
                        Button(
                            onClick = { vm.submit(messenger::show) },
                            enabled = state.canSubmit,
                            colors = ButtonDefaults.buttonColors(containerColor = colors.accent),
                            modifier = Modifier.fillMaxWidth().height(52.dp).testTag("login_submit"),
                            shape = RoundedCornerShape(16.dp),
                        ) {
                            if (state.loading) {
                                CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(22.dp))
                            } else {
                                Text(if (state.expiredSession != null) "Continuar" else "Conectar", style = MaterialTheme.typography.titleMedium)
                            }
                        }
                        if (state.expiredSession != null) {
                            TextButton(onClick = vm::useAnotherAccount, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                                Text("Usar otra cuenta u otro servidor")
                            }
                        } else {
                            Text(
                                "La contraseña solo se usa para obtener un token de acceso, que se guarda cifrado en el dispositivo. " +
                                    "La app elegirá automáticamente la dirección de casa o la exterior según tu conexión.",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textTertiary,
                                fontWeight = Sonora.lightFor("La contraseña solo se usa para obtener un token de acceso, que se guarda cifrado en el dispositivo. " + "La app elegirá automáticamente la dirección de casa o la exterior según tu conexión."),
                            )
                        }
                    }
                    // Lifts the centred block a little, so the brand sits slightly above the middle.
                    Spacer(Modifier.height(40.dp))
                }
            }
        }
    }
}

// The login logo: a share of the room left (status bar and keyboard already out), within limits.
private const val LOGO_SHARE = 0.14f
private val LOGO_MIN = 36.dp
private val LOGO_MAX = 112.dp
/** Room between the status bar (or the top edge) and the logo. */
private val BRAND_MARGIN = 16.dp

/**
 * Entrance of the first screen: 0 → 1 once, when Kalena opens on it. The logo appears first
 * (fading in, growing slightly and settling upwards), then the name, the tagline and the form.
 * With «Reducir movimiento» everything simply fades in quickly.
 */
@Composable
private fun rememberLoginIntro(): androidx.compose.animation.core.Animatable<Float, androidx.compose.animation.core.AnimationVector1D> {
    val reduceMotion = Sonora.visual.reduceMotion
    val intro = remember { androidx.compose.animation.core.Animatable(0f) }
    androidx.compose.runtime.LaunchedEffect(Unit) {
        // Starts once Kalena's opening animation has finished.
        androidx.compose.runtime.snapshotFlow { com.rubengb.kalena.ui.components.StartIntroState.done }.first { it }
        intro.animateTo(
            1f,
            androidx.compose.animation.core.tween(
                if (reduceMotion) 220 else 1100,
                easing = androidx.compose.animation.core.LinearEasing,
            ),
        )
    }
    return intro
}

/** Part of the entrance that starts at [start] (0–1 of the whole) and lasts 40 % of it. */
private fun stepOf(progress: Float, start: Float): Float =
    com.rubengb.kalena.ui.theme.KalenaMotion.Decelerate.transform(((progress - start) / 0.4f).coerceIn(0f, 1f))

private fun Modifier.introStep(
    intro: androidx.compose.animation.core.Animatable<Float, androidx.compose.animation.core.AnimationVector1D>,
    start: Float,
    rise: androidx.compose.ui.unit.Dp = 14.dp,
): Modifier = this.graphicsLayer {
    val t = stepOf(intro.value, start)
    alpha = t
    translationY = rise.toPx() * (1f - t)
}

/** Official logo (theme colour) over the name «Kalena», larger than in the rest of the app (at most [LOGO_MAX]). */
@Composable
private fun LoginBrand(
    intro: androidx.compose.animation.core.Animatable<Float, androidx.compose.animation.core.AnimationVector1D>,
    logoSize: androidx.compose.ui.unit.Dp,
) {
    // The name and the gap shrink with the logo, so the brand keeps its proportions.
    val ratio = logoSize / LOGO_MAX
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.clearAndSetSemantics { contentDescription = "Kalena"; heading() },
    ) {
        com.rubengb.kalena.ui.components.ThemedKalenaLogo(
            size = logoSize,
            modifier = Modifier.graphicsLayer {
                val t = stepOf(intro.value, 0f)
                alpha = t
                val scale = 0.86f + 0.14f * t
                scaleX = scale
                scaleY = scale
                translationY = 22.dp.toPx() * (1f - t)
            },
        )
        Spacer(Modifier.height(18.dp * ratio))
        com.rubengb.kalena.ui.components.KalenaName(
            height = 34.dp * ratio,
            modifier = Modifier.introStep(intro, 0.22f, rise = 18.dp),
        )
    }
}

@Composable
private fun Field(
    value: String,
    onChange: (String) -> Unit,
    label: String,
    placeholder: String,
    icon: ImageVector,
    keyboardType: KeyboardType,
    tag: String,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        placeholder = { if (placeholder.isNotEmpty()) Text(placeholder) },
        leadingIcon = { Icon(icon, contentDescription = null) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType, imeAction = ImeAction.Next, autoCorrectEnabled = false),
        colors = fieldColors(),
        modifier = Modifier.fillMaxWidth().testTag(tag),
    )
}

@Composable
private fun fieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = Sonora.colors.accent,
    unfocusedBorderColor = Sonora.colors.divider,
    focusedLabelColor = Sonora.colors.accent,
    cursorColor = Sonora.colors.accent,
)
