package com.misgastos.data

import android.content.Context
import com.misgastos.notif.PaymentParser
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.YearMonth

data class Settings(
    /** Saldo con el que arranca el "Dinero total" acumulado. Puede ser negativo. */
    val initialBalance: Long,
    /** Primer mes que se suma al acumulado. */
    val startMonth: YearMonth,
    val autoCapture: Boolean,
    val monitoredPackages: Set<String>,
    /**
     * true: los demás bolsillos son parte del presupuesto general y lo que se gasta en ellos se
     * descuenta del presupuesto del mes. false: van aparte, con su propio presupuesto.
     */
    val pocketsFromMain: Boolean = false,
)

class Prefs(context: Context) {
    private val sp = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(read())
    val settings: StateFlow<Settings> = _settings.asStateFlow()

    private fun read(): Settings {
        if (!sp.contains(K_START)) {
            sp.edit().putString(K_START, YearMonth.now().toString()).apply()
        }
        return Settings(
            initialBalance = sp.getLong(K_INITIAL, 0L),
            startMonth = YearMonth.parse(sp.getString(K_START, null) ?: YearMonth.now().toString()),
            autoCapture = sp.getBoolean(K_AUTO, true),
            monitoredPackages = sp.getStringSet(K_PACKAGES, null)?.toSet() ?: PaymentParser.DEFAULT_PACKAGES,
            pocketsFromMain = sp.getBoolean(K_POCKETS_FROM_MAIN, false),
        )
    }

    private fun write(block: (Settings) -> Settings) {
        val s = block(_settings.value)
        sp.edit()
            .putLong(K_INITIAL, s.initialBalance)
            .putString(K_START, s.startMonth.toString())
            .putBoolean(K_AUTO, s.autoCapture)
            .putStringSet(K_PACKAGES, s.monitoredPackages)
            .putBoolean(K_POCKETS_FROM_MAIN, s.pocketsFromMain)
            .apply()
        _settings.value = s
    }

    fun setInitialBalance(v: Long) = write { it.copy(initialBalance = v) }
    fun setStartMonth(m: YearMonth) = write { it.copy(startMonth = m) }
    fun setAutoCapture(v: Boolean) = write { it.copy(autoCapture = v) }
    fun setPocketsFromMain(v: Boolean) = write { it.copy(pocketsFromMain = v) }
    fun addPackage(p: String) = write { it.copy(monitoredPackages = it.monitoredPackages + p) }
    fun removePackage(p: String) = write { it.copy(monitoredPackages = it.monitoredPackages - p) }

    private companion object {
        const val K_INITIAL = "initial_balance"
        const val K_START = "start_month"
        const val K_AUTO = "auto_capture"
        const val K_PACKAGES = "monitored_packages"
        const val K_POCKETS_FROM_MAIN = "pockets_from_main"
    }
}
