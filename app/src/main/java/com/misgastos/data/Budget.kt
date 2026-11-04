package com.misgastos.data

import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId

/** Cálculos puros de presupuesto, sin dependencias de Android. */
object Budget {
    val zone: ZoneId = ZoneId.systemDefault()

    fun monthOf(timestamp: Long): YearMonth =
        YearMonth.from(Instant.ofEpochMilli(timestamp).atZone(zone))

    fun monthStart(m: YearMonth): Long = m.atDay(1).atStartOfDay(zone).toInstant().toEpochMilli()

    fun isActive(p: Pocket, m: YearMonth): Boolean {
        val s = m.toString()
        return p.startMonth <= s && (p.endMonth == null || s < p.endMonth)
    }

    /** Presupuesto vigente: la fila más reciente con mes <= m, o el presupuesto por defecto. */
    fun budgetFor(p: Pocket, m: YearMonth, rows: List<PocketBudget>): Long {
        val s = m.toString()
        return rows.filter { it.pocketId == p.id && it.month <= s }
            .maxByOrNull { it.month }?.amount ?: p.defaultBudget
    }

    fun totalBudget(pockets: List<Pocket>, m: YearMonth, rows: List<PocketBudget>): Long =
        pockets.filter { isActive(it, m) }.sumOf { budgetFor(it, m, rows) }
}

data class PocketRow(val pocket: Pocket, val budget: Long, val spent: Long) {
    val remaining get() = budget - spent
    val ratio get() = if (budget > 0) spent.toFloat() / budget else if (spent > 0) 1f else 0f
}

data class Slice(val name: String, val color: Long, val amount: Long)

/**
 * Resumen de un mes. [budget], [spent] y [balance] corresponden solo al bolsillo principal;
 * los demás bolsillos (ej. Almuerzos) se llevan aparte en [pockets] y su sobrante se pierde.
 */
data class MonthSummary(
    val month: YearMonth,
    val budget: Long,
    val spent: Long,
    /** Gasto de todos los bolsillos (para la dona de categorías). */
    val totalSpent: Long,
    val pockets: List<PocketRow>,
    val slices: List<Slice>,
    val txns: List<Txn>,
) {
    val balance get() = budget - spent
    val ratio get() = if (budget > 0) spent.toFloat() / budget else if (spent > 0) 1f else 0f
    val main get() = pockets.firstOrNull { it.pocket.isDefault }
    val others get() = pockets.filter { !it.pocket.isDefault }

    /**
     * Lo que aporta este mes al dinero acumulado: el balance del bolsillo principal, menos lo que
     * se haya pasado cualquier otro bolsillo (el sobrante de los demás se pierde).
     */
    val accumulatedDelta get() = balance + others.sumOf { minOf(0L, it.remaining) }
}

fun summarize(
    month: YearMonth,
    pockets: List<Pocket>,
    budgets: List<PocketBudget>,
    categories: List<Category>,
    txnsByMonth: Map<YearMonth, List<Txn>>,
): MonthSummary {
    val txns = txnsByMonth[month].orEmpty()
    val defaultId = pockets.firstOrNull { it.isDefault }?.id
    val spentByPocket = txns.groupBy { it.pocketId ?: defaultId }.mapValues { e -> e.value.sumOf { it.amount } }

    val active = pockets.filter { Budget.isActive(it, month) }
    val rows = active.map { PocketRow(it, Budget.budgetFor(it, month, budgets), spentByPocket[it.id] ?: 0L) }.toMutableList()
    // Gastos asignados a bolsillos que ya no están activos ese mes: se suman al por defecto.
    val orphan = spentByPocket.filterKeys { k -> active.none { it.id == k } }.values.sum()
    if (orphan > 0) {
        val i = rows.indexOfFirst { it.pocket.isDefault }
        if (i >= 0) rows[i] = rows[i].copy(spent = rows[i].spent + orphan)
    }

    val catById = categories.associateBy { it.id }
    val slices = txns.groupBy { it.categoryId?.takeIf { id -> id in catById } }
        .map { (catId, list) ->
            val c = catId?.let { catById[it] }
            Slice(c?.name ?: "Sin categoría", c?.color ?: 0xFF6F6E69, list.sumOf { it.amount })
        }
        .sortedByDescending { it.amount }

    val main = rows.firstOrNull { it.pocket.isDefault }
    return MonthSummary(
        month = month,
        budget = main?.budget ?: 0L,
        spent = main?.spent ?: 0L,
        totalSpent = txns.sumOf { it.amount },
        pockets = rows,
        slices = slices,
        txns = txns.sortedByDescending { it.timestamp },
    )
}

/**
 * Dinero acumulado = saldo inicial + aporte de cada mes desde el mes inicial hasta [upTo]
 * (incluido). Ver [MonthSummary.accumulatedDelta].
 */
fun accumulated(
    settings: Settings,
    upTo: YearMonth,
    pockets: List<Pocket>,
    budgets: List<PocketBudget>,
    txnsByMonth: Map<YearMonth, List<Txn>>,
): Long {
    var total = settings.initialBalance
    var m = settings.startMonth
    while (m <= upTo) {
        total += summarize(m, pockets, budgets, emptyList(), txnsByMonth).accumulatedDelta
        m = m.plusMonths(1)
    }
    return total
}
