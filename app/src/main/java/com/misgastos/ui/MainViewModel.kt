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
import com.misgastos.notif.CaptureStatus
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

enum class RepairState { IDLE, REPAIRING, FAILED }

data class CaptureUi(
    /** El usuario dio acceso a notificaciones. */
    val access: Boolean,
    /** El servicio está conectado y recibiendo notificaciones ahora mismo. */
    val connected: Boolean,
    val lastNotification: Long,
    val lastConnected: Long,
    val repair: RepairState,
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

    // ---------- Estado de la captura automática ----------

    private val appContext = app
    private val _access = MutableStateFlow(CaptureStatus.hasAccess(app))
    private val _repair = MutableStateFlow(RepairState.IDLE)

    val capture: StateFlow<CaptureUi> = combine(
        _access, CaptureStatus.connected, CaptureStatus.lastNotification, CaptureStatus.lastConnected, _repair,
    ) { access, connected, lastNotif, lastConn, repair ->
        CaptureUi(access, connected, lastNotif, lastConn, repair)
    }.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000),
        CaptureUi(_access.value, CaptureStatus.connected.value, 0L, 0L, RepairState.IDLE),
    )

    /** Al abrir la app: actualiza el permiso y, si hace falta, reconecta la captura. */
    fun checkCapture() {
        _access.value = CaptureStatus.hasAccess(appContext)
        if (_access.value && !CaptureStatus.connected.value && _repair.value != RepairState.REPAIRING) repairCapture()
    }

    fun repairCapture() {
        if (_repair.value == RepairState.REPAIRING) return
        viewModelScope.launch {
            _repair.value = RepairState.REPAIRING
            val ok = CaptureStatus.ensureConnected(appContext)
            _access.value = CaptureStatus.hasAccess(appContext)
            _repair.value = if (ok || !_access.value) RepairState.IDLE else RepairState.FAILED
        }
    }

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
