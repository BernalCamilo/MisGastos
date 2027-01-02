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

/**
 * [runInTx] ejecuta un bloque como una sola operación de la base de datos (en la app es
 * `db.withTransaction`): si algo falla a mitad de camino, no queda nada guardado a medias.
 */
class Repository(
    private val dao: AppDao,
    private val prefs: Prefs,
    private val runInTx: suspend (suspend () -> Unit) -> Unit = { it() },
) {

    // ---------- Movimientos ----------

    /**
     * Guarda el gasto. Si [loans] no es null, reemplaza los préstamos del gasto por esa lista
     * (los que tienen id se actualizan, los nuevos se crean y los que ya no están se borran).
     */
    suspend fun saveTxn(t: Txn, rememberForMerchant: Boolean, loans: List<Loan>? = null) =
        watchLimit(t.categoryId, t.timestamp) { runInTx { saveTxnNow(t, rememberForMerchant, loans) } }

    private suspend fun saveTxnNow(t: Txn, rememberForMerchant: Boolean, loans: List<Loan>?) {
        val txnId = if (t.id == 0L) dao.insertTxn(t) else { dao.updateTxn(t); t.id }
        if (loans != null) {
            val keep = loans.filter { it.id != 0L }.map { it.id }.toSet()
            dao.loansForTxn(txnId).filter { it.id !in keep }.forEach { dao.deleteLoan(it.id) }
            loans.forEach { l ->
                val fixed = l.copy(txnId = txnId, person = l.person.trim())
                if (l.id == 0L) dao.insertLoan(fixed) else dao.updateLoan(fixed)
            }
        }
        if (rememberForMerchant && t.merchant.isNotBlank()) {
            val pattern = t.merchant.trim()
            val existing = dao.ruleByPattern(pattern)
            // La regla solo recuerda la categoría del comercio.
            dao.upsertRule(MerchantRule(id = existing?.id ?: 0, pattern = pattern, categoryId = t.categoryId, pocketId = null))
        }
    }

    suspend fun deleteTxn(t: Txn) {
        dao.deleteLoansForTxn(t.id)
        dao.deleteTxn(t)
    }

    // ---------- Límites por categoría ----------

    /** Se llama cuando un gasto hace que una categoría llegue al 80 % o al 100 % de su límite. */
    var onLimitCrossed: ((LimitAlert) -> Unit)? = null

    /** Lo que llevas gastado (tuyo, sin lo prestado) en una categoría en el mes de [ts]. */
    private suspend fun categorySpent(catId: Long, ts: Long): Long {
        val m = Budget.monthOf(ts)
        val to = Budget.monthStart(m.plusMonths(1))
        val lent = lentByTxn(dao.loansOnce())
        return dao.txnsSince(Budget.monthStart(m)).filter { it.timestamp < to && it.categoryId == catId }
            .sumOf { myAmount(it, lent) }
    }

    /**
     * Ejecuta [block] (que guarda un gasto) y avisa si con eso la categoría cruzó el 80 % o el 100 % de su límite.
     * Solo para el mes actual: corregir gastos de meses pasados no manda avisos.
     */
    private suspend fun <T> watchLimit(catId: Long?, ts: Long, block: suspend () -> T): T {
        val notify = onLimitCrossed
        val cat = catId?.let { id -> dao.categoriesOnce().firstOrNull { it.id == id } }
        val limit = cat?.monthlyLimit ?: 0L
        if (notify == null || cat == null || limit <= 0 || Budget.monthOf(ts) != java.time.YearMonth.now()) return block()
        val before = categorySpent(cat.id, ts)
        val result = block()
        val after = categorySpent(cat.id, ts)
        Limits.crossed(limit, before, after)?.let { notify(LimitAlert(cat, Budget.monthOf(ts), limit, after, it)) }
        return result
    }

    // ---------- Personas ----------

    /** Persona con el mismo nombre (ignorando mayúsculas y tildes), si existe. */
    suspend fun findPerson(name: String): Person? = dao.peopleOnce().firstOrNull { personKey(it.name) == personKey(name) }

    /** Crea la persona, o devuelve la que ya existe con ese nombre. */
    suspend fun createPerson(name: String): Long = findPerson(name)?.id ?: dao.insertPerson(Person(name = name.trim()))

    /**
     * Cambia el nombre. Si ya existe otra persona con ese nombre, las dos se unen: los préstamos
     * pasan a la existente y esta se borra. Devuelve el id con el que queda.
     */
    suspend fun renamePerson(p: Person, newName: String): Long {
        val other = findPerson(newName)
        return if (other != null && other.id != p.id) {
            dao.moveLoans(p.id, other.id, other.name)
            dao.deletePerson(p.id)
            other.id
        } else {
            dao.updatePerson(p.copy(name = newName.trim()))
            dao.renameLoans(p.id, newName.trim())
            p.id
        }
    }

    /** Solo se borran personas sin préstamos. Devuelve false si tiene préstamos. */
    suspend fun deletePerson(p: Person): Boolean {
        if (dao.loanCount(p.id) > 0) return false
        dao.deletePerson(p.id)
        return true
    }

    /** Marca préstamos como pagados ([paid] = true) o los devuelve a pendientes. */
    suspend fun setLoansPaid(ids: List<Long>, paid: Boolean) =
        dao.setLoansPaid(ids, if (paid) System.currentTimeMillis() else null)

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
        // 1. Nombre de la tarjeta ("con Rappi"), 2. banco que avisa ("Banco de Occidente informa"),
        // 3. la app que notificó (Nu, Rappi…). Wallets y SMS sin tarjeta ni banco: sin medio de pago.
        val name = parsed.cardName
            ?: parsed.issuer
            ?: PaymentParser.KNOWN_APPS[pkg]?.takeIf { pkg !in WALLET_OR_SMS && pkg !in PaymentParser.EMAIL_APPS }
            ?: return null
        return findOrCreateMethod(name)
    }

    /**
     * Usa un medio de pago existente con el mismo nombre aunque esté escrito distinto
     * ("Banco de Occidente" = "Banco occidente", "rappi" = "Rappi"); si no hay, lo crea.
     */
    private suspend fun findOrCreateMethod(name: String): Long {
        val k = methodKey(name)
        dao.paymentMethodsOnce().firstOrNull { methodKey(it.name) == k }?.let { return it.id }
        return dao.insertMethod(PaymentMethod(name = name.trim(), color = 0xFF5A9BD5))
    }

    /**
     * ¿Ya se registró esta notificación? Por su identificación, o (para SMS guardados antes de la
     * 2.2, sin el texto en la identificación) por la identificación vieja con exactamente el mismo texto.
     */
    private suspend fun isRepeat(id: NotificationIdentity, title: String?, text: String?): Boolean {
        if (dao.seenNotification(id.key) != null) return true
        val legacy = id.legacyKey?.let { dao.seenNotification(it) } ?: return false
        val txn = legacy.txnId?.let { dao.txnById(it) } ?: return false
        return txn.rawText == listOfNotNull(title, text).joinToString(" | ")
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

    /**
     * Android 15 oculta a las apps que leen notificaciones las que cree que traen un código de
     * seguridad (ej. un correo con "No. de autorización 123456"): solo llega "Datos confidenciales
     * ocultos". Se deja en el registro para que se vea qué pasó.
     */
    /** Deja en el registro que una notificación no se pudo guardar por un error. */
    suspend fun logError(pkg: String, title: String?, text: String?, postTime: Long, e: Throwable) = runCatching {
        dao.insertLog(NotificationLog(packageName = pkg, title = title, text = text, timestamp = postTime,
            result = "Error al guardar (${e.javaClass.simpleName}); se volverá a intentar cuando la captura se reconecte"))
    }

    /** Devuelve true si es un aviso oculto nuevo de una app monitoreada (para avisarle a la persona). */
    suspend fun logHidden(key: String, pkg: String, title: String?, postTime: Long): Boolean = notificationLock.withLock {
        if (pkg !in prefs.settings.value.monitoredPackages) return@withLock false
        val seenKey = "hidden|$key|$postTime"
        if (dao.seenNotification(seenKey) != null) return@withLock false
        dao.insertSeen(SeenNotification(key = seenKey, txnId = null, timestamp = System.currentTimeMillis(),
            packageName = pkg, notifId = 0, tag = null))
        dao.insertLog(NotificationLog(packageName = pkg, title = title, text = null, timestamp = postTime,
            result = "Android ocultó el contenido (cree que trae un código de seguridad); no se pudo leer"))
        dao.trimLog()
        true
    }

    /**
     * Versión 2.5: corrige el comercio y el medio de pago de los gastos que ya habían entrado por
     * correo con la lectura vieja (ej. "este correo" en vez de DiDi). Solo toca gastos automáticos de
     * apps de correo que la lectura nueva sí reconoce; el resto queda igual.
     */
    suspend fun repairEmailTxns() = notificationLock.withLock {
        for (t in dao.txnsSince(0)) {
            val pkg = t.sourcePackage ?: continue
            if (t.source != Txn.SOURCE_AUTO || pkg !in PaymentParser.EMAIL_APPS) continue
            val raw = t.rawText ?: continue
            val title = raw.substringBefore(" | ", "").ifEmpty { null }
            val text = if (raw.contains(" | ")) raw.substringAfter(" | ") else raw
            val parsed = PaymentParser.parse(pkg, title, text) ?: continue
            val fixed = t.copy(merchant = parsed.merchant, paymentMethodId = resolveMethod(pkg, parsed))
            if (fixed != t) dao.updateTxn(fixed)
        }
    }

    /**
     * "Monitorear esta app y registrar" desde el registro: agrega la app y registra las compras suyas
     * que ya habían llegado y se ignoraron por no estar monitoreada. Pasan por las mismas
     * verificaciones que una notificación nueva, así que no se duplican.
     */
    suspend fun monitorAndCapture(pkg: String) {
        prefs.addPackage(pkg)
        notificationLock.withLock {
            for (l in dao.logFor(pkg, NOT_MONITORED).sortedBy { it.timestamp }) {
                val id = NotificationIdentity(
                    key = "$pkg#log#${l.timestamp}#${"${l.title}|${l.text}".hashCode()}",
                    packageName = pkg, notifId = 0, tag = "log",
                )
                dao.deleteLog(l.id)
                handleLocked(id, l.title, l.text, l.timestamp)
            }
        }
    }

    private suspend fun handleLocked(id: NotificationIdentity, title: String?, text: String?, postTime: Long) {
        val pkg = id.packageName
        val settings = prefs.settings.value
        val monitored = pkg in settings.monitoredPackages
        val parsed = PaymentParser.parse(pkg, title, text)
        val now = System.currentTimeMillis()

        val result: String = when {
            // Identificación ya guardada: es la misma compra que la app volvió a publicar. Se ignora,
            // pero queda en el registro para poder revisar qué pasó.
            monitored && parsed != null && isRepeat(id, title, text) -> "Repetida (ya registrada), se ignoró"
            !monitored -> {
                // Solo se registra si parece un pago, para poder activar la app desde Ajustes.
                if (parsed == null) return
                NOT_MONITORED
            }
            !settings.autoCapture -> "Captura automática desactivada"
            parsed == null && PaymentParser.isRejected(title, text) -> "Compra rechazada o fallida, no se registró"
            parsed == null && PaymentParser.isForeign(title, text) ->
                "Compra en otra moneda, no se registró: agrégala a mano o sube el extracto para tener el valor en pesos"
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
                    runInTx {
                        if (merged != dup) dao.updateTxn(merged)
                        dao.insertSeen(id.toSeen(dup.id, now))
                    }
                    "Duplicado (ya registrado)"
                } else {
                    val rule = dao.rulesOnce().firstOrNull { parsed.merchant.contains(it.pattern, ignoreCase = true) }
                    val methodId = resolveMethod(pkg, parsed)
                    // El gasto y su identificación se guardan juntos: si la app se cerrara entre los
                    // dos pasos, la notificación se volvería a registrar como un gasto nuevo.
                    watchLimit(rule?.categoryId, postTime) { runInTx {
                        val txnId = dao.insertTxn(
                        Txn(
                            amount = parsed.amount,
                            merchant = parsed.merchant,
                            timestamp = postTime,
                            categoryId = rule?.categoryId,
                            pocketId = null, // las reglas solo ponen la categoría
                            paymentMethodId = methodId,
                            source = Txn.SOURCE_AUTO,
                            sourcePackage = pkg,
                            rawText = listOfNotNull(title, text).joinToString(" | "),
                        )
                        )
                        dao.insertSeen(id.toSeen(txnId, now))
                    } }
                    dao.trimSeen(now - 120L * 24 * 60 * 60 * 1000)
                    "Registrado: ${com.misgastos.ui.money(parsed.amount)} en ${parsed.merchant}"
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
                // Otra app (ej. Wallet y el banco): la misma compra solo si el comercio se parece (o
                // alguna no lo trae). Dos compras distintas del mismo valor quedan separadas: un
                // duplicado se ve y se borra, un gasto perdido no se ve.
                t.sourcePackage != pkg -> sameMerchant(t.merchant, parsed.merchant)
                id.tag == null -> dt <= sameApp && t.merchant.equals(parsed.merchant, ignoreCase = true)
                else -> false
            }
        }
    }
}

