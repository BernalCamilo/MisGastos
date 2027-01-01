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
        // Versión 2.2: la app de Rappi pasa a monitorearse por defecto (avisa compras con RappiCard
        // cuando Google Wallet no lo hace). Se agrega una sola vez a la lista que ya tenía el usuario.
        val saved = sp.getStringSet(K_PACKAGES, null)
        if (saved != null && !sp.getBoolean(K_ADDED_RAPPI, false)) {
            sp.edit().putStringSet(K_PACKAGES, saved + "com.grability.rappi").putBoolean(K_ADDED_RAPPI, true).apply()
        }
        // Versión 2.4: si la lista guardada perdió alguna de las apps por defecto (Nu, Nequi, bancos…),
        // se vuelven a agregar una sola vez. Luego el usuario puede quitarlas si quiere.
        val saved2 = sp.getStringSet(K_PACKAGES, null)
        if (saved2 != null && !sp.getBoolean(K_ADDED_DEFAULTS, false)) {
            sp.edit().putStringSet(K_PACKAGES, saved2 + PaymentParser.DEFAULT_PACKAGES)
                .putBoolean(K_ADDED_DEFAULTS, true).apply()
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

    /** true una sola vez: la primera vez que abre la 2.5, para corregir los gastos que entraron por correo. */
    fun takeEmailRepair(): Boolean {
        if (sp.getBoolean(K_EMAIL_REPAIR, false)) return false
        sp.edit().putBoolean(K_EMAIL_REPAIR, true).apply()
        return true
    }
    fun addPackage(p: String) = write { it.copy(monitoredPackages = it.monitoredPackages + p) }
    fun removePackage(p: String) = write { it.copy(monitoredPackages = it.monitoredPackages - p) }

    /** Extractos ya comparados: clave del extracto → fecha en que se subió (epoch ms). */
    fun statementImportedAt(key: String): Long? =
        sp.getStringSet(K_STATEMENTS, emptySet())!!.firstOrNull { it.substringBeforeLast('#') == key }
            ?.substringAfterLast('#')?.toLongOrNull()

    fun markStatementImported(key: String, at: Long) {
        val set = sp.getStringSet(K_STATEMENTS, emptySet())!!.filter { it.substringBeforeLast('#') != key }.toMutableSet()
        set += "$key#$at"
        sp.edit().putStringSet(K_STATEMENTS, set).apply()
    }

    private companion object {
        const val K_INITIAL = "initial_balance"
        const val K_START = "start_month"
        const val K_AUTO = "auto_capture"
        const val K_PACKAGES = "monitored_packages"
        const val K_POCKETS_FROM_MAIN = "pockets_from_main"
        const val K_ADDED_RAPPI = "added_rappi_v22"
        const val K_ADDED_DEFAULTS = "added_defaults_v24"
        const val K_EMAIL_REPAIR = "email_repair_v25"
        const val K_STATEMENTS = "imported_statements"
    }
}
