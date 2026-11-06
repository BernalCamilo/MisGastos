package com.misgastos

import com.misgastos.data.Budget
import com.misgastos.data.Loan
import com.misgastos.data.lentByTxn
import com.misgastos.data.myAmount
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

    @Test fun loansCountOnlyMyShare() {
        // Pago la comida de dos: $100.000, presto $50.000 a un amigo.
        val dinner = txn(nov, 100_000).copy(id = 7)
        val lent = lentByTxn(listOf(Loan(txnId = 7, person = "Andrés", amount = 50_000, createdAt = 0)))
        val s = summarize(nov, listOf(general, lunch), emptyList(), emptyList(), mapOf(nov to listOf(dinner)), lent)
        assertEquals(50_000L, s.spent)
        assertEquals(50_000L, s.totalSpent)
        assertEquals(950_000L, s.balance)
        // Cuando paga, sigue contando solo mi parte (el préstamo pagado sigue restando).
        val paid = lentByTxn(listOf(Loan(txnId = 7, person = "Andrés", amount = 50_000, createdAt = 0, paidAt = 1)))
        assertEquals(50_000L, summarize(nov, listOf(general), emptyList(), emptyList(), mapOf(nov to listOf(dinner)), paid).spent)
        // Nunca negativo
        assertEquals(0L, myAmount(dinner, mapOf(7L to 150_000L)))
    }

    @Test fun pocketsFromMainDeductFromMonthBudget() {
        // General $200.000 + Almuerzos $300.000 (se pasa $60.000 de su presupuesto de $240.000).
        val txns = mapOf(nov to listOf(txn(nov, 200_000), txn(nov, 300_000, 2)))
        val separate = summarize(nov, listOf(general, lunch), emptyList(), emptyList(), txns)
        assertEquals(200_000L, separate.spent)
        assertEquals(800_000L, separate.balance)
        assertEquals(740_000L, separate.accumulatedDelta) // el exceso de Almuerzos sí se resta

        val fromMain = summarize(nov, listOf(general, lunch), emptyList(), emptyList(), txns, pocketsFromMain = true)
        assertEquals(1_000_000L, fromMain.budget)
        assertEquals(500_000L, fromMain.spent)
        assertEquals(500_000L, fromMain.balance)
        assertEquals(500_000L, fromMain.accumulatedDelta) // ya incluye todo, no se resta dos veces
        assertEquals(-60_000L, fromMain.pockets.first { it.pocket.id == 2L }.remaining)
        // El bolsillo General suma lo de todos los bolsillos.
        assertEquals(500_000L, fromMain.pockets.first { it.pocket.isDefault }.spent)
        assertEquals(500_000L, fromMain.pockets.first { it.pocket.isDefault }.remaining)
        // Apagado: General solo cuenta lo suyo.
        assertEquals(200_000L, separate.pockets.first { it.pocket.isDefault }.spent)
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
