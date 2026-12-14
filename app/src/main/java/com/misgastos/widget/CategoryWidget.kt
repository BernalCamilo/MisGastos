package com.misgastos.widget

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.layout.ContentScale
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.SizeMode
import androidx.glance.LocalSize
import androidx.compose.ui.graphics.toArgb
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.text.TextAlign
import androidx.glance.unit.ColorProvider
import com.misgastos.data.Slice
import com.misgastos.ui.MainActivity
import com.misgastos.ui.compact
import com.misgastos.ui.monthLabel
import com.misgastos.ui.percent

/**
 * Widget "Gasto por categoría": la misma dona del Resumen. Los widgets no pueden dibujar arcos,
 * así que la dona se dibuja como imagen y el total y la leyenda van como texto encima/al lado.
 */
class CategoryWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val data = loadWidgetSnapshot(context)
        val g = glassFor(context)
        val total = data.summary.totalSpent
        val slices = groupSmall(data.summary.slices, 5)
        val donut = drawDonut(slices, total, 360, g.track.toArgb())

        provideContent {
            val open = actionStartActivity(
                Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            )
            Row(
                modifier = GlanceModifier.fillMaxSize().background(ImageProvider(drawGlass(context, LocalSize.current, g)), ContentScale.FillBounds)
                    .padding(12.dp).clickable(open),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Dona con el total en el centro
                Box(GlanceModifier.size(130.dp), contentAlignment = Alignment.Center) {
                    Image(ImageProvider(donut), contentDescription = "Gasto por categoría", modifier = GlanceModifier.fillMaxSize())
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            "COP ${compact(total)}",
                            style = TextStyle(ColorProvider(g.fg), 15.sp, FontWeight.Bold, textAlign = TextAlign.Center),
                            maxLines = 1,
                        )
                        Text("gastado", style = TextStyle(ColorProvider(g.sub), 10.sp), maxLines = 1)
                    }
                }
                Spacer(GlanceModifier.width(12.dp))
                // Leyenda
                Column(GlanceModifier.defaultWeight().fillMaxHeight(), verticalAlignment = Alignment.CenterVertically) {
                    Text(monthLabel(data.month), style = TextStyle(ColorProvider(g.sub), 12.sp, FontWeight.Bold), maxLines = 1)
                    if (slices.isEmpty()) {
                        Spacer(GlanceModifier.height(6.dp))
                        Text("Sin gastos este mes", style = TextStyle(ColorProvider(g.sub), 12.sp))
                    }
                    // Máximo 10 elementos por columna: cada categoría es una sola fila con margen arriba.
                    slices.forEach { s ->
                        Row(GlanceModifier.fillMaxWidth().padding(top = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(GlanceModifier.size(8.dp).cornerRadius(4.dp).background(Color(s.color))) {}
                            Spacer(GlanceModifier.width(6.dp))
                            Text(
                                s.name, style = TextStyle(ColorProvider(g.fg), 12.sp),
                                modifier = GlanceModifier.defaultWeight(), maxLines = 1,
                            )
                            Text(
                                percent(if (total > 0) s.amount.toFloat() / total else 0f),
                                style = TextStyle(ColorProvider(g.sub), 12.sp),
                            )
                        }
                    }
                }
            }
        }
    }
}

class CategoryWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = CategoryWidget()
}

/** Deja las [max]-1 categorías más grandes y junta el resto en "Otras". */
private fun groupSmall(slices: List<Slice>, max: Int): List<Slice> {
    if (slices.size <= max) return slices
    val top = slices.take(max - 1)
    val rest = slices.drop(max - 1)
    return top + Slice("Otras", 0xFF9B9A97, rest.sumOf { it.amount })
}

/** Dibuja la dona (mismo estilo que la de la app) en un bitmap cuadrado de [px] píxeles. */
private fun drawDonut(slices: List<Slice>, total: Long, px: Int, track: Int): Bitmap {
    val bmp = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    val stroke = px * 0.12f
    val rect = RectF(stroke / 2, stroke / 2, px - stroke / 2, px - stroke / 2)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = stroke
    }
    if (total <= 0 || slices.isEmpty()) {
        paint.color = track
        canvas.drawArc(rect, 0f, 360f, false, paint)
        return bmp
    }
    val gap = if (slices.size > 1) 1.5f else 0f
    var start = -90f
    slices.forEach { s ->
        val sweep = 360f * s.amount / total
        paint.color = s.color.toInt()
        canvas.drawArc(rect, start + gap / 2, (sweep - gap).coerceAtLeast(0.6f), false, paint)
        start += sweep
    }
    return bmp
}
