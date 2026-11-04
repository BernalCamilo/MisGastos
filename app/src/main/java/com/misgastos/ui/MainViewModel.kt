package com.misgastos.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.misgastos.GastosApp
import com.misgastos.data.Budget
import com.misgastos.data.Category
import com.misgastos.data.MerchantRule
import com.misgastos.data.MonthSummary
import com.misgastos.data.NotificationLog
import com.misgastos.data.PaymentMethod
import com.misgastos.data.Pocket
import com.misgastos.data.PocketBudget
import com.misgastos.data.Settings
import com.misgastos.data.Txn
import com.misgastos.data.accumulated
import com.misgastos.data.summarize
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.YearMonth

data class UiState(
    val month: YearMonth,
    val current: MonthSummary,
    val previous: MonthSummary,
    val accumulated: Long,
    val pockets: List<Pocket>,
    val budgets: List<PocketBudget>,
    val categories: List<Category>,
    val methods: List<PaymentMethod>,
    val settings: Settings,
)

class MainViewModel(app: GastosApp) : ViewModel() {
    private val dao = app.db.dao()
    private val repo = app.repository
    val prefs = app.prefs

    private val _month = MutableStateFlow(YearMonth.now())

    private data class Data(
        val pockets: List<Pocket>,
        val budgets: List<PocketBudget>,
        val categories: List<Category>,
        val methods: List<PaymentMethod>,
        val txnsByMonth: Map<YearMonth, List<Txn>>,
    )

    private val data = combine(dao.pockets(), dao.budgets(), dao.categories(), dao.paymentMethods(), dao.txns()) { p, b, c, pm, t ->
        Data(p, b, c, pm, t.groupBy { Budget.monthOf(it.timestamp) })
    }

    val state: StateFlow<UiState?> = combine(data, _month, prefs.settings) { d, m, s ->
        UiState(
            month = m,
            current = summarize(m, d.pockets, d.budgets, d.categories, d.txnsByMonth),
            previous = summarize(m.minusMonths(1), d.pockets, d.budgets, d.categories, d.txnsByMonth),
            accumulated = accumulated(s, m, d.pockets, d.budgets, d.txnsByMonth),
            pockets = d.pockets,
            budgets = d.budgets,
            categories = d.categories,
            methods = d.methods,
            settings = s,
        )
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val rules: StateFlow<List<MerchantRule>> =
        dao.rules().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val log: StateFlow<List<NotificationLog>> =
        dao.log().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun prevMonth() { _month.value = _month.value.minusMonths(1) }
    fun nextMonth() { _month.value = _month.value.plusMonths(1) }
    fun thisMonth() { _month.value = YearMonth.now() }

    private fun io(block: suspend () -> Unit) = viewModelScope.launch(Dispatchers.IO) { block() }

    fun saveTxn(t: Txn, remember: Boolean) = io { repo.saveTxn(t, remember) }
    fun deleteTxn(t: Txn) = io { repo.deleteTxn(t) }

    fun addPocket(name: String, color: Long, budget: Long) = io { repo.addPocket(name, color, budget, _month.value) }
    fun updatePocket(p: Pocket, name: String, color: Long, budget: Long, forward: Boolean) =
        io { repo.updatePocket(p, name, color, budget, _month.value, forward) }
    fun closePocket(p: Pocket) = io { repo.closePocket(p, _month.value) }

    /** Crea una categoría y devuelve su id en el hilo principal (para seleccionarla de inmediato). */
    fun createCategory(name: String, color: Long, onCreated: (Long) -> Unit) = viewModelScope.launch {
        onCreated(withContext(Dispatchers.IO) { repo.saveCategory(Category(name = name, color = color)) })
    }

    fun createPocket(name: String, color: Long, budget: Long, onCreated: (Long) -> Unit) = viewModelScope.launch {
        onCreated(withContext(Dispatchers.IO) { repo.addPocket(name, color, budget, _month.value) })
    }

    fun createMethod(name: String, color: Long, last4: String?, onCreated: (Long) -> Unit) = viewModelScope.launch {
        onCreated(withContext(Dispatchers.IO) { repo.saveMethod(PaymentMethod(name = name, color = color, last4 = last4)) })
    }

    fun saveMethod(m: PaymentMethod) = io { repo.saveMethod(m) }
    fun deleteMethod(m: PaymentMethod) = io { repo.deleteMethod(m) }

    fun saveCategory(c: Category) = io { repo.saveCategory(c) }
    fun deleteCategory(c: Category) = io { repo.deleteCategory(c) }
    fun deleteRule(r: MerchantRule) = io { repo.deleteRule(r) }
    fun clearLog() = io { repo.clearLog() }

    companion object {
        fun factory(app: GastosApp): ViewModelProvider.Factory = viewModelFactory {
            initializer { MainViewModel(app) }
        }
    }
}
