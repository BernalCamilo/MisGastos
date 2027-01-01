@file:OptIn(ExperimentalMaterial3Api::class)

package com.misgastos.ui

import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.compose.material3.SheetValue
import androidx.compose.material3.SheetState
import androidx.compose.material3.BottomSheetDefaults
import android.app.DatePickerDialog
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.AssistChip
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.saveable.rememberSaveable
import com.misgastos.data.Loan
import com.misgastos.data.Person
import com.misgastos.data.PaymentMethod
import androidx.compose.runtime.mutableStateListOf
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
fun TransactionsScreen(s: UiState, onImportStatement: () -> Unit = {}, onEdit: (Txn) -> Unit) {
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

    LazyColumn(contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 190.dp)) {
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
                    AssistChip(
                        onClick = onImportStatement,
                        label = { Text("Subir extracto") },
                        leadingIcon = { Icon(Icons.Filled.UploadFile, null, Modifier.size(16.dp)) },
                    )
                }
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
                        listOf(Txn.SOURCE_AUTO to "Automático", Txn.SOURCE_MANUAL to "Manual", Txn.SOURCE_STATEMENT to "Extracto")) { fSource = it }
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
                    val mineF = filtered.sumOf { s.mine(it) }
                    val lentF = filtered.sumOf { s.lent[it.id] ?: 0L }
                    LabelValue("Filtrado", money(mineF))
                    LabelValue("Prestado", money(lentF))
                    LabelValue("Total", money(mineF + lentF))
                } else {
                    val lentM = cur.txns.sumOf { s.lent[it.id] ?: 0L }
                    LabelValue("Movimientos", cur.txns.size.toString())
                    LabelValue("Total gastado (todos los bolsillos)", money(cur.totalSpent))
                    cur.pockets.forEach { row ->
                        if (row.spent > 0) LabelValue("· ${row.pocket.name}", money(row.spent))
                    }
                    LabelValue("Prestado", money(lentM))
                    LabelValue("Total con lo prestado", money(cur.totalSpent + lentM))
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
                    Text(money(list.sumOf { s.mine(it) }), style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            items(list, key = { it.id }) { t ->
                val cat = t.categoryId?.let { cats[it] }
                val pocket = (t.pocketId?.let { pockets[it] }) ?: defaultPocket
                val method = t.paymentMethodId?.let { methods[it] }
                Column(Modifier.fillMaxWidth().clickable { onEdit(t) }) {
                    Row(Modifier.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        CategoryBadge(cat?.name ?: "Sin categoría", cat?.color ?: 0xFF6F6E69, 36.dp)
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
                            val lentHere = s.lent[t.id] ?: 0L
                            if (lentHere > 0) {
                                Text(
                                    "Total ${money(t.amount)} · prestado ${money(lentHere)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Amber,
                                )
                            }
                        }
                        Text(money(s.mine(t)), fontWeight = FontWeight.SemiBold)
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

/** Datos con los que se abre un gasto nuevo: la hora y el medio de pago de un aviso que Android ocultó. */
data class Prefill(val timestamp: Long, val methodId: Long?, val hint: String)

/** Crear o editar un gasto. [initial] null = nuevo gasto en [month]. */
@Composable
fun TxnDialog(
    initial: Txn?,
    prefill: Prefill? = null,
    month: YearMonth,
    categories: List<Category>,
    pockets: List<Pocket>,
    methods: List<PaymentMethod>,
    loans: List<Loan>,
    people: List<Person>,
    onCreatePerson: (String, (Long) -> Unit) -> Unit,
    onSave: (Txn, Boolean, List<Loan>) -> Unit,
    onDelete: (Txn) -> Unit,
    onDismiss: () -> Unit,
    onCreateCategory: (String, Long, (Long) -> Unit) -> Unit,
    onCreatePocket: (String, Long, Long, (Long) -> Unit) -> Unit,
    onCreateMethod: (String, Long, String?, (Long) -> Unit) -> Unit,
    pocketRemaining: Map<Long, Long> = emptyMap(),
) {
    var creatingCategory by remember { mutableStateOf(false) }
    var creatingPocket by remember { mutableStateOf(false) }
    var creatingMethod by remember { mutableStateOf(false) }
    var methodId by remember { mutableStateOf(initial?.paymentMethodId ?: prefill?.methodId) }
    val context = LocalContext.current
    val zone = ZoneId.systemDefault()
    var amount by remember { mutableStateOf(initial?.amount?.toString() ?: "") }
    var merchant by remember { mutableStateOf(initial?.merchant ?: "") }
    var note by remember { mutableStateOf(initial?.note ?: "") }
    var timestamp by remember {
        mutableLongStateOf(
            initial?.timestamp ?: prefill?.timestamp ?: if (month == YearMonth.now()) System.currentTimeMillis()
            else month.atDay(1).atTime(12, 0).atZone(zone).toInstant().toEpochMilli()
        )
    }
    var categoryId by remember { mutableStateOf(initial?.categoryId) }
    val activePockets = pockets.filter { Budget.isActive(it, Budget.monthOf(timestamp)) || it.id == initial?.pocketId }
    var pocketId by remember { mutableStateOf(initial?.pocketId ?: pockets.firstOrNull { it.isDefault }?.id) }
    var rememberRule by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val loanDrafts = remember { mutableStateListOf<Loan>().apply { addAll(loans) } }

    val amountValue = amount.toLongOrNull() ?: 0L
    val lentTotal = loanDrafts.sumOf { it.amount }

    // Lo que tiene el formulario ahora; si difiere de como se abrió, hay cambios sin guardar.
    val form = listOf(amount, merchant, note, timestamp, categoryId, pocketId, methodId, rememberRule, loanDrafts.toList())
    val openedWith = remember { form }
    val dirty = form != openedWith
    var confirmDiscard by remember { mutableStateOf(false) }

    // Cierre de la hoja (diseño tipo iOS): se puede bajar; al soltar se cierra si bajó más del 25 %
    // de su altura o si se deslizó rápido hacia abajo. Si no, vuelve a subir. Si hay cambios sin
    // guardar no se cierra: vuelve a subir y pregunta "¿Descartar cambios?".
    val gate = remember { CloseGate() }
    gate.dirty = dirty
    gate.onBlocked = { confirmDiscard = true }
    val sheetState = rememberModalBottomSheetState(
        skipPartiallyExpanded = true,
        confirmValueChange = { it != SheetValue.Hidden || gate.allowClose() },
    )
    gate.state = sheetState
    LaunchedEffect(sheetState) {
        snapshotFlow { sheetState.currentValue to runCatching { sheetState.requireOffset() }.getOrNull() }
            .collect { (v, o) ->
                if (o == null) return@collect
                gate.track(o)
                if (v == SheetValue.Expanded) gate.top = minOf(gate.top, o)
            }
    }
    val canSave = amountValue > 0 && lentTotal <= amountValue
    val amountFocus = remember { FocusRequester() }
    // Al crear un gasto el valor queda listo para escribir.
    LaunchedEffect(Unit) { if (initial == null) runCatching { amountFocus.requestFocus() } }

    fun save() {
        if (!canSave) return
        val base = initial ?: Txn(amount = 0, merchant = "", timestamp = System.currentTimeMillis())
        onSave(
            base.copy(
                amount = amountValue,
                merchant = merchant.trim(),
                // Al crear, el gasto queda con la fecha y hora de hoy; al editar, la que se eligió.
                // (desde un aviso oculto, la hora del aviso).
                timestamp = if (initial == null) prefill?.timestamp ?: System.currentTimeMillis() else timestamp,
                categoryId = categoryId,
                pocketId = pocketId,
                paymentMethodId = methodId,
                note = note.trim(),
            ),
            rememberRule,
            loanDrafts.toList(),
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        // No se mete debajo de la barra de estado (hora, batería).
        modifier = Modifier.statusBarsPadding(),
        containerColor = CardColor,
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
        dragHandle = { BottomSheetDefaults.DragHandle(color = Color.White.copy(alpha = 0.35f)) },
    ) {
        val view = LocalView.current
        SideEffect { gate.view = view }
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp).imePadding(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Encabezado: Cancelar · título · Guardar (para guardar sin bajar).
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onDismiss) { Text("Cancelar", color = MaterialTheme.colorScheme.onSurfaceVariant) }
                Text(
                    if (initial == null) "Nuevo gasto" else "Editar gasto",
                    Modifier.weight(1f), textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
                )
                TextButton(onClick = ::save, enabled = canSave) { Text("Guardar", color = if (canSave) BlueText else Color.Gray) }
            }

            if (initial == null && prefill != null) {
                Text(prefill.hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            // Valor: el campo protagonista, editable y con el teclado numérico.
            Column(
                Modifier.fillMaxWidth()
                    .glass(RoundedCornerShape(22.dp))
                    .border(1.dp, BlueText.copy(alpha = 0.6f), RoundedCornerShape(22.dp))
                    .padding(vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("Valor", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                BasicTextField(
                    value = amount,
                    onValueChange = { amount = digitsOnly(it) },
                    modifier = Modifier.fillMaxWidth().focusRequester(amountFocus),
                    textStyle = TextStyle(
                        color = Color.White, fontSize = 40.sp, fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center, fontFeatureSettings = "tnum",
                    ),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    cursorBrush = SolidColor(BlueText),
                    visualTransformation = MoneyVisualTransformation,
                )
                Text(
                    if (amountValue == 0L) "Escribe el valor" else "Toca para editar",
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            OutlinedTextField(
                value = merchant, onValueChange = { merchant = it },
                label = { Text("Comercio") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
            )

            // La fecha solo se cambia al editar; al crear, el gasto queda con la fecha de hoy.
            if (initial != null) {
                OutlinedButton(onClick = {
                    val d = localDate(timestamp)
                    DatePickerDialog(context, { _, y, m, day ->
                        val time = java.time.Instant.ofEpochMilli(timestamp).atZone(zone).toLocalTime()
                        timestamp = java.time.LocalDate.of(y, m + 1, day).atTime(time).atZone(zone).toInstant().toEpochMilli()
                    }, d.year, d.monthValue - 1, d.dayOfMonth).show()
                }, shape = RoundedCornerShape(16.dp)) { Text("Fecha: ${dateLabel(timestamp)}") }
            }

            SheetLabel("Categoría")
            ChipSelector(
                categories, categories.firstOrNull { it.id == categoryId }, { it.name }, { it.color },
                addLabel = "Nueva", onAdd = { creatingCategory = true },
            ) { categoryId = if (categoryId == it.id) null else it.id }

            SheetLabel("Bolsillo")
            ChipSelector(
                activePockets, activePockets.firstOrNull { it.id == pocketId }, { it.name }, { it.color },
                addLabel = "Nuevo", onAdd = { creatingPocket = true },
            ) { pocketId = it.id }
            val pocket = activePockets.firstOrNull { it.id == pocketId }
            val remaining = pocket?.let { pocketRemaining[it.id] }
            if (pocket != null && remaining != null) {
                Text(
                    if (remaining >= 0) "${pocket.name}: quedan ${money(remaining)} este mes"
                    else "${pocket.name}: excedido por ${money(-remaining)} este mes",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (remaining >= 0) MaterialTheme.colorScheme.onSurfaceVariant else Red,
                )
            }

            SheetLabel("Medio de pago")
            ChipSelector(
                methods, methods.firstOrNull { it.id == methodId }, { it.name }, { it.color },
                addLabel = "Nuevo", onAdd = { creatingMethod = true },
            ) { methodId = if (methodId == it.id) null else it.id }

            Column(
                Modifier.fillMaxWidth().glass(RoundedCornerShape(20.dp)).padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) { LoansSection(amountValue, loanDrafts, people, onCreatePerson) }

            OutlinedTextField(
                value = note, onValueChange = { note = it },
                label = { Text("Nota (opcional)") }, modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
            )

            if (merchant.isNotBlank()) {
                Row(
                    Modifier.fillMaxWidth().glass(RoundedCornerShape(18.dp)).padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Recordar categoría para \"${merchant.trim()}\"", style = MaterialTheme.typography.bodyMedium)
                        Text("Los próximos pagos en ${merchant.trim()} tendrán esta categoría.",
                            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(rememberRule, { rememberRule = it })
                }
            }

            // "Así queda": confirmación antes de guardar, con lo que realmente cuenta como tu gasto.
            if (amountValue > 0) {
                Column(Modifier.fillMaxWidth().glass(RoundedCornerShape(18.dp)).padding(horizontal = 14.dp, vertical = 10.dp)) {
                    Text("Así queda", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            listOfNotNull(
                                categories.firstOrNull { it.id == categoryId }?.name ?: "Sin categoría",
                                pocket?.name,
                                methods.firstOrNull { it.id == methodId }?.name,
                            ).joinToString(" · "),
                            Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium,
                        )
                        Text(money((amountValue - lentTotal).coerceAtLeast(0)), fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            if (initial?.rawText != null) {
                Text("Notificación original: ${initial.rawText}", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            Button(
                onClick = ::save, enabled = canSave,
                modifier = Modifier.fillMaxWidth().height(52.dp),
                shape = RoundedCornerShape(50),
            ) { Text("Guardar gasto", fontWeight = FontWeight.SemiBold) }

            if (initial != null) {
                TextButton(onClick = { confirmDelete = true }, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                    Text("Eliminar gasto", color = MaterialTheme.colorScheme.error)
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }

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

    if (confirmDiscard) {
        AlertDialog(
            onDismissRequest = { confirmDiscard = false },
            title = { Text("¿Descartar cambios?") },
            text = { Text("Hiciste cambios en este gasto que no se han guardado.") },
            confirmButton = { TextButton(onClick = { confirmDiscard = false; onDismiss() }) { Text("Descartar", color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(onClick = { confirmDiscard = false }) { Text("Seguir editando") } },
        )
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


@Composable
private fun SheetLabel(text: String) {
    Text(text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** Muestra "45900" como "$45.900" mientras se escribe, sin cambiar el valor guardado (solo dígitos). */
internal object MoneyVisualTransformation : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val digits = text.text
        if (digits.isEmpty()) return TransformedText(AnnotatedString(""), OffsetMapping.Identity)
        val out = StringBuilder("$")
        val origToTrans = IntArray(digits.length + 1)
        digits.forEachIndexed { i, c ->
            origToTrans[i] = out.length
            if (i > 0 && (digits.length - i) % 3 == 0) {
                out.append('.')
                origToTrans[i] = out.length
            }
            out.append(c)
        }
        origToTrans[digits.length] = out.length
        val transToOrig = IntArray(out.length + 1)
        var o = 0
        for (t in 0..out.length) {
            while (o < digits.length && origToTrans[o + 1] <= t) o++
            transToOrig[t] = if (t >= out.length) digits.length else o
        }
        return TransformedText(AnnotatedString(out.toString()), object : OffsetMapping {
            override fun originalToTransformed(offset: Int) = origToTrans[offset.coerceIn(0, digits.length)]
            override fun transformedToOriginal(offset: Int) = transToOrig[offset.coerceIn(0, out.length)]
        })
    }
}

/**
 * Decide si la hoja del gasto puede cerrarse (ver confirmValueChange). Se consulta al soltar la hoja,
 * al tocar fuera y con el botón atrás.
 */
@OptIn(ExperimentalMaterial3Api::class)
private class CloseGate {
    var state: SheetState? = null
    /** Posición de la hoja abierta (la menor vista), en píxeles desde arriba de la ventana. */
    var top = Float.MAX_VALUE
    /** La vista de la hoja: su alto y densidad se leen al soltar (al componer todavía no está medida). */
    var view: android.view.View? = null
    var dirty = false
    var onBlocked: () -> Unit = {}

    /** Últimas posiciones de la hoja (tiempo, píxeles), para medir la velocidad al soltar. */
    private val samples = ArrayDeque<Pair<Long, Float>>()

    fun track(offset: Float) {
        val now = android.os.SystemClock.uptimeMillis()
        samples.addLast(now to offset)
        while (samples.size > 2 && now - samples.first().first > VELOCITY_WINDOW_MS) samples.removeFirst()
    }

    /** Velocidad hacia abajo al soltar, en dp/s: cuánto bajó la hoja en la última décima de segundo. */
    private fun velocityDp(density: Float): Float {
        val now = android.os.SystemClock.uptimeMillis()
        val recent = samples.filter { now - it.first <= VELOCITY_WINDOW_MS }
        if (recent.size < 2) return 0f
        val dt = (recent.last().first - recent.first().first).coerceAtLeast(1L) / 1000f
        return (recent.last().second - recent.first().second) / dt / density
    }

    fun allowClose(): Boolean {
        val offset = runCatching { state?.requireOffset() }.getOrNull() ?: return true
        val v = view
        val density = v?.resources?.displayMetrics?.density ?: return true
        val height = (v.rootView?.height?.takeIf { it > 0 } ?: v.resources.displayMetrics.heightPixels).toFloat()
        val start = if (top == Float.MAX_VALUE) 0f else top
        val dragged = offset - start
        val close = when {
            // Sin arrastre: tocar fuera o el botón atrás.
            dragged < 12 * density -> true
            // Bajó más del 25 % de la altura de la hoja.
            dragged >= (height - start) * CLOSE_FRACTION -> true
            // Deslizamiento rápido y decidido hacia abajo: mucha velocidad y un recorrido mínimo, para que
            // los movimientos al buscar en el formulario (p. ej. la categoría) no la cierren.
            dragged >= maxOf(MIN_FLING_DP * density, (height - start) * MIN_FLING_FRACTION) &&
                velocityDp(density) >= FLING_DP_PER_S -> true
            else -> false
        }
        if (close && dirty) { onBlocked(); return false }
        return close
    }

    private companion object {
        const val CLOSE_FRACTION = 0.25f
        const val FLING_DP_PER_S = 1800f
        const val MIN_FLING_DP = 96f
        const val MIN_FLING_FRACTION = 0.12f
        const val VELOCITY_WINDOW_MS = 100L
    }
}
