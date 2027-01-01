package com.misgastos.statement

import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.abs

/** Lo mínimo de un gasto registrado que hace falta para comparar. */
data class AppExpense(
    val id: Long,
    val date: LocalDate,
    val amount: Long,
    val merchant: String,
    val methodId: Long?,
)

/** Resultado de comparar un extracto con los gastos registrados. */
data class Reconciliation(
    /** Coinciden (mismo valor, fecha cercana). */
    val matched: List<Pair<Movement, AppExpense>>,
    /** De los que coinciden, los que no tenían medio de pago: se les puede asignar la tarjeta. */
    val withoutMethod: List<Pair<Movement, AppExpense>>,
    /** Mismo gasto con otro valor (ej. registraste 45.000 y el extracto dice 45.250). */
    val differentAmount: List<Pair<Movement, AppExpense>>,
    /** Compras del extracto que no están en la app. */
    val missing: List<Movement>,
    /** Intereses, seguros y comisiones que no están en la app. */
    val missingFees: List<Movement>,
    /** Gastos de esta tarjeta en el periodo que el extracto no trae. Solo se informan. */
    val notInStatement: List<AppExpense>,
) {
    val hasDifferences: Boolean
        get() = withoutMethod.isNotEmpty() || differentAmount.isNotEmpty() || missing.isNotEmpty() ||
            missingFees.isNotEmpty() || notInStatement.isNotEmpty()
}

object Reconciler {
    /** Días de diferencia aceptados: el banco a veces registra la compra uno o dos días después. */
    const val DATE_TOLERANCE = 3L
    /** Para "valor distinto": fecha casi igual y hasta 15 % de diferencia en el valor. */
    private const val NEAR_DAYS = 1L
    private const val NEAR_RATIO = 0.15

    /**
     * Compara [statement] con [expenses]. Se consideran los gastos de la tarjeta ([methodId]) y los
     * que no tienen medio de pago; a estos últimos nunca se les reporta como "no está en el extracto".
     */
    fun reconcile(statement: Statement, expenses: List<AppExpense>, methodId: Long?): Reconciliation {
        val from = statement.periodStart.minusDays(Statement.OLD_PURCHASE_DAYS + DATE_TOLERANCE)
        val to = statement.periodEnd.plusDays(DATE_TOLERANCE)
        val candidates = expenses.filter {
            !it.date.isBefore(from) && !it.date.isAfter(to) &&
                (it.methodId == null || (methodId != null && it.methodId == methodId))
        }.toMutableList()

        val matched = mutableListOf<Pair<Movement, AppExpense>>()
        val pending = mutableListOf<Movement>()
        for (mv in statement.expenses.sortedBy { it.date }) {
            val best = candidates
                .filter { it.amount == mv.amount && days(it.date, mv.date) <= DATE_TOLERANCE }
                .minWithOrNull(compareBy<AppExpense>({ if (it.methodId == methodId) 0 else 1 }, { days(it.date, mv.date) }))
            if (best != null) { matched += mv to best; candidates.remove(best) } else pending += mv
        }

        val different = mutableListOf<Pair<Movement, AppExpense>>()
        val stillMissing = mutableListOf<Movement>()
        for (mv in pending) {
            val best = candidates
                .filter {
                    methodId != null && it.methodId == methodId && days(it.date, mv.date) <= NEAR_DAYS &&
                        abs(it.amount - mv.amount) <= mv.amount * NEAR_RATIO
                }
                .minByOrNull { abs(it.amount - mv.amount) }
            if (best != null) { different += mv to best; candidates.remove(best) } else stillMissing += mv
        }

        val notInStatement = candidates.filter {
            methodId != null && it.methodId == methodId &&
                !it.date.isBefore(statement.periodStart) && !it.date.isAfter(statement.periodEnd)
        }.sortedBy { it.date }

        return Reconciliation(
            matched = matched,
            withoutMethod = if (methodId == null) emptyList() else matched.filter { it.second.methodId == null },
            differentAmount = different,
            missing = stillMissing.filter { it.kind == MovementKind.PURCHASE },
            missingFees = stillMissing.filter { it.kind == MovementKind.FEE },
            notInStatement = notInStatement,
        )
    }

    private fun days(a: LocalDate, b: LocalDate) = abs(ChronoUnit.DAYS.between(a, b))

    /** "BOLD SA*LA AREPE" → "Bold Sa*la Arepe"; "DLO*DIDI" → "Dlo*didi". Texto legible para el comercio. */
    fun prettyMerchant(desc: String): String {
        val d = desc.replace(Regex("\\s+"), " ").trim()
        if (d.any { it.isLowerCase() }) return d
        return d.lowercase().split(' ').joinToString(" ") { w -> w.replaceFirstChar { it.titlecase() } }
    }
}
