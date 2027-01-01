package com.misgastos.notif

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.misgastos.GastosApp
import com.misgastos.data.NotificationIdentity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.launch

/**
 * Android llama a este servicio solo cuando llega una notificación; no hace sondeo
 * ni usa wake locks, así que el consumo de batería es despreciable.
 *
 * Cada notificación de pago se identifica por app + id + tag (Google Wallet usa un tag fijo por
 * compra). La identificación se guarda junto con el gasto, así que una compra nunca se registra dos
 * veces aunque la app la vuelva a publicar, y si el servicio estuvo detenido, al reconectarse
 * recupera las compras de la barra que todavía no tiene.
 */
class PaymentNotificationListener : NotificationListenerService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val recent = LinkedHashSet<String>()

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        CaptureStatus.onNotification()
        process(sbn)
    }

    /** Al reconectarse, revisa las notificaciones que siguen en la barra por si alguna se perdió. */
    override fun onListenerConnected() {
        CaptureStatus.onConnected()
        val active = try { activeNotifications?.toList().orEmpty() } catch (e: Exception) { emptyList() }
        active.sortedBy { it.postTime }.forEach(::process)
    }

    /** Si Android desconecta el servicio, se le pide que lo vuelva a conectar. */
    override fun onListenerDisconnected() {
        CaptureStatus.onDisconnected()
        requestRebind(CaptureStatus.component(this))
    }

    private fun process(sbn: StatusBarNotification) {
        if (sbn.packageName == packageName) return
        val n = sbn.notification ?: return
        if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return

        val extras = n.extras
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()
        val text = (extras.getCharSequence(Notification.EXTRA_BIG_TEXT)
            ?: extras.getCharSequence(Notification.EXTRA_TEXT))?.toString()

        // Android 15 oculta el texto de las notificaciones que cree que traen un código de seguridad.
        if (text != null && HIDDEN.containsMatchIn(text)) {
            val repo = (application as GastosApp).repository
            val pkg = sbn.packageName
            val time = sbn.postTime
            val key = sbn.key
            if (synchronized(recent) { recent.add("hidden|$key|$time") }) scope.launch {
                val isNew = runCatching { repo.logHidden(key, pkg, title, time) }.getOrDefault(false)
                if (isNew) HiddenNotifier.notify(this@PaymentNotificationListener, pkg, title, time)
            }
            return
        }

        // Filtro inmediato: si no hay un valor en dinero, se descarta sin más trabajo.
        if (!PaymentParser.containsAmount("$title $text")) return

        // Filtro rápido en memoria para las copias que llegan en ráfaga (la base de datos es la
        // verificación definitiva).
        val fingerprint = "${sbn.key}|$title|$text"
        synchronized(recent) {
            if (!recent.add(fingerprint)) return
            if (recent.size > 100) recent.remove(recent.first())
        }

        // Las apps de mensajes (SMS) reutilizan la misma notificación para toda la conversación:
        // cada mensaje nuevo la actualiza con el mismo id y tag. Por eso la identidad incluye el
        // texto, salvo en las wallets, que ponen un tag único por compra y pueden republicarla.
        val isWallet = sbn.packageName == PaymentParser.GOOGLE_WALLET || sbn.packageName == PaymentParser.SAMSUNG_WALLET
        val key = if (isWallet) sbn.key else "${sbn.key}#${"$title|$text".hashCode()}"
        val id = NotificationIdentity(
            key = key, packageName = sbn.packageName, notifId = sbn.id, tag = sbn.tag,
            legacyKey = if (isWallet) null else sbn.key,
        )
        val repo = (application as GastosApp).repository
        val time = sbn.postTime
        scope.launch {
            // Un error al guardar no debe cerrar la app: se reintenta una vez y, si vuelve a fallar,
            // se deja en el registro y se libera la huella para que la reconexión lo intente de nuevo.
            val first = runCatching { repo.handleNotification(id, title, text, time) }.exceptionOrNull() ?: return@launch
            if (first is CancellationException) throw first
            delay(RETRY_DELAY_MS)
            val second = runCatching { repo.handleNotification(id, title, text, time) }.exceptionOrNull() ?: return@launch
            if (second is CancellationException) throw second
            synchronized(recent) { recent.remove(fingerprint) }
            repo.logError(sbn.packageName, title, text, time, second)
        }
    }

    private companion object {
        const val RETRY_DELAY_MS = 5_000L
        val HIDDEN = Regex("""^\s*(datos confidenciales ocultos|contenido confidencial oculto|sensitive (notification )?content hidden)""",
            RegexOption.IGNORE_CASE)
    }

    override fun onDestroy() {
        CaptureStatus.onDisconnected()
        scope.cancel()
        super.onDestroy()
    }
}
