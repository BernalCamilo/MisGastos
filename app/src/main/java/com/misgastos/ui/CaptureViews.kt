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
    when {
        !c.access -> BannerBox(Amber) {
            Text("La captura automática no tiene acceso a las notificaciones", fontWeight = FontWeight.SemiBold)
            Text("Los pagos no se registran solos hasta que le des acceso.", style = MaterialTheme.typography.bodySmall)
            Button(onClick = { openNotificationAccess(context) }) { Text("Dar acceso") }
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
                Button(onClick = { openNotificationAccess(context) }) { Text("Abrir acceso") }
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
        Button(onClick = { openNotificationAccess(context) }) { Text("Dar acceso a notificaciones") }
    } else {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (!c.connected) {
                Button(onClick = onRepair, enabled = c.repair != RepairState.REPAIRING) { Text("Reconectar") }
            }
            OutlinedButton(onClick = { openNotificationAccess(context) }) { Text("Revisar acceso") }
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
