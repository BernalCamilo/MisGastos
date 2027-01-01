package com.misgastos.statement

import java.time.LocalDate
import java.time.format.DateTimeFormatter

/** Qué es un renglón del extracto. Solo [PURCHASE] y [FEE] son gastos. */
enum class MovementKind { PURCHASE, FEE, PAYMENT, CREDIT }

data class Movement(
    val date: LocalDate,
    val description: String,
    /** Valor en pesos, sin decimales y siempre positivo. */
    val amount: Long,
    val kind: MovementKind,
    /** Cuota que se cobra ("3 de 12" → 3 y 12), si el extracto la trae. */
    val installment: Int? = null,
    val installments: Int? = null,
)

data class Statement(
    val bank: Bank,
    /** Últimos 4 dígitos de las tarjetas que aparecen en el extracto. */
    val cards: List<String>,
    val periodStart: LocalDate,
    val periodEnd: LocalDate,
    val movements: List<Movement>,
) {
    /** Gastos que corresponden a este periodo (sin pagos, cashback ni cuotas de compras anteriores). */
    val expenses: List<Movement>
        get() = movements.filter {
            (it.kind == MovementKind.PURCHASE || it.kind == MovementKind.FEE) &&
                !it.date.isBefore(periodStart.minusDays(OLD_PURCHASE_DAYS))
        }

    /** Identifica el extracto para saber si ya se subió. */
    val key: String get() = "${bank.name}|${cards.sorted().joinToString(",")}|$periodEnd"

    companion object {
        /** Una compra con fecha anterior a esto es de otro periodo (ej. la cuota 3 de 12 de octubre). */
        const val OLD_PURCHASE_DAYS = 5L
    }
}

enum class Bank(val label: String, val keywords: List<String>) {
    NU("Nu", listOf("nu")),
    OCCIDENTE("Banco de Occidente", listOf("occidente", "credencial")),
    RAPPICARD("RappiCard", listOf("rappi", "rappicard", "davivienda")),
}

/**
 * Lee el texto de un extracto de tarjeta de crédito. Cada banco tiene su propio formato;
 * si ninguno coincide devuelve null.
 */
object StatementParser {

    fun parse(text: String): Statement? {
        val t = text.replace('\u00A0', ' ').replace("\r", "")
        return when {
            t.contains("901.658.107-2") || t.contains("Nu Financiera") -> parseNu(t)
            t.contains("890.300.279-4") || t.contains("BANCO DE OCCIDENTE", ignoreCase = true) -> parseOccidente(t)
            t.contains("Davivienda", ignoreCase = true) && t.contains("Rappi", ignoreCase = true) -> parseRappiCard(t)
            else -> null
        }
    }

    // ---------------- Nu ----------------

    private val NU_DATE = "(\\d{1,2})\\s+(ENE|FEB|MAR|ABR|MAY|JUN|JUL|AGO|SEP|OCT|NOV|DIC)"

    private fun parseNu(t: String): Statement? {
        val cards = Regex("(?:[·•∙*]\\s*){4}(\\d{4})").findAll(t).map { it.groupValues[1] }.distinct().toList()
        val cut = Regex("Fecha de corte\\s+$NU_DATE\\s+(\\d{4})", RegexOption.IGNORE_CASE).find(t)
            ?.let { nuDate(it.groupValues[1], it.groupValues[2], it.groupValues[3].toInt()) } ?: return null
        val period = Regex("Periodo facturado\\s+$NU_DATE\\s+(\\d{4})\\s*-\\s*$NU_DATE", RegexOption.IGNORE_CASE).find(t)
        val start = period?.let { nuDate(it.groupValues[1], it.groupValues[2], it.groupValues[3].toInt()) }
            ?: cut.minusMonths(1)
        val end = period?.let {
            val d = nuDate(it.groupValues[4], it.groupValues[5], start.year)
            if (d.isBefore(start)) d.plusYears(1) else d
        } ?: cut

        // "26 NOV 2026 Amazon.Com $190.585,00 1 de 1 ..." (fecha, año y descripción pueden venir en renglones distintos)
        val row = Regex("$NU_DATE\\s+(\\d{4})\\s+([^$\\n]+?)\\s+\\$([\\d.]+,\\d{2})(?:\\s+(\\d+)\\s+de\\s+(\\d+))?")
        val movements = row.findAll(t).mapNotNull { m ->
            val g = m.groupValues
            val desc = g[4].trim()
            val amount = money(g[5]) ?: return@mapNotNull null
            val kind = when {
                desc.equals("Pago", true) || desc.startsWith("Pago ", true) -> MovementKind.PAYMENT
                desc.contains("devoluci", true) || desc.contains("abono", true) -> MovementKind.CREDIT
                isFee(desc) -> MovementKind.FEE
                else -> MovementKind.PURCHASE
            }
            Movement(nuDate(g[1], g[2], g[3].toInt()), desc, amount, kind, g[6].toIntOrNull(), g[7].toIntOrNull())
        }.toList()
        return Statement(Bank.NU, cards, start, end, movements)
    }

