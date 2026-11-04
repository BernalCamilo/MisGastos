package com.misgastos.ui

import android.app.DatePickerDialog
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AssistChip
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.saveable.rememberSaveable
import com.misgastos.data.PaymentMethod
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.misgastos.data.Budget
import com.misgastos.data.Category
import com.misgastos.data.Pocket
import com.misgastos.data.Txn
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId

private const val NONE = -1L

@Composable
fun TransactionsScreen(s: UiState, onEdit: (Txn) -> Unit) {
    val cur = s.current
    val cats = s.categories.associateBy { it.id }
    val pockets = s.pockets.associateBy { it.id }
    val methods = s.methods.associateBy { it.id }
    val defaultPocket = s.pockets.firstOrNull { it.isDefault }

    // Filtros (NONE = "sin asignar")
    var query by rememberSaveable { mutableStateOf("") }
    var fCategory by rememberSaveable { mutableStateOf<Long?>(null) }
    var fPocket by rememberSaveable { mutableStateOf<Long?>(null) }
    var fMethod by rememberSaveable { mutableStateOf<Long?>(null) }
    var fSource by rememberSaveable { mutableStateOf<String?>(null) }
    val anyFilter = query.isNotBlank() || fCategory != null || fPocket != null || fMethod != null || fSource != null

    val filtered = cur.txns.filter { t ->
        (query.isBlank() || t.merchant.contains(query.trim(), true) || t.note.contains(query.trim(), true)) &&
            (fCategory == null || (t.categoryId ?: NONE) == fCategory) &&
            (fPocket == null || (t.pocketId ?: defaultPocket?.id) == fPocket) &&
            (fMethod == null || (t.paymentMethodId ?: NONE) == fMethod) &&
            (fSource == null || t.source == fSource)
    }
    val byDay = filtered.groupBy { localDate(it.timestamp) }

    LazyColumn(contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 96.dp)) {
        item {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Buscar comercio o nota") },
                leadingIcon = { Icon(Icons.Filled.Search, null) },
                trailingIcon = {
                    if (query.isNotEmpty()) IconButton(onClick = { query = "" }) { Icon(Icons.Filled.Close, "Borrar") }
                },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        item {
            LazyRow(Modifier.padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                item {
                    FilterMenu("Categoría", fCategory,
                        listOf(NONE to "Sin categoría") + s.categories.map { it.id to it.name }) { fCategory = it }
                }
                item {
                    FilterMenu("Bolsillo", fPocket, cur.pockets.map { it.pocket.id to it.pocket.name }) { fPocket = it }
                }
                item {
                    FilterMenu("Medio de pago", fMethod,
                        listOf(NONE to "Sin medio de pago") + s.methods.map { it.id to it.name }) { fMethod = it }
                }
                item {
                    FilterMenu("Origen", fSource,
                        listOf(Txn.SOURCE_AUTO to "Automático", Txn.SOURCE_MANUAL to "Manual")) { fSource = it }
                }
                if (anyFilter) {
                    item {
                        AssistChip(
                            onClick = { query = ""; fCategory = null; fPocket = null; fMethod = null; fSource = null },
                            label = { Text("Limpiar") },
                            leadingIcon = { Icon(Icons.Filled.Close, null, Modifier.size(16.dp)) },
                        )
                    }
                }
            }
        }
        item {
            Panel {
                if (anyFilter) {
                    LabelValue("Resultados", "${filtered.size} de ${cur.txns.size}")
                    LabelValue("Total filtrado", money(filtered.sumOf { it.amount }))
                } else {
                    LabelValue("Movimientos", cur.txns.size.toString())
                    LabelValue("Total gastado (todos los bolsillos)", money(cur.totalSpent))
                    cur.pockets.forEach { row ->
                        if (row.spent > 0) LabelValue("· ${row.pocket.name}", money(row.spent))
                    }
                }
                if (cur.txns.isNotEmpty()) {
                    Text(
                        "Toca un gasto para editarlo: valor, fecha, categoría, bolsillo o medio de pago.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        if (filtered.isEmpty()) {
            item {
                Text(
                    if (anyFilter) "Ningún gasto coincide con los filtros."
                    else "No hay gastos en ${monthLabel(s.month)}. Usa + para agregar uno o activa la captura automática en Ajustes.",
                    Modifier.padding(vertical = 24.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        byDay.forEach { (day, list) ->
            item(key = day.toString()) {
                Row(Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 6.dp)) {
                    Text(dayLabel(day), Modifier.weight(1f), style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(money(list.sumOf { it.amount }), style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            items(list, key = { it.id }) { t ->
                val cat = t.categoryId?.let { cats[it] }
                val pocket = (t.pocketId?.let { pockets[it] }) ?: defaultPocket
                val method = t.paymentMethodId?.let { methods[it] }
                Column(Modifier.fillMaxWidth().clickable { onEdit(t) }) {
                    Row(Modifier.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Dot(cat?.color ?: 0xFF6F6E69, 12.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(t.merchant.ifBlank { "Sin comercio" }, fontWeight = FontWeight.Medium,
                                maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                listOfNotNull(
                                    cat?.name ?: "Sin categoría",
                                    pocket?.name,
                                    method?.name,
                                    if (t.source == Txn.SOURCE_AUTO) "auto" else null,
                                ).joinToString(" · "),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                            )
                        }
                        Text(money(t.amount), fontWeight = FontWeight.SemiBold)
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
            }
        }
    }
}

/** Chip de filtro que abre un menú con "Todos" + las opciones. */
@Composable
private fun <K> FilterMenu(label: String, selected: K?, options: List<Pair<K, String>>, onSelect: (K?) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        FilterChip(
            selected = selected != null,
            onClick = { open = true },
            label = { Text(options.firstOrNull { it.first == selected }?.second ?: label, maxLines = 1) },
            trailingIcon = { Icon(Icons.Filled.ArrowDropDown, null, Modifier.size(18.dp)) },
        )
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(text = { Text("Todos") }, onClick = { onSelect(null); open = false })
            options.forEach { (k, name) ->
                DropdownMenuItem(text = { Text(name) }, onClick = { onSelect(k); open = false })
            }
        }
    }
}

/** Crear o editar un gasto. [initial] null = nuevo gasto en [month]. */
@Composable
fun TxnDialog(
    initial: Txn?,
    month: YearMonth,
    categories: List<Category>,
    pockets: List<Pocket>,
    methods: List<PaymentMethod>,
    onSave: (Txn, Boolean) -> Unit,
    onDelete: (Txn) -> Unit,
    onDismiss: () -> Unit,
    onCreateCategory: (String, Long, (Long) -> Unit) -> Unit,
    onCreatePocket: (String, Long, Long, (Long) -> Unit) -> Unit,
    onCreateMethod: (String, Long, String?, (Long) -> Unit) -> Unit,
) {
    var creatingCategory by remember { mutableStateOf(false) }
    var creatingPocket by remember { mutableStateOf(false) }
    var creatingMethod by remember { mutableStateOf(false) }
    var methodId by remember { mutableStateOf(initial?.paymentMethodId) }
    val context = LocalContext.current
    val zone = ZoneId.systemDefault()
    var amount by remember { mutableStateOf(initial?.amount?.toString() ?: "") }
    var merchant by remember { mutableStateOf(initial?.merchant ?: "") }
    var note by remember { mutableStateOf(initial?.note ?: "") }
    var timestamp by remember {
        mutableLongStateOf(
            initial?.timestamp ?: if (month == YearMonth.now()) System.currentTimeMillis()
            else month.atDay(1).atTime(12, 0).atZone(zone).toInstant().toEpochMilli()
        )
    }
    var categoryId by remember { mutableStateOf(initial?.categoryId) }
    val activePockets = pockets.filter { Budget.isActive(it, Budget.monthOf(timestamp)) || it.id == initial?.pocketId }
    var pocketId by remember { mutableStateOf(initial?.pocketId ?: pockets.firstOrNull { it.isDefault }?.id) }
    var rememberRule by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    val amountValue = amount.toLongOrNull() ?: 0L

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Nuevo gasto" else "Editar gasto") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = amount,
                    onValueChange = { amount = digitsOnly(it) },
                    label = { Text("Valor") },
                    supportingText = { if (amountValue > 0) Text(money(amountValue)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = merchant,
                    onValueChange = { merchant = it },
                    label = { Text("Comercio") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedButton(onClick = {
                    val d = localDate(timestamp)
                    DatePickerDialog(context, { _, y, m, day ->
                        val time = if (initial != null) java.time.Instant.ofEpochMilli(timestamp).atZone(zone).toLocalTime()
                        else LocalTime.now()
                        timestamp = java.time.LocalDate.of(y, m + 1, day).atTime(time).atZone(zone).toInstant().toEpochMilli()
                    }, d.year, d.monthValue - 1, d.dayOfMonth).show()
                }) { Text("Fecha: ${dateLabel(timestamp)}") }

                Text("Categoría", style = MaterialTheme.typography.labelLarge)
                ChipSelector(
                    categories, categories.firstOrNull { it.id == categoryId }, { it.name }, { it.color },
                    addLabel = "Nueva", onAdd = { creatingCategory = true },
                ) {
                    categoryId = if (categoryId == it.id) null else it.id
                }
                Text("Bolsillo", style = MaterialTheme.typography.labelLarge)
                ChipSelector(
                    activePockets, activePockets.firstOrNull { it.id == pocketId }, { it.name }, { it.color },
                    addLabel = "Nuevo", onAdd = { creatingPocket = true },
                ) {
                    pocketId = it.id
                }
                Text("Medio de pago", style = MaterialTheme.typography.labelLarge)
                ChipSelector(
                    methods, methods.firstOrNull { it.id == methodId }, { it.name }, { it.color },
                    addLabel = "Nuevo", onAdd = { creatingMethod = true },
                ) {
                    methodId = if (methodId == it.id) null else it.id
                }
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Nota (opcional)") },
                    modifier = Modifier.fillMaxWidth(),
                )
                if (merchant.isNotBlank()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = rememberRule, onCheckedChange = { rememberRule = it })
                        Text("Recordar categoría y bolsillo para \"${merchant.trim()}\"",
                            style = MaterialTheme.typography.bodySmall)
                    }
                }
                if (initial?.rawText != null) {
                    Text("Notificación original: ${initial.rawText}", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (initial != null) {
                    TextButton(onClick = { confirmDelete = true }) {
                        Text("Eliminar gasto", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = amountValue > 0, onClick = {
                val base = initial ?: Txn(amount = 0, merchant = "", timestamp = timestamp)
                onSave(
                    base.copy(
                        amount = amountValue,
                        merchant = merchant.trim(),
                        timestamp = timestamp,
                        categoryId = categoryId,
                        pocketId = pocketId,
                        paymentMethodId = methodId,
                        note = note.trim(),
                    ),
                    rememberRule,
                )
            }) { Text("Guardar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )

    if (creatingCategory) {
        QuickCreateDialog("Nueva categoría", withBudget = false, onDismiss = { creatingCategory = false }) { name, color, _ ->
            onCreateCategory(name, color) { id -> categoryId = id }
            creatingCategory = false
        }
    }
    if (creatingPocket) {
        QuickCreateDialog("Nuevo bolsillo", withBudget = true, onDismiss = { creatingPocket = false }) { name, color, budget ->
            onCreatePocket(name, color, budget) { id -> pocketId = id }
            creatingPocket = false
        }
    }
    if (creatingMethod) {
        PaymentMethodDialog(null, onDelete = null, onDismiss = { creatingMethod = false }) { name, color, last4 ->
            onCreateMethod(name, color, last4) { id -> methodId = id }
            creatingMethod = false
        }
    }

    if (confirmDelete && initial != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("¿Eliminar este gasto?") },
            text = { Text("${money(initial.amount)} en ${initial.merchant.ifBlank { "sin comercio" }}") },
            confirmButton = { TextButton(onClick = { onDelete(initial) }) { Text("Eliminar", color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancelar") } },
        )
    }
}

/** Diálogo corto para crear una categoría o un bolsillo sin salir del gasto. */
@Composable
fun QuickCreateDialog(
    title: String,
    withBudget: Boolean,
    onDismiss: () -> Unit,
    onCreate: (name: String, color: Long, budget: Long) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var color by remember { mutableStateOf(PALETTE.random()) }
    var amount by remember { mutableStateOf("") }
    val value = amount.toLongOrNull() ?: 0L
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("Nombre") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth())
                if (withBudget) {
                    OutlinedTextField(
                        amount, { amount = digitsOnly(it) },
                        label = { Text("Presupuesto mensual") },
                        supportingText = { Text(if (value > 0) money(value) else "Va aparte del presupuesto del mes") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                ColorPicker(color) { color = it }
            }
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank(), onClick = { onCreate(name.trim(), color, value) }) { Text("Crear") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}

/** Crear o editar un medio de pago (efectivo, tarjeta, Nequi…). */
@Composable
fun PaymentMethodDialog(
    initial: PaymentMethod?,
    onDelete: (() -> Unit)?,
    onDismiss: () -> Unit,
    onSave: (name: String, color: Long, last4: String?) -> Unit,
) {
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var color by remember { mutableStateOf(initial?.color ?: PALETTE.random()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Nuevo medio de pago" else "Editar medio de pago") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("Nombre (ej. RappiCard, Efectivo, Nequi)") },
                    singleLine = true, modifier = Modifier.fillMaxWidth())
                ColorPicker(color) { color = it }
                if (onDelete != null) {
                    TextButton(onClick = onDelete) { Text("Eliminar medio de pago", color = MaterialTheme.colorScheme.error) }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank(),
                onClick = { onSave(name.trim(), color, initial?.last4) },
            ) { Text("Guardar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}
