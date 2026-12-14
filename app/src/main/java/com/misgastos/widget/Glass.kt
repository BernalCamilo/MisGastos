package com.misgastos.widget

import android.app.WallpaperManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.os.Build
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.DpSize
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Vidrio "liquid glass" para los widgets.
 *
 * Android no deja que un widget desenfoque el fondo de pantalla que tiene detrás, así que el efecto
 * se construye con lo que sí se puede: un vidrio translúcido (se ve el fondo), teñido con el color
 * del fondo de pantalla, un brillo interior arriba, un borde iluminado (más fuerte arriba a la
 * izquierda, como la luz que refracta el canto) y una línea fina oscura que lo separa de fondos
 * claros. El tono se adapta: con un fondo oscuro el vidrio es oscuro y el texto blanco; con uno
 * claro, el vidrio es claro y el texto oscuro.
 */
data class Glass(
    val light: Boolean,
    /** Color dominante del fondo de pantalla (para teñir el vidrio). */
    val tint: Int,
    val fg: Color,
    val sub: Color,
    val track: Color,
    val red: Color,
    val green: Color,
)

fun glassFor(context: Context): Glass {
    val colors = if (Build.VERSION.SDK_INT >= 27) {
        runCatching { WallpaperManager.getInstance(context).getWallpaperColors(WallpaperManager.FLAG_SYSTEM) }.getOrNull()
    } else null
    val primary = colors?.primaryColor?.toArgb()?.let { Color(it) } ?: Color(0xFF0B1026)
    val light = if (Build.VERSION.SDK_INT >= 31 && colors != null) {
        colors.colorHints and android.app.WallpaperColors.HINT_SUPPORTS_DARK_TEXT != 0
    } else primary.luminance() > 0.55f
    return if (light) Glass(
        light = true, tint = primary.toArgb(),
        fg = Color(0xFF0E1222), sub = Color(0xB30E1222), track = Color(0x260E1222),
        red = Color(0xFFC62828), green = Color(0xFF1B7F4B),
    ) else Glass(
        light = false, tint = primary.toArgb(),
        fg = Color.White, sub = Color(0xBFFFFFFF), track = Color(0x33FFFFFF),
        red = Color(0xFFFF8A80), green = Color(0xFF7BE0A6),
    )
}

/**
 * Dibuja el vidrio al tamaño exacto del widget (así las esquinas y el borde no se estiran).
 * [accent] = vidrio azul del botón "+ Gasto".
 */
fun drawGlass(context: Context, size: DpSize, g: Glass, accent: Boolean = false): Bitmap {
    val d = context.resources.displayMetrics.density
    // Tope de tamaño: los widgets tienen un límite de memoria para imágenes.
    val scale = min(d, 1100f / maxOf(size.width.value, size.height.value, 1f))
    val w = (size.width.value * scale).roundToInt().coerceAtLeast(8)
    val h = (size.height.value * scale).roundToInt().coerceAtLeast(8)
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    val r = 26f * scale
    val rect = RectF(0f, 0f, w.toFloat(), h.toFloat())
    val shape = Path().apply { addRoundRect(rect, r, r, Path.Direction.CW) }
    c.clipPath(shape)
    val p = Paint(Paint.ANTI_ALIAS_FLAG)

    // 1. Cuerpo del vidrio: translúcido y teñido con el fondo de pantalla.
    p.shader = null
    p.color = when {
        accent -> withAlpha(0xFF2F86E6.toInt(), 0.62f)
        g.light -> withAlpha(mix(0xFFFFFFFF.toInt(), g.tint, 0.18f), 0.42f)
        else -> withAlpha(mix(0xFF0B1026.toInt(), g.tint, 0.30f), 0.30f)
    }
    c.drawRect(rect, p)

    // Línea de brillo pegada al canto superior (el "líquido" que se curva en el borde).
    p.shader = LinearGradient(
        0f, 0f, 0f, 10f * scale,
        withAlpha(0xFFFFFFFF.toInt(), if (g.light) 0.30f else 0.16f), 0x00FFFFFF, Shader.TileMode.CLAMP,
    )
    c.drawRect(rect, p)

    // 2. Brillo interior arriba (la luz que entra por el vidrio).
    p.shader = LinearGradient(
        0f, 0f, 0f, h * 0.6f,
        withAlpha(0xFFFFFFFF.toInt(), if (g.light) 0.38f else 0.12f), 0x00FFFFFF, Shader.TileMode.CLAMP,
    )
    c.drawRect(rect, p)
    // Reflejo suave arriba a la izquierda.
    p.shader = RadialGradient(
        w * 0.12f, -h * 0.15f, maxOf(w, h) * 0.7f,
        withAlpha(0xFFFFFFFF.toInt(), if (g.light) 0.22f else 0.14f), 0x00FFFFFF, Shader.TileMode.CLAMP,
    )
    c.drawRect(rect, p)
    // Sombra interior abajo (da volumen).
    p.shader = LinearGradient(
        0f, h * 0.55f, 0f, h.toFloat(),
        0x00000000, withAlpha(0xFF000000.toInt(), if (g.light) 0.06f else 0.18f), Shader.TileMode.CLAMP,
    )
    c.drawRect(rect, p)

    // 3. Borde iluminado: fuerte arriba a la izquierda, casi nada en el medio, algo abajo a la derecha.
    val stroke = 1.8f * scale
    val inset = RectF(stroke / 2, stroke / 2, w - stroke / 2, h - stroke / 2)
    p.style = Paint.Style.STROKE
    p.strokeWidth = stroke
    // La luz viene de arriba a la izquierda: el canto brilla ahí, se apaga en los lados y
    // reaparece tenue abajo a la derecha (la luz que sale por el otro lado del vidrio).
    val diag = minOf(w, h).toFloat()
    p.shader = LinearGradient(
        0f, 0f, diag * 1.6f, diag,
        intArrayOf(
            withAlpha(0xFFFFFFFF.toInt(), 0.95f),
            withAlpha(0xFFFFFFFF.toInt(), 0.35f),
            withAlpha(0xFFFFFFFF.toInt(), 0.05f),
            withAlpha(0xFFFFFFFF.toInt(), 0.05f),
            withAlpha(0xFFFFFFFF.toInt(), 0.45f),
        ),
        floatArrayOf(0f, 0.25f, 0.5f, 0.75f, 1f), Shader.TileMode.CLAMP,
    )
    c.drawRoundRect(inset, r - stroke / 2, r - stroke / 2, p)
    // Línea fina oscura por fuera del brillo: separa el vidrio de fondos muy claros.
    p.shader = null
    p.strokeWidth = 0.8f * scale
    p.color = withAlpha(0xFF000000.toInt(), if (g.light) 0.14f else 0.22f)
    val outer = RectF(0.4f * scale, 0.4f * scale, w - 0.4f * scale, h - 0.4f * scale)
    c.drawRoundRect(outer, r, r, p)
    return bmp
}

private fun withAlpha(color: Int, alpha: Float): Int =
    ((alpha.coerceIn(0f, 1f) * 255).roundToInt() shl 24) or (color and 0x00FFFFFF)

private fun mix(a: Int, b: Int, t: Float): Int {
    fun ch(shift: Int) = (((a shr shift) and 0xFF) * (1 - t) + ((b shr shift) and 0xFF) * t).roundToInt()
    return (0xFF shl 24) or (ch(16) shl 16) or (ch(8) shl 8) or ch(0)
}
