package com.misgastos.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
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
import com.misgastos.data.LimitRow
import com.misgastos.data.Limits
import com.misgastos.data.PocketRow
import java.time.YearMonth

@Composable
fun DashboardScreen(s: UiState, capture: CaptureUi, onRepairCapture: () -> Unit) {
    val cur = s.current
    val prev = s.previous
    val mainName = cur.main?.pocket?.name ?: "principal"
    LazyColumn(
        contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 190.dp),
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
                            valueColor = if (over) Red else Ink,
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
        val limits = Limits.rows(s.categories, cur.txns, s.lent)
        if (limits.isNotEmpty()) item { LimitsPanel(limits, s.month) }
        item {
            Panel(title = "En qué se te fue") {
                if (cur.slices.isEmpty()) {
                    Text("Sin gastos este mes", Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    // Una sola barra: cada tramo es una categoría, del tamaño de lo que gastaste en ella.
                    Row(Modifier.fillMaxWidth().height(12.dp).clip(RoundedCornerShape(6.dp))) {
                        cur.slices.forEach { sl ->
                            if (sl.amount > 0) Box(Modifier.weight(sl.amount.toFloat()).fillMaxHeight().background(billColor(sl.color)))
                        }
                    }
                    Text(
                        "Total ${money(cur.totalSpent)}" + if (cur.others.any { it.spent > 0 }) " · todos los bolsillos" else "",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                cur.slices.forEach { sl ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CategoryBadge(sl.name, sl.color, 32.dp)
                        Spacer(Modifier.width(12.dp))
                        Text(sl.name, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(money(sl.amount), fontWeight = FontWeight.SemiBold)
                        Text(
                            percent(if (cur.totalSpent > 0) sl.amount.toFloat() / cur.totalSpent else 0f),
                            Modifier.width(56.dp).padding(start = 8.dp),
                            style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.End,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        // Lo que llevas ahorrado (o debiendo) sumando todos los meses. El resto ya está en el billete.
        item {
            Panel {
                LabelValue("Dinero acumulado", money(s.accumulated), if (s.accumulated < 0) Red else Green)
                Text(if (cur.pocketsFromMain) "Suma de todos los meses · incluye todos los bolsillos" else "Suma de todos los meses · bolsillo $mainName",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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

        item { AiAdvisorCard(s) }
    }
}

/**
 * Lo más importante primero, como un billete: cuánto te queda este mes y cuánto puedes gastar por
 * día. Verde (el del billete de $100.000) si vas bien; rojo (el de $10.000) si te pasaste.
 */
@Composable
private fun Hero(cur: com.misgastos.data.MonthSummary, month: YearMonth) {
    val now = YearMonth.now()
    val left = cur.balance
    val bill = if (left < 0) Color(0xFFB23A22) else Brand
    val soft = Color.White.copy(alpha = 0.78f)
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(bill)) {
        // Marca de agua del billete: dos anillos en la esquina.
        androidx.compose.foundation.Canvas(Modifier.matchParentSize()) {
            val c = androidx.compose.ui.geometry.Offset(size.width - 30.dp.toPx(), 26.dp.toPx())
            val st = androidx.compose.ui.graphics.drawscope.Stroke(14.dp.toPx())
            drawCircle(Color.White.copy(alpha = 0.10f), radius = 62.dp.toPx(), center = c, style = st)
            drawCircle(Color.White.copy(alpha = 0.06f), radius = 104.dp.toPx(), center = c, style = st)
        }
        Column(Modifier.fillMaxWidth().padding(20.dp)) {
            Text(
                if (left >= 0) (if (month == now) "Te quedan este mes" else "Te sobró este mes") else "Te pasaste del presupuesto",
                style = MaterialTheme.typography.bodyMedium, color = soft,
            )
            Text(
                money(kotlin.math.abs(left)),
                fontSize = 40.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-1).sp,
                color = Color.White, style = MaterialTheme.typography.displaySmall,
            )
            val detail = when {
                month == now -> {
                    val today = java.time.LocalDate.now()
                    val daysLeft = month.lengthOfMonth() - today.dayOfMonth + 1
                    val dias = if (daysLeft == 1) "día" else "días"
                    if (left > 0) "${money(left / daysLeft)} al día · quedan $daysLeft $dias"
                    else "de ${money(cur.budget)} · quedan $daysLeft $dias"
                }
                month < now -> "de ${money(cur.budget)} · mes cerrado"
                else -> "de ${money(cur.budget)} · mes por empezar"
            }
            Text(detail, style = MaterialTheme.typography.bodySmall, color = soft)
            Spacer(Modifier.height(14.dp))
            Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(Color.White.copy(alpha = 0.22f))) {
                Box(Modifier.fillMaxWidth(cur.ratio.coerceIn(0f, 1f)).fillMaxHeight().background(Color.White))
            }
            Spacer(Modifier.height(6.dp))
            Text("Gastado ${money(cur.spent)} de ${money(cur.budget)}", style = MaterialTheme.typography.labelSmall, color = soft)
        }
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

/**
 * Límites por categoría: una barra por categoría que pasa de verde a ámbar al 80 % y a rojo al 100 %,
 * con lo que queda (o cuánto te pasaste) debajo. Las más cerca de pasarse van primero.
 */
@Composable
private fun LimitsPanel(rows: List<LimitRow>, month: YearMonth) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val finished = month < YearMonth.now()
    Panel(title = "Límites del mes") {
        rows.forEach { r ->
            val color = statusColor(r.ratio)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CategoryBadge(r.category.name, r.category.color, 26.dp)
                    Spacer(Modifier.width(8.dp))
                    Text(r.category.name, Modifier.weight(1f), fontWeight = FontWeight.Medium)
                    Text(
                        "${(r.ratio * 100).toInt()} %",
                        fontWeight = FontWeight.SemiBold,
                        color = if (r.level > 0) color else Color.Unspecified,
                    )
                }
                ProgressLine(r.ratio, color, height = 8.dp)
                Row {
                    Text(
                        when {
                            r.remaining < 0 -> "Te pasaste por ${money(-r.remaining)}"
                            r.remaining == 0L -> "Llegaste al límite"
                            finished -> "Sobró ${money(r.remaining)}"
                            else -> "Quedan ${money(r.remaining)}"
                        },
                        Modifier.weight(1f),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (r.remaining < 0) Red else muted,
                    )
                    Text("${money(r.spent)} de ${money(r.limit)}", style = MaterialTheme.typography.bodySmall, color = muted)
                }
            }
        }
    }
}
