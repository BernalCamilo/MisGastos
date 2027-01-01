package com.misgastos

import com.misgastos.data.AiExport
import com.misgastos.data.Budget
import com.misgastos.data.Category
import com.misgastos.data.Loan
import com.misgastos.data.PaymentMethod
import com.misgastos.data.Pocket
import com.misgastos.data.Txn
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class AiExportTest {
    private val dec = YearMonth.of(2026, 12)
    private fun ts(m: YearMonth, day: Int, h: Int = 12) =
        m.atDay(day).atTime(h, 0).atZone(Budget.zone).toInstant().toEpochMilli()

    private val pockets = listOf(
        Pocket(1, "General", 0, 1_000_000, "2026-01", isDefault = true),
        Pocket(2, "Almuerzos", 0, 240_000, "2026-01"),
    )
    private val cats = listOf(Category(1, "Comida", 0), Category(2, "Transporte", 0))
    private val methods = listOf(PaymentMethod(1, "Nu", 0, last4 = "1234"))
    private val txns = listOf(
        Txn(1, 50_000, "Rappi", ts(dec, 10), categoryId = 1, paymentMethodId = 1,
            rawText = "Compra aprobada tarjeta *1234", note = "cena con mi jefe"),
        Txn(2, 12_000, "DiDi | viaje", ts(dec, 11), categoryId = 2),
        Txn(3, 20_000, "Corrientazo", ts(dec, 12), categoryId = 1, pocketId = 2),
        Txn(4, 30_000, "Rappi", ts(dec.minusMonths(1), 5), categoryId = 1),
    )
    private val loans = listOf(Loan(1, txnId = 1, person = "María Pérez", amount = 25_000, createdAt = ts(dec, 10)))

    private fun build(months: Int = 3, list: Boolean = true) = AiExport.build(
        dec, months, list, LocalDate.of(2026, 12, 30), txns, pockets, emptyList(), cats, methods, loans,
        pocketsFromMain = false, accumulated = 500_000,
    )

    @Test fun startsWithAdvisorPromptAndSummary() {
        val out = build()
        assertTrue(out.startsWith("Actúa como mi asesor financiero personal"))
        assertTrue(out.contains("## Resumen · Diciembre 2026 (al 30 dic)"))
        assertTrue(out.contains("quedan 2 días"))
        // Rappi 50.000 con 25.000 prestados: me tocan 25.000.
        assertTrue(out.contains("Pagado por otros (préstamos) este mes: $25.000"))
        assertTrue(out.contains("pendiente por cobrar: $25.000 (1 persona)"))
        assertTrue(out.contains("Dinero acumulado"))
    }

    @Test fun categoriesComparePreviousMonths() {
        val out = build()
        assertTrue(out.contains("| Categoría | Dic | Nov | Oct | % de dic |"))
        // Comida dic = 25.000 (Rappi, lo mío) + 20.000 (Corrientazo) = 45.000; nov = 30.000.
        assertTrue(out.contains("| Comida | 45.000 | 30.000 | 0 |"))
        assertTrue(out.contains("| Total | 57.000 | 30.000 | 0 | |"))
    }

    @Test fun neverLeaksPrivateData() {
        val out = build()
        assertFalse(out.contains("1234"))
        assertFalse(out.contains("cena con mi jefe"))
        assertFalse(out.contains("Compra aprobada"))
        assertFalse(out.contains("María"))
    }

    @Test fun listIsOptionalAndTableSafe() {
        val withList = build()
        assertTrue(withList.contains("## Lista de gastos"))
        assertTrue(withList.contains("DiDi / viaje"))
        assertTrue(withList.contains("| Prestado |"))
        assertFalse(build(list = false).contains("## Lista de gastos"))
        assertFalse(build(months = 1).contains("| Nov |"))
    }
}