/**
 * Dos nombres de comercio de la misma compra vistos por apps distintas: "RAPPI RESTAURANTES" y
 * "Rappi", "DIDI*RIDES" y "DiDi". Si alguno no trae comercio, se aceptan.
 */
fun sameMerchant(a: String, b: String): Boolean {
    if (a == PaymentParser.UNKNOWN_MERCHANT || b == PaymentParser.UNKNOWN_MERCHANT || a.isBlank() || b.isBlank()) return true
    fun words(x: String) = personKey(x).replace(Regex("""[^a-z0-9]+"""), " ").split(" ").filter { it.length >= 3 }.toSet()
    val wa = words(a)
    val wb = words(b)
    if (wa.isEmpty() || wb.isEmpty()) return true
    return wa.any { x -> wb.any { y -> x == y || x.startsWith(y) || y.startsWith(x) } }
}

/** Campos que identifican una notificación en Android. */
private const val NOT_MONITORED = "App no monitoreada"

data class NotificationIdentity(
    val key: String,
    val packageName: String,
    val notifId: Int,
    val tag: String?,
    /**
     * Identificación de Android sin el texto, como se guardaba antes de la versión 2.2. Sirve para
     * reconocer un SMS ya registrado con la identificación vieja (solo si el texto es el mismo).
     */
    val legacyKey: String? = null,
) {
    companion object {
        /**
         * Identidad de una notificación de Android ([androidKey] es `StatusBarNotification.key`).
         * Las apps de mensajes (SMS) reutilizan la misma notificación para toda la conversación:
         * cada mensaje nuevo la actualiza con el mismo id y tag. Por eso la identidad incluye el
         * texto, salvo en las wallets, que ponen un tag único por compra y pueden republicarla.
         */
        fun of(pkg: String, androidKey: String, notifId: Int, tag: String?, title: String?, text: String?): NotificationIdentity {
            val isWallet = pkg == PaymentParser.GOOGLE_WALLET || pkg == PaymentParser.SAMSUNG_WALLET
            return NotificationIdentity(
                key = if (isWallet) androidKey else "$androidKey#${"$title|$text".hashCode()}",
                packageName = pkg, notifId = notifId, tag = tag,
                legacyKey = if (isWallet) null else androidKey,
            )
        }
    }

    fun toSeen(txnId: Long?, now: Long) =
        SeenNotification(key = key, txnId = txnId, timestamp = now, packageName = packageName, notifId = notifId, tag = tag)
}

/** Nombre sin tildes, mayúsculas ni espacios extra, para detectar duplicados ("julian" = "Julián"). */
fun personKey(name: String): String = java.text.Normalizer.normalize(name.trim(), java.text.Normalizer.Form.NFD)
    .replace(Regex("""\p{M}+"""), "").replace(Regex("""\s+"""), " ").lowercase()

/** Nombre de medio de pago comparable: sin tildes, mayúsculas, espacios ni "de"/"del". */
fun methodKey(name: String): String =
    personKey(name).split(" ").filter { it !in setOf("de", "del", "la", "el", "tarjeta", "credito", "debito") }
        .joinToString("")
        // "RappiCard" y "Rappi" son la misma tarjeta: la app de Rappi avisa como "Rappi" y los correos como "RappiCard".
        .removeSuffix("card").ifEmpty { personKey(name) }
