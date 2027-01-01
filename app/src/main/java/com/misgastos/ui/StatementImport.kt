package com.misgastos.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.misgastos.GastosApp
import com.misgastos.data.PaymentMethod
import com.misgastos.statement.CedulaStore
import com.misgastos.statement.Movement
import com.misgastos.statement.PdfOpen
import com.misgastos.statement.PdfText
import com.misgastos.statement.Reconciler
import com.misgastos.statement.Statement
import com.misgastos.statement.StatementChoices
import com.misgastos.statement.StatementImporter
import com.misgastos.statement.StatementParser
import com.misgastos.statement.StatementPreview
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

sealed interface ImportState {
    data object Idle : ImportState
    data object Working : ImportState
    /** [wrong]: la contraseña probada no abrió el PDF. */
    data class NeedPassword(val wrong: Boolean) : ImportState
    data class Message(val title: String, val text: String) : ImportState
    data class Review(val preview: StatementPreview) : ImportState
}

class StatementImportViewModel(private val app: GastosApp) : ViewModel() {
    private val importer = StatementImporter(app.db.dao(), app.repository, app.prefs)
    private val cedula = CedulaStore(app)
    private val _state = MutableStateFlow<ImportState>(ImportState.Idle)
    val state: StateFlow<ImportState> = _state
    private var bytes: ByteArray? = null

    fun hasSavedCedula() = cedula.hasSaved()
    fun forgetCedula() = cedula.clear()

    fun onPicked(uri: Uri) = viewModelScope.launch {
        _state.value = ImportState.Working
        val data = withContext(Dispatchers.IO) {
            runCatching { app.contentResolver.openInputStream(uri)?.use { it.readBytes() } }.getOrNull()
        }
        if (data == null || data.size > MAX_BYTES) {
            _state.value = ImportState.Message("No se pudo leer el archivo", "Escoge el PDF del extracto tal como lo descargaste del banco.")
            return@launch
        }
        bytes = data
        when (val r = open("")) {
            is PdfOpen.Ok -> proceed(r.text)
            PdfOpen.NotPdf -> notPdf()
            PdfOpen.NeedsPassword -> {
                val saved = withContext(Dispatchers.IO) { cedula.get() }
                if (saved == null) { _state.value = ImportState.NeedPassword(wrong = false); return@launch }
                when (val r2 = open(saved)) {
                    is PdfOpen.Ok -> proceed(r2.text)
                    PdfOpen.NeedsPassword -> _state.value = ImportState.NeedPassword(wrong = true)
                    PdfOpen.NotPdf -> notPdf()
                }
            }
        }
    }

    fun submitPassword(pw: String, remember: Boolean) = viewModelScope.launch {
        _state.value = ImportState.Working
        when (val r = open(pw.trim())) {
            is PdfOpen.Ok -> {
                if (remember) withContext(Dispatchers.IO) { cedula.save(pw.trim()) }
                proceed(r.text)
            }
            PdfOpen.NeedsPassword -> _state.value = ImportState.NeedPassword(wrong = true)
            PdfOpen.NotPdf -> notPdf()
        }
    }

    /** Cambia la tarjeta de la app con la que se compara. [methodId] = null crea una nueva. */
    fun changeMethod(st: Statement, methodId: Long?) = viewModelScope.launch {
        _state.value = ImportState.Working
        val id = withContext(Dispatchers.IO) { methodId ?: importer.createMethod(st) }
        _state.value = ImportState.Review(withContext(Dispatchers.IO) { importer.preview(st, id) })
    }

    fun apply(p: StatementPreview, c: StatementChoices) = viewModelScope.launch {
        _state.value = ImportState.Working
        val n = withContext(Dispatchers.IO) { importer.apply(p, c) }
        bytes = null
        _state.value = ImportState.Message(
            "Extracto revisado",
            if (n == 0) "No se cambió nada." else if (n == 1) "Se hizo 1 cambio." else "Se hicieron $n cambios.",
        )
    }

    fun close() { bytes = null; _state.value = ImportState.Idle }

    private suspend fun open(pw: String): PdfOpen =
        withContext(Dispatchers.IO) { PdfText.open(app, bytes ?: ByteArray(0), pw) }

    private suspend fun proceed(text: String) {
        val st = withContext(Dispatchers.Default) { StatementParser.parse(text) }
        if (st == null) {
            bytes = null
            _state.value = ImportState.Message(
                "Todavía no leo este extracto",
                "Por ahora la app lee extractos de tarjeta de crédito de Nu, Banco de Occidente y RappiCard. No se cambió nada.",
            )
            return
        }
        _state.value = ImportState.Review(withContext(Dispatchers.IO) { importer.preview(st, importer.guessMethod(st)) })
    }

