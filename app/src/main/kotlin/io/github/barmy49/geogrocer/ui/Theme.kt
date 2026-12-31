package io.github.barmy49.geogrocer.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import io.github.barmy49.geogrocer.R

// Shelf price tags: black on yellow, with red for the thing to look at.
val TagYellow = Color(0xFFFFD500)
val TagInk = Color(0xFF16130A)

private val light = lightColorScheme(
    primary = TagInk,
    onPrimary = Color.White,
    primaryContainer = TagYellow,
    onPrimaryContainer = TagInk,
    secondaryContainer = TagYellow,
    onSecondaryContainer = TagInk,
    tertiary = Color(0xFFD3202B),
    onTertiary = Color.White,
    background = Color.White,
    onBackground = TagInk,
    surface = Color.White,
    onSurface = TagInk,
    surfaceVariant = Color(0xFFE6E3DA),
    onSurfaceVariant = Color(0xFF5F5B4F),
    surfaceContainerLow = Color.White,
    surfaceContainer = Color(0xFFF4F2EC),
    surfaceContainerHigh = Color(0xFFF4F2EC),
    surfaceContainerHighest = Color(0xFFEDEAE2),
    outline = Color(0xFF85806F),
    outlineVariant = Color(0xFFDCD8CC),
    error = Color(0xFFB3141F),
)

private val dark = darkColorScheme(
    primary = TagYellow,
    onPrimary = TagInk,
    primaryContainer = TagYellow,
    onPrimaryContainer = TagInk,
    secondaryContainer = TagYellow,
    onSecondaryContainer = TagInk,
    tertiary = Color(0xFFFF6A61),
    onTertiary = TagInk,
    background = Color(0xFF161510),
    onBackground = Color(0xFFF3F0E5),
    surface = Color(0xFF161510),
    onSurface = Color(0xFFF3F0E5),
    surfaceVariant = Color(0xFF3B382E),
    onSurfaceVariant = Color(0xFFBDB8A8),
    surfaceContainerLow = Color(0xFF1E1D17),
    surfaceContainer = Color(0xFF24221B),
    surfaceContainerHigh = Color(0xFF2B2921),
    surfaceContainerHighest = Color(0xFF333127),
    outline = Color(0xFF8F8A79),
    outlineVariant = Color(0xFF3B382E),
    error = Color(0xFFFF8A82),
)

private val barlow = FontFamily(
    Font(R.font.barlow_regular, FontWeight.Normal),
    Font(R.font.barlow_medium, FontWeight.Medium),
    Font(R.font.barlow_semibold, FontWeight.SemiBold),
)
private val barlowCondensed = FontFamily(
    Font(R.font.barlow_condensed_semibold, FontWeight.SemiBold),
    Font(R.font.barlow_condensed_bold, FontWeight.Bold),
)

private fun sign(size: Int, weight: FontWeight = FontWeight.Bold) =
    TextStyle(fontFamily = barlowCondensed, fontWeight = weight, fontSize = size.sp, lineHeight = (size * 1.1).sp)

private fun text(size: Int, weight: FontWeight = FontWeight.Normal) =
    TextStyle(fontFamily = barlow, fontWeight = weight, fontSize = size.sp, lineHeight = (size * 1.35).sp)

private val typography = Typography(
    headlineLarge = sign(32),
    headlineMedium = sign(28),
    headlineSmall = sign(24),
    titleLarge = sign(23),
    titleMedium = sign(19, FontWeight.SemiBold),
    titleSmall = sign(17, FontWeight.SemiBold),
    bodyLarge = text(17),
    bodyMedium = text(15),
    bodySmall = text(14),
    labelLarge = text(15, FontWeight.SemiBold),
    labelMedium = text(14, FontWeight.Medium),
    labelSmall = text(13, FontWeight.Medium),
)

@Composable
fun GeoGrocerTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) dark else light, typography = typography, content = content)
}
