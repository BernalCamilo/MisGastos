package com.misgastos.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp

// ---------- Colores ----------

val Blue = Color(0xFF2383E2)
val BlueText = Color(0xFF5AA9FF)
val Green = Color(0xFF4DAB7A)
val Amber = Color(0xFFF5C26B)
val Red = Color(0xFFFF6B6B)

/** Fondo azul noche sobre el que flota el vidrio. */
val Night = Color(0xFF0B1026)

val PALETTE: List<Long> = listOf(
    0xFF2383E2, 0xFF4DAB7A, 0xFFEB7564, 0xFFE07B9B, 0xFFB98CE0,
    0xFF5A9BD5, 0xFFE0A84E, 0xFF6CC5C0, 0xFFD9D26A, 0xFF9B9A97,
)

private val GlassColors = darkColorScheme(
    primary = Blue,
    onPrimary = Color.White,
    secondary = Green,
    background = Night,
    onBackground = Color.White,
    surface = Color(0xFF151A33),
    onSurface = Color.White,
    // Texto secundario: blanco al 62 % sobre el vidrio (contraste suficiente sobre el fondo oscuro).
    onSurfaceVariant = Color(0x9EFFFFFF),
    surfaceVariant = Color(0x17FFFFFF),
    surfaceContainerLow = Color(0xFF141A35),
    surfaceContainer = Color(0xFF171D3A),
    surfaceContainerHigh = Color(0xFF1B2242),
    surfaceContainerHighest = Color(0xFF222A4D),
    // Chip seleccionado: vidrio más claro.
    secondaryContainer = Color(0x42FFFFFF),
    onSecondaryContainer = Color.White,
    outline = Color(0x2EFFFFFF),
    outlineVariant = Color(0x1AFFFFFF),
    error = Red,
)

/** Números con cifras de ancho fijo (tabulares): los montos no "bailan" al cambiar. */
private fun TextStyle.tabular() = copy(fontFeatureSettings = "tnum")

private val GlassTypography = Typography().run {
    copy(
        displayLarge = displayLarge.tabular(), displayMedium = displayMedium.tabular(), displaySmall = displaySmall.tabular(),
        headlineLarge = headlineLarge.tabular(), headlineMedium = headlineMedium.tabular(), headlineSmall = headlineSmall.tabular(),
        titleLarge = titleLarge.tabular(), titleMedium = titleMedium.tabular(), titleSmall = titleSmall.tabular(),
        bodyLarge = bodyLarge.tabular(), bodyMedium = bodyMedium.tabular(), bodySmall = bodySmall.tabular(),
        labelLarge = labelLarge.tabular(), labelMedium = labelMedium.tabular(), labelSmall = labelSmall.tabular(),
    )
}

/** Tema de la app: vidrio sobre fondo azul noche (siempre oscuro, el vidrio está pensado para eso). */
@Composable
fun GastosTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = GlassColors, typography = GlassTypography) {
        // El vidrio no es una "Surface" de Material: el color del texto por defecto se fija aquí (blanco).
        CompositionLocalProvider(LocalContentColor provides Color.White, content = content)
    }
}

fun statusColor(ratio: Float): Color = when {
    ratio < 0.8f -> Green
    ratio < 1f -> Amber
    else -> Red
}

// ---------- Vidrio ----------

/**
 * Superficie de vidrio: un velo blanco translúcido con un borde que brilla arriba (luz) y se apaga
 * abajo. Sobre el fondo de manchas de color se ve como vidrio esmerilado en cualquier Android.
 */
fun Modifier.glass(shape: Shape, tint: Float = 0.08f, edge: Float = 0.30f): Modifier = this
    .clip(shape)
    .background(Color.White.copy(alpha = tint))
    .border(
        1.dp,
        Brush.verticalGradient(listOf(Color.White.copy(alpha = edge), Color.White.copy(alpha = edge * 0.2f))),
        shape,
    )

/** Fondo de la app: azul noche con tres manchas de color suaves (azul, verde y violeta). */
@Composable
fun GlassBackground(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    Box(modifier.fillMaxSize().background(Night)) {
        Canvas(Modifier.fillMaxSize()) {
            fun blob(color: Color, cx: Float, cy: Float, r: Float) = drawCircle(
                Brush.radialGradient(listOf(color.copy(alpha = 0.55f), color.copy(alpha = 0f)), Offset(cx, cy), r),
                radius = r, center = Offset(cx, cy),
            )
            val w = size.width
            val h = size.height
            blob(Blue, w * 0.05f, h * 0.08f, w * 0.75f)
            blob(Green, w * 1.0f, h * 0.45f, w * 0.7f)
            blob(Color(0xFFB98CE0), w * 0.0f, h * 0.88f, w * 0.7f)
        }
        content()
    }
}
