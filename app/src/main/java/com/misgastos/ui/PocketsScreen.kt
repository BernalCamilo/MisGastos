package com.misgastos.ui

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.misgastos.data.Pocket
import com.misgastos.data.PocketRow

@Composable
fun PocketsScreen(s: UiState, vm: MainViewModel) {
    var editing by remember { mutableStateOf<PocketRow?>(null) }
    var adding by remember { mutableStateOf(false) }
    val cur = s.current

    LazyColumn(
        contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 120.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Panel {
                LabelValue("Presupuesto del mes", money(cur.budget))
                LabelValue("Gastado (todos los bolsillos)", money(cur.totalSpent))
                Text(
                    (if (cur.pocketsFromMain)
                        "El presupuesto del mes es el del bolsillo por defecto, y lo que gastes en cualquier bolsillo se descuenta de él. "
                    else
                        "El presupuesto del mes es el del bolsillo por defecto. Los demás bolsillos tienen su propio presupuesto, " +
                            "y lo que les sobre al terminar el mes se pierde. ") +
                        "Puedes cambiar esto en Ajustes → Bolsillos. Los cambios que hagas aquí aplican a ${monthLabel(s.month)}.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        items(cur.pockets, key = { it.pocket.id }) { row ->
            Panel {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Dot(row.pocket.color, 12.dp)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(row.pocket.name, fontWeight = FontWeight.SemiBold)
                        if (row.pocket.isDefault) {
                            Text("Bolsillo por defecto", style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    IconButton(onClick = { editing = row }) { Icon(Icons.Filled.Edit, "Editar") }
                }
                LabelValue("Presupuesto", money(row.budget))
                LabelValue("Gastado", money(row.spent))
                LabelValue(
                    if (s.month < java.time.YearMonth.now() && row.remaining >= 0) "Sobró" else "Disponible",
                    money(row.remaining),
                    if (row.remaining < 0) Red else Green,
                )
                ProgressLine(row.ratio, if (row.remaining < 0) Red else Color(row.pocket.color))
            }
        }
        item {
            OutlinedButton(onClick = { adding = true }, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Filled.Add, null)
                Spacer(Modifier.width(6.dp))
                Text("Nuevo bolsillo")
            }
        }
    }

    if (adding) {
        PocketDialog(null, 0, s.month.let(::monthLabel),
            onSave = { name, color, budget, _ -> vm.addPocket(name, color, budget); adding = false },
            onClose = null,
            onDismiss = { adding = false })
    }
    editing?.let { row ->
        PocketDialog(row.pocket, row.budget, monthLabel(s.month),
            onSave = { name, color, budget, forward -> vm.updatePocket(row.pocket, name, color, budget, forward); editing = null },
            onClose = if (row.pocket.isDefault) null else ({ vm.closePocket(row.pocket); editing = null }),
            onDismiss = { editing = null })
    }
}

@Composable
private fun PocketDialog(
    pocket: Pocket?,
    budget: Long,
    monthName: String,
    onSave: (String, Long, Long, Boolean) -> Unit,
    onClose: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    var name by remember { mutableStateOf(pocket?.name ?: "") }
    var color by remember { mutableStateOf(pocket?.color ?: PALETTE[2]) }
    var amount by remember { mutableStateOf(if (pocket != null) budget.toString() else "") }
    var forward by remember { mutableStateOf(true) }
    var confirmClose by remember { mutableStateOf(false) }
    val value = amount.toLongOrNull() ?: 0L

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (pocket == null) "Nuevo bolsillo" else "Editar bolsillo") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("Nombre") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth())
                OutlinedTextField(
                    amount, { amount = digitsOnly(it) },
                    label = { Text("Presupuesto mensual") },
                    supportingText = { Text(if (value > 0) money(value) else "Desde $monthName") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                ColorPicker(color) { color = it }
                if (pocket != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(forward, { forward = it })
                        Text("Aplicar también a los meses siguientes", style = MaterialTheme.typography.bodySmall)
                    }
                    if (!forward) {
                        Text("Solo cambia el presupuesto de $monthName.", style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                if (onClose != null) {
                    TextButton(onClick = { confirmClose = true }) {
                        Text("Eliminar bolsillo desde $monthName", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank(), onClick = { onSave(name.trim(), color, value, forward) }) {
                Text("Guardar")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )

    if (confirmClose && onClose != null) {
        AlertDialog(
            onDismissRequest = { confirmClose = false },
            title = { Text("¿Eliminar \"${pocket?.name}\"?") },
            text = {
                Text("Deja de contar desde $monthName. Los meses anteriores no cambian y los gastos de este mes en adelante pasan al bolsillo por defecto.")
            },
            confirmButton = { TextButton(onClick = onClose) { Text("Eliminar", color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(onClick = { confirmClose = false }) { Text("Cancelar") } },
        )
    }
}
