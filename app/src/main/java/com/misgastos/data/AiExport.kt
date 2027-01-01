package com.misgastos.data

import java.text.NumberFormat
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Arma el texto que se comparte con una IA (Claude, ChatGPT…) para que actúe como asesor financiero.
 *
 * Privacidad: no incluye el texto de las notificaciones o correos, dígitos de tarjetas, notas de los
 * gastos ni nombres de las personas a las que se presta (solo cuántas son y cuánto deben).
 */
object AiExport {
    private val CO = Locale("es", "CO")
    private val nf = NumberFormat.getIntegerInstance(CO)
    private val monthFmt = DateTimeFormatter.ofPattern("MMMM yyyy", CO)
    private val shortMonthFmt = DateTimeFormatter.ofPattern("MMM", CO)
    private val dayFmt = DateTimeFormatter.ofPattern("d MMM", CO)
    private val timeFmt = DateTimeFormatter.ofPattern("HH:mm", CO)

    const val TOP_MERCHANTS = 15

    val PROMPT = """
        Actúa como mi asesor financiero personal. Vivo en Colombia y los montos están en pesos colombianos (COP). Abajo están mis gastos exportados de mi app "Mis Gastos".

        Quiero que:
        1. Me digas en qué se me va más la plata y qué se está saliendo de control.
        2. Encuentres gastos hormiga (pequeños y frecuentes) y cobros recurrentes o suscripciones.
        3. Compares este mes con los anteriores: qué subió, qué bajó y por qué podría ser.
        4. Me des de 3 a 5 acciones concretas, con cuánto ahorraría al mes con cada una.
        5. Me propongas un presupuesto realista por categoría para el próximo mes.
        Sé directo y usa mis números. Si te falta información, pregúntame antes de suponer.
    """.trimIndent()

