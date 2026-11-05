package com.misgastos.notif

import android.content.ComponentName
import android.content.Context
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.service.notification.NotificationListenerService
import androidx.core.app.NotificationManagerCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Estado de la conexión entre Android y el servicio de captura.
 *
 * Android a veces deja el servicio desconectado aunque el permiso siga activo (tras actualizar la
 * app, una detención forzada o el limpiador de Xiaomi), y otras veces cree que está conectado
 * cuando no lo está. El servicio corre en el mismo proceso que la app, así que [connected] refleja
 * si de verdad está recibiendo notificaciones ahora mismo.
 */
object CaptureStatus {
    private val _connected = MutableStateFlow(false)
    val connected: StateFlow<Boolean> = _connected.asStateFlow()

    private val _lastNotification = MutableStateFlow(0L)
    /** Última notificación (de cualquier app) que recibió el servicio. */
    val lastNotification: StateFlow<Long> = _lastNotification.asStateFlow()

    private val _lastConnected = MutableStateFlow(0L)
    val lastConnected: StateFlow<Long> = _lastConnected.asStateFlow()

    private var sp: SharedPreferences? = null

    fun init(context: Context) {
        val prefs = context.getSharedPreferences("capture_status", Context.MODE_PRIVATE)
        sp = prefs
        _lastNotification.value = prefs.getLong(K_LAST_NOTIF, 0L)
        _lastConnected.value = prefs.getLong(K_LAST_CONN, 0L)
    }

    fun onConnected() {
        val now = System.currentTimeMillis()
        _connected.value = true
        _lastConnected.value = now
        sp?.edit()?.putLong(K_LAST_CONN, now)?.apply()
    }

    fun onDisconnected() {
        _connected.value = false
    }

    fun onNotification() {
        val now = System.currentTimeMillis()
        // Se guarda en disco como máximo una vez por minuto para no escribir con cada notificación.
        if (now - _lastNotification.value > 60_000) sp?.edit()?.putLong(K_LAST_NOTIF, now)?.apply()
        _lastNotification.value = now
    }

    fun component(context: Context) = ComponentName(context, PaymentNotificationListener::class.java)

    fun hasAccess(context: Context): Boolean =
        NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)

    /**
     * Si hay permiso pero el servicio no está conectado, intenta reconectarlo:
     * 1. Le pide a Android que lo vuelva a conectar.
     * 2. Si no responde, desactiva y reactiva el servicio (lo mismo que apagar y prender el permiso
     *    a mano): eso borra una conexión "fantasma" y obliga a Android a crear una nueva.
     * Devuelve true si queda conectado.
     */
    suspend fun ensureConnected(context: Context): Boolean {
        if (!hasAccess(context)) return false
        if (_connected.value) return true
        val cn = component(context)
        NotificationListenerService.requestRebind(cn)
        if (waitConnected(3_000)) return true

        val pm = context.packageManager
        pm.setComponentEnabledSetting(cn, PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP)
        pm.setComponentEnabledSetting(cn, PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP)
        NotificationListenerService.requestRebind(cn)
        return waitConnected(6_000)
    }

    private suspend fun waitConnected(ms: Long): Boolean =
        withTimeoutOrNull(ms) { _connected.first { it } } != null

    private const val K_LAST_NOTIF = "last_notification"
    private const val K_LAST_CONN = "last_connected"
}
