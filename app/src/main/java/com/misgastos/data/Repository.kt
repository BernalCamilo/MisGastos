package com.misgastos.data

import com.misgastos.notif.ParsedPayment
import com.misgastos.notif.PaymentParser
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.YearMonth

private val WALLET_OR_SMS = setOf(
    PaymentParser.GOOGLE_WALLET,
    PaymentParser.SAMSUNG_WALLET,
    "com.google.android.apps.messaging",
    "com.samsung.android.messaging",
)

class Repository(private val dao: AppDao, private val prefs: Prefs) {

    // ---------- Movimientos ----------

    suspend fun saveTxn(t: Txn, rememberForMerchant: Boolean) {
        if (t.id == 0L) dao.insertTxn(t) else dao.updateTxn(t)
        if (rememberForMerchant && t.merchant.isNotBlank()) {
            val pattern = t.merchant.trim()
            val existing = dao.ruleByPattern(pattern)
            dao.upsertRule(MerchantRule(id = existing?.id ?: 0, pattern = pattern, categoryId = t.categoryId, pocketId = t.pocketId))
        }
    }

    suspend fun deleteTxn(t: Txn) = dao.deleteTxn(t)

    // ---------- Bolsillos ----------

    suspend fun addPocket(name: String, color: Long, budget: Long, from: YearMonth): Long {
        val id = dao.insertPocket(Pocket(name = name, color = color, defaultBudget = budget, startMonth = from.toString()))
        dao.upsertBudget(PocketBudget(id, from.toString(), budget))
        return id
    }

    /**
     * Cambia el presupuesto de [pocket] en el mes [m]. Si [forward] es false, solo cambia ese mes:
     * se fija el valor anterior en el mes siguiente para que no se arrastre.
     */
    suspend fun updatePocket(pocket: Pocket, name: String, color: Long, budget: Long, m: YearMonth, forward: Boolean) {
        dao.updatePocket(pocket.copy(name = name, color = color))
        val rows = dao.budgetsFor(pocket.id)
        if (forward) {
            dao.deleteBudgetsAfter(pocket.id, m.toString())
        } else {
            val next = m.plusMonths(1)
            if (rows.none { it.month == next.toString() }) {
                dao.upsertBudget(PocketBudget(pocket.id, next.toString(), Budget.budgetFor(pocket, next, rows)))
            }
        }
        dao.upsertBudget(PocketBudget(pocket.id, m.toString(), budget))
    }

    /** Cierra el bolsillo desde [m] (los meses anteriores se conservan). */
    suspend fun closePocket(pocket: Pocket, m: YearMonth) {
        if (pocket.isDefault) return
        if (pocket.startMonth >= m.toString()) {
            // Nunca existió antes de este mes: se oculta por completo.
            dao.updatePocket(pocket.copy(endMonth = pocket.startMonth))
        } else {
            dao.updatePocket(pocket.copy(endMonth = m.toString()))
        }
        dao.movePocketTxnsToDefault(pocket.id, Budget.monthStart(m))
    }

    // ---------- Categorías y reglas ----------

    suspend fun saveCategory(c: Category) = if (c.id == 0L) dao.insertCategory(c) else dao.updateCategory(c).let { c.id }

    suspend fun deleteCategory(c: Category) {
        dao.clearCategory(c.id)
        dao.clearRuleCategory(c.id)
        dao.deleteCategory(c)
    }

    suspend fun deleteRule(r: MerchantRule) = dao.deleteRule(r)

    suspend fun clearLog() = dao.clearLog()

    // ---------- Medios de pago ----------

    suspend fun saveMethod(m: PaymentMethod): Long =
        if (m.id == 0L) dao.insertMethod(m) else { dao.updateMethod(m); m.id }

    suspend fun deleteMethod(m: PaymentMethod) {
        dao.clearMethod(m.id)
        dao.deleteMethod(m)
    }

    /**
     * Medio de pago de un pago automático: por el nombre de la tarjeta que trae la notificación
     * (ej. "RappiCard"; se crea si no existe) o, si no lo trae, por la app que notificó (ej. Nequi).
     */
    private suspend fun resolveMethod(pkg: String, parsed: ParsedPayment): Long? {
        parsed.cardName?.let { name ->
            dao.methodByName(name)?.let { return it.id }
            return dao.insertMethod(PaymentMethod(name = name, color = 0xFF5A9BD5))
        }
        if (pkg in WALLET_OR_SMS) return null
        val appName = PaymentParser.KNOWN_APPS[pkg] ?: return null
        dao.methodByName(appName)?.let { return it.id }
        return dao.insertMethod(PaymentMethod(name = appName, color = 0xFFB98CE0))
    }

    // ---------- Notificaciones ----------

    /**
     * Las notificaciones se procesan una a la vez: si llegan varias copias casi al mismo tiempo,
     * la segunda ya ve lo que guardó la primera y no lo duplica.
     */
    private val notificationLock = Mutex()

