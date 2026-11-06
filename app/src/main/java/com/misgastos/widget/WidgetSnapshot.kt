package com.misgastos.widget

import android.content.Context
import com.misgastos.GastosApp
import com.misgastos.data.Budget
import com.misgastos.data.MonthSummary
import com.misgastos.data.lentByTxn
import com.misgastos.data.myAmount
import com.misgastos.data.summarize
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.YearMonth

data class RecentTxn(val merchant: String, val amount: Long, val timestamp: Long, val color: Long)

/** Datos que muestran los widgets, calculados igual que en la app. */
data class WidgetSnapshot(
    val month: YearMonth,
    val summary: MonthSummary,
    val todaySpent: Long,
    val recent: List<RecentTxn>,
)

suspend fun loadWidgetSnapshot(context: Context): WidgetSnapshot = withContext(Dispatchers.IO) {
    val dao = (context.applicationContext as GastosApp).db.dao()
    val month = YearMonth.now()
    val txns = dao.txnsSince(Budget.monthStart(month)).filter { Budget.monthOf(it.timestamp) == month }
    val categories = dao.categoriesOnce()
    val lent = lentByTxn(dao.loansOnce())
    val fromMain = (context.applicationContext as GastosApp).prefs.settings.value.pocketsFromMain
    val summary = summarize(month, dao.pocketsOnce(), dao.budgetsOnce(), categories, mapOf(month to txns), lent, fromMain)

    val today = LocalDate.now()
    val todaySpent = txns.filter { com.misgastos.ui.localDate(it.timestamp) == today }.sumOf { myAmount(it, lent) }

    val colors = categories.associate { it.id to it.color }
    val recent = dao.recentTxns(5).map {
        RecentTxn(it.merchant.ifBlank { "Sin comercio" }, myAmount(it, lent), it.timestamp, it.categoryId?.let(colors::get) ?: 0xFF6F6E69)
    }
    WidgetSnapshot(month, summary, todaySpent, recent)
}
