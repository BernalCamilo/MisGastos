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
import com.misgastos.data.PocketRow
import java.time.YearMonth

@Composable
fun DashboardScreen(s: UiState, capture: CaptureUi, onRepairCapture: () -> Unit) {
    val cur = s.current
    val prev = s.previous
    val mainName = cur.main?.pocket?.name ?: "principal"
    LazyColumn(
        contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { CaptureBanner(capture, onRepairCapture) }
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
                Text("Bolsillo $mainName", style = MaterialTheme.typography.bodySmall,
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
                        "Tienen su propio presupuesto: no se descuentan del presupuesto del mes y lo que sobra al terminar el mes se pierde.",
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
