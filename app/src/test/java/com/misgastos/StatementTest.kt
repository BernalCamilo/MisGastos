package com.misgastos

import com.misgastos.statement.AppExpense
import com.misgastos.statement.Bank
import com.misgastos.statement.MovementKind
import com.misgastos.statement.Reconciler
import com.misgastos.statement.StatementParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** Extractos inventados con el mismo formato que los reales (sin datos de nadie). */
class StatementTest {

    private val nu = """
        Hola, Ana
        Ana Prueba Tus tarjetas
        • • • • 1111 • • • • 2222
        Tarjeta virtual
        Tarjeta física
        Fecha de corte
        12 DIC 2026
        Periodo facturado
        11 NOV 2026 - 11 DIC
        NIT 901.658.107-2
        Fecha Descripción Valor Cuotas Valor
        01 DIC
        2026
        Pago ${'$'}400.000,50 ${'$'}0,00 ${'$'}0,00
         A capital ${'$'}400.000,50
        26 NOV
        2026
        Amazon.Com ${'$'}190.000,00 1 de 1 ${'$'}190.000,00 2.07% ${'$'}0,00 ${'$'}190.000,00 ${'$'}0,00
        11 NOV
        2026
        Tienda Uno ${'$'}100.000,00 1 de 1 ${'$'}100.000,00 2.07% ${'$'}0,00 ${'$'}100.000,00 ${'$'}0,00
    """.trimIndent()

    private val occidente = """
        BANCO DE OCCIDENTE S.A.
        NUEVOS CONSUMOS FACTURADOS
        TIENDA PRUEBA 001373 CALI 19/11 212,072.00 0.00 0.00 1 0 1 28.19
        CASHBACK OFERTA DE VALO 861099 R TC 23/11 0.00 -1,147.23 0.00 0 0 0 0.00
        BOLD SA*LA PRUEBA 000000 24/11 441,000.00 23,510.11 0.00 1 1 0 29.12
        GRACIAS POR SU PAGO 687854 01/12 0.00 -350,000.00 0.00 0 0 0 0.00
        ADOBE 243462 BOGOTA DC 03/12 29,374.00 29,374.00 0.00 1 1 0 29.12
        SEGURO VIDA DEUDOR 086052 16/12 2,250.00 2,250.00 0.00 0 0 0 0.00
        TARJETA No. 123456-*-*****0-999
        FECHA DE CORTE : 16/12/2026
    """.trimIndent()

    private val rappi = """
        Producto emitido por Davivienda S.A.
        Número de tarjeta Virtual 491626******1234
        Número de tarjeta Física * 5678
        2026-10-28 MERCADO
        PAGO*MERCADOPA
        ${'$'}2.349.900,00 ${'$'}195.825,00 3 de 12 ${'$'}1.762.425,00 0,00% M.V.
        ${'$'}0,00
        2026-11-30 NOVAVENTA ${'$'}1.500,00 ${'$'}1.500,00 1 de 1 ${'$'}0,00 0,00% M.V.
        ${'$'}0,00
        2026-12-03 BOLD SA*PRUEBA ${'$'}139.000,00 ${'$'}139.000,00 1 de 1 ${'$'}0,00 0,00% M.V.
        2026-12-04 FARMATODO
        VALLE DE LILI
        ${'$'}13.700,00 ${'$'}13.700,00 1 de 1 ${'$'}0,00 0,00% M.V.
        Total ${'$'}350.025,00 ${'$'}0,00
        Abonos
        Fecha Descripción Valor transacción
        2026-12-08 PAGOS POR PSE ${'$'}3.556.233,00
        Total ${'$'}3.556.233,00
        Devoluciones
        Periodo de
        facturación
        01 dic 2026
        30 dic 2026
        Pasa tu cashback a RappiCuenta
    """.trimIndent()

