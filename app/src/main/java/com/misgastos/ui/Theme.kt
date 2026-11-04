package com.misgastos.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val Blue = Color(0xFF2383E2)
val Green = Color(0xFF4DAB7A)
val Amber = Color(0xFFE0A84E)
val Red = Color(0xFFEB5757)

val PALETTE: List<Long> = listOf(
    0xFF2383E2, 0xFF4DAB7A, 0xFFEB7564, 0xFFE07B9B, 0xFFB98CE0,
    0xFF5A9BD5, 0xFFE0A84E, 0xFF6CC5C0, 0xFFD9D26A, 0xFF9B9A97,
)

private val DarkColors = darkColorScheme(
    primary = Blue,
    onPrimary = Color.White,
    secondary = Green,
    background = Color(0xFF191919),
    onBackground = Color(0xFFE6E6E5),
    surface = Color(0xFF191919),
    onSurface = Color(0xFFE6E6E5),
    surfaceVariant = Color(0xFF252525),
    onSurfaceVariant = Color(0xFF9B9A97),
    surfaceContainer = Color(0xFF202020),
    surfaceContainerHigh = Color(0xFF2A2A2A),
    surfaceContainerHighest = Color(0xFF2F2F2F),
    outline = Color(0xFF3A3A3A),
    outlineVariant = Color(0xFF2F2F2F),
    error = Red,
)

private val LightColors = lightColorScheme(
    primary = Blue,
    onPrimary = Color.White,
    secondary = Green,
    background = Color(0xFFFFFFFF),
    surface = Color(0xFFFFFFFF),
    surfaceVariant = Color(0xFFF4F4F2),
    onSurfaceVariant = Color(0xFF787774),
    error = Red,
)

@Composable
fun GastosTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) DarkColors else LightColors, content = content)
}

fun statusColor(ratio: Float): Color = when {
    ratio < 0.8f -> Green
    ratio < 1f -> Amber
    else -> Red
}
