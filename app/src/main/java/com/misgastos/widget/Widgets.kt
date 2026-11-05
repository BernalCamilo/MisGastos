package com.misgastos.widget

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.action.Action
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.LinearProgressIndicator
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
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
import com.misgastos.ui.Green
import com.misgastos.ui.MainActivity
import com.misgastos.ui.Red
import com.misgastos.ui.dayLabel
import com.misgastos.ui.localDate
import com.misgastos.ui.money
import com.misgastos.ui.monthLabel
import com.misgastos.ui.percent
import com.misgastos.ui.statusColor

// ---------- Estilo común (oscuro, como la app) ----------

private val BG = Color(0xFF1E1E1E)
private val FG = Color(0xFFE6E6E5)
private val SUB = Color(0xFF9B9A97)
private val TRACK = Color(0xFF3A3A3A)
private val BLUE = Color(0xFF2383E2)

private fun style(size: Int, color: Color = FG, bold: Boolean = false) = TextStyle(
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

@Composable
private fun Card(action: Action, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = GlanceModifier.fillMaxSize().background(BG).cornerRadius(20.dp).padding(14.dp).clickable(action),
        content = content,
    )
}

@Composable
private fun Bar(ratio: Float, color: Color) {
    LinearProgressIndicator(
        progress = ratio.coerceIn(0f, 1f),
        modifier = GlanceModifier.fillMaxWidth().height(6.dp),
        color = ColorProvider(color),
        backgroundColor = ColorProvider(TRACK),
    )
}

@Composable
private fun Header(title: String, right: String? = null) {
    Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = style(13, SUB, bold = true), modifier = GlanceModifier.defaultWeight(), maxLines = 1)
        if (right != null) Text(right, style = style(12, SUB))
    }
}

// ---------- 1. Resumen del mes ----------

class SummaryWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val data = loadWidgetSnapshot(context)
        provideContent {
            val s = data.summary
            Card(openApp(context)) {
                Header(monthLabel(data.month), percent(s.ratio))
                Spacer(GlanceModifier.height(6.dp))
                Text("Gastado", style = style(12, SUB))
                Text(money(s.spent), style = style(24, bold = true), maxLines = 1)
                Text("de ${money(s.budget)}", style = style(12, SUB), maxLines = 1)
                Spacer(GlanceModifier.height(8.dp))
                Bar(s.ratio, statusColor(s.ratio))
                Spacer(GlanceModifier.height(8.dp))
                Row(GlanceModifier.fillMaxWidth()) {
                    Text("Balance", style = style(13, SUB), modifier = GlanceModifier.defaultWeight())
                    Text(money(s.balance), style = style(13, if (s.balance < 0) Red else Green, bold = true))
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
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val data = loadWidgetSnapshot(context)
        provideContent {
            Card(openApp(context)) {
                Header("Bolsillos", monthLabel(data.month))
                data.summary.pockets.take(4).forEach { row ->
                    Spacer(GlanceModifier.height(8.dp))
                    Row(GlanceModifier.fillMaxWidth()) {
                        Text(row.pocket.name, style = style(13, bold = true), modifier = GlanceModifier.defaultWeight(), maxLines = 1)
                        Text(
                            if (row.remaining >= 0) "Quedan ${money(row.remaining)}" else "Excedido ${money(-row.remaining)}",
                            style = style(12, if (row.remaining < 0) Red else SUB),
                            maxLines = 1,
                        )
                    }
                    Spacer(GlanceModifier.height(4.dp))
                    Bar(row.ratio, Color(row.pocket.color))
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
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val data = loadWidgetSnapshot(context)
        provideContent {
            Card(openApp(context)) {
                Header("Últimos movimientos")
                if (data.recent.isEmpty()) {
                    Spacer(GlanceModifier.height(8.dp))
                    Text("Aún no hay gastos", style = style(13, SUB))
                }
                data.recent.forEach { t ->
                    Spacer(GlanceModifier.height(8.dp))
                    Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Box(GlanceModifier.size(8.dp).cornerRadius(4.dp).background(Color(t.color))) {}
                        Spacer(GlanceModifier.width(8.dp))
                        Column(GlanceModifier.defaultWeight()) {
                            Text(t.merchant, style = style(13, bold = true), maxLines = 1)
                            Text(dayLabel(localDate(t.timestamp)), style = style(11, SUB), maxLines = 1)
                        }
                        Text(money(t.amount), style = style(13, bold = true))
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
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val data = loadWidgetSnapshot(context)
        provideContent {
            Column(
                modifier = GlanceModifier.fillMaxSize().background(BLUE).cornerRadius(20.dp).padding(10.dp)
                    .clickable(addExpense(context)),
                verticalAlignment = Alignment.CenterVertically,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("+ Gasto", style = style(18, Color.White, bold = true))
                Text("Hoy ${money(data.todaySpent)}", style = style(11, Color(0xFFDCEBFB)), maxLines = 1)
            }
        }
    }
}

class QuickAddWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = QuickAddWidget()
}

/** Actualiza todos los widgets puestos en la pantalla de inicio. */
suspend fun updateAllWidgets(context: Context) {
    SummaryWidget().updateAll(context)
    PocketsWidget().updateAll(context)
    RecentWidget().updateAll(context)
    QuickAddWidget().updateAll(context)
    CategoryWidget().updateAll(context)
}
