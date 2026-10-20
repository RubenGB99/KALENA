package com.rubengb.kalena.ui.edit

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
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> if (uri != null) onPick(uri) }
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        if (picked != null) {
            coil.compose.AsyncImage(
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
