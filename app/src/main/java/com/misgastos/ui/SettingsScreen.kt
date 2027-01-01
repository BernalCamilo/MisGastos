package com.misgastos.ui

import android.content.Context
import android.Manifest
import android.content.Intent
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import android.provider.Settings as AndroidSettings
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AssistChip
import com.misgastos.statement.CedulaStore
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.misgastos.data.Category
import com.misgastos.data.PaymentMethod
import com.misgastos.notif.LimitNotifier
import com.misgastos.notif.PaymentParser

fun hasNotificationAccess(context: Context): Boolean =
    NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)

@Composable
fun SettingsScreen(s: UiState, vm: MainViewModel, capture: CaptureUi) {
    val context = LocalContext.current

    val rules by vm.rules.collectAsState()
    val log by vm.log.collectAsState()
    val settings = s.settings
    var editingCategory by remember { mutableStateOf<Category?>(null) }
    // Permiso para los avisos de límite (Android 13+). Se pide la primera vez que pones un límite.
    val askNotifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    var editingMethod by remember { mutableStateOf<PaymentMethod?>(null) }
    var balanceText by remember(settings.initialBalance) { mutableStateOf(settings.initialBalance.toString()) }

    val catNames = s.categories.associate { it.id to it.name }
    val pocketNames = s.pockets.associate { it.id to it.name }

    LazyColumn(
        contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 120.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // ---- Captura automática ----
        item {
            Panel(title = "Captura automática de pagos") {
                CaptureStatusPanel(capture, settings.autoCapture, vm::repairCapture)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Registrar pagos automáticamente", Modifier.weight(1f))
                    Switch(settings.autoCapture, { vm.prefs.setAutoCapture(it) })
                }
                OutlinedButton(onClick = {
                    context.startActivity(Intent(AndroidSettings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                }) { Text("Excluir de optimización de batería") }
                Text(
                    "Recomendado en Xiaomi, Huawei, Oppo, etc., para que el sistema no detenga la captura. No aumenta el consumo de batería.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        // ---- Bolsillos y presupuesto ----
        item {
            Panel(title = "Bolsillos") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Los bolsillos descuentan del presupuesto del mes", Modifier.weight(1f))
                    Switch(settings.pocketsFromMain, { vm.prefs.setPocketsFromMain(it) })
                }
                Text(
                    if (settings.pocketsFromMain)
                        "Activado: todo lo que gastes, también en Almuerzos u otros bolsillos, se descuenta del " +
                            "presupuesto del mes. Cada bolsillo sigue mostrando su propio límite."
                    else
                        "Desactivado: los demás bolsillos van aparte, con su propio presupuesto. Lo que gastes en " +
                            "ellos no se descuenta del presupuesto del mes y lo que les sobra se pierde.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        // ---- Apps monitoreadas ----
        item {
            Panel(title = "Apps monitoreadas") {
                settings.monitoredPackages.sorted().forEach { pkg ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(PaymentParser.KNOWN_APPS[pkg] ?: pkg)
                            Text(pkg, style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        IconButton(onClick = { vm.prefs.removePackage(pkg) }) { Icon(Icons.Filled.Delete, "Quitar") }
                    }
                }
                // Apps conocidas que aún no se leen: SMS y correo no vienen activadas, pero muchos
                // bancos (Occidente, Davivienda, Bancolombia) avisan las compras por ahí.
                val suggested = PaymentParser.KNOWN_APPS.filterKeys { it !in settings.monitoredPackages }
                if (suggested.isNotEmpty()) {
                    Text("Agregar", style = MaterialTheme.typography.labelLarge)
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        suggested.forEach { (pkg, name) ->
                            AssistChip(
                                onClick = { vm.prefs.addPackage(pkg) },
                                label = { Text(name) },
                                leadingIcon = { Icon(Icons.Filled.Add, null) },
                            )
                        }
                    }
                }
                Text(
                    "Si tu banco te avisa por SMS o por correo, agrega Mensajes o tu app de correo. " +
                        "¿Tu banco no está? Haz un pago y búscalo en el registro de abajo: toca \"Monitorear esta app\".",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        // ---- Extractos: cédula guardada ----
        item {
            val cedula = remember { CedulaStore(context) }
            var saved by remember { mutableStateOf(cedula.hasSaved()) }
            LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { saved = cedula.hasSaved() }
            Panel(title = "Extractos bancarios") {
                Text(
                    if (saved) "La cédula para abrir los extractos está guardada en este teléfono, cifrada."
                    else "No hay cédula guardada. Si un extracto tiene contraseña, la app te la pide al subirlo.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (saved) OutlinedButton(onClick = { cedula.clear(); saved = false }) { Text("Olvidar cédula guardada") }
            }
        }

        // ---- Dinero acumulado ----
        item {
            Panel(title = "Dinero total acumulado") {
                Text(
                    "Dinero acumulado = saldo inicial + (presupuesto − gasto) de cada mes desde el mes inicial.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = balanceText,
                    onValueChange = {
                        balanceText = digitsOnly(it, allowNegative = true)
                        balanceText.toLongOrNull()?.let(vm.prefs::setInitialBalance)
                        if (balanceText.isEmpty()) vm.prefs.setInitialBalance(0)
                    },
                    label = { Text("Saldo inicial (puede ser negativo)") },
                    supportingText = { Text(money(balanceText.toLongOrNull() ?: 0)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text("Mes inicial", style = MaterialTheme.typography.labelLarge)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { vm.prefs.setStartMonth(settings.startMonth.minusMonths(1)) }) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Anterior")
                    }
                    Text(monthLabel(settings.startMonth), Modifier.weight(1f), fontWeight = FontWeight.Medium)
                    IconButton(onClick = { vm.prefs.setStartMonth(settings.startMonth.plusMonths(1)) }) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Siguiente")
                    }
                }
            }
        }

        // ---- Categorías ----
        item {
            Panel(title = "Categorías") {
                s.categories.forEach { c ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Dot(c.color, 12.dp)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(c.name)
                            c.monthlyLimit?.let {
                                Text("Límite ${money(it)} al mes", style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        IconButton(onClick = { editingCategory = c }) { Icon(Icons.Filled.Edit, "Editar") }
                    }
                }
                OutlinedButton(onClick = { editingCategory = Category(name = "", color = PALETTE[0]) }) {
                    Icon(Icons.Filled.Add, null)
                    Spacer(Modifier.width(6.dp))
                    Text("Nueva categoría")
                }
            }
        }

        // ---- Medios de pago ----
        item {
            Panel(title = "Medios de pago") {
                s.methods.forEach { m ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Dot(m.color, 12.dp)
                        Spacer(Modifier.width(10.dp))
                        Text(m.name, Modifier.weight(1f))
                        IconButton(onClick = { editingMethod = m }) { Icon(Icons.Filled.Edit, "Editar") }
                    }
                }
                OutlinedButton(onClick = { editingMethod = PaymentMethod(name = "", color = PALETTE[0]) }) {
                    Icon(Icons.Filled.Add, null)
                    Spacer(Modifier.width(6.dp))
                    Text("Nuevo medio de pago")
                }
                Text(
                    "Si la notificación de pago dice con qué tarjeta pagaste (ej. \"con tu RappiCard\"), ese medio de pago se crea y se asigna solo. Puedes renombrarlo aquí.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        // ---- Reglas ----
        item {
            Panel(title = "Reglas por comercio") {
                if (rules.isEmpty()) {
                    Text(
                        "Al guardar un gasto activa \"Recordar categoría\" para que los próximos pagos en ese comercio tengan esa categoría.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                rules.forEach { r ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(r.pattern, fontWeight = FontWeight.Medium)
                            Text(
                                listOfNotNull(r.categoryId?.let { catNames[it] })
                                    .joinToString(" · ").ifEmpty { "Sin asignación" },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        IconButton(onClick = { vm.deleteRule(r) }) { Icon(Icons.Filled.Delete, "Eliminar") }
                    }
                }
            }
        }

        // ---- Registro ----
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    SectionTitle("Registro de notificaciones")
                }
                if (log.isNotEmpty()) TextButton(onClick = vm::clearLog) { Text("Limpiar") }
            }
            Text(
                "Notificaciones con valores en dinero que recibió la app y qué hizo con cada una.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (log.isEmpty()) {
            item { Text("Aún no hay notificaciones.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        items(log, key = { it.id }) { l ->
            Panel {
                Row {
                    Text(PaymentParser.KNOWN_APPS[l.packageName] ?: l.packageName, Modifier.weight(1f),
                        fontWeight = FontWeight.Medium)
                    Text(timeLabel(l.timestamp), style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text(listOfNotNull(l.title, l.text).joinToString("\n"), style = MaterialTheme.typography.bodySmall)
                Text("→ ${l.result}", style = MaterialTheme.typography.bodySmall,
                    color = if (l.result.startsWith("Registrado")) Green else MaterialTheme.colorScheme.onSurfaceVariant)
                if (l.packageName !in settings.monitoredPackages) {
                    TextButton(onClick = { vm.monitorAndCapture(l.packageName) }) { Text("Monitorear esta app y registrar") }
                }
            }
        }
    }

    editingMethod?.let { m ->
        PaymentMethodDialog(
            initial = m.takeIf { it.id != 0L },
            onDelete = if (m.id != 0L) ({ vm.deleteMethod(m); editingMethod = null }) else null,
            onDismiss = { editingMethod = null },
        ) { name, color, last4 ->
            vm.saveMethod(m.copy(name = name, color = color, last4 = last4))
            editingMethod = null
        }
    }

    editingCategory?.let { c ->
        CategoryDialog(c,
            onSave = {
                vm.saveCategory(it)
                editingCategory = null
                if (it.monthlyLimit != null && !LimitNotifier.canNotify(context) && Build.VERSION.SDK_INT >= 33) {
                    askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            },
            onDelete = if (c.id != 0L) ({ vm.deleteCategory(c); editingCategory = null }) else null,
            onDismiss = { editingCategory = null })
    }
}

@Composable
private fun CategoryDialog(c: Category, onSave: (Category) -> Unit, onDelete: (() -> Unit)?, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf(c.name) }
    var color by remember { mutableStateOf(c.color) }
    var limit by remember { mutableStateOf(c.monthlyLimit?.toString() ?: "") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (c.id == 0L) "Nueva categoría" else "Editar categoría") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("Nombre") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth())
                OutlinedTextField(
                    limit, { limit = digitsOnly(it) },
                    label = { Text("Límite mensual (opcional)") },
                    placeholder = { Text("Sin límite") },
                    supportingText = { Text("Te avisamos al llegar al 80 % y al 100 %. Cuenta todos los bolsillos.") },
                    visualTransformation = MoneyVisualTransformation,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                ColorPicker(color) { color = it }
                if (onDelete != null) {
                    TextButton(onClick = onDelete) {
                        Text("Eliminar categoría", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank(), onClick = {
                onSave(c.copy(name = name.trim(), color = color, monthlyLimit = limit.toLongOrNull()?.takeIf { it > 0 }))
            }) {
                Text("Guardar")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}