    @Test fun readsNu() {
        val s = StatementParser.parse(nu)!!
        assertEquals(Bank.NU, s.bank)
        assertEquals(listOf("1111", "2222"), s.cards)
        assertEquals(LocalDate.of(2026, 11, 11), s.periodStart)
        assertEquals(LocalDate.of(2026, 12, 11), s.periodEnd)
        assertEquals(listOf(190_000L, 100_000L), s.expenses.map { it.amount })
        // El pago no es un gasto.
        assertEquals(400_001L, s.movements.single { it.kind == MovementKind.PAYMENT }.amount)
    }

    @Test fun readsOccidente() {
        val s = StatementParser.parse(occidente)!!
        assertEquals(Bank.OCCIDENTE, s.bank)
        assertEquals(listOf("0999"), s.cards)
        assertEquals(LocalDate.of(2026, 11, 17), s.periodStart)
        // La compra de Bold se compara por el valor de compra, no por lo que cobran este mes.
        assertEquals(listOf(212_072L, 441_000L, 29_374L, 2_250L), s.expenses.map { it.amount })
        assertEquals(MovementKind.FEE, s.expenses.last().kind)
        assertEquals(LocalDate.of(2026, 11, 19), s.expenses.first().date)
        assertEquals(1, s.movements.count { it.kind == MovementKind.CREDIT })
        assertEquals(1, s.movements.count { it.kind == MovementKind.PAYMENT })
    }

    @Test fun readsRappiCard() {
        val s = StatementParser.parse(rappi)!!
        assertEquals(Bank.RAPPICARD, s.bank)
        assertEquals(listOf("1234", "5678"), s.cards)
        assertEquals(LocalDate.of(2026, 12, 1), s.periodStart)
        assertEquals(LocalDate.of(2026, 12, 30), s.periodEnd)
        // La cuota 3 de 12 de octubre no es un gasto de este periodo; la del 30 nov sí.
        assertEquals(listOf(1_500L, 139_000L, 13_700L), s.expenses.map { it.amount })
        assertEquals("FARMATODO VALLE DE LILI", s.expenses.last().description)
        assertEquals(MovementKind.PAYMENT, s.movements.single { it.amount == 3_556_233L }.kind)
    }

    @Test fun unknownBank() {
        assertNull(StatementParser.parse("Extracto Bancolombia\nCompra 10.000"))
    }

    @Test fun reconcileFindsDifferences() {
        val s = StatementParser.parse(rappi)!!
        val card = 7L
        val d = { day: Int -> LocalDate.of(2026, 12, day) }
        val app = listOf(
            AppExpense(1, d(4), 139_000, "Bold", null),          // coincide (un día después) y no tiene tarjeta
            AppExpense(2, d(4), 13_000, "Farmatodo", card),      // valor distinto
            AppExpense(3, d(10), 50_000, "Efectivo?", card),     // no está en el extracto
            AppExpense(4, d(10), 50_000, "Otra tarjeta", 9L),    // de otra tarjeta: no se toca
        )
        val r = Reconciler.reconcile(s, app, card)
        assertEquals(listOf(1L), r.matched.map { it.second.id })
        assertEquals(listOf(1L), r.withoutMethod.map { it.second.id })
        assertEquals(listOf(2L), r.differentAmount.map { it.second.id })
        assertEquals(listOf(1_500L), r.missing.map { it.amount })
        assertEquals(listOf(3L), r.notInStatement.map { it.id })
        assertTrue(r.hasDifferences)
    }

    @Test fun reconcileAllMatch() {
        val s = StatementParser.parse(nu)!!
        val app = listOf(
            AppExpense(1, LocalDate.of(2026, 11, 26), 190_000, "Amazon", 3L),
            AppExpense(2, LocalDate.of(2026, 11, 12), 100_000, "Tienda", 3L),
        )
        val r = Reconciler.reconcile(s, app, 3L)
        assertFalse(r.hasDifferences)
        assertEquals(2, r.matched.size)
    }

    @Test fun moneyFormats() {
        assertEquals(425_015L, StatementParser.money("$425.015,23"))
        assertEquals(-1_147L, StatementParser.usMoney("-1,147.23"))
        assertEquals("Bold Sa*la Arepe", Reconciler.prettyMerchant("BOLD SA*LA  AREPE"))
        assertNotNull(Reconciler.prettyMerchant("Amazon.Com"))
    }
}