    private val MONTHS = listOf("ENE", "FEB", "MAR", "ABR", "MAY", "JUN", "JUL", "AGO", "SEP", "OCT", "NOV", "DIC")

    private fun nuDate(day: String, month: String, year: Int): LocalDate =
        LocalDate.of(year, MONTHS.indexOf(month.uppercase()) + 1, day.toInt())

    // ---------------- Banco de Occidente ----------------

    private fun parseOccidente(t: String): Statement? {
        val cut = Regex("FECHA DE CORTE\\s*:\\s*(\\d{2})/(\\d{2})/(\\d{4})").find(t)
            ?.let { LocalDate.of(it.groupValues[3].toInt(), it.groupValues[2].toInt(), it.groupValues[1].toInt()) }
            ?: return null
        val cards = Regex("TARJETA\\s+No\\.?\\s*([\\d*\\-]+)").findAll(t)
            .map { it.groupValues[1].filter(Char::isDigit).takeLast(4) }
            .filter { it.length == 4 }.distinct().toList()
        // DESCRIPCIÓN  No.COMPTE  [CIUDAD]  DD/MM  VALOR COMPRA  CARGOS Y ABONOS  SALDO DIFERIDO  PLAZO  CUOTAS  FACT.PEND  TASA
        val num = "(-?[\\d,]+\\.\\d{2})"
        val row = Regex(
            "^\\s*(.+?)\\s+(\\d{6})\\s+(?:([A-Z][A-Z .]*?)\\s+)?(\\d{2})/(\\d{2})\\s+$num\\s+$num\\s+$num\\s+(\\d+)\\s+(\\d+)\\s+(\\d+)\\s+[\\d.]+\\s*$",
            RegexOption.MULTILINE,
        )
        val movements = row.findAll(t).mapNotNull { m ->
            val g = m.groupValues
            val desc = g[1].trim()
            val month = g[5].toInt()
            val year = if (month > cut.monthValue) cut.year - 1 else cut.year
            val date = runCatching { LocalDate.of(year, month, g[4].toInt()) }.getOrNull() ?: return@mapNotNull null
            val purchase = usMoney(g[6]) ?: 0
            val charge = usMoney(g[7]) ?: 0
            val kind = when {
                desc.contains("GRACIAS POR SU PAGO", true) || desc.startsWith("PAGO", true) -> MovementKind.PAYMENT
                desc.contains("CASHBACK", true) || (purchase == 0L && charge < 0) -> MovementKind.CREDIT
                isFee(desc) -> MovementKind.FEE
                else -> MovementKind.PURCHASE
            }
            val amount = kotlin.math.abs(if (purchase != 0L) purchase else charge)
            if (amount == 0L) return@mapNotNull null
            Movement(date, desc, amount, kind)
        }.toList()
        return Statement(Bank.OCCIDENTE, cards, cut.minusMonths(1).plusDays(1), cut, movements)
    }

    // ---------------- RappiCard (Davivienda) ----------------

    private val SPANISH_DATE = DateTimeFormatter.ofPattern("d MMM yyyy", java.util.Locale.forLanguageTag("es-CO"))

