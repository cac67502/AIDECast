package com.aide.claudecast.ui

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.aide.claudecast.ui.theme.LocalIsTv

/** Space between a page's content and the sides of the screen. */
@Composable
fun pageMargin(): Dp = if (LocalIsTv.current) 36.dp else 20.dp

/* ======================= Top of the page ======================= */

/** Title of a main page, with the app's name at the right. */
@Composable
fun PageHeader(title: String, actions: @Composable RowScope.() -> Unit = {}, middle: @Composable RowScope.() -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = pageMargin()),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onBackground)
        middle()
        Spacer(Modifier.weight(1f))
        actions()
        BrandMark()
    }
}

/** Top of a page that was opened from another one: a back arrow, and a title if there is one. */
@Composable
fun SubHeader(title: String, onBack: () -> Unit, actions: @Composable RowScope.() -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = pageMargin() - 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconTap(Icons.AutoMirrored.Rounded.ArrowBack, "Back", onBack)
        Text(
            title,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(horizontal = 4.dp)
        )
        actions()
    }
}

/** The tabs of a page, as plain lettering: the open one is lit. */
@Composable
fun PageTabs(tabs: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = pageMargin() - 10.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        tabs.forEachIndexed { i, tab ->
            Box(
                Modifier.height(44.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .selectable(selected = selected == i, role = Role.Tab, onClick = { onSelect(i) })
                    .padding(horizontal = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    tab,
                    style = MaterialTheme.typography.titleMedium,
                    color = if (selected == i) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
                )
            }
        }
    }
}

/** Heading above a part of a list. */
@Composable
fun ListHeading(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onBackground,
        modifier = Modifier.padding(horizontal = pageMargin()).padding(top = 18.dp, bottom = 6.dp)
    )
}

/* ======================= Search box ======================= */

@Composable
fun SearchBox(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    typing: TvTyping,
    modifier: Modifier = Modifier,
    action: ImeAction = ImeAction.Search,
    onSubmit: () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    val isTv = LocalIsTv.current
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val shape = RoundedCornerShape(8.dp)
    val well = Color.Black.copy(alpha = if (isDarkLook()) 0.38f else 0.07f)
    val edge = if (focused) scheme.primary else Color.Transparent
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        readOnly = typing.readOnly,
        singleLine = true,
        textStyle = MaterialTheme.typography.bodyMedium.copy(color = scheme.onBackground),
        cursorBrush = SolidColor(scheme.primary),
        keyboardOptions = KeyboardOptions(imeAction = action),
        keyboardActions = KeyboardActions(onAny = { onSubmit() }),
        interactionSource = source,
        modifier = modifier.height(if (isTv) 42.dp else 48.dp).tvTyping(typing),
        decorationBox = { field ->
            Row(
                Modifier.fillMaxSize().clip(shape).background(well)
                    .border(if (isTv) 3.dp else 1.5.dp, edge, shape)
                    .padding(start = 14.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.Search, null, Modifier.size(20.dp), tint = scheme.onSurfaceVariant)
                Spacer(Modifier.width(10.dp))
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (value.isEmpty()) Text(
                        placeholder, style = MaterialTheme.typography.bodyMedium,
                        color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                    field()
                }
                if (value.isNotEmpty()) IconTap(
                    Icons.Rounded.Clear, "Clear", { onValueChange("") }, size = if (isTv) 38.dp else 44.dp
                )
            }
        }
    )
}

/* ======================= Buttons ======================= */

/** A plain icon to press. On a TV a ring shows when the remote is on it. */
@Composable
fun IconTap(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 48.dp,
    iconSize: Dp = 24.dp,
    tint: Color = MaterialTheme.colorScheme.onBackground,
    enabled: Boolean = true
) {
    Box(
        modifier.size(size).clip(RoundedCornerShape(10.dp))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, label, Modifier.size(iconSize), tint = if (enabled) tint else tint.copy(alpha = 0.35f))
    }
}

/** Lettering to press, such as the speed or Chapters in the player. */
@Composable
fun TextTap(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.onBackground
) {
    Box(
        modifier.height(44.dp).clip(RoundedCornerShape(10.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text, style = MaterialTheme.typography.titleSmall, color = color, maxLines = 1)
    }
}

/** The main button of a page: amber, with a cream edge when a TV remote is on it. */
@Composable
fun AmberButton(label: String, icon: ImageVector?, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val isTv = LocalIsTv.current
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val shape = RoundedCornerShape(8.dp)
    Row(
        modifier.height(46.dp).clip(shape).background(scheme.primary)
            .border(3.dp, if (isTv && focused) scheme.onBackground else Color.Transparent, shape)
            .clickable(
                interactionSource = source,
                indication = if (isTv) null else LocalIndication.current,
                role = Role.Button,
                onClick = onClick
            )
            .padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            Icon(icon, null, Modifier.size(24.dp), tint = scheme.onPrimary)
            Spacer(Modifier.width(8.dp))
        }
        Text(label, style = MaterialTheme.typography.titleMedium, color = scheme.onPrimary, maxLines = 1)
    }
}

/** A button that stays in the background, next to an [AmberButton] or instead of one. */
@Composable
fun QuietButton(label: String, icon: ImageVector?, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier.height(46.dp).clip(RoundedCornerShape(8.dp))
            .background(scheme.onBackground.copy(alpha = 0.12f))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            Icon(icon, null, Modifier.size(20.dp), tint = scheme.onBackground)
            Spacer(Modifier.width(8.dp))
        }
        Text(label, style = MaterialTheme.typography.titleMedium, color = scheme.onBackground, maxLines = 1)
    }
}

/** The big round play and pause button: the glass ball of the icon. [ring] marks it for a TV remote. */
@Composable
fun RoundPlayButton(
    isPlaying: Boolean,
    isBuffering: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 76.dp,
    ring: Color = MaterialTheme.colorScheme.onBackground
) {
    val isTv = LocalIsTv.current
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    Box(
        modifier.size(size)
            .drawBehind { drawGlassBall(center, this.size.minDimension / 2) }
            .clip(CircleShape)
            .border(4.dp, if (isTv && focused) ring else Color.Transparent, CircleShape)
            .clickable(
                interactionSource = source,
                indication = if (isTv) null else LocalIndication.current,
                role = Role.Button,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        if (isBuffering && !isPlaying) CircularProgressIndicator(
            Modifier.size(size * 0.4f), color = GlassInk, strokeWidth = 3.dp
        ) else Icon(
            if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
            if (isPlaying) "Pause" else "Play",
            Modifier.size(size * 0.55f), tint = GlassInk
        )
    }
}
