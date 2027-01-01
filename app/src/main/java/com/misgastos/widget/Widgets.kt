package com.misgastos.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.ImageProvider
import androidx.glance.layout.ContentScale
import androidx.glance.action.Action
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.LinearProgressIndicator
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.SizeMode
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ColumnScope
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.misgastos.ui.MainActivity
import com.misgastos.ui.dayLabel
import com.misgastos.ui.localDate
import com.misgastos.ui.money
import com.misgastos.ui.monthLabel
import com.misgastos.ui.percent
import com.misgastos.ui.statusColor

// ---------- Estilo común (oscuro, como la app) ----------

private fun style(size: Int, color: Color, bold: Boolean = false) = TextStyle(
    color = ColorProvider(color),
    fontSize = size.sp,
    fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
)

const val ACTION_ADD_EXPENSE = "com.misgastos.ADD_EXPENSE"

private fun openApp(context: Context): Action = actionStartActivity(
    Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
)

private fun addExpense(context: Context): Action = actionStartActivity(
    Intent(context, MainActivity::class.java).setAction(ACTION_ADD_EXPENSE)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
)

/** Tarjeta de vidrio al tamaño exacto del widget (ver [drawGlass]). */
@Composable
private fun Card(g: Glass, action: Action, content: @Composable ColumnScope.() -> Unit) {
    val glass = drawGlass(LocalContext.current, LocalSize.current, g)
    Column(
        modifier = GlanceModifier.fillMaxSize().background(ImageProvider(glass), ContentScale.FillBounds).padding(14.dp).clickable(action),
        content = content,
    )
}

@Composable
private fun Bar(g: Glass, ratio: Float, color: Color) {
    LinearProgressIndicator(
        progress = ratio.coerceIn(0f, 1f),
        modifier = GlanceModifier.fillMaxWidth().height(6.dp),
        color = ColorProvider(color),
        backgroundColor = ColorProvider(g.track),
    )
}

@Composable
private fun Header(g: Glass, title: String, right: String? = null) {
    Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = style(13, g.sub, bold = true), modifier = GlanceModifier.defaultWeight(), maxLines = 1)
        if (right != null) Text(right, style = style(12, g.sub))
    }
}

// ---------- 1. Resumen del mes ----------

class SummaryWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val data = loadWidgetSnapshot(context)
        val g = glassFor(context)
        provideContent {
            val s = data.summary
            Card(g, openApp(context)) {
                Header(g, monthLabel(data.month), percent(s.ratio))
                Spacer(GlanceModifier.height(6.dp))
                Text("Gastado", style = style(12, g.sub))
                Text(money(s.spent), style = style(24, g.fg, bold = true), maxLines = 1)
                Text("de ${money(s.budget)}", style = style(12, g.sub), maxLines = 1)
                Spacer(GlanceModifier.height(8.dp))
                Bar(g, s.ratio, statusColor(s.ratio))
                Spacer(GlanceModifier.height(8.dp))
                Row(GlanceModifier.fillMaxWidth()) {
                    Text("Balance", style = style(13, g.sub), modifier = GlanceModifier.defaultWeight())
                    Text(money(s.balance), style = style(13, if (s.balance < 0) g.red else g.green, bold = true))
                }
            }
        }
    }
}

class SummaryWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = SummaryWidget()
}

// ---------- 2. Bolsillos ----------

class PocketsWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val data = loadWidgetSnapshot(context)
        val g = glassFor(context)
        provideContent {
            Card(g, openApp(context)) {
                Header(g, "Bolsillos", monthLabel(data.month))
                // Glance admite máximo 10 elementos por columna: cada bolsillo va en su propio bloque.
                data.summary.pockets.take(4).forEach { row ->
                    Column(GlanceModifier.fillMaxWidth().padding(top = 8.dp)) {
                        Row(GlanceModifier.fillMaxWidth()) {
                            Text(row.pocket.name, style = style(13, g.fg, bold = true), modifier = GlanceModifier.defaultWeight(), maxLines = 1)
                            Text(
                                if (row.remaining >= 0) "Quedan ${money(row.remaining)}" else "Excedido ${money(-row.remaining)}",
                                style = style(12, if (row.remaining < 0) g.red else g.sub),
                                maxLines = 1,
                            )
                        }
                        Spacer(GlanceModifier.height(4.dp))
                        Bar(g, row.ratio, if (row.remaining < 0) g.red else Color(row.pocket.color))
                    }
                }
            }
        }
    }
}

class PocketsWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = PocketsWidget()
}

// ---------- 3. Últimos movimientos ----------

class RecentWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val data = loadWidgetSnapshot(context)
        val g = glassFor(context)
        provideContent {
            Card(g, openApp(context)) {
                Header(g, "Últimos movimientos")
                if (data.recent.isEmpty()) {
                    Spacer(GlanceModifier.height(8.dp))
                    Text("Aún no hay gastos", style = style(13, g.sub))
                }
                // Máximo 10 elementos por columna: cada movimiento es una sola fila con margen arriba.
                data.recent.forEach { t ->
                    Row(GlanceModifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(GlanceModifier.size(8.dp).cornerRadius(4.dp).background(Color(t.color))) {}
                        Spacer(GlanceModifier.width(8.dp))
                        Column(GlanceModifier.defaultWeight()) {
                            Text(t.merchant, style = style(13, g.fg, bold = true), maxLines = 1)
                            Text(dayLabel(localDate(t.timestamp)), style = style(11, g.sub), maxLines = 1)
                        }
                        Text(money(t.amount), style = style(13, g.fg, bold = true))
                    }
                }
            }
        }
    }
}

class RecentWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = RecentWidget()
}

// ---------- 4. Agregar gasto ----------

class QuickAddWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val data = loadWidgetSnapshot(context)
        val g = glassFor(context)
        provideContent {
            Column(
                modifier = GlanceModifier.fillMaxSize()
                    .background(ImageProvider(drawGlass(context, LocalSize.current, g, accent = true)), ContentScale.FillBounds).padding(10.dp)
                    .clickable(addExpense(context)),
                verticalAlignment = Alignment.CenterVertically,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("+ Gasto", style = style(18, Color.White, bold = true))
                Text("Hoy ${money(data.todaySpent)}", style = style(11, Color(0xE6FFFFFF)), maxLines = 1)
            }
        }
    }
}

class QuickAddWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = QuickAddWidget()
}

/**
 * Actualiza todos los widgets puestos en la pantalla de inicio.
 *
 * Cada espacio se actualiza según el receptor al que Android lo tiene asignado (eso no cambia),
 * con el widget que le corresponde. No se usa updateAll(), que depende del nombre de la clase
 * guardado por Glance y podía dibujar un widget en el espacio de otro.
 */
suspend fun updateAllWidgets(context: Context) {
    val awm = AppWidgetManager.getInstance(context)
    val glance = GlanceAppWidgetManager(context)
    val widgets: List<Pair<Class<*>, GlanceAppWidget>> = listOf(
        CategoryWidgetReceiver::class.java to CategoryWidget(),
        SummaryWidgetReceiver::class.java to SummaryWidget(),
        PocketsWidgetReceiver::class.java to PocketsWidget(),
        RecentWidgetReceiver::class.java to RecentWidget(),
        QuickAddWidgetReceiver::class.java to QuickAddWidget(),
    )
    for ((receiver, widget) in widgets) {
        for (id in awm.getAppWidgetIds(ComponentName(context, receiver))) {
            runCatching { widget.update(context, glance.getGlanceIdBy(id)) }
        }
    }
}
