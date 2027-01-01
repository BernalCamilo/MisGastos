package com.misgastos.ui

import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.misgastos.data.AiExport
import java.time.LocalDate

/** Tarjeta al final del Resumen que abre la ventana para enviar los gastos a una IA. */
@Composable
fun AiAdvisorCard(s: UiState) {
    var open by rememberSaveable { mutableStateOf(false) }
    Panel(title = "Asesor financiero con IA") {
        Text(
            "Envía un resumen de tus gastos a Claude o ChatGPT para que te aconseje.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Button(onClick = { open = true }, Modifier.fillMaxWidth()) { Text("Analizar con IA") }
    }
    if (open) AiAdvisorDialog(s) { open = false }
}

@Composable
private fun AiAdvisorDialog(s: UiState, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var months by remember { mutableIntStateOf(3) }
    var includeList by remember { mutableStateOf(true) }
    fun text() = AiExport.build(
        month = s.month,
        months = months,
        includeList = includeList,
        today = LocalDate.now(),
        txns = s.txnsById.values.toList(),
        pockets = s.pockets,
        budgets = s.budgets,
        categories = s.categories,
        methods = s.methods,
        loans = s.loans,
        pocketsFromMain = s.settings.pocketsFromMain,
        accumulated = s.accumulated,
    )
    val options = listOf(1, 3, 6)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Analizar con IA") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Periodo, hasta ${monthLabel(s.month).lowercase()}", style = MaterialTheme.typography.labelLarge)
                ChipSelector(
                    options = options,
                    selected = months,
                    label = { if (it == 1) "Este mes" else "Últimos $it meses" },
                ) { months = it }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Incluir la lista de gastos", Modifier.weight(1f))
                    Spacer(Modifier.width(8.dp))
                    Switch(checked = includeList, onCheckedChange = { includeList = it })
                }
                Text(
                    "No se envían textos de notificaciones, dígitos de tarjetas, notas ni nombres de personas. " +
                        "Tus datos solo salen del teléfono cuando compartes o copias.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val send = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_SUBJECT, "Mis gastos · ${monthLabel(s.month)}")
                    putExtra(Intent.EXTRA_TEXT, text())
                }
                context.startActivity(Intent.createChooser(send, "Analizar con…"))
                onDismiss()
            }) { Text("Compartir") }
        },
        dismissButton = {
            TextButton(onClick = {
                clipboard.setText(AnnotatedString(text()))
                Toast.makeText(context, "Copiado. Pégalo en Claude o ChatGPT.", Toast.LENGTH_SHORT).show()
                onDismiss()
            }) { Text("Copiar") }
        },
    )
}
