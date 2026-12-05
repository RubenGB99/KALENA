package com.rubengb.kalena.ui.settings

import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rubengb.kalena.data.settings.ScreenMode
import com.rubengb.kalena.ui.navigation.LocalAppContainer
import com.rubengb.kalena.ui.navigation.LocalNavigator
import com.rubengb.kalena.ui.theme.Sonora

/**
 * The search of «Ajustes» (3.6.20, Jorge, 5-dic), the same in both styles: while something is
 * written, the results take the place of the sections (the option's name and «Sección › Grupo»
 * under it); a touch opens its section at the option ([com.rubengb.kalena.ui.navigation.Navigator.openSetting]).
 * The system's «back» empties the search first.
 */
@Composable
fun rememberSettingsSearchContext(): SettingsSearchContext {
    val container = LocalAppContainer.current
    val s by container.settings.settings.collectAsStateWithLifecycle()
    val profile by container.users.profile.collectAsStateWithLifecycle()
    val tablet = LocalConfiguration.current.smallestScreenWidthDp >= 600
    val visual = Sonora.visual
    return SettingsSearchContext(
        settings = s,
        material = visual.material,
        galaxy = visual.galaxy,
        admin = profile?.isAdministrator == true,
        car = s.effectiveScreenMode(tablet) == ScreenMode.CAR,
        sdk = Build.VERSION.SDK_INT,
    )
}

/** While something is written, the system's «back» empties the search instead of leaving «Ajustes». */
@Composable
fun SettingsSearchBack(query: String, onClear: () -> Unit) {
    BackHandler(enabled = query.isNotEmpty(), onBack = onClear)
}

/** The results for [query], or null when there is nothing to search (the sections are shown). */
@Composable
fun settingsSearchResults(query: String): List<SettingsEntry>? {
    val context = rememberSettingsSearchContext()
    return if (query.isBlank()) null else remember(query, context) { SettingsIndex.search(query, context) }
}

/** What is said when nothing matches. */
fun noSettingsFound(query: String) = "No hay ningún ajuste con «${query.trim()}»."

/** Galaxy: the results in a frosted group, each with its section's icon, as the list of sections. */
@Composable
fun GalaxySettingsResults(query: String, results: List<SettingsEntry>) {
    val navigator = LocalNavigator.current
    if (results.isEmpty()) {
        Text(
            noSettingsFound(query),
            style = MaterialTheme.typography.bodyMedium,
            color = Sonora.colors.textSecondary,
            modifier = Modifier.padding(horizontal = 32.dp, vertical = 20.dp),
        )
        return
    }
    SettingsGroup(if (results.size == 1) "1 resultado" else "${results.size} resultados") {
        results.forEachIndexed { i, entry ->
            if (i > 0) HorizontalDivider(color = Sonora.colors.divider)
            GalaxyResultRow(entry) { navigator.openSetting(entry.category.name, entry.title) }
        }
    }
}

@Composable
private fun GalaxyResultRow(entry: SettingsEntry, onOpen: () -> Unit) {
    val colors = Sonora.colors
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onOpen)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(42.dp)
                .clip(CircleShape)
                .background(colors.accent.copy(alpha = if (colors.isDark) 0.16f else 0.12f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(entry.category.icon, contentDescription = null, tint = colors.accent, modifier = Modifier.size(23.dp))
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(entry.title, style = MaterialTheme.typography.bodyLarge, color = colors.textPrimary)
            Text(entry.path, style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
        }
        Spacer(Modifier.width(8.dp))
        Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = colors.textTertiary, modifier = Modifier.size(26.dp))
    }
}
