package com.misgastos.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.AccountBox
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.misgastos.GastosApp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.misgastos.data.Txn
import com.misgastos.widget.ACTION_ADD_EXPENSE
import android.content.Intent
import androidx.compose.runtime.LaunchedEffect

class MainActivity : ComponentActivity() {
    /** El widget "Agregar gasto" pidió abrir el formulario de nuevo gasto. */
    private val addRequested = mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = application as GastosApp
        if (savedInstanceState == null) addRequested.value = intent?.action == ACTION_ADD_EXPENSE
        setContent {
            GastosTheme {
                val vm: MainViewModel = viewModel(factory = MainViewModel.factory(app))
                AppRoot(vm, addRequested.value) { addRequested.value = false }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.action == ACTION_ADD_EXPENSE) addRequested.value = true
    }
}

private data class Tab(val title: String, val icon: ImageVector)

private val TABS = listOf(
    Tab("Resumen", Icons.Filled.Home),
    Tab("Movimientos", Icons.AutoMirrored.Filled.List),
    Tab("Bolsillos", Icons.Filled.AccountBox),
    Tab("Ajustes", Icons.Filled.Settings),
)

@Composable
fun AppRoot(vm: MainViewModel, addRequested: Boolean = false, onAddHandled: () -> Unit = {}) {
    val state by vm.state.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var editing by remember { mutableStateOf<Txn?>(null) }
    var adding by remember { mutableStateOf(false) }
    val capture by vm.capture.collectAsStateWithLifecycle()

    // Desde el widget "Agregar gasto": se abre el formulario en el mes actual.
    LaunchedEffect(addRequested) {
        if (addRequested) {
            vm.thisMonth()
            editing = null
            adding = true
            onAddHandled()
        }
    }

    // Cada vez que se abre la app: si hay permiso pero la captura no está conectada, se repara.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.checkCapture() }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            val s = state
            if (tab < 3 && s != null) {
                MonthSelector(s.month, vm::prevMonth, vm::nextMonth, vm::thisMonth)
            } else {
                Text(TABS[tab].title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(20.dp, 16.dp))
            }
        },
        bottomBar = {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceVariant) {
                TABS.forEachIndexed { i, t ->
                    NavigationBarItem(
                        selected = tab == i,
                        onClick = { tab = i },
                        icon = { Icon(t.icon, null) },
                        label = { Text(t.title) },
                    )
                }
            }
        },
        floatingActionButton = {
            if (tab <= 1) {
                FloatingActionButton(onClick = { adding = true }, containerColor = MaterialTheme.colorScheme.primary) {
                    Icon(Icons.Filled.Add, "Agregar gasto")
                }
            }
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            val s = state
            if (s == null) {
                CircularProgressIndicator(Modifier.align(Alignment.Center))
                return@Box
            }
            Column {
                when (tab) {
                    0 -> DashboardScreen(s, capture, vm::repairCapture)
                    1 -> TransactionsScreen(s) { editing = it }
                    2 -> PocketsScreen(s, vm)
                    else -> SettingsScreen(s, vm, capture)
                }
            }

            if (adding || editing != null) {
                TxnDialog(
                    initial = editing,
                    month = s.month,
                    categories = s.categories,
                    pockets = s.pockets,
                    methods = s.methods,
                    onSave = { t, remember -> vm.saveTxn(t, remember); adding = false; editing = null },
                    onDelete = { vm.deleteTxn(it); editing = null },
                    onDismiss = { adding = false; editing = null },
                    onCreateCategory = vm::createCategory,
                    onCreatePocket = vm::createPocket,
                    onCreateMethod = vm::createMethod,
                )
            }
        }
    }
}
