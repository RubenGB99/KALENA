package com.rubengb.kalena.ui.edit

import com.rubengb.kalena.ui.material.popIn
import com.rubengb.kalena.ui.material.squeeze
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.clickable
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import com.rubengb.kalena.domain.model.ArtworkRef
import com.rubengb.kalena.ui.components.ArtSize
import com.rubengb.kalena.ui.components.Artwork
import com.rubengb.kalena.ui.components.TextButton
import com.rubengb.kalena.ui.theme.KalenaShapes
import com.rubengb.kalena.ui.theme.Sonora

/**
 * The cover in the editors (2.35.0): the one it has, or the one just picked from the phone's
 * photos, and «Cambiar portada». Nothing is sent until «Guardar».
 */
@Composable
internal fun CoverPicker(
    current: ArtworkRef?,
    picked: Uri?,
    onPick: (Uri) -> Unit,
    /** Under the button: what this cover is (e.g. «La del álbum») and other actions. */
    footer: @Composable () -> Unit = {},
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    // An animated picture goes as it is (21-oct, point 1): a very big one is asked about first.
    var big by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<Pair<Uri, com.rubengb.kalena.data.edit.CoverInfo>?>(null) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val info = runCatching {
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { com.rubengb.kalena.data.edit.CoverImages.info(context, uri) }
            }.getOrNull()
            if (info?.big == true) big = uri to info else onPick(uri)
        }
    }
    big?.let { (uri, info) ->
        val material = com.rubengb.kalena.ui.theme.Sonora.visual.material
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { big = null },
            icon = if (material) { { com.rubengb.kalena.ui.material.MaterialDialogIcon("warning") } } else null,
            title = { com.rubengb.kalena.ui.theme.FrostedBackdrop(); Text("La imagen es muy grande") },
            text = {
                // Material 3 Expressive (Rubén, 17-dic): the picture itself, so it is seen before it goes up.
                if (material) androidx.compose.foundation.layout.Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    coil3.compose.AsyncImage(
                        model = uri, contentDescription = "La imagen elegida", contentScale = ContentScale.Crop,
                        modifier = Modifier.popIn(turn = false).size(148.dp).clip(RoundedCornerShape(24.dp)),
                    )
                    Text("Pesa ${info.megabytes} MB y se sube tal cual para que siga animada. ¿Subirla igualmente?", modifier = Modifier.padding(top = 14.dp))
                } else Text("Pesa ${info.megabytes} MB y se sube tal cual para que siga animada. ¿Subirla igualmente?")
            },
            confirmButton = {
                if (material) com.rubengb.kalena.ui.material.MaterialDialogButton("Subir", { big = null; onPick(uri) })
                else TextButton(onClick = { big = null; onPick(uri) }) { Text("Subir") }
            },
            dismissButton = { TextButton(onClick = { big = null }) { Text("Elegir otra") } },
        )
    }
    if (com.rubengb.kalena.ui.theme.Sonora.visual.material) {
        // Material 3 Expressive (17-dic): the cover big in the middle with a round button on its corner
        // to change it, and what it is under it.
        val scheme = androidx.compose.material3.MaterialTheme.colorScheme
        Column(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            androidx.compose.foundation.layout.Box {
                // Pressed (the cover or its button), the cover squeezes and rounds up; a new one fades in.
                val coverSource = androidx.compose.runtime.remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
                val buttonSource = androidx.compose.runtime.remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
                val press = maxOf(com.rubengb.kalena.ui.material.pressAmount(coverSource), com.rubengb.kalena.ui.material.pressAmount(buttonSource))
                val shape = RoundedCornerShape(32.dp + 16.dp * press)
                val modifier = Modifier.size(208.dp).squeeze(press, 0.95f).clip(shape)
                    .clickable(interactionSource = coverSource, indication = androidx.compose.material3.ripple(), role = androidx.compose.ui.semantics.Role.Button, onClickLabel = "Cambiar portada") { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
                androidx.compose.animation.Crossfade(picked, animationSpec = com.rubengb.kalena.ui.theme.Expressive.slowEffects(), label = "newCover") { now ->
                    if (now != null) coil3.compose.AsyncImage(model = now, contentDescription = "Portada nueva", contentScale = ContentScale.Crop, modifier = modifier)
                    else Artwork(current, contentDescription = "Portada", modifier = modifier, size = ArtSize.LARGE, shape = shape)
                }
                androidx.compose.material3.Surface(
                    shape = androidx.compose.foundation.shape.CircleShape, color = scheme.primary, shadowElevation = 4.dp,
                    modifier = Modifier.align(Alignment.BottomEnd).offset(x = 8.dp, y = 8.dp).size(56.dp).squeeze(com.rubengb.kalena.ui.material.pressAmount(buttonSource), 0.88f)
                        .clickable(interactionSource = buttonSource, indication = androidx.compose.material3.ripple(), role = androidx.compose.ui.semantics.Role.Button, onClickLabel = if (picked != null) "Elegir otra" else "Cambiar portada") { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                ) {
                    androidx.compose.foundation.layout.Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Image, contentDescription = null, tint = scheme.onPrimary)
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Column(horizontalAlignment = Alignment.CenterHorizontally) { footer() }
        }
        return
    }
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        if (picked != null) {
            coil3.compose.AsyncImage(
                model = picked,
                contentDescription = "Portada nueva",
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(112.dp).clip(KalenaShapes.art),
            )
        } else {
            Artwork(current, contentDescription = "Portada", modifier = Modifier.size(112.dp), size = ArtSize.MEDIUM, shape = KalenaShapes.art)
        }
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text("Portada", style = MaterialTheme.typography.titleSmall, color = Sonora.colors.textPrimary)
            TextButton(
                onClick = { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                shape = RoundedCornerShape(12.dp),
            ) {
                Icon(Icons.Rounded.Image, contentDescription = null, tint = Sonora.colors.accent)
                Spacer(Modifier.width(8.dp))
                Text(if (picked != null) "Elegir otra" else "Cambiar portada", color = Sonora.colors.accent)
            }
            footer()
        }
    }
}
