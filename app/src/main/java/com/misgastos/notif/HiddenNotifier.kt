package com.misgastos.notif

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.misgastos.R
import com.misgastos.ui.MainActivity
import com.misgastos.widget.ACTION_ADD_EXPENSE
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Android 15 esconde a las apps que leen notificaciones las que cree que traen un código de
 * seguridad, y a veces se equivoca con avisos de compra ("tarjeta terminada en 1234"). La app no
 * puede leer el valor, pero sí avisar para que la persona registre el gasto con un toque.
 */
object HiddenNotifier {
    private const val CHANNEL = "hidden_payments"
    const val EXTRA_TIME = "com.misgastos.HIDDEN_TIME"
    const val EXTRA_PACKAGE = "com.misgastos.HIDDEN_PACKAGE"
    const val EXTRA_APP = "com.misgastos.HIDDEN_APP"

    private val hour = DateTimeFormatter.ofPattern("h:mm a", Locale.forLanguageTag("es-CO"))

    /** Nombre de la app para el aviso: "Nu", "Mensajes (SMS)"; si no se conoce, el título de la notificación. */
    fun appName(pkg: String, title: String?): String =
        PaymentParser.KNOWN_APPS[pkg] ?: title?.trim()?.takeIf { it.isNotEmpty() } ?: "una app"

    /** "8:02 p. m." */
    fun hourOf(time: Long): String = hour.format(Instant.ofEpochMilli(time).atZone(ZoneId.systemDefault())).lowercase()

    fun text(time: Long): String =
        "Llegó a las ${hourOf(time).removeSuffix(".")}. " +
            "Android escondió el contenido porque cree que trae un código. Si fue una compra, toca aquí para registrarla."

    fun notify(context: Context, pkg: String, title: String?, time: Long) {
        if (!LimitNotifier.canNotify(context)) return
        val nm = context.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL) == null) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL, "Avisos que Android ocultó", NotificationManager.IMPORTANCE_DEFAULT).apply {
                    description = "Cuando Android esconde un aviso de tu banco y la app no puede leer el valor"
                }
            )
        }
        val id = (pkg + time).hashCode()
        val open = PendingIntent.getActivity(
            context, id,
            Intent(context, MainActivity::class.java).setAction(ACTION_ADD_EXPENSE)
                .putExtra(EXTRA_TIME, time).putExtra(EXTRA_PACKAGE, pkg).putExtra(EXTRA_APP, appName(pkg, title))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val body = text(time)
        val app = appName(pkg, title)
        val n = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notif_limit)
            .setContentTitle("Aviso de $app sin leer")
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        runCatching { NotificationManagerCompat.from(context).notify("hidden", id, n) }
    }
}
