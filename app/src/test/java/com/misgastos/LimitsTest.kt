package com.misgastos

import com.misgastos.data.AiExport
import com.misgastos.data.Category
import com.misgastos.data.Limits
import com.misgastos.data.Txn
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

class LimitsTest {
    @Test fun levels() {
        assertEquals(0, Limits.levelOf(79_999, 100_000))
        assertEquals(80, Limits.levelOf(80_000, 100_000))
        assertEquals(100, Limits.levelOf(100_000, 100_000))
        assertEquals(100, Limits.levelOf(150_000, 100_000))
        assertEquals(0, Limits.levelOf(150_000, 0))
    }

    @Test fun alertsOnlyWhenCrossingUp() {
        assertEquals(80, Limits.crossed(100_000, 70_000, 85_000))
        assertEquals(100, Limits.crossed(100_000, 70_000, 120_000)) // salta directo al 100 %: un solo aviso
        assertEquals(100, Limits.crossed(100_000, 85_000, 100_000))
        assertNull(Limits.crossed(100_000, 85_000, 90_000))   // ya estaba en 80 %
        assertNull(Limits.crossed(100_000, 120_000, 130_000)) // ya se había pasado
        assertNull(Limits.crossed(100_000, 90_000, 50_000))   // bajó
    }

    @Test fun rowsCountMineAndSortByRatio() {
        val cats = listOf(
            Category(1, "Comida", 0, monthlyLimit = 100_000),
            Category(2, "Transporte", 0, monthlyLimit = 50_000),
            Category(3, "Otros", 0),
        )
        val txns = listOf(
            Txn(1, 60_000, "Rappi", 0, categoryId = 1),
            Txn(2, 45_000, "DiDi", 0, categoryId = 2),
            Txn(3, 10_000, "X", 0, categoryId = 3),
        )
        // De Rappi, 20.000 fueron prestados: cuentan 40.000.
        val rows = Limits.rows(cats, txns, mapOf(1L to 20_000L))
        assertEquals(listOf("Transporte", "Comida"), rows.map { it.category.name })
        assertEquals(40_000, rows[1].spent)
        assertEquals(80, rows[0].level)
    }

    @Test fun exportIncludesLimits() {
        val dec = YearMonth.of(2026, 12)
        val ts = dec.atDay(5).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val out = AiExport.build(
            dec, 1, false, LocalDate.of(2026, 12, 30),
            listOf(Txn(1, 90_000, "Rappi", ts, categoryId = 1)),
            emptyList(), emptyList(), listOf(Category(1, "Comida", 0, monthlyLimit = 100_000)),
            emptyList(), emptyList(), false,
        )
        assertTrue(out.contains("| Comida | 100.000 | 90.000 | 90 % |"))
    }
}