    fun build(
        month: YearMonth,
        /** Cuántos meses incluir, contando [month] (1, 3 o 6). */
        months: Int,
        includeList: Boolean,
        today: LocalDate,
        txns: List<Txn>,
        pockets: List<Pocket>,
        budgets: List<PocketBudget>,
        categories: List<Category>,
        methods: List<PaymentMethod>,
        loans: List<Loan>,
        pocketsFromMain: Boolean,
        accumulated: Long? = null,
    ): String {
        val lent = lentByTxn(loans)
        val byMonth = txns.groupBy { Budget.monthOf(it.timestamp) }
        val period = (0 until months.coerceAtLeast(1)).map { month.minusMonths(it.toLong()) } // más reciente primero
        val sums = period.associateWith { summarize(it, pockets, budgets, categories, byMonth, lent, pocketsFromMain) }
        val cur = sums.getValue(month)
        fun mine(t: Txn) = myAmount(t, lent)
        val catName = categories.associate { it.id to it.name }
        val methodName = methods.associate { it.id to it.name }
        val pocketName = pockets.associate { it.id to it.name }
        val defaultPocket = pockets.firstOrNull { it.isDefault }?.name ?: "Principal"

        val sb = StringBuilder()
        sb.appendLine(PROMPT).appendLine()

        // ---------- Resumen del mes ----------
        val asOf = if (month == YearMonth.from(today)) " (al ${today.format(dayFmt).clean()})" else ""
        sb.appendLine("## Resumen · ${monthName(month)}$asOf")
        val mainName = cur.main?.pocket?.name ?: defaultPocket
        val budgetLabel = if (pocketsFromMain) "Presupuesto del mes" else "Presupuesto del mes (bolsillo $mainName)"
        sb.appendLine("- $budgetLabel: ${money(cur.budget)}")
        sb.appendLine("- Gastado por mí en ese presupuesto: ${money(cur.spent)} (${pct(cur.spent, cur.budget)})")
        if (cur.totalSpent != cur.spent) sb.appendLine("- Gastado por mí en todos los bolsillos: ${money(cur.totalSpent)}")
        val lentMonth = cur.txns.sumOf { lent[it.id] ?: 0L }
        val pending = loans.filter { it.paidAt == null }
        val pendingPeople = pending.map { it.personId ?: it.person }.toSet().size
        if (lentMonth > 0 || pending.isNotEmpty()) {
            val p = if (pending.isEmpty()) "" else " · pendiente por cobrar: ${money(pending.sumOf { it.amount })} " +
                "($pendingPeople ${if (pendingPeople == 1) "persona" else "personas"})"
            sb.appendLine("- Pagado por otros (préstamos) este mes: ${money(lentMonth)}$p")
        }
        val left = cur.balance
        val daysLine = if (month == YearMonth.from(today)) {
            val d = month.lengthOfMonth() - today.dayOfMonth + 1
            " · quedan $d ${if (d == 1) "día" else "días"}"
        } else ""
        sb.appendLine(if (left >= 0) "- Disponible: ${money(left)}$daysLine" else "- Me pasé del presupuesto por: ${money(-left)}$daysLine")
        if (accumulated != null) sb.appendLine("- Dinero acumulado (ahorro de meses anteriores incluido): ${money(accumulated)}")
        sb.appendLine()

        // ---------- Bolsillos ----------
        if (cur.pockets.isNotEmpty()) {
            sb.appendLine("## Bolsillos")
            sb.appendLine("| Bolsillo | Presupuesto | Gastado | Quedan |")
            sb.appendLine("|---|---|---|---|")
            cur.pockets.forEach { r ->
                sb.appendLine("| ${cell(r.pocket.name)} | ${number(r.budget)} | ${number(r.spent)} | ${number(r.remaining)} |")
            }
            if (pocketsFromMain && cur.pockets.size > 1) {
                sb.appendLine("Los demás bolsillos son límites dentro del presupuesto del mes.")
            }
            sb.appendLine()
        }

        // ---------- Por categoría ----------
        val catLabel = if (period.size == 1) "Por categoría" else "Por categoría (últimos ${period.size} meses)"
        sb.appendLine("## $catLabel")
        val names = LinkedHashSet<String>()
        cur.slices.forEach { names += it.name }
        period.drop(1).forEach { m -> sums.getValue(m).slices.forEach { names += it.name } }
        if (names.isEmpty()) {
            sb.appendLine("Sin gastos en el periodo.")
        } else {
            val head = period.joinToString(" | ") { shortMonth(it) }
            sb.appendLine("| Categoría | $head | % de ${shortMonth(month).lowercase()} |")
            sb.appendLine("|---|" + period.joinToString("") { "---|" } + "---|")
            names.forEach { n ->
                val vals = period.map { m -> sums.getValue(m).slices.firstOrNull { it.name == n }?.amount ?: 0L }
                sb.appendLine("| ${cell(n)} | ${vals.joinToString(" | ") { number(it) }} | ${pct(vals.first(), cur.totalSpent)} |")
            }
            sb.appendLine("| Total | ${period.joinToString(" | ") { number(sums.getValue(it).totalSpent) }} | |")
        }
        sb.appendLine()

        // ---------- Límites ----------
        val limitRows = Limits.rows(categories, cur.txns, lent)
        if (limitRows.isNotEmpty()) {
            sb.appendLine("## Límites por categoría (${monthName(month).substringBefore(' ').lowercase()})")
            sb.appendLine("| Categoría | Límite | Gastado | % |")
            sb.appendLine("|---|---|---|---|")
            limitRows.forEach { r ->
                sb.appendLine("| ${cell(r.category.name)} | ${number(r.limit)} | ${number(r.spent)} | ${pct(r.spent, r.limit)} |")
            }
            sb.appendLine()
        }

        // ---------- Comercios ----------
        val monthTxns = cur.txns
        if (monthTxns.isNotEmpty()) {
            sb.appendLine("## Comercios donde más gasto (${monthName(month).substringBefore(' ').lowercase()})")
            sb.appendLine("| Comercio | Veces | Total | Promedio |")
            sb.appendLine("|---|---|---|---|")
            monthTxns.groupBy { it.merchant.trim().lowercase() }
                .map { (_, l) -> Triple(l.first().merchant.trim(), l.size, l.sumOf(::mine)) }
                .filter { it.third > 0 }
                .sortedByDescending { it.third }
                .take(TOP_MERCHANTS)
                .forEach { (n, c, total) -> sb.appendLine("| ${cell(n)} | $c | ${number(total)} | ${number(total / c)} |") }
            sb.appendLine()

            sb.appendLine("## Medios de pago (${monthName(month).substringBefore(' ').lowercase()})")
            sb.appendLine("| Medio | Veces | Total |")
            sb.appendLine("|---|---|---|")
            monthTxns.groupBy { it.paymentMethodId?.let(methodName::get) ?: "Sin medio" }
                .map { (n, l) -> Triple(n, l.size, l.sumOf(::mine)) }
                .sortedByDescending { it.third }
                .forEach { (n, c, total) -> sb.appendLine("| ${cell(n)} | $c | ${number(total)} |") }
            sb.appendLine()
        }

        // ---------- Lista de gastos ----------
        if (includeList) {
            val all = period.flatMap { sums.getValue(it).txns }.sortedByDescending { it.timestamp }
            if (all.isNotEmpty()) {
                val showLent = all.any { (lent[it.id] ?: 0L) > 0 }
                sb.appendLine("## Lista de gastos")
                sb.appendLine("| Fecha | Valor | Comercio | Categoría | Bolsillo | Medio |" + if (showLent) " Prestado |" else "")
                sb.appendLine("|---|---|---|---|---|---|" + if (showLent) "---|" else "")
                all.forEach { t ->
                    val at = Instant.ofEpochMilli(t.timestamp).atZone(Budget.zone)
                    val date = "${at.format(dayFmt).clean()} ${at.format(timeFmt)}"
                    val cat = t.categoryId?.let(catName::get) ?: "Sin categoría"
                    val pocket = t.pocketId?.let(pocketName::get) ?: defaultPocket
                    val method = t.paymentMethodId?.let(methodName::get) ?: "Sin medio"
                    val l = lent[t.id] ?: 0L
                    sb.appendLine(
                        "| $date | ${number(mine(t))} | ${cell(t.merchant)} | ${cell(cat)} | ${cell(pocket)} | ${cell(method)} |" +
                            if (showLent) " ${if (l > 0) number(l) else ""} |" else ""
                    )
                }
                if (showLent) sb.appendLine("\"Valor\" es lo que pagué por mí; \"Prestado\" es lo que pagué por otra persona y me debe o ya me devolvió.")
            }
        }
        return sb.toString().trimEnd() + "\n"
    }

    private fun money(v: Long) = (if (v < 0) "-$" else "$") + nf.format(kotlin.math.abs(v))
    private fun number(v: Long) = (if (v < 0) "-" else "") + nf.format(kotlin.math.abs(v))
    private fun pct(part: Long, whole: Long) = if (whole > 0) "${Math.round(part * 100.0 / whole)} %" else "—"
    private fun monthName(m: YearMonth) = m.format(monthFmt).replaceFirstChar { it.uppercase() }
    private fun shortMonth(m: YearMonth) = m.format(shortMonthFmt).clean().replaceFirstChar { it.uppercase() }
    private fun String.clean() = replace(".", "")
    /** Evita que un nombre rompa la tabla de Markdown. */
    private fun cell(s: String) = s.replace('|', '/').replace('\n', ' ').trim().ifEmpty { "—" }
}
