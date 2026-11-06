package com.misgastos.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.misgastos.data.PocketRow
import java.time.YearMonth

@Composable
fun DashboardScreen(s: UiState, capture: CaptureUi, onRepairCapture: () -> Unit) {
    val cur = s.current
    val prev = s.previous
    val mainName = cur.main?.pocket?.name ?: "principal"
    LazyColumn(
        contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 120.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { CaptureBanner(capture, onRepairCapture) }
        item { Hero(cur, s.month) }
        // Tarjetas rápidas: el primer bolsillo aparte y lo que te deben.
        val quickPocket = cur.others.firstOrNull()
        if (quickPocket != null || s.owedToMe > 0) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (quickPocket != null) {
                        val over = quickPocket.remaining < 0
                        MiniCard(
                            Modifier.weight(1f),
                            title = quickPocket.pocket.name,
                            caption = if (over) "excedido" else "quedan",
                            value = money(kotlin.math.abs(quickPocket.remaining)),
                            detail = "de ${money(quickPocket.budget)}",
                            valueColor = if (over) Red else Color.White,
                        )
                    }
                    if (s.owedToMe > 0) {
                        val debtors = s.loans.filter { it.paidAt == null }.map { it.personId ?: it.person }.toSet().size
                        MiniCard(
                            Modifier.weight(1f),
                            title = "Te deben",
                            caption = "en total",
                            value = money(s.owedToMe),
                            detail = if (debtors == 1) "1 persona" else "$debtors personas",
                            valueColor = Amber,
                        )
                    }
                }
            }
        }
        item {
            Panel {
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    DonutChart(cur.slices, cur.totalSpent)
                }
                if (cur.slices.isEmpty()) {
                    Text("Sin gastos este mes", Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else if (cur.others.any { it.spent > 0 }) {
                    Text("Incluye todos los bolsillos", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                cur.slices.forEach { sl ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Dot(sl.color)
                        Spacer(Modifier.width(8.dp))
                        Text(sl.name, Modifier.weight(1f))
                        Text(money(sl.amount), fontWeight = FontWeight.Medium)
                        Text(
                            percent(if (cur.totalSpent > 0) sl.amount.toFloat() / cur.totalSpent else 0f),
                            Modifier.width(64.dp).padding(start = 8.dp),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        item {
            Panel(title = "Dinero total") {
                LabelValue("Dinero acumulado", money(s.accumulated), if (s.accumulated < 0) Red else Color.Unspecified)
                LabelValue("Presupuesto del mes", money(cur.budget))
                LabelValue("Gasto del mes", money(cur.spent))
                LabelValue("Balance del mes", money(cur.balance), if (cur.balance < 0) Red else Green)
                ProgressWithPercent(cur.ratio)
                if (s.owedToMe > 0) LabelValue("Te deben (préstamos)", money(s.owedToMe), Amber)
                Text(if (cur.pocketsFromMain) "Incluye todos los bolsillos" else "Bolsillo $mainName",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        if (cur.others.isNotEmpty()) {
            item {
                Panel(title = "Otros bolsillos") {
                    cur.others.forEachIndexed { i, row ->
                        if (i > 0) Spacer(Modifier.height(4.dp))
                        PocketSummary(row, s.month)
                    }
                    Text(
                        if (cur.pocketsFromMain) "Son parte del presupuesto del mes: lo que gastes en ellos también se descuenta arriba."
                        else "Tienen su propio presupuesto: no se descuentan del presupuesto del mes y lo que sobra al terminar el mes se pierde.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        item {
            Panel(title = "Mes anterior · ${monthLabel(prev.month)}") {
                LabelValue("Gastado", money(prev.spent))
                LabelValue("Balance", money(prev.balance), if (prev.balance < 0) Red else Green)
                ProgressWithPercent(prev.ratio)
                prev.others.forEach { row ->
                    LabelValue(
                        row.pocket.name,
                        if (row.remaining >= 0) "Sobró ${money(row.remaining)}" else "Excedido ${money(-row.remaining)}",
                        if (row.remaining < 0) Red else Color.Unspecified,
                    )
                }
            }
        }
    }
}

/** Lo más importante primero: cuánto te queda este mes y cuánto puedes gastar por día. */
@Composable
private fun Hero(cur: com.misgastos.data.MonthSummary, month: YearMonth) {
    val now = YearMonth.now()
    val left = cur.balance
    Column(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp)) {
        Text(
            if (left >= 0) (if (month == now) "Disponible este mes" else "Te sobró este mes") else "Te pasaste del presupuesto",
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            money(kotlin.math.abs(left)),
            fontSize = 42.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-1).sp,
            color = if (left < 0) Red else Color.White,
            style = MaterialTheme.typography.displaySmall,
        )
        val detail = when {
            month == now -> {
                val today = java.time.LocalDate.now()
                val daysLeft = month.lengthOfMonth() - today.dayOfMonth + 1
                val perDay = if (left > 0) left / daysLeft else 0L
                "de ${money(cur.budget)} · quedan $daysLeft ${if (daysLeft == 1) "día" else "días"} · ${money(perDay)}/día"
            }
            month < now -> "de ${money(cur.budget)} · mes cerrado"
            else -> "de ${money(cur.budget)} · mes por empezar"
        }
        Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(10.dp))
        ProgressLine(cur.ratio, statusColor(cur.ratio), height = 8.dp)
    }
}

/**
 * Tarjeta pequeña de vidrio que se lee de arriba hacia abajo con un solo protagonista:
 * título (pequeño) · leyenda (más pequeña) · VALOR (grande) · detalle (pequeño).
 */
@Composable
private fun MiniCard(
    modifier: Modifier,
    title: String,
    caption: String,
    value: String,
    detail: String,
    valueColor: Color,
) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Column(modifier.glass(androidx.compose.foundation.shape.RoundedCornerShape(20.dp)).padding(horizontal = 16.dp, vertical = 14.dp)) {
        Text(title, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = muted, maxLines = 1)
        Spacer(Modifier.height(6.dp))
        Text(caption, fontSize = 11.sp, color = muted, maxLines = 1)
        Text(
            value, fontSize = 26.sp, fontWeight = FontWeight.SemiBold, color = valueColor, maxLines = 1,
            letterSpacing = (-0.5).sp, style = MaterialTheme.typography.headlineSmall,
        )
        Text(detail, fontSize = 12.sp, color = muted, maxLines = 1)
    }
}

@Composable
private fun PocketSummary(row: PocketRow, month: YearMonth) {
    val finished = month < YearMonth.now()
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Dot(row.pocket.color)
            Spacer(Modifier.width(8.dp))
            Text(row.pocket.name, Modifier.weight(1f), fontWeight = FontWeight.Medium)
            Text("${money(row.spent)} / ${money(row.budget)}", style = MaterialTheme.typography.bodySmall)
        }
        ProgressLine(row.ratio, Color(row.pocket.color))
        Text(
            when {
                row.remaining < 0 -> "Excedido por ${money(-row.remaining)}"
                finished -> "Sobró ${money(row.remaining)}"
                else -> "Quedan ${money(row.remaining)}"
            },
            style = MaterialTheme.typography.bodySmall,
            color = if (row.remaining >= 0) MaterialTheme.colorScheme.onSurfaceVariant else Red,
        )
    }
}
