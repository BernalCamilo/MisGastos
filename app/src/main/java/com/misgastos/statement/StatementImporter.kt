package com.misgastos.statement

import com.misgastos.data.AppDao
import com.misgastos.data.Category
import com.misgastos.data.PaymentMethod
import com.misgastos.data.Prefs
import com.misgastos.data.Repository
import com.misgastos.data.Txn
import com.misgastos.data.personKey
import java.time.LocalDate
import java.time.ZoneId

/** Lo que se muestra antes de aplicar: el extracto, la tarjeta elegida y las diferencias. */
data class StatementPreview(
    val statement: Statement,
    /** Medio de pago de la app que corresponde a la tarjeta; null = todavía no existe. */
    val methodId: Long?,
    val result: Reconciliation,
    /** Cuándo se subió este mismo extracto antes, si ya se había subido. */
    val importedBefore: Long?,
)

/** Qué aplicar de la revisión (índices dentro de cada lista de [Reconciliation]). */
data class StatementChoices(
    val missing: Set<Int>,
    val fees: Set<Int>,
    val amounts: Set<Int>,
    val assignMethod: Set<Int>,
)

class StatementImporter(private val dao: AppDao, private val repo: Repository, private val prefs: Prefs) {

    private val zone = ZoneId.systemDefault()

    /** Medio de pago que mejor corresponde al extracto: por los 4 dígitos y, si no, por el nombre del banco. */
    suspend fun guessMethod(st: Statement): Long? {
        val methods = dao.paymentMethodsOnce()
        methods.firstOrNull { it.last4 != null && it.last4 in st.cards }?.let { return it.id }
        return methods.firstOrNull { m ->
            val words = personKey(m.name).split(Regex("[^a-z0-9]+"))
            st.bank.keywords.any { it in words }
        }?.id
    }

    suspend fun preview(st: Statement, methodId: Long?): StatementPreview {
        val from = st.periodStart.minusDays(Statement.OLD_PURCHASE_DAYS + Reconciler.DATE_TOLERANCE + 1)
        val expenses = dao.txnsSince(millis(from)).map {
            AppExpense(it.id, LocalDate.ofInstant(java.time.Instant.ofEpochMilli(it.timestamp), zone), it.amount, it.merchant, it.paymentMethodId)
        }
        return StatementPreview(st, methodId, Reconciler.reconcile(st, expenses, methodId), prefs.statementImportedAt(st.key))
    }

    /** Crea el medio de pago para la tarjeta del extracto (ej. "Nu" o "Banco de Occidente 1234"). */
    suspend fun createMethod(st: Statement): Long {
        val single = st.cards.singleOrNull()
        val name = if (single != null && st.bank != Bank.NU) "${st.bank.label} $single" else st.bank.label
        return repo.saveMethod(PaymentMethod(name = name, color = METHOD_COLOR, last4 = single))
    }

    /** Aplica solo lo elegido y devuelve cuántos cambios hizo. */
    suspend fun apply(p: StatementPreview, c: StatementChoices): Int {
        val r = p.result
        val rules = dao.rulesOnce()
        var changes = 0
        r.missing.forEachIndexed { i, mv ->
            if (i !in c.missing) return@forEachIndexed
            val merchant = Reconciler.prettyMerchant(mv.description)
            val rule = rules.firstOrNull { merchant.contains(it.pattern, true) || mv.description.contains(it.pattern, true) }
            repo.saveTxn(newTxn(p, mv, merchant, rule?.categoryId), rememberForMerchant = false)
            changes++
        }
        if (c.fees.isNotEmpty()) {
            val feeCat = feeCategory()
            r.missingFees.forEachIndexed { i, mv ->
                if (i !in c.fees) return@forEachIndexed
                repo.saveTxn(newTxn(p, mv, Reconciler.prettyMerchant(mv.description), feeCat), rememberForMerchant = false)
                changes++
            }
        }
        r.differentAmount.forEachIndexed { i, (mv, app) ->
            if (i !in c.amounts) return@forEachIndexed
            dao.txnById(app.id)?.let {
                dao.updateTxn(it.copy(amount = mv.amount, paymentMethodId = it.paymentMethodId ?: p.methodId)); changes++
            }
        }
        r.withoutMethod.forEachIndexed { i, (_, app) ->
            if (i !in c.assignMethod || p.methodId == null) return@forEachIndexed
            dao.txnById(app.id)?.let { dao.updateTxn(it.copy(paymentMethodId = p.methodId)); changes++ }
        }
        prefs.markStatementImported(p.statement.key, System.currentTimeMillis())
        return changes
    }

    private fun newTxn(p: StatementPreview, mv: Movement, merchant: String, categoryId: Long?) = Txn(
        amount = mv.amount,
        merchant = merchant,
        timestamp = millis(mv.date) + 12L * 60 * 60 * 1000,
        categoryId = categoryId,
        paymentMethodId = p.methodId,
        source = Txn.SOURCE_STATEMENT,
        rawText = "Extracto ${p.statement.bank.label}: ${mv.description}",
    )

    private suspend fun feeCategory(): Long =
        dao.categoriesOnce().firstOrNull { personKey(it.name) == personKey(FEE_CATEGORY) }?.id
            ?: repo.saveCategory(Category(name = FEE_CATEGORY, color = FEE_COLOR))

    private fun millis(d: LocalDate) = d.atStartOfDay(zone).toInstant().toEpochMilli()

    companion object {
        const val FEE_CATEGORY = "Cargos bancarios"
        private const val FEE_COLOR = 0xFF8A6D3BL
        private const val METHOD_COLOR = 0xFF2E7D5BL
    }
}
