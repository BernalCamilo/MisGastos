package com.misgastos.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.misgastos.data.Loan
import com.misgastos.data.Person
import com.misgastos.data.personKey

// ---------------------------------------------------------------------------------------------
// Personas
// ---------------------------------------------------------------------------------------------

/** Persona con el mismo nombre (ignorando mayúsculas y tildes). */
fun List<Person>.sameName(name: String, except: Long? = null): Person? =
    firstOrNull { it.id != except && personKey(it.name) == personKey(name) }

/**
 * Crear o renombrar una persona. Avisa si el nombre ya existe: al crear se usa la existente y al
 * renombrar las dos personas se unen.
 */
@Composable
fun PersonDialog(
    initial: Person?,
    people: List<Person>,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
) {
    var name by remember { mutableStateOf(initial?.name ?: "") }
    val dup = if (name.isBlank()) null else people.sameName(name, except = initial?.id)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Nueva persona" else "Cambiar nombre") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("Nombre") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth())
                if (dup != null) {
                    Text(
                        if (initial == null) "Ya existe \"${dup.name}\": se usará esa persona."
                        else "Ya existe \"${dup.name}\": las dos se unirán y sus préstamos pasarán a \"${dup.name}\".",
                        style = MaterialTheme.typography.bodySmall,
                        color = Amber,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank(), onClick = { onSave(name.trim()) }) {
                Text(if (dup != null && initial != null) "Unir" else "Guardar")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}

/** Botón que muestra la persona elegida y abre la lista (con "Nueva persona" al final). */
@Composable
private fun PersonPicker(
    selected: Long?,
    people: List<Person>,
    exclude: Set<Long>,
    modifier: Modifier = Modifier,
    onCreate: () -> Unit,
    onSelect: (Person) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth()) {
            Text(
                people.firstOrNull { it.id == selected }?.name ?: "Elegir persona",
                Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Icon(Icons.Filled.ArrowDropDown, null)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            people.filter { it.id !in exclude || it.id == selected }.forEach { p ->
                DropdownMenuItem(text = { Text(p.name) }, onClick = { onSelect(p); open = false })
            }
            DropdownMenuItem(
                text = { Text("Nueva persona", color = MaterialTheme.colorScheme.primary) },
                leadingIcon = { Icon(Icons.Filled.Add, null, tint = MaterialTheme.colorScheme.primary) },
                onClick = { open = false; onCreate() },
            )
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Sección "Préstamos" dentro del diálogo de un gasto
// ---------------------------------------------------------------------------------------------

/**
 * Muestra lo que se prestó de este gasto y "tu parte". [loans] es la lista editable: los cambios se
 * guardan junto con el gasto.
 */
@Composable
fun LoansSection(
    total: Long,
    loans: SnapshotStateList<Loan>,
    people: List<Person>,
    onCreatePerson: (String, (Long) -> Unit) -> Unit,
) {
    var splitting by remember { mutableStateOf(false) }
    val lent = loans.sumOf { it.amount }

    Text("Préstamos", style = MaterialTheme.typography.labelLarge)
    if (loans.isEmpty()) {
        Text(
            "¿Pagaste por otros? Préstales todo o una parte: solo contará como gasto lo tuyo.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    loans.forEachIndexed { i, l ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(people.firstOrNull { it.id == l.personId }?.name ?: l.person, fontWeight = FontWeight.Medium,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    if (l.paidAt != null) "Ya te pagó" else "Te debe",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (l.paidAt != null) Green else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(money(l.amount), fontWeight = FontWeight.Medium)
            IconButton(onClick = { loans.removeAt(i) }) { Icon(Icons.Filled.Close, "Quitar préstamo") }
        }
    }
    if (loans.isNotEmpty()) {
        LabelValue("Tu parte", money((total - lent).coerceAtLeast(0)), if (lent > total) Red else Green)
        if (lent > total) {
            Text("Lo prestado supera el valor del gasto.", style = MaterialTheme.typography.bodySmall, color = Red)
        }
    }
    OutlinedButton(onClick = { splitting = true }, enabled = total - lent > 0) {
        Icon(Icons.Filled.Add, null)
        Spacer(Modifier.width(6.dp))
        Text(if (loans.isEmpty()) "Prestar este gasto" else "Prestar a otra persona")
    }

    if (splitting) {
        SplitDialog(
            base = (total - lent).coerceAtLeast(0),
            people = people,
            alreadyIn = loans.mapNotNull { it.personId }.toSet(),
            onCreatePerson = onCreatePerson,
            onDismiss = { splitting = false },
        ) { parts ->
            val now = System.currentTimeMillis()
            parts.forEach { (p, amount) ->
                loans.add(Loan(txnId = 0, person = p.name, personId = p.id, amount = amount, createdAt = now))
            }
            splitting = false
        }
    }
}

private enum class SplitMode { ALL, EQUAL, MANUAL }

/**
 * Prestar un gasto: todo a una persona, en partes iguales entre N personas (contándote) o con el
 * monto de cada persona escrito a mano.
 */
@Composable
private fun SplitDialog(
    base: Long,
    people: List<Person>,
    alreadyIn: Set<Long>,
    onCreatePerson: (String, (Long) -> Unit) -> Unit,
    onDismiss: () -> Unit,
    onConfirm: (List<Pair<Person, Long>>) -> Unit,
) {
    var mode by rememberSaveable { mutableStateOf(SplitMode.ALL) }
    var count by rememberSaveable { mutableIntStateOf(2) } // personas contándote, en partes iguales
    // Partes que pagas tú (la tuya y, por ejemplo, la de tu pareja). El resto de partes te las deben.
    var myParts by rememberSaveable { mutableIntStateOf(1) }
    // Filas: persona elegida (id) y monto (solo en "a mano").
    val picked = remember { mutableStateListOf<Long?>(null) }
    val amounts = remember { mutableStateListOf("") }
    var creatingFor by remember { mutableStateOf<Int?>(null) }

    fun setRows(n: Int) {
        while (picked.size < n) { picked.add(null); amounts.add("") }
        while (picked.size > n) { picked.removeAt(picked.lastIndex); amounts.removeAt(amounts.lastIndex) }
    }
    fun choose(newMode: SplitMode) {
        mode = newMode
        when (newMode) {
            SplitMode.ALL -> setRows(1)
            SplitMode.EQUAL -> setRows(count - myParts)
            SplitMode.MANUAL -> if (picked.isEmpty()) setRows(1)
        }
    }
    /** Cambia personas y/o partes tuyas manteniendo 1 ≤ partes tuyas ≤ personas - 1. */
    fun setEqual(newCount: Int, newMine: Int) {
        count = newCount.coerceIn(2, 20)
        myParts = newMine.coerceIn(1, count - 1)
        setRows(count - myParts)
    }

    val each = when (mode) {
        SplitMode.ALL -> base
        SplitMode.EQUAL -> base / count
        SplitMode.MANUAL -> 0L
    }
    val parts: List<Pair<Person?, Long>> = picked.mapIndexed { i, id ->
        people.firstOrNull { it.id == id } to if (mode == SplitMode.MANUAL) (amounts[i].toLongOrNull() ?: 0L) else each
    }
    val totalLent = parts.sumOf { it.second }
    val ids = picked.filterNotNull()
    val valid = parts.isNotEmpty() && parts.all { it.first != null && it.second > 0 } &&
        totalLent <= base && ids.size == ids.toSet().size

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Prestar") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Valor: ${money(base)}", style = MaterialTheme.typography.bodyMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(mode == SplitMode.ALL, { choose(SplitMode.ALL) }, label = { Text("Todo") })
                    FilterChip(mode == SplitMode.EQUAL, { choose(SplitMode.EQUAL) }, label = { Text("Partes iguales") })
                    FilterChip(mode == SplitMode.MANUAL, { choose(SplitMode.MANUAL) }, label = { Text("A mano") })
                }

                when (mode) {
                    SplitMode.ALL -> Text(
                        "Le prestas todo (${money(base)}) a una persona. Tu parte: $0.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    SplitMode.EQUAL -> {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Personas (contándote)", Modifier.weight(1f))
                            TextButton(onClick = { setEqual(count - 1, myParts) }) { Text("−") }
                            Text("$count", fontWeight = FontWeight.SemiBold)
                            TextButton(onClick = { setEqual(count + 1, myParts) }) { Text("+") }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("Partes que pagas tú")
                                Text("Ej. la tuya y la de tu pareja = 2", style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            TextButton(onClick = { setEqual(count, myParts - 1) }) { Text("−") }
                            Text("$myParts", fontWeight = FontWeight.SemiBold)
                            TextButton(onClick = { setEqual(count, myParts + 1) }) { Text("+") }
                        }
                        val debtors = count - myParts
                        Text(
                            "Cada parte: ${money(each)} · Tu parte: ${money(base - each * debtors)} · " +
                                "Te ${if (debtors == 1) "debe" else "deben"}: ${money(each * debtors)} " +
                                "($debtors ${if (debtors == 1) "persona" else "personas"})",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    SplitMode.MANUAL -> Text(
                        "Te deben ${money(totalLent)} · Tu parte: ${money((base - totalLent).coerceAtLeast(0))}",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (totalLent > base) Red else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                picked.forEachIndexed { i, id ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        PersonPicker(
                            selected = id,
                            people = people,
                            exclude = alreadyIn + picked.filterNotNull().toSet(),
                            modifier = Modifier.weight(1f),
                            onCreate = { creatingFor = i },
                        ) { picked[i] = it.id }
                        if (mode == SplitMode.MANUAL) {
                            Spacer(Modifier.width(8.dp))
                            OutlinedTextField(
                                value = amounts[i], onValueChange = { amounts[i] = digitsOnly(it) },
                                label = { Text("Monto") }, singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.weight(0.8f),
                            )
                            IconButton(onClick = { picked.removeAt(i); amounts.removeAt(i) }, enabled = picked.size > 1) {
                                Icon(Icons.Filled.Close, "Quitar")
                            }
                        }
                    }
                }
                if (mode == SplitMode.MANUAL) {
                    TextButton(onClick = { picked.add(null); amounts.add("") }) { Text("+ Otra persona") }
                }
                if (ids.size != ids.toSet().size) {
                    Text("Elegiste la misma persona dos veces.", style = MaterialTheme.typography.bodySmall, color = Red)
                }
            }
        },
        confirmButton = {
            TextButton(enabled = valid, onClick = { onConfirm(parts.map { it.first!! to it.second }) }) { Text("Agregar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )

    creatingFor?.let { row ->
        PersonDialog(null, people, onDismiss = { creatingFor = null }) { name ->
            onCreatePerson(name) { id -> if (row < picked.size) picked[row] = id }
            creatingFor = null
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Vista "Me deben"
// ---------------------------------------------------------------------------------------------

@Composable
fun LoansScreen(s: UiState, vm: MainViewModel) {
    var showHistory by rememberSaveable { mutableStateOf(false) }
    var editingPerson by remember { mutableStateOf<Person?>(null) }
    var creatingPerson by remember { mutableStateOf(false) }
    var cannotDelete by remember { mutableStateOf<Person?>(null) }

    val nameOf = s.people.associate { it.id to it.name }
    fun personName(l: Loan) = l.personId?.let(nameOf::get) ?: l.person.trim()
    fun group(l: Loan): Any = l.personId ?: personKey(l.person)

    val pending = s.loans.filter { it.paidAt == null }
    val paid = s.loans.filter { it.paidAt != null }.sortedByDescending { it.paidAt }
    val byPerson = pending.groupBy(::group).values.sortedByDescending { list -> list.sumOf { it.amount } }
    val pendingByPersonId = pending.filter { it.personId != null }.groupBy { it.personId!! }
        .mapValues { e -> e.value.sumOf { it.amount } }

    LazyColumn(
        contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 120.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Panel {
                LabelValue("Te deben en total", money(pending.sumOf { it.amount }))
                LabelValue("Personas", byPerson.size.toString())
                if (pending.isEmpty()) {
                    Text(
                        "Nadie te debe. Para registrar un préstamo, abre un gasto en Movimientos y toca \"Prestar este gasto\".",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        items(byPerson, key = { "g" + group(it.first()) }) { list ->
            Panel {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(personName(list.first()), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Text(money(list.sumOf { it.amount }), color = Amber, fontWeight = FontWeight.SemiBold)
                    }
                    if (list.size > 1) {
                        OutlinedButton(onClick = { vm.setLoansPaid(list.map { it.id }, true) }) { Text("Pagó todo") }
                    }
                }
                list.forEach { l ->
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    LoanRow(l, s) { TextButton(onClick = { vm.setLoansPaid(listOf(l.id), true) }) { Text("Pagó") } }
                }
            }
        }

        // Personas: crear, renombrar (o unir duplicados) y borrar.
        item {
            Panel(title = "Personas") {
                if (s.people.isEmpty()) {
                    Text("Aún no hay personas. Se crean aquí o al prestar un gasto.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                s.people.forEach { p ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(p.name, fontWeight = FontWeight.Medium)
                            val owes = pendingByPersonId[p.id] ?: 0L
                            Text(if (owes > 0) "Te debe ${money(owes)}" else "Al día",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (owes > 0) Amber else MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        IconButton(onClick = { editingPerson = p }) { Icon(Icons.Filled.Edit, "Cambiar nombre") }
                        IconButton(onClick = { vm.deletePerson(p) { ok -> if (!ok) cannotDelete = p } }) {
                            Icon(Icons.Filled.Delete, "Eliminar")
                        }
                    }
                }
                OutlinedButton(onClick = { creatingPerson = true }) {
                    Icon(Icons.Filled.Add, null)
                    Spacer(Modifier.width(6.dp))
                    Text("Nueva persona")
                }
                Text(
                    "¿Tienes la misma persona dos veces (ej. \"juli\" y \"Julián\")? Cámbiale el nombre a una por el de la otra y se unen.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        if (paid.isNotEmpty()) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Historial de pagados", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold)
                    TextButton(onClick = { showHistory = !showHistory }) {
                        Text(if (showHistory) "Ocultar" else "Ver (${paid.size})")
                    }
                }
            }
            if (showHistory) {
                items(paid, key = { "p${it.id}" }) { l ->
                    Panel {
                        Text(personName(l), fontWeight = FontWeight.SemiBold)
                        LoanRow(l, s) { TextButton(onClick = { vm.setLoansPaid(listOf(l.id), false) }) { Text("Deshacer") } }
                        Text("Pagado ${dateLabel(l.paidAt!!)}", style = MaterialTheme.typography.bodySmall, color = Green)
                    }
                }
            }
        }
    }

    if (creatingPerson) {
        PersonDialog(null, s.people, onDismiss = { creatingPerson = false }) { name ->
            vm.createPerson(name) {}
            creatingPerson = false
        }
    }
    editingPerson?.let { p ->
        PersonDialog(p, s.people, onDismiss = { editingPerson = null }) { name ->
            vm.renamePerson(p, name)
            editingPerson = null
        }
    }
    cannotDelete?.let { p ->
        AlertDialog(
            onDismissRequest = { cannotDelete = null },
            title = { Text("No se puede eliminar") },
            text = { Text("${p.name} tiene préstamos registrados. Si es un duplicado, cámbiale el nombre por el de la otra persona para unirlas.") },
            confirmButton = { TextButton(onClick = { cannotDelete = null }) { Text("Entendido") } },
        )
    }
}

@Composable
private fun LoanRow(l: Loan, s: UiState, action: @Composable () -> Unit) {
    val t = s.txnsById[l.txnId]
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(t?.merchant?.ifBlank { null } ?: "Gasto", maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                listOfNotNull(t?.let { dateLabel(it.timestamp) }, t?.let { "total ${money(it.amount)}" }).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(money(l.amount), fontWeight = FontWeight.Medium)
        action()
    }
}