    /**
     * Procesa una notificación que contiene un valor en dinero. Se llama en segundo plano, tanto al
     * recibir una notificación como al reconectarse el servicio (para recuperar compras que llegaron
     * mientras estaba detenido).
     */
    suspend fun handleNotification(id: NotificationIdentity, title: String?, text: String?, postTime: Long) =
        notificationLock.withLock { handleLocked(id, title, text, postTime) }

    private suspend fun handleLocked(id: NotificationIdentity, title: String?, text: String?, postTime: Long) {
        val pkg = id.packageName
        val settings = prefs.settings.value
        val monitored = pkg in settings.monitoredPackages
        val parsed = PaymentParser.parse(pkg, title, text)
        val now = System.currentTimeMillis()

        val result: String = when {
            // Identificación ya guardada: es la misma compra que la app volvió a publicar. Se ignora,
            // pero queda en el registro para poder revisar qué pasó.
            monitored && parsed != null && dao.seenNotification(id.key) != null -> "Repetida (ya registrada), se ignoró"
            !monitored -> {
                // Solo se registra si parece un pago, para poder activar la app desde Ajustes.
                if (parsed == null) return
                "App no monitoreada"
            }
            !settings.autoCapture -> "Captura automática desactivada"
            parsed == null && PaymentParser.isRejected(title, text) -> "Compra rechazada o fallida, no se registró"
            parsed == null -> "No se reconoció como pago"
            else -> {
                val dup = findDuplicate(id, parsed, postTime)
                if (dup != null) {
                    // Ej. Google Wallet y el banco notifican la misma compra: se conserva un solo registro
                    // y se completa con lo que traiga la segunda notificación.
                    var merged = dup
                    if (dup.merchant == PaymentParser.UNKNOWN_MERCHANT && parsed.merchant != PaymentParser.UNKNOWN_MERCHANT) {
                        merged = merged.copy(merchant = parsed.merchant)
                    }
                    if (dup.paymentMethodId == null) merged = merged.copy(paymentMethodId = resolveMethod(pkg, parsed))
                    if (merged != dup) dao.updateTxn(merged)
                    dao.insertSeen(id.toSeen(dup.id, now))
                    "Duplicado (ya registrado)"
                } else {
                    val rule = dao.rulesOnce().firstOrNull { parsed.merchant.contains(it.pattern, ignoreCase = true) }
                    val txnId = dao.insertTxn(
                        Txn(
                            amount = parsed.amount,
                            merchant = parsed.merchant,
                            timestamp = postTime,
                            categoryId = rule?.categoryId,
                            pocketId = rule?.pocketId,
                            paymentMethodId = resolveMethod(pkg, parsed),
                            source = Txn.SOURCE_AUTO,
                            sourcePackage = pkg,
                            rawText = listOfNotNull(title, text).joinToString(" | "),
                        )
                    )
                    dao.insertSeen(id.toSeen(txnId, now))
                    dao.trimSeen(now - 120L * 24 * 60 * 60 * 1000)
                    "Registrado: ${parsed.amount} en ${parsed.merchant}"
                }
            }
        }
        dao.insertLog(NotificationLog(packageName = pkg, title = title, text = text, timestamp = postTime, result = result))
        dao.trimLog()
    }

    /**
     * Gasto ya registrado que corresponde a la misma compra, para una notificación cuya
     * identificación todavía no estaba guardada:
     *  - Otra app avisó de la misma compra (ej. Google Wallet y el banco): mismo valor, ±10 minutos.
     *  - Apps que no ponen un tag por compra: misma app, valor y comercio en menos de 2 minutos.
     * Si la app sí pone un tag (como Google Wallet), la identificación es la única regla: dos compras
     * iguales se registran ambas porque cada una trae su propio tag.
     */
    private suspend fun findDuplicate(id: NotificationIdentity, parsed: ParsedPayment, postTime: Long): Txn? {
        val pkg = id.packageName
        val sameApp = 2 * 60 * 1000L
        val otherApp = 10 * 60 * 1000L
        return dao.autoTxnsInWindow(parsed.amount, postTime - otherApp, postTime + otherApp).firstOrNull { t ->
            val dt = kotlin.math.abs(t.timestamp - postTime)
            when {
                t.sourcePackage != pkg -> true
                id.tag == null -> dt <= sameApp && t.merchant.equals(parsed.merchant, ignoreCase = true)
                else -> false
            }
        }
    }
}

/** Campos que identifican una notificación en Android. */
data class NotificationIdentity(
    val key: String,
    val packageName: String,
    val notifId: Int,
    val tag: String?,
) {
    fun toSeen(txnId: Long?, now: Long) =
        SeenNotification(key = key, txnId = txnId, timestamp = now, packageName = packageName, notifId = notifId, tag = tag)
}