    private fun notPdf() {
        bytes = null
        _state.value = ImportState.Message("No se pudo abrir el archivo", "El archivo no es un PDF o está dañado.")
    }

    companion object {
        private const val MAX_BYTES = 20 * 1024 * 1024
        fun factory(app: GastosApp) = viewModelFactory { initializer { StatementImportViewModel(app) } }
    }
}

/** Abre el selector de archivos y muestra las ventanas de la importación. */
@Composable
fun rememberStatementPicker(vm: StatementImportViewModel): () -> Unit {
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let(vm::onPicked) }
    return { launcher.launch(arrayOf("application/pdf")) }
}

@Composable
fun StatementImportDialogs(vm: StatementImportViewModel, methods: List<PaymentMethod>) {
    when (val st = vm.state.collectAsState().value) {
        ImportState.Idle -> Unit
        ImportState.Working -> AlertDialog(
            onDismissRequest = {},
            confirmButton = {},
            text = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(24.dp))
                    Spacer(Modifier.width(16.dp))
                    Text("Leyendo el extracto…")
                }
            },
        )
        is ImportState.NeedPassword -> PasswordDialog(st.wrong, onCancel = vm::close, onSubmit = vm::submitPassword)
        is ImportState.Message -> AlertDialog(
            onDismissRequest = vm::close,
            title = { Text(st.title) },
            text = { Text(st.text) },
            confirmButton = { TextButton(onClick = vm::close) { Text("Listo") } },
        )
        is ImportState.Review -> ReviewDialog(st.preview, methods, vm)
    }
}

@Composable
private fun PasswordDialog(wrong: Boolean, onCancel: () -> Unit, onSubmit: (String, Boolean) -> Unit) {
    var pw by remember { mutableStateOf("") }
    var rememberIt by remember { mutableStateOf(true) }
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text("El extracto tiene contraseña") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Los bancos suelen usar tu número de cédula. Se usa solo para abrir el PDF dentro del teléfono.")
                OutlinedTextField(
                    value = pw,
                    onValueChange = { pw = it },
                    label = { Text("Cédula o contraseña") },
                    singleLine = true,
                    isError = wrong,
                    supportingText = if (wrong) ({ Text("Esa contraseña no abre el archivo.") }) else null,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(Modifier.clickable { rememberIt = !rememberIt }, verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(rememberIt, { rememberIt = it })
                    Text("Recordar en este teléfono")
                }
            }
        },
        confirmButton = { TextButton(onClick = { onSubmit(pw, rememberIt) }, enabled = pw.isNotBlank()) { Text("Abrir") } },
        dismissButton = { TextButton(onClick = onCancel) { Text("Cancelar") } },
    )
}

private val DAY = DateTimeFormatter.ofPattern("d MMM", Locale.forLanguageTag("es-CO"))
private fun day(d: LocalDate) = d.format(DAY).replace(".", "")

