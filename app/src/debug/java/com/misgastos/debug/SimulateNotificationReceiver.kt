package com.misgastos.debug

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.misgastos.GastosApp
import com.misgastos.data.NotificationIdentity
import com.misgastos.notif.PaymentParser
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Solo en la versión de depuración. Simula que una app (Wallet, Nu, Gmail…) publicó una
 * notificación, con su paquete, id y tag, y la pasa por el mismo camino que el servicio real:
 *
 * adb shell am broadcast -n com.misgastos/.debug.SimulateNotificationReceiver \
 *   --es pkg com.nu.production --ei id 7 --es tag t1 --es title "Nu" --es text "Compraste..." --el time 1798840000000
 *
 * `\n` en el texto se convierte en salto de línea. `hidden` true simula un aviso que Android ocultó.
 */
class SimulateNotificationReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pkg = intent.getStringExtra("pkg") ?: return
        val notifId = intent.getIntExtra("id", 1)
        val tag = intent.getStringExtra("tag")
        val title = intent.getStringExtra("title")
        val text = intent.getStringExtra("text")?.replace("\\n", "\n")
        val time = intent.getLongExtra("time", System.currentTimeMillis())
        val hidden = intent.getBooleanExtra("hidden", false)
        val androidKey = "0|$pkg|$notifId|$tag|10000"
        val repo = (context.applicationContext as GastosApp).repository
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                if (hidden) repo.logHidden(androidKey, pkg, title, time)
                else if (PaymentParser.containsAmount("$title $text"))
                    repo.handleNotification(NotificationIdentity.of(pkg, androidKey, notifId, tag, title, text), title, text, time)
            } finally {
                pending.finish()
            }
        }
    }
}