    private fun parseRappiCard(t: String): Statement? {
        val period = Regex("Periodo de\\s+facturaci.n\\s+(\\d{1,2} \\p{L}{3}\\.? \\d{4})\\s+(\\d{1,2} \\p{L}{3}\\.? \\d{4})", RegexOption.IGNORE_CASE).find(t)
            ?: return null
        val start = spanishDate(period.groupValues[1]) ?: return null
        val end = spanishDate(period.groupValues[2]) ?: return null
        val cards = buildList {
            Regex("Virtual\\s+\\d{6}\\*+(\\d{4})").find(t)?.let { add(it.groupValues[1]) }
            Regex("F.sica\\s+\\*\\s*(\\d{4})").find(t)?.let { add(it.groupValues[1]) }
        }.distinct()

        // Las compras van antes de la sección "Abonos"; la descripción puede ocupar dos renglones.
        val abonosAt = Regex("^\\s*Abonos\\s*$", RegexOption.MULTILINE).find(t)?.range?.first ?: t.length
        val purchasesText = t.substring(0, abonosAt)
        val restText = t.substring(abonosAt)
        val date = "(\\d{4})-(\\d{2})-(\\d{2})"
        val money = "\\$([\\d.]+,\\d{2})"
        val purchaseRow = Regex("$date\\s+((?:(?!\\d{4}-\\d{2}-\\d{2})[^$])+?)\\s+$money\\s+$money\\s+(\\d+)\\s+de\\s+(\\d+)")
        val movements = purchaseRow.findAll(purchasesText).mapNotNull { m ->
            val g = m.groupValues
            val desc = g[4].replace(Regex("\\s+"), " ").trim()
            val amount = money(g[5]) ?: return@mapNotNull null
            Movement(
                LocalDate.of(g[1].toInt(), g[2].toInt(), g[3].toInt()), desc, amount,
                if (isFee(desc)) MovementKind.FEE else MovementKind.PURCHASE,
                g[7].toIntOrNull(), g[8].toIntOrNull(),
            )
        }.toMutableList()
        // Abonos y devoluciones: un solo valor por renglón.
        val devAt = restText.indexOf("Devoluciones")
        Regex("$date\\s+([^$\\n]+?)\\s+$money").findAll(restText).forEach { m ->
            val g = m.groupValues
            val amount = money(g[5]) ?: return@forEach
            val kind = if (devAt >= 0 && m.range.first > devAt) MovementKind.CREDIT else MovementKind.PAYMENT
            movements += Movement(LocalDate.of(g[1].toInt(), g[2].toInt(), g[3].toInt()), g[4].trim(), amount, kind)
        }
        return Statement(Bank.RAPPICARD, cards, start, end, movements)
    }

    private fun spanishDate(s: String): LocalDate? {
        val clean = s.replace(".", "").lowercase().trim()
        return runCatching { LocalDate.parse(clean, SPANISH_DATE) }.getOrNull()
            ?: Regex("(\\d{1,2}) (\\p{L}{3}) (\\d{4})").find(clean)?.let {
                val i = MONTHS.indexOf(it.groupValues[2].uppercase())
                if (i < 0) null else LocalDate.of(it.groupValues[3].toInt(), i + 1, it.groupValues[1].toInt())
            }
    }

    // ---------------- Utilidades ----------------

    private fun isFee(desc: String): Boolean {
        val d = desc.uppercase()
        return listOf("SEGURO", "INTERES", "INTERÉS", "CUOTA DE MANEJO", "CUOTA MANEJO", "COMISION", "COMISIÓN", "GMF", "4X1000", "IVA ")
            .any { d.contains(it) }
    }

    /** "$2.349.900,00" / "425.015,23" → pesos redondeados. */
    fun money(s: String): Long? =
        s.replace("$", "").replace(".", "").replace(',', '.').trim().toBigDecimalOrNull()
            ?.setScale(0, java.math.RoundingMode.HALF_UP)?.toLong()

    /** "1,147.23" / "-350,000.00" (formato de Occidente) → pesos redondeados, con signo. */
    fun usMoney(s: String): Long? =
        s.replace(",", "").trim().toBigDecimalOrNull()?.setScale(0, java.math.RoundingMode.HALF_UP)?.toLong()
}
