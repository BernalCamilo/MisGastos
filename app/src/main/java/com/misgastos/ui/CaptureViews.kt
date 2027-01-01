package com.misgastos.ui

import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

fun openNotificationAccess(context: Context) =
    context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))

/**
 * Aviso destacado que exige Google Play antes de enviar a la persona a dar acceso a las
 * notificaciones: qué se lee, para qué y que no sale del teléfono. Devuelve la acción que muestra
 * el aviso; solo si la persona acepta se abren los ajustes de Android.
 */
@Composable
fun rememberNotificationAccessRequest(): () -> Unit {
    val context = LocalContext.current
    var show by remember { mutableStateOf(false) }
    if (show) {
        AlertDialog(
            onDismissRequest = { show = false },
            title = { Text("Leer las notificaciones de tus pagos") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Para registrar tus gastos solos, Mis Gastos necesita leer las notificaciones que llegan a " +
                            "este teléfono y encontrar los avisos de compra de tus bancos, billeteras y tiendas: " +
                            "valor, comercio, fecha y medio de pago.",
                    )
                    Text("• Solo convierte en gasto los avisos de las apps marcadas en Ajustes → Apps monitoreadas.")
                    Text("• Guarda el texto de los avisos que traen un valor en dinero en un registro dentro del teléfono, para que puedas revisar qué leyó.")
                    Text("• La app no tiene acceso a Internet: nada de lo que lee sale del teléfono.")
                    Text("• Puedes quitar el acceso cuando quieras en los ajustes de Android.")
                }
            },
            confirmButton = {
                TextButton(onClick = { show = false; openNotificationAccess(context) }) { Text("Aceptar y continuar") }
            },
            dismissButton = { TextButton(onClick = { show = false }) { Text("Ahora no") } },
        )
    }
    return { show = true }
}

/** "hace 5 min", "hace 3 h", "hace 2 días", "nunca". */
fun ago(ts: Long): String {
    if (ts <= 0) return "nunca"
    val min = (System.currentTimeMillis() - ts) / 60_000
    return when {
        min < 1 -> "hace menos de 1 min"
        min < 60 -> "hace $min min"
        min < 60 * 24 -> "hace ${min / 60} h"
        else -> "hace ${min / (60 * 24)} días"
    }
}

/**
 * Aviso en el Resumen cuando la captura automática no funciona. No muestra nada si está conectada,
 * ni mientras se revisa al abrir la app.
 */
@Composable
fun CaptureBanner(c: CaptureUi, onRepair: () -> Unit) {
    val context = LocalContext.current
    val requestAccess = rememberNotificationAccessRequest()
    when {
        !c.access -> BannerBox(Amber) {
            Text("La captura automática no tiene acceso a las notificaciones", fontWeight = FontWeight.SemiBold)
            Text("Los pagos no se registran solos hasta que le des acceso.", style = MaterialTheme.typography.bodySmall)
            Button(onClick = { requestAccess() }) { Text("Dar acceso") }
        }
        c.connected -> Unit
        c.repair == RepairState.REPAIRING -> BannerBox(MaterialTheme.colorScheme.outline) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(10.dp))
                Text("Reconectando la captura automática…", style = MaterialTheme.typography.bodyMedium)
            }
        }
        c.repair == RepairState.FAILED -> BannerBox(Red) {
            Text("La captura automática está desconectada", fontWeight = FontWeight.SemiBold)
            Text(
                "No se pudo reconectar sola. Abre el acceso a notificaciones, desactiva Mis Gastos y vuelve a activarlo.",
                style = MaterialTheme.typography.bodySmall,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { requestAccess() }) { Text("Abrir acceso") }
                OutlinedButton(onClick = onRepair) { Text("Reintentar") }
            }
        }
        else -> Unit
    }
}

@Composable
private fun BannerBox(color: Color, content: @Composable ColumnScope.() -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = color.copy(alpha = 0.18f),
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
    }
}

/** Estado detallado en Ajustes. */
@Composable
fun CaptureStatusPanel(c: CaptureUi, autoCapture: Boolean, onRepair: () -> Unit) {
    val context = LocalContext.current
    val requestAccess = rememberNotificationAccessRequest()
    val (label, color) = when {
        !c.access -> "Sin acceso a notificaciones" to Amber
        c.connected -> "Conectada" to Green
        c.repair == RepairState.REPAIRING -> "Reconectando…" to Amber
        else -> "Desconectada" to Red
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(8.dp))
        Text("Captura: $label", fontWeight = FontWeight.SemiBold, color = color)
    }
    if (!autoCapture && c.access) {
        Text("El registro automático está apagado (interruptor de abajo).", style = MaterialTheme.typography.bodySmall,
            color = Amber)
    }
    LabelValue("Última notificación recibida", ago(c.lastNotification))
    LabelValue("Última conexión del servicio", ago(c.lastConnected))
    if (!c.access) {
        Button(onClick = { requestAccess() }) { Text("Dar acceso a notificaciones") }
    } else {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (!c.connected) {
                Button(onClick = onRepair, enabled = c.repair != RepairState.REPAIRING) { Text("Reconectar") }
            }
            OutlinedButton(onClick = { requestAccess() }) { Text("Revisar acceso") }
        }
        if (c.repair == RepairState.FAILED) {
            Text(
                "No se pudo reconectar sola: en \"Revisar acceso\" desactiva Mis Gastos y vuelve a activarlo.",
                style = MaterialTheme.typography.bodySmall,
                color = Red,
            )
        }
    }
}
