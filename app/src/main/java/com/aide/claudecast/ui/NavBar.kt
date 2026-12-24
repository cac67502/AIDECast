package com.aide.claudecast.ui

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.aide.claudecast.ui.theme.LocalIsTv

/** The bar at the bottom with the main pages. */
@Composable
fun NavBar(items: List<Dest>, isOpen: (Dest) -> Boolean, onOpen: (Dest) -> Unit) {
    val isTv = LocalIsTv.current
    Row(
        Modifier.fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .navigationBarsPadding()
            .height(if (isTv) 60.dp else 68.dp)
            .padding(horizontal = if (isTv) 36.dp else 8.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        items.forEach { NavItem(it, isOpen(it)) { onOpen(it) } }
    }
}

@Composable
private fun RowScope.NavItem(item: Dest, open: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val isTv = LocalIsTv.current
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    // On a TV the orange marks the item the remote is on, not the open page.
    val color = when {
        isTv && focused -> scheme.onPrimary
        isTv && open -> scheme.onSurface
        open -> scheme.primary
        else -> scheme.onSurfaceVariant.copy(alpha = 0.75f)
    }
    Column(
        Modifier.weight(1f).fillMaxHeight()
            .clip(RoundedCornerShape(10.dp))
            .background(if (isTv && focused) scheme.primary else Color.Transparent)
            .selectable(
                selected = open,
                interactionSource = source,
                indication = if (isTv) null else LocalIndication.current,
                role = Role.Tab,
                onClick = onClick
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(item.icon, null, Modifier.size(24.dp), tint = color)
        Text(item.label, style = MaterialTheme.typography.labelLarge, color = color, maxLines = 1)
    }
}
