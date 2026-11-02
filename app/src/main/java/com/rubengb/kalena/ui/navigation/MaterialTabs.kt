package com.rubengb.kalena.ui.navigation

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.rubengb.kalena.ui.material.MaterialTitles

/**
 * Style Material's tab (prototype, 2-nov): Material 3's navigation item — the icon in an
 * indicator pill that widens in when the tab is chosen, its label under it (weight 580, the
 * chosen one 760). Perfil is your photo, ringed in the scheme's primary colour while chosen,
 * with no pill (the «round selection around the avatar» Rubén asked for).
 */
@Composable
internal fun MaterialTabItem(item: TopLevel, selected: Boolean, navigator: AppNavigator, modifier: Modifier) {
    val scheme = MaterialTheme.colorScheme
    val pillWidth by animateDpAsState(if (selected) 56.dp else 24.dp, spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow), label = "tabPill")
    val pill by animateColorAsState(if (selected) scheme.secondaryContainer else Color.Transparent, label = "tabPillColour")
    val tint by animateColorAsState(if (selected) scheme.onSecondaryContainer else scheme.onSurfaceVariant, label = "tabTint")
    val label by animateColorAsState(if (selected) scheme.onSurface else scheme.onSurfaceVariant, label = "tabLabel")
    Column(
        modifier
            .fillMaxHeight()
            .selectable(selected = selected, role = Role.Tab, onClick = { item.openPage?.invoke(navigator) ?: navigator.openTab(item.route) })
            .semantics { contentDescription = item.label },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        if (item.isProfile) {
            val ring by animateColorAsState(if (selected) scheme.primary else Color.Transparent, label = "avatarRing")
            Box(Modifier.size(32.dp).border(2.dp, ring, CircleShape).padding(3.dp), contentAlignment = Alignment.Center) {
                com.rubengb.kalena.ui.profile.UserAvatar(size = 26.dp, decorative = true)
            }
        } else {
            Box(Modifier.height(32.dp).width(56.dp), contentAlignment = Alignment.Center) {
                Box(Modifier.height(32.dp).width(pillWidth).clip(RoundedCornerShape(16.dp)).background(pill))
                Icon(if (selected) item.selectedIcon else item.icon, contentDescription = null, tint = tint, modifier = Modifier.size(24.dp))
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            item.label,
            style = if (selected) MaterialTitles.navSelected else MaterialTheme.typography.labelMedium,
            color = label,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
