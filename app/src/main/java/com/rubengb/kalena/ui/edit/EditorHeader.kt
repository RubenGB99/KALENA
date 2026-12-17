package com.rubengb.kalena.ui.edit

import com.rubengb.kalena.ui.material.squeeze
import androidx.compose.material.icons.rounded.Check
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import com.rubengb.kalena.ui.components.Button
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
        // Material 3 Expressive (Rubén, 17-dic, as «Editar letra»): the arrow, a big title and what is
        // edited under it; «Guardar» is the big button at the bottom ([MaterialSaveButton]).
        val scheme = MaterialTheme.colorScheme
        Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.padding(top = 8.dp).size(48.dp).clip(CircleShape).clickable(role = Role.Button, onClickLabel = "Atrás", onClick = onBack), contentAlignment = Alignment.Center) {
                    com.rubengb.kalena.ui.material.MSym("arrow_back", tint = scheme.onSurface)
                }
                Spacer(Modifier.weight(1f))
                actions()
            }
            Text(
                title, style = TextStyle(fontFamily = com.rubengb.kalena.ui.material.materialFamily, fontWeight = FontWeight(750), fontSize = 34.sp, lineHeight = 40.sp),
                color = scheme.onSurface, modifier = Modifier.padding(start = 8.dp, top = 12.dp).semantics { heading() },
            )
            Text(subtitle, style = MaterialTheme.typography.titleMedium, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 8.dp, top = 2.dp))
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

/**
 * «Guardar» in Material's editors (17-dic): a big button at the bottom, there only when something
 * changed (no switched-off button at the top that may or may not work).
 */
@Composable
internal fun androidx.compose.foundation.layout.BoxScope.MaterialSaveButton(visible: Boolean, enabled: Boolean, saving: Boolean, onClick: () -> Unit, tag: String? = null) {
    if (!Sonora.visual.material) return
    val scheme = MaterialTheme.colorScheme
    androidx.compose.animation.AnimatedVisibility(
        visible,
        modifier = Modifier.align(Alignment.BottomEnd).navigationBarsPadding().imePadding().padding(16.dp),
        enter = androidx.compose.animation.scaleIn(com.rubengb.kalena.ui.theme.Expressive.fastSpatial()) + androidx.compose.animation.fadeIn(com.rubengb.kalena.ui.theme.Expressive.fastEffects()),
        exit = androidx.compose.animation.scaleOut(com.rubengb.kalena.ui.theme.Expressive.fastEffects()) + androidx.compose.animation.fadeOut(com.rubengb.kalena.ui.theme.Expressive.fastEffects()),
    ) {
        // Pressed: squeezed and its corners round up (Material 3 Expressive).
        val source = androidx.compose.runtime.remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
        val press = com.rubengb.kalena.ui.material.pressAmount(source)
        androidx.compose.material3.Surface(
            shape = RoundedCornerShape(20.dp + 12.dp * press),
            color = if (enabled) scheme.primary else scheme.surfaceContainerHighest,
            shadowElevation = 6.dp,
            modifier = Modifier.height(64.dp).squeeze(press, 0.94f).clickable(interactionSource = source, indication = androidx.compose.material3.ripple(), enabled = enabled && !saving, role = Role.Button, onClick = onClick).then(if (tag != null) Modifier.testTag(tag) else Modifier),
        ) {
            Row(Modifier.padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically) {
                val fg = if (enabled) scheme.onPrimary else scheme.onSurfaceVariant
                if (saving) com.rubengb.kalena.ui.components.Spinner(Modifier.size(24.dp), color = fg)
                else androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Rounded.Check, contentDescription = null, tint = fg, modifier = Modifier.size(24.dp))
                Spacer(Modifier.width(12.dp))
                Text("Guardar", style = MaterialTheme.typography.titleMedium, color = fg)
            }
        }
    }
}
