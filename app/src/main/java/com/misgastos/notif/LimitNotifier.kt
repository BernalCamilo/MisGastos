package com.misgastos.notif

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.misgastos.R
import com.misgastos.data.LimitAlert
import com.misgastos.data.Limits
import com.misgastos.ui.MainActivity
import com.misgastos.ui.money

/** Avisos de "vas en el 80 %" y "llegaste al límite" de una categoría. */
object LimitNotifier {
    private const val CHANNEL = "limits"

    fun canNotify(context: Context): Boolean =
        Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun notify(context: Context, a: LimitAlert) {
        if (!canNotify(context)) return
        val nm = context.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL) == null) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL, "Límites por categoría", NotificationManager.IMPORTANCE_DEFAULT).apply {
                    description = "Aviso cuando llegas al 80 % o al 100 % del límite de una categoría"
                }
            )
        }
        val name = a.category.name
        val (title, text) = if (a.threshold >= Limits.OVER) {
            val over = a.spent - a.limit
            "$name: llegaste al límite" to
                (if (over > 0) "Te pasaste por ${money(over)}. " else "") + "Gastado ${money(a.spent)} de ${money(a.limit)} este mes."
        } else {
            "$name: vas en el ${a.spent * 100 / a.limit} % del límite" to
                "Te quedan ${money(a.limit - a.spent)} de ${money(a.limit)} este mes."
        }
        val open = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val n = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notif_limit)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        // Un aviso por categoría y mes: el del 100 % reemplaza al del 80 %.
        runCatching { NotificationManagerCompat.from(context).notify("limit-${a.month}", a.category.id.toInt(), n) }
    }
}
