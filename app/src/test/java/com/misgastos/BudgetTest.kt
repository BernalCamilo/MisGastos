package com.misgastos

import com.misgastos.data.Budget
import com.misgastos.data.Pocket
import com.misgastos.data.PocketBudget
import com.misgastos.data.Settings
import com.misgastos.data.Txn
import com.misgastos.data.accumulated
import com.misgastos.data.summarize
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.YearMonth

class BudgetTest {
    private val general = Pocket(1, "General", 0, 1_000_000, "2000-01", isDefault = true)
    private val lunch = Pocket(2, "Almuerzos", 0, 240_000, "2000-01")
    private val nov = YearMonth.of(2026, 11)
    private val oct = YearMonth.of(2026, 10)

    private fun txn(m: YearMonth, amount: Long, pocket: Long? = null) =
        Txn(amount = amount, merchant = "x", timestamp = Budget.monthStart(m) + 3_600_000, pocketId = pocket)

    @Test fun pocketsAddUp() {
        val txns = listOf(txn(nov, 200_000), txn(nov, 15_290, 2)).groupBy { Budget.monthOf(it.timestamp) }
        val s = summarize(nov, listOf(general, lunch), emptyList(), emptyList(), txns)
        // El presupuesto del mes es solo el principal; Almuerzos va aparte.
        assertEquals(1_000_000L, s.budget)
        assertEquals(200_000L, s.spent)
        assertEquals(800_000L, s.balance)
        assertEquals(215_290L, s.totalSpent)
        assertEquals(224_710L, s.pockets.first { it.pocket.id == 2L }.remaining)
    }

    @Test fun budgetCarriesForward() {
        val rows = listOf(PocketBudget(1, "2026-09", 800_000), PocketBudget(1, "2026-11", 1_200_000))
        assertEquals(1_000_000L, Budget.budgetFor(general, YearMonth.of(2026, 8), rows))
        assertEquals(800_000L, Budget.budgetFor(general, oct, rows))
        assertEquals(1_200_000L, Budget.budgetFor(general, YearMonth.of(2027, 3), rows))
    }

    @Test fun accumulatedBalance() {
        val txns = listOf(
            txn(oct, 1_100_000), txn(oct, 200_000, 2), // octubre: principal -100.000, sobran 40.000 de almuerzos (se pierden)
            txn(nov, 200_000), txn(nov, 300_000, 2),   // noviembre: principal +800.000, almuerzos excedido 60.000
        ).groupBy { Budget.monthOf(it.timestamp) }
        val settings = Settings(-100_000, oct, true, emptySet())
        // -100.000 + (-100.000) + (800.000 - 60.000) = 540.000
        assertEquals(540_000L, accumulated(settings, nov, listOf(general, lunch), emptyList(), txns))
    }
}
