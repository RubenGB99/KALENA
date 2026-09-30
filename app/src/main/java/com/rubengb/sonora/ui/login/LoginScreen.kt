package com.rubengb.sonora.ui.login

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
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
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
import com.rubengb.sonora.data.session.StoredSession
import com.rubengb.sonora.ui.navigation.LocalAppContainer
import com.rubengb.sonora.ui.navigation.LocalMessenger
import com.rubengb.sonora.ui.theme.Sonora
import com.rubengb.sonora.ui.theme.glass

@Composable
fun LoginScreen(expired: StoredSession?) {
    val container = LocalAppContainer.current
    val messenger = LocalMessenger.current
    val vm: LoginViewModel = viewModel(key = "login_${expired?.userId}") { LoginViewModel(container.sessionManager, expired) }
    val state by vm.state.collectAsStateWithLifecycle()
    var showPassword by remember { mutableStateOf(false) }
    val colors = Sonora.colors

    Box(Modifier.fillMaxSize().background(colors.background)) {
        // Soft coloured orbs behind the glass panel.
        Box(
            Modifier
                .size(320.dp)
                .offset((-80).dp, (-60).dp)
                .blur(90.dp)
                .background(Brush.radialGradient(listOf(colors.accent.copy(alpha = 0.55f), Color.Transparent)), CircleShape)
        )
        Box(
            Modifier
                .size(360.dp)
                .align(Alignment.BottomEnd)
                .offset(100.dp, 60.dp)
                .blur(100.dp)
                .background(Brush.radialGradient(listOf(colors.accentSecondary.copy(alpha = 0.45f), Color.Transparent)), CircleShape)
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text("Sonora", style = MaterialTheme.typography.displaySmall, color = colors.textPrimary)
            Text(
                "Tu música de Jellyfin, a tu manera",
                style = MaterialTheme.typography.bodyLarge,
                color = colors.textSecondary,
            )
            Spacer(Modifier.height(28.dp))
            Column(
                modifier = Modifier
                    .widthIn(max = 460.dp)
                    .fillMaxWidth()
                    .glass(RoundedCornerShape(28.dp), strength = 1.3f)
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
                    )
                }
            }
        }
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
