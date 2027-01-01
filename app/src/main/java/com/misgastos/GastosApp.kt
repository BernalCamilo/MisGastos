package com.misgastos

import android.app.Application
import com.misgastos.data.AppDatabase
import com.misgastos.data.Prefs
import com.misgastos.data.Repository
import com.misgastos.notif.CaptureStatus
import com.misgastos.notif.LimitNotifier
import com.misgastos.widget.updateAllWidgets
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.launch
import androidx.room.withTransaction

class GastosApp : Application() {
    val db by lazy { AppDatabase.create(this) }
    val prefs by lazy { Prefs(this) }
    val repository by lazy {
        Repository(db.dao(), prefs, { block -> db.withTransaction { block() } }).also { r -> r.onLimitCrossed = { LimitNotifier.notify(this, it) } }
    }

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @OptIn(FlowPreview::class)
    override fun onCreate() {
        super.onCreate()
        CaptureStatus.init(this)

        // Los widgets se actualizan cada vez que cambian los gastos, bolsillos, presupuestos, préstamos o ajustes
        // (también cuando la captura automática registra un pago).
        appScope.launch {
            val dao = db.dao()
            combine(dao.txns(), dao.pockets(), dao.budgets(), dao.loans(), prefs.settings) { _, _, _, _, _ -> }
                .debounce(1_000)
                .collect { runCatching { updateAllWidgets(this@GastosApp) } }
        }
    }
}