@Composable
private fun ReviewDialog(p: StatementPreview, methods: List<PaymentMethod>, vm: StatementImportViewModel) {
    val r = p.result
    val st = p.statement
    var missing by remember(p) { mutableStateOf(r.missing.indices.toSet()) }
    var fees by remember(p) { mutableStateOf(r.missingFees.indices.toSet()) }
    var amounts by remember(p) { mutableStateOf(r.differentAmount.indices.toSet()) }
    var assign by remember(p) { mutableStateOf(r.withoutMethod.indices.toSet()) }
    val count = missing.size + fees.size + amounts.size + assign.size
    val method = methods.firstOrNull { it.id == p.methodId }

    AlertDialog(
        onDismissRequest = vm::close,
        title = { Text("Extracto de ${st.bank.label}") },
        text = {
            LazyColumn(Modifier.heightIn(max = 520.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                item {
                    Text(
                        "Del ${day(st.periodStart)} al ${day(st.periodEnd)} de ${st.periodEnd.year}. " +
                            "${st.expenses.size} gastos por ${money(st.expenses.sumOf { it.amount })}.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                p.importedBefore?.let { at ->
                    item {
                        Text(
                            "Ya subiste este extracto el ${day(LocalDate.ofInstant(Instant.ofEpochMilli(at), ZoneId.systemDefault()))}.",
                            color = MaterialTheme.colorScheme.tertiary,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
                item { MethodPicker(st, method, methods, vm) }
                if (method == null) {
                    item { Text("Escoge la tarjeta para comparar.", style = MaterialTheme.typography.bodySmall) }
                } else if (!r.hasDifferences) {
                    item {
                        Text(
                            "Tu extracto coincide con lo que tienes: ${r.matched.size} gastos. No hay nada que cambiar.",
                            modifier = Modifier.padding(top = 8.dp),
                        )
                    }
                } else {
                    item {
                        Text(
                            "${r.matched.size} gastos coinciden. Revisa las diferencias y deja marcado lo que quieres cambiar.",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                    if (r.missing.isNotEmpty()) {
                        item { Group("Faltan en la app", "Se agregan como gastos de ${method.name}.") }
                        r.missing.forEachIndexed { i, mv ->
                            item { CheckRow(i in missing, { missing = missing.toggle(i) }, mvLabel(mv), money(mv.amount)) }
                        }
                    }
                    if (r.differentAmount.isNotEmpty()) {
                        item { Group("Valor distinto", "Se corrige al valor del extracto.") }
                        r.differentAmount.forEachIndexed { i, (mv, app) ->
                            item {
                                CheckRow(i in amounts, { amounts = amounts.toggle(i) },
                                    "${app.merchant}, ${day(app.date)}", "${money(app.amount)} → ${money(mv.amount)}")
                            }
                        }
                    }
                    if (r.missingFees.isNotEmpty()) {
                        item { Group("Cargos del banco", "Se agregan en la categoría ${StatementImporter.FEE_CATEGORY}.") }
                        r.missingFees.forEachIndexed { i, mv ->
                            item { CheckRow(i in fees, { fees = fees.toggle(i) }, mvLabel(mv), money(mv.amount)) }
                        }
                    }
                    if (r.withoutMethod.isNotEmpty()) {
                        item { Group("Sin medio de pago", "Coinciden con el extracto; se les asigna ${method.name}.") }
                        r.withoutMethod.forEachIndexed { i, (_, app) ->
                            item { CheckRow(i in assign, { assign = assign.toggle(i) }, "${app.merchant}, ${day(app.date)}", money(app.amount)) }
                        }
                    }
                    if (r.notInStatement.isNotEmpty()) {
                        item {
                            Group(
                                "En la app pero no en el extracto",
                                "No se cambian. Pueden ser de otro medio de pago o entrar en el próximo corte.",
                            )
                        }
                        r.notInStatement.forEach { app ->
                            item { InfoRow("${app.merchant}, ${day(app.date)}", money(app.amount)) }
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (method != null && r.hasDifferences && count > 0) {
                TextButton(onClick = { vm.apply(p, StatementChoices(missing, fees, amounts, assign)) }) {
                    Text(if (count == 1) "Aplicar 1 cambio" else "Aplicar $count cambios")
                }
            } else {
                TextButton(onClick = vm::close) { Text("Listo") }
            }
        },
        dismissButton = {
            if (method != null && r.hasDifferences && count > 0) TextButton(onClick = vm::close) { Text("Cancelar") }
        },
    )
}

private fun mvLabel(mv: Movement): String {
    val cuota = if (mv.installments != null && mv.installments > 1) ", ${mv.installment} de ${mv.installments} cuotas" else ""
    return "${Reconciler.prettyMerchant(mv.description)}, ${day(mv.date)}$cuota"
}

private fun Set<Int>.toggle(i: Int) = if (i in this) this - i else this + i

@Composable
private fun MethodPicker(st: Statement, method: PaymentMethod?, methods: List<PaymentMethod>, vm: StatementImportViewModel) {
    var open by remember { mutableStateOf(false) }
    Column(Modifier.padding(top = 8.dp)) {
        Text("Tarjeta en la app", style = MaterialTheme.typography.labelMedium)
        OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth()) {
            Text(method?.name ?: "Escoger…", Modifier.weight(1f))
        }
        DropdownMenu(open, { open = false }) {
            methods.forEach { m ->
                DropdownMenuItem(text = { Text(m.name) }, onClick = { open = false; vm.changeMethod(st, m.id) })
            }
            DropdownMenuItem(
                text = { Text("Crear \"${st.bank.label}\"") },
                onClick = { open = false; vm.changeMethod(st, null) },
            )
        }
    }
}

@Composable
private fun Group(title: String, hint: String) {
    Column(Modifier.padding(top = 12.dp)) {
        Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        Text(hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun CheckRow(checked: Boolean, onToggle: () -> Unit, label: String, value: String) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onToggle), verticalAlignment = Alignment.CenterVertically) {
        Checkbox(checked, { onToggle() })
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(start = 12.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
