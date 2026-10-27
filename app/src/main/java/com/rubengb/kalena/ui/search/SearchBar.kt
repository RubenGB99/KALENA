package com.rubengb.kalena.ui.search

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.rubengb.kalena.ui.components.IconButton
import com.rubengb.kalena.ui.theme.ImmersiveSearch
import com.rubengb.kalena.ui.theme.Sonora
import com.rubengb.kalena.ui.theme.liquidGlass

/**
 * What is typed in Buscar, shared by the field (at the bottom, in the tab bar, on Inmersivo's
 * phone; at the top elsewhere) and the screen that shows the results.
 */
@Stable
class SearchBarState {
    var query by mutableStateOf("")
    var focused by mutableStateOf(false)
    val focus = FocusRequester()
}

/** Given by the app's root (MainScaffold). */
val LocalSearchBar = staticCompositionLocalOf<SearchBarState?> { null }

/**
 * The tab bar while in Buscar (Inmersivo, phone; Rubén 27-oct, as Apple Music on iOS 26): a round
 * Inicio button and the search field beside it, two pieces of glass.
 */
@Composable
fun SearchModeBar(state: SearchBarState, homeIcon: androidx.compose.ui.graphics.vector.ImageVector, onHome: () -> Unit, modifier: Modifier = Modifier) {
    val colors = Sonora.colors
    Row(modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(ImmersiveSearch.BAR_GAP), verticalAlignment = Alignment.CenterVertically) {
        IconButton(
            onClick = onHome,
            modifier = Modifier.size(ImmersiveSearch.BAR_HEIGHT).liquidGlass(CircleShape, elevation = 18.dp),
        ) {
            Icon(homeIcon, contentDescription = "Inicio", tint = colors.textSecondary, modifier = Modifier.size(26.dp))
        }
        SearchFieldPill(state, Modifier.weight(1f))
    }
}

/** The search field as a glass capsule (also used at the top of Buscar on tablets and with Galaxy). */
@Composable
fun SearchFieldPill(state: SearchBarState, modifier: Modifier = Modifier) {
    val colors = Sonora.colors
    val focusManager = LocalFocusManager.current
    Row(
        modifier.fillMaxHeight().liquidGlass(RoundedCornerShape(50), elevation = 18.dp).padding(start = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.Search, contentDescription = null, tint = colors.textSecondary, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(10.dp))
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            BasicTextField(
                value = state.query,
                onValueChange = { state.query = it },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.textPrimary, fontSize = ImmersiveSearch.FIELD_TEXT),
                cursorBrush = SolidColor(colors.accent),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
                modifier = Modifier
                    .fillMaxSize()
                    .focusRequester(state.focus)
                    .onFocusChanged { state.focused = it.isFocused },
                decorationBox = { inner ->
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.CenterStart) {
                        if (state.query.isEmpty()) {
                            Text(
                                "Canciones, álbumes, artistas…",
                                style = MaterialTheme.typography.bodyLarge.copy(fontSize = ImmersiveSearch.FIELD_TEXT),
                                color = colors.textTertiary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        inner()
                    }
                },
            )
        }
        if (state.query.isNotEmpty()) {
            IconButton(onClick = { state.query = "" }) {
                Icon(Icons.Rounded.Close, contentDescription = "Borrar búsqueda", tint = colors.textSecondary)
            }
        } else {
            Spacer(Modifier.width(16.dp))
        }
    }
}
