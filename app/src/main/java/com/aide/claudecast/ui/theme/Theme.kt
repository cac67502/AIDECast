package com.aide.claudecast.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.aide.claudecast.R

/* ----- Claude palette ----- */
// Signature clay / terracotta
val ClaudeClay = Color(0xFFD97757)
val ClaudeClayDeep = Color(0xFFC15F3C)
val ClaudeClayDim = Color(0xFFA9512E)

// The glow of an old radio dial
val Amber = Color(0xFFFF9A55)
val AmberInk = Color(0xFF2A1206)

// Warm neutrals
val Cream = Color(0xFFFAF9F5)
val CreamDim = Color(0xFFF0EEE6)
val Ink = Color(0xFF1A1815)

// Warm darks
val WarmBlack = Color(0xFF171310)
val WarmSurface = Color(0xFF0F0C0A)
val WarmSurfaceHi = Color(0xFF2A231D)
val WarmOutline = Color(0xFF5A4C40)
val WarmText = Color(0xFFF4E9D8)

// Accents
val Tan = Color(0xFFC9AE94)
val Sage = Color(0xFF8A9A7B)

private val DarkColors = darkColorScheme(
    primary = Amber,
    onPrimary = AmberInk,
    primaryContainer = ClaudeClayDim,
    onPrimaryContainer = Cream,
    secondary = Tan,
    onSecondary = Color(0xFF26201A),
    // Chosen chips: cream, so they stand apart from the orange of the dial.
    secondaryContainer = WarmText,
    onSecondaryContainer = AmberInk,
    tertiary = Sage,
    onTertiary = Color(0xFF1B2117),
    background = WarmBlack,
    onBackground = WarmText,
    surface = WarmSurface,
    onSurface = WarmText,
    surfaceVariant = WarmSurfaceHi,
    onSurfaceVariant = Color(0xFFCDBBA3),
    // Menus and dialogs
    surfaceContainerLow = Color(0xFF1E1915),
    surfaceContainer = Color(0xFF241E19),
    surfaceContainerHigh = Color(0xFF2A231D),
    surfaceContainerHighest = Color(0xFF332B24),
    outline = WarmOutline,
    outlineVariant = Color(0xFF3A3029),
    error = Color(0xFFE5736B),
    onError = Color(0xFF2B0F0C)
)

private val LightColors = lightColorScheme(
    primary = ClaudeClayDeep,
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFF6DACB),
    onPrimaryContainer = Color(0xFF45200F),
    secondary = Color(0xFF8C6F54),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFF45200F),
    onSecondaryContainer = Cream,
    tertiary = Color(0xFF5F7050),
    onTertiary = Color(0xFFFFFFFF),
    background = Cream,
    onBackground = Ink,
    surface = Color(0xFFFFFFFF),
    onSurface = Ink,
    surfaceVariant = CreamDim,
    onSurfaceVariant = Color(0xFF5C574E),
    surfaceContainerLow = Color(0xFFFFFDF9),
    surfaceContainer = Color(0xFFF7F3EA),
    surfaceContainerHigh = Color(0xFFF4EFE5),
    surfaceContainerHighest = CreamDim,
    outline = Color(0xFFCBC4B6),
    outlineVariant = Color(0xFFE4DECF),
    error = Color(0xFFB3261E),
    onError = Color(0xFFFFFFFF)
)

/* ----- Lettering: Barlow, with its condensed cut for anything that reads like a dial ----- */
val Barlow = FontFamily(
    Font(R.font.barlow_regular, FontWeight.Normal),
    Font(R.font.barlow_medium, FontWeight.Medium),
    Font(R.font.barlow_semibold, FontWeight.SemiBold)
)
val BarlowCondensed = FontFamily(
    Font(R.font.barlow_condensed_semibold, FontWeight.SemiBold),
    Font(R.font.barlow_condensed_bold, FontWeight.Bold)
)

private fun TextStyle.condensed(size: Int, line: Int, weight: FontWeight = FontWeight.Bold) = copy(
    fontFamily = BarlowCondensed, fontWeight = weight,
    fontSize = size.sp, lineHeight = line.sp, letterSpacing = 0.sp
)

private fun TextStyle.plain(size: Int, line: Int, weight: FontWeight = FontWeight.Normal) = copy(
    fontFamily = Barlow, fontWeight = weight,
    fontSize = size.sp, lineHeight = line.sp, letterSpacing = 0.sp
)

val ClaudeTypography = Typography().run {
    copy(
        displayLarge = displayLarge.condensed(64, 64),
        displayMedium = displayMedium.condensed(56, 56),
        displaySmall = displaySmall.condensed(44, 46),
        headlineLarge = headlineLarge.condensed(37, 40),
        headlineMedium = headlineMedium.condensed(31, 34),
        headlineSmall = headlineSmall.condensed(27, 31),
        titleLarge = titleLarge.condensed(24, 28),
        titleMedium = titleMedium.condensed(20, 24),
        titleSmall = titleSmall.condensed(19, 23),
        labelLarge = labelLarge.condensed(17, 20, FontWeight.SemiBold),
        labelMedium = labelMedium.plain(13, 17, FontWeight.Medium),
        labelSmall = labelSmall.plain(12, 16, FontWeight.Medium),
        bodyLarge = bodyLarge.plain(17, 23, FontWeight.Medium),
        bodyMedium = bodyMedium.plain(15, 20, FontWeight.Medium),
        bodySmall = bodySmall.plain(13, 18)
    )
}

/** True on a TV, which is driven with a remote. The same as [com.aide.claudecast.TvMode], but free to read. */
val LocalIsTv = staticCompositionLocalOf { false }

enum class ThemePref { System, Dark, Light }

@Composable
fun ClaudeCastTheme(
    pref: ThemePref = ThemePref.Dark,
    content: @Composable () -> Unit
) {
    val dark = when (pref) {
        ThemePref.System -> isSystemInDarkTheme()
        ThemePref.Dark -> true
        ThemePref.Light -> false
    }
    MaterialTheme(
        colorScheme = if (dark) DarkColors else LightColors,
        typography = ClaudeTypography,
        content = {
            // On a TV, show a clear focus ring for remote-control navigation.
            if (com.aide.claudecast.TvMode.isTv(androidx.compose.ui.platform.LocalContext.current)) {
                androidx.compose.runtime.CompositionLocalProvider(
                    androidx.compose.foundation.LocalIndication provides FocusRingIndication,
                    LocalIsTv provides true,
                    content = content
                )
            } else content()
        }
    )
}
