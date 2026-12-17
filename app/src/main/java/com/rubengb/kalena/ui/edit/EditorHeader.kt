package com.rubengb.kalena.ui.edit

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rubengb.kalena.ui.settings.SettingsBackButton
import com.rubengb.kalena.ui.theme.Sonora

/**
 * The top of the editors (song, album, lyrics): back, what is edited and «Guardar». In Material
 * (3.1.7, Rubén, 11-nov: «todo lo que no esté en Material pasarlo a Material») as its pages' bar:
 * the arrow alone, the title in 750 24/32 with what it is under it, and Material's button.
 */
@Composable
internal fun EditorHeader(
    title: String,
    subtitle: String,
    onBack: () -> Unit,
    saveEnabled: Boolean,
    saving: Boolean,
    onSave: () -> Unit,
    saveTag: String? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    if (Sonora.visual.material) {
        val scheme = MaterialTheme.colorScheme
        Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 16.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            com.rubengb.kalena.ui.material.IconButton48("arrow_back", "Atrás", tint = scheme.onSurface, onClick = onBack)
            Spacer(Modifier.width(4.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    title, style = TextStyle(fontFamily = com.rubengb.kalena.ui.material.materialFamily, fontWeight = FontWeight(750), fontSize = 24.sp, lineHeight = 32.sp),
                    color = scheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.semantics { heading() },
                )
                Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            actions()
            Spacer(Modifier.width(4.dp))
            if (saving) com.rubengb.kalena.ui.components.Spinner(Modifier.padding(horizontal = 24.dp).size(24.dp), strokeWidth = 3.dp, color = scheme.primary)
            else com.rubengb.kalena.ui.material.MaterialButton(
                "Guardar", null, filled = true, onClick = onSave, height = 40.dp, enabled = saveEnabled,
                modifier = if (saveTag != null) Modifier.testTag(saveTag) else Modifier,
            )
        }
        return
    }
    Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 16.dp, top = 8.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        SettingsBackButton(onBack = onBack)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = Sonora.colors.textPrimary)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = Sonora.colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        actions()
        Spacer(Modifier.width(4.dp))
        Button(
            onClick = onSave,
            enabled = saveEnabled,
            colors = ButtonDefaults.buttonColors(containerColor = Sonora.colors.accent),
            shape = RoundedCornerShape(16.dp),
            modifier = if (saveTag != null) Modifier.testTag(saveTag) else Modifier,
        ) {
            if (saving) com.rubengb.kalena.ui.components.Spinner(Modifier.size(18.dp), strokeWidth = 2.dp, color = Sonora.colors.background)
            else Text("Guardar")
        }
    }
}

/** The editors' background: Material's surface, or Galaxy's. */
@Composable
internal fun editorBackground(): Color = if (Sonora.visual.material) MaterialTheme.colorScheme.surface else Sonora.colors.background
