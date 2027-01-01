package com.misgastos.ui

import androidx.compose.foundation.background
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import com.misgastos.R

// ---------- Colores: los billetes colombianos ----------
// La identidad sale de algo que todo colombiano reconoce: los colores de los billetes.
// $2.000 azul · $5.000 ocre · $10.000 rojo · $20.000 naranja · $50.000 morado · $100.000 verde.

/** Verde billete: el color de la marca y de lo que te queda. */
val Brand = Color(0xFF2E7D5B)
val BrandLight = Color(0xFF6FC39A)
val Green = Color(0xFF6FC39A)
val Amber = Color(0xFFF0A93B)
val Red = Color(0xFFF0694A)

/** Fondo: casi negro, cálido, sin manchas ni degradados. */
val Night = Color(0xFF14171C)
/** Tarjetas: un escalón más claro que el fondo, sólidas. */
val CardColor = Color(0xFF1D2128)
val CardHigh = Color(0xFF262B33)
val Ink = Color(0xFFF2F0EA)
val Muted = Color(0xFFA3A8B0)

// Nombres anteriores, para no tocar cada pantalla.
val Blue = Brand
val BlueText = BrandLight

val PALETTE: List<Long> = listOf(
    0xFF2E7D5B, 0xFF2F8FC9, 0xFFD9472B, 0xFFE88A1A, 0xFF9B3F9A,
    0xFFB7863E, 0xFF2A9D8F, 0xFFC2547A, 0xFF3E6FB0, 0xFF6B7785,
)

/** Los colores de la paleta anterior se muestran con su equivalente "billete". */
private val OLD_TO_BILL = mapOf(
    0xFF2383E2 to 0xFF2F8FC9, 0xFF4DAB7A to 0xFF2E7D5B, 0xFFEB7564 to 0xFFD9472B, 0xFFE07B9B to 0xFFC2547A,
    0xFFB98CE0 to 0xFF9B3F9A, 0xFF5A9BD5 to 0xFF3E6FB0, 0xFFE0A84E to 0xFFE88A1A, 0xFF6CC5C0 to 0xFF2A9D8F,
    0xFFD9D26A to 0xFFB7863E, 0xFF9B9A97 to 0xFF6B7785, 0xFF6F6E69 to 0xFF5B616B,
)

fun billColor(stored: Long): Color = Color(OLD_TO_BILL[stored] ?: stored)

private val GlassColors = darkColorScheme(
    // Verde un poco más claro que el del billete: se lee como texto sobre el fondo y aguanta letra blanca encima.
    primary = Color(0xFF3A9468),
    onPrimary = Color.White,
    secondary = BrandLight,
    background = Night,
    onBackground = Ink,
    surface = CardColor,
    onSurface = Ink,
    onSurfaceVariant = Muted,
    surfaceVariant = CardHigh,
    surfaceContainerLow = CardColor,
    surfaceContainer = CardColor,
    surfaceContainerHigh = CardHigh,
    surfaceContainerHighest = Color(0xFF2E343D),
    secondaryContainer = Color(0xFF2B4A3C),
    onSecondaryContainer = Ink,
    outline = Color(0xFF3A404A),
    outlineVariant = Color(0xFF2A2F37),
    error = Red,
)

/** Números con cifras de ancho fijo (tabulares): los montos no "bailan" al cambiar. */
private fun TextStyle.tabular() = copy(fontFeatureSettings = "tnum", fontFamily = Manrope)

@OptIn(ExperimentalTextApi::class)
private fun manrope(w: Int) = Font(R.font.manrope, FontWeight(w), variationSettings = FontVariation.Settings(FontVariation.weight(w)))

/** Manrope: geométrica y cálida, con números claros. Es la letra de la marca. */
val Manrope = FontFamily(manrope(400), manrope(500), manrope(600), manrope(700), manrope(800))

private fun TextStyle.brand() = copy(fontFamily = Manrope)

private val GlassTypography = Typography().run {
    copy(
        displayLarge = displayLarge.tabular(), displayMedium = displayMedium.tabular(), displaySmall = displaySmall.tabular(),
        headlineLarge = headlineLarge.tabular(), headlineMedium = headlineMedium.tabular(), headlineSmall = headlineSmall.tabular(),
        titleLarge = titleLarge.tabular(), titleMedium = titleMedium.tabular(), titleSmall = titleSmall.tabular(),
        bodyLarge = bodyLarge.tabular(), bodyMedium = bodyMedium.tabular(), bodySmall = bodySmall.tabular(),
        labelLarge = labelLarge.tabular(), labelMedium = labelMedium.tabular(), labelSmall = labelSmall.tabular(),
    )
}

/** Tema de la app: billetes sobre fondo casi negro. */
@Composable
fun GastosTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = GlassColors, typography = GlassTypography) {
        // El vidrio no es una "Surface" de Material: el color del texto por defecto se fija aquí (blanco).
        CompositionLocalProvider(LocalContentColor provides Ink, content = content)
    }
}

fun statusColor(ratio: Float): Color = when {
    ratio < 0.8f -> Green
    ratio < 1f -> Amber
    else -> Red
}

// ---------- Superficies ----------

/**
 * Tarjeta sólida (antes era vidrio). Se conserva el nombre para no tocar cada pantalla:
 * un solo escalón de color sobre el fondo, sin bordes, brillos ni transparencias.
 */
@Suppress("UNUSED_PARAMETER")
fun Modifier.glass(shape: Shape, tint: Float = 0f, edge: Float = 0f): Modifier = this
    .clip(shape)
    .background(CardColor)

/** Fondo de la app: liso, sin manchas. */
@Composable
fun GlassBackground(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    Box(modifier.fillMaxSize().background(Night)) { content() }
}
