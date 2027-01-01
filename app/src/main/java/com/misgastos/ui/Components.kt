package com.misgastos.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AssistChip
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.misgastos.data.Slice
import java.time.YearMonth

@Composable
/** Tarjeta de vidrio (esquinas de 24 dp, concéntricas con la pantalla). */
fun Panel(modifier: Modifier = Modifier, title: String? = null, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier.fillMaxWidth().glass(RoundedCornerShape(20.dp)).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (title != null) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        }
        content()
    }
}

@Composable
/** Selector de mes en forma de pastilla de vidrio: ‹ Noviembre 2026 ›. */
fun MonthSelector(month: YearMonth, onPrev: () -> Unit, onNext: () -> Unit, onToday: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(
            Modifier.glass(RoundedCornerShape(50)).height(44.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onPrev) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Mes anterior") }
            Text(
                monthLabel(month),
                Modifier.clip(RoundedCornerShape(50)).clickable(onClick = onToday).padding(horizontal = 6.dp, vertical = 8.dp),
                style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
            )
            IconButton(onClick = onNext) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Mes siguiente") }
        }
        if (month != YearMonth.now()) {
            Text("Toca el mes para volver al actual", Modifier.padding(top = 4.dp),
                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun LabelValue(label: String, value: String, valueColor: Color = Color.Unspecified) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(12.dp))
        Text(value, fontWeight = FontWeight.Medium, color = valueColor)
    }
}

@Composable
fun ProgressLine(ratio: Float, color: Color, modifier: Modifier = Modifier, height: Dp = 6.dp) {
    Box(
        modifier.fillMaxWidth().height(height).clip(RoundedCornerShape(50))
            .background(MaterialTheme.colorScheme.outline)
    ) {
        Box(
            Modifier.fillMaxWidth(ratio.coerceIn(0f, 1f)).height(height).clip(RoundedCornerShape(50))
                .background(color)
        )
    }
}

@Composable
fun ProgressWithPercent(ratio: Float) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(percent(ratio), style = MaterialTheme.typography.bodySmall, modifier = Modifier.width(56.dp))
        ProgressLine(ratio, statusColor(ratio), Modifier.weight(1f))
    }
}

@Composable
fun Dot(color: Long, size: Dp = 10.dp) {
    Box(Modifier.size(size).clip(CircleShape).background(billColor(color)))
}

@Composable
fun DonutChart(slices: List<Slice>, total: Long, modifier: Modifier = Modifier, diameter: Dp = 210.dp) {
    val track = MaterialTheme.colorScheme.outline
    Box(modifier.size(diameter), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(diameter)) {
            val stroke = 22.dp.toPx()
            val inset = stroke / 2
            val arcSize = Size(size.width - stroke, size.height - stroke)
            val topLeft = Offset(inset, inset)
            if (total <= 0 || slices.isEmpty()) {
                drawArc(track, 0f, 360f, false, topLeft, arcSize, style = Stroke(stroke))
                return@Canvas
            }
            var start = -90f
            val gap = if (slices.size > 1) 1.2f else 0f
            slices.forEach { s ->
                val sweep = 360f * s.amount / total
                drawArc(Color(s.color), start + gap / 2, (sweep - gap).coerceAtLeast(0.5f), false, topLeft, arcSize,
                    style = Stroke(stroke))
                start += sweep
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("$${compact(total)}", fontSize = 30.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
            Text("Total gastado", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun ColorPicker(selected: Long, onSelect: (Long) -> Unit) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(PALETTE) { c ->
            Box(
                Modifier.size(30.dp).clip(CircleShape).background(Color(c))
                    .then(if (c == selected) Modifier.border(3.dp, MaterialTheme.colorScheme.onSurface, CircleShape) else Modifier)
                    .clickable { onSelect(c) }
            )
        }
    }
}

/** Fila horizontal de chips para escoger una opción. */
@Composable
fun <T> ChipSelector(
    options: List<T>,
    selected: T?,
    label: (T) -> String,
    color: ((T) -> Long)? = null,
    addLabel: String? = null,
    onAdd: (() -> Unit)? = null,
    onSelect: (T) -> Unit,
) {
    // Empieza mostrando la opción escogida (con la anterior a la vista), para que no quede oculta.
    val start = options.indexOf(selected).let { if (it < 0) 0 else it + (if (onAdd != null) 1 else 0) - 1 }.coerceAtLeast(0)
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = start)
    LazyRow(state = listState, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        if (onAdd != null) {
            item {
                AssistChip(
                    onClick = onAdd,
                    label = { Text(addLabel ?: "Nuevo") },
                    leadingIcon = { Icon(Icons.Filled.Add, null, Modifier.size(16.dp)) },
                )
            }
        }
        items(options) { o ->
            FilterChip(
                selected = o == selected,
                onClick = { onSelect(o) },
                label = { Text(label(o), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                leadingIcon = color?.let { f -> { Dot(f(o), 8.dp) } },
            )
        }
    }
}

@Composable
fun SectionTitle(text: String) {
    Spacer(Modifier.height(4.dp))
    Text(text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(horizontal = 4.dp))
}
